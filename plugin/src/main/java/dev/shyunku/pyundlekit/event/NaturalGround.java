package dev.shyunku.pyundlekit.event;

import dev.shyunku.pyundlekit.achievement.PlacedBlocks;
import dev.shyunku.pyundlekit.ore.OreBlocks;
import java.util.EnumSet;
import java.util.Set;
import org.bukkit.HeightMap;
import org.bukkit.Material;
import org.bukkit.Tag;
import org.bukkit.World;
import org.bukkit.block.Block;

/** Which blocks a meteor may touch: only what the world made itself (no buildings, no player blocks). */
final class NaturalGround {
    private static final Set<Material> TERRAIN = EnumSet.noneOf(Material.class);
    private static final Set<Material> PLANTS = EnumSet.noneOf(Material.class);

    static {
        for (Material m : Material.values()) {
            if (m.isLegacy() || !m.isBlock()) {
                continue;
            }
            String n = m.name();
            if (n.endsWith("_ORE") && !n.startsWith("NETHER") || n.endsWith("TERRACOTTA") && !n.contains("GLAZED")) {
                TERRAIN.add(m);
            }
            if (Tag.LEAVES.isTagged(m) || Tag.LOGS.isTagged(m) && !n.startsWith("STRIPPED_") || Tag.FLOWERS.isTagged(m)) {
                PLANTS.add(m);
            }
        }
        add(TERRAIN, "GRASS_BLOCK DIRT COARSE_DIRT PODZOL ROOTED_DIRT MUD MYCELIUM MOSS_BLOCK PALE_MOSS_BLOCK STONE GRANITE DIORITE ANDESITE"
            + " DEEPSLATE TUFF CALCITE GRAVEL SAND RED_SAND SANDSTONE RED_SANDSTONE CLAY SNOW_BLOCK POWDER_SNOW SMOOTH_BASALT DRIPSTONE_BLOCK INFESTED_STONE");
        add(PLANTS, "SHORT_GRASS TALL_GRASS FERN LARGE_FERN DEAD_BUSH BUSH FIREFLY_BUSH LEAF_LITTER WILDFLOWERS PINK_PETALS VINE SUGAR_CANE CACTUS"
            + " CACTUS_FLOWER SWEET_BERRY_BUSH BAMBOO SNOW BROWN_MUSHROOM RED_MUSHROOM MUSHROOM_STEM BROWN_MUSHROOM_BLOCK RED_MUSHROOM_BLOCK PUMPKIN MELON"
            + " HANGING_ROOTS GLOW_LICHEN MOSS_CARPET PALE_MOSS_CARPET PALE_HANGING_MOSS BEE_NEST COCOA SHORT_DRY_GRASS TALL_DRY_GRASS AZALEA"
            + " FLOWERING_AZALEA CREAKING_HEART RESIN_CLUMP POINTED_DRIPSTONE");
    }

    private final OreBlocks ores;
    private final PlacedBlocks placed;

    NaturalGround(OreBlocks ores, PlacedBlocks placed) {
        this.ores = ores;
        this.placed = placed;
    }

    private static void add(Set<Material> to, String names) {
        for (String name : names.split(" ")) {
            Material m = Material.getMaterial(name);
            if (m != null) {
                to.add(m);
            }
        }
    }

    static boolean terrain(Material m) {
        return TERRAIN.contains(m);
    }

    static boolean plant(Material m) {
        return PLANTS.contains(m);
    }

    /** Air, or a block the world made: a natural kind, not placed by a player and not one of ours. */
    boolean free(Block b) {
        Material m = b.getType();
        return m.isAir() || (TERRAIN.contains(m) || PLANTS.contains(m)) && (placed == null || !placed.isPlaced(b)) && ores.at(b) == null;
    }

    int placedNear(World w, int x, int z, int r, int minY) {
        return placed == null ? 0 : placed.countNear(w, x, z, r, minY);
    }

    /** The top terrain block of this column, under trees and plants; loads nothing (the chunk must be loaded). */
    static int top(World w, int x, int z) {
        int y = w.getHighestBlockYAt(x, z, HeightMap.MOTION_BLOCKING_NO_LEAVES);
        while (y > w.getMinHeight()) {
            Material m = w.getBlockAt(x, y, z).getType();
            if (!m.isAir() && !PLANTS.contains(m)) {
                break;
            }
            y--;
        }
        return y;
    }
}
