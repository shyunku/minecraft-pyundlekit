package dev.shyunku.pyundlekit.event;

/** The numbers of the server events (#39), kept free of the server so they can be tested. */
public final class EventRules {
    public static final long DAY = 24000L;
    /** The blood moon lasts from dusk to dawn. */
    public static final long NIGHT_START = 12000L;
    public static final long NIGHT_END = 23000L;
    /** A night is drawn once, at dusk; a time change that jumps past this skips that night. */
    public static final long ROLL_END = 13800L;

    private EventRules() {
    }

    public static long day(long fullTime) {
        return Math.floorDiv(fullTime, DAY);
    }

    public static long timeOfDay(long fullTime) {
        return Math.floorMod(fullTime, DAY);
    }

    public static boolean night(long fullTime) {
        long t = timeOfDay(fullTime);
        return t >= NIGHT_START && t < NIGHT_END;
    }

    public static boolean rollTime(long fullTime) {
        long t = timeOfDay(fullTime);
        return t >= NIGHT_START && t < ROLL_END;
    }

    /** Chance of a meteor in one game day: a share per player, up to the cap. */
    public static double meteorChance(int players, double perPlayer, double max) {
        return players <= 0 ? 0 : Math.min(max, players * perPlayer);
    }

    /** The per-player monster limit of a blood moon night. */
    public static int spawnLimit(int usual, double factor) {
        return usual <= 0 ? usual : (int) Math.round(usual * Math.max(1, factor));
    }

    /** How many more monsters a natural spawn brings, so that the spawn rate is factor times as high. roll: 0..1. */
    public static int extraSpawns(double factor, double roll) {
        double more = Math.max(0, factor - 1);
        int whole = (int) more;
        return whole + (roll < more - whole ? 1 : 0);
    }

    /** The chance of the next night after a night with or without a blood moon. */
    public static double nextBloodChance(double now, boolean happened, double base, double step) {
        return happened ? base : Math.min(1, now + step);
    }

    /** How strong a crater still smokes: full for the first part, then fading to nothing at the end. */
    public static double smoke(long age, long full, long total) {
        if (age < 0 || age >= total) {
            return 0;
        }
        return age <= full ? 1 : (total - age) / (double) Math.max(1, total - full);
    }

    /** How deep the bowl is this far from the middle; 0 outside. */
    public static int craterDepth(double distance, double radius, int depth) {
        if (distance > radius + 0.5) {
            return 0;
        }
        double k = distance / (radius + 0.7);
        return (int) Math.max(1, Math.round(depth * (1 - k * k)));
    }

    /** How many templates a core gives: weights for 1, 2, 3… and a roll from 0 to 1. */
    public static int templates(java.util.List<Double> weights, double roll) {
        double left = roll * weights.stream().mapToDouble(w -> Math.max(0, w)).sum();
        for (int i = 0; i < weights.size(); i++) {
            left -= Math.max(0, weights.get(i));
            if (left < 0) {
                return i + 1;
            }
        }
        return 1;
    }
}
