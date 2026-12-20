package dev.shyunku.pyundlekit.boss;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import kr.toxicity.model.api.BetterModel;
import kr.toxicity.model.api.animation.AnimationIterator;
import kr.toxicity.model.api.animation.AnimationModifier;
import kr.toxicity.model.api.bukkit.platform.BukkitAdapter;
import kr.toxicity.model.api.tracker.EntityTracker;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.entity.Husk;
import org.bukkit.entity.Player;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Vector;

/**
 * The Void Hunter's patterns (docs/tasks/0036.md 3.5, design draft 2026-12-20):
 * <ul>
 * <li>scythe dash: a purple line for 1 s, then a dash of about 8 blocks along it, 20 melee;</li>
 * <li>lift: the target (and one more when three or more fight) floats for 2 s and drops (fall damage);</li>
 * <li>clones: the boss and three copies circle for 8 s, only the boss has a shadow; hitting a copy blows it up,
 * 6 piercing around it;</li>
 * <li>pull: below 50% everyone is thrown toward the arena edge (items are kept on a void death near the arena).</li>
 * </ul>
 */
public final class VoidHunterBrain extends SimpleBrain {
    static final String CLONE_TAG = "pyundle_boss_clone";
    private static final Particle.DustOptions PURPLE = new Particle.DustOptions(Color.fromRGB(150, 60, 230), 1.2f);
    private static final Particle.DustOptions SHADOW = new Particle.DustOptions(Color.fromRGB(20, 10, 30), 1.6f);
    private static final double CLONE_HEALTH = 1000;

    private enum State { FREE, DASH, LIFT, CLONES, PULL }

    private State state = State.FREE;
    private int stateTick;
    private int restUntil;
    private int dashReady = 40;
    private int liftReady = 120;
    private int cloneReady = 400;
    private int pullReady;

    private Location dashFrom;
    private Vector dashDir;
    private final Set<UUID> dashHit = new HashSet<>();
    private final List<Player> lifted = new ArrayList<>();

    private final List<Husk> clones = new ArrayList<>();
    private final List<EntityTracker> cloneTrackers = new ArrayList<>();
    private Location circleCenter;
    private double circleAngle;

    public VoidHunterBrain(BossFight fight) {
        super(fight, "scythe_dash", 1.0, 2.2, 14, 5);
    }

    @Override
    public String phase() {
        double hp = fight.healthShare();
        return hp > 0.5 ? "1단계" : hp > 0.25 ? "2단계" : "3단계";
    }

    @Override
    public int stage() {
        double hp = fight.healthShare();
        return hp > 0.5 ? 1 : hp > 0.25 ? 2 : 3;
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
        restUntil = fight.ticks() + 20;
    }

    @Override
    public void tick() {
        for (Husk c : clones) {
            BossHitBoxes.douse(c);
        }
        int t = fight.ticks();
        int in = t - stateTick;
        switch (state) {
            case DASH -> dash(in);
            case LIFT -> lift(in);
            case CLONES -> clones(in);
            case PULL -> pull(in);
            case FREE -> free(t);
        }
    }

    private void free(int t) {
        Player target = fight.nearestTarget();
        if (target == null) {
            stand();
            return;
        }
        if (t < restUntil) {
            face(target.getLocation());
            stand();
            return;
        }
        double hp = fight.healthShare();
        if (hp <= 0.5 && t >= pullReady) {
            startPull();
            return;
        }
        if (t >= cloneReady) {
            startClones(target);
            return;
        }
        double d = BossFight.horizontal(target.getLocation(), fight.entity().getLocation());
        if (t >= dashReady && d <= 10) {
            startDash(target);
            return;
        }
        if (t >= liftReady) {
            startLift(target);
            return;
        }
        if (d > 3) {
            walkTo(target.getLocation());
        } else {
            face(target.getLocation());
            stand();
        }
    }

    // ---- scythe dash ----

    private void startDash(Player target) {
        fight.entity().getPathfinder().stopPathfinding();
        face(target.getLocation());
        stand();
        dashFrom = fight.entity().getLocation();
        dashDir = target.getLocation().toVector().subtract(dashFrom.toVector()).setY(0);
        if (dashDir.lengthSquared() < 1e-6) {
            dashDir = dashFrom.getDirection().setY(0);
        }
        dashDir.normalize();
        dashHit.clear();
        dashReady = fight.ticks() + cd(7);
        enter(State.DASH);
    }

    /** 0-20: the line shows; 20: scythe_dash starts and the boss slides 8 blocks over 8 ticks; ends with the swing. */
    private void dash(int in) {
        World world = fight.entity().getWorld();
        double length = 8;
        if (in < 20 && in % 3 == 0) {
            for (double s = 0.5; s <= length; s += 0.5) {
                world.spawnParticle(Particle.DUST, dashFrom.clone().add(dashDir.clone().multiply(s)).add(0, 0.15, 0), 1, 0, 0, 0, 0, PURPLE);
            }
        }
        if (in == 20) {
            stopLoop();
            fight.animate("scythe_dash", AnimationIterator.Type.PLAY_ONCE, 1f);
            fight.playSound("dash");
        }
        if (in == 40) {
            fight.playSound("scythe");
        }
        if (in >= 20 && in <= 28) {
            double s = length * (in - 20) / 8.0;
            Location at = dashFrom.clone().add(dashDir.clone().multiply(s));
            at.setY(groundY(at, fight.entity().getLocation().getY()));
            at.setDirection(dashDir);
            if (at.getBlock().isPassable() && at.clone().add(0, 1, 0).getBlock().isPassable()) {
                fight.entity().teleport(at);
            }
            world.spawnParticle(Particle.PORTAL, at.clone().add(0, 1.5, 0), 12, 0.3, 0.8, 0.3, 0.2);
            for (Player p : fight.targets()) {
                if (dashHit.contains(p.getUniqueId())) {
                    continue;
                }
                if (BossFight.horizontal(p.getLocation(), at) <= 1.6 && Math.abs(p.getLocation().getY() - at.getY()) < 3) {
                    dashHit.add(p.getUniqueId());
                    fight.meleeHit(p, 20);
                    p.setVelocity(dashDir.clone().multiply(0.8).setY(0.35));
                }
            }
        }
        if (in >= 20 + length("scythe_dash")) {
            toFree();
        }
    }

    // ---- lift ----

    private void startLift(Player target) {
        fight.entity().getPathfinder().stopPathfinding();
        face(target.getLocation());
        stopLoop();
        lifted.clear();
        lifted.add(target);
        List<Player> others = new ArrayList<>(fight.targets());
        others.remove(target);
        if (fight.targets().size() >= 3 && !others.isEmpty()) {
            lifted.add(others.get(ThreadLocalRandom.current().nextInt(others.size())));
        }
        fight.animate("cast", AnimationIterator.Type.PLAY_ONCE, 1f);
        fight.playSound("cast");
        liftReady = fight.ticks() + cd(14);
        enter(State.LIFT);
    }

    /** The spell lands 0.7 s in: Levitation V for 2 s (about 8 blocks up), then the fall does the damage. */
    private void lift(int in) {
        World world = fight.entity().getWorld();
        if (in < 14 && in % 2 == 0) {
            for (Player p : lifted) {
                world.spawnParticle(Particle.REVERSE_PORTAL, p.getLocation().add(0, 0.2, 0), 10, 0.4, 0.05, 0.4, 0.02);
            }
        }
        if (in == 14) {
            for (Player p : lifted) {
                if (p.isOnline() && !p.isDead()) {
                    p.addPotionEffect(new PotionEffect(PotionEffectType.LEVITATION, 40, 4, false, true, true));
                    world.playSound(p.getLocation(), Sound.ENTITY_SHULKER_BULLET_HIT, SoundCategory.HOSTILE, 1.2f, 0.6f);
                }
            }
        }
        if (in >= length("cast")) {
            toFree();
        }
    }

    // ---- clones ----

    private void startClones(Player target) {
        fight.entity().getPathfinder().stopPathfinding();
        stand();
        circleCenter = target.getLocation();
        circleAngle = ThreadLocalRandom.current().nextDouble(Math.PI * 2);
        World world = circleCenter.getWorld();
        for (int i = 0; i < 3; i++) {
            Location at = circlePoint(i + 1);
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
                continue;
            }
            tr.animate("walk", AnimationModifier.builder().type(AnimationIterator.Type.LOOP).speed(1.5f).start(2).end(2).build());
            clones.add(h);
            cloneTrackers.add(tr);
            world.spawnParticle(Particle.PORTAL, at.clone().add(0, 1.5, 0), 40, 0.4, 1, 0.4, 0.5);
        }
        loop("walk");
        fight.playSound("cast");
        cloneReady = fight.ticks() + cd(25);
        enter(State.CLONES);
    }

    private Location circlePoint(int slot) {
        double a = circleAngle + Math.PI / 2 * slot;
        Location at = circleCenter.clone().add(Math.cos(a) * 6, 0, Math.sin(a) * 6);
        at.setY(groundY(at, circleCenter.getY()));
        Vector tangent = new Vector(-Math.sin(a), 0, Math.cos(a));
        at.setDirection(tangent);
        return at;
    }

    private void clones(int in) {
        World world = circleCenter.getWorld();
        circleAngle += 0.06;
        Location bossAt = circlePoint(0);
        if (bossAt.getBlock().isPassable()) {
            fight.entity().teleport(bossAt);
        }
        if (in % 2 == 0) {
            world.spawnParticle(Particle.DUST, fight.entity().getLocation().add(0, 0.05, 0), 6, 0.45, 0, 0.45, 0, SHADOW);
        }
        for (int i = clones.size() - 1; i >= 0; i--) {
            Husk c = clones.get(i);
            if (!c.isValid()) {
                removeClone(i);
                continue;
            }
            if (c.getHealth() < CLONE_HEALTH - 0.01) {
                Location at = c.getLocation();
                world.spawnParticle(Particle.EXPLOSION, at.clone().add(0, 1.5, 0), 3, 0.6, 0.8, 0.6, 0);
                world.spawnParticle(Particle.REVERSE_PORTAL, at.clone().add(0, 1.5, 0), 60, 0.8, 1.2, 0.8, 0.1);
                world.playSound(at, Sound.ENTITY_GENERIC_EXPLODE, SoundCategory.HOSTILE, 1.2f, 1.3f);
                for (Player p : fight.targets()) {
                    if (p.getLocation().distance(at) <= 3.5) {
                        fight.pierceHit(p, 6);
                    }
                }
                removeClone(i);
                continue;
            }
            Location to = circlePoint(i + 1);
            c.teleport(to);
        }
        if (in >= 160) {
            removeClones();
            toFree();
        }
    }

    private void removeClone(int i) {
        EntityTracker tr = cloneTrackers.remove(i);
        Husk c = clones.remove(i);
        if (tr != null && !tr.isClosed()) {
            tr.close();
        }
        c.remove();
    }

    private void removeClones() {
        for (int i = clones.size() - 1; i >= 0; i--) {
            Location at = clones.get(i).getLocation();
            at.getWorld().spawnParticle(Particle.PORTAL, at.clone().add(0, 1.5, 0), 30, 0.4, 1, 0.4, 0.5);
            removeClone(i);
        }
    }

    // ---- pull ----

    private void startPull() {
        fight.entity().getPathfinder().stopPathfinding();
        stopLoop();
        fight.animate("cast", AnimationIterator.Type.PLAY_ONCE, 1f);
        fight.playSound("cast");
        pullReady = fight.ticks() + cd(18);
        enter(State.PULL);
    }

    /** 1 s warning (portal swirl at everyone's feet), then a throw outward from the arena center. */
    private void pull(int in) {
        World world = fight.entity().getWorld();
        if (in < 20 && in % 2 == 0) {
            for (Player p : fight.targets()) {
                world.spawnParticle(Particle.PORTAL, p.getLocation().add(0, 1, 0), 20, 0.5, 0.8, 0.5, 0.6);
            }
        }
        if (in == 20) {
            for (Player p : fight.targets()) {
                Vector out = p.getLocation().toVector().subtract(fight.center.toVector()).setY(0);
                if (out.lengthSquared() < 1e-6) {
                    double a = ThreadLocalRandom.current().nextDouble(Math.PI * 2);
                    out = new Vector(Math.cos(a), 0, Math.sin(a));
                }
                p.setVelocity(out.normalize().multiply(1.6).setY(0.45));
                world.playSound(p.getLocation(), Sound.ENTITY_ENDERMAN_TELEPORT, SoundCategory.HOSTILE, 1f, 0.5f);
            }
        }
        if (in >= length("cast")) {
            toFree();
        }
    }

    // ---- helpers ----

    private static double groundY(Location at, double near) {
        World w = at.getWorld();
        int x = at.getBlockX();
        int z = at.getBlockZ();
        int top = (int) Math.floor(near) + 3;
        for (int y = top; y > top - 10; y--) {
            if (w.getBlockAt(x, y - 1, z).getType().isSolid() && w.getBlockAt(x, y, z).isPassable()) {
                return y;
            }
        }
        return near;
    }

    @Override
    public void onEnd(BossFight.End end) {
        if (Bukkit.isPrimaryThread()) {
            removeClones();
        }
        for (Player p : lifted) {
            p.removePotionEffect(PotionEffectType.LEVITATION);
        }
        lifted.clear();
    }
}
