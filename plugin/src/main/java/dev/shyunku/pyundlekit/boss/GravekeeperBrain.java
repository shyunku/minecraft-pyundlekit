package dev.shyunku.pyundlekit.boss;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import kr.toxicity.model.api.animation.AnimationIterator;
import kr.toxicity.model.api.bukkit.platform.BukkitAdapter;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.Player;
import org.bukkit.entity.Zombie;
import org.bukkit.event.EventHandler;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Vector;

/**
 * The Gravekeeper, plan 3 (docs/tasks/0036.md "기획 3차", numbers in docs/tasks/0036-numbers.md, confirmed
 * 2026-12-20 23:52). Phases at 70% and 35% health, never back. Ranged damage taken -10/25/40%.
 * <ul>
 * <li>shovel slam (basic): the pizza, 15 degree slices to the arena's edge, one toward the target: 4, then 6; in phase 3
 * 8 slices three times, turning 22.5 degrees clockwise each time, with a push. It runs along the ground: a jump
 * clears it;</li>
 * <li>grave guard: a circle around it (radius 6, then 9 and slowness), in phase 3 the whole arena: dead within 4,
 * less the farther, rooted 3 s past 30;</li>
 * <li>king of the undead: zombies around every player (3 grown, then 4 babies whose hits starve), in phase 3 a
 * passive zombie every second anywhere (+50% damage, 25 at most);</li>
 * <li>roar of the earth: a 180 degree half circle (slowness), then 270 degrees that kill, then everything but three
 * 3x3 safe cells kills;</li>
 * <li>lantern (phase 3, on entry and every 40 s): everyone's view narrows; a hit on the lantern within 3 s clears it
 * at once, otherwise it stays 12 s;</li>
 * <li>death's touch (phase 3): the lantern goes out, everyone's view narrows for 5 s, it sinks and comes up under the
 * farthest player.</li>
 * </ul>
 * Focus (the attack area shown, the boss standing still) makes it immune. Its zombies die with it and when the phase
 * changes. Rests of 1.2 s between skills are the openings.
 */
public final class GravekeeperBrain extends SimpleBrain {
    private static final BlockData DIRT = Material.ROOTED_DIRT.createBlockData();
    private static final BlockData CRACK = Material.COARSE_DIRT.createBlockData();
    private static final String MINION_TAG = "pyundle_minion";
    private static final String HUNGRY_TAG = "pyundle_minion_hunger";
    private static final double[] RANGED_TAKEN = {0.90, 0.75, 0.60};
    private static final int REST = 24;
    private static final double KILL = 1000;

    private enum Skill { NONE, SLAM, SWEEP, GUARD, UNDEAD, ROAR, LANTERN, TOUCH }

    private int phase = 1;
    private Skill doing = Skill.NONE;
    private int startedAt;
    private int restUntil;
    private int focusUntil = -1;
    private boolean hidden;

    private int slamReady;
    private int guardReady;
    private int undeadReady;
    private int roarReady;
    private int lanternReady = Integer.MAX_VALUE;
    private int touchReady = Integer.MAX_VALUE;
    private int nextPassive;

    // the skill now
    private Location from;
    private Vector dir;
    private float yaw0;
    private double radius;
    private final List<int[]> safeCells = new ArrayList<>();
    private boolean lanternHit;
    private UUID touchTarget;
    private Location touchAt;

    // who hit it last (it goes for the nearest, or the one that just hit it)
    private UUID lastHitter;
    private int lastHitAt = -1000;

    private final List<Zombie> minions = new ArrayList<>();
    private final Map<UUID, Location> rooted = new HashMap<>();
    private final Map<UUID, Integer> rootedUntil = new HashMap<>();
    private final Listener listener;

    public GravekeeperBrain(BossFight fight) {
        super(fight, "shovel_slam", 1.1, 4.0, 20, 4);
        guardReady = 8 * 20;
        undeadReady = 12 * 20;
        roarReady = 16 * 20;
        listener = new Listener() {
            @EventHandler(ignoreCancelled = true)
            public void onMinionHit(EntityDamageByEntityEvent event) {
                if (event.getDamager().getScoreboardTags().contains(HUNGRY_TAG) && event.getEntity() instanceof Player p) {
                    p.addPotionEffect(new PotionEffect(PotionEffectType.HUNGER, 200, 2, false, true, true));
                }
            }
        };
        fight.plugin().getServer().getPluginManager().registerEvents(listener, fight.plugin());
    }

    @Override
    public String phase() {
        return null;
    }

    @Override
    public int stage() {
        return phase;
    }

    @Override
    public boolean busy() {
        return doing != Skill.NONE;
    }

    @Override
    public boolean focusing() {
        return fight.ticks() < focusUntil;
    }

    @Override
    public boolean invulnerable() {
        return hidden;
    }

    @Override
    public double damageMultiplier(Player attacker, Location at, boolean ranged) {
        return (ranged ? RANGED_TAKEN[phase - 1] : 1.0) * groggyTaken();
    }

    private int cd(double seconds) {
        return (int) Math.round(seconds * 20 * fight.paceScale());
    }

    // ---- the loop ----

    @Override
    public void tick() {
        int t = fight.ticks();
        holdRooted(t);
        minions.removeIf(z -> !z.isValid());
        checkPhase(t);
        if (phase == 3 && t >= nextPassive) {
            nextPassive = t + 40;
            if (minions.size() < fight.minionCap()) {
                spawnMinion(randomSpot(fight.arenaRadius() - 4), ThreadLocalRandom.current().nextBoolean(), 1.5, false);
            }
        }
        groggyFx();
        int in = t - startedAt;
        switch (doing) {
            case SLAM -> slam(in);
            case SWEEP -> sweep(in);
            case GUARD -> guard(in);
            case UNDEAD -> undead(in);
            case ROAR -> roar(in);
            case LANTERN -> lantern(in);
            case TOUCH -> touch(in);
            case NONE -> choose(t);
        }
    }

    private void checkPhase(int t) {
        double hp = fight.healthShare();
        int now = hp > 0.70 ? 1 : hp > 0.35 ? 2 : 3;
        if (now <= phase) {
            return;
        }
        phase = now;
        fight.log("phase %d", phase);
        fight.playSound("phase");
        killMinions();
        if (phase == 3) {
            // the lantern comes first, right after what it is doing now
            lanternReady = t;
            touchReady = t + cd(15);
            nextPassive = t + 60;
        }
    }

    private void choose(int t) {
        Player target = target();
        if (target == null) {
            stand();
            return;
        }
        if (t < restUntil) {
            face(target.getLocation());
            stand();
            return;
        }
        double near = horizontalTo(target);
        // after a lethal or arena-wide attack only a small one comes next
        boolean bigOk = !afterBig;
        if (phase == 3 && t >= lanternReady) {
            startLantern();
        } else if (phase == 3 && t >= touchReady) {
            startTouch();
        } else if (t >= roarReady && (phase == 1 || bigOk)) {
            startRoar(target);
        } else if (t >= guardReady && (phase < 3 || bigOk) && (phase == 3 || near <= guardRadius() + 2)) {
            startGuard();
        } else if (phase < 3 && t >= undeadReady) {
            startUndead();
        } else if (t >= slamReady) {
            if (phase == 3) {
                startSweep(target);
            } else {
                startSlam(target);
            }
        } else if (near > 6) {
            walkTo(target.getLocation());
        } else {
            face(target.getLocation());
            stand();
        }
    }

    private void begin(Skill skill, int focusTicks) {
        doing = skill;
        afterBig = false;
        startedAt = fight.ticks();
        focusUntil = focusTicks > 0 ? startedAt + focusTicks : -1;
        fight.entity().getPathfinder().stopPathfinding();
        fight.entity().setVelocity(new Vector(0, fight.entity().getVelocity().getY(), 0));
        stopLoop();
    }

    /** The skill now is lethal or arena-wide: the boss is stunned when it ends. */
    private boolean bigNow;

    private void done() {
        doing = Skill.NONE;
        focusUntil = -1;
        restUntil = fight.ticks() + REST;
        if (bigNow) {
            bigNow = false;
            groggy();
            restUntil = Math.max(restUntil, groggyUntil);
        }
    }

    // ---- shovel slam: the pizza ----

    /** 15 degree slices from the boss to the arena's edge, one aimed at the target. */
    private static final double SLICE_HALF = 7.5;

    private int slices() {
        return phase == 1 ? 4 : phase == 2 ? 6 : 8;
    }

    private void startSlam(Player target) {
        face(target.getLocation());
        aimAt(target.getLocation());
        yaw0 = yaw(dir);
        int focus = slamFocus();
        begin(Skill.SLAM, focus);
        pizza(yaw0, focus);
        fight.animate("shovel_slam", AnimationIterator.Type.PLAY_ONCE, 22f / focus);
        slamReady = fight.ticks() + cd(phase == 1 ? 4 : 3.4);
    }

    /** Time to step out or jump: 0.8 s, then 1 s. */
    private int slamFocus() {
        return phase == 1 ? 16 : 20;
    }

    private void pizza(float first, int ticks) {
        int n = slices();
        for (int k = 0; k < n; k++) {
            sector(from, first + 360f * k / n, SLICE_HALF, 0, reach(), ticks, false);
        }
    }

    /** The shockwave runs along the ground: everyone in a slice and on their feet is hit. */
    private void pizzaHit(float first, double normal, double fixed, boolean push) {
        int n = slices();
        fight.playSound("shovel_slam");
        for (int k = 0; k < n; k++) {
            crackLine(from, dirOf(first + 360f * k / n), 14);
        }
        shake(0.35, 6);
        for (Player p : fight.targets()) {
            for (int k = 0; k < n; k++) {
                Vector d = dirOf(first + 360f * k / n);
                if (inSector(p.getLocation(), from, d, SLICE_HALF, 0, reach())) {
                    if (!jumping(p)) {
                        hit(p, normal, fixed);
                        if (push) {
                            p.setVelocity(d.clone().multiply(1.1).setY(0.45));
                        }
                    }
                    break;
                }
            }
        }
    }

    private void slam(int in) {
        int focus = slamFocus();
        if (in == focus) {
            pizzaHit(yaw0, phase == 1 ? 20 : 24, phase == 1 ? 2 : 2.4, false);
        }
        if (in >= focus + 10) {
            done();
        }
    }

    // ---- phase 3: the pizza three times, turning clockwise ----

    /** Ticks per turn in phase 3 (0.6 s each). */
    private static final int SWEEP_STEP = 12;
    private static final int SWEEP_TURNS = 3;

    private void startSweep(Player target) {
        face(target.getLocation());
        aimAt(target.getLocation());
        yaw0 = yaw(dir);
        begin(Skill.SWEEP, SWEEP_TURNS * SWEEP_STEP);
        slamReady = fight.ticks() + cd(6);
    }

    private void sweep(int in) {
        int i = in / SWEEP_STEP;
        int step = in % SWEEP_STEP;
        if (i >= SWEEP_TURNS) {
            if (in >= SWEEP_TURNS * SWEEP_STEP + 10) {
                done();
            }
            return;
        }
        float first = yaw0 + 22.5f * i;
        if (step == 0) {
            pizza(first, SWEEP_STEP);
            fight.animate("shovel_slam", AnimationIterator.Type.PLAY_ONCE, 22f / SWEEP_STEP);
        }
        if (step == SWEEP_STEP - 1) {
            pizzaHit(first, 24, 2.4, true);
        }
    }

    // ---- grave guard ----

    private double guardRadius() {
        return phase == 1 ? 6 : 9;
    }

    /** 2.5 s, 3 s, 5 s (phase 3 reaches the whole arena); untouchable only for the first 2 s. */
    private int guardFocus() {
        return phase == 1 ? 36 : phase == 2 ? 60 : 100;
    }

    /** The donut guard (phase 2 on, half the time): safe within 4 blocks of the boss, hit out to donutOuter(). */
    private boolean donut;
    private static final double DONUT_INNER = 4;

    /** Phase 2: 16 blocks; phase 3: the whole arena. */
    private double donutOuter() {
        return phase == 2 ? 16 : fight.arenaRadius() * 2.2;
    }

    /** Phase 3: full damage near the boss, falling off to the edge of this, past it fixed 2 and rooted. */
    private double falloffEdge() {
        return fight.arenaRadius() * 0.6;
    }

    private void startGuard() {
        from = fight.entity().getLocation();
        int focus = guardFocus();
        begin(Skill.GUARD, focus);
        bigNow = phase == 3;
        donut = phase >= 2 && ThreadLocalRandom.current().nextBoolean();
        fight.playSound("guard_charge", from, donut ? 1.25f : 0.95f);
        if (donut) {
            // only the ring fills: run in to the boss
            sector(from, 0, 180, DONUT_INNER, donutOuter(), focus, false);
            // arms thrown wide (the ring guard gathers them in)
            fight.animate("spread_hands", AnimationIterator.Type.PLAY_ONCE, 30f / focus);
            guardReady = fight.ticks() + cd(phase == 2 ? 12 : 16);
            return;
        }
        if (phase == 3) {
            sector(from, 0, 180, 4, fight.arenaRadius() * 2.2, focus, false);
            sector(from, 0, 180, 0, 4, focus, true);
        } else {
            sector(from, 0, 180, 0, guardRadius(), focus, false);
        }
        fight.animate("bind_hands", AnimationIterator.Type.PLAY_ONCE, 30f / focus);
        guardReady = fight.ticks() + cd(phase == 1 ? 14 : phase == 2 ? 12 : 16);
    }

    private void guard(int in) {
        int focus = guardFocus();
        World world = fight.entity().getWorld();
        if (in < focus && in % 5 == 0) {
            if (donut) {
                // souls drawn in to the boss: the safe spot is close
                for (int i = 0; i < 8; i++) {
                    double a = Math.PI * 2 * i / 8 + in * 0.1;
                    Location ring = from.clone().add(Math.cos(a) * 7, 0.4, Math.sin(a) * 7);
                    Vector in2 = from.toVector().subtract(ring.toVector()).normalize().multiply(0.3);
                    world.spawnParticle(Particle.SOUL, ring, 0, in2.getX(), 0, in2.getZ(), 1);
                }
            } else {
                world.spawnParticle(Particle.SOUL, from.clone().add(0, 0.3, 0), 6, 1.5, 0.1, 1.5, 0.01);
            }
        }
        if (in == focus && donut) {
            fight.playSound("guard_burst", from, 0.8f);
            fight.playSound("chain", from, 0.7f, 1f);
            shake(phase == 3 ? 1.2 : 0.8, 14);
            for (Player p : fight.targets()) {
                double d = BossFight.horizontal(p.getLocation(), from);
                if (d <= DONUT_INNER || d > donutOuter() + 0.5 || Math.abs(p.getLocation().getY() - from.getY()) > 3) {
                    continue;
                }
                if (phase == 2) {
                    hit(p, 26, 3.6);
                } else if (d <= falloffEdge()) {
                    double k = (d - DONUT_INNER) / (falloffEdge() - DONUT_INNER);
                    hit(p, 34 - 26 * k, 4 - 2 * k);
                } else {
                    fight.pierceHit(p, 2);
                    root(p, 60);
                }
                p.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, 200, 1, false, true, true));
            }
        } else if (in == focus) {
            world.spawnParticle(Particle.BLOCK, from.clone().add(0, 0.3, 0), 80, guardRadius() / 2, 0.3, guardRadius() / 2, 0, DIRT);
            fight.playSound("guard_burst", from, 1f);
            fight.playSound("chain", from, 0.7f, 1f);
            shake(phase == 3 ? 1.2 : 0.6, phase == 3 ? 16 : 10);
            for (Player p : fight.targets()) {
                double d = BossFight.horizontal(p.getLocation(), from);
                Vector out = p.getLocation().toVector().subtract(from.toVector()).setY(0);
                out = out.lengthSquared() < 1e-6 ? new Vector(0, 0, 1) : out.normalize();
                if (phase < 3) {
                    if (d > guardRadius() + 0.5 || Math.abs(p.getLocation().getY() - from.getY()) > 3) {
                        continue;
                    }
                    hit(p, phase == 1 ? 22 : 26, phase == 1 ? 3 : 3.6);
                    p.setVelocity(out.multiply(1.3).setY(0.5));
                    if (phase == 2) {
                        p.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, 200, 1, false, true, true));
                    }
                } else {
                    if (d <= 4) {
                        fight.pierceHit(p, KILL);
                        continue;
                    }
                    if (d <= falloffEdge()) {
                        double k = (d - 4) / (falloffEdge() - 4);
                        hit(p, 34 - 26 * k, 4 - 2 * k);
                    } else {
                        fight.pierceHit(p, 2);
                        root(p, 60);
                    }
                    p.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, 200, 1, false, true, true));
                }
            }
        }
        if (in >= focus + 12) {
            done();
        }
    }

    // ---- king of the undead ----

    private void startUndead() {
        begin(Skill.UNDEAD, 20);
        fight.playSound("summon");
        fight.animate("bind_hands", AnimationIterator.Type.PLAY_ONCE, 1.5f);
        undeadReady = fight.ticks() + cd(phase == 1 ? 25 : 22);
    }

    private void undead(int in) {
        if (in < 20 && in % 4 == 0) {
            for (Player p : fight.targets()) {
                p.getWorld().spawnParticle(Particle.BLOCK, p.getLocation().add(0, 0.1, 0), 10, 2.5, 0.05, 2.5, 0, DIRT);
            }
        }
        if (in == 20) {
            fight.playSound("chain", fight.entity().getLocation(), 0.6f);
            for (Player p : fight.targets()) {
                int n = phase == 1 ? 3 : 4;
                for (int i = 0; i < n; i++) {
                    double a = Math.PI * 2 * i / n + ThreadLocalRandom.current().nextDouble(0.5);
                    Location at = p.getLocation().add(Math.cos(a) * 3.5, 0, Math.sin(a) * 3.5);
                    spawnMinion(at, phase == 2, 1.0, phase == 2);
                }
            }
        }
        if (in >= 30) {
            done();
        }
    }

    private void spawnMinion(Location at, boolean baby, double damage, boolean hungry) {
        if (at == null || minions.size() >= fight.minionCap()) {
            return;
        }
        at.setY(at.getWorld().getHighestBlockYAt(at, org.bukkit.HeightMap.MOTION_BLOCKING_NO_LEAVES) + 1);
        if (at.getY() > ArenaWorld.FLOOR_Y + 3 && ArenaWorld.is(at.getWorld())) {
            at.setY(ArenaWorld.FLOOR_Y);
        }
        Zombie z = at.getWorld().spawn(at, Zombie.class, zombie -> {
            zombie.addScoreboardTag(MINION_TAG);
            if (hungry) {
                zombie.addScoreboardTag(HUNGRY_TAG);
            }
            zombie.setPersistent(false);
            if (baby) {
                zombie.setBaby();
            } else {
                zombie.setAdult();
            }
            zombie.setShouldBurnInDay(false);
            zombie.setCanPickupItems(false);
            zombie.getEquipment().clear();
            scale(zombie, Attribute.ATTACK_DAMAGE, damage);
            scale(zombie, Attribute.FOLLOW_RANGE, 3);
        });
        at.getWorld().spawnParticle(Particle.BLOCK, at, 25, 0.4, 0.3, 0.4, 0, DIRT);
        if (fight.ticks() - lastRise >= 8) {
            lastRise = fight.ticks();
            fight.playSound("zombie_rise", at, 0.9f + ThreadLocalRandom.current().nextFloat() * 0.2f, 1.2f);
        }
        Player target = nearestTo(at);
        if (target != null) {
            z.setTarget(target);
        }
        minions.add(z);
    }

    private int lastRise = -100;

    private void killMinions() {
        for (Zombie z : minions) {
            if (z.isValid()) {
                z.getWorld().spawnParticle(Particle.SOUL, z.getLocation().add(0, 1, 0), 10, 0.3, 0.5, 0.3, 0.02);
                z.remove();
            }
        }
        minions.clear();
    }

    // ---- roar of the earth ----

    /** 5 s (half the arena), 6 s (270 degrees, kills), 6 s (safe cells). */
    private int roarFocus() {
        return phase == 1 ? 100 : 120;
    }

    private void startRoar(Player target) {
        aimAt(target.getLocation());
        face(target.getLocation());
        int focus = roarFocus();
        begin(Skill.ROAR, focus);
        bigNow = phase >= 2;
        fight.playSound("roar_charge");
        if (phase == 3) {
            pickSafeCells();
            cells(focus);
        } else {
            sector(from, yaw(dir), phase == 1 ? 90 : 135, 0, reach(), focus, phase == 2);
        }
        fight.animate("shovel_slam", AnimationIterator.Type.PLAY_ONCE, 22f / focus);
        roarReady = fight.ticks() + cd(phase == 1 ? 20 : phase == 2 ? 24 : 28);
    }

    private void roar(int in) {
        int focus = roarFocus();
        World world = fight.entity().getWorld();
        if (in < focus && in % 10 == 0) {
            world.playSound(from, Sound.BLOCK_ROOTED_DIRT_BREAK, SoundCategory.HOSTILE, 1.6f, 0.5f);
            shake(0.12, 10);
        }
        if (in == focus) {
            fight.playSound("roar_quake", from, 1f);
            shake(phase == 1 ? 0.9 : 1.5, 20);
            for (Player p : fight.targets()) {
                if (phase == 3) {
                    if (!inSafeCell(p.getLocation())) {
                        fight.log("roar: %s outside the safe cells at %.1f %.1f", p.getName(), p.getLocation().getX(), p.getLocation().getZ());
                        fight.pierceHit(p, KILL);
                    }
                } else if (inSector(p.getLocation(), from, dir, phase == 1 ? 90 : 135, 0, reach())) {
                    if (phase == 1) {
                        hit(p, 18, 4);
                        p.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, 200, 1, false, true, true));
                    } else {
                        fight.pierceHit(p, KILL);
                    }
                }
            }
            for (int i = 0; i < 24; i++) {
                Location at = randomSpot(fight.arenaRadius() - 2);
                if (at != null) {
                    world.spawnParticle(Particle.BLOCK, at.add(0, 0.3, 0), 20, 1.2, 0.3, 1.2, 0, CRACK);
                }
            }
        }
        if (in >= focus + 14) {
            done();
        }
    }

    /** Three 3x3 cells; one a short run from each of up to three players, the rest anywhere. */
    private void pickSafeCells() {
        // the best of many tries: every player should have a cell within 15 blocks (#36 test feedback)
        List<Player> players = new ArrayList<>(fight.targets());
        List<int[]> best = null;
        int bestCovered = -1;
        for (int attempt = 0; attempt < 60 && bestCovered < players.size(); attempt++) {
            List<int[]> cells = tryCells(players);
            int covered = 0;
            for (Player p : players) {
                if (nearestCell(cells, p.getLocation()) <= SAFE_REACH) {
                    covered++;
                }
            }
            if (cells.size() == 3 && covered > bestCovered) {
                best = cells;
                bestCovered = covered;
            }
        }
        safeCells.clear();
        if (best != null) {
            safeCells.addAll(best);
        }
        if (bestCovered < players.size()) {
            fight.log("roar: %d of %d players have a safe cell within %.0f", bestCovered, players.size(), SAFE_REACH);
        }
    }

    private static final double SAFE_REACH = 15;

    /** Three cells 6+ apart; each one goes near players who have none close yet. */
    private List<int[]> tryCells(List<Player> players) {
        ThreadLocalRandom random = ThreadLocalRandom.current();
        Location c = fight.center;
        double limit = fight.arenaRadius() - 6;
        List<int[]> cells = new ArrayList<>();
        int tries = 0;
        while (cells.size() < 3 && tries++ < 100) {
            List<Player> uncovered = new ArrayList<>();
            for (Player p : players) {
                if (nearestCell(cells, p.getLocation()) > SAFE_REACH) {
                    uncovered.add(p);
                }
            }
            Location base;
            if (!uncovered.isEmpty()) {
                // the middle of the uncovered players near a random one of them, then a short run away
                Player pick = uncovered.get(random.nextInt(uncovered.size()));
                double sx = 0;
                double sz = 0;
                int n = 0;
                for (Player p : uncovered) {
                    if (BossFight.horizontal(p.getLocation(), pick.getLocation()) <= SAFE_REACH * 1.6) {
                        sx += p.getLocation().getX();
                        sz += p.getLocation().getZ();
                        n++;
                    }
                }
                double a = random.nextDouble(Math.PI * 2);
                double d = random.nextDouble(4, 8);
                base = new Location(c.getWorld(), sx / n + Math.cos(a) * d, c.getY(), sz / n + Math.sin(a) * d);
            } else {
                base = randomSpot(limit - 5);
            }
            if (base == null || BossFight.horizontal(base, c) > limit) {
                continue;
            }
            int x = base.getBlockX() - 1;
            int z = base.getBlockZ() - 1;
            boolean apart = true;
            for (int[] cell : cells) {
                if (Math.abs(cell[0] - x) < 6 && Math.abs(cell[1] - z) < 6) {
                    apart = false;
                }
            }
            if (apart) {
                cells.add(new int[] {x, z});
            }
        }
        return cells;
    }

    private static double nearestCell(List<int[]> cells, Location at) {
        double best = Double.MAX_VALUE;
        for (int[] cell : cells) {
            double dx = cell[0] + 1.5 - at.getX();
            double dz = cell[1] + 1.5 - at.getZ();
            best = Math.min(best, Math.sqrt(dx * dx + dz * dz));
        }
        return best;
    }

    private boolean inSafeCell(Location at) {
        for (int[] cell : safeCells) {
            if (at.getX() >= cell[0] && at.getX() < cell[0] + 3 && at.getZ() >= cell[1] && at.getZ() < cell[1] + 3) {
                return true;
            }
        }
        return false;
    }

    // ---- lantern (phase 3) ----

    private void startLantern() {
        begin(Skill.LANTERN, 0);
        lanternHit = false;
        fight.animate("lantern_raise", AnimationIterator.Type.HOLD_ON_LAST, 1f);
        lanternReady = fight.ticks() + cd(40);
    }

    private void lantern(int in) {
        World world = fight.entity().getWorld();
        Location lamp = lanternSpot();
        if (in == 8) {
            fight.playSound("lantern");
            vignette(60 + 20);
        }
        if (in % 4 == 0 && !lanternHit) {
            world.spawnParticle(Particle.SOUL_FIRE_FLAME, lamp, 5, 0.15, 0.15, 0.15, 0.01);
        }
        if (in == 8 + 60 && !lanternHit) {
            // nobody hit it in time: the view stays narrow
            vignette(12 * 20);
            fight.log("lantern not hit: view narrowed 12 s");
        }
        if (in >= 8 + 60 || (lanternHit && in >= 8)) {
            fight.stopAnimation("lantern_raise");
            done();
        }
    }

    @Override
    public void onAnyHit(Player attacker, Location at, boolean ranged) {
        int t = fight.ticks();
        if (!fight.targets().contains(attacker)) {
            return;
        }
        lastHitter = attacker.getUniqueId();
        lastHitAt = t;
        if (doing != Skill.LANTERN || lanternHit || t - startedAt < 8) {
            return;
        }
        // a projectile up at the lantern, or a swing or a pistol shot aimed above the shoulders
        boolean high;
        if (at != null) {
            high = at.getY() - fight.entity().getLocation().getY() >= 2.2;
        } else {
            Location eye = attacker.getEyeLocation();
            Vector look = eye.getDirection();
            double dist = BossFight.horizontal(eye, fight.entity().getLocation());
            double flat = Math.sqrt(look.getX() * look.getX() + look.getZ() * look.getZ());
            double yAt = eye.getY() + (flat < 1e-6 ? 0 : look.getY() / flat * dist);
            high = yAt - fight.entity().getLocation().getY() >= 2.2;
        }
        if (!high) {
            return;
        }
        lanternHit = true;
        World world = fight.entity().getWorld();
        Location lamp = lanternSpot();
        fight.playSound("lantern_hit", lamp, 1f);
        world.spawnParticle(Particle.SOUL_FIRE_FLAME, lamp, 30, 0.3, 0.3, 0.3, 0.08);
        vignette(0);
        fight.log("lantern hit by %s: view back", attacker.getName());
    }

    /** Where the raised lantern hangs: up and to the boss's left. */
    private Location lanternSpot() {
        Location boss = fight.entity().getLocation();
        Vector forward = boss.getDirection().setY(0);
        if (forward.lengthSquared() < 1e-6) {
            forward = new Vector(0, 0, 1);
        }
        forward.normalize();
        Vector left = new Vector(forward.getZ(), 0, -forward.getX());
        return boss.clone().add(left.multiply(0.8)).add(forward.multiply(0.4)).add(0, 2.9, 0);
    }

    // ---- death's touch (phase 3) ----

    private void startTouch() {
        begin(Skill.TOUCH, 30);
        touchTarget = null;
        touchAt = null;
        touchReady = fight.ticks() + cd(30);
    }

    private void touch(int in) {
        World world = fight.entity().getWorld();
        Location boss = fight.entity().getLocation();
        if (in < 30 && in % 3 == 0) {
            // the lantern goes out: the warning that it is about to sink
            Location lamp = boss.clone().add(0, 1.6, 0);
            world.spawnParticle(Particle.LARGE_SMOKE, lamp, 3, 0.2, 0.2, 0.2, 0.01);
            if (in == 0) {
                fight.playSound("lantern_out", lamp, 1f);
            }
        }
        if (in == 30) {
            vignette(100);
            fight.animate("dive", AnimationIterator.Type.HOLD_ON_LAST, 1f);
            fight.playSound("burrow", boss, 1f);
            world.spawnParticle(Particle.BLOCK, boss.clone().add(0, 0.2, 0), 30, 0.8, 0.2, 0.8, 0, DIRT);
            Player far = farthest();
            touchTarget = far == null ? null : far.getUniqueId();
        }
        if (in == 40) {
            setHidden(true);
        }
        if (in >= 44 && in < 52) {
            Player far = touchTarget == null ? null : fight.entity().getServer().getPlayer(touchTarget);
            if (far != null && BossFight.fighting(far)) {
                touchAt = far.getLocation().clone();
            } else if (touchAt == null) {
                touchAt = fight.center.clone();
            }
        }
        if (in >= 52 && in < 76 && touchAt != null) {
            if (in % 2 == 0) {
                world.spawnParticle(Particle.BLOCK, touchAt.clone().add(0, 0.1, 0), 14, 0.9, 0.05, 0.9, 0, DIRT);
            }
            if (in == 52) {
                world.playSound(touchAt, Sound.BLOCK_ROOTED_DIRT_BREAK, SoundCategory.HOSTILE, 1.4f, 0.7f);
            }
            if (in == 52) {
                // where it comes up: fixed from here on, so the target can still step out
                sector(touchAt, 0, 180, 0, 2.8, 24, false);
            }
        }
        if (in == 76 && touchAt != null) {
            Location up = touchAt.clone();
            up.setY(ArenaWorld.is(up.getWorld()) ? ArenaWorld.FLOOR_Y : up.getY());
            Player near = nearestTo(up);
            if (near != null) {
                up.setDirection(near.getLocation().toVector().subtract(up.toVector()).setY(0));
            }
            fight.entity().teleport(up);
            fight.stopAnimation("dive");
            fight.animate("emerge", AnimationIterator.Type.PLAY_ONCE, 1f);
            setHidden(false);
            world.spawnParticle(Particle.BLOCK, up.clone().add(0, 0.5, 0), 60, 1.2, 0.6, 1.2, 0, DIRT);
            fight.playSound("emerge", up, 1f);
            shake(0.8, 12);
            for (Player p : fight.targets()) {
                if (p.getLocation().distance(up) <= 2.8) {
                    hit(p, 26, 4);
                    Vector out = p.getLocation().toVector().subtract(up.toVector()).setY(0);
                    out = out.lengthSquared() < 1e-6 ? new Vector(0, 0, 1) : out.normalize();
                    p.setVelocity(out.multiply(1.0).setY(0.9));
                }
            }
        }
        if (in >= 90) {
            done();
        }
    }

    private void setHidden(boolean hide) {
        hidden = hide;
        for (Player p : fight.entity().getWorld().getPlayers()) {
            if (hide) {
                fight.tracker().hide(BukkitAdapter.adapt(p));
            } else {
                fight.tracker().show(BukkitAdapter.adapt(p));
            }
        }
    }

    // ---- roots ----

    private void root(Player p, int ticks) {
        rooted.put(p.getUniqueId(), p.getLocation().clone());
        rootedUntil.put(p.getUniqueId(), fight.ticks() + ticks);
    }

    /** Rooted players stay where they were (they can still look around and fight). */
    private void holdRooted(int t) {
        if (rooted.isEmpty()) {
            return;
        }
        for (UUID id : new ArrayList<>(rooted.keySet())) {
            Player p = fight.entity().getServer().getPlayer(id);
            if (p == null || p.isDead() || t >= rootedUntil.getOrDefault(id, 0)) {
                rooted.remove(id);
                rootedUntil.remove(id);
                continue;
            }
            Location anchor = rooted.get(id);
            Location now = p.getLocation();
            if (now.getWorld() == anchor.getWorld() && now.distanceSquared(anchor) > 0.04) {
                Location back = anchor.clone();
                back.setYaw(now.getYaw());
                back.setPitch(now.getPitch());
                p.teleport(back);
            }
            p.setVelocity(new Vector());
            if (t % 6 == 0) {
                p.getWorld().spawnParticle(Particle.BLOCK, anchor.clone().add(0, 0.2, 0), 4, 0.3, 0.1, 0.3, 0, DIRT);
            }
        }
    }

    // ---- client effects ----

    private int sector(Location c, float yaw, double half, double r0, double r1, int ticks, boolean kill) {
        JsonObject m = new JsonObject();
        int id = ++fxCounter;
        m.addProperty("a", "area");
        m.addProperty("id", id);
        m.addProperty("shape", "sector");
        m.addProperty("x", c.getX());
        m.addProperty("y", floorY(c));
        m.addProperty("z", c.getZ());
        m.addProperty("yaw", yaw);
        m.addProperty("half", half);
        m.addProperty("r0", r0);
        m.addProperty("r1", Math.min(r1, fight.arenaRadius() * 2.2));
        m.addProperty("clip", fight.arenaRadius());
        m.addProperty("cx", fight.center.getX());
        m.addProperty("cz", fight.center.getZ());
        m.addProperty("ticks", ticks);
        m.addProperty("kill", kill);
        fight.fx(m);
        return id;
    }

    private void cells(int ticks) {
        JsonObject m = new JsonObject();
        m.addProperty("a", "area");
        m.addProperty("id", ++fxCounter);
        m.addProperty("shape", "cells");
        m.addProperty("x", fight.center.getX());
        m.addProperty("y", floorY(fight.center));
        m.addProperty("z", fight.center.getZ());
        m.addProperty("r", fight.arenaRadius());
        JsonArray list = new JsonArray();
        for (int[] cell : safeCells) {
            JsonArray a = new JsonArray();
            a.add(cell[0]);
            a.add(cell[1]);
            a.add(3);
            list.add(a);
        }
        m.add("cells", list);
        m.addProperty("ticks", ticks);
        m.addProperty("kill", true);
        fight.fx(m);
    }

    private static int fxCounter;

    private void shake(double power, int ticks) {
        JsonObject m = new JsonObject();
        m.addProperty("a", "shake");
        m.addProperty("power", power);
        m.addProperty("ticks", ticks);
        fight.fx(m);
    }

    /**
     * Everyone's view goes dark for this long (0 = back to normal now). A vanilla effect (bosses.visionEffect): the client mod's
     * own narrowed view was too slow (#36 test feedback).
     */
    private void vignette(int ticks) {
        for (Player p : fight.targets()) {
            fight.darken(p, ticks);
        }
        if (ticks > 0) {
            fight.cue("vision_close");
        }
    }

    private double floorY(Location at) {
        return ArenaWorld.is(at.getWorld()) ? ArenaWorld.FLOOR_Y : at.getY();
    }

    // ---- helpers ----

    /** The shovel runs along the ground: a player in the air (a jump) is over it. */
    private boolean jumping(Player p) {
        return p.getLocation().getY() - floorY(p.getLocation()) >= 0.4;
    }

    private void hit(Player p, double normal, double fixed) {
        fight.meleeHit(p, normal);
        if (fixed > 0 && !p.isDead()) {
            fight.pierceHit(p, fixed);
        }
    }

    /** Far enough to reach the arena's edge from anywhere inside it. */
    private double reach() {
        return fight.arenaRadius() * 2.2;
    }

    private void aimAt(Location at) {
        from = fight.entity().getLocation();
        dir = at.toVector().subtract(from.toVector()).setY(0);
        if (dir.lengthSquared() < 1e-6) {
            dir = from.getDirection().setY(0);
        }
        if (dir.lengthSquared() < 1e-6) {
            dir = new Vector(0, 0, 1);
        }
        dir.normalize();
    }

    private void crackLine(Location start, Vector d, double length) {
        World world = start.getWorld();
        for (double s = 1; s <= length; s += 1.0) {
            world.spawnParticle(Particle.BLOCK, start.clone().add(d.clone().multiply(s)).add(0, 0.2, 0), 6, 0.3, 0.15, 0.3, 0, CRACK);
        }
    }

    /** Minecraft yaw of a flat direction (0 = +z, 90 = -x). */
    static float yaw(Vector d) {
        return (float) Math.toDegrees(Math.atan2(-d.getX(), d.getZ()));
    }

    static Vector dirOf(float yaw) {
        double r = Math.toRadians(yaw);
        return new Vector(-Math.sin(r), 0, Math.cos(r));
    }

    /** Inside a ring sector around c: half angle (degrees, 180 = the whole ring) about d, radius r0 to r1. */
    static boolean inSector(Location at, Location c, Vector d, double half, double r0, double r1) {
        Vector to = at.toVector().subtract(c.toVector());
        if (Math.abs(to.getY()) > 3) {
            return false;
        }
        to.setY(0);
        double dist = to.length();
        if (dist < r0 || dist > r1 + 0.4) {
            return false;
        }
        if (half >= 180 || dist < 0.8) {
            return true;
        }
        double along = to.dot(d);
        if (along / dist >= Math.cos(Math.toRadians(half)) - 1e-9) {
            return true;
        }
        // a player's half width counts at the edge of a narrow cone
        double side = to.clone().subtract(d.clone().multiply(along)).length();
        double edge = along * Math.tan(Math.toRadians(half));
        return along > 0 && side <= edge + 0.4;
    }

    private Player target() {
        if (lastHitter != null && fight.ticks() - lastHitAt <= 60) {
            Player p = fight.entity().getServer().getPlayer(lastHitter);
            if (p != null && fight.targets().contains(p)) {
                return p;
            }
        }
        return fight.nearestTarget();
    }

    private double horizontalTo(Player p) {
        return BossFight.horizontal(p.getLocation(), fight.entity().getLocation());
    }

    private Player farthest() {
        Player best = null;
        double bestD = -1;
        for (Player p : fight.targets()) {
            double d = horizontalTo(p);
            if (d > bestD) {
                bestD = d;
                best = p;
            }
        }
        return best;
    }

    private Player nearestTo(Location at) {
        Player best = null;
        double bestD = Double.MAX_VALUE;
        for (Player p : fight.targets()) {
            if (p.getWorld() != at.getWorld()) {
                continue;
            }
            double d = p.getLocation().distanceSquared(at);
            if (d < bestD) {
                bestD = d;
                best = p;
            }
        }
        return best;
    }

    private Location randomSpot(double maxRadius) {
        ThreadLocalRandom random = ThreadLocalRandom.current();
        double a = random.nextDouble(Math.PI * 2);
        double d = Math.sqrt(random.nextDouble()) * Math.max(1, maxRadius);
        return fight.center.clone().add(Math.cos(a) * d, 0, Math.sin(a) * d);
    }

    private static void scale(Zombie z, Attribute attribute, double factor) {
        AttributeInstance a = z.getAttribute(attribute);
        if (a != null) {
            a.setBaseValue(a.getBaseValue() * factor);
        }
    }

    @Override
    public void onEnd(BossFight.End end) {
        if (hidden) {
            setHidden(false);
        }
        killMinions();
        rooted.clear();
        rootedUntil.clear();
        vignette(0);
        HandlerList.unregisterAll(listener);
    }

    @Override
    public boolean force(String skill) {
        int t = fight.ticks();
        int later = t + 20 * 20;
        int[] all = {later, later, later, later, later, later};
        int k = switch (skill) {
            case "slam" -> 0;
            case "guard" -> 1;
            case "undead" -> 2;
            case "roar" -> 3;
            case "lantern" -> 4;
            case "touch" -> 5;
            default -> -1;
        };
        if (k < 0) {
            return false;
        }
        all[k] = t;
        slamReady = all[0];
        guardReady = all[1];
        undeadReady = all[2];
        roarReady = all[3];
        lanternReady = phase == 3 ? all[4] : Integer.MAX_VALUE;
        touchReady = phase == 3 ? all[5] : Integer.MAX_VALUE;
        restUntil = t;
        if (skill.equals("guard")) {
            // in reach whatever the distance
            Player target = target();
            if (target != null && phase < 3 && horizontalTo(target) > guardRadius() + 2) {
                fight.entity().teleport(target.getLocation().add(target.getLocation().getDirection().setY(0).normalize().multiply(3)));
            }
        }
        return true;
    }

    /** Test hook: the phase now (1-3). */
    int phaseNow() {
        return phase;
    }
}
