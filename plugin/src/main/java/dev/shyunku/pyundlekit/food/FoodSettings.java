package dev.shyunku.pyundlekit.food;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.logging.Logger;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Registry;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.potion.PotionEffectType;

/**
 * The new foods and the cooking pot (#44), read from config.yml ("food" section). The bundled
 * config.yml carries every value as a default, so a server config without the section gets the full set.
 */
public final class FoodSettings {
    public enum Where { POT, CRAFT, SMOKER }

    /** What a pot dish is served in: one per dish made, taken from the pot's container slot. */
    public enum Container { NONE, BOWL, BOTTLE, BOILED_WATER }

    public record Effect(PotionEffectType type, int level, double seconds, double chance) {
    }

    /**
     * One ingredient: a vanilla item (or any of a tag), one of our items ("pyundlekit:jerky") or boiled water,
     * and how many of it one dish takes.
     */
    public record Ingredient(Set<Material> materials, String ourId, boolean boiledWater, int count, String text) {
    }

    public record Def(String id, String name, Where where, List<Ingredient> ingredients, Container container, int count,
        double seconds, int hunger, float saturation, double thirst, float eatSeconds, int stack, boolean water,
        List<Effect> effects, double sick, int thirstRelief, boolean drink, boolean alwaysEat, Material returns, float xp) {
    }

    public final boolean enabled;
    public final List<String> potShape;
    public final Map<Character, Material> potKey;
    public final Set<Material> heat;
    public final int batch;
    public final double potXp;
    public final boolean hopper;
    public final int waterMax;
    public final int bucketUses;
    public final int bottleUses;
    public final Map<String, Def> foods;
    /** Baking in the pot: one raw item at a time into its cooked form, no water or container. */
    public final boolean bake;
    public final double bakeSeconds;
    public final Map<Material, Material> bakes;
    public final Map<Material, Double> bakeXp;

    private FoodSettings(FileConfiguration config, Logger log) {
        // a server config without the section uses the bundled one as a whole (getConfigurationSection would
        // hand back an empty section there)
        ConfigurationSection s = config.contains("food", true) ? config.getConfigurationSection("food")
            : config.getDefaults() == null ? null : config.getDefaults().getConfigurationSection("food");
        if (s == null) {
            s = config.createSection("food");
        }
        enabled = s.getBoolean("enabled", true);
        Map<String, Set<Material>> tags = new HashMap<>();
        ConfigurationSection tagSection = s.getConfigurationSection("tags");
        if (tagSection != null) {
            for (String tag : tagSection.getKeys(false)) {
                tags.put(tag, materials(tagSection.getStringList(tag), log));
            }
        }
        potShape = s.isList("pot.recipe.shape") ? s.getStringList("pot.recipe.shape") : List.of("BCB", " I ");
        Map<Character, Material> key = new HashMap<>();
        ConfigurationSection keySection = s.getConfigurationSection("pot.recipe.key");
        if (keySection != null) {
            for (String k : keySection.getKeys(false)) {
                Material m = Material.matchMaterial(keySection.getString(k, ""));
                if (k.length() == 1 && m != null) {
                    key.put(k.charAt(0), m);
                }
            }
        }
        if (key.isEmpty()) {
            key = Map.of('B', Material.BRICK, 'C', Material.CAULDRON, 'I', Material.IRON_INGOT);
        }
        potKey = Map.copyOf(key);
        Set<Material> heatSet = s.isList("pot.heat") ? materials(s.getStringList("pot.heat"), log)
            : EnumSet.of(Material.CAMPFIRE, Material.SOUL_CAMPFIRE, Material.FIRE, Material.SOUL_FIRE, Material.MAGMA_BLOCK);
        heat = Set.copyOf(heatSet);
        batch = Math.max(1, s.getInt("pot.batch", 64));
        potXp = Math.max(0, s.getDouble("pot.xp", 0.5));
        hopper = s.getBoolean("pot.hopper", true);
        bucketUses = Math.max(1, s.getInt("pot.bucketUses", 12));
        bottleUses = Math.max(1, s.getInt("pot.bottleUses", 3));
        waterMax = Math.max(bucketUses, s.getInt("pot.waterMax", 12));
        bake = s.getBoolean("bake.enabled", true);
        bakeSeconds = Math.max(0.05, s.getDouble("bake.seconds", 4));
        Map<Material, Material> bakeMap = new LinkedHashMap<>();
        Map<Material, Double> xpMap = new HashMap<>();
        ConfigurationSection bakeItems = s.getConfigurationSection("bake.items");
        if (bakeItems != null) {
            for (String raw : bakeItems.getKeys(false)) {
                Material from = Material.matchMaterial(raw);
                Material to = Material.matchMaterial(bakeItems.getString(raw + ".result", ""));
                if (from == null || to == null) {
                    log.warning("[food] bake." + raw + ": unknown item");
                    continue;
                }
                bakeMap.put(from, to);
                xpMap.put(from, Math.max(0, bakeItems.getDouble(raw + ".xp", 0.35)));
            }
        }
        bakes = Map.copyOf(bakeMap);
        bakeXp = Map.copyOf(xpMap);

        Map<String, Def> defs = new LinkedHashMap<>();
        ConfigurationSection foodSection = s.getConfigurationSection("foods");
        if (foodSection != null) {
            for (String id : foodSection.getKeys(false)) {
                ConfigurationSection f = foodSection.getConfigurationSection(id);
                if (f == null || !f.getBoolean("enabled", true)) {
                    continue;
                }
                try {
                    defs.put(id, def(id, f, tags, log));
                } catch (IllegalArgumentException e) {
                    log.warning("[food] " + id + " skipped: " + e.getMessage());
                }
            }
        }
        foods = java.util.Collections.unmodifiableMap(defs);
    }

    public static FoodSettings load(FileConfiguration config, Logger log) {
        return new FoodSettings(config, log);
    }

    private static Def def(String id, ConfigurationSection f, Map<String, Set<Material>> tags, Logger log) {
        Where where = Where.valueOf(f.getString("where", "pot").toUpperCase(Locale.ROOT));
        List<Ingredient> ingredients = new ArrayList<>();
        for (String text : f.getStringList("ingredients")) {
            ingredients.add(ingredient(text, tags));
        }
        if (ingredients.isEmpty()) {
            throw new IllegalArgumentException("no ingredients");
        }
        Container container = Container.valueOf(f.getString("container", "none").toUpperCase(Locale.ROOT));
        boolean drink = f.getBoolean("drink", container == Container.BOTTLE || container == Container.BOILED_WATER);
        int hunger = Math.max(0, f.getInt("hunger", 0));
        Material defaultReturn = container == Container.BOWL ? Material.BOWL : drink ? Material.GLASS_BOTTLE : null;
        String returnsText = f.getString("returns", defaultReturn == null ? "none" : defaultReturn.getKey().getKey());
        Material returns = "none".equalsIgnoreCase(returnsText) ? null : Material.matchMaterial(returnsText);
        List<Effect> effects = new ArrayList<>();
        for (Map<?, ?> e : f.getMapList("effects")) {
            String typeName = String.valueOf(e.get("type")).toLowerCase(Locale.ROOT);
            PotionEffectType type = Registry.EFFECT.get(NamespacedKey.minecraft(typeName));
            if (type == null) {
                log.warning("[food] " + id + ": unknown effect " + typeName);
                continue;
            }
            effects.add(new Effect(type, Math.max(1, number(e.get("level"), 1).intValue()),
                Math.max(0, number(e.get("seconds"), 5).doubleValue()), Math.max(0, Math.min(100, number(e.get("chance"), 100).doubleValue()))));
        }
        return new Def(id, f.getString("name", id), where, List.copyOf(ingredients), container,
            Math.max(1, f.getInt("count", 1)), Math.max(0, f.getDouble("seconds", 10)), hunger,
            (float) Math.max(0, f.getDouble("saturation", 0)), f.getDouble("thirst", 0),
            (float) Math.max(0.05, f.getDouble("eatSeconds", 1.6)), Math.max(1, Math.min(99, f.getInt("stack", 16))),
            f.getBoolean("water", false), List.copyOf(effects), Math.max(0, Math.min(100, f.getDouble("sick", 0))) / 100D,
            Math.max(0, f.getInt("thirstRelief", 0)), drink, f.getBoolean("alwaysEat", drink || hunger == 0), returns,
            (float) Math.max(0, f.getDouble("xp", 0.35)));
    }

    private static Number number(Object value, Number fallback) {
        if (value instanceof Number n) {
            return n;
        }
        try {
            return value == null ? fallback : Double.parseDouble(String.valueOf(value));
        } catch (NumberFormatException e) {
            return fallback;
        }
    }

    /** "beef", "sweet_berries*2", "#fish", "pyundlekit:jerky", "boiled_water". */
    static Ingredient ingredient(String text, Map<String, Set<Material>> tags) {
        String body = text.trim();
        int count = 1;
        int star = body.lastIndexOf('*');
        if (star > 0) {
            count = Math.max(1, Integer.parseInt(body.substring(star + 1).trim()));
            body = body.substring(0, star).trim();
        }
        String lower = body.toLowerCase(Locale.ROOT);
        if (lower.equals("boiled_water")) {
            return new Ingredient(Set.of(Material.POTION), null, true, count, text);
        }
        if (lower.startsWith("pyundlekit:")) {
            return new Ingredient(Set.of(), lower.substring("pyundlekit:".length()), false, count, text);
        }
        if (lower.startsWith("#")) {
            Set<Material> set = tags.get(lower.substring(1));
            if (set == null || set.isEmpty()) {
                throw new IllegalArgumentException("unknown tag " + body);
            }
            return new Ingredient(set, null, false, count, text);
        }
        Material m = Material.matchMaterial(lower);
        if (m == null) {
            throw new IllegalArgumentException("unknown item " + body);
        }
        return new Ingredient(Set.of(m), null, false, count, text);
    }

    private static Set<Material> materials(List<String> names, Logger log) {
        Set<Material> set = EnumSet.noneOf(Material.class);
        for (String name : names) {
            Material m = Material.matchMaterial(name);
            if (m == null) {
                log.warning("[food] unknown item " + name);
            } else {
                set.add(m);
            }
        }
        return set;
    }
}
