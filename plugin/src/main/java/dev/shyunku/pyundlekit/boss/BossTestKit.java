package dev.shyunku.pyundlekit.boss;

import dev.shyunku.pyundlekit.ore.OreItems;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.block.Chest;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Player;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.inventory.meta.PotionMeta;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.potion.PotionType;

/**
 * Admin test kit for boss fights ({@code /pyundle boss kit [player]}): the best gear we have, worn and in hand, and
 * comparison sets in chests next to the player. Our items come from {@link OreItems} and the gun service, so lore
 * and tooltips are the real ones.
 */
final class BossTestKit {
    private BossTestKit() {
    }

    static String give(JavaPlugin plugin, Player p) {
        List<ItemStack> spill = new ArrayList<>();
        PlayerInventory inv = p.getInventory();

        // wear the adamantite set; whatever was worn goes to the chest
        String[] parts = {"helmet", "chestplate", "leggings", "boots"};
        EquipmentSlot[] slots = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};
        for (int i = 0; i < 4; i++) {
            ItemStack old = inv.getItem(slots[i]);
            if (old != null && !old.getType().isAir()) {
                spill.add(old);
            }
            inv.setItem(slots[i], armor(OreItems.create("adamantite_" + parts[i], 1), parts[i]));
        }

        List<ItemStack> main = new ArrayList<>();
        main.add(sword(OreItems.create("adamantite_sword", 1)));
        main.add(axe(OreItems.create("adamantite_axe", 1)));
        dev.shyunku.pyundlekit.gun.GunService guns = ((dev.shyunku.pyundlekit.PyundleKitPlugin) plugin).getGunService();
        if (guns != null) {
            main.add(ench(guns.items().pistol(), Map.of(Enchantment.POWER, 5, Enchantment.QUICK_CHARGE, 3,
                Enchantment.PIERCING, 4, Enchantment.UNBREAKING, 3, Enchantment.MENDING, 1)));
            main.add(guns.items().bullet(64));
            main.add(guns.items().bullet(64));
        }
        main.add(ench(new ItemStack(Material.BOW), Map.of(Enchantment.POWER, 5, Enchantment.INFINITY, 1,
            Enchantment.UNBREAKING, 3, Enchantment.FLAME, 1, Enchantment.PUNCH, 2)));
        main.add(ench(new ItemStack(Material.CROSSBOW), Map.of(Enchantment.QUICK_CHARGE, 3, Enchantment.PIERCING, 4,
            Enchantment.UNBREAKING, 3, Enchantment.MENDING, 1)));
        main.add(new ItemStack(Material.ARROW, 64));
        main.add(ench(new ItemStack(Material.TRIDENT), Map.of(Enchantment.LOYALTY, 3, Enchantment.IMPALING, 5,
            Enchantment.UNBREAKING, 3, Enchantment.MENDING, 1)));
        main.add(pickaxe(OreItems.create("adamantite_pickaxe", 1)));
        main.add(new ItemStack(Material.GOLDEN_APPLE, 16));
        main.add(new ItemStack(Material.ENCHANTED_GOLDEN_APPLE, 4));
        main.add(new ItemStack(Material.TOTEM_OF_UNDYING));
        main.add(new ItemStack(Material.TOTEM_OF_UNDYING));
        main.add(new ItemStack(Material.ENDER_PEARL, 16));
        main.add(new ItemStack(Material.COOKED_BEEF, 64));
        main.add(new ItemStack(Material.COBBLESTONE, 64));
        main.add(potion(PotionType.STRONG_REGENERATION, 2));
        main.add(potion(PotionType.STRONG_STRENGTH, 2));
        main.add(potion(PotionType.STRONG_SWIFTNESS, 2));
        main.add(potion(PotionType.LONG_FIRE_RESISTANCE, 2));
        main.add(potion(PotionType.WATER, 4));
        spill.addAll(inv.addItem(main.toArray(ItemStack[]::new)).values());

        // comparison sets
        List<ItemStack> compare = new ArrayList<>();
        for (String part : parts) {
            compare.add(armor(OreItems.create("astrite_" + part, 1), part));
        }
        for (String part : parts) {
            compare.add(armor(new ItemStack(Material.valueOf("NETHERITE_" + part.toUpperCase())), part));
        }
        compare.add(sword(new ItemStack(Material.NETHERITE_SWORD)));
        compare.addAll(spill);

        Location at = p.getLocation().getBlock().getLocation();
        org.bukkit.util.Vector side = p.getLocation().getDirection().setY(0);
        int dx = Math.abs(side.getX()) > Math.abs(side.getZ()) ? 0 : 1;
        int dz = 1 - dx;
        int placed = 0;
        for (int c = 0; c < 2 && !compare.isEmpty(); c++) {
            Block b = at.clone().add(dx * (2 + c * 2), 0, dz * (2 + c * 2)).getBlock();
            b.setType(Material.CHEST);
            Chest chest = (Chest) b.getState();
            List<ItemStack> rest = new ArrayList<>(chest.getBlockInventory().addItem(compare.toArray(ItemStack[]::new)).values());
            compare = rest;
            placed++;
        }
        for (ItemStack left : compare) {
            p.getWorld().dropItem(p.getLocation(), left);
        }
        Bukkit.getScheduler().runTaskLater(plugin, () -> { }, 1L);
        double armorPoints = p.getAttribute(org.bukkit.attribute.Attribute.ARMOR).getValue();
        double toughness = p.getAttribute(org.bukkit.attribute.Attribute.ARMOR_TOUGHNESS).getValue();
        return String.format("%s: adamantite set worn (armor %.0f, toughness %.0f, Protection IV x4 = EPF 16 / 64%%), %d chest(s)",
            p.getName(), armorPoints, toughness, placed);
    }

    private static ItemStack ench(ItemStack stack, Map<Enchantment, Integer> levels) {
        levels.forEach(stack::addUnsafeEnchantment);
        return stack;
    }

    private static ItemStack armor(ItemStack stack, String part) {
        ench(stack, Map.of(Enchantment.PROTECTION, 4, Enchantment.UNBREAKING, 3, Enchantment.MENDING, 1));
        switch (part) {
            case "helmet" -> ench(stack, Map.of(Enchantment.RESPIRATION, 3, Enchantment.AQUA_AFFINITY, 1));
            case "leggings" -> ench(stack, Map.of(Enchantment.SWIFT_SNEAK, 3));
            case "boots" -> ench(stack, Map.of(Enchantment.FEATHER_FALLING, 4, Enchantment.DEPTH_STRIDER, 3));
            default -> {
            }
        }
        return stack;
    }

    private static ItemStack sword(ItemStack stack) {
        return ench(stack, Map.of(Enchantment.SHARPNESS, 5, Enchantment.UNBREAKING, 3, Enchantment.MENDING, 1,
            Enchantment.LOOTING, 3, Enchantment.FIRE_ASPECT, 2, Enchantment.SWEEPING_EDGE, 3));
    }

    private static ItemStack axe(ItemStack stack) {
        return ench(stack, Map.of(Enchantment.SHARPNESS, 5, Enchantment.UNBREAKING, 3, Enchantment.MENDING, 1));
    }

    private static ItemStack pickaxe(ItemStack stack) {
        return ench(stack, Map.of(Enchantment.EFFICIENCY, 5, Enchantment.UNBREAKING, 3, Enchantment.MENDING, 1,
            Enchantment.FORTUNE, 3));
    }

    private static ItemStack potion(PotionType type, int n) {
        ItemStack stack = new ItemStack(Material.POTION, n);
        stack.editMeta(PotionMeta.class, m -> m.setBasePotionType(type));
        return stack;
    }
}
