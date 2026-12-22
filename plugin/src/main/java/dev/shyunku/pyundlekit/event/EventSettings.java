package dev.shyunku.pyundlekit.event;

import java.util.List;
import org.bukkit.configuration.file.FileConfiguration;

/** The events section of config.yml. */
public record EventSettings(boolean meteor, double meteorPerPlayer, double meteorMax, int meteorMinDistance, int meteorMaxDistance,
                            int blocksMin, int blocksMax, int craterRadius, int craterDepth, long hotTicks, double hotDamage, List<Double> templates,
                            long smokeFullTicks, long smokeTicks, int smokeRange, int afkMinutes,
                            boolean bloodMoon, double bloodBase, double bloodStep, double eliteFactor, double damageFactor, double xpFactor,
                            double spawnFactor, double limitFactor) {
    public static EventSettings load(FileConfiguration c) {
        String m = "events.meteor.";
        String b = "events.bloodMoon.";
        int min = Math.max(1, c.getInt(m + "blocksMin", 10));
        long full = 1200L * Math.max(0, c.getInt(m + "smokeFullMinutes", 10));
        return new EventSettings(
            c.getBoolean(m + "enabled", true),
            c.getDouble(m + "chancePerPlayer", 0.15),
            c.getDouble(m + "chanceMax", 0.60),
            Math.max(32, c.getInt(m + "minDistance", 100)),
            Math.max(64, c.getInt(m + "maxDistance", 1500)),
            min,
            Math.max(min, c.getInt(m + "blocksMax", 14)),
            Math.clamp(c.getInt(m + "craterRadius", 7), 4, 10),
            Math.clamp(c.getInt(m + "craterDepth", 4), 3, 6),
            20L * Math.max(0, c.getInt(m + "hotSeconds", 120)),
            Math.max(0, c.getDouble(m + "hotDamage", 2)),
            c.isList(m + "templates") ? List.copyOf(c.getDoubleList(m + "templates")) : List.of(60.0, 30.0, 10.0),
            full,
            Math.max(full + 20, 1200L * c.getInt(m + "smokeMinutes", 20)),
            Math.max(64, c.getInt(m + "smokeRange", 500)),
            Math.max(1, c.getInt("events.afkMinutes", 5)),
            c.getBoolean(b + "enabled", true),
            c.getDouble(b + "chanceStart", 0.04),
            c.getDouble(b + "chanceStep", 0.02),
            c.getDouble(b + "eliteFactor", 3),
            c.getDouble(b + "damageFactor", 1.2),
            c.getDouble(b + "xpFactor", 1.5),
            Math.clamp(c.getDouble(b + "spawnFactor", 2), 1, 4),
            Math.clamp(c.getDouble(b + "limitFactor", 2), 1, 4));
    }
}
