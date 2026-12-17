package dev.shyunku.pyundlekit.ore;

import java.util.Random;
import org.bukkit.Material;
import org.bukkit.block.data.BlockData;
import org.bukkit.block.data.Levelled;
import org.bukkit.generator.BlockPopulator;
import org.bukkit.generator.LimitedRegion;
import org.bukkit.generator.WorldInfo;

/**
 * Adamantite ore in new Nether chunks: netherrack whose top face touches a lava source, at Y 28 or below.
 * Each such block starts a cluster with a fixed chance (config ores.adamantite.chance). A cluster is 1 to 3
 * ores (1: 40%, 2: 35%, 3: 25%, 1.85 on average) that grows into touching netherrack below or beside it.
 * A cluster never starts or grows next to another one, so touching ore is at most 3 blocks.
 * The chance is tuned so the total is about 125% of the ancient debris (in blocks) in the same area.
 */
public final class OreGen extends BlockPopulator {
    public static final int MAX_Y = 28;
    /** Average ores per cluster, from the size chances in populate. */
    public static final double MEAN_CLUSTER = 1.85;

    private final BlockData ore;
    private final double chance;

    public OreGen(BlockData ore, double chance) {
        this.ore = ore;
        this.chance = chance;
    }

    @Override
    public void populate(WorldInfo worldInfo, Random random, int chunkX, int chunkZ, LimitedRegion region) {
        int bx = chunkX << 4;
        int bz = chunkZ << 4;
        int minY = worldInfo.getMinHeight();
        for (int x = bx; x < bx + 16; x++) {
            for (int z = bz; z < bz + 16; z++) {
                for (int y = minY; y <= MAX_Y; y++) {
                    if (region.getType(x, y, z) != Material.NETHERRACK) {
                        continue;
                    }
                    BlockData above = region.getBlockData(x, y + 1, z);
                    if (above.getMaterial() != Material.LAVA || !(above instanceof Levelled lv) || lv.getLevel() != 0) {
                        continue;
                    }
                    if (random.nextDouble() < chance && !touchesOre(region, x, y, z, java.util.List.of())) {
                        region.setBlockData(x, y, z, ore);
                        double roll = random.nextDouble();
                        grow(region, random, x, y, z, roll < 0.4 ? 0 : roll < 0.75 ? 1 : 2);
                    }
                }
            }
        }
    }

    private static final int[][] SIDES = {{1, 0, 0}, {-1, 0, 0}, {0, 1, 0}, {0, -1, 0}, {0, 0, 1}, {0, 0, -1}};

    /** True if a face of this block touches an ore outside the given cluster, so clusters never merge past 3. */
    private boolean touchesOre(LimitedRegion region, int x, int y, int z, java.util.List<int[]> cluster) {
        for (int[] d : SIDES) {
            int nx = x + d[0], ny = y + d[1], nz = z + d[2];
            if (!region.isInRegion(nx, ny, nz) || !region.getBlockData(nx, ny, nz).equals(ore)) {
                continue;
            }
            boolean own = false;
            for (int[] c : cluster) {
                if (c[0] == nx && c[1] == ny && c[2] == nz) {
                    own = true;
                    break;
                }
            }
            if (!own) {
                return true;
            }
        }
        return false;
    }

    private static final int[][] GROW = {{0, -1, 0}, {1, 0, 0}, {-1, 0, 0}, {0, 0, 1}, {0, 0, -1}};

    /** Adds up to {@code extra} ores next to the cluster so far, each on netherrack below or beside an ore in it. */
    private void grow(LimitedRegion region, Random random, int x, int y, int z, int extra) {
        java.util.List<int[]> cluster = new java.util.ArrayList<>();
        cluster.add(new int[] {x, y, z});
        for (int n = 0; n < extra; n++) {
            java.util.List<int[]> spots = new java.util.ArrayList<>();
            for (int[] c : cluster) {
                for (int[] d : GROW) {
                    int nx = c[0] + d[0], ny = c[1] + d[1], nz = c[2] + d[2];
                    if (region.isInRegion(nx, ny, nz) && region.getType(nx, ny, nz) == Material.NETHERRACK
                        && !touchesOre(region, nx, ny, nz, cluster)) {
                        spots.add(new int[] {nx, ny, nz});
                    }
                }
            }
            if (spots.isEmpty()) {
                return;
            }
            int[] s = spots.get(random.nextInt(spots.size()));
            region.setBlockData(s[0], s[1], s[2], ore);
            cluster.add(s);
        }
    }
}
