package dev.shyunku.pyundlekit.achievement;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.shyunku.pyundlekit.achievement.AchievementRules.FishingCatch;
import dev.shyunku.pyundlekit.achievement.AchievementRules.FoodKind;
import java.util.ArrayDeque;
import java.util.Deque;
import org.junit.jupiter.api.Test;

class AchievementRulesTest {
    @Test
    void drinksLeaveBothStreaks() {
        assertArrayEquals(new long[] {5L, 0L}, AchievementRules.nextFoodStreaks(5L, 0L, FoodKind.NEUTRAL));
        assertArrayEquals(new long[] {0L, 7L}, AchievementRules.nextFoodStreaks(0L, 7L, FoodKind.NEUTRAL));
    }

    @Test
    void foodStreaksResetEachOther() {
        long[] streaks = {0L, 0L};
        for (int i = 0; i < 199; i++) {
            streaks = AchievementRules.nextFoodStreaks(streaks[0], streaks[1], FoodKind.OTHER);
        }
        assertArrayEquals(new long[] {199L, 0L}, streaks);
        streaks = AchievementRules.nextFoodStreaks(streaks[0], streaks[1], AchievementRules.foodKind("COOKED_BEEF"));
        assertArrayEquals(new long[] {0L, 1L}, streaks);
        streaks = AchievementRules.nextFoodStreaks(streaks[0], streaks[1], AchievementRules.foodKind("BREAD"));
        assertArrayEquals(new long[] {1L, 0L}, streaks);
    }

    @Test
    void fishCountsAsMeat() {
        assertEquals(FoodKind.MEAT, AchievementRules.foodKind("COOKED_SALMON"));
        assertEquals(FoodKind.MEAT, AchievementRules.foodKind("ROTTEN_FLESH"));
        assertEquals(FoodKind.OTHER, AchievementRules.foodKind("GOLDEN_CARROT"));
        assertEquals(FoodKind.OTHER, AchievementRules.foodKind("PUMPKIN_PIE"));
    }

    @Test
    void fishingCatchCategories() {
        assertEquals(FishingCatch.FISH, AchievementRules.fishingCatch("COD", false));
        assertEquals(FishingCatch.TREASURE, AchievementRules.fishingCatch("NAME_TAG", false));
        assertEquals(FishingCatch.TREASURE, AchievementRules.fishingCatch("BOW", true));
        assertEquals(FishingCatch.TREASURE, AchievementRules.fishingCatch("FISHING_ROD", true));
        assertEquals(FishingCatch.JUNK, AchievementRules.fishingCatch("FISHING_ROD", false));
        assertEquals(FishingCatch.JUNK, AchievementRules.fishingCatch("LEATHER_BOOTS", false));
        assertEquals(FishingCatch.JUNK, AchievementRules.fishingCatch("BAMBOO", false));
    }

    @Test
    void blockFamilies() {
        assertTrue(AchievementRules.isGlass("GLASS"));
        assertTrue(AchievementRules.isGlass("RED_STAINED_GLASS_PANE"));
        assertTrue(AchievementRules.isGlass("TINTED_GLASS"));
        assertFalse(AchievementRules.isGlass("GLASS_BOTTLE"));
        assertTrue(AchievementRules.isOxidizedCopper("OXIDIZED_CUT_COPPER_STAIRS"));
        assertFalse(AchievementRules.isOxidizedCopper("WEATHERED_COPPER"));
        assertFalse(AchievementRules.isOxidizedCopper("WAXED_OXIDIZED_COPPER"));
        assertTrue(AchievementRules.isPotterySherd("ANGLER_POTTERY_SHERD"));
        assertTrue(AchievementRules.isMusicDisc("MUSIC_DISC_CAT"));
        assertTrue(AchievementRules.isFishItem("TROPICAL_FISH"));
        assertFalse(AchievementRules.isFishItem("KELP"));
    }

    @Test
    void fiveAMinutePerAttacker() {
        Deque<Long> times = new ArrayDeque<>();
        for (int i = 0; i < 5; i++) {
            assertTrue(AchievementRules.allow(times, i * 1_000L, 60_000L, 5));
        }
        assertFalse(AchievementRules.allow(times, 5_000L, 60_000L, 5));
        assertFalse(AchievementRules.allow(times, 59_999L, 60_000L, 5));
        assertTrue(AchievementRules.allow(times, 60_000L, 60_000L, 5));
        assertFalse(AchievementRules.allow(times, 60_500L, 60_000L, 5));
        assertTrue(AchievementRules.allow(times, 61_000L, 60_000L, 5));
    }

    @Test
    void courseStartsOverEachDay() {
        long mask = 0L;
        for (int dish : new int[] {0, 3, 3, 15, 7}) {
            mask = AchievementRules.nextCourse(20261222L, mask, 20261222L, dish);
        }
        assertEquals(4, Long.bitCount(mask));
        assertEquals(5, Long.bitCount(AchievementRules.nextCourse(20261222L, mask, 20261222L, 8)));
        assertEquals(1, Long.bitCount(AchievementRules.nextCourse(20261222L, mask, 20261223L, 8)));
    }

    @Test
    void horseSpeedAndDistances() {
        assertTrue(AchievementRules.isFastHorse(0.3375D));
        assertFalse(AchievementRules.isFastHorse(0.25D));
        assertTrue(AchievementRules.isFarFromOrigin(100_000D, 0D, 100_000D));
        assertTrue(AchievementRules.isFarFromOrigin(-80_000D, 70_000D, 100_000D));
        assertFalse(AchievementRules.isFarFromOrigin(60_000D, 60_000D, 100_000D));
    }
}
