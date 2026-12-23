package dev.shyunku.pyundlekit.event;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class EventRulesTest {
    @Test
    void meteorChanceGrowsPerPlayerUpToTheCap() {
        assertEquals(0, EventRules.meteorChance(0, 0.12, 0.6), 1e-9);
        assertEquals(0.12, EventRules.meteorChance(1, 0.12, 0.6), 1e-9);
        assertEquals(0.36, EventRules.meteorChance(3, 0.12, 0.6), 1e-9);
        assertEquals(0.6, EventRules.meteorChance(5, 0.12, 0.6), 1e-9);
        assertEquals(0.6, EventRules.meteorChance(10, 0.12, 0.6), 1e-9);
    }

    @Test
    void bloodChanceRisesUntilItHappens() {
        double c = 0.04;
        c = EventRules.nextBloodChance(c, false, 0.04, 0.02);
        assertEquals(0.06, c, 1e-9);
        c = EventRules.nextBloodChance(c, false, 0.04, 0.02);
        assertEquals(0.08, c, 1e-9);
        assertEquals(0.04, EventRules.nextBloodChance(c, true, 0.04, 0.02), 1e-9);
        assertEquals(1, EventRules.nextBloodChance(0.99, false, 0.04, 0.02), 1e-9);
    }

    @Test
    void bloodMoonRaisesTheMonsterLimit() {
        assertEquals(140, EventRules.spawnLimit(70, 2));
        assertEquals(105, EventRules.spawnLimit(70, 1.5));
        assertEquals(70, EventRules.spawnLimit(70, 1));
        assertEquals(70, EventRules.spawnLimit(70, 0.5));
        assertEquals(0, EventRules.spawnLimit(0, 2));
    }

    @Test
    void bloodMoonSpawnRate() {
        assertEquals(1, EventRules.extraSpawns(2, 0.99));
        assertEquals(0, EventRules.extraSpawns(1, 0));
        assertEquals(0, EventRules.extraSpawns(0.5, 0));
        assertEquals(1, EventRules.extraSpawns(1.5, 0.49));
        assertEquals(0, EventRules.extraSpawns(1.5, 0.5));
        assertEquals(3, EventRules.extraSpawns(3.5, 0.1));
        assertEquals(2, EventRules.extraSpawns(3.5, 0.9));
    }

    @Test
    void nightWindow() {
        assertFalse(EventRules.night(11999));
        assertTrue(EventRules.night(24000 * 5 + 12000));
        assertTrue(EventRules.night(24000 * 5 + 22999));
        assertFalse(EventRules.night(24000 * 5 + 23000));
        assertTrue(EventRules.rollTime(12000));
        assertFalse(EventRules.rollTime(13800));
        assertEquals(5, EventRules.day(24000 * 5 + 23999));
    }

    @Test
    void smokeIsFullThenFades() {
        long min = 1200;
        assertEquals(1, EventRules.smoke(0, 10 * min, 20 * min), 1e-9);
        assertEquals(1, EventRules.smoke(10 * min, 10 * min, 20 * min), 1e-9);
        assertEquals(0.5, EventRules.smoke(15 * min, 10 * min, 20 * min), 1e-9);
        assertEquals(0, EventRules.smoke(20 * min, 10 * min, 20 * min), 1e-9);
        assertEquals(0, EventRules.smoke(-1, 10 * min, 20 * min), 1e-9);
    }

    @Test
    void craterIsDeepestInTheMiddle() {
        assertEquals(3, EventRules.craterDepth(0, 5, 3));
        assertTrue(EventRules.craterDepth(5, 5, 3) >= 1);
        assertEquals(0, EventRules.craterDepth(6, 5, 3));
        int last = 99;
        for (int d = 0; d <= 5; d++) {
            int now = EventRules.craterDepth(d, 5, 3);
            assertTrue(now <= last);
            last = now;
        }
    }

    @Test
    void coreGivesOneToThreeTemplates() {
        java.util.List<Double> weights = java.util.List.of(60.0, 30.0, 10.0);
        int[] count = new int[4];
        for (int i = 0; i < 1000; i++) {
            count[EventRules.templates(weights, i / 1000.0)]++;
        }
        assertEquals(600, count[1], 1);
        assertEquals(300, count[2], 1);
        assertEquals(100, count[3], 1);
        assertEquals(1, EventRules.templates(java.util.List.of(), 0.5));
    }
}
