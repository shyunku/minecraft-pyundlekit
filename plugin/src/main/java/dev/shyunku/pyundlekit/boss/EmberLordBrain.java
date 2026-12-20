package dev.shyunku.pyundlekit.boss;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import kr.toxicity.model.api.animation.AnimationIterator;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.World;
import org.bukkit.entity.Blaze;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Player;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.joml.AxisAngle4f;
import org.joml.Vector3f;

/**
 * The Ember Lord's patterns (docs/tasks/0036.md 3.4, design draft 2026-12-20):
 * <ul>
 * <li>magma throw: three lumps arc to marked circles (1.5 s warning), 6 piercing + fire, a burning patch for 3 s;</li>
 * <li>fist slam: 16 to whoever is right in front, and a ring of fire runs out along the ground (jump over it, 8
 * piercing: heat, fire resistance does not help);</li>
 * <li>core: at 70% and 40% the chest plate opens for 8 s; hits on the core do x3;</li>
 * <li>blazes: two every 30 s, at most four alive.</li>
 * </ul>
 */
public final class EmberLordBrain extends SimpleBrain {
    private static final String MINION_TAG = "pyundle_minion";
    private static final Particle.DustOptions EMBER = new Particle.DustOptions(Color.fromRGB(255, 110, 20), 1.4f);
    /** core_fight: core_open 2.6 s, held CORE_HOLD s, core_close 1.2 s (the plate shuts 0.8 s into it). */
    private static final double CORE_OPEN = 2.6;
    private static final double CORE_HOLD = 8.0;
    private static final double CORE_SHUT = 0.8;
    /** Where the bang is inside boss.el_core_close.1-4. */
    private static final double[] CLOSE_BANG = {0.72, 0.93, 0.72, 0.64};

    private enum State { FREE, THROW, SLAM, CORE }

    private State state = State.FREE;
    private int stateTick;
    private int restUntil;
    private int throwReady = 60;
    private int slamReady;
    private int blazeAt = 600;
    private boolean core70;
    private boolean core40;

    private final List<Location> throwSpots = new ArrayList<>();
    private final List<BlockDisplay> lumps = new ArrayList<>();
    private final List<Location> pools = new ArrayList<>();
    private final List<Integer> poolEnds = new ArrayList<>();
    private final Set<UUID> ringHit = new HashSet<>();
    private Location slamAt;
    private int closeVariant;
    private final List<Blaze> blazes = new ArrayList<>();

    public EmberLordBrain(BossFight fight) {
        super(fight, "fist_slam", 1.32, 3.4, 16, 8);
    }

    @Override
    public String phase() {
        double hp = fight.healthShare();
        return hp > 0.7 ? "1단계" : hp > 0.4 ? "2단계" : "3단계";
    }

    @Override
    public int stage() {
        double hp = fight.healthShare();
        return hp > 0.7 ? 1 : hp > 0.4 ? 2 : 3;
    }

    @Override
    public boolean busy() {
        return state != State.FREE;
    }

    private int cd(double seconds) {
        double pace = fight.healthShare() <= 0.25 ? 0.75 : 1.0;
        return (int) Math.round(seconds * 20 * pace * fight.paceScale());
    }

    private void enter(State next) {
        state = next;
        stateTick = fight.ticks();
    }

    private void toFree() {
        state = State.FREE;
        restUntil = fight.ticks() + 30;
    }

    @Override
    public void tick() {
        int t = fight.ticks();
        tickPools(t);
        blazes.removeIf(b -> !b.isValid());
        if (t >= blazeAt) {
            blazeAt = t + 600;
            for (int i = 0; i < 2 && blazes.size() < 4; i++) {
                spawnBlaze();
            }
        }
        int in = t - stateTick;
        switch (state) {
            case THROW -> magma(in);
            case SLAM -> slam(in);
            case CORE -> core(in);
            case FREE -> free(t);
        }
    }

    private void free(int t) {
        double hp = fight.healthShare();
        Player target = fight.nearestTarget();
        if (target == null) {
            stand();
            return;
        }
        if ((!core70 && hp <= 0.7) || (!core40 && hp <= 0.4)) {
            core70 = true;
            if (hp <= 0.4) {
                core40 = true;
            }
            startCore();
            return;
        }
        if (t < restUntil) {
            face(target.getLocation());
            stand();
            return;
        }
        double d = BossFight.horizontal(target.getLocation(), fight.entity().getLocation());
        if (d <= 4.5 && t >= slamReady) {
            startSlam(target);
            return;
        }
        if (d > 4 && t >= throwReady) {
            startThrow(target);
            return;
        }
        if (d > 3.4) {
            walkTo(target.getLocation());
        } else {
            face(target.getLocation());
            stand();
        }
    }

    // ---- magma throw ----

    private void startThrow(Player target) {
        fight.entity().getPathfinder().stopPathfinding();
        face(target.getLocation());
        stopLoop();
        throwSpots.clear();
        List<Player> others = new ArrayList<>(fight.targets());
        others.remove(target);
        java.util.Collections.shuffle(others);
        throwSpots.add(ground(target.getLocation()));
        ThreadLocalRandom random = ThreadLocalRandom.current();
        while (throwSpots.size() < 3) {
            Location base = !others.isEmpty() ? others.remove(0).getLocation()
                : target.getLocation().add(random.nextDouble(-4, 4), 0, random.nextDouble(-4, 4));
            throwSpots.add(ground(base));
        }
        fight.animate("magma_throw", AnimationIterator.Type.PLAY_ONCE, 1f);
        throwReady = fight.ticks() + cd(9);
        enter(State.THROW);
    }

    /** 0-16: wind-up (sound at 0.82 s), 16: lumps leave the hand, 16-46: in the air (1.5 s warning), 46: land. */
    private void magma(int in) {
        World world = fight.entity().getWorld();
        if (in % 4 == 0) {
            for (Location at : throwSpots) {
                ring(world, at, 1.5, Particle.DUST, EMBER, 16);
            }
        }
        if (in == 16) {
            fight.playSound("magma_throw");
            Location hand = fight.entity().getLocation().add(0, 4.2, 0);
            for (int i = 0; i < throwSpots.size(); i++) {
                lumps.add(world.spawn(hand, BlockDisplay.class, d -> {
                    d.setBlock(Material.MAGMA_BLOCK.createBlockData());
                    d.setPersistent(false);
                    d.setTeleportDuration(1);
                    d.setBrightness(new org.bukkit.entity.Display.Brightness(15, 15));
                    d.setTransformation(new Transformation(new Vector3f(-0.35f, -0.35f, -0.35f), new AxisAngle4f(),
                        new Vector3f(0.7f, 0.7f, 0.7f), new AxisAngle4f()));
                }));
            }
        }
        if (in > 16 && in <= 46 && !lumps.isEmpty()) {
            double f = (in - 16) / 30.0;
            Location hand = fight.entity().getLocation().add(0, 4.2, 0);
            for (int i = 0; i < lumps.size(); i++) {
                Location to = throwSpots.get(i);
                Vector line = to.toVector().subtract(hand.toVector());
                Location at = hand.clone().add(line.multiply(f)).add(0, 6 * 4 * f * (1 - f), 0);
                lumps.get(i).teleport(at);
                world.spawnParticle(Particle.FLAME, at, 2, 0.1, 0.1, 0.1, 0.01);
            }
        }
        if (in == 46) {
            for (BlockDisplay d : lumps) {
                d.remove();
            }
            lumps.clear();
            for (Location at : throwSpots) {
                world.spawnParticle(Particle.LAVA, at, 14, 0.8, 0.2, 0.8, 0);
                world.spawnParticle(Particle.FLAME, at, 30, 1.0, 0.2, 1.0, 0.04);
                world.playSound(at, Sound.BLOCK_LAVA_POP, SoundCategory.HOSTILE, 1.5f, 0.6f);
                world.playSound(at, Sound.ENTITY_GENERIC_BURN, SoundCategory.HOSTILE, 1f, 0.8f);
                for (Player p : fight.targets()) {
                    if (BossFight.horizontal(p.getLocation(), at) <= 1.6 && Math.abs(p.getLocation().getY() - at.getY()) < 2.5) {
                        fight.pierceHit(p, 6);
                        p.setFireTicks(Math.max(p.getFireTicks(), 60));
                    }
                }
                pools.add(at);
                poolEnds.add(fight.ticks() + 60);
            }
        }
        if (in >= 50) {
            toFree();
        }
    }

    /** Burning patches: 2 piercing a second to anyone standing in one, gone after 3 s. */
    private void tickPools(int t) {
        for (int i = pools.size() - 1; i >= 0; i--) {
            if (t >= poolEnds.get(i)) {
                pools.remove(i);
                poolEnds.remove(i);
            }
        }
        if (pools.isEmpty() || t % 5 != 0) {
            return;
        }
        World world = fight.entity().getWorld();
        for (Location at : pools) {
            world.spawnParticle(Particle.FLAME, at.clone().add(0, 0.1, 0), 6, 0.9, 0.02, 0.9, 0.005);
            world.spawnParticle(Particle.LAVA, at, 1, 0.6, 0.0, 0.6, 0);
            if (t % 20 == 0) {
                for (Player p : fight.targets()) {
                    if (BossFight.horizontal(p.getLocation(), at) <= 1.5 && Math.abs(p.getLocation().getY() - at.getY()) < 1.2) {
                        fight.pierceHit(p, 2);
                    }
                }
            }
        }
    }

    // ---- fist slam and the ring of fire ----

    private void startSlam(Player target) {
        fight.entity().getPathfinder().stopPathfinding();
        face(target.getLocation());
        stopLoop();
        fight.animate("fist_slam", AnimationIterator.Type.PLAY_ONCE, 1f);
        slamReady = fight.ticks() + cd(8);
        ringHit.clear();
        enter(State.SLAM);
    }

    /** Impact at 1.32 s (tick 26); the ring runs from 1 to 12 blocks over 16 ticks. */
    private void slam(int in) {
        World world = fight.entity().getWorld();
        if (in == 26) {
            fight.playSound("fist_slam");
            slamAt = fight.entity().getLocation();
            world.spawnParticle(Particle.EXPLOSION, slamAt.clone().add(slamAt.getDirection().setY(0).normalize().multiply(3)), 2, 0.5, 0.2, 0.5, 0);
            hitFront(3.4, 45, p -> fight.meleeHit(p, 16));
        }
        if (in >= 26 && in <= 42 && slamAt != null) {
            double r = 1 + 11 * (in - 26) / 16.0;
            ring(world, slamAt.clone().add(0, 0.15, 0), r, Particle.FLAME, null, (int) (r * 7));
            for (Player p : fight.targets()) {
                if (ringHit.contains(p.getUniqueId())) {
                    continue;
                }
                double d = BossFight.horizontal(p.getLocation(), slamAt);
                double above = p.getLocation().getY() - slamAt.getY();
                if (Math.abs(d - r) <= 0.7 && above < 0.6 && above > -1.5) {
                    ringHit.add(p.getUniqueId());
                    fight.pierceHit(p, 8);
                    p.setFireTicks(Math.max(p.getFireTicks(), 40));
                }
            }
        }
        if (in >= 44) {
            toFree();
        }
    }

    // ---- the core ----

    private void startCore() {
        fight.entity().getPathfinder().stopPathfinding();
        stopLoop();
        fight.animate("core_fight", AnimationIterator.Type.PLAY_ONCE, 1f);
        fight.playSound("core_open");
        closeVariant = 1 + ThreadLocalRandom.current().nextInt(4);
        enter(State.CORE);
    }

    private boolean coreOpen() {
        if (state != State.CORE) {
            return false;
        }
        double s = (fight.ticks() - stateTick) / 20.0;
        return s >= CORE_OPEN - 0.4 && s <= CORE_OPEN + CORE_HOLD + 0.4;
    }

    private Location coreSpot() {
        Location boss = fight.entity().getLocation();
        Vector forward = boss.getDirection().setY(0);
        if (forward.lengthSquared() < 1e-6) {
            forward = new Vector(0, 0, 1);
        }
        return boss.clone().add(forward.normalize().multiply(1.0)).add(0, 2.9, 0);
    }

    private void core(int in) {
        double s = in / 20.0;
        World world = fight.entity().getWorld();
        if (coreOpen() && in % 4 == 0) {
            Location c = coreSpot();
            world.spawnParticle(Particle.FLAME, c, 4, 0.25, 0.2, 0.1, 0.01);
            world.spawnParticle(Particle.LAVA, c, 1, 0.2, 0.15, 0.1, 0);
        }
        double closeStart = CORE_OPEN + CORE_HOLD;
        double soundAt = closeStart + CORE_SHUT - CLOSE_BANG[closeVariant - 1];
        if (Math.abs(s - soundAt) < 0.026) {
            Location c = coreSpot();
            world.playSound(c, "pyundlekit:boss.el_core_close." + closeVariant, SoundCategory.HOSTILE, 2.0f, 1.0f);
        }
        if (s >= closeStart + 1.2) {
            toFree();
        }
    }

    @Override
    public double damageMultiplier(Player attacker, Location at, boolean ranged) {
        if (!coreOpen()) {
            return 1.0;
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
        if (onCore) {
            core.getWorld().spawnParticle(Particle.CRIT, core, 8, 0.2, 0.2, 0.2, 0.2);
            core.getWorld().playSound(core, Sound.BLOCK_ANVIL_LAND, SoundCategory.HOSTILE, 0.6f, 1.8f);
            return 3.0;
        }
        return 1.0;
    }

    // ---- blazes ----

    private void spawnBlaze() {
        ThreadLocalRandom random = ThreadLocalRandom.current();
        double angle = random.nextDouble(Math.PI * 2);
        Location at = fight.entity().getLocation().add(Math.cos(angle) * 5, 2.5, Math.sin(angle) * 5);
        Blaze blaze = at.getWorld().spawn(at, Blaze.class, b -> {
            b.addScoreboardTag(MINION_TAG);
            b.setPersistent(false);
        });
        at.getWorld().spawnParticle(Particle.FLAME, at, 30, 0.4, 0.6, 0.4, 0.05);
        Player target = fight.nearestTarget();
        if (target != null) {
            blaze.setTarget(target);
        }
        blazes.add(blaze);
    }

    // ---- helpers ----

    private static Location ground(Location at) {
        Location g = at.clone();
        int y = at.getBlockY();
        World w = at.getWorld();
        for (int dy = 0; dy < 6 && !w.getBlockAt(at.getBlockX(), y - 1, at.getBlockZ()).getType().isSolid(); dy++) {
            y--;
        }
        g.setY(y);
        return g;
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
        for (BlockDisplay d : lumps) {
            d.remove();
        }
        lumps.clear();
        pools.clear();
        poolEnds.clear();
        for (Blaze b : blazes) {
            if (b.isValid()) {
                b.remove();
            }
        }
        blazes.clear();
    }
}
