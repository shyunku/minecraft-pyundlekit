package dev.shyunku.pyundlekit.ore;

import java.util.Arrays;
import org.bukkit.Chunk;
import org.bukkit.NamespacedKey;
import org.bukkit.block.Block;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;

/**
 * Where our mushroom-carrier blocks (astrite, adamantite and meteor blocks) really are, in the chunk's persistent
 * data. A vanilla mushroom block can end up in the same block state (every face off), so the state alone does not
 * prove a block is ours: only a position listed here is.
 */
final class OreRegistry {
    private static final NamespacedKey KEY = new NamespacedKey(OreItems.NS, "ore_blocks");
    private static final NamespacedKey SCANNED = new NamespacedKey(OreItems.NS, "ore_blocks_scanned");

    private OreRegistry() {
    }

    /** Packs a block position inside its chunk into one int: y (+2048) in the high bits, then x and z. */
    static int pack(int x, int y, int z) {
        return ((y + 2048) << 8) | ((x & 15) << 4) | (z & 15);
    }

    static boolean has(Block block) {
        int[] values = read(block.getChunk());
        return values.length > 0 && Arrays.binarySearch(values, pack(block.getX(), block.getY(), block.getZ())) >= 0;
    }

    static void add(Block block) {
        Chunk chunk = block.getChunk();
        int[] values = read(chunk);
        int packed = pack(block.getX(), block.getY(), block.getZ());
        int index = Arrays.binarySearch(values, packed);
        if (index >= 0) {
            return;
        }
        int[] next = new int[values.length + 1];
        int at = -index - 1;
        System.arraycopy(values, 0, next, 0, at);
        next[at] = packed;
        System.arraycopy(values, at, next, at + 1, values.length - at);
        chunk.getPersistentDataContainer().set(KEY, PersistentDataType.INTEGER_ARRAY, next);
    }

    static void remove(Block block) {
        Chunk chunk = block.getChunk();
        int[] values = read(chunk);
        int index = values.length == 0 ? -1 : Arrays.binarySearch(values, pack(block.getX(), block.getY(), block.getZ()));
        if (index < 0) {
            return;
        }
        PersistentDataContainer pdc = chunk.getPersistentDataContainer();
        if (values.length == 1) {
            pdc.remove(KEY);
            return;
        }
        int[] next = new int[values.length - 1];
        System.arraycopy(values, 0, next, 0, index);
        System.arraycopy(values, index + 1, next, index, values.length - index - 1);
        pdc.set(KEY, PersistentDataType.INTEGER_ARRAY, next);
    }

    static int count(Chunk chunk) {
        return read(chunk).length;
    }

    static boolean scanned(Chunk chunk) {
        return chunk.getPersistentDataContainer().has(SCANNED, PersistentDataType.BYTE);
    }

    static void markScanned(Chunk chunk) {
        chunk.getPersistentDataContainer().set(SCANNED, PersistentDataType.BYTE, (byte) 1);
    }

    private static int[] read(Chunk chunk) {
        int[] values = chunk.getPersistentDataContainer().get(KEY, PersistentDataType.INTEGER_ARRAY);
        return values == null ? new int[0] : values;
    }
}
