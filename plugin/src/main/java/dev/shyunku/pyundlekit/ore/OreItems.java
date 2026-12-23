package dev.shyunku.pyundlekit.ore;

import io.papermc.paper.datacomponent.DataComponentTypes;
import io.papermc.paper.datacomponent.item.Enchantable;
import io.papermc.paper.datacomponent.item.Equippable;
import io.papermc.paper.datacomponent.item.ItemAttributeModifiers;
import io.papermc.paper.datacomponent.item.ItemLore;
import io.papermc.paper.datacomponent.item.Tool;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.inventory.EquipmentSlotGroup;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.RecipeChoice;
import org.bukkit.persistence.PersistentDataType;

/** Astrite and Adamantite items (#34). Values follow docs/tasks/0034.md. */
public final class OreItems {
    public static final String NS = "pyundlekit";
    public static final NamespacedKey ID_KEY = new NamespacedKey(NS, "item");

    public enum Mat { ASTRITE, ADAMANTITE }

    public enum Kind { MATERIAL, BLOCK, TOOL, ARMOR }

    public record Def(String id, String name, Material base, Kind kind, Mat mat, String part) {
        public boolean isPickaxe() { return "pickaxe".equals(part); }
    }

    private static final Map<String, String> KO = Map.of(
        "pickaxe", "곡괭이", "sword", "칼", "spear", "창", "axe", "도끼", "shovel", "삽", "hoe", "괭이",
        "helmet", "투구", "chestplate", "흉갑", "leggings", "레깅스", "boots", "부츠");
    public static final List<String> TOOLS = List.of("pickaxe", "sword", "spear", "axe", "shovel", "hoe");
    public static final List<String> ARMOR = List.of("helmet", "chestplate", "leggings", "boots");
    /** Tools whose block reach grows with Astrite (weapons excluded). */
    public static final List<String> MINING_TOOLS = List.of("pickaxe", "axe", "shovel", "hoe");
    /** Melee weapons that carry the Astrite weapon effects. */
    public static final List<String> WEAPONS = List.of("sword", "spear", "axe");

    // [attack damage, attack speed] as shown in the tooltip
    private static final Map<String, double[]> LUN_TOOL = Map.of(
        "pickaxe", new double[] {7.5, 1.4}, "sword", new double[] {12, 1.8}, "spear", new double[] {7.5, 1},
        "axe", new double[] {14, 1.2}, "shovel", new double[] {8, 1.2}, "hoe", new double[] {1.5, 5});
    private static final Map<String, double[]> ADA_TOOL = Map.of(
        "pickaxe", new double[] {7, 1.2}, "sword", new double[] {9, 1.6}, "spear", new double[] {6, 0.87},
        "axe", new double[] {11, 1}, "shovel", new double[] {7.5, 1}, "hoe", new double[] {1, 4});
    // [armor, durability]
    private static final Map<String, int[]> LUN_ARMOR = Map.of(
        "helmet", new int[] {4, 363}, "chestplate", new int[] {9, 528}, "leggings", new int[] {7, 495}, "boots", new int[] {4, 429});
    private static final Map<String, int[]> ADA_ARMOR = Map.of(
        "helmet", new int[] {4, 506}, "chestplate", new int[] {9, 736}, "leggings", new int[] {7, 690}, "boots", new int[] {4, 598});

    private static final Map<String, Def> DEFS = new LinkedHashMap<>();

    static {
        add("meteor_block", "운석 블록", Kind.BLOCK, Mat.ASTRITE, null);
        add("astrite_fragment", "아스트라이트 파편", Kind.MATERIAL, Mat.ASTRITE, null);
        add("astrite_ingot", "아스트라이트 주괴", Kind.MATERIAL, Mat.ASTRITE, null);
        add("astrite_block", "아스트라이트 블록", Kind.BLOCK, Mat.ASTRITE, null);
        add("astrite_upgrade_smithing_template", "아스트라이트 강화 형판", Kind.MATERIAL, Mat.ASTRITE, null);
        add("adamantite_ore", "아다만타이트 광석", Kind.BLOCK, Mat.ADAMANTITE, null);
        add("adamantite_fragment", "아다만타이트 조각", Kind.MATERIAL, Mat.ADAMANTITE, null);
        add("adamantite_ingot", "아다만타이트 주괴", Kind.MATERIAL, Mat.ADAMANTITE, null);
        add("adamantite_block", "아다만타이트 블록", Kind.BLOCK, Mat.ADAMANTITE, null);
        for (Mat mat : Mat.values()) {
            String word = word(mat);
            String ko = mat == Mat.ASTRITE ? "아스트라이트 " : "아다만타이트 ";
            for (String t : TOOLS) {
                DEFS.put(word + "_" + t, new Def(word + "_" + t, ko + KO.get(t), Material.valueOf("NETHERITE_" + t.toUpperCase()), Kind.TOOL, mat, t));
            }
            for (String a : ARMOR) {
                DEFS.put(word + "_" + a, new Def(word + "_" + a, ko + KO.get(a), Material.valueOf("NETHERITE_" + a.toUpperCase()), Kind.ARMOR, mat, a));
            }
        }
    }

    private OreItems() {
    }

    private static void add(String id, String name, Kind kind, Mat mat, String part) {
        DEFS.put(id, new Def(id, name, Material.NETHERITE_SCRAP, kind, mat, part));
    }

    public static String word(Mat mat) {
        return mat == Mat.ASTRITE ? "astrite" : "adamantite";
    }

    public static Map<String, Def> defs() {
        return Collections.unmodifiableMap(DEFS);
    }

    public static Def def(String id) {
        return id == null ? null : DEFS.get(id);
    }

    /** Our id of a stack, or null for anything else. */
    public static String id(ItemStack stack) {
        if (stack == null || stack.getType().isAir() || !stack.hasItemMeta()) {
            return null;
        }
        return stack.getItemMeta().getPersistentDataContainer().get(ID_KEY, PersistentDataType.STRING);
    }

    public static Def def(ItemStack stack) {
        return def(id(stack));
    }

    /** A recipe ingredient of exactly this item, whatever name an anvil gave it (vanilla materials do not mind either). */
    public static RecipeChoice ingredient(ItemStack item) {
        ItemStack plain = unnamed(item);
        return RecipeChoice.predicateChoice(stack -> stack.getType() == plain.getType() && unnamed(stack).isSimilar(plain), item);
    }

    private static ItemStack unnamed(ItemStack stack) {
        ItemStack copy = stack.clone();
        copy.resetData(DataComponentTypes.CUSTOM_NAME);
        copy.resetData(DataComponentTypes.REPAIR_COST);
        return copy;
    }

    public static ItemStack create(String id, int amount) {
        Def def = DEFS.get(id);
        if (def == null) {
            throw new IllegalArgumentException("unknown item " + id);
        }
        ItemStack stack = ItemStack.of(def.base(), Math.max(1, amount));
        stack.editMeta(meta -> meta.getPersistentDataContainer().set(ID_KEY, PersistentDataType.STRING, id));
        stack.setData(DataComponentTypes.ITEM_MODEL, Key.key(NS, id));
        stack.setData(DataComponentTypes.ITEM_NAME, Component.text(def.name()));
        switch (def.kind()) {
            case TOOL -> tool(stack, def);
            case ARMOR -> armor(stack, def);
            default -> {
            }
        }
        if (id.equals("astrite_upgrade_smithing_template")) {
            stack.setData(DataComponentTypes.LORE, ItemLore.lore(List.of(
                plain("아스트라이트 강화", NamedTextColor.GRAY),
                Component.empty(),
                plain("적용 대상:", NamedTextColor.GRAY),
                plain(" 다이아몬드 장비", NamedTextColor.BLUE),
                plain("재료:", NamedTextColor.GRAY),
                plain(" 아스트라이트 주괴", NamedTextColor.BLUE))));
        }
        return stack;
    }

    private static Component plain(String text, NamedTextColor color) {
        return Component.text(text, color).decoration(TextDecoration.ITALIC, false);
    }

    private static void tool(ItemStack stack, Def def) {
        boolean lun = def.mat() == Mat.ASTRITE;
        double[] stat = (lun ? LUN_TOOL : ADA_TOOL).get(def.part());
        stack.setData(DataComponentTypes.MAX_DAMAGE, lun ? 540 : 3200);
        stack.unsetData(DataComponentTypes.REPAIRABLE);
        stack.setData(DataComponentTypes.ENCHANTABLE, Enchantable.enchantable(12));
        ItemAttributeModifiers.Builder attrs = ItemAttributeModifiers.itemAttributes()
            .addModifier(Attribute.ATTACK_DAMAGE, new AttributeModifier(NamespacedKey.minecraft("base_attack_damage"), stat[0] - 1,
                AttributeModifier.Operation.ADD_NUMBER, EquipmentSlotGroup.MAINHAND))
            .addModifier(Attribute.ATTACK_SPEED, new AttributeModifier(NamespacedKey.minecraft("base_attack_speed"), stat[1] - 4,
                AttributeModifier.Operation.ADD_NUMBER, EquipmentSlotGroup.MAINHAND));
        if (lun && MINING_TOOLS.contains(def.part())) {
            attrs.addModifier(Attribute.BLOCK_INTERACTION_RANGE, new AttributeModifier(new NamespacedKey(NS, "astrite_reach"), 1,
                AttributeModifier.Operation.ADD_NUMBER, EquipmentSlotGroup.MAINHAND));
        }
        stack.setData(DataComponentTypes.ATTRIBUTE_MODIFIERS, attrs.build());
        Tool base = stack.getData(DataComponentTypes.TOOL);
        if (base != null && MINING_TOOLS.contains(def.part())) {
            float speed = lun ? 12f : 10f;
            List<Tool.Rule> rules = new ArrayList<>();
            for (Tool.Rule rule : base.rules()) {
                Float s = rule.speed();
                Float newSpeed = s != null && s > 1.5f ? Float.valueOf(speed) : s;
                rules.add(Tool.rule(rule.blocks(), newSpeed, rule.correctForDrops()));
            }
            stack.setData(DataComponentTypes.TOOL, Tool.tool()
                .defaultMiningSpeed(base.defaultMiningSpeed())
                .damagePerBlock(base.damagePerBlock())
                .canDestroyBlocksInCreative(base.canDestroyBlocksInCreative())
                .addRules(rules)
                .build());
        }
    }

    private static void armor(ItemStack stack, Def def) {
        boolean lun = def.mat() == Mat.ASTRITE;
        int[] stat = (lun ? LUN_ARMOR : ADA_ARMOR).get(def.part());
        EquipmentSlotGroup group = switch (def.part()) {
            case "helmet" -> EquipmentSlotGroup.HEAD;
            case "chestplate" -> EquipmentSlotGroup.CHEST;
            case "leggings" -> EquipmentSlotGroup.LEGS;
            default -> EquipmentSlotGroup.FEET;
        };
        NamespacedKey key = NamespacedKey.minecraft("armor." + def.part());
        stack.setData(DataComponentTypes.MAX_DAMAGE, stat[1]);
        stack.unsetData(DataComponentTypes.REPAIRABLE);
        stack.setData(DataComponentTypes.ENCHANTABLE, Enchantable.enchantable(lun ? 15 : 12));
        stack.setData(DataComponentTypes.ATTRIBUTE_MODIFIERS, ItemAttributeModifiers.itemAttributes()
            .addModifier(Attribute.ARMOR, new AttributeModifier(key, stat[0], AttributeModifier.Operation.ADD_NUMBER, group))
            .addModifier(Attribute.ARMOR_TOUGHNESS, new AttributeModifier(key, lun ? 6 : 4, AttributeModifier.Operation.ADD_NUMBER, group))
            .addModifier(Attribute.KNOCKBACK_RESISTANCE, new AttributeModifier(key, lun ? 0.18 : 0.15, AttributeModifier.Operation.ADD_NUMBER, group))
            .build());
        Equippable base = stack.getData(DataComponentTypes.EQUIPPABLE);
        if (base != null) {
            Equippable.Builder b = Equippable.equippable(base.slot())
                .equipSound(base.equipSound())
                .assetId(Key.key(NS, word(def.mat())))
                .dispensable(base.dispensable())
                .swappable(base.swappable())
                .damageOnHurt(base.damageOnHurt())
                .equipOnInteract(base.equipOnInteract());
            if (base.allowedEntities() != null) {
                b.allowedEntities(base.allowedEntities());
            }
            stack.setData(DataComponentTypes.EQUIPPABLE, b.build());
        }
    }

    /** Mining tier of a held pickaxe: 0 wood/gold .. 4 netherite, 5 Astrite, 6 Adamantite; -1 when not a pickaxe. */
    public static int pickaxeTier(ItemStack stack) {
        Def def = def(stack);
        if (def != null) {
            if (!def.isPickaxe()) {
                return -1;
            }
            return def.mat() == Mat.ASTRITE ? 5 : 6;
        }
        if (stack == null) {
            return -1;
        }
        return switch (stack.getType()) {
            case WOODEN_PICKAXE, GOLDEN_PICKAXE -> 0;
            case STONE_PICKAXE, COPPER_PICKAXE -> 1;
            case IRON_PICKAXE -> 2;
            case DIAMOND_PICKAXE -> 3;
            case NETHERITE_PICKAXE -> 4;
            default -> -1;
        };
    }
}
