package dev.shyunku.pyundlekit.ore;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import org.bukkit.Material;
import org.bukkit.block.data.BlockData;
import org.bukkit.block.data.Levelled;
import org.bukkit.generator.BlockPopulator;
import org.bukkit.generator.LimitedRegion;
import org.bukkit.generator.WorldInfo;

/**
 * Adamantite ore in new Nether chunks, only in netherrack whose top face touches a lava source, between Y 4 and 32.
 * Each such spot starts a cluster with the chance from the config (ores.adamantite.chance) times {@link #weight}:
 * most at Y 24, less and less up and down, none at Y 4 and 32. A cluster is 2 to 6 ores
 * (2: 25%, 3: 25%, 4: 20%, 5: 15%, 6: 15%, 3.7 on average) spreading sideways on the same layer, so every block
 * of it has lava right above. A cluster never starts or grows next to another one, so touching ore is at most
 * 6 blocks; a spot with room for fewer than 2 is skipped, and a cluster with less room than rolled stays smaller.
 * A cluster stays inside its chunk.
 * The chance is tuned so the total is about 160% of the ancient debris (in blocks) in the same area.
 */
public final class OreGen extends BlockPopulator {
    public static final int MIN_Y = 4;
    public static final int PEAK_Y = 24;
    public static final int MAX_Y = 32;
    /**
     * Keeps the total the same as with the even chance at Y 28 or below that came before. Taken from the ore placed
     * in the same 2178 chunks with both rules, not from the spots: wide lava floors have room for more of it.
     */
    static final double SCALE = 1.23;
    /** Average ores per cluster, from the size chances in populate. */
    public static final double MEAN_CLUSTER = 3.7;
    private static final int MIN_SIZE = 2;

    private static final int[][] SIDES = {{1, 0, 0}, {-1, 0, 0}, {0, 1, 0}, {0, -1, 0}, {0, 0, 1}, {0, 0, -1}};
    private static final int[][] FLAT = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};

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
        for (int x = bx; x < bx + 16; x++) {
            for (int z = bz; z < bz + 16; z++) {
                for (int y = MIN_Y + 1; y < MAX_Y; y++) {
                    if (!spot(region, x, y, z) || random.nextDouble() >= chance * weight(y)) {
                        continue;
                    }
                    List<int[]> cluster = plan(region, random, bx, bz, x, y, z, size(random));
                    if (cluster.size() >= MIN_SIZE) {
                        for (int[] c : cluster) {
                            region.setBlockData(c[0], c[1], c[2], ore);
                        }
                    }
                }
            }
        }
    }

    /** What the config chance is multiplied by at this height: a straight line up to PEAK_Y and down again. */
    public static double weight(int y) {
        if (y <= MIN_Y || y >= MAX_Y) {
            return 0;
        }
        return SCALE * (y <= PEAK_Y ? (y - MIN_Y) / (double) (PEAK_Y - MIN_Y) : (MAX_Y - y) / (double) (MAX_Y - PEAK_Y));
    }

    private static int size(Random random) {
        double r = random.nextDouble();
        return r < 0.25 ? 2 : r < 0.50 ? 3 : r < 0.70 ? 4 : r < 0.85 ? 5 : 6;
    }

    /** Netherrack inside the region with a lava source right above it. */
    private static boolean spot(LimitedRegion region, int x, int y, int z) {
        if (!region.isInRegion(x, y, z) || !region.isInRegion(x, y + 1, z) || region.getType(x, y, z) != Material.NETHERRACK) {
            return false;
        }
        BlockData above = region.getBlockData(x, y + 1, z);
        return above.getMaterial() == Material.LAVA && above instanceof Levelled lv && lv.getLevel() == 0;
    }

    /**
     * Picks up to {@code size} spots on one layer, each touching the cluster sideways and no other ore. The cluster
     * stays inside this chunk: blocks written into a neighbour that is not decorated yet could be overwritten later.
     */
    private List<int[]> plan(LimitedRegion region, Random random, int bx, int bz, int x, int y, int z, int size) {
        List<int[]> cluster = new ArrayList<>();
        if (touchesOre(region, x, y, z)) {
            return cluster;
        }
        cluster.add(new int[] {x, y, z});
        while (cluster.size() < size) {
            List<int[]> next = new ArrayList<>();
            for (int[] c : cluster) {
                for (int[] d : FLAT) {
                    int nx = c[0] + d[0], nz = c[2] + d[1];
                    if (nx >= bx && nx < bx + 16 && nz >= bz && nz < bz + 16 && !contains(cluster, nx, y, nz) && !contains(next, nx, y, nz)
                        && spot(region, nx, y, nz) && !touchesOre(region, nx, y, nz)) {
                        next.add(new int[] {nx, y, nz});
                    }
                }
            }
            if (next.isEmpty()) {
                break;
            }
            cluster.add(next.get(random.nextInt(next.size())));
        }
        return cluster;
    }

    private static boolean contains(List<int[]> list, int x, int y, int z) {
        for (int[] c : list) {
            if (c[0] == x && c[1] == y && c[2] == z) {
                return true;
            }
        }
        return false;
    }

    /** True if a face of this block touches ore already in the world, so clusters never merge. */
    private boolean touchesOre(LimitedRegion region, int x, int y, int z) {
        for (int[] d : SIDES) {
            int nx = x + d[0], ny = y + d[1], nz = z + d[2];
            if (region.isInRegion(nx, ny, nz) && region.getBlockData(nx, ny, nz).equals(ore)) {
                return true;
            }
        }
        return false;
    }
}
