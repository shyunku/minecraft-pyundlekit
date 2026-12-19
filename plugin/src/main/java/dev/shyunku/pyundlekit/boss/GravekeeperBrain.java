package dev.shyunku.pyundlekit.boss;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import kr.toxicity.model.api.animation.AnimationIterator;
import kr.toxicity.model.api.bukkit.platform.BukkitAdapter;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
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
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Vector;

/**
 * The Gravekeeper's patterns (docs/tasks/0036.md 3.3, design draft 2026-12-20):
 * <ul>
 * <li>shovel slam: cracks along the ground for 1 s, then a 4-block line in front (18 + 5 piercing, pushed back);</li>
 * <li>binding hands: the ground heaves under three spots for 1 s, then hands hold anyone there for 3 s (4 piercing);</li>
 * <li>lantern: at 66% and 33% health it raises the lantern for 5 s. A ranged hit on the lantern breaks it and stuns
 * the boss for 2 s; otherwise darkness for 6 s and berserk zombies;</li>
 * <li>dive (below 50%): sinks into the ground and comes up behind the farthest player (0.8 s warning, 8 piercing).</li>
 * </ul>
 * Below 25% every cooldown is 25% shorter. Pauses of 1.5 s between patterns are the openings.
 */
public final class GravekeeperBrain extends SimpleBrain {
    private static final BlockData DIRT = Material.ROOTED_DIRT.createBlockData();
    private static final BlockData CRACK = Material.COARSE_DIRT.createBlockData();
    private static final String MINION_TAG = "pyundle_minion";

    private enum State { FREE, SLAM, HANDS, LANTERN, DIVE, STUN }

    private State state = State.FREE;
    private int stateTick;
    private int restUntil;
    private int slamReady;
    private int handsReady = 100;
    private int diveReady;
    private boolean lantern66;
    private boolean lantern33;

    // slam
    private Vector slamDir;
    private Location slamFrom;
    // hands
    private final List<Location> handSpots = new ArrayList<>();
    private final Map<UUID, Location> rooted = new HashMap<>();
    private final Map<UUID, Integer> rootedUntil = new HashMap<>();
    // dive
    private Location diveTo;
    private boolean hidden;
    // lantern
    private final List<Zombie> minions = new ArrayList<>();

    public GravekeeperBrain(BossFight fight) {
        super(fight, "shovel_slam", 1.1, 4.0, 18, 6);
    }

    @Override
    public String phase() {
        double hp = fight.healthShare();
        return hp > 0.5 ? "1단계" : hp > 0.25 ? "2단계" : "3단계";
    }

    @Override
    public boolean busy() {
        return state != State.FREE;
    }

    @Override
    public boolean invulnerable() {
        return hidden;
    }

    private int cd(double seconds) {
        double pace = fight.healthShare() <= 0.25 ? 0.75 : 1.0;
        return (int) Math.round(seconds * 20 * pace * fight.paceScale());
    }

    @Override
    public void tick() {
        int t = fight.ticks();
        holdRooted(t);
        minions.removeIf(z -> !z.isValid());
        int in = t - stateTick;
        switch (state) {
            case SLAM -> slam(in);
            case HANDS -> hands(in);
            case LANTERN -> lantern(in);
            case DIVE -> dive(in);
            case STUN -> {
                if (in % 10 == 0) {
                    fight.entity().getWorld().spawnParticle(Particle.SOUL, fight.entity().getLocation().add(0, 3.6, 0), 6, 0.4, 0.1, 0.4, 0.01);
                }
                if (in >= 40) {
                    fight.stopAnimation("stun");
                    toFree();
                }
            }
            case FREE -> free(t);
        }
    }

    private void enter(State next) {
        state = next;
        stateTick = fight.ticks();
    }

    private void toFree() {
        state = State.FREE;
        restUntil = fight.ticks() + 30;
    }

    private void free(int t) {
        double hp = fight.healthShare();
        Player target = fight.nearestTarget();
        if (target == null) {
            stand();
            return;
        }
        // the lantern comes first when its health mark is passed
        if ((!lantern66 && hp <= 0.66) || (!lantern33 && hp <= 0.33)) {
            if (hp <= 0.33) {
                lantern33 = true;
                lantern66 = true;
            } else {
                lantern66 = true;
            }
            startLantern();
            return;
        }
        if (t < restUntil) {
            face(target.getLocation());
            stand();
            return;
        }
        double d = horizontalTo(target);
        if (hp < 0.5 && t >= diveReady) {
            Player far = farthest();
            if (far != null && horizontalTo(far) > 6) {
                startDive(far);
                return;
            }
        }
        if (t >= handsReady && (d > 4 || fight.targets().size() >= 3)) {
            startHands(target);
            return;
        }
        if (d <= 3.8 && t >= slamReady) {
            startSlam(target);
            return;
        }
        if (d > 3.0) {
            walkTo(target.getLocation());
        } else {
            face(target.getLocation());
            stand();
        }
    }

    // ---- shovel slam ----

    private void startSlam(Player target) {
        face(target.getLocation());
        fight.entity().getPathfinder().stopPathfinding();
        stopLoop();
        slamFrom = fight.entity().getLocation();
        slamDir = target.getLocation().toVector().subtract(slamFrom.toVector()).setY(0);
        if (slamDir.lengthSquared() < 1e-6) {
            slamDir = slamFrom.getDirection().setY(0);
        }
        slamDir.normalize();
        fight.animate("shovel_slam", AnimationIterator.Type.PLAY_ONCE, 1f);
        slamReady = fight.ticks() + cd(6);
        enter(State.SLAM);
    }

    private void slam(int in) {
        World world = fight.entity().getWorld();
        if (in < 22 && in % 3 == 0) {
            // the crack along the ground: where the hit will land
            for (double s = 1; s <= 4; s += 0.5) {
                Location at = slamFrom.clone().add(slamDir.clone().multiply(s)).add(0, 0.1, 0);
                world.spawnParticle(Particle.BLOCK, at, 2, 0.25, 0.02, 0.25, 0, CRACK);
            }
        }
        if (in == 22) {
            fight.playSound("shovel_slam");
            for (double s = 1; s <= 4; s += 0.5) {
                Location at = slamFrom.clone().add(slamDir.clone().multiply(s)).add(0, 0.2, 0);
                world.spawnParticle(Particle.BLOCK, at, 12, 0.4, 0.2, 0.4, 0, CRACK);
            }
            for (Player p : fight.targets()) {
                if (inLine(p.getLocation(), slamFrom, slamDir, 4.3, 0.75)) {
                    fight.meleeHit(p, 18);
                    fight.pierceHit(p, 5);
                    p.setVelocity(slamDir.clone().multiply(0.9).setY(0.35));
                }
            }
        }
        if (in >= 40) {
            toFree();
        }
    }

    // ---- binding hands ----

    private void startHands(Player target) {
        fight.entity().getPathfinder().stopPathfinding();
        face(target.getLocation());
        stand();
        handSpots.clear();
        handSpots.add(target.getLocation().clone());
        List<Player> others = new ArrayList<>(fight.targets());
        others.remove(target);
        java.util.Collections.shuffle(others);
        ThreadLocalRandom random = ThreadLocalRandom.current();
        while (handSpots.size() < 3) {
            if (!others.isEmpty()) {
                handSpots.add(others.remove(0).getLocation().clone());
            } else {
                handSpots.add(target.getLocation().clone().add(random.nextDouble(-3, 3), 0, random.nextDouble(-3, 3)));
            }
        }
        handsReady = fight.ticks() + cd(12);
        stopLoop();
        fight.animate("bind_hands", AnimationIterator.Type.PLAY_ONCE, 1f);
        enter(State.HANDS);
    }

    private void hands(int in) {
        World world = fight.entity().getWorld();
        if (in < 20 && in % 4 == 0) {
            for (Location at : handSpots) {
                world.spawnParticle(Particle.BLOCK, at.clone().add(0, 0.1, 0), 10, 0.5, 0.05, 0.5, 0, DIRT);
                if (in % 8 == 0) {
                    world.playSound(at, Sound.BLOCK_ROOTED_DIRT_BREAK, SoundCategory.HOSTILE, 1f, 0.6f);
                }
            }
        }
        if (in == 20) {
            for (Location at : handSpots) {
                world.spawnParticle(Particle.BLOCK, at.clone().add(0, 0.4, 0), 30, 0.4, 0.4, 0.4, 0, DIRT);
                world.spawnParticle(Particle.SOUL, at.clone().add(0, 0.6, 0), 8, 0.3, 0.4, 0.3, 0.02);
                world.playSound(at, Sound.ENTITY_ZOMBIE_BREAK_WOODEN_DOOR, SoundCategory.HOSTILE, 0.7f, 0.6f);
                for (Player p : fight.targets()) {
                    if (BossFight.horizontal(p.getLocation(), at) <= 1.3 && Math.abs(p.getLocation().getY() - at.getY()) < 2) {
                        fight.pierceHit(p, 4);
                        root(p, 60);
                    }
                }
            }
            fight.playSound("chain", fight.entity().getLocation(), 0.8f);
        }
        if (in >= 30) {
            toFree();
        }
    }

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

    // ---- lantern ----

    private void startLantern() {
        fight.entity().getPathfinder().stopPathfinding();
        stopLoop();
        fight.animate("lantern_raise", AnimationIterator.Type.HOLD_ON_LAST, 1f);
        enter(State.LANTERN);
    }

    private void lantern(int in) {
        World world = fight.entity().getWorld();
        Location lamp = lanternSpot();
        if (in == 12) {
            fight.playSound("lantern");
        }
        if (in % 5 == 0) {
            world.spawnParticle(Particle.SOUL_FIRE_FLAME, lamp, 5, 0.15, 0.15, 0.15, 0.01);
        }
        if (in % 30 == 15) {
            fight.playSound("chain", lamp, 1.0f);
        }
        if (in >= 100) {
            // nobody broke it: darkness and berserk zombies
            fight.stopAnimation("lantern_raise");
            for (Player p : fight.targets()) {
                p.addPotionEffect(new PotionEffect(PotionEffectType.DARKNESS, 120, 0, false, false, true));
            }
            int count = Math.min(5, 2 + fight.targets().size() / 2);
            for (int i = 0; i < count; i++) {
                spawnMinion();
            }
            world.playSound(fight.entity().getLocation(), Sound.ENTITY_WARDEN_SONIC_CHARGE, SoundCategory.HOSTILE, 1.5f, 0.6f);
            toFree();
        }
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

    @Override
    public void onRangedHit(Player attacker, Location at) {
        if (state != State.LANTERN || fight.ticks() - stateTick < 10) {
            return;
        }
        // a projectile up at the lantern, or a pistol shot aimed above the shoulders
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
        World world = fight.entity().getWorld();
        Location lamp = lanternSpot();
        world.playSound(lamp, Sound.BLOCK_GLASS_BREAK, SoundCategory.HOSTILE, 1.5f, 0.7f);
        world.spawnParticle(Particle.SOUL_FIRE_FLAME, lamp, 30, 0.3, 0.3, 0.3, 0.08);
        fight.stopAnimation("lantern_raise");
        fight.log("lantern broken by %s", attacker.getName());
        stopLoop();
        fight.animate("stun", AnimationIterator.Type.LOOP, 1f);
        enter(State.STUN);
    }

    private void spawnMinion() {
        ThreadLocalRandom random = ThreadLocalRandom.current();
        double angle = random.nextDouble(Math.PI * 2);
        Location at = fight.entity().getLocation().add(Math.cos(angle) * 4, 0, Math.sin(angle) * 4);
        at.setY(at.getWorld().getHighestBlockYAt(at) + 1);
        Zombie z = at.getWorld().spawn(at, Zombie.class, zombie -> {
            zombie.addScoreboardTag(MINION_TAG);
            zombie.setPersistent(false);
            zombie.setAdult();
            zombie.setShouldBurnInDay(false);
            zombie.setCanPickupItems(false);
            zombie.getEquipment().clear();
            zombie.getEquipment().setHelmetDropChance(0);
            scale(zombie, Attribute.SCALE, 1.1);
            scale(zombie, Attribute.MOVEMENT_SPEED, 1.35);
            scale(zombie, Attribute.ATTACK_DAMAGE, 1.5);
        });
        at.getWorld().spawnParticle(Particle.BLOCK, at, 25, 0.4, 0.3, 0.4, 0, DIRT);
        Player target = fight.nearestTarget();
        if (target != null) {
            z.setTarget(target);
        }
        minions.add(z);
    }

    private static void scale(Zombie z, Attribute attribute, double factor) {
        AttributeInstance a = z.getAttribute(attribute);
        if (a != null) {
            a.setBaseValue(a.getBaseValue() * factor);
        }
    }

    // ---- dive ----

    private void startDive(Player far) {
        fight.entity().getPathfinder().stopPathfinding();
        stopLoop();
        diveTo = null;
        fight.animate("dive", AnimationIterator.Type.HOLD_ON_LAST, 1f);
        enter(State.DIVE);
        fight.log("dive toward %s", far.getName());
        diveTarget = far.getUniqueId();
        diveReady = fight.ticks() + cd(15);
    }

    private UUID diveTarget;

    private void dive(int in) {
        World world = fight.entity().getWorld();
        Location boss = fight.entity().getLocation();
        if (in < 10 && in % 2 == 0) {
            world.spawnParticle(Particle.BLOCK, boss.clone().add(0, 0.2, 0), 20, 0.8, 0.2, 0.8, 0, DIRT);
        }
        if (in == 10) {
            world.playSound(boss, Sound.BLOCK_ROOTED_DIRT_BREAK, SoundCategory.HOSTILE, 2f, 0.5f);
            setHidden(true);
        }
        if (in == 22) {
            Player far = diveTarget == null ? null : fight.entity().getServer().getPlayer(diveTarget);
            if (far == null || !BossFight.fighting(far)) {
                far = farthest();
            }
            Location base = far != null ? far.getLocation() : fight.center;
            Vector back = base.getDirection().setY(0);
            if (back.lengthSquared() < 1e-6) {
                back = new Vector(0, 0, 1);
            }
            diveTo = base.clone().subtract(back.normalize().multiply(1.8));
            diveTo.setY(world.getHighestBlockYAt(diveTo) + 1);
            if (Math.abs(diveTo.getY() - base.getY()) > 3) {
                diveTo = base.clone();
            }
        }
        if (in > 22 && in < 38 && diveTo != null && in % 2 == 0) {
            world.spawnParticle(Particle.BLOCK, diveTo.clone().add(0, 0.1, 0), 14, 0.9, 0.05, 0.9, 0, DIRT);
            if (in % 6 == 0) {
                world.playSound(diveTo, Sound.BLOCK_ROOTED_DIRT_BREAK, SoundCategory.HOSTILE, 1.2f, 0.7f);
            }
        }
        if (in == 38 && diveTo != null) {
            Location up = diveTo.clone();
            Player near = fight.nearestTarget();
            if (near != null) {
                up.setDirection(near.getLocation().toVector().subtract(up.toVector()).setY(0));
            }
            fight.entity().teleport(up);
            fight.stopAnimation("dive");
            fight.animate("emerge", AnimationIterator.Type.PLAY_ONCE, 1f);
            setHidden(false);
            world.spawnParticle(Particle.BLOCK, up.clone().add(0, 0.5, 0), 60, 1.2, 0.6, 1.2, 0, DIRT);
            world.playSound(up, Sound.ENTITY_ZOMBIE_BREAK_WOODEN_DOOR, SoundCategory.HOSTILE, 1.5f, 0.5f);
            fight.playSound("shovel_slam", up, 0.8f);
            for (Player p : fight.targets()) {
                if (p.getLocation().distance(up) <= 2.5) {
                    fight.pierceHit(p, 8);
                    p.setVelocity(p.getVelocity().setY(0.9));
                }
            }
        }
        if (in >= 50) {
            toFree();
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

    // ---- helpers ----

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

    /** Inside a strip of the given length and half width starting at {@code from} along {@code dir}. */
    private static boolean inLine(Location at, Location from, Vector dir, double length, double halfWidth) {
        Vector to = at.toVector().subtract(from.toVector());
        if (Math.abs(to.getY()) > 2.5) {
            return false;
        }
        to.setY(0);
        double along = to.dot(dir);
        if (along < -0.5 || along > length) {
            return false;
        }
        double side = to.subtract(dir.clone().multiply(along)).length();
        return side <= halfWidth;
    }

    @Override
    public void onEnd(BossFight.End end) {
        if (hidden && end != BossFight.End.KILLED) {
            hidden = false;
        }
        for (Zombie z : minions) {
            if (z.isValid()) {
                z.getWorld().spawnParticle(Particle.SOUL, z.getLocation().add(0, 1, 0), 10, 0.3, 0.5, 0.3, 0.02);
                z.remove();
            }
        }
        minions.clear();
        rooted.clear();
        rootedUntil.clear();
    }
}
