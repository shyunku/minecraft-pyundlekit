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
 * Each such block becomes ore with a fixed chance (config ores.adamantite.chance), tuned so the total is
 * about 75% of the ancient debris in the same area.
 */
public final class OreGen extends BlockPopulator {
    public static final int MAX_Y = 28;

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
                    if (random.nextDouble() < chance) {
                        region.setBlockData(x, y, z, ore);
                    }
                }
            }
        }
    }
}
