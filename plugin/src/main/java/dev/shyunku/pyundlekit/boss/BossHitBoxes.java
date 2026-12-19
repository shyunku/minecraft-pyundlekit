package dev.shyunku.pyundlekit.boss;

import org.bukkit.World;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Husk;
import org.bukkit.util.BoundingBox;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;

/**
 * The boss body is a small invisible husk under a big BetterModel model. Shots and swings that reach the
 * model's box should count as hits on the husk; these boxes stand in for the model's shape.
 */
public final class BossHitBoxes {

    static final String KIND_TAG = "pyundle_kind_";
    /** Set on a body that plays its death animation: shots and swings pass through it. */
    static final String DEAD_TAG = "pyundle_boss_dead";

    private BossHitBoxes() {
    }

    /** The model box of a boss body or clone, or null for any other entity. */
    public static BoundingBox box(Entity e) {
        if (!(e instanceof Husk) || e.getScoreboardTags().contains(DEAD_TAG)) {
            return null;
        }
        for (String tag : e.getScoreboardTags()) {
            if (tag.startsWith(KIND_TAG)) {
                BossKind kind = BossKind.of(tag.substring(KIND_TAG.length()));
                if (kind == null) {
                    return null;
                }
                double half = kind.hitWidth() / 2;
                var at = e.getLocation();
                return new BoundingBox(at.getX() - half, at.getY(), at.getZ() - half,
                    at.getX() + half, at.getY() + kind.hitHeight(), at.getZ() + half);
            }
        }
        return null;
    }

    public static boolean isBody(Entity e) {
        return box(e) != null;
    }

    /** A hit on a boss body along a ray. */
    public record Hit(Husk body, Vector at, double distance) {
    }

    /** The nearest boss body whose model box the ray meets within max blocks, skipping the given ones. */
    public static Hit trace(World world, Vector from, Vector dir, double max, java.util.function.Predicate<Entity> skip) {
        Hit best = null;
        for (Husk h : world.getEntitiesByClass(Husk.class)) {
            if (h.isDead() || skip.test(h)) {
                continue;
            }
            BoundingBox box = box(h);
            if (box == null || box.getCenter().distanceSquared(from) > (max + 8) * (max + 8)) {
                continue;
            }
            RayTraceResult r = box.contains(from) ? new RayTraceResult(from.clone()) : box.rayTrace(from, dir, max);
            if (r == null) {
                continue;
            }
            double d = r.getHitPosition().distance(from);
            if (d <= max && (best == null || d < best.distance)) {
                best = new Hit(h, r.getHitPosition(), d);
            }
        }
        return best;
    }
}
