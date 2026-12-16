package dev.shyunku.pyundlekit.thirst;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class SickScaleTest {
    @Test
    void netherHalvesTheBottleChance() {
        assertEquals(0.5D, ThirstService.sickScale(1.0D, true, 0.5D), 1e-9);
        double[] tiers = {0.20, 0.10, 0.05, 0.02, 0.01};
        double[] nether = {0.10, 0.05, 0.025, 0.01, 0.005};
        double scale = ThirstService.sickScale(1.0D, true, 0.5D);
        for (int i = 0; i < tiers.length; i++) {
            assertEquals(nether[i], tiers[i] * scale, 1e-9);
        }
    }

    @Test
    void overworldAndHandDrinkUnchangedOutsideTheNether() {
        assertEquals(1.0D, ThirstService.sickScale(1.0D, false, 0.5D), 1e-9);
        assertEquals(0.5D, ThirstService.sickScale(0.5D, false, 0.5D), 1e-9);
    }

    @Test
    void negativeConfigMeansNoSickness() {
        assertEquals(0D, ThirstService.sickScale(1.0D, true, -1D), 1e-9);
    }
}
