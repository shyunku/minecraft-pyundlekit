package dev.shyunku.pyundlekit.boss;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.UUID;
import org.junit.jupiter.api.Test;

class FarmGuardTest {
    private static final UUID WORLD = UUID.randomUUID();

    @Test
    void usualNightCoversThreeByThreeChunksForFiveMinutes() {
        FarmGuard guard = new FarmGuard();
        assertEquals(1, guard.factor(WORLD, 0, 0, 100, false));
        guard.born(WORLD, 0, 0, 100);
        assertEquals(0.1, guard.factor(WORLD, 0, 0, 100, false));
        assertEquals(0.1, guard.factor(WORLD, 1, -1, 100 + 5999, false));
        assertEquals(1, guard.factor(WORLD, 1, -1, 100 + 6000, false));
        assertEquals(1, guard.factor(WORLD, 2, 0, 100, false));
        assertEquals(1, guard.factor(UUID.randomUUID(), 0, 0, 100, false));
    }

    @Test
    void bloodMoonCoversOneChunkForSeventyFiveSeconds() {
        FarmGuard guard = new FarmGuard();
        guard.born(WORLD, 0, 0, 100);
        assertEquals(0.1, guard.factor(WORLD, 0, 0, 100 + 1499, true));
        assertEquals(1, guard.factor(WORLD, 0, 0, 100 + 1500, true));
        assertEquals(1, guard.factor(WORLD, 1, 0, 100, true));
    }

    @Test
    void anotherEliteRenewsTheTime() {
        FarmGuard guard = new FarmGuard();
        guard.born(WORLD, 0, 0, 0);
        guard.born(WORLD, 0, 0, 5000);
        assertEquals(0.1, guard.factor(WORLD, 0, 0, 10999, false));
        assertEquals(1, guard.factor(WORLD, 0, 0, 11000, false));
    }
}
