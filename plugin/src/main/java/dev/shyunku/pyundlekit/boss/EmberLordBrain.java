package dev.shyunku.pyundlekit.boss;

import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import kr.toxicity.model.api.animation.AnimationIterator;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.LargeFireball;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.entity.ProjectileHitEvent;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.joml.AxisAngle4f;
import org.joml.Vector3f;

/**
 * The Ember Lord, plan 3 (docs/tasks/0036.md "잿불 골렘", numbers in docs/tasks/0036-numbers.md). Phases at 70% and
 * 35% health, never back. Every hit taken is cut 15/20/25%; a hit on the open weak point (the core) is not cut and
 * does +30%. The core opens for 2 s after each skill (the next skill shuts it) and, every third skill, for 8/7/6 s.
 * <ul>
 * <li>ground slam (basic): a small hit around it, no warning; then a wider one with 0.4 s warning; in phase 3 a
 * slice turning clockwise 20 degrees 18 times with a push;</li>
 * <li>hellfire: after 1.5 s it throws 10/20/30 fireballs over 10 s at the player it looks at; in phase 3 each leaves
 * a burning patch for 10 s;</li>
 * <li>death's gaze: a straight strip along the ground toward the target, slow then fast, sets fire and burns; then
 * two wide, 5 and 10 times, and in phase 3 the fire stays on the player;</li>
 * <li>magma throw (phase 1): for 10 s a lump every 0.5 s at a player and at a random spot; the lump turns into a
 * lava patch 2 s after landing, gone 10 s later;</li>
 * <li>magma pillar (phases 2, 3): 6 s looking up while lava falls from the ceiling every 2 s (1 s) and sinks into a
 * one-block pit that stays; not used once 6% (12%) of the floor is lava;</li>
 * <li>phase 3 entry: 6 s focus, then everything within 12 blocks dies; from then on it leaves fire where it walks;</li>
 * <li>flame leap (phase 3): it jumps onto a marked circle; dead inside 5, hit and thrown up inside 10.</li>
 * </ul>
 * Focus (the attack area shown, the boss standing still) makes it immune. Fire and lava never hurt it.
 */
public final class EmberLordBrain extends SimpleBrain {
    private static final String FIREBALL_TAG = "pyundle_el_fireball";
    private static final Particle.DustOptions EMBER = new Particle.DustOptions(Color.fromRGB(255, 110, 20), 1.4f);
    private static final BlockData LAVA = Material.LAVA.createBlockData();
    private static final BlockData FIRE = Material.FIRE.createBlockData();
    private static final double[] TAKEN = {0.85, 0.80, 0.75};
    private static final double WEAK = 1.3;
    private static final int[] LONG_OPEN = {160, 140, 120};
    private static final int REST = 24;
    private static final double KILL = 1000;
    /** core_open 2.6 s, then core_hold loops, core_close 1.2 s (the plate shuts 0.8 s into it). */
    private static final int CORE_OPEN = 52;
    private static final int CORE_CLOSE = 24;

    private enum Skill { NONE, SLAM, SWEEP, FIREBALL, GAZE, THROW, PILLAR, NOVA, LEAP, CORE, WAVE }

    private int phase = 1;
    private Skill doing = Skill.NONE;
    private int startedAt;
    private int restUntil;
    private int focusUntil = -1;
    private boolean novaDue;
    private boolean walkFire;

    private int slamReady;
    private int fireballReady = 10 * 20;
    private int gazeReady = 6 * 20;
    private int throwReady = 4 * 20;
    private int pillarReady = Integer.MAX_VALUE;
    private int leapReady = Integer.MAX_VALUE;
    private int waveReady = Integer.MAX_VALUE;

    // the weak point
    private int skillsDone;
    private int weakUntil = -1;
    private int coreHold;
    private int lastWeakSound = -100;

    // the skill now
    private Location from;
    private Vector dir;
    private float yaw0;
    private UUID aimed;
    private int count;
    private Location leapFrom;
    private Location leapTo;
    private final List<Location> marks = new ArrayList<>();
    private final Set<UUID> struck = new HashSet<>();

    private final List<LargeFireball> fireballs = new ArrayList<>();
    private final List<Lump> lumps = new ArrayList<>();
    private final List<Patch> patches = new ArrayList<>();
    private final List<Aura> auras = new ArrayList<>();
    private final Map<Block, Integer> fires = new HashMap<>();
    /** Floor blocks the pillars turned to lava; they stay for the fight. */
    private final Set<Block> pillarLava = new HashSet<>();
    private Location lastFireAt;
    private final Listener listener;

    private record Lump(BlockDisplay display, Location start, Location end, int startTick, int landTick) {
    }

    /** A landed lump: magma for 2 s, then lava for 10 s, then the floor again. */
    private record Patch(Location at, BlockDisplay display, int lavaAt, int endAt, Map<Block, BlockData> before) {
    }

    /** Phase 3 fireball patches: 0.5 piercing a second for 10 s. */
    private record Aura(Location at, int endAt) {
    }

    public EmberLordBrain(BossFight fight) {
        super(fight, "fist_slam", 1.32, 3.4, 12, 3.5);
        listener = new Listener() {
            @EventHandler(priority = EventPriority.HIGHEST)
            public void onFireballHit(ProjectileHitEvent event) {
                if (event.getEntity() instanceof LargeFireball ball && fireballs.contains(ball)) {
                    event.setCancelled(true);
                    if (event.getHitEntity() != null && event.getHitEntity().equals(fight.entity())) {
                        if (ball.getShooter() instanceof Player by) {
                            // knocked back into the boss: the core opens for 2 s
                            reflected(ball, by);
                        }
                        return; // otherwise it flies out of its own body
                    }
                    boom(ball.getLocation());
                    ball.remove();
                    fireballs.remove(ball);
                }
            }

            @EventHandler(priority = EventPriority.HIGHEST)
            public void onFireballExplode(EntityExplodeEvent event) {
                if (event.getEntity().getScoreboardTags().contains(FIREBALL_TAG)) {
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

    // ---- the loop ----

    @Override
    public void tick() {
        int t = fight.ticks();
        checkPhase(t);
        tickFireballs(t);
        tickLumps(t);
        tickPatches(t);
        tickAuras(t);
        tickFires(t);
        tickWeak(t);
        if (walkFire && t % 4 == 0) {
            trailFire();
        }
        groggyFx();
        int in = t - startedAt;
        switch (doing) {
            case SLAM -> slam(in);
            case SWEEP -> sweep(in);
            case FIREBALL -> fireball(in);
            case GAZE -> gaze(in);
            case THROW -> magmaThrow(in);
            case PILLAR -> pillar(in);
            case NOVA -> nova(in);
            case LEAP -> leap(in);
            case WAVE -> wave(in);
            case CORE -> core(in);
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
        throwReady = Integer.MAX_VALUE;
        if (phase == 2) {
            pillarReady = t + cd(8);
        } else {
            novaDue = true;
            pillarReady = t + cd(14);
            leapReady = t + cd(10);
            waveReady = t + cd(16);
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
        if (novaDue) {
            startNova();
        } else if (phase == 3 && t >= leapReady && !afterBig) {
            startLeap(target);
        } else if (phase == 3 && t >= waveReady) {
            startWave();
        } else if (phase >= 2 && t >= pillarReady && !lavaFull()) {
            startPillar();
        } else if (phase == 1 && t >= throwReady) {
            startThrow(target);
        } else if (t >= gazeReady) {
            startGaze(target);
        } else if (t >= fireballReady) {
            startFireball(target);
        } else if (t >= slamReady && near <= slamReach() + 0.5) {
            if (phase == 3) {
                startSweep(target);
            } else {
                startSlam(target);
            }
        } else if (near > slamReach() - 0.5) {
            walkTo(target.getLocation());
        } else {
            face(target.getLocation());
            stand();
        }
    }

    /** The skill now is lethal or arena-wide: the boss is stunned when it ends. */
    private boolean bigNow;

    private void begin(Skill skill, int focusTicks) {
        doing = skill;
        afterBig = false;
        startedAt = fight.ticks();
        focusUntil = focusTicks > 0 ? startedAt + focusTicks : -1;
        fight.entity().getPathfinder().stopPathfinding();
        fight.entity().setVelocity(new Vector(0, fight.entity().getVelocity().getY(), 0));
        stopLoop();
        if (skill != Skill.SLAM && skill != Skill.SWEEP && skill != Skill.CORE) {
            // a new skill shuts the short opening
            weakUntil = -1;
        }
    }

    /** End of a skill: the core opens for 2 s, or every third skill for longer (the basic attack does not count). */
    private void done(boolean counts) {
        doing = Skill.NONE;
        focusUntil = -1;
        restUntil = fight.ticks() + REST;
        if (bigNow) {
            bigNow = false;
            groggy();
            restUntil = Math.max(restUntil, groggyUntil);
        }
        if (!counts) {
            return;
        }
        if (++skillsDone % 3 == 0) {
            startCore();
        } else {
            weakUntil = fight.ticks() + 40;
        }
    }

    // ---- ground slam (basic) ----

    private double slamReach() {
        return phase == 1 ? 4 : phase == 2 ? 6 : 8;
    }

    /** The fist lands 1.32 s into fist_slam (tick 26). Phase 2 shows the circle from the start; focus is the last 0.4 s. */
    private void startSlam(Player target) {
        face(target.getLocation());
        from = fight.entity().getLocation();
        begin(Skill.SLAM, 0);
        fight.animate("fist_slam", AnimationIterator.Type.PLAY_ONCE, 1f);
        if (phase >= 2) {
            circle(from, slamReach(), 26, false);
        }
        slamReady = fight.ticks() + cd(phase == 1 ? 3.5 : 3);
    }

    private void slam(int in) {
        if (phase >= 2 && in == 18) {
            focusUntil = fight.ticks() + 8;
        }
        if (in == 26) {
            from = fight.entity().getLocation();
            fight.playSound("fist_slam");
            World world = from.getWorld();
            world.spawnParticle(Particle.EXPLOSION, from.clone().add(0, 0.3, 0), 3, 1.0, 0.2, 1.0, 0);
            world.spawnParticle(Particle.FLAME, from.clone().add(0, 0.2, 0), 40, slamReach() / 2, 0.1, slamReach() / 2, 0.02);
            shake(phase == 1 ? 0.2 : 0.3, 6);
            for (Player p : fight.targets()) {
                if (BossFight.horizontal(p.getLocation(), from) <= slamReach() + 0.4 && Math.abs(p.getLocation().getY() - from.getY()) < 2.5) {
                    hit(p, phase == 1 ? 12 : 15, phase == 1 ? 1 : 1.5);
                }
            }
        }
        if (in >= 36) {
            done(false);
        }
    }

    // ---- phase 3: the slice turning clockwise ----

    private static final int SWEEP_STEP = 6;
    private static final int SWEEP_TURNS = 18;
    private static final double SWEEP_HALF = 15;
    /** The first slice shows 1 s before the sweep starts on the target (#36 dodge time). */
    private static final int SWEEP_LEAD = 20;

    private void startSweep(Player target) {
        face(target.getLocation());
        aimAt(target.getLocation());
        yaw0 = GravekeeperBrain.yaw(dir);
        begin(Skill.SWEEP, SWEEP_LEAD + SWEEP_TURNS * SWEEP_STEP);
        sector(from, yaw0, SWEEP_HALF, 0, slamReach(), SWEEP_LEAD + SWEEP_STEP, false);
        fight.playSound("slam_quick");
        slamReady = fight.ticks() + cd(5);
    }

    private void sweep(int at) {
        if (at < SWEEP_LEAD) {
            if (at % 4 == 0) {
                sweepArrow();
            }
            return;
        }
        int in = at - SWEEP_LEAD;
        int i = in / SWEEP_STEP;
        int step = in % SWEEP_STEP;
        if (i >= SWEEP_TURNS) {
            if (in >= SWEEP_TURNS * SWEEP_STEP + 10) {
                done(false);
            }
            return;
        }
        float yaw = yaw0 + 20f * i;
        if (step == 0) {
            if (i > 0) {
                sector(from, yaw, SWEEP_HALF, 0, slamReach(), SWEEP_STEP, false);
            }
            if (i % 3 == 0) {
                fight.animate("fist_slam", AnimationIterator.Type.PLAY_ONCE, 26f / (SWEEP_STEP * 3));
            }
        }
        if (step == SWEEP_STEP - 1) {
            Vector d = GravekeeperBrain.dirOf(yaw);
            World world = from.getWorld();
            world.spawnParticle(Particle.FLAME, from.clone().add(d.clone().multiply(slamReach() / 2)).add(0, 0.2, 0), 20,
                1.2, 0.1, 1.2, 0.02);
            world.playSound(from, Sound.ENTITY_GENERIC_EXPLODE, SoundCategory.HOSTILE, 0.5f, 1.6f);
            shake(0.2, 4);
            for (Player p : fight.targets()) {
                if (GravekeeperBrain.inSector(p.getLocation(), from, d, SWEEP_HALF, 0, slamReach())) {
                    hit(p, 18, 1.8);
                    p.setVelocity(d.clone().multiply(1.1).setY(0.45));
                }
            }
        }
    }

    private static final Particle.DustOptions ARROW = new Particle.DustOptions(Color.fromRGB(255, 170, 40), 1.4f);

    /** A curved arrow on the floor ahead of the first slice, pointing the way the sweep turns. */
    private void sweepArrow() {
        World world = from.getWorld();
        double r = slamReach() * 0.65;
        double y = floorY(from) + 0.15;
        for (int k = 0; k <= 12; k++) {
            float yaw = yaw0 - 10f + 6f * k;
            Vector d = GravekeeperBrain.dirOf(yaw);
            Location p = from.clone().add(d.multiply(r));
            p.setY(y);
            world.spawnParticle(Particle.DUST, p, 1, 0, 0, 0, 0, ARROW);
        }
        // the head, at the far end
        float tip = yaw0 + 62f;
        Vector td = GravekeeperBrain.dirOf(tip);
        Vector back = GravekeeperBrain.dirOf(tip - 90f);
        Location head = from.clone().add(td.clone().multiply(r));
        head.setY(y);
        for (int side = -1; side <= 1; side += 2) {
            Vector wing = back.clone().multiply(0.8).add(td.clone().multiply(0.7 * side));
            for (int k = 1; k <= 4; k++) {
                Location w = head.clone().add(wing.clone().multiply(k * 0.3));
                world.spawnParticle(Particle.DUST, w, 1, 0, 0, 0, 0, ARROW);
            }
        }
    }

    // ---- hellfire ----

    private static final int FIREBALL_FOCUS = 30;
    private static final int FIREBALL_TIME = 200;

    private int fireballCount() {
        return phase * 10;
    }

    private void startFireball(Player target) {
        face(target.getLocation());
        aimed = target.getUniqueId();
        begin(Skill.FIREBALL, FIREBALL_FOCUS);
        fight.playSound("fireball_charge");
        fight.animate("magma_throw", AnimationIterator.Type.PLAY_ONCE, 1.4f * 20 / FIREBALL_FOCUS);
        fight.cue("telegraph");
        count = 0;
        fireballReady = fight.ticks() + cd(18);
    }

    private void fireball(int in) {
        Location hand = handSpot();
        if (in < FIREBALL_FOCUS) {
            if (in % 3 == 0) {
                hand.getWorld().spawnParticle(Particle.FLAME, hand, 8, 0.4, 0.4, 0.4, 0.03);
            }
            return;
        }
        Player target = aimedTarget();
        if (target != null) {
            face(target.getLocation());
        }
        int n = fireballCount();
        double every = FIREBALL_TIME / (double) n;
        int k = (int) Math.floor((in - FIREBALL_FOCUS) / every);
        if (count < n && k >= count && target != null) {
            count++;
            shoot(hand, target);
        }
        if (in >= FIREBALL_FOCUS + FIREBALL_TIME + 10 || target == null && in > FIREBALL_FOCUS + 10) {
            done(true);
        }
    }

    private void shoot(Location hand, Player target) {
        Vector to = target.getEyeLocation().toVector().subtract(new Vector(0, 0.6, 0)).subtract(hand.toVector());
        if (to.lengthSquared() < 1e-6) {
            return;
        }
        Vector v = to.normalize();
        LargeFireball ball = hand.getWorld().spawn(hand.clone().add(v.clone().multiply(1.5)), LargeFireball.class, f -> {
            f.addScoreboardTag(FIREBALL_TAG);
            f.setPersistent(false);
            f.setYield(0);
            f.setIsIncendiary(false);
            f.setShooter(fight.entity());
            f.setAcceleration(v.clone().multiply(0.12));
            f.setVelocity(v.clone().multiply(0.9));
        });
        fireballs.add(ball);
        fight.playSound("fireball_shoot", hand, 0.95f + ThreadLocalRandom.current().nextFloat() * 0.1f, 1.4f);
    }

    /** A fireball a player knocked back hit the boss: it bursts on the chest and the core opens for 2 s. */
    private void reflected(LargeFireball ball, Player by) {
        Location at = ball.getLocation();
        at.getWorld().spawnParticle(Particle.EXPLOSION, at, 2, 0.3, 0.3, 0.3, 0);
        at.getWorld().playSound(at, Sound.ENTITY_GENERIC_EXPLODE, SoundCategory.HOSTILE, 1.2f, 1.2f);
        fight.playSound("weak_hit", coreSpot(), 1f, 1.4f);
        ball.remove();
        fireballs.remove(ball);
        if (doing != Skill.CORE) {
            weakUntil = Math.max(weakUntil, fight.ticks() + 40);
        }
        fight.log("fireball knocked back by %s: core open", by.getName());
    }

    private void tickFireballs(int t) {
        for (Iterator<LargeFireball> it = fireballs.iterator(); it.hasNext(); ) {
            LargeFireball ball = it.next();
            if (!ball.isValid()) {
                it.remove();
                continue;
            }
            if (ball.getTicksLived() > 120 || BossFight.horizontal(ball.getLocation(), fight.center) > fight.arenaRadius() + 2) {
                ball.remove();
                it.remove();
            }
        }
    }

    /** Where a fireball lands: the vanilla fireball blast, 2.5 blocks, and in phase 3 a burning patch. */
    private void boom(Location at) {
        World world = at.getWorld();
        world.spawnParticle(Particle.EXPLOSION, at, 2, 0.3, 0.3, 0.3, 0);
        world.spawnParticle(Particle.FLAME, at, 20, 0.8, 0.5, 0.8, 0.05);
        world.playSound(at, Sound.ENTITY_GENERIC_EXPLODE, SoundCategory.HOSTILE, 1.4f, 1.0f);
        double normal = phase == 1 ? 12 : phase == 2 ? 14 : 16;
        double fixed = phase == 1 ? 1 : phase == 2 ? 1.2 : 1.4;
        for (Player p : fight.targets()) {
            if (p.getLocation().add(0, 0.9, 0).distance(at) <= 2.5) {
                hit(p, normal, fixed);
            }
        }
        if (phase == 3) {
            Location g = at.clone();
            g.setY(floorY(at));
            auras.add(new Aura(g, fight.ticks() + 200));
        }
    }

    private void tickAuras(int t) {
        auras.removeIf(a -> t >= a.endAt());
        if (auras.isEmpty() || t % 5 != 0) {
            return;
        }
        for (Aura a : auras) {
            a.at().getWorld().spawnParticle(Particle.DUST, a.at().clone().add(0, 0.15, 0), 6, 1.0, 0.05, 1.0, 0, EMBER);
            a.at().getWorld().spawnParticle(Particle.LAVA, a.at(), 1, 0.6, 0, 0.6, 0);
            if (t % 20 == 0) {
                for (Player p : fight.targets()) {
                    if (BossFight.horizontal(p.getLocation(), a.at()) <= 2 && p.getLocation().getY() - a.at().getY() < 1.5) {
                        fight.pierceHit(p, 0.5);
                    }
                }
            }
        }
    }

    // ---- death's gaze ----

    private static final int GAZE_FOCUS = 20;
    private static final int GAZE_AGAIN = 16;
    private static final int GAZE_SWEEP = 12;
    /** Counts sweeps, so each one is its own beam on the client. */
    private int gazeShot;

    private int gazeTimes() {
        return phase == 1 ? 1 : phase == 2 ? 5 : 10;
    }

    private double gazeHalf() {
        return phase == 1 ? 0.5 : 1.0;
    }

    private void startGaze(Player target) {
        aimed = target.getUniqueId();
        count = 0;
        begin(Skill.GAZE, GAZE_FOCUS);
        aimGaze(target, GAZE_FOCUS);
        gazeReady = fight.ticks() + cd(phase == 1 ? 16 : phase == 2 ? 20 : 24);
    }

    private void aimGaze(Player target, int warn) {
        face(target.getLocation());
        aimAt(target.getLocation());
        yaw0 = GravekeeperBrain.yaw(dir);
        line(from, yaw0, gazeHalf(), reach(), warn, false);
        struck.clear();
    }

    /** The laser itself (owner 2026-12-21: only the trail showed): a bright line from the eye to the running head. */
    private void beam(Location eye, double reach) {
        World world = eye.getWorld();
        Location head = from.clone().add(dir.clone().multiply(Math.max(0.5, reach)));
        head.setY(floorY(head) + 0.2);
        Vector step = head.toVector().subtract(eye.toVector());
        double len = step.length();
        if (len < 1e-3) {
            return;
        }
        // owner 2026-12-21: a real laser, not a line of fire: the client mod draws a glowing beam
        JsonObject m = new JsonObject();
        m.addProperty("a", "laser");
        m.addProperty("id", "el_gaze_" + gazeShot);
        // full at the start of the sweep, then fading over 2 s (owner 2026-12-21)
        m.addProperty("fade", 40);
        m.addProperty("x1", eye.getX());
        m.addProperty("y1", eye.getY());
        m.addProperty("z1", eye.getZ());
        m.addProperty("x2", head.getX());
        m.addProperty("y2", head.getY());
        m.addProperty("z2", head.getZ());
        m.addProperty("width", Math.max(0.5, gazeHalf() * 0.9));
        m.addProperty("color", 0xFF5A14);
        m.addProperty("ticks", 2);
        fight.fx(m);
        world.spawnParticle(Particle.FLAME, head, 4, 0.2, 0.1, 0.2, 0.03);
        world.spawnParticle(Particle.LAVA, head, 1, 0.2, 0.1, 0.2, 0);
        world.spawnParticle(Particle.FLASH, eye, 1, 0, 0, 0, 0, Color.fromRGB(255, 140, 40));
    }

    /** Each gaze: the warning (1 s, then 0.6 s), then the beam runs out from its feet, slow then fast. */
    private void gaze(int in) {
        int first = GAZE_FOCUS + GAZE_SWEEP;
        int warn;
        int local;
        if (in < first) {
            warn = GAZE_FOCUS;
            local = in;
        } else {
            int k = (in - first) / (GAZE_AGAIN + GAZE_SWEEP);
            warn = GAZE_AGAIN;
            local = (in - first) % (GAZE_AGAIN + GAZE_SWEEP);
            int index = k + 1;
            if (index >= gazeTimes()) {
                if (in >= first + (gazeTimes() - 1) * (GAZE_AGAIN + GAZE_SWEEP) + 6) {
                    done(true);
                }
                return;
            }
            if (local == 0) {
                Player target = aimedTarget();
                if (target == null) {
                    target = target();
                }
                if (target == null) {
                    done(true);
                    return;
                }
                aimGaze(target, GAZE_AGAIN);
            }
        }
        Location eye = fight.entity().getLocation().add(0, 3.4, 0);
        if (local < warn) {
            if (local % 4 == 0) {
                eye.getWorld().spawnParticle(Particle.DUST, eye, 6, 0.3, 0.3, 0.3, 0, EMBER);
            }
            return;
        }
        int s = local - warn;
        if (s == 0) {
            gazeShot++;
            fight.playSound("beam");
            shake(0.25, 8);
        }
        // slow, then fast: the head runs out along s^2
        double f0 = Math.pow(s / (double) GAZE_SWEEP, 2);
        double f1 = Math.pow((s + 1) / (double) GAZE_SWEEP, 2);
        double r0 = reachToWall() * f0;
        double r1 = reachToWall() * f1;
        World world = from.getWorld();
        beam(eye, Math.min(r1, reachToWall()));
        for (double r = r0; r <= r1; r += 0.6) {
            Location at = from.clone().add(dir.clone().multiply(r));
            at.setY(floorY(at) + 0.15);
            world.spawnParticle(Particle.FLAME, at, 1, gazeHalf() * 0.6, 0.05, gazeHalf() * 0.6, 0.01);
            if (((int) (r * 10)) % 20 < 6) {
                setFire(at, 100);
                if (gazeHalf() >= 1) {
                    Vector side = new Vector(-dir.getZ(), 0, dir.getX());
                    setFire(at.clone().add(side), 100);
                    setFire(at.clone().subtract(side), 100);
                }
            }
        }
        for (Player p : fight.targets()) {
            if (struck.contains(p.getUniqueId())) {
                continue;
            }
            Vector to = p.getLocation().toVector().subtract(from.toVector()).setY(0);
            double along = to.dot(dir);
            double side = to.clone().subtract(dir.clone().multiply(along)).length();
            if (along >= -0.5 && along <= r1 + 0.5 && side <= gazeHalf() + 0.35 && p.getLocation().getY() - floorY(p.getLocation()) < 3) {
                struck.add(p.getUniqueId());
                hit(p, phase == 1 ? 20 : phase == 2 ? 26 : 30, phase == 1 ? 2 : phase == 2 ? 2.6 : 3);
                // phase 3: it does not go out by itself (water or a potion does)
                p.setFireTicks(Math.max(p.getFireTicks(), phase == 3 ? 20 * 600 : 100));
            }
        }
    }

    // ---- magma throw (phase 1) ----

    private static final int THROW_FOCUS = 16;
    private static final int THROW_TIME = 200;
    private static final int THROW_FLIGHT = 20;
    /** One pair of lumps a second (owner 2026-12-21: every 0.5 s was too much). */
    private static final int THROW_EVERY = 20;

    private void startThrow(Player target) {
        face(target.getLocation());
        begin(Skill.THROW, THROW_FOCUS);
        fight.animate("magma_throw", AnimationIterator.Type.PLAY_ONCE, 1.4f * 20 / THROW_FOCUS);
        fight.cue("telegraph");
        throwReady = fight.ticks() + cd(22);
    }

    private void magmaThrow(int in) {
        if (in >= THROW_FOCUS && in < THROW_FOCUS + THROW_TIME && (in - THROW_FOCUS) % THROW_EVERY == 0) {
            List<Player> players = fight.targets();
            if (!players.isEmpty()) {
                Player p = players.get(((in - THROW_FOCUS) / THROW_EVERY) % players.size());
                face(p.getLocation());
                lob(p.getLocation());
            }
            Location spot = randomSpot(fight.arenaRadius() - 3);
            if (spot != null) {
                lob(spot);
            }
            if ((in - THROW_FOCUS) % 20 == 0) {
                fight.animate("magma_throw", AnimationIterator.Type.PLAY_ONCE, 1.4f);
            }
        }
        if (in >= THROW_FOCUS + THROW_TIME + THROW_FLIGHT) {
            done(true);
        }
    }

    private void lob(Location target) {
        Location end = target.clone();
        end.setY(floorY(target));
        Location hand = handSpot();
        circle(end, 1.5, THROW_FLIGHT, false);
        BlockDisplay d = hand.getWorld().spawn(hand, BlockDisplay.class, b -> {
            b.setBlock(Material.MAGMA_BLOCK.createBlockData());
            b.setPersistent(false);
            b.setTeleportDuration(1);
            b.setBrightness(new org.bukkit.entity.Display.Brightness(15, 15));
            b.setTransformation(new Transformation(new Vector3f(-0.4f, -0.4f, -0.4f), new AxisAngle4f(),
                new Vector3f(0.8f, 0.8f, 0.8f), new AxisAngle4f()));
        });
        lumps.add(new Lump(d, hand, end, fight.ticks(), fight.ticks() + THROW_FLIGHT));
        fight.playSound("magma_throw", hand, 0.95f + ThreadLocalRandom.current().nextFloat() * 0.1f, 1.2f);
    }

    private void tickLumps(int t) {
        for (Iterator<Lump> it = lumps.iterator(); it.hasNext(); ) {
            Lump l = it.next();
            double f = Math.min(1, (t - l.startTick()) / (double) (l.landTick() - l.startTick()));
            Vector line = l.end().toVector().subtract(l.start().toVector());
            Location at = l.start().clone().add(line.multiply(f)).add(0, 8 * f * (1 - f), 0);
            l.display().teleport(at);
            at.getWorld().spawnParticle(Particle.FLAME, at, 1, 0.1, 0.1, 0.1, 0.01);
            if (t >= l.landTick()) {
                it.remove();
                land(l);
            }
        }
    }

    private void land(Lump l) {
        Location at = l.end();
        World world = at.getWorld();
        world.spawnParticle(Particle.LAVA, at, 10, 0.6, 0.2, 0.6, 0);
        world.playSound(at, Sound.BLOCK_LAVA_POP, SoundCategory.HOSTILE, 1.4f, 0.6f);
        for (Player p : fight.targets()) {
            if (BossFight.horizontal(p.getLocation(), at) <= 1.6 && Math.abs(p.getLocation().getY() - at.getY()) < 2.5) {
                hit(p, 14, 1.5);
            }
        }
        // the lump sits on the floor for 2 s, then melts into lava
        l.display().teleport(at.clone().add(0, 0.4, 0));
        patches.add(new Patch(at, l.display(), fight.ticks() + 40, fight.ticks() + 40 + 200, new HashMap<>()));
    }

    private void tickPatches(int t) {
        for (Iterator<Patch> it = patches.iterator(); it.hasNext(); ) {
            Patch p = it.next();
            if (t == p.lavaAt()) {
                p.display().remove();
                melt(p);
            }
            if (t >= p.endAt()) {
                restore(p.before());
                it.remove();
            }
        }
    }

    private void melt(Patch p) {
        World world = p.at().getWorld();
        int bx = p.at().getBlockX();
        int bz = p.at().getBlockZ();
        int y = (int) floorY(p.at()) - 1;
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                Block b = world.getBlockAt(bx + dx, y, bz + dz);
                if (b.getType() == Material.LAVA || pillarLava.contains(b) || !inArena(b)) {
                    continue;
                }
                p.before().put(b, b.getBlockData());
                b.setBlockData(LAVA, false);
            }
        }
        world.playSound(p.at(), Sound.BLOCK_LAVA_AMBIENT, SoundCategory.HOSTILE, 1.2f, 0.8f);
    }

    private static void restore(Map<Block, BlockData> before) {
        for (Map.Entry<Block, BlockData> e : before.entrySet()) {
            if (e.getKey().getType() == Material.LAVA) {
                e.getKey().setBlockData(e.getValue(), false);
            }
        }
        before.clear();
    }

    // ---- magma pillar (phases 2, 3) ----

    private static final int PILLAR_FOCUS = 120;
    private static final int PILLAR_FALL = 30;

    private boolean lavaFull() {
        double floor = Math.PI * fight.arenaRadius() * fight.arenaRadius();
        // owner 2026-12-21: one 1x1 column a pillar, up to 0.75% of the floor (phase 2) or 1.5% (phase 3)
        return pillars >= floor * (phase == 3 ? 0.015 : 0.0075);
    }

    /** Columns standing now (each a 1x1 stream of real lava from the ceiling into a one-block pit). */
    private int pillars;

    private static BlockData fallingLava() {
        BlockData d = Material.LAVA.createBlockData();
        if (d instanceof org.bukkit.block.data.Levelled l) {
            l.setLevel(8);
        }
        return d;
    }

    private static final BlockData FALLING_LAVA = fallingLava();

    /** The first solid block above the floor at this column (the ceiling), or floor + 24. */
    private int ceilingY(Location at) {
        World world = at.getWorld();
        int y0 = (int) floorY(at);
        for (int y = y0; y < y0 + 40; y++) {
            if (!world.getBlockAt(at.getBlockX(), y, at.getBlockZ()).isPassable()) {
                return y;
            }
        }
        return y0 + 24;
    }

    /** Real lava pours down from the ceiling: the column grows down to y (a lava source at the top, falling lava below). */
    private void pour(Location at, int downTo) {
        World world = at.getWorld();
        int top = ceilingY(at) - 1;
        for (int y = top; y >= downTo; y--) {
            Block b = world.getBlockAt(at.getBlockX(), y, at.getBlockZ());
            if (b.getType() == Material.LAVA) {
                continue;
            }
            if (!b.isPassable()) {
                break;
            }
            b.setBlockData(y == top ? LAVA : FALLING_LAVA, false);
            pillarLava.add(b);
        }
    }

    private void startPillar() {
        begin(Skill.PILLAR, PILLAR_FOCUS);
        fight.playSound("pillar_charge");
        fight.animate("magma_throw", AnimationIterator.Type.PLAY_ONCE, 0.4f);
        marks.clear();
        pillarReady = fight.ticks() + cd(phase == 2 ? 26 : 22);
    }

    private void pillar(int tick) {
        // the first call is one tick after begin(): count from there, or the first column never sinks
        int in = tick - 1;
        int every = phase == 2 ? 40 : 20;
        if (in < PILLAR_FOCUS && in % every == 0) {
            Location spot = pillarSpot();
            if (spot != null) {
                marks.add(spot);
                circle(spot, 1.0, PILLAR_FALL, false);
            }
        }
        // each column falls for 1.5 s and sinks in where it lands
        int k = (in - PILLAR_FALL) / every;
        if (in >= PILLAR_FALL && (in - PILLAR_FALL) % every == 0 && k < marks.size()) {
            sink(marks.get(k));
        }
        for (int i = 0; i < marks.size(); i++) {
            int age = in - i * every;
            if (age >= 0 && age < PILLAR_FALL) {
                Location m = marks.get(i);
                int floor = (int) floorY(m);
                int top = ceilingY(m) - 1;
                int y = (int) Math.round(top - (top - floor) * (age + 1) / (double) PILLAR_FALL);
                pour(m, Math.max(floor, y));
                if (age % 3 == 0) {
                    m.getWorld().spawnParticle(Particle.LAVA, m.clone().add(0, y - floor, 0), 2, 0.2, 0.2, 0.2, 0);
                }
            }
        }
        if (in >= PILLAR_FOCUS + PILLAR_FALL + 4) {
            done(true);
        }
    }

    private Location pillarSpot() {
        // owner 2026-12-21: on a magma block where it can, anywhere else only when none is found
        for (int i = 0; i < 60; i++) {
            Location at = randomSpot(fight.arenaRadius() - 2);
            if (at != null && BossFight.horizontal(at, fight.entity().getLocation()) > 5) {
                Location c = new Location(at.getWorld(), at.getBlockX() + 0.5, floorY(at), at.getBlockZ() + 0.5);
                if (c.getBlock().getType() != Material.LAVA
                    && c.clone().subtract(0, 1, 0).getBlock().getType() == Material.MAGMA_BLOCK) {
                    return c;
                }
            }
        }
        for (int i = 0; i < 12; i++) {
            Location at = randomSpot(fight.arenaRadius() - 2);
            if (at != null && BossFight.horizontal(at, fight.entity().getLocation()) > 5) {
                // the middle of a block: the column is one block
                Location c = new Location(at.getWorld(), at.getBlockX() + 0.5, floorY(at), at.getBlockZ() + 0.5);
                if (c.getBlock().getType() != Material.LAVA) {
                    return c;
                }
            }
        }
        return null;
    }

    /**
     * Where the column lands: the floor block becomes a lava source (a 1x1 pit) under the stream, so it stands for
     * the rest of the fight and never spreads (owner 2026-12-21: not a plus, the real lava column stays).
     */
    private void sink(Location at) {
        World world = at.getWorld();
        pour(at, (int) floorY(at));
        Block b = world.getBlockAt(at.getBlockX(), (int) floorY(at) - 1, at.getBlockZ());
        if (inArena(b)) {
            b.setBlockData(LAVA, false);
            pillarLava.add(b);
            for (Patch p : patches) {
                p.before().remove(b);
            }
        }
        pillars++;
        world.playSound(at, Sound.BLOCK_LAVA_POP, SoundCategory.HOSTILE, 1.8f, 0.5f);
        world.spawnParticle(Particle.LAVA, at, 12, 0.4, 0.2, 0.4, 0);
        shake(0.2, 6);
        for (Player p : fight.targets()) {
            if (BossFight.horizontal(p.getLocation(), at) <= 1.0) {
                p.setFireTicks(Math.max(p.getFireTicks(), 100));
                fight.pierceHit(p, 4);
            }
        }
    }

    // ---- phase 3 entry ----

    private static final int NOVA_FOCUS = 120;
    private static final double NOVA_RADIUS = 12;

    private void startNova() {
        novaDue = false;
        from = fight.entity().getLocation();
        begin(Skill.NOVA, NOVA_FOCUS);
        bigNow = true;
        fight.playSound("nova_charge");
        circle(from, NOVA_RADIUS, NOVA_FOCUS, true);
        fight.animate("core_open", AnimationIterator.Type.PLAY_ONCE, 2.6f * 20 / NOVA_FOCUS);
    }

    private void nova(int in) {
        World world = from.getWorld();
        if (in < NOVA_FOCUS && in % 5 == 0) {
            double r = NOVA_RADIUS * (1 - in / (double) NOVA_FOCUS);
            ring(world, from.clone().add(0, 0.2, 0), Math.max(1, r), Particle.FLAME, null, 40);
            if (in % 20 == 0) {
                shake(0.1 + 0.5 * in / NOVA_FOCUS, 20);
            }
        }
        if (in == NOVA_FOCUS) {
            fight.playSound("nova_boom", from, 1f);
            world.spawnParticle(Particle.EXPLOSION_EMITTER, from.clone().add(0, 1, 0), 3, 2, 0.5, 2, 0);
            world.spawnParticle(Particle.FLAME, from.clone().add(0, 0.5, 0), 300, NOVA_RADIUS / 2, 0.5, NOVA_RADIUS / 2, 0.1);
            shake(1.6, 24);
            for (Player p : fight.targets()) {
                if (BossFight.horizontal(p.getLocation(), from) <= NOVA_RADIUS + 0.4 && Math.abs(p.getLocation().getY() - from.getY()) < 6) {
                    fight.pierceHit(p, KILL);
                }
            }
            walkFire = true;
        }
        if (in >= NOVA_FOCUS + 20) {
            done(false);
            leapReady = Math.min(leapReady, fight.ticks() + cd(6));
        }
    }

    private void trailFire() {
        Location at = fight.entity().getLocation();
        if (lastFireAt != null && lastFireAt.getWorld() == at.getWorld() && lastFireAt.distanceSquared(at) < 0.8) {
            return;
        }
        lastFireAt = at.clone();
        Vector back = at.getDirection().setY(0);
        if (back.lengthSquared() > 1e-6) {
            at = at.clone().subtract(back.normalize().multiply(1.2));
        }
        at.setY(floorY(at));
        setFire(at, 100);
    }

    // ---- eruption wave (phase 3): a circle, then rings out to the wall ----

    /** Ring width; the first area is a circle of this radius under the boss. */
    private static final double WAVE_STEP = 6;
    private static final int WAVE_FIRST = 30;
    private static final int WAVE_GAP = 16;
    private int waveRings;

    private void startWave() {
        from = fight.entity().getLocation();
        waveRings = (int) Math.ceil((fight.arenaRadius() + 1) / WAVE_STEP);
        int total = WAVE_FIRST + (waveRings - 1) * WAVE_GAP;
        begin(Skill.WAVE, total);
        fight.animate("fist_slam", AnimationIterator.Type.PLAY_ONCE, 26f / WAVE_FIRST);
        // every ring shows now and fills until its own blast, 0.6 s after the one inside it
        for (int k = 0; k < waveRings; k++) {
            sector(from, 0, 180, k * WAVE_STEP, (k + 1) * WAVE_STEP, WAVE_FIRST + k * WAVE_GAP, false);
        }
        waveReady = fight.ticks() + cd(20);
    }

    private void wave(int in) {
        int k = in < WAVE_FIRST ? -1 : (in - WAVE_FIRST) / WAVE_GAP;
        if (k >= 0 && k < waveRings && (in - WAVE_FIRST) % WAVE_GAP == 0) {
            double r0 = k * WAVE_STEP;
            double r1 = (k + 1) * WAVE_STEP;
            World world = from.getWorld();
            if (k == 0) {
                fight.playSound("nova_boom", from, 1.1f);
            } else {
                fight.playSound("slam_quick", from, 0.8f + 0.05f * k);
            }
            shake(0.25, 6);
            for (int i = 0; i < 24; i++) {
                double a = Math.PI * 2 * i / 24;
                double r = (r0 + r1) / 2;
                world.spawnParticle(Particle.FLAME, from.clone().add(Math.cos(a) * r, 0.3, Math.sin(a) * r), 3, 0.8, 0.1, 0.8, 0.02);
            }
            for (Player p : fight.targets()) {
                double d = BossFight.horizontal(p.getLocation(), from);
                if (d >= r0 && d < r1 + 0.3 && Math.abs(p.getLocation().getY() - from.getY()) < 3) {
                    hit(p, 18, 1.8);
                }
            }
        }
        if (in >= WAVE_FIRST + (waveRings - 1) * WAVE_GAP + 8) {
            done(true);
        }
    }

    // ---- flame leap (phase 3) ----

    /** 3 s to walk out of the 10-block ring (#36 dodge time); untouchable only for the first 2 s. */
    private static final int LEAP_FOCUS = 60;

    private void startLeap(Player target) {
        leapFrom = fight.entity().getLocation();
        leapTo = target.getLocation().clone();
        leapTo.setY(floorY(leapTo));
        if (BossFight.horizontal(leapTo, fight.center) > fight.arenaRadius() - 3) {
            Vector in = fight.center.toVector().subtract(leapTo.toVector()).setY(0).normalize();
            leapTo.add(in.multiply(3));
        }
        face(leapTo);
        begin(Skill.LEAP, LEAP_FOCUS);
        bigNow = true;
        circle(leapTo, 10, LEAP_FOCUS, false);
        circle(leapTo, 5, LEAP_FOCUS, true);
        fight.playSound("leap");
        fight.entity().setGravity(false);
        leapReady = fight.ticks() + cd(20);
    }

    private void leap(int in) {
        if (in <= LEAP_FOCUS) {
            double f = in / (double) LEAP_FOCUS;
            Location at = leapFrom.clone().add(leapTo.toVector().subtract(leapFrom.toVector()).multiply(f));
            at.setY(leapFrom.getY() + (leapTo.getY() - leapFrom.getY()) * f + 14 * 4 * f * (1 - f));
            at.setYaw(GravekeeperBrain.yaw(leapTo.toVector().subtract(leapFrom.toVector()).setY(0)));
            fight.entity().teleport(at);
            at.getWorld().spawnParticle(Particle.FLAME, at, 6, 0.6, 0.6, 0.6, 0.02);
        }
        if (in == LEAP_FOCUS) {
            fight.entity().setGravity(true);
            World world = leapTo.getWorld();
            fight.playSound("land", leapTo, 1f);
            world.spawnParticle(Particle.EXPLOSION_EMITTER, leapTo.clone().add(0, 0.5, 0), 1, 0, 0, 0, 0);
            world.spawnParticle(Particle.FLAME, leapTo.clone().add(0, 0.3, 0), 120, 4, 0.3, 4, 0.08);
            shake(1.1, 16);
            for (Player p : fight.targets()) {
                double d = BossFight.horizontal(p.getLocation(), leapTo);
                if (Math.abs(p.getLocation().getY() - leapTo.getY()) > 5) {
                    continue;
                }
                if (d <= 5) {
                    fight.pierceHit(p, KILL);
                } else if (d <= 10.4) {
                    fight.pierceHit(p, 4);
                    p.setVelocity(p.getVelocity().setY(1.1));
                }
            }
        }
        if (in >= LEAP_FOCUS + 16) {
            done(true);
        }
    }

    // ---- the weak point ----

    private void startCore() {
        int hold = LONG_OPEN[phase - 1];
        coreHold = hold;
        begin(Skill.CORE, 0);
        fight.animate("core_open", AnimationIterator.Type.PLAY_ONCE, 1f);
        fight.playSound("core_open");
        weakUntil = fight.ticks() + CORE_OPEN + hold + 8;
    }

    private void core(int in) {
        if (in == CORE_OPEN) {
            fight.animate("core_hold", AnimationIterator.Type.LOOP, 1f);
        }
        if (in == CORE_OPEN + coreHold) {
            fight.stopAnimation("core_hold");
            fight.animate("core_close", AnimationIterator.Type.PLAY_ONCE, 1f);
            fight.playSound("core_close", coreSpot(), 1f);
        }
        if (in >= CORE_OPEN + coreHold + CORE_CLOSE) {
            doing = Skill.NONE;
            restUntil = fight.ticks() + REST;
        }
    }

    private boolean weakOpen() {
        if (doing == Skill.CORE) {
            int in = fight.ticks() - startedAt;
            return in >= CORE_OPEN - 8 && in <= CORE_OPEN + coreHold + 8;
        }
        return fight.ticks() < weakUntil;
    }

    private void tickWeak(int t) {
        if (weakOpen() && t % 4 == 0) {
            Location c = coreSpot();
            c.getWorld().spawnParticle(Particle.FLAME, c, 4, 0.25, 0.2, 0.1, 0.01);
            c.getWorld().spawnParticle(Particle.LAVA, c, 1, 0.2, 0.15, 0.1, 0);
        }
    }

    private Location coreSpot() {
        Location boss = fight.entity().getLocation();
        Vector forward = boss.getDirection().setY(0);
        if (forward.lengthSquared() < 1e-6) {
            forward = new Vector(0, 0, 1);
        }
        return boss.clone().add(forward.normalize().multiply(1.0)).add(0, 2.9, 0);
    }

    @Override
    public double damageMultiplier(Player attacker, Location at, boolean ranged) {
        return taken(attacker, at) * groggyTaken();
    }

    private double taken(Player attacker, Location at) {
        double cut = TAKEN[phase - 1];
        if (!weakOpen()) {
            return cut;
        }
        Location core = coreSpot();
        boolean onCore;
        if (at != null) {
            onCore = at.distance(core) <= 1.3;
        } else {
            // melee or a pistol shot: from in front, aimed at chest height
            Location eye = attacker.getEyeLocation();
            Vector toCore = core.toVector().subtract(eye.toVector());
            double dist = toCore.length();
            onCore = dist < 40 && eye.getDirection().angle(toCore) < Math.atan2(1.0, dist);
        }
        if (!onCore) {
            return cut;
        }
        core.getWorld().spawnParticle(Particle.CRIT, core, 8, 0.2, 0.2, 0.2, 0.2);
        if (fight.ticks() - lastWeakSound >= 4) {
            lastWeakSound = fight.ticks();
            fight.playSound("weak_hit", core, 0.95f + ThreadLocalRandom.current().nextFloat() * 0.1f, 1.2f);
        }
        return WEAK;
    }

    // ---- fire on the floor ----

    private void setFire(Location at, int ticks) {
        if (!inArena(at.getBlock())) {
            return;
        }
        Block b = at.getWorld().getBlockAt(at.getBlockX(), (int) floorY(at), at.getBlockZ());
        if (b.getType().isAir()) {
            b.setBlockData(FIRE, false);
            fires.put(b, fight.ticks() + ticks);
        } else if (b.getType() == Material.FIRE) {
            fires.put(b, Math.max(fires.getOrDefault(b, 0), fight.ticks() + ticks));
        }
    }

    private void tickFires(int t) {
        if (fires.isEmpty() || t % 5 != 0) {
            return;
        }
        for (Iterator<Map.Entry<Block, Integer>> it = fires.entrySet().iterator(); it.hasNext(); ) {
            Map.Entry<Block, Integer> e = it.next();
            if (t >= e.getValue()) {
                if (e.getKey().getType() == Material.FIRE) {
                    e.getKey().setType(Material.AIR, false);
                }
                it.remove();
            }
        }
    }

    private boolean inArena(Block b) {
        return ArenaWorld.is(b.getWorld())
            && BossFight.horizontal(b.getLocation().add(0.5, 0, 0.5), fight.center) <= fight.arenaRadius() - 0.5;
    }

    // ---- client effects ----

    private static int fxCounter = 1 << 20;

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

    private void circle(Location c, double r, int ticks, boolean kill) {
        sector(c, 0, 180, 0, r, ticks, kill);
    }

    /** A straight strip from c along yaw, half its width each side, to the wall (the client cuts it there). */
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
        m.addProperty("clip", fight.arenaRadius());
        m.addProperty("cx", fight.center.getX());
        m.addProperty("cz", fight.center.getZ());
        m.addProperty("ticks", ticks);
        m.addProperty("kill", kill);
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

    private void hit(Player p, double normal, double fixed) {
        fight.meleeHit(p, normal);
        if (fixed > 0 && !p.isDead()) {
            fight.pierceHit(p, fixed);
        }
    }

    private double reach() {
        return fight.arenaRadius() * 2.2;
    }

    /** From the boss along dir to the arena wall. */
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

    private Location handSpot() {
        Location boss = fight.entity().getLocation();
        Vector forward = boss.getDirection().setY(0);
        if (forward.lengthSquared() < 1e-6) {
            forward = new Vector(0, 0, 1);
        }
        return boss.clone().add(forward.normalize().multiply(1.2)).add(0, 4.0, 0);
    }

    private Player aimedTarget() {
        if (aimed == null) {
            return null;
        }
        Player p = fight.entity().getServer().getPlayer(aimed);
        return p != null && fight.targets().contains(p) ? p : null;
    }

    private Player target() {
        return fight.nearestTarget();
    }

    private double horizontalTo(Player p) {
        return BossFight.horizontal(p.getLocation(), fight.entity().getLocation());
    }

    private Location randomSpot(double maxRadius) {
        ThreadLocalRandom random = ThreadLocalRandom.current();
        double a = random.nextDouble(Math.PI * 2);
        double d = Math.sqrt(random.nextDouble()) * Math.max(1, maxRadius);
        return fight.center.clone().add(Math.cos(a) * d, 0, Math.sin(a) * d);
    }

    private static void ring(World world, Location center, double r, Particle particle, Object data, int points) {
        for (int i = 0; i < points; i++) {
            double a = Math.PI * 2 * i / points;
            Location at = center.clone().add(Math.cos(a) * r, 0.1, Math.sin(a) * r);
            if (data != null) {
                world.spawnParticle(particle, at, 1, 0, 0, 0, 0, data);
            } else {
                world.spawnParticle(particle, at, 1, 0, 0, 0, 0);
            }
        }
    }

    @Override
    public void onEnd(BossFight.End end) {
        fight.entity().setGravity(true);
        for (LargeFireball ball : fireballs) {
            ball.remove();
        }
        fireballs.clear();
        for (Lump l : lumps) {
            l.display().remove();
        }
        lumps.clear();
        for (Patch p : patches) {
            p.display().remove();
            restore(p.before());
        }
        patches.clear();
        auras.clear();
        for (Block b : fires.keySet()) {
            if (b.getType() == Material.FIRE) {
                b.setType(Material.AIR, false);
            }
        }
        fires.clear();
        walkFire = false;
        HandlerList.unregisterAll(listener);
    }

    /** Skill names for /pyundle boss skill. */
    static final List<String> SKILLS = List.of("slam", "fireball", "gaze", "throw", "pillar", "nova", "leap", "core", "wave");

    @Override
    public boolean force(String skill) {
        int t = fight.ticks();
        int later = t + 20 * 20;
        if (!SKILLS.contains(skill)) {
            return false;
        }
        slamReady = skill.equals("slam") ? t : later;
        fireballReady = skill.equals("fireball") ? t : later;
        gazeReady = skill.equals("gaze") ? t : later;
        throwReady = skill.equals("throw") && phase == 1 ? t : phase == 1 ? later : Integer.MAX_VALUE;
        pillarReady = skill.equals("pillar") ? t : phase >= 2 ? later : Integer.MAX_VALUE;
        leapReady = skill.equals("leap") ? t : phase == 3 ? later : Integer.MAX_VALUE;
        waveReady = skill.equals("wave") ? t : phase == 3 ? later : Integer.MAX_VALUE;
        if (skill.equals("nova")) {
            novaDue = true;
        }
        if (skill.equals("core") && doing == Skill.NONE) {
            startCore();
        }
        restUntil = t;
        return true;
    }

    /** Test hook: the phase now (1-3). */
    int phaseNow() {
        return phase;
    }
}
