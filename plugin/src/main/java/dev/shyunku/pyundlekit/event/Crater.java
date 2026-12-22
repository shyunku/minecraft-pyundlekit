package dev.shyunku.pyundlekit.event;

import dev.shyunku.pyundlekit.ore.OreBlocks;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import org.bukkit.Material;
import org.bukkit.Tag;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.TileState;
import org.bukkit.block.data.BlockData;

/**
 * The crater of one meteor (#39.6): a bowl lined with burnt rock and magma, trees over it gone, fires in it and around
 * it, and in the middle the upper half of the meteor, half as wide as the crater: meteor blocks among burnt rock, the
 * core on top. Changes natural blocks only. {@link #step} places a few hundred blocks per tick.
 */
final class Crater {
    private static final int PER_TICK = 256;
    private static final int LOG_CAP = 400;
    /** Fires reach this far beyond the edge. */
    static final int FIRE_REACH = 5;

    /** ore: one of our block ids, or null for a plain block. physics: neighbours react (leaves left without a trunk decay). */
    private record Change(Block block, BlockData data, String ore, boolean physics) {
    }

    private final OreBlocks ores;
    private final NaturalGround ground;
    private final Map<Long, Change> changes = new LinkedHashMap<>();
    private final List<Change> queue = new ArrayList<>();
    private int next;
    final Block core;

    Crater(OreBlocks ores, NaturalGround ground, Block middle, EventSettings settings, Random random) {
        this.ores = ores;
        this.ground = ground;
        World w = middle.getWorld();
        int x = middle.getX();
        int y = middle.getY();
        int z = middle.getZ();
        int radius = settings.craterRadius();
        int reach = radius + 3;
        Set<Block> logs = new HashSet<>();
        for (int dx = -reach; dx <= reach; dx++) {
            for (int dz = -reach; dz <= reach; dz++) {
                double d = Math.hypot(dx, dz) + random.nextDouble() * 0.7 - 0.35;
                int top = NaturalGround.top(w, x + dx, z + dz);
                int depth = EventRules.craterDepth(d, radius, settings.craterDepth());
                if (depth > 0) {
                    int floor = Math.min(y - depth, top);
                    clear(w, x + dx, z + dz, floor + 1, y + 8, logs);
                    lay(w.getBlockAt(x + dx, floor, z + dz), lining(random));
                    lay(w.getBlockAt(x + dx, floor - 1, z + dz), lining(random));
                } else if (d <= reach && random.nextDouble() < 0.85 - (d - radius) * 0.22) {
                    clear(w, x + dx, z + dz, top + 1, top + 2, logs);
                    lay(w.getBlockAt(x + dx, top, z + dz), rim(random));
                }
            }
        }
        trees(logs, x, z);
        rock(w, x, y - EventRules.craterDepth(0, radius, settings.craterDepth()), z, settings, random);
        core = w.getBlockAt(x, y - EventRules.craterDepth(0, radius, settings.craterDepth()) + 3, z);
        ours(core, OreBlocks.CORE);
        fires(w, x, z, radius, random);
        queue.addAll(changes.values());
    }

    /**
     * Three layers of the ball on the floor of the bowl. The number of meteor blocks is fixed by the settings (they are
     * the server's only astrite), so the rest of the ball is burnt rock; the meteor blocks go where they can be seen.
     */
    private void rock(World w, int x, int floor, int z, EventSettings settings, Random random) {
        double wide = settings.craterRadius() * 0.5;
        List<int[]> seen = new ArrayList<>();
        int reach = (int) Math.ceil(wide);
        for (int dx = -reach; dx <= reach; dx++) {
            for (int dz = -reach; dz <= reach; dz++) {
                double d = Math.hypot(dx, dz);
                boolean top = d > 0 && d < 1.1 && random.nextInt(5) < 3;
                boolean second = d < wide * 0.68;
                boolean first = d < wide - 0.1 - (random.nextInt(4) == 0 ? 0.4 : 0);
                if (first || second) {
                    lay(w.getBlockAt(x + dx, floor + 1, z + dz), burnt(random));
                }
                if (second) {
                    lay(w.getBlockAt(x + dx, floor + 2, z + dz), burnt(random));
                }
                if (top) {
                    lay(w.getBlockAt(x + dx, floor + 3, z + dz), burnt(random));
                }
                if (d > 0 && (first || second)) {
                    seen.add(new int[] {dx, top ? 3 : second ? 2 : 1, dz});
                }
            }
        }
        Collections.shuffle(seen, random);
        seen.sort(Comparator.comparingInt(c -> -c[1])); // the top ones first
        int blocks = settings.blocksMin() + random.nextInt(settings.blocksMax() - settings.blocksMin() + 1);
        for (int[] c : seen.subList(0, Math.min(blocks, seen.size()))) {
            ours(w.getBlockAt(x + c[0], floor + c[1], z + c[2]), "meteor_block");
        }
    }

    /** Fires on the lining, and fewer and fewer further out. */
    private void fires(World w, int x, int z, int radius, Random random) {
        int reach = radius + FIRE_REACH;
        for (int dx = -reach; dx <= reach; dx++) {
            for (int dz = -reach; dz <= reach; dz++) {
                double d = Math.hypot(dx, dz);
                if (d < radius * 0.5 + 0.5 || d > reach || random.nextDouble() > (d <= radius ? 0.16 : 0.15 * (1 - (d - radius) / (FIRE_REACH + 1)))) {
                    continue;
                }
                // on what the ground will be here, not on what it is now
                int y = NaturalGround.top(w, x + dx, z + dz) + 1;
                for (Change below; (below = changes.get(key(w.getBlockAt(x + dx, y - 1, z + dz)))) != null && below.ore() == null && below.data().getMaterial().isAir(); ) {
                    y--;
                }
                Block at = w.getBlockAt(x + dx, y, z + dz);
                Change ground = changes.get(key(at.getRelative(0, -1, 0)));
                Material under = ground == null ? at.getRelative(0, -1, 0).getType() : ground.ore() != null ? Material.AIR : ground.data().getMaterial();
                if (under.isOccluding() && (at.getType().isAir() || NaturalGround.plant(at.getType()) || changes.containsKey(key(at)))) {
                    lay(at, Material.FIRE);
                }
            }
        }
    }

    private static Material lining(Random random) {
        int n = random.nextInt(100);
        return n < 40 ? Material.BLACKSTONE : n < 58 ? Material.BASALT : n < 75 ? Material.COBBLED_DEEPSLATE : Material.MAGMA_BLOCK;
    }

    private static Material rim(Random random) {
        int n = random.nextInt(100);
        return n < 60 ? Material.COARSE_DIRT : n < 90 ? Material.BLACKSTONE : Material.MAGMA_BLOCK;
    }

    private static Material burnt(Random random) {
        int n = random.nextInt(100);
        return n < 50 ? Material.BLACKSTONE : n < 65 ? Material.SMOOTH_BASALT : Material.MAGMA_BLOCK;
    }

    private static long key(Block b) {
        return (b.getX() & 0x3FFFFFFL) << 38 | (b.getZ() & 0x3FFFFFFL) << 12 | b.getY() & 0xFFFL;
    }

    private void put(Block b, BlockData data, String ore, boolean physics) {
        changes.remove(key(b));
        changes.put(key(b), new Change(b, data, ore, physics));
    }

    private void lay(Block b, Material m) {
        put(b, m.createBlockData(), null, false);
    }

    private void ours(Block b, String id) {
        put(b, null, id, false);
    }

    /** Empties a column from one height to another, and takes the plants, leaves and logs above it. */
    private void clear(World w, int x, int z, int from, int to, Set<Block> logs) {
        for (int y = from; y <= Math.min(to + 40, w.getMaxHeight() - 1); y++) {
            Block b = w.getBlockAt(x, y, z);
            Material m = b.getType();
            if (m.isAir()) {
                continue;
            }
            if (Tag.LOGS.isTagged(m)) {
                logs.add(b);
            }
            if (y <= to || NaturalGround.plant(m)) {
                put(b, Material.AIR.createBlockData(), null, NaturalGround.plant(m));
            }
        }
    }

    /** Whole trees whose trunk stood in the crater, so no half trees hang in the air. */
    private void trees(Set<Block> logs, int x, int z) {
        ArrayDeque<Block> open = new ArrayDeque<>(logs);
        while (!open.isEmpty() && logs.size() < LOG_CAP) {
            Block b = open.poll();
            for (int dx = -1; dx <= 1; dx++) {
                for (int dy = 0; dy <= 1; dy++) {
                    for (int dz = -1; dz <= 1; dz++) {
                        Block n = b.getRelative(dx, dy, dz);
                        if (Math.hypot(n.getX() - x, n.getZ() - z) < 14 && Tag.LOGS.isTagged(n.getType()) && ground.free(n) && logs.add(n)) {
                            put(n, Material.AIR.createBlockData(), null, true);
                            open.add(n);
                        }
                    }
                }
            }
        }
    }

    /** Places the next blocks; false once all are placed. */
    boolean step() {
        int end = Math.min(queue.size(), next + PER_TICK);
        for (; next < end; next++) {
            Change c = queue.get(next);
            // somebody may have built here while it fell; the core and its blocks still need their place
            if (c.ore() == null && (!ground.free(c.block()) || c.block().getState(false) instanceof TileState)) {
                continue;
            }
            if (c.ore() != null) {
                ores.place(c.block(), c.ore());
            } else {
                c.block().setBlockData(c.data(), c.physics());
            }
        }
        return next < queue.size();
    }
}
