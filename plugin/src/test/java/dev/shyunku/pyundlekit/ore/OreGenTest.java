package dev.shyunku.pyundlekit.ore;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class OreGenTest {
    @Test
    void noneAtTheEndsAndMostAtThePeak() {
        assertEquals(0, OreGen.weight(4));
        assertEquals(0, OreGen.weight(32));
        assertEquals(0, OreGen.weight(-10));
        assertEquals(0, OreGen.weight(60));
        assertEquals(OreGen.SCALE, OreGen.weight(24), 1e-9);
    }

    @Test
    void growsUpToThePeakAndShrinksAfterIt() {
        for (int y = 4; y < 24; y++) {
            assertTrue(OreGen.weight(y) < OreGen.weight(y + 1), "Y " + y);
        }
        for (int y = 24; y < 32; y++) {
            assertTrue(OreGen.weight(y) > OreGen.weight(y + 1), "Y " + y);
        }
    }
}
