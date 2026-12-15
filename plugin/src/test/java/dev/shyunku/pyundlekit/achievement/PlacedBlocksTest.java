package dev.shyunku.pyundlekit.achievement;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;
import org.junit.jupiter.api.Test;

class PlacedBlocksTest {
    @Test
    void packIsUniqueInsideAChunkAndKeepsHeightOrder() {
        Set<Integer> seen = new HashSet<>();
        for (int y = -64; y < 320; y += 7) {
            for (int x = 0; x < 16; x++) {
                for (int z = 0; z < 16; z++) {
                    assertTrue(seen.add(PlacedBlocks.pack(x, y, z)));
                }
            }
        }
        assertTrue(PlacedBlocks.pack(0, -64, 0) < PlacedBlocks.pack(0, -63, 0));
        assertTrue(PlacedBlocks.pack(15, -64, 15) < PlacedBlocks.pack(0, -63, 0));
    }

    @Test
    void negativeWorldCoordinatesWrapIntoTheChunk() {
        assertEquals(PlacedBlocks.pack(15, 10, 15), PlacedBlocks.pack(-1, 10, -1));
        assertNotEquals(PlacedBlocks.pack(0, 10, 0), PlacedBlocks.pack(-1, 10, -1));
    }

    @Test
    void insertAndRemoveKeepTheArraySorted() {
        int[] values = new int[0];
        int[] packed = {PlacedBlocks.pack(3, 70, 2), PlacedBlocks.pack(1, -60, 9), PlacedBlocks.pack(8, 200, 0)};
        for (int value : packed) {
            int index = Arrays.binarySearch(values, value);
            values = PlacedBlocks.insert(values, -index - 1, value);
        }
        int[] sorted = packed.clone();
        Arrays.sort(sorted);
        assertArrayEquals(sorted, values);

        values = PlacedBlocks.remove(values, Arrays.binarySearch(values, packed[0]));
        assertEquals(2, values.length);
        assertTrue(Arrays.binarySearch(values, packed[0]) < 0);
        assertTrue(Arrays.binarySearch(values, packed[1]) >= 0);
    }
}
