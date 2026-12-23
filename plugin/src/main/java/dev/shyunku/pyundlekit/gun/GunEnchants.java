package dev.shyunku.pyundlekit.gun;

import io.papermc.paper.datacomponent.DataComponentTypes;
import java.util.HashMap;
import java.util.Map;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.GameMode;
import org.bukkit.Material;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.HumanEntity;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.PrepareAnvilEvent;
import org.bukkit.event.inventory.PrepareGrindstoneEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.EnchantmentStorageMeta;
import org.bukkit.inventory.meta.Repairable;
import org.bukkit.inventory.view.AnvilView;

/**
 * Pistol enchantments (#35, plan A): some vanilla enchantments, put on only in the anvil with an enchanted book
 * (or by merging two pistols). The pistol's base item is in no enchantable tag, so vanilla gives no anvil result;
 * this builds it with the vanilla rules (level merging, XP cost, prior work penalty, renaming). The enchanting
 * table stays closed. Unbreaking and Mending then work by themselves; the others are read when firing.
 */
public final class GunEnchants implements Listener {
    /** Allowed enchantments and their highest level on the pistol. Infinity and Multishot never go on. */
    static final Map<Enchantment, Integer> ALLOWED = Map.of(
        Enchantment.UNBREAKING, 3,
        Enchantment.MENDING, 1,
        Enchantment.POWER, 5,
        Enchantment.QUICK_CHARGE, 3,
        Enchantment.PIERCING, 4,
        Enchantment.FLAME, 1,
        Enchantment.PUNCH, 2);

    private static final int TOO_EXPENSIVE = 40;

    private final GunItems items;

    public GunEnchants(GunItems items) {
        this.items = items;
    }

    /** The level that counts when firing: allowed ones only, capped (enchantments given by command are capped too). */
    static int level(ItemStack gun, Enchantment enchantment) {
        Integer max = ALLOWED.get(enchantment);
        return gun == null || max == null ? 0 : Math.min(max, gun.getEnchantmentLevel(enchantment));
    }

    static double damage(GunSettings settings, ItemStack gun) {
        return settings.damage + settings.powerPerLevel * level(gun, Enchantment.POWER);
    }

    static int reloadTicks(GunSettings settings, ItemStack gun) {
        return Math.max(0, settings.reloadTicks - settings.quickChargeTicksPerLevel * level(gun, Enchantment.QUICK_CHARGE));
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onAnvil(PrepareAnvilEvent event) {
        ItemStack left = event.getInventory().getFirstItem();
        ItemStack right = event.getInventory().getSecondItem();
        if (!GunItems.isPistol(left) || right == null || right.getType().isAir()) {
            return; // renaming stays vanilla
        }
        boolean book = right.getType() == Material.ENCHANTED_BOOK;
        boolean pistol = GunItems.isPistol(right);
        if (!book && !pistol) {
            // iron ingot repair stays vanilla; anything with the pistol's base item (bullets, parts, food, netherite
            // scrap) would pass for a second pistol, and the whole stack would go for 12% durability
            if (right.getType() == left.getType()) {
                event.setResult(null);
            }
            return;
        }
        AnvilView view = event.getView();
        ItemStack result = left.clone();
        int cost = 0;

        if (pistol) {
            items.mergeRounds(result, left, right);
            Integer max = left.getData(DataComponentTypes.MAX_DAMAGE);
            Integer damage = left.getData(DataComponentTypes.DAMAGE);
            Integer otherDamage = right.getData(DataComponentTypes.DAMAGE);
            if (max != null && damage != null && damage > 0) {
                int remaining = max - damage + max - (otherDamage == null ? 0 : otherDamage) + max * 12 / 100;
                result.setData(DataComponentTypes.DAMAGE, Math.max(0, max - remaining));
                cost += 2;
            }
        }

        Map<Enchantment, Integer> incoming = new HashMap<>(book && right.getItemMeta() instanceof EnchantmentStorageMeta meta
            ? meta.getStoredEnchants() : right.getEnchantments());
        boolean applied = false;
        boolean refused = false;
        for (Map.Entry<Enchantment, Integer> e : incoming.entrySet()) {
            Enchantment enchantment = e.getKey();
            Integer max = ALLOWED.get(enchantment);
            boolean ok = max != null;
            for (Enchantment have : result.getEnchantments().keySet()) {
                if (have != enchantment && have.conflictsWith(enchantment)) {
                    ok = false;
                    cost++;
                }
            }
            if (!ok) {
                refused = true;
                continue;
            }
            int now = result.getEnchantmentLevel(enchantment);
            int add = e.getValue();
            int level = Math.min(max, now == add ? add + 1 : Math.max(now, add));
            applied = true;
            result.addUnsafeEnchantment(enchantment, level);
            int multiplier = enchantment.getAnvilCost();
            cost += (book ? Math.max(1, multiplier / 2) : multiplier) * level;
        }
        if (refused && !applied) {
            event.setResult(null);
            return;
        }

        String rename = view.getRenameText();
        Component current = left.getItemMeta().customName();
        if (rename != null && !rename.isBlank()) {
            if (current == null || !PlainTextComponentSerializer.plainText().serialize(current).equals(rename)) {
                result.editMeta(m -> m.customName(Component.text(rename)));
                cost++;
            }
        } else if (current != null) {
            result.editMeta(m -> m.customName(null));
            cost++;
        }
        if (cost <= 0) {
            event.setResult(null);
            return;
        }

        int prior = priorWork(left) + priorWork(right);
        int total = prior + cost;
        HumanEntity player = view.getPlayer();
        if (total >= TOO_EXPENSIVE && player.getGameMode() != GameMode.CREATIVE) {
            event.setResult(null);
            view.setRepairCost(total);
            return;
        }
        int nextWork = Math.max(priorWork(left), priorWork(right)) * 2 + 1;
        result.editMeta(m -> {
            if (m instanceof Repairable r) {
                r.setRepairCost(nextWork);
            }
        });
        items.refreshLore(result);
        event.setResult(result);
        view.setRepairCost(total);
    }

    /** The grindstone takes the enchantments off and merges two pistols as in vanilla; put the base stats back in the lore. */
    @EventHandler(priority = EventPriority.HIGHEST)
    public void onGrindstone(PrepareGrindstoneEvent event) {
        ItemStack result = event.getResult();
        if (GunItems.isPistol(result)) {
            result = result.clone();
            ItemStack upper = event.getInventory().getUpperItem();
            ItemStack lower = event.getInventory().getLowerItem();
            if (GunItems.isPistol(upper) && GunItems.isPistol(lower)) {
                items.mergeRounds(result, upper, lower);
            }
            items.refreshLore(result);
            event.setResult(result);
        }
    }

    private static int priorWork(ItemStack stack) {
        return stack != null && stack.getItemMeta() instanceof Repairable r ? r.getRepairCost() : 0;
    }
}
