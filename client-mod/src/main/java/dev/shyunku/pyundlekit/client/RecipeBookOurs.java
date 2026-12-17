package dev.shyunku.pyundlekit.client;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.StackedItemContents;
import net.minecraft.world.inventory.ResultSlot;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.display.RecipeDisplay;
import net.minecraft.world.item.crafting.display.RecipeDisplayEntry;
import net.minecraft.world.item.crafting.display.ShapedCraftingRecipeDisplay;
import net.minecraft.world.item.crafting.display.ShapelessCraftingRecipeDisplay;
import net.minecraft.world.item.crafting.display.SlotDisplay;

/**
 * The recipe book on the client only sees item kinds, and all our items (ores, food, the pot) are netherite
 * scrap underneath, so any of them looked like any other. Here our items are left out of the vanilla count
 * and recipes that need them are checked by our item id (the item model) against what the player holds.
 */
public final class RecipeBookOurs {
    private static final String NS = "pyundlekit";

    private RecipeBookOurs() {
    }

    public static Identifier id(ItemStack stack) {
        Identifier model = stack.isEmpty() ? null : stack.get(DataComponents.ITEM_MODEL);
        return model != null && NS.equals(model.getNamespace()) ? model : null;
    }

    private static Identifier id(SlotDisplay slot) {
        if (slot instanceof SlotDisplay.ItemStackSlotDisplay s) {
            Identifier model = s.stack().get(DataComponents.ITEM_MODEL);
            return model != null && NS.equals(model.getNamespace()) ? model : null;
        }
        if (slot instanceof SlotDisplay.Composite c && !c.contents().isEmpty()) {
            Identifier first = id(c.contents().get(0));
            for (SlotDisplay d : c.contents()) {
                if (first == null || !first.equals(id(d))) {
                    return null;
                }
            }
            return first;
        }
        return null;
    }

    private static List<SlotDisplay> slots(RecipeDisplay display) {
        if (display instanceof ShapedCraftingRecipeDisplay d) {
            return d.ingredients();
        }
        if (display instanceof ShapelessCraftingRecipeDisplay d) {
            return d.ingredients();
        }
        return List.of();
    }

    /** null = not one of our recipes (vanilla decides); else whether the player can craft it. */
    public static Boolean canCraft(RecipeDisplayEntry entry, StackedItemContents contents) {
        Map<Identifier, Integer> need = new HashMap<>();
        for (SlotDisplay slot : slots(entry.display())) {
            Identifier id = id(slot);
            if (id != null) {
                need.merge(id, 1, Integer::sum);
            }
        }
        if (need.isEmpty()) {
            return null;
        }
        Minecraft client = Minecraft.getInstance();
        if (client.player == null) {
            return false;
        }
        Map<Identifier, Integer> have = new HashMap<>();
        for (Slot slot : client.player.containerMenu.slots) {
            if (slot instanceof ResultSlot) {
                continue;
            }
            Identifier id = id(slot.getItem());
            if (id != null) {
                have.merge(id, slot.getItem().getCount(), Integer::sum);
            }
        }
        for (Map.Entry<Identifier, Integer> e : need.entrySet()) {
            if (have.getOrDefault(e.getKey(), 0) < e.getValue()) {
                return false;
            }
        }
        if (entry.craftingRequirements().isEmpty()) {
            return false;
        }
        // the rest (gold, sticks, diamonds, ...) the vanilla way, without the netherite scrap stand-ins for ours
        int skip = need.values().stream().mapToInt(Integer::intValue).sum();
        List<Ingredient> rest = new ArrayList<>();
        for (Ingredient ingredient : entry.craftingRequirements().get()) {
            boolean scrap = ingredient.items().allMatch(h -> h.value() == Items.NETHERITE_SCRAP);
            if (scrap && skip > 0) {
                skip--;
                continue;
            }
            rest.add(ingredient);
        }
        return rest.isEmpty() || contents.canCraft(rest, null);
    }
}
