package dev.shyunku.pyundlekit.thirst;

import java.util.EnumMap;
import java.util.Locale;
import java.util.Map;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;

/**
 * Thirst values from config.yml ("thirst" section). Every value has a default here,
 * so a server whose config.yml predates the thirst system still gets the full setup.
 */
public final class ThirstSettings {
    public static final int MAX = 20;

    final boolean enabled;
    final boolean debug;
    /** Thirst exhaustion that costs one thirst point. */
    final double exhaustionPerPoint;
    final double sprintWeight;
    final double walkPerMeter;
    final double sneakPerMeter;
    final double hotBiomeMultiplier;
    final double netherMultiplier;
    final int zeroDamageSeconds;
    final double[] sickTierChances;
    final double handSickScale;
    final double netherSickScale;
    final org.bukkit.potion.PotionEffectType sickEffect;
    final int sickSeconds;
    final int waterStackSize;
    final int bandHigh;
    final int bandMid;
    /** Seconds per 1 HP: rows = hunger 17 or less / 18~19 / 20 with saturation, columns = thirst bands. 0 = none. */
    final double[][] regenSeconds;
    final int waterBottle;
    final int boiledWater;
    final int handDrink;
    final int rainDrink;
    final int effectPotion;
    final int plainPotion;
    final int rainSeconds;
    final Map<Material, Integer> drinks;
    /** Below zero for dry food; halves are allowed there. */
    final Map<Material, Double> foods;
    final int protectMinutes;
    final int starterBottles;

    private ThirstSettings(FileConfiguration config) {
        ConfigurationSection s = config.getConfigurationSection("thirst");
        if (s == null) {
            s = config.createSection("thirst");
        }
        enabled = s.getBoolean("enabled", true);
        debug = s.getBoolean("debug", false);
        exhaustionPerPoint = s.getDouble("exhaustionPerPoint", 8.1D);
        sprintWeight = s.getDouble("sprintWeight", 1.5D);
        walkPerMeter = s.getDouble("walkPerMeter", 0.007D);
        sneakPerMeter = s.getDouble("sneakPerMeter", 0.007D);
        hotBiomeMultiplier = s.getDouble("hotBiomeMultiplier", 2.0D);
        netherMultiplier = s.getDouble("netherMultiplier", 3.0D);
        zeroDamageSeconds = Math.max(1, s.getInt("zeroDamageSeconds", 4));
        sickTierChances = tierChances(s, "sick.tierChances", new double[] {0.20, 0.10, 0.05, 0.02, 0.01});
        handSickScale = s.getDouble("sick.handScale", 0.5D);
        netherSickScale = s.getDouble("sick.netherScale", 0.5D);
        sickEffect = org.bukkit.Registry.EFFECT.get(org.bukkit.NamespacedKey.minecraft(s.getString("sick.effect", "hunger").toLowerCase(Locale.ROOT)));
        sickSeconds = Math.max(1, s.getInt("sick.seconds", 30));
        waterStackSize = Math.max(1, Math.min(99, s.getInt("waterStackSize", 16)));
        bandHigh = s.getInt("bands.high", 15);
        bandMid = s.getInt("bands.mid", 7);
        regenSeconds = new double[][] {
            row(s, "regen.hungerLow", new double[] {0, 0, 0, 0}),
            row(s, "regen.hunger18", new double[] {4, 8, 0, 0}),
            row(s, "regen.hunger20", new double[] {0.5, 4, 0, 0})
        };
        waterBottle = s.getInt("drink.waterBottle", 6);
        boiledWater = s.getInt("drink.boiledWater", 10);
        handDrink = s.getInt("drink.hand", 1);
        rainDrink = s.getInt("drink.rain", 1);
        effectPotion = s.getInt("drink.effectPotion", 2);
        plainPotion = s.getInt("drink.plainPotion", 4);
        rainSeconds = Math.max(5, s.getInt("drink.rainSeconds", 30));
        drinks = materials(s.getConfigurationSection("drinks"), Map.of(
            Material.MELON_SLICE, 2,
            Material.HONEY_BOTTLE, 2,
            Material.MILK_BUCKET, 4,
            Material.MUSHROOM_STEW, 3,
            Material.RABBIT_STEW, 3,
            Material.BEETROOT_SOUP, 3,
            Material.SUSPICIOUS_STEW, 3,
            Material.SWEET_BERRIES, 1,
            Material.GLOW_BERRIES, 1,
            Material.OMINOUS_BOTTLE, 1
        ), ConfigurationSection::getInt);
        Map<Material, Double> foodDefaults = new EnumMap<>(Material.class);
        for (Material dry : new Material[] {Material.BREAD, Material.COOKIE, Material.DRIED_KELP, Material.BAKED_POTATO, Material.PUMPKIN_PIE}) {
            foodDefaults.put(dry, -1.0D);
        }
        for (Material meat : new Material[] {
            Material.COOKED_BEEF, Material.COOKED_PORKCHOP, Material.COOKED_MUTTON, Material.COOKED_CHICKEN,
            Material.COOKED_RABBIT, Material.COOKED_COD, Material.COOKED_SALMON,
            Material.BEEF, Material.PORKCHOP, Material.MUTTON, Material.CHICKEN, Material.RABBIT,
            Material.COD, Material.SALMON, Material.TROPICAL_FISH
        }) {
            foodDefaults.put(meat, -0.5D);
        }
        foodDefaults.put(Material.ROTTEN_FLESH, -1.0D);
        for (Material juicy : new Material[] {Material.APPLE, Material.CARROT, Material.BEETROOT, Material.GOLDEN_APPLE, Material.GOLDEN_CARROT}) {
            foodDefaults.put(juicy, 1.0D);
        }
        foods = materials(s.getConfigurationSection("foods"), foodDefaults, ConfigurationSection::getDouble);
        protectMinutes = s.getInt("starter.halfDrainMinutes", 30);
        starterBottles = s.getInt("starter.waterBottles", 3);
    }

    public static ThirstSettings load(FileConfiguration config) {
        return new ThirstSettings(config);
    }

    /** 0 = thirst high ... 3 = thirst 0. */
    int band(int thirst) {
        if (thirst >= bandHigh) {
            return 0;
        }
        if (thirst >= bandMid) {
            return 1;
        }
        return thirst >= 1 ? 2 : 3;
    }

    /** Chance per tier (index 0 = level I). */
    private static double[] tierChances(ConfigurationSection s, String path, double[] fallback) {
        if (!s.isList(path)) {
            return fallback;
        }
        java.util.List<Double> values = s.getDoubleList(path);
        double[] result = new double[values.size()];
        for (int i = 0; i < result.length; i++) {
            result[i] = Math.max(0, values.get(i));
        }
        return result;
    }

    private static double[] row(ConfigurationSection s, String path, double[] fallback) {
        if (!s.isList(path)) {
            return fallback;
        }
        java.util.List<Double> values = s.getDoubleList(path);
        if (values.size() != 4) {
            return fallback;
        }
        return new double[] {values.get(0), values.get(1), values.get(2), values.get(3)};
    }

    private static <T> Map<Material, T> materials(ConfigurationSection section, Map<Material, T> fallback,
        java.util.function.BiFunction<ConfigurationSection, String, T> value) {
        // getConfigurationSection creates an empty section when only the bundled defaults have it.
        if (section == null || section.getKeys(false).isEmpty()) {
            return Map.copyOf(fallback);
        }
        Map<Material, T> result = new EnumMap<>(Material.class);
        for (String key : section.getKeys(false)) {
            Material material = Material.matchMaterial(key.toUpperCase(Locale.ROOT));
            if (material != null) {
                result.put(material, value.apply(section, key));
            }
        }
        return Map.copyOf(result);
    }
}
