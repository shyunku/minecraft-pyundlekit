package dev.shyunku.pyundlekit.gun;

import dev.shyunku.pyundlekit.ore.OreItems;
import io.papermc.paper.datacomponent.DataComponentTypes;
import io.papermc.paper.datacomponent.item.Consumable;
import io.papermc.paper.datacomponent.item.ItemLore;
import io.papermc.paper.datacomponent.item.Repairable;
import io.papermc.paper.datacomponent.item.UseEffects;
import io.papermc.paper.datacomponent.item.consumable.ItemUseAnimation;
import io.papermc.paper.registry.RegistryKey;
import io.papermc.paper.registry.keys.ItemTypeKeys;
import io.papermc.paper.registry.set.RegistrySet;
import java.util.List;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;

/**
 * The pistol and its copper bullets (#35). Same id tag as the ore items, so the ore guards keep them
 * out of vanilla recipes. Aiming is vanilla item use: an endless silent "consumable" with the bow pose,
 * so the server slows the player and blocks sprinting, and other players see the arms raised.
 */
public final class GunItems {
    public static final String PISTOL = "pistol";
    public static final String BULLET = "bullet";
    public static final String PART = "pistol_part";
    public static final String CYLINDER = "pistol_cylinder";
    /** Rounds in the magazine, on the pistol itself (custom_data, so the client HUD can read it). */
    public static final NamespacedKey LOADED = new NamespacedKey(OreItems.NS, "loaded");
    /** Rounds of a merged pistol that did not fit its magazine, until {@link #takeExtra} hands them back. */
    private static final NamespacedKey EXTRA = new NamespacedKey(OreItems.NS, "extra_rounds");

    private final GunSettings settings;

    public GunItems(GunSettings settings) {
        this.settings = settings;
    }

    public static boolean isPistol(ItemStack stack) {
        return PISTOL.equals(OreItems.id(stack));
    }

    public static boolean isBullet(ItemStack stack) {
        return BULLET.equals(OreItems.id(stack));
    }

    public static int loaded(ItemStack stack) {
        if (stack == null || !stack.hasItemMeta()) {
            return 0;
        }
        Integer n = stack.getItemMeta().getPersistentDataContainer().get(LOADED, PersistentDataType.INTEGER);
        return n == null ? 0 : n;
    }

    public static void setLoaded(ItemStack stack, int n) {
        stack.editMeta(meta -> meta.getPersistentDataContainer().set(LOADED, PersistentDataType.INTEGER, n));
    }

    static boolean hasExtra(ItemStack stack) {
        return isPistol(stack) && stack.getItemMeta().getPersistentDataContainer().has(EXTRA, PersistentDataType.INTEGER);
    }

    /** Takes the rounds that did not fit the magazine off the pistol and returns how many there were. */
    static int takeExtra(ItemStack stack) {
        if (!hasExtra(stack)) {
            return 0;
        }
        int n = extra(stack);
        stack.editMeta(meta -> meta.getPersistentDataContainer().remove(EXTRA));
        return n;
    }

    private static int extra(ItemStack stack) {
        return stack.getItemMeta().getPersistentDataContainer().getOrDefault(EXTRA, PersistentDataType.INTEGER, 0);
    }

    /** One pistol made of two keeps the rounds of both: as many as the magazine holds, the rest set aside on the item. */
    void mergeRounds(ItemStack result, ItemStack a, ItemStack b) {
        int all = loaded(a) + extra(a) + loaded(b) + extra(b);
        int in = Math.min(settings.magazine, all);
        result.editMeta(meta -> {
            var data = meta.getPersistentDataContainer();
            data.set(LOADED, PersistentDataType.INTEGER, in);
            if (all > in) {
                data.set(EXTRA, PersistentDataType.INTEGER, all - in);
            } else {
                data.remove(EXTRA);
            }
        });
    }

    private static ItemStack base(String id, String name, int amount) {
        ItemStack stack = ItemStack.of(Material.NETHERITE_SCRAP, Math.max(1, amount));
        stack.editMeta(meta -> meta.getPersistentDataContainer().set(OreItems.ID_KEY, PersistentDataType.STRING, id));
        stack.setData(DataComponentTypes.ITEM_MODEL, Key.key(OreItems.NS, id));
        stack.setData(DataComponentTypes.ITEM_NAME, Component.text(name));
        stack.unsetData(DataComponentTypes.DAMAGE_RESISTANT);
        return stack;
    }

    public ItemStack pistol() {
        ItemStack stack = base(PISTOL, "권총", 1);
        stack.setData(DataComponentTypes.MAX_STACK_SIZE, 1);
        stack.setData(DataComponentTypes.MAX_DAMAGE, settings.durability);
        stack.setData(DataComponentTypes.DAMAGE, 0);
        stack.setData(DataComponentTypes.REPAIRABLE, Repairable.repairable(RegistrySet.keySet(RegistryKey.ITEM, ItemTypeKeys.IRON_INGOT)));
        // aiming: hold right click. Never finishes (an hour), makes no sound or particles.
        stack.setData(DataComponentTypes.CONSUMABLE, Consumable.consumable()
            .consumeSeconds(3600)
            .animation(ItemUseAnimation.BOW)
            .sound(Key.key("intentionally_empty"))
            .hasConsumeParticles(false)
            .build());
        stack.setData(DataComponentTypes.USE_EFFECTS, UseEffects.useEffects()
            .canSprint(false)
            .speedMultiplier(settings.aimMoveSpeed)
            .interactVibrations(false)
            .build());
        stack.setData(DataComponentTypes.LORE, ItemLore.lore(lore(settings.damage, settings.reloadTicks)));
        setLoaded(stack, 0);
        return stack;
    }

    /** Rewrites the stats lines for the pistol's Power and Quick Charge levels. */
    public void refreshLore(ItemStack stack) {
        if (isPistol(stack)) {
            stack.setData(DataComponentTypes.LORE, ItemLore.lore(lore(GunEnchants.damage(settings, stack), GunEnchants.reloadTicks(settings, stack))));
        }
    }

    private List<Component> lore(double damage, int reloadTicks) {
        return List.of(
            Component.empty(),
            line("주로 사용하는 손에 있을 때:", NamedTextColor.GRAY),
            line(" " + num(damage) + " 피해 (한 발)", NamedTextColor.DARK_GREEN),
            line(" " + num(settings.cooldownTicks / 20.0) + "초마다 발사", NamedTextColor.DARK_GREEN),
            line(" 탄창 " + settings.magazine + "발 · 장전 " + num(reloadTicks / 20.0) + "초", NamedTextColor.DARK_GREEN),
            line(" 사거리 " + num(settings.range) + "칸", NamedTextColor.DARK_GREEN),
            line("좌클릭 발사(한 발씩) · 우클릭 견착 · R 장전", NamedTextColor.GRAY));
    }

    public ItemStack part(int amount) {
        ItemStack stack = base(PART, "권총 부품", amount);
        stack.setData(DataComponentTypes.MAX_STACK_SIZE, 64);
        return stack;
    }

    public ItemStack cylinder(int amount) {
        ItemStack stack = base(CYLINDER, "탄창", amount);
        stack.setData(DataComponentTypes.MAX_STACK_SIZE, 64);
        return stack;
    }

    public ItemStack bullet(int amount) {
        ItemStack stack = base(BULLET, "구리 탄환", amount);
        stack.setData(DataComponentTypes.MAX_STACK_SIZE, 64);
        return stack;
    }

    private static String num(double v) {
        return v == Math.rint(v) ? String.valueOf((long) v) : String.valueOf(Math.round(v * 100) / 100.0);
    }

    private static Component line(String text, NamedTextColor color) {
        return Component.text(text, color).decoration(TextDecoration.ITALIC, false);
    }
}
