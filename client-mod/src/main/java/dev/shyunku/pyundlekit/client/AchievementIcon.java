package dev.shyunku.pyundlekit.client;

import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** The item behind an achievement icon: a vanilla item id, or "pyundlekit:<id>" for one of our items by its model. */
final class AchievementIcon {
    private AchievementIcon() {
    }

    /** Empty when there is no such item. */
    static ItemStack stack(String icon) {
        Identifier id = icon.isEmpty() ? null : Identifier.tryParse(icon);
        if (id == null) {
            return ItemStack.EMPTY;
        }
        if (id.getNamespace().equals("pyundlekit")) {
            ItemStack stack = new ItemStack(Items.NETHERITE_SCRAP);
            stack.set(DataComponents.ITEM_MODEL, id);
            return stack;
        }
        return BuiltInRegistries.ITEM.getOptional(id).map(ItemStack::new).orElse(ItemStack.EMPTY);
    }
}
