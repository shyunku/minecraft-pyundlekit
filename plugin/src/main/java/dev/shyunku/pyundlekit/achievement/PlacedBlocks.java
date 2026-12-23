package dev.shyunku.pyundlekit.achievement;

import java.util.Arrays;
import java.util.List;
import java.util.Set;
import org.bukkit.Chunk;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.BlockState;
import org.bukkit.entity.FallingBlock;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBurnEvent;
import org.bukkit.event.block.BlockExplodeEvent;
import org.bukkit.event.block.BlockFadeEvent;
import org.bukkit.event.block.BlockGrowEvent;
import org.bukkit.event.block.BlockPistonExtendEvent;
import org.bukkit.event.block.BlockPistonRetractEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.block.BlockSpreadEvent;
import org.bukkit.event.block.LeavesDecayEvent;
import org.bukkit.event.entity.EntityChangeBlockEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.world.StructureGrowEvent;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;

/**
 * Remembers which blocks a player placed, in the chunk's persistent data, so mining, chopping
 * and block-break achievements count only naturally generated blocks.
 * Crops are planted by players too, so farming does not look at this.
 */
public final class PlacedBlocks implements Listener {
    /** Plants that grow upwards block by block: breaking one part brings down everything above it. */
    static final Set<Material> COLUMN_PLANTS = Set.of(Material.SUGAR_CANE, Material.CACTUS, Material.BAMBOO, Material.KELP, Material.KELP_PLANT);

    private final NamespacedKey key;

    public PlacedBlocks(Plugin plugin) {
        this.key = new NamespacedKey(plugin, "placed_blocks");
    }

    /** Packs a block position inside its chunk into one int: y (+2048) in the high bits, then x and z. */
    static int pack(int x, int y, int z) {
        return ((y + 2048) << 8) | ((x & 15) << 4) | (z & 15);
    }

    public boolean isPlaced(Block block) {
        int[] values = read(block.getChunk());
        return Arrays.binarySearch(values, pack(block.getX(), block.getY(), block.getZ())) >= 0;
    }

    /** How many player-placed blocks are within r blocks of this column (sideways), at minY or higher? Counts loaded chunks only. */
    public int countNear(org.bukkit.World world, int x, int z, int r, int minY) {
        int count = 0;
        for (int cx = x - r >> 4; cx <= x + r >> 4; cx++) {
            for (int cz = z - r >> 4; cz <= z + r >> 4; cz++) {
                if (!world.isChunkLoaded(cx, cz)) {
                    continue;
                }
                for (int packed : read(world.getChunkAt(cx, cz))) {
                    int bx = (cx << 4) + (packed >> 4 & 15);
                    int bz = (cz << 4) + (packed & 15);
                    if ((packed >> 8) - 2048 >= minY && Math.abs(bx - x) <= r && Math.abs(bz - z) <= r) {
                        count++;
                    }
                }
            }
        }
        return count;
    }

    public void markPlaced(Block block) {
        Chunk chunk = block.getChunk();
        int[] values = read(chunk);
        int packed = pack(block.getX(), block.getY(), block.getZ());
        int index = Arrays.binarySearch(values, packed);
        if (index >= 0) {
            return;
        }
        write(chunk, insert(values, -index - 1, packed));
    }

    public void clear(Block block) {
        Chunk chunk = block.getChunk();
        int[] values = read(chunk);
        if (values.length == 0) {
            return;
        }
        int index = Arrays.binarySearch(values, pack(block.getX(), block.getY(), block.getZ()));
        if (index < 0) {
            return;
        }
        write(chunk, remove(values, index));
    }

    static int[] insert(int[] values, int index, int packed) {
        int[] next = new int[values.length + 1];
        System.arraycopy(values, 0, next, 0, index);
        next[index] = packed;
        System.arraycopy(values, index, next, index + 1, values.length - index);
        return next;
    }

    static int[] remove(int[] values, int index) {
        int[] next = new int[values.length - 1];
        System.arraycopy(values, 0, next, 0, index);
        System.arraycopy(values, index + 1, next, index, values.length - index - 1);
        return next;
    }

    private int[] read(Chunk chunk) {
        int[] values = chunk.getPersistentDataContainer().get(key, PersistentDataType.INTEGER_ARRAY);
        return values == null ? new int[0] : values;
    }

    private void write(Chunk chunk, int[] values) {
        PersistentDataContainer container = chunk.getPersistentDataContainer();
        if (values.length == 0) {
            container.remove(key);
        } else {
            container.set(key, PersistentDataType.INTEGER_ARRAY, values);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent event) {
        markPlaced(event.getBlockPlaced());
    }

    // Breaking is handled by AchievementListener, which reads the mark, counts, then clears it.

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onEntityExplode(EntityExplodeEvent event) {
        clearAll(event.blockList());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBlockExplode(BlockExplodeEvent event) {
        clearAll(event.blockList());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBurn(BlockBurnEvent event) {
        clear(event.getBlock());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onFade(BlockFadeEvent event) {
        clear(event.getBlock());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onDecay(LeavesDecayEvent event) {
        clear(event.getBlock());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onEntityChange(EntityChangeBlockEvent event) {
        Block block = event.getBlock();
        if (event.getEntity() instanceof FallingBlock falling) {
            // sand, gravel and the like that a player placed stay placed where they land
            PersistentDataContainer data = falling.getPersistentDataContainer();
            boolean starts = block.getType() == falling.getBlockData().getMaterial();
            if (starts && isPlaced(block)) {
                data.set(key, PersistentDataType.BYTE, (byte) 1);
            } else if (!starts && data.has(key, PersistentDataType.BYTE)) {
                markPlaced(block);
                return;
            }
        }
        clear(block);
    }

    /** A new part of a sugar cane or cactus; an old mark there is from a plant that is gone (water, a piston). */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPlantGrow(BlockGrowEvent event) {
        if (COLUMN_PLANTS.contains(event.getNewState().getType()) && !COLUMN_PLANTS.contains(event.getBlock().getType())) {
            clear(event.getBlock());
        }
    }

    /** The same for bamboo and kelp, which grow with this event. */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPlantSpread(BlockSpreadEvent event) {
        if (COLUMN_PLANTS.contains(event.getNewState().getType()) && !COLUMN_PLANTS.contains(event.getBlock().getType())) {
            clear(event.getBlock());
        }
    }

    /** A sapling that grows into a tree is no longer a placed block. */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onGrow(StructureGrowEvent event) {
        clear(event.getLocation().getBlock());
        for (BlockState state : event.getBlocks()) {
            clear(state.getBlock());
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPistonExtend(BlockPistonExtendEvent event) {
        shift(event.getBlocks(), event.getDirection());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPistonRetract(BlockPistonRetractEvent event) {
        shift(event.getBlocks(), event.getDirection());
    }

    private void shift(List<Block> blocks, BlockFace direction) {
        List<Block> placed = blocks.stream().filter(this::isPlaced).toList();
        placed.forEach(this::clear);
        for (Block block : placed) {
            markPlaced(block.getRelative(direction));
        }
    }

    private void clearAll(List<Block> blocks) {
        for (Block block : blocks) {
            clear(block);
        }
    }
}
