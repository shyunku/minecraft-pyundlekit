package dev.shyunku.pyundlekit.achievement;

import java.util.Set;

/**
 * Pure rules used by the 0.2 achievements, kept free of server objects so they can be unit tested.
 * Materials are passed by their enum name (Material.name()).
 */
public final class AchievementRules {
    /** Blocks per second of a horse at the given movement-speed attribute (vanilla: speed * 42.16). */
    public static final double HORSE_BLOCKS_PER_SPEED = 42.16D;
    public static final double FAST_HORSE_BLOCKS_PER_SECOND = 13.0D;

    private static final Set<String> MEAT = Set.of(
        "BEEF", "COOKED_BEEF", "PORKCHOP", "COOKED_PORKCHOP", "MUTTON", "COOKED_MUTTON",
        "CHICKEN", "COOKED_CHICKEN", "RABBIT", "COOKED_RABBIT", "RABBIT_STEW", "ROTTEN_FLESH",
        "COD", "COOKED_COD", "SALMON", "COOKED_SALMON", "TROPICAL_FISH", "PUFFERFISH"
    );
    private static final Set<String> FISH_ITEMS = Set.of(
        "COD", "SALMON", "TROPICAL_FISH", "PUFFERFISH", "COOKED_COD", "COOKED_SALMON"
    );
    private static final Set<String> FISHING_TREASURE = Set.of(
        "ENCHANTED_BOOK", "NAME_TAG", "NAUTILUS_SHELL", "SADDLE"
    );
    private static final Set<String> FISHING_JUNK = Set.of(
        "LILY_PAD", "BOWL", "LEATHER", "LEATHER_BOOTS", "ROTTEN_FLESH", "STICK", "STRING",
        "POTION", "BONE", "INK_SAC", "TRIPWIRE_HOOK", "BAMBOO"
    );
    private static final Set<String> FISH_CATCH = Set.of("COD", "SALMON", "TROPICAL_FISH", "PUFFERFISH");

    public enum FishingCatch { FISH, TREASURE, JUNK }

    /** NEUTRAL (drinks): neither streak moves. */
    public enum FoodKind { MEAT, OTHER, NEUTRAL }

    private AchievementRules() {
    }

    public static FoodKind foodKind(String material) {
        return MEAT.contains(material) ? FoodKind.MEAT : FoodKind.OTHER;
    }

    /**
     * Our foods (#49 B5): drinks are neutral; a dish with meat or fish among its ingredients (or one of our meat
     * dishes, like jerky in the field ration) is meat; anything else is vegetarian.
     */
    public static FoodKind foodKind(dev.shyunku.pyundlekit.food.FoodSettings.Def def,
                                    java.util.function.Function<String, dev.shyunku.pyundlekit.food.FoodSettings.Def> byId) {
        if (def.drink()) {
            return FoodKind.NEUTRAL;
        }
        return hasMeat(def, byId, 0) ? FoodKind.MEAT : FoodKind.OTHER;
    }

    private static boolean hasMeat(dev.shyunku.pyundlekit.food.FoodSettings.Def def,
                                   java.util.function.Function<String, dev.shyunku.pyundlekit.food.FoodSettings.Def> byId,
                                   int depth) {
        for (var in : def.ingredients()) {
            for (org.bukkit.Material m : in.materials()) {
                if (MEAT.contains(m.name())) {
                    return true;
                }
            }
            if (in.ourId() != null && depth < 4) {
                var inner = byId.apply(in.ourId());
                if (inner != null && hasMeat(inner, byId, depth + 1)) {
                    return true;
                }
            }
        }
        return false;
    }

    /** A bow or rod is treasure when enchanted; a plain rod is junk; a plain bow does not bite. */
    public static FishingCatch fishingCatch(String material, boolean enchanted) {
        if (FISH_CATCH.contains(material)) {
            return FishingCatch.FISH;
        }
        if (FISHING_TREASURE.contains(material)) {
            return FishingCatch.TREASURE;
        }
        if (material.equals("BOW") || material.equals("FISHING_ROD")) {
            return enchanted ? FishingCatch.TREASURE : FishingCatch.JUNK;
        }
        if (FISHING_JUNK.contains(material)) {
            return FishingCatch.JUNK;
        }
        return FishingCatch.FISH;
    }

    public static boolean isFishItem(String material) {
        return FISH_ITEMS.contains(material);
    }

    public static boolean isGlass(String material) {
        return material.equals("GLASS") || material.equals("TINTED_GLASS") || material.equals("GLASS_PANE")
            || material.endsWith("_STAINED_GLASS") || material.endsWith("_STAINED_GLASS_PANE");
    }

    /** Any fully oxidized copper block (block, cut, stairs, slab, door, trapdoor, grate, bulb, chiseled ...). */
    public static boolean isOxidizedCopper(String material) {
        return material.startsWith("OXIDIZED_");
    }

    public static boolean isPotterySherd(String material) {
        return material.endsWith("_POTTERY_SHERD");
    }

    public static boolean isMusicDisc(String material) {
        return material.startsWith("MUSIC_DISC_");
    }

    public static boolean isFastHorse(double movementSpeed) {
        return movementSpeed * HORSE_BLOCKS_PER_SPEED >= FAST_HORSE_BLOCKS_PER_SECOND;
    }

    /**
     * Streaks for 채식주의자 / 육식주의자: eating meat breaks the vegetarian streak and the other way round.
     * Returns {vegetarian, carnivore} after eating one item.
     */
    public static long[] nextFoodStreaks(long vegetarian, long carnivore, FoodKind kind) {
        if (kind == FoodKind.NEUTRAL) {
            return new long[] {vegetarian, carnivore};
        }
        return kind == FoodKind.MEAT
            ? new long[] {0L, carnivore + 1L}
            : new long[] {vegetarian + 1L, 0L};
    }

    /** True when one more may count: at most limit within the window. times holds when the counted ones happened. */
    public static boolean allow(java.util.Deque<Long> times, long now, long windowMillis, int limit) {
        while (!times.isEmpty() && now - times.peekFirst() >= windowMillis) {
            times.removeFirst();
        }
        if (times.size() >= limit) {
            return false;
        }
        times.addLast(now);
        return true;
    }

    /** 풀코스: the dishes eaten on one day as bits; the first dish of a new day starts over. */
    public static long nextCourse(long day, long mask, long today, int dish) {
        return (day == today ? mask : 0L) | 1L << dish;
    }

    /** True when (x, z) is at least the given distance from the world origin. */
    public static boolean isFarFromOrigin(double x, double z, double distance) {
        return x * x + z * z >= distance * distance;
    }

    /** 무인도 생존기: game days are 20 real minutes, so 3 days of play without meeting anyone. */
    public static final long ALONE_SECONDS = 3L * 20L * 60L;

    /** 하루종일: idle gaps up to this many seconds still count as active play. */
    public static final long ACTIVE_IDLE_GRACE_SECONDS = 60L;
}
