package dev.shyunku.pyundlekit.ore;

import io.papermc.paper.datacomponent.DataComponentTypes;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import org.bukkit.Keyed;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.block.Container;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.CrafterCraftEvent;
import org.bukkit.event.inventory.PrepareAnvilEvent;
import org.bukkit.event.inventory.PrepareGrindstoneEvent;
import org.bukkit.event.inventory.PrepareItemCraftEvent;
import org.bukkit.event.inventory.PrepareSmithingEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.Recipe;
import org.bukkit.inventory.meta.Repairable;
import org.bukkit.inventory.view.AnvilView;

/**
 * Keeps our items out of vanilla recipes (their base items are netherite items), repairs our gear with our
 * ingots in the anvil, and keeps Mending off Astrite gear.
 */
public final class OreGuards implements Listener {
    private final List<NamespacedKey> recipeKeys;

    public OreGuards(List<NamespacedKey> recipeKeys) {
        this.recipeKeys = recipeKeys;
    }

    private static boolean ours(Recipe recipe) {
        return recipe instanceof Keyed keyed && OreItems.NS.equals(keyed.getKey().getNamespace());
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        event.getPlayer().discoverRecipes(recipeKeys);
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onCraft(PrepareItemCraftEvent event) {
        if (event.getRecipe() == null || ours(event.getRecipe())) {
            return;
        }
        for (ItemStack stack : event.getInventory().getMatrix()) {
            if (OreItems.id(stack) != null) {
                event.getInventory().setResult(merged(event.getInventory().getMatrix()));
                return;
            }
        }
    }

    /**
     * Two pieces of the same gear of ours and nothing else become one, as vanilla does with its gear: both durabilities
     * and 5% more, only curses are kept. Null for anything else.
     */
    private static ItemStack merged(ItemStack[] matrix) {
        List<ItemStack> pieces = Arrays.stream(matrix).filter(stack -> stack != null && !stack.getType().isAir()).toList();
        if (pieces.size() != 2) {
            return null;
        }
        ItemStack a = pieces.get(0);
        ItemStack b = pieces.get(1);
        OreItems.Def def = OreItems.def(a);
        if (def == null || def.kind() != OreItems.Kind.TOOL && def.kind() != OreItems.Kind.ARMOR || !def.id().equals(OreItems.id(b))) {
            return null;
        }
        ItemStack result = OreItems.create(def.id(), 1);
        int max = result.getDataOrDefault(DataComponentTypes.MAX_DAMAGE, 0);
        int left = 2 * max - a.getDataOrDefault(DataComponentTypes.DAMAGE, 0) - b.getDataOrDefault(DataComponentTypes.DAMAGE, 0) + max * 5 / 100;
        result.setData(DataComponentTypes.DAMAGE, Math.max(0, max - left));
        for (ItemStack piece : pieces) {
            piece.getEnchantments().forEach((enchantment, level) -> {
                if (enchantment.isCursed() && level > result.getEnchantmentLevel(enchantment)) {
                    result.addUnsafeEnchantment(enchantment, level);
                }
            });
        }
        return result;
    }

    /**
     * An allay holding netherite scrap (or one of our items) gathers only that exact item: every item of ours is
     * netherite scrap underneath, so otherwise it would hoover up all of them (#47 S-list, allay).
     */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onAllayPickup(org.bukkit.event.entity.EntityPickupItemEvent event) {
        if (!(event.getEntity() instanceof org.bukkit.entity.Allay allay)) {
            return;
        }
        ItemStack item = event.getItem().getItemStack();
        ItemStack held = allay.getEquipment().getItemInMainHand();
        if (!Objects.equals(OreItems.id(item), OreItems.id(held))) {
            event.setCancelled(true);
        }
    }

    /** The crafter has its own event: without this, our netherite-scrap based items craft netherite ingots there. */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onCrafterCraft(CrafterCraftEvent event) {
        if (ours(event.getRecipe()) || !(event.getBlock().getState() instanceof Container crafter)) {
            return;
        }
        for (ItemStack stack : crafter.getInventory().getContents()) {
            if (OreItems.id(stack) != null) {
                ItemStack merged = merged(crafter.getInventory().getContents());
                if (merged == null) {
                    event.setCancelled(true);
                } else {
                    event.setResult(merged);
                }
                return;
            }
        }
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onSmithing(PrepareSmithingEvent event) {
        var inv = event.getInventory();
        ItemStack template = inv.getInputTemplate();
        ItemStack base = inv.getInputEquipment();
        ItemStack addition = inv.getInputMineral();
        ItemStack result = event.getResult();
        if (result == null || result.getType().isAir()) {
            return;
        }
        boolean ourRecipe = inv.getRecipe() != null && ours(inv.getRecipe());
        if (!ourRecipe) {
            // our gear can still take armor trims; our materials never feed vanilla recipes
            if (OreItems.id(template) != null || OreItems.id(addition) != null) {
                event.setResult(null);
            }
            return;
        }
        // Astrite gear never has Mending: diamond gear that carries it loses it here, as the preview shows
        OreItems.Def made = OreItems.def(result);
        if (made != null && made.mat() == OreItems.Mat.ASTRITE && hasMending(result)) {
            result = result.clone();
            result.removeEnchantment(Enchantment.MENDING);
            event.setResult(result);
        }
        // diamond gear has more durability than Astrite gear: keep the same share of wear
        if (base != null) {
            Integer damage = base.getData(DataComponentTypes.DAMAGE);
            Integer baseMax = base.getData(DataComponentTypes.MAX_DAMAGE);
            Integer newMax = result.getData(DataComponentTypes.MAX_DAMAGE);
            if (damage != null && damage > 0 && baseMax != null && newMax != null) {
                ItemStack fixed = result.clone();
                fixed.setData(DataComponentTypes.DAMAGE, Math.min(newMax - 1, (int) Math.round(damage * (double) newMax / baseMax)));
                event.setResult(fixed);
            }
        }
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onGrindstone(PrepareGrindstoneEvent event) {
        ItemStack a = event.getInventory().getUpperItem();
        ItemStack b = event.getInventory().getLowerItem();
        if (a != null && b != null && !a.getType().isAir() && !b.getType().isAir()
            && (OreItems.id(a) != null || OreItems.id(b) != null) && !Objects.equals(OreItems.id(a), OreItems.id(b))) {
            event.setResult(null);
        }
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onAnvil(PrepareAnvilEvent event) {
        AnvilView view = event.getView();
        ItemStack left = event.getInventory().getFirstItem();
        ItemStack right = event.getInventory().getSecondItem();
        OreItems.Def leftDef = OreItems.def(left);
        OreItems.Def rightDef = OreItems.def(right);
        if (leftDef == null && rightDef == null) {
            return;
        }
        if (leftDef != null && (leftDef.kind() == OreItems.Kind.TOOL || leftDef.kind() == OreItems.Kind.ARMOR)
            && rightDef != null && rightDef.id().equals(OreItems.word(leftDef.mat()) + "_ingot")) {
            repair(event, view, left, right);
            return;
        }
        boolean book = right != null && right.getType() == Material.ENCHANTED_BOOK;
        boolean sameOrEmpty = right == null || right.getType().isAir() || Objects.equals(OreItems.id(left), OreItems.id(right));
        if (!book && !sameOrEmpty) {
            event.setResult(null);
            return;
        }
        ItemStack result = event.getResult();
        if (leftDef != null && leftDef.mat() == OreItems.Mat.ASTRITE && result != null && hasMending(result)) {
            event.setResult(null);
        }
    }

    private static boolean hasMending(ItemStack stack) {
        return stack.getEnchantmentLevel(Enchantment.MENDING) > 0;
    }

    /** Like vanilla repair with the gear's material: each ingot restores a quarter of the durability. */
    private static void repair(PrepareAnvilEvent event, AnvilView view, ItemStack left, ItemStack right) {
        Integer damage = left.getData(DataComponentTypes.DAMAGE);
        Integer max = left.getData(DataComponentTypes.MAX_DAMAGE);
        if (damage == null || damage <= 0 || max == null) {
            event.setResult(null);
            return;
        }
        int per = Math.max(1, max / 4);
        int count = Math.min(right.getAmount(), (damage + per - 1) / per);
        ItemStack result = left.clone();
        result.setData(DataComponentTypes.DAMAGE, Math.max(0, damage - count * per));
        int prior = left.getItemMeta() instanceof Repairable r ? r.getRepairCost() : 0;
        int cost = prior + count;
        String name = view.getRenameText();
        if (name != null && !name.isBlank()) {
            result.editMeta(m -> m.customName(net.kyori.adventure.text.Component.text(name)));
            cost += 1;
        }
        result.editMeta(m -> {
            if (m instanceof Repairable r) {
                r.setRepairCost(prior * 2 + 1);
            }
        });
        event.setResult(result);
        view.setRepairCost(cost);
        view.setRepairItemCountCost(count);
    }
}
