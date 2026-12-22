package dev.shyunku.pyundlekit.boss;

import java.util.concurrent.ThreadLocalRandom;
import kr.toxicity.model.api.animation.AnimationIterator;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;

/**
 * Walks to the nearest player and uses one melee animation on them. A stand-in for bosses whose patterns are not
 * built yet (the shared fight rules can still be tested with them), and the movement base for real brains.
 */
public class SimpleBrain implements BossBrain {
    protected final BossFight fight;
    private final String attack;
    private final int impactTick;
    private final double reach;
    private final double damage;
    private final int cooldownTicks;

    private String looping;
    private int attackUntil = -1;
    private int impactAt = -1;
    private int readyAt;
    private int repathAt;
    private java.util.List<Location> path;
    private int pathIndex;
    private Location lastSpot;
    private int walkingSince;
    private int stepsHeard;

    /**
     * @param attack   animation name
     * @param impact   seconds into it when the hit lands
     * @param reach    blocks in front of the boss that the hit covers
     * @param damage   ordinary (armored) damage
     * @param cooldown seconds between attacks
     */
    public SimpleBrain(BossFight fight, String attack, double impact, double reach, double damage, double cooldown) {
        this.fight = fight;
        this.attack = attack;
        this.impactTick = (int) Math.round(impact * 20);
        this.reach = reach;
        this.damage = damage;
        this.cooldownTicks = (int) Math.round(cooldown * 20);
        loop("idle");
    }

    @Override
    public void tick() {
        int t = fight.ticks();
        if (impactAt >= 0 && t >= impactAt) {
            impactAt = -1;
            hitFront(reach, 50, p -> fight.meleeHit(p, damage));
        }
        if (busy()) {
            return;
        }
        Player target = fight.nearestTarget();
        if (target == null) {
            stand();
            return;
        }
        double d = target.getLocation().distance(fight.entity().getLocation());
        if (d <= reach + 0.5 && t >= readyAt) {
            face(target.getLocation());
            fight.entity().getPathfinder().stopPathfinding();
            stopLoop();
            fight.animate(attack, AnimationIterator.Type.PLAY_ONCE, 1f);
            attackUntil = t + length(attack);
            impactAt = t + impactTick;
            readyAt = t + cooldownTicks;
            return;
        }
        if (d > reach) {
            walkTo(target.getLocation());
        } else {
            face(target.getLocation());
            stand();
        }
    }

    @Override
    public boolean busy() {
        return fight.ticks() < attackUntil;
    }

    // ---- the opening after a lethal or arena-wide attack (#36, owner 2026-12-21) ----

    /** How long the boss stands stunned after a lethal or arena-wide attack, and the damage it takes then. */
    protected static final int GROGGY = 50;
    protected static final double GROGGY_TAKEN = 1.3;
    protected int groggyUntil = -1;
    /** After a lethal or arena-wide attack only a small one comes next. */
    protected boolean afterBig;

    /** Called when a lethal or arena-wide attack ends. */
    protected void groggy() {
        groggyUntil = fight.ticks() + GROGGY;
        afterBig = true;
        stand();
        // the gravekeeper has a stun animation; the others ignore the name
        fight.animate("stun", kr.toxicity.model.api.animation.AnimationIterator.Type.PLAY_ONCE, 1f);
        fight.log("groggy %d ticks", GROGGY);
    }

    protected boolean stunned() {
        return fight.ticks() < groggyUntil;
    }

    protected double groggyTaken() {
        return stunned() ? GROGGY_TAKEN : 1.0;
    }

    /** Stars over its head while stunned. */
    protected void groggyFx() {
        int t = fight.ticks();
        if (!stunned() || t % 3 != 0) {
            return;
        }
        org.bukkit.Location head = fight.entity().getLocation().add(0, fight.kind.hitHeight() + 0.3, 0);
        double a = t * 0.35;
        for (int i = 0; i < 3; i++) {
            double b = a + i * Math.PI * 2 / 3;
            head.getWorld().spawnParticle(org.bukkit.Particle.WAX_OFF,
                head.clone().add(Math.cos(b) * 0.7, 0, Math.sin(b) * 0.7), 1, 0, 0, 0, 0);
        }
    }

    // ---- movement and helpers for brains ----

    /**
     * Walks toward a spot at the boss's own speed. Vanilla path following gives up at our very low speed attribute
     * (it counts the mob as stuck), so the path is only used for its points and the boss is steered along them with
     * its velocity. The walk animation plays only while it really moves.
     */
    protected void walkTo(Location at) {
        org.bukkit.entity.Husk e = fight.entity();
        e.getPathfinder().stopPathfinding();
        if (fight.ticks() >= repathAt || path == null) {
            com.destroystokyo.paper.entity.Pathfinder.PathResult result = e.getPathfinder().findPath(at);
            path = result == null ? null : result.getPoints();
            pathIndex = 1;
            repathAt = fight.ticks() + 10;
        }
        Location from = e.getLocation();
        Location next = at;
        if (path != null) {
            while (pathIndex < path.size() && horizontalSq(path.get(pathIndex).toCenterLocation(), from) < 0.36) {
                pathIndex++;
            }
            if (pathIndex < path.size()) {
                next = path.get(pathIndex).toCenterLocation();
            }
        }
        Vector dir = next.toVector().subtract(from.toVector()).setY(0);
        if (dir.lengthSquared() < 1e-4) {
            stand();
            return;
        }
        dir.normalize();
        double perTick = fight.kind.moveSpeed() / 20.0;
        Vector v = e.getVelocity();
        double y = v.getY();
        if (e.isOnGround()) {
            Location ahead = from.clone().add(dir.clone().multiply(0.8));
            if (ahead.getBlock().getType().isSolid() && !ahead.clone().add(0, 1, 0).getBlock().getType().isSolid()) {
                y = 0.42;
            }
        }
        e.setVelocity(dir.clone().multiply(perTick).setY(y));
        face(from.clone().add(dir));
        Location last = lastSpot;
        lastSpot = from;
        boolean moving = last != null && horizontalSq(from, last) > 0.0004;
        loop(moving || last == null ? "walk" : "idle");
        footsteps();
    }

    /** A footstep each time a foot of the walk animation comes down (#36.10). The Void Hunter floats: no steps. */
    private void footsteps() {
        double seconds = switch (fight.kind.id()) {
            case "gravekeeper" -> 2.13;
            case "ember_lord" -> 2.67;
            default -> 0;
        };
        if (seconds <= 0 || !"walk".equals(looping)) {
            return;
        }
        int steps = stepsBy(fight.ticks() - walkingSince, seconds * 20 / walkRate());
        if (steps > stepsHeard) {
            stepsHeard = steps;
            fight.playSound("step", fight.entity().getLocation(), 0.9f + ThreadLocalRandom.current().nextFloat() * 0.2f, 1.5f);
        }
    }

    /** Feet come down at 1/4 and 3/4 of the walk cycle: how many times by this many ticks into the walk. */
    static int stepsBy(int ticks, double cycleTicks) {
        return (int) Math.floor(2 * ticks / cycleTicks + 0.5);
    }

    /** How fast the walk animation plays so the feet match the real speed. */
    private float walkRate() {
        return (float) (fight.kind.moveSpeed() / fight.kind.footSpeed());
    }

    private static double horizontalSq(Location a, Location b) {
        double dx = a.getX() - b.getX();
        double dz = a.getZ() - b.getZ();
        return dx * dx + dz * dz;
    }

    protected void stand() {
        fight.entity().getPathfinder().stopPathfinding();
        path = null;
        lastSpot = null;
        loop("idle");
    }

    /** Plays a looping animation (walk at the speed that matches the real movement). */
    protected void loop(String name) {
        if (name.equals(looping)) {
            return;
        }
        stopLoop();
        fight.animate(name, AnimationIterator.Type.LOOP, name.equals("walk") ? walkRate() : 1f);
        looping = name;
        walkingSince = fight.ticks();
        stepsHeard = 0;
    }

    protected void stopLoop() {
        if (looping != null) {
            fight.stopAnimation(looping);
            looping = null;
        }
    }

    protected void face(Location at) {
        Vector dir = at.toVector().subtract(fight.entity().getLocation().toVector()).setY(0);
        if (dir.lengthSquared() < 1e-6) {
            return;
        }
        Location look = fight.entity().getLocation().setDirection(dir);
        fight.entity().setRotation(look.getYaw(), 0);
        fight.entity().setBodyYaw(look.getYaw());
    }

    /** Players within reach in front of the boss (inside a cone of the given half angle, degrees). */
    protected void hitFront(double range, double halfAngle, java.util.function.Consumer<Player> hit) {
        Location boss = fight.entity().getLocation();
        Vector forward = boss.getDirection().setY(0);
        if (forward.lengthSquared() < 1e-6) {
            return;
        }
        forward.normalize();
        double cos = Math.cos(Math.toRadians(halfAngle));
        for (Player p : fight.targets()) {
            Vector to = p.getLocation().toVector().subtract(boss.toVector());
            double dy = to.getY();
            to.setY(0);
            double d = to.length();
            if (d > range + 0.6 || Math.abs(dy) > 3) {
                continue;
            }
            if (d < 1.0 || to.normalize().dot(forward) >= cos) {
                hit.accept(p);
            }
        }
    }

    /** Animation length in ticks (from the model), 40 when unknown. */
    protected int length(String animation) {
        return kr.toxicity.model.api.BetterModel.model(fight.kind.id())
            .flatMap(r -> r.animation(animation))
            .map(a -> Math.round(a.length() * 20))
            .orElse(40);
    }
}
