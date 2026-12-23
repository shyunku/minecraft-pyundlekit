package dev.shyunku.pyundlekit.social;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import dev.shyunku.pyundlekit.PyundleKitPlugin;
import dev.shyunku.pyundlekit.ore.OreItems;
import io.papermc.paper.registry.RegistryAccess;
import io.papermc.paper.registry.RegistryKey;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Registry;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.inventory.ItemStack;

/**
 * Our items in the market window's item list. The client lists the vanilla items in the order of the
 * creative tabs; each of ours comes right after the vanilla item it belongs to (owner 2026-12-22).
 * Boss and elite items are left out on a server where that part is off (no BetterModel).
 */
final class MarketItems {
    private static final Map<String, List<String>> AFTER = new LinkedHashMap<>();
    private static final Map<String, List<String>> BOSS_AFTER = new LinkedHashMap<>();

    static {
        AFTER.put("netherite_block", both("block"));
        AFTER.put("ancient_debris", List.of("meteor_block"));
        AFTER.put("netherite_hoe", both("shovel", "pickaxe", "axe", "hoe"));
        AFTER.put("netherite_sword", both("sword"));
        AFTER.put("netherite_spear", both("spear"));
        AFTER.put("netherite_boots", both("helmet", "chestplate", "leggings", "boots"));
        AFTER.put("netherite_scrap", both("fragment"));
        AFTER.put("netherite_ingot", List.of("astrite_ingot", "adamantite_ingot", "pistol_part", "pistol_cylinder"));
        AFTER.put("netherite_upgrade_smithing_template", List.of("astrite_upgrade_smithing_template"));
        AFTER.put("cauldron", List.of("cooking_pot"));
        AFTER.put("crossbow", List.of("pistol"));
        AFTER.put("tipped_arrow", List.of("bullet"));
        AFTER.put("cooked_beef", List.of("jerky"));
        AFTER.put("cooked_porkchop", List.of("honey_glazed_pork"));
        AFTER.put("bread", List.of("sandwich"));
        AFTER.put("pumpkin_pie", List.of("omelette"));
        AFTER.put("suspicious_stew", List.of("beef_stew", "chicken_soup", "fish_soup", "vegetable_stew", "pumpkin_soup",
            "mushroom_cream_soup", "nether_mushroom_hotpot", "field_ration"));
        AFTER.put("honey_bottle", List.of("hot_chocolate", "fruit_juice", "cactus_juice", "iced_water", "boiled_water"));

        BOSS_AFTER.put("rotten_flesh", List.of("rotten_heart"));
        BOSS_AFTER.put("gunpowder", List.of("unstable_gunpowder"));
        BOSS_AFTER.put("feather", List.of("marksman_feather"));
        BOSS_AFTER.put("string", List.of("tough_web"));
        BOSS_AFTER.put("prismarine_shard", List.of("deep_scale"));
        BOSS_AFTER.put("blaze_rod", List.of("glowing_rod"));
        BOSS_AFTER.put("phantom_membrane", List.of("dragon_scale"));
        BOSS_AFTER.put("nether_star", List.of("gravekeeper_seal", "ember_lord_seal", "void_hunter_seal"));
        BOSS_AFTER.put("soul_lantern", List.of("gravekeeper_lantern"));
        BOSS_AFTER.put("furnace", List.of("ember_furnace"));
        BOSS_AFTER.put("ender_pearl", List.of("void_pearl"));
        BOSS_AFTER.put("dragon_head", List.of("gravekeeper_trophy", "ember_lord_trophy", "void_hunter_trophy"));
    }

    private final PyundleKitPlugin plugin;

    MarketItems(PyundleKitPlugin plugin) {
        this.plugin = plugin;
    }

    /** The parts of astrite, then those of adamantite. */
    private static List<String> both(String... parts) {
        List<String> ids = new ArrayList<>();
        for (String word : List.of("astrite", "adamantite")) {
            for (String part : parts) {
                ids.add(word + "_" + part);
            }
        }
        return ids;
    }

    /** [{a: vanilla item it follows, id, n: name, wears?}] of the items this server has. */
    JsonArray list() {
        JsonArray list = new JsonArray();
        Set<String> placed = new HashSet<>();
        AFTER.forEach((anchor, ids) -> ids.forEach(id -> {
            placed.add(id);
            add(list, anchor, id);
        }));
        if (plugin.getBossService() != null) {
            BOSS_AFTER.forEach((anchor, ids) -> ids.forEach(id -> add(list, anchor, id)));
        }
        if (plugin.getFoodService() != null) {
            // a food added in the config only: with the other dishes
            plugin.getFoodService().foodIds().stream().filter(id -> !placed.contains(id)).forEach(id -> add(list, "suspicious_stew", id));
        }
        return list;
    }

    private void add(JsonArray list, String anchor, String id) {
        String name = name(id);
        if (name != null) {
            JsonObject item = new JsonObject();
            item.addProperty("a", anchor);
            item.addProperty("id", id);
            item.addProperty("n", name);
            if (wears("pyundlekit:" + id)) {
                item.addProperty("wears", true);
            }
            list.add(item);
        }
    }

    /** The name of one of our items ("pyundlekit:jerky" or "jerky"), or null if the server has none. */
    String name(String id) {
        ItemStack stack = ours(id);
        return stack == null ? null : PlainTextComponentSerializer.plainText().serialize(stack.effectiveName());
    }

    private ItemStack ours(String id) {
        return plugin.items().one(id.startsWith(OreItems.NS + ":") ? id.substring(OreItems.NS.length() + 1) : id, 1);
    }

    private static Material vanilla(String id) {
        Material material = Material.matchMaterial(id);
        return material == null || !material.isItem() || material.isAir() ? null : material;
    }

    /** Whether the item of a want exists, and its kind too. A want without its kind passes here. */
    boolean known(MarketWants.Want want) {
        if (want.id().startsWith(OreItems.NS + ":")) {
            return ours(want.id()) != null;
        }
        return vanilla(want.id()) != null && (want.kind() == null || knownKind(want.id(), want.kind()));
    }

    private static boolean knownKind(String id, String kind) {
        if (!id.equals("minecraft:enchanted_book")) {
            NamespacedKey key = NamespacedKey.fromString(kind);
            // nobody can get the potion of luck in survival
            return key != null && !kind.equals("luck") && Registry.POTION.get(key) != null;
        }
        int colon = kind.lastIndexOf(':');
        NamespacedKey key = colon <= 0 ? null : NamespacedKey.fromString(kind.substring(0, colon));
        Enchantment enchantment = key == null ? null : RegistryAccess.registryAccess().getRegistry(RegistryKey.ENCHANTMENT).get(key);
        String level = kind.substring(colon + 1);
        return enchantment != null && level.matches("[1-9]\\d{0,2}") && Integer.parseInt(level) >= enchantment.getStartLevel()
            && Integer.parseInt(level) <= enchantment.getMaxLevel();
    }

    /** Whether a want of the item can ask for a durability. */
    boolean wears(String id) {
        ItemStack stack = id.startsWith(OreItems.NS + ":") ? ours(id) : vanilla(id) == null ? null : new ItemStack(vanilla(id));
        return stack != null && ItemCodec.wears(stack);
    }
}
