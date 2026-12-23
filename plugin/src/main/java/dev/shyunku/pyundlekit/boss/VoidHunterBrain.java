package dev.shyunku.pyundlekit.boss;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import kr.toxicity.model.api.BetterModel;
import kr.toxicity.model.api.animation.AnimationIterator;
import kr.toxicity.model.api.animation.AnimationModifier;
import kr.toxicity.model.api.bukkit.platform.BukkitAdapter;
import kr.toxicity.model.api.tracker.EntityTracker;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Husk;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.entity.Vex;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Vector;

/**
 * The Void Hunter, plan 3 (docs/tasks/0036.md "공허의 사냥꾼", numbers in docs/tasks/0036-numbers.md). Phases at
 * 70% and 35% health, never back. Shots never hurt it (it slips aside like an enderman); three melee hits and it
 * blinks somewhere else in the arena (not during a skill or its clones). Fire Aspect hits do +15%.
 * <ul>
 * <li>scythe (basic): a wide 120 degree cone, 5 blocks; then a bleed (4 a second for 5 s); in phase 3 15 blocks,
 * and whoever it hit drops down its list of targets;</li>
 * <li>clones: it fades and comes back with 3 (then 4) copies that walk and swing like it (half damage, in phase 3
 * the same) for 10 s; three hits break one. It heals 0.2% (then 0.08%, 0.16%) a second meanwhile. In phase 2 a broken copy
 * blows up; in phase 3 breaking one kills whoever broke it;</li>
 * <li>void dash: a strip toward the target, 20 blocks, darkness 4 s; then to the arena wall toward the farthest
 * player, five times; in phase 3 the arena's odd or even rows (or columns) are cut;</li>
 * <li>life harvest: a huge cone (hit and a 10 s bleed of 0.3 fixed a second), then a huge cone that kills, then the
 * whole arena kills but for ten 1x1 cells, three times;</li>
 * <li>the true gaze (phase 2 on): the eyes fill purple for 2 s and flash; whoever looks at them (60 degrees) is
 * blinded 5 s and hit like the scythe. In phase 3 the clones' eyes count too;</li>
 * <li>phase 3: every hit it lands darkens for 3 s, it flies and moves 30% faster, and 3 vexes come every 7 s (16 a
 * player at most).</li>
 * </ul>
 * Focus (the attack area shown, the boss standing still) cuts the damage it takes. Its vexes and clones die with it.
 */
public final class VoidHunterBrain extends SimpleBrain {
    static final String CLONE_TAG = "pyundle_boss_clone";
    private static final String MINION_TAG = "pyundle_minion";
    private static final Particle.DustOptions PURPLE = new Particle.DustOptions(Color.fromRGB(150, 60, 230), 1.2f);
    private static final double CLONE_HEALTH = 1000;
    private static final int REST = 24;
    private static final double KILL = 1000;
    private static final double SCYTHE_HALF = 60;
    private static final double HOVER = 2.2;

    private enum Skill { NONE, SCYTHE, CLONES, DASH, GRID, HARVEST, GAZE }

    private int phase = 1;
    private Skill doing = Skill.NONE;
    private int startedAt;
    private int restUntil;
    private int focusUntil = -1;

    private int scytheReady;
    private int cloneReady = 14 * 20;
    private int dashReady = 6 * 20;
    private int harvestReady = 10 * 20;
    private int gazeReady;
    private int realHitAt = -1000;
    private int nextVex;

    private int meleeHits;
    private int lastDodgeSound = -100;

    // the skill now
    private Location from;
    private Vector dir;
    private float yaw0;
    private double length;
    private int count;
    private boolean rows;
    private int parity;
    private final Set<UUID> struck = new HashSet<>();
    private final List<int[]> safeCells = new ArrayList<>();

    // phase 3: who it hit lately goes to the back of the line
    private final Map<UUID, Integer> hitAt = new HashMap<>();
    private final Map<UUID, int[]> bleeds = new HashMap<>();

    private final List<Clone> clones = new ArrayList<>();
    private int clonesUntil = -1;
    private final List<Vex> vexes = new ArrayList<>();
    private final Listener listener;

    /** A copy: walks and swings the scythe like the boss. hits: how many times it was struck. */
    private static final class Clone {
        final Husk body;
        final EntityTracker tracker;
        int hits;
        int swingAt = -1;
        int readyAt;
        Location swingFrom;
        Vector swingDir;

        Clone(Husk body, EntityTracker tracker) {
            this.body = body;
            this.tracker = tracker;
        }
    }

    public VoidHunterBrain(BossFight fight) {
        super(fight, "scythe_dash", 1.0, 2.2, 22, 3);
        listener = new Listener() {
            @EventHandler(priority = EventPriority.HIGH)
            public void onCloneHit(EntityDamageEvent event) {
                Clone c = cloneOf(event.getEntity());
                if (c == null) {
                    return;
                }
                event.setCancelled(true);
                if (!(event instanceof EntityDamageByEntityEvent by)) {
                    return;
                }
                Entity damager = by.getDamager();
                Player hitter = damager instanceof Player p ? p
                    : damager instanceof Projectile pr && pr.getShooter() instanceof Player s ? s : null;
                if (hitter == null) {
                    return;
                }
                c.hits++;
                c.body.getWorld().spawnParticle(Particle.REVERSE_PORTAL, c.body.getLocation().add(0, 1.5, 0), 15, 0.4, 0.8, 0.4, 0.05);
                if (c.hits >= 3) {
                    breakClone(c, hitter);
                }
            }

            /** Phase 3: vexes never knock players back (owner 2026-12-21). */
            @EventHandler(priority = EventPriority.HIGH)
            public void onVexKnock(org.bukkit.event.entity.EntityKnockbackByEntityEvent event) {
                if (phase == 3 && event.getEntity() instanceof Player
                    && event.getSourceEntity() != null && event.getSourceEntity().getScoreboardTags().contains(MINION_TAG)) {
                    event.setCancelled(true);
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


    private int cd(double seconds) {
        return (int) Math.round(seconds * 20 * fight.paceScale());
    }

    // ---- hits taken ----

    @Override
    public double damageMultiplier(Player attacker, Location at, boolean ranged) {
        if (ranged) {
            return 0;
        }
        // the real one was hit: the clone heal pauses 2 s, so the boss bar only drops when you hit the real one
        realHitAt = fight.ticks();
        var hand = attacker.getInventory().getItemInMainHand();
        return (hand.containsEnchantment(Enchantment.FIRE_ASPECT) ? 1.15 : 1.0) * groggyTaken();
    }

    @Override
    public void onRangedHit(Player attacker, Location at) {
        Location body = fight.entity().getLocation().add(0, 1.5, 0);
        body.getWorld().spawnParticle(Particle.PORTAL, body, 30, 0.6, 1.0, 0.6, 0.6);
        if (fight.ticks() - lastDodgeSound >= 6) {
            lastDodgeSound = fight.ticks();
            body.getWorld().playSound(body, Sound.ENTITY_ENDERMAN_TELEPORT, SoundCategory.HOSTILE, 1f, 1.4f);
        }
    }

    @Override
    public void onAnyHit(Player attacker, Location at, boolean ranged) {
        if (ranged || focusing() || stunned() || doing != Skill.NONE || clonesUp()) {
            return;
        }
        if (++meleeHits >= 3) {
            meleeHits = 0;
            Bukkit.getScheduler().runTask(fight.plugin(), this::blink);
        }
    }

    /** Somewhere else in the arena, with the enderman's sound. */
    private void blink() {
        if (fight.ended() || doing != Skill.NONE) {
            return;
        }
        Location here = fight.entity().getLocation();
        Location to = randomSpot(fight.arenaRadius() - 6);
        to.setY(phase == 3 ? floorY(to) + HOVER : floorY(to));
        World world = here.getWorld();
        world.spawnParticle(Particle.PORTAL, here.clone().add(0, 1.5, 0), 60, 0.5, 1.2, 0.5, 0.8);
        world.playSound(here, Sound.ENTITY_ENDERMAN_TELEPORT, SoundCategory.HOSTILE, 1.6f, 0.8f);
        fight.entity().teleport(to);
        world.spawnParticle(Particle.PORTAL, to.clone().add(0, 1.5, 0), 60, 0.5, 1.2, 0.5, 0.8);
        world.playSound(to, Sound.ENTITY_ENDERMAN_TELEPORT, SoundCategory.HOSTILE, 1.6f, 0.8f);
    }

    // ---- the loop ----

    @Override
    public void tick() {
        int t = fight.ticks();
        checkPhase(t);
        tickBleeds(t);
        tickClones(t);
        vexes.removeIf(v -> !v.isValid());
        // owner 2026-12-21: from phase 2, 2 vexes every 10 s; phase 3 as before, 3 every 5 s
        if (phase >= 2 && t >= nextVex) {
            // every 15 s / 7 s (owner 2026-12-23: from phase 2 every wait but the scythe is 1 s shorter)
            nextVex = t + (phase == 2 ? 300 : 140);
            summonVexes(phase == 2 ? 2 : 3);
        }
        if (phase == 3) {
            fight.entity().setGravity(false);
        }
        groggyFx();
        int in = t - startedAt;
        switch (doing) {
            case SCYTHE -> scythe(in);
            case CLONES -> cloning(in);
            case DASH -> dash(in);
            case GRID -> grid(in);
            case HARVEST -> harvest(in);
            case GAZE -> gaze(in);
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
        removeClones(false);
        if (phase == 2) {
            gazeReady = t + 120;
            nextVex = t + 100;
        }
        if (phase == 3) {
            nextVex = t + 40;
            Location at = fight.entity().getLocation();
            at.setY(floorY(at) + HOVER);
            fight.entity().teleport(at);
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
        boolean clonesOut = clonesUp();
        if (clonesOut) {
            // owner 2026-12-21: while the copies are out, everyone stands still and nobody attacks
            face(target.getLocation());
            stand();
            return;
        }
        boolean bigOk = !afterBig;
        // owner 2026-12-21: from phase 2 the swing never came (the skills above it were always ready first).
        // After every other skill it now gets a turn: swing if in reach, else chase for up to 3 s.
        if (phase >= 2 && scytheTurn && t >= scytheReady) {
            if (near <= scytheReach() + 0.5) {
                scytheTurn = false;
                startScythe(target);
                return;
            }
            if (scytheChase < 0) {
                scytheChase = t;
            }
            if (t - scytheChase < 60) {
                move(target.getLocation());
                return;
            }
            scytheTurn = false;
        }
        if (!clonesOut && t >= harvestReady && (phase == 1 || bigOk)) {
            startHarvest(target);
        } else if (phase >= 2 && t >= gazeReady && (!clonesOut || phase == 3)) {
            startGaze();
        } else if (!clonesOut && t >= cloneReady) {
            startClones();
        } else if (!clonesOut && t >= dashReady && (phase < 3 || bigOk)) {
            if (phase == 3) {
                startGrid();
            } else {
                startDash(phase == 1 ? target : farthest());
            }
        } else if (t >= scytheReady && near <= scytheReach() + 0.5) {
            startScythe(target);
        } else if (near > scytheReach() - 1) {
            move(target.getLocation());
        } else {
            face(target.getLocation());
            stand();
        }
    }

    /** On foot in phases 1 and 2; in phase 3 it flies, 30% faster. */
    private void move(Location to) {
        if (phase < 3) {
            walkTo(to);
            return;
        }
        Location at = fight.entity().getLocation();
        Vector d = to.toVector().subtract(at.toVector()).setY(0);
        if (d.lengthSquared() < 1e-4) {
            return;
        }
        d.normalize().multiply(fight.kind.moveSpeed() * 1.3 / 20.0);
        Location next = at.clone().add(d);
        next.setY(floorY(next) + HOVER);
        next.setDirection(d);
        fight.entity().teleport(next);
        loop("walk");
    }

    private void begin(Skill skill, int focusTicks) {
        doing = skill;
        afterBig = false;
        startedAt = fight.ticks();
        focusUntil = focusTicks > 0 ? startedAt + focusTicks : -1;
        fight.entity().getPathfinder().stopPathfinding();
        fight.entity().setVelocity(new Vector(0, phase == 3 ? 0 : fight.entity().getVelocity().getY(), 0));
        stopLoop();
    }

    /** The skill now is lethal or arena-wide: the boss is stunned when it ends. */
    private boolean bigNow;

    /** Phase 2+: the swing goes next (see choose()). */
    private boolean scytheTurn;
    private int scytheChase = -1;

    private void done() {
        if (doing != Skill.SCYTHE && doing != Skill.NONE) {
            scytheTurn = true;
            scytheChase = -1;
        }
        doing = Skill.NONE;
        focusUntil = -1;
        restUntil = fight.ticks() + REST;
        if (bigNow) {
            bigNow = false;
            groggy();
            restUntil = Math.max(restUntil, groggyUntil);
        }
    }

    // ---- scythe (basic) ----

    private double scytheReach() {
        return phase == 1 ? 5 : phase == 2 ? 10 : 15;
    }

    /** 1 s, 2 s, 3 s (owner 2026-12-21). */
    private int scytheFocus() {
        return phase == 1 ? 20 : phase == 2 ? 40 : 60;
    }

    private void startScythe(Player target) {
        face(target.getLocation());
        aimAt(target.getLocation());
        yaw0 = GravekeeperBrain.yaw(dir);
        begin(Skill.SCYTHE, scytheFocus());
        sector(from, yaw0, SCYTHE_HALF, 0, scytheReach(), scytheFocus(), false);
        fight.animate("scythe_dash", AnimationIterator.Type.PLAY_ONCE, 20f / scytheFocus());
        scytheReady = fight.ticks() + cd(phase == 1 ? 3 : 2.6);
    }

    private void scythe(int in) {
        if (in == scytheFocus()) {
            fight.playSound("scythe");
            swingHit(from, dir, scytheReach(), 22, 2, true);
        }
        if (in >= scytheFocus() + 10) {
            done();
        }
    }

    /** One swing of the boss or a copy (main: the boss itself, full damage). */
    private void swingHit(Location at, Vector d, double reach, double normal, double fixed, boolean main) {
        World world = at.getWorld();
        for (int i = -3; i <= 3; i++) {
            Vector v = GravekeeperBrain.dirOf(GravekeeperBrain.yaw(d) + i * 18f);
            world.spawnParticle(Particle.SWEEP_ATTACK, at.clone().add(v.multiply(Math.min(3, reach * 0.5))).add(0, 1.2, 0), 1, 0, 0, 0, 0);
        }
        for (Player p : fight.targets()) {
            if (GravekeeperBrain.inSector(p.getLocation(), floor(at), d, SCYTHE_HALF, 0, reach)) {
                hit(p, normal, fixed);
                if (main) {
                    hitAt.put(p.getUniqueId(), fight.ticks());
                }
                if (phase == 2) {
                    bleed(p, 100, 4, false);
                }
                if (phase == 3) {
                    darkness(p, 60);
                }
            }
        }
    }

    // ---- clones ----

    private static final int CLONE_FOCUS = 20;
    private static final int CLONE_TIME = 200;
    /** The copies only stand and look (owner 2026-12-21); false brings back walking and swinging. */
    private static final boolean STILL_CLONES = true;

    private boolean clonesUp() {
        return !clones.isEmpty() && fight.ticks() < clonesUntil;
    }

    private void startClones() {
        begin(Skill.CLONES, CLONE_FOCUS);
        fight.animate("cast", AnimationIterator.Type.PLAY_ONCE, 2.2f * 20 / CLONE_FOCUS);
        fight.playSound("cast");
        cloneReady = fight.ticks() + cd(phase == 1 ? 30 : phase == 2 ? 27 : 25);
    }

    private void cloning(int in) {
        if (in == CLONE_FOCUS) {
            Location here = fight.entity().getLocation();
            World world = here.getWorld();
            world.spawnParticle(Particle.PORTAL, here.clone().add(0, 1.5, 0), 80, 0.6, 1.2, 0.6, 1.0);
            int n = phase == 1 ? 3 : 4;
            // owner 2026-12-21: they scatter to the arena's edge, one each way (4 bodies: N/E/S/W; 5: every 72 degrees)
            List<Location> spots = new ArrayList<>();
            // owner 2026-12-21: halfway from the middle to the wall (the edge was too far)
            double edge = fight.arenaRadius() / 2.0;
            double turn = n + 1 == 4 ? 0 : ThreadLocalRandom.current().nextDouble(Math.PI * 2);
            for (int i = 0; i <= n; i++) {
                double a = turn + Math.PI * 2 * i / (n + 1);
                Location at = fight.center.clone().add(Math.cos(a) * edge, 0, Math.sin(a) * edge);
                at.setY(phase == 3 ? floorY(at) + HOVER : floorY(at));
                spots.add(at);
            }
            java.util.Collections.shuffle(spots);
            fight.entity().teleport(spots.remove(0));
            for (Location at : spots) {
                spawnClone(at);
            }
            fight.playSound("clone_appear");
            clonesUntil = fight.ticks() + CLONE_TIME;
            meleeHits = 0;
        }
        if (in >= CLONE_FOCUS + 6) {
            done();
        }
    }

    private void spawnClone(Location at) {
        World world = at.getWorld();
        Husk h = world.spawn(at, Husk.class, c -> {
            c.addScoreboardTag(CLONE_TAG);
            c.addScoreboardTag(BossHitBoxes.KIND_TAG + BossKind.VOID_HUNTER.id());
            c.setSilent(true);
            c.setVisualFire(net.kyori.adventure.util.TriState.FALSE);
            c.setPersistent(false);
            c.setRemoveWhenFarAway(false);
            c.setShouldBurnInDay(false);
            c.setAdult();
            c.setAI(false);
            c.setGravity(false);
            c.setCanPickupItems(false);
            c.getEquipment().clear();
            c.getAttribute(Attribute.MAX_HEALTH).setBaseValue(CLONE_HEALTH);
            c.setHealth(CLONE_HEALTH);
        });
        EntityTracker tr = BetterModel.model(fight.kind.id()).map(r -> r.getOrCreate(BukkitAdapter.adapt(h))).orElse(null);
        if (tr == null) {
            h.remove();
            return;
        }
        tr.animate(STILL_CLONES ? "idle" : "walk", AnimationModifier.builder().type(AnimationIterator.Type.LOOP).speed(STILL_CLONES ? 1f : 1.5f).start(2).end(2).build());
        Clone c = new Clone(h, tr);
        c.readyAt = fight.ticks() + 20 + ThreadLocalRandom.current().nextInt(20);
        clones.add(c);
        world.spawnParticle(Particle.PORTAL, at.clone().add(0, 1.5, 0), 40, 0.4, 1, 0.4, 0.5);
    }

    private Clone cloneOf(Entity e) {
        for (Clone c : clones) {
            if (c.body.equals(e)) {
                return c;
            }
        }
        return null;
    }

    /** The copies walk to the nearest player and swing like the boss; the boss heals meanwhile. */
    private void tickClones(int t) {
        if (clones.isEmpty()) {
            return;
        }
        if (t >= clonesUntil) {
            removeClones(true);
            return;
        }
        if (t % 20 == 0 && t - realHitAt >= 40) {
            double share = phase == 1 ? 0.002 : phase == 2 ? 0.0008 : 0.0016;
            fight.heal(fight.maxHealth() * share);
            if (t % 40 == 0) {
                fight.playSound("heal", fight.entity().getLocation(), 1f, 0.8f);
            }
        }
        for (Clone c : new ArrayList<>(clones)) {
            if (!c.body.isValid()) {
                dropClone(c);
                continue;
            }
            BossHitBoxes.douse(c.body);
            Location at = c.body.getLocation();
            Player near = nearestTo(at);
            if (near != null && t % 5 == 0) {
                Location look = at.clone();
                look.setDirection(near.getLocation().toVector().subtract(at.toVector()).setY(0));
                c.body.setRotation(look.getYaw(), 0);
            }
            if (STILL_CLONES) {
                continue;
            }
            if (c.swingAt >= 0) {
                if (t - c.swingAt == scytheFocus()) {
                    at.getWorld().playSound(at, "pyundlekit:boss.vh_scythe", SoundCategory.HOSTILE, 1.2f, 1.05f);
                    swingHit(c.swingFrom, c.swingDir, scytheReach(), phase == 3 ? 22 : 11, phase == 3 ? 2 : 1, false);
                }
                if (t - c.swingAt >= scytheFocus() + 10) {
                    c.swingAt = -1;
                    c.readyAt = t + cd(phase == 1 ? 3 : 2.6);
                }
                continue;
            }
            Player p = nearestTo(at);
            if (p == null) {
                continue;
            }
            Vector d = p.getLocation().toVector().subtract(at.toVector()).setY(0);
            double dist = d.length();
            if (dist <= scytheReach() - 0.5 && t >= c.readyAt) {
                c.swingAt = t;
                c.swingFrom = at.clone();
                c.swingDir = d.normalize();
                sector(at, GravekeeperBrain.yaw(c.swingDir), SCYTHE_HALF, 0, scytheReach(), scytheFocus(), false);
                c.tracker.animate("scythe_dash", AnimationModifier.builder().type(AnimationIterator.Type.PLAY_ONCE)
                    .speed(20f / scytheFocus()).start(2).end(2).build());
                continue;
            }
            if (dist > 2.5) {
                Vector step = d.normalize().multiply(fight.kind.moveSpeed() * (phase == 3 ? 1.3 : 1.0) / 20.0);
                Location next = at.clone().add(step);
                next.setY(phase == 3 ? floorY(next) + HOVER : floorY(next));
                next.setDirection(step);
                c.body.teleport(next);
            }
        }
    }

    /** Three hits: it breaks. Phase 2 it blows up; phase 3 it takes the one who broke it along. */
    private void breakClone(Clone c, Player breaker) {
        Location at = c.body.getLocation();
        World world = at.getWorld();
        world.spawnParticle(Particle.REVERSE_PORTAL, at.clone().add(0, 1.5, 0), 60, 0.8, 1.2, 0.8, 0.1);
        fight.playSound("clone_break", at, 1f);
        if (phase == 2) {
            fight.playSound("clone_boom", at, 1f);
            world.spawnParticle(Particle.EXPLOSION, at.clone().add(0, 1.5, 0), 3, 0.6, 0.8, 0.6, 0);
            for (Player p : fight.targets()) {
                if (p.getLocation().distance(at) <= 3.5) {
                    hit(p, 14, 1.5);
                }
            }
        } else if (phase == 3) {
            fight.log("clone broken by %s: instant death", breaker.getName());
            fight.pierceHit(breaker, KILL);
        }
        dropClone(c);
    }

    private void dropClone(Clone c) {
        clones.remove(c);
        if (c.tracker != null && !c.tracker.isClosed()) {
            c.tracker.close();
        }
        c.body.remove();
    }

    private void removeClones(boolean fade) {
        for (Clone c : new ArrayList<>(clones)) {
            if (fade && c.body.isValid()) {
                c.body.getWorld().spawnParticle(Particle.PORTAL, c.body.getLocation().add(0, 1.5, 0), 30, 0.4, 1, 0.4, 0.5);
            }
            dropClone(c);
        }
        clonesUntil = -1;
    }

    // ---- void dash ----

    /** The warning before each dash: 1 s in phase 1, 0.8 s in phase 2 (owner 2026-12-21). */
    private int dashWarn() {
        return phase == 1 ? 20 : 16;
    }
    private static final int DASH_RUN = 6;

    private int dashTimes() {
        return phase == 1 ? 1 : 6;
    }

    private void startDash(Player target) {
        count = 0;
        begin(Skill.DASH, dashWarn());
        aimDash(target, dashWarn());
        dashReady = fight.ticks() + cd(phase == 1 ? 12 : 17);
    }

    private void aimDash(Player target, int warn) {
        if (target != null) {
            face(target.getLocation());
            aimAt(target.getLocation());
        } else {
            aimAt(fight.entity().getLocation().add(fight.entity().getLocation().getDirection()));
        }
        from = floor(fight.entity().getLocation());
        length = phase == 1 ? Math.min(20, Math.max(4, reachToWall() - 2)) : Math.max(4, reachToWall() - 2);
        yaw0 = GravekeeperBrain.yaw(dir);
        line(from, yaw0, 1.2, length, warn, false);
        struck.clear();
    }

    private void dash(int in) {
        int first = dashWarn() + DASH_RUN;
        int warn;
        int local;
        if (in < first) {
            warn = dashWarn();
            local = in;
        } else {
            int k = (in - first) / (dashWarn() + DASH_RUN) + 1;
            local = (in - first) % (dashWarn() + DASH_RUN);
            warn = dashWarn();
            if (k >= dashTimes()) {
                if (in >= first + (dashTimes() - 1) * (dashWarn() + DASH_RUN) + 8) {
                    done();
                }
                return;
            }
            if (local == 0) {
                aimDash(farthest(), dashWarn());
            }
        }
        if (local < warn) {
            if (local % 4 == 0) {
                Location body = fight.entity().getLocation().add(0, 1.5, 0);
                body.getWorld().spawnParticle(Particle.DUST, body, 8, 0.4, 0.8, 0.4, 0, PURPLE);
            }
            return;
        }
        int s = local - warn;
        if (s == 0) {
            fight.playSound("dash");
            fight.animate("scythe_dash", AnimationIterator.Type.PLAY_ONCE, 2f);
        }
        double f = (s + 1) / (double) DASH_RUN;
        Location at = from.clone().add(dir.clone().multiply(length * f));
        at.setY(phase == 3 ? floorY(at) + HOVER : floorY(at));
        at.setDirection(dir);
        fight.entity().teleport(at);
        at.getWorld().spawnParticle(Particle.REVERSE_PORTAL, at.clone().add(0, 1.2, 0), 12, 0.4, 0.6, 0.4, 0.02);
        for (Player p : fight.targets()) {
            if (struck.contains(p.getUniqueId())) {
                continue;
            }
            Vector to = p.getLocation().toVector().subtract(from.toVector()).setY(0);
            double along = to.dot(dir);
            double side = to.clone().subtract(dir.clone().multiply(along)).length();
            if (along >= -0.5 && along <= length * f + 0.8 && side <= 1.5 && p.getLocation().getY() - floorY(p.getLocation()) < 3) {
                struck.add(p.getUniqueId());
                hit(p, 20, 2);
                darkness(p, 80);
            }
        }
    }

    // ---- phase 3: odd or even rows ----

    /** The first cut shows for 2 s, the next five for 1.5 s each (owner 2026-12-21: six cuts, 2-block stripes). */
    private static final int GRID_FIRST = 40;
    private static final int GRID_AGAIN = 30;
    private static final int GRID_CUTS = 6;

    private void startGrid() {
        begin(Skill.GRID, GRID_FIRST + (GRID_CUTS - 1) * GRID_AGAIN);
        bigNow = true;
        fight.animate("cast", AnimationIterator.Type.PLAY_ONCE, 2.2f * 20 / GRID_FIRST);
        rows = ThreadLocalRandom.current().nextBoolean();
        showGrid(GRID_FIRST);
        dashReady = fight.ticks() + cd(19);
    }

    /** Every other 2-block stripe of rows (or columns) of the arena, by block coordinate; which ones at random. */
    private void showGrid(int warn) {
        parity = ThreadLocalRandom.current().nextInt(2);
        double r = fight.arenaRadius();
        double c = rows ? fight.center.getZ() : fight.center.getX();
        for (int i = (int) Math.floor(c - r) - 1; i <= (int) Math.ceil(c + r); i++) {
            if (Math.floorMod(i, 2) != 0 || Math.floorMod(Math.floorDiv(i, 2), 2) != parity) {
                continue;
            }
            double off = i + 1 - c;
            if (Math.abs(off) >= r) {
                continue;
            }
            double half = Math.sqrt(r * r - off * off);
            Location start = fight.center.clone();
            float yaw;
            if (rows) {
                start.add(-half, 0, off);
                yaw = -90; // toward +x
            } else {
                start.add(off, 0, -half);
                yaw = 0; // toward +z
            }
            line(start, yaw, 1.0, half * 2, warn, false);
        }
    }

    private boolean inStripe(Location at) {
        int i = rows ? at.getBlockZ() : at.getBlockX();
        return Math.floorMod(Math.floorDiv(i, 2), 2) == parity;
    }

    private void grid(int in) {
        int k = in < GRID_FIRST ? -1 : (in - GRID_FIRST) / GRID_AGAIN;
        if (k >= 0 && k < GRID_CUTS && (in - GRID_FIRST) % GRID_AGAIN == 0) {
            fight.playSound("grid_slash", fight.entity().getLocation(), 1f);
            fight.animate("scythe_dash", AnimationIterator.Type.PLAY_ONCE, 2f);
            shake(0.8, 14);
            for (Player p : fight.targets()) {
                if (inStripe(p.getLocation())) {
                    hit(p, 26, 3);
                    darkness(p, 60);
                }
            }
            if (k + 1 < GRID_CUTS) {
                // the next cut turns: rows, then columns, and so on
                rows = !rows;
                showGrid(GRID_AGAIN);
            }
        }
        if (in >= GRID_FIRST + (GRID_CUTS - 1) * GRID_AGAIN + 12) {
            done();
        }
    }

    // ---- life harvest ----

    /** Half the cone: 120 degrees (owner 2026-12-21, was 150). */
    private static final double HARVEST_HALF = 60;
    /** This harvest's warning in phases 1 and 2 (see harvestWarn()). */
    private int harvestTicks = 110;

    /** Phases 1, 2: harvestTicks; phase 3: 3.6 s each (owner 2026-12-21, was 3.5). */
    private int harvestFocus() {
        return phase == 3 ? 72 : harvestTicks;
    }

    /**
     * Owner 2026-12-21: the warning follows how much of the floor the cone covers (it is small by a wall):
     * 3 s + 5 s x share, so half the floor is 5.5 s, kept within 3-7 s.
     */
    private int harvestWarn() {
        double r = fight.arenaRadius();
        Location c = fight.center;
        int all = 0;
        int in = 0;
        for (int dx = (int) -r; dx <= r; dx++) {
            for (int dz = (int) -r; dz <= r; dz++) {
                if (dx * dx + dz * dz > r * r) {
                    continue;
                }
                all++;
                Location at = new Location(c.getWorld(), c.getBlockX() + dx + 0.5, from.getY(), c.getBlockZ() + dz + 0.5);
                if (GravekeeperBrain.inSector(at, floor(from), dir, HARVEST_HALF, 0, reach())) {
                    in++;
                }
            }
        }
        double share = all == 0 ? 0.5 : in / (double) all;
        return (int) Math.round(20 * Math.max(3, Math.min(7, 3 + 5 * share)));
    }

    private void startHarvest(Player target) {
        face(target.getLocation());
        aimAt(target.getLocation());
        yaw0 = GravekeeperBrain.yaw(dir);
        count = 0;
        if (phase < 3) {
            harvestTicks = harvestWarn();
        }
        int focus = harvestFocus();
        begin(Skill.HARVEST, phase == 3 ? focus * 3 : focus);
        bigNow = phase >= 2;
        harvestArea(focus);
        harvestReady = fight.ticks() + cd(phase == 1 ? 24 : phase == 2 ? 25 : 29);
    }

    private void harvestArea(int focus) {
        fight.playSound("harvest_charge");
        fight.animate("cast", AnimationIterator.Type.PLAY_ONCE, 2.2f * 20 / focus);
        if (phase == 3) {
            pickSafeCells();
            cells(focus);
        } else {
            sector(from, yaw0, HARVEST_HALF, 0, reach(), focus, phase == 2);
        }
    }

    private void harvest(int in) {
        int focus = harvestFocus();
        int times = phase == 3 ? 3 : 1;
        int k = in / focus;
        int local = in % focus;
        if (k > 0 && local == 0 && k <= times) {
            fight.playSound("harvest");
            fight.animate("scythe_dash", AnimationIterator.Type.PLAY_ONCE, 2f);
            shake(phase == 1 ? 0.6 : 1.2, 14);
            for (Player p : fight.targets()) {
                if (phase == 3) {
                    if (!inSafeCell(p.getLocation())) {
                        fight.pierceHit(p, KILL);
                    }
                } else if (GravekeeperBrain.inSector(p.getLocation(), floor(from), dir, HARVEST_HALF, 0, reach())) {
                    if (phase == 1) {
                        hit(p, 26, 3);
                        bleed(p, 200, 0.3, true);
                    } else {
                        fight.pierceHit(p, KILL);
                    }
                }
            }
            if (k < times) {
                harvestArea(focus);
            }
        }
        if (in >= focus * times + 12) {
            done();
        }
    }

    /** Ten 1x1 cells: one 3 to 7 blocks from each player, the rest anywhere, at least 3 apart. */
    private void pickSafeCells() {
        safeCells.clear();
        ThreadLocalRandom random = ThreadLocalRandom.current();
        for (Player p : fight.targets()) {
            for (int tries = 0; tries < 20 && safeCells.size() < cellCount(); tries++) {
                double a = random.nextDouble(Math.PI * 2);
                double d = random.nextDouble(3, 7);
                int x = (int) Math.floor(p.getLocation().getX() + Math.cos(a) * d);
                int z = (int) Math.floor(p.getLocation().getZ() + Math.sin(a) * d);
                if (cellFits(x, z)) {
                    safeCells.add(new int[] {x, z});
                    break;
                }
            }
        }
        for (int tries = 0; tries < 200 && safeCells.size() < cellCount(); tries++) {
            Location at = randomSpot(fight.arenaRadius() - 3);
            int x = at.getBlockX();
            int z = at.getBlockZ();
            if (cellFits(x, z)) {
                safeCells.add(new int[] {x, z});
            }
        }
    }

    /** 6 cells and one more for each player in the fight, each 2x2 (owner 2026-12-21). */
    private int cellCount() {
        return 6 + fight.targets().size();
    }

    private static final int CELL = 2;

    private boolean cellFits(int x, int z) {
        if (Math.hypot(x + CELL / 2.0 - fight.center.getX(), z + CELL / 2.0 - fight.center.getZ()) > fight.arenaRadius() - 3) {
            return false;
        }
        for (int[] c : safeCells) {
            if (Math.abs(c[0] - x) < CELL + 2 && Math.abs(c[1] - z) < CELL + 2) {
                return false;
            }
        }
        return true;
    }

    private boolean inSafeCell(Location at) {
        int x = at.getBlockX();
        int z = at.getBlockZ();
        for (int[] c : safeCells) {
            if (x >= c[0] && x < c[0] + CELL && z >= c[1] && z < c[1] + CELL) {
                return true;
            }
        }
        return false;
    }

    // ---- the true gaze (phase 2 on; FF14's look-away) ----

    private static final int GAZE_FOCUS = 40;
    private static final double GAZE_CONE = 60;

    private void startGaze() {
        begin(Skill.GAZE, GAZE_FOCUS);
        fight.animate("cast", AnimationIterator.Type.PLAY_ONCE, 2.2f * 20 / GAZE_FOCUS);
        fight.playSound("cast", fight.entity().getLocation(), 0.7f);
        gazeReady = fight.ticks() + cd(phase == 2 ? 21 : 17);
        if (gazeReady == fight.ticks()) {
            gazeReady++;
        }
    }

    /** The eyes: the boss, and in phase 3 every clone too. */
    private List<Location> eyes() {
        List<Location> list = new ArrayList<>();
        list.add(eyeOf(fight.entity()));
        if (phase == 3) {
            for (Clone c : clones) {
                if (c.body.isValid()) {
                    list.add(eyeOf(c.body));
                }
            }
        }
        return list;
    }

    /** Where the big eye is drawn: above the head, a little in front (owner 2026-12-21: the eye could not be seen). */
    private Location eyeOf(Entity body) {
        Location at = body.getLocation();
        Vector front = GravekeeperBrain.dirOf(at.getYaw());
        return at.clone().add(0, fight.kind.hitHeight() + 1.6, 0).add(front.multiply(0.3));
    }

    private static final Particle.DustOptions EYE_LINE = new Particle.DustOptions(Color.fromRGB(205, 120, 255), 1.1f);
    private static final Particle.DustOptions EYE_IRIS = new Particle.DustOptions(Color.fromRGB(170, 40, 255), 1.4f);
    private static final Particle.DustOptions EYE_PUPIL = new Particle.DustOptions(Color.fromRGB(20, 0, 30), 1.6f);

    /**
     * A big eye, drawn for each player facing them: the lids open from a slit as it charges, the iris fills in. Sent
     * per player so it never shows edge-on.
     */
    private void drawEye(Location c, double fill) {
        for (Player p : fight.targets()) {
            Vector to = p.getEyeLocation().toVector().subtract(c.toVector()).setY(0);
            if (to.lengthSquared() < 1e-4) {
                continue;
            }
            to.normalize();
            drawEye(p, c, new Vector(-to.getZ(), 0, to.getX()), fill);
        }
    }

    private void drawEye(Player viewer, Location c, Vector side, double fill) {
        double w = 1.5;
        double h = 0.08 + 0.62 * fill;
        for (double u = -1; u <= 1.001; u += 0.1) {
            double y = h * (1 - u * u);
            Location base = c.clone().add(side.clone().multiply(u * w));
            viewer.spawnParticle(Particle.DUST, base.clone().add(0, y, 0), 1, 0, 0, 0, 0, EYE_LINE);
            viewer.spawnParticle(Particle.DUST, base.clone().add(0, -y, 0), 1, 0, 0, 0, 0, EYE_LINE);
        }
        double r = Math.min(0.5, h - 0.05);
        for (double rr = 0.12; rr <= r; rr += 0.13) {
            int n = (int) Math.max(6, rr * 40);
            for (int i = 0; i < n; i++) {
                double a = Math.PI * 2 * i / n;
                Location at = c.clone().add(side.clone().multiply(Math.cos(a) * rr)).add(0, Math.sin(a) * rr, 0);
                viewer.spawnParticle(Particle.DUST, at, 1, 0, 0, 0, 0, EYE_IRIS);
            }
        }
        viewer.spawnParticle(Particle.DUST, c, 3, 0.04, 0.04, 0.04, 0, EYE_PUPIL);
    }

    /** 2 s of purple filling the eyes, then a flash: whoever looks at an eye then is blinded 5 s and hit. */
    private void gaze(int in) {
        if (in < GAZE_FOCUS && in % 2 == 0) {
            double fill = Math.min(1, (in + 2) / (double) GAZE_FOCUS);
            List<Entity> bodies = new ArrayList<>();
            bodies.add(fight.entity());
            if (phase == 3) {
                for (Clone c : clones) {
                    if (c.body.isValid()) {
                        bodies.add(c.body);
                    }
                }
            }
            for (Entity b : bodies) {
                drawEye(eyeOf(b), fill);
            }
            for (Location eye : eyes()) {
                if (in % 10 == 0) {
                    eye.getWorld().spawnParticle(Particle.REVERSE_PORTAL, eye, 6, 0.3, 0.3, 0.3, 0.02);
                }
            }
        }
        if (in == GAZE_FOCUS) {
            List<Location> eyes = eyes();
            for (Location eye : eyes) {
                eye.getWorld().spawnParticle(Particle.FLASH, eye, 1, 0, 0, 0, 0, Color.fromRGB(170, 70, 255));
                eye.getWorld().playSound(eye, "pyundlekit:boss.vh_blind", SoundCategory.HOSTILE, 1.4f, 0.8f);
            }
            for (Player p : fight.targets()) {
                if (lookingAtAny(p, eyes)) {
                    fight.log("gaze: %s looked", p.getName());
                    hit(p, 22, 2);
                    fight.darken(p, 100);
                }
            }
        }
        if (in >= GAZE_FOCUS + 10) {
            done();
        }
    }

    private static boolean lookingAtAny(Player p, List<Location> eyes) {
        Location head = p.getEyeLocation();
        Vector look = head.getDirection();
        for (Location eye : eyes) {
            Vector to = eye.toVector().subtract(head.toVector());
            if (to.lengthSquared() < 1e-6 || Math.toDegrees(look.angle(to)) <= GAZE_CONE) {
                return true;
            }
        }
        return false;
    }

    // ---- phase 3: vexes ----

    /** At most 3 vexes a player (owner 2026-12-21), under the shared minion cap. */
    private int vexCap() {
        // owner 2026-12-21: two a player in phase 2, three in phase 3
        return Math.min(fight.minionCap(), (phase == 2 ? 2 : 3) * Math.max(1, fight.targets().size()));
    }

    private void summonVexes(int count) {
        if (vexes.size() >= vexCap()) {
            return;
        }
        Location here = fight.entity().getLocation();
        fight.playSound("vex_summon", here, 1f);
        for (int i = 0; i < count && vexes.size() < vexCap(); i++) {
            double a = ThreadLocalRandom.current().nextDouble(Math.PI * 2);
            Location at = here.clone().add(Math.cos(a) * 2, 2, Math.sin(a) * 2);
            Vex v = here.getWorld().spawn(at, Vex.class, x -> {
                x.addScoreboardTag(MINION_TAG);
                x.setPersistent(false);
            });
            Player target = nearestTo(at);
            if (target != null) {
                v.setTarget(target);
            }
            vexes.add(v);
        }
    }

    // ---- bleeds and darkness ----

    /** perSecond for ticks; fixed: through armour (the harvest's 0.3), else an ordinary hit (the phase 2 scythe's 4). */
    private void bleed(Player p, int ticks, double perSecond, boolean fixed) {
        bleeds.put(p.getUniqueId(), new int[] {fight.ticks() + ticks, (int) Math.round(perSecond * 100), fixed ? 1 : 0});
        bleedIcon(p, ticks);
    }

    /** The 출혈 icon in the client's effect row and list (#36 bleed mock). */
    private void bleedIcon(Player p, int ticks) {
        JsonObject m = new JsonObject();
        m.addProperty("a", "bleed");
        m.addProperty("ticks", ticks);
        fight.fxTo(p, m);
    }

    private void tickBleeds(int t) {
        if (bleeds.isEmpty() || t % 20 != 0) {
            return;
        }
        for (var it = bleeds.entrySet().iterator(); it.hasNext(); ) {
            var e = it.next();
            int[] b = e.getValue();
            Player p = Bukkit.getPlayer(e.getKey());
            if (p == null || t >= b[0] || !fight.targets().contains(p)) {
                it.remove();
                if (p != null) {
                    bleedIcon(p, 0);
                }
                continue;
            }
            double amount = b[1] / 100.0;
            if (b[2] == 1) {
                fight.pierceHit(p, amount);
            } else {
                fight.meleeHit(p, amount);
            }
            p.getWorld().spawnParticle(Particle.BLOCK, p.getLocation().add(0, 1, 0), 8, 0.2, 0.3, 0.2, 0,
                org.bukkit.Material.REDSTONE_BLOCK.createBlockData());
        }
    }

    private void darkness(Player p, int ticks) {
        PotionEffect now = p.getPotionEffect(PotionEffectType.DARKNESS);
        if (now == null || now.getDuration() < ticks) {
            p.addPotionEffect(new PotionEffect(PotionEffectType.DARKNESS, ticks, 0, false, false, true));
            if (now == null) {
                p.playSound(p.getLocation(), "pyundlekit:boss.vh_blind", SoundCategory.HOSTILE, 1f, 1f);
            }
        }
    }

    // ---- client effects ----

    private static int fxCounter = 2 << 20;

    private void sector(Location c, float yaw, double half, double r0, double r1, int ticks, boolean kill) {
        JsonObject m = new JsonObject();
        m.addProperty("a", "area");
        m.addProperty("id", ++fxCounter);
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
    }

    private void line(Location c, float yaw, double half, double length, int ticks, boolean kill) {
        JsonObject m = new JsonObject();
        m.addProperty("a", "area");
        m.addProperty("id", ++fxCounter);
        m.addProperty("shape", "line");
        m.addProperty("x", c.getX());
        m.addProperty("y", floorY(c));
        m.addProperty("z", c.getZ());
        m.addProperty("yaw", yaw);
        m.addProperty("half", half);
        m.addProperty("r0", 0);
        m.addProperty("r1", length);
        m.addProperty("clip", fight.arenaRadius() + 0.5);
        m.addProperty("cx", fight.center.getX());
        m.addProperty("cz", fight.center.getZ());
        m.addProperty("ticks", ticks);
        m.addProperty("kill", kill);
        fight.fx(m);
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
            a.add(CELL);
            list.add(a);
        }
        m.add("cells", list);
        m.addProperty("ticks", ticks);
        m.addProperty("kill", true);
        fight.fx(m);
    }

    private void shake(double power, int ticks) {
        JsonObject m = new JsonObject();
        m.addProperty("a", "shake");
        m.addProperty("power", power);
        m.addProperty("ticks", ticks);
        fight.fx(m);
    }

    // ---- helpers ----

    private double floorY(Location at) {
        return ArenaWorld.is(at.getWorld()) ? ArenaWorld.FLOOR_Y : at.getY();
    }

    private Location floor(Location at) {
        Location g = at.clone();
        g.setY(floorY(at));
        return g;
    }

    private void hit(Player p, double normal, double fixed) {
        fight.meleeHit(p, normal);
        if (fixed > 0 && !p.isDead()) {
            fight.pierceHit(p, fixed);
        }
    }

    private double reach() {
        return fight.arenaRadius() * 2.2;
    }

    private double reachToWall() {
        Vector o = from.toVector().subtract(fight.center.toVector()).setY(0);
        double b = o.dot(dir);
        double c = o.lengthSquared() - fight.arenaRadius() * fight.arenaRadius();
        double disc = b * b - c;
        return disc < 0 ? 0 : Math.min(reach(), -b + Math.sqrt(disc));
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

    /** The nearest player; in phase 3 the ones it hit in the last 6 s come last. */
    private Player target() {
        Player best = null;
        double bestD = Double.MAX_VALUE;
        for (Player p : fight.targets()) {
            double d = horizontalTo(p);
            Integer at = hitAt.get(p.getUniqueId());
            if (phase == 3 && at != null && fight.ticks() - at < 120) {
                d += 1000;
            }
            if (d < bestD) {
                bestD = d;
                best = p;
            }
        }
        return best;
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

    @Override
    public void onEnd(BossFight.End end) {
        if (Bukkit.isPrimaryThread()) {
            removeClones(true);
            for (java.util.UUID id : bleeds.keySet()) {
                Player p = Bukkit.getPlayer(id);
                if (p != null) {
                    bleedIcon(p, 0);
                }
            }
        }
        bleeds.clear();
        for (Vex v : vexes) {
            if (v.isValid()) {
                v.remove();
            }
        }
        vexes.clear();
        bleeds.clear();
        HandlerList.unregisterAll(listener);
    }

    /** Skill names for /pyundle boss skill. */
    static final List<String> SKILLS = List.of("scythe", "clones", "dash", "grid", "harvest", "gaze");

    @Override
    public boolean force(String skill) {
        int t = fight.ticks();
        int later = t + 20 * 20;
        if (!SKILLS.contains(skill)) {
            return false;
        }
        scytheReady = skill.equals("scythe") ? t : later;
        cloneReady = skill.equals("clones") ? t : later;
        dashReady = skill.equals("dash") || skill.equals("grid") ? t : later;
        harvestReady = skill.equals("harvest") ? t : later;
        gazeReady = skill.equals("gaze") ? t : later;
        restUntil = t;
        return true;
    }

    /** Test hook: the phase now (1-3). */
    int phaseNow() {
        return phase;
    }
}
