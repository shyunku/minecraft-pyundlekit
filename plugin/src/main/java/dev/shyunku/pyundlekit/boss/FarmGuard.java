package dev.shyunku.pyundlekit.boss;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Mob-farm guard (owner 2026-12-22): for 5 minutes after an elite appears, the 3x3 chunks around it make elites 10x less
 * often. Another one inside renews the 5 minutes; kept in memory only. During a blood moon (owner 2026-12-23, #70) it is
 * eased by 75%: only the elite's own chunk, for 75 seconds.
 */
final class FarmGuard {
    static final int RADIUS = 1;
    static final long TICKS = 5 * 60 * 20;
    static final int EASED_RADIUS = 0;
    static final long EASED_TICKS = TICKS / 4;
    static final double FACTOR = 0.1;

    private record Spot(UUID world, int x, int z) {
    }

    /** The last time an elite appeared in a chunk. */
    private final Map<Spot, Long> born = new HashMap<>();

    void born(UUID world, int chunkX, int chunkZ, long tick) {
        born.put(new Spot(world, chunkX, chunkZ), tick);
        if (born.size() > 4096) {
            born.values().removeIf(at -> tick - at >= TICKS);
        }
    }

    /** What the elite chance in this chunk is multiplied by now. */
    double factor(UUID world, int chunkX, int chunkZ, long tick, boolean eased) {
        int r = eased ? EASED_RADIUS : RADIUS;
        long ticks = eased ? EASED_TICKS : TICKS;
        for (int dx = -r; dx <= r; dx++) {
            for (int dz = -r; dz <= r; dz++) {
                Long at = born.get(new Spot(world, chunkX + dx, chunkZ + dz));
                if (at != null && tick - at < ticks) {
                    return FACTOR;
                }
            }
        }
        return 1;
    }
}
