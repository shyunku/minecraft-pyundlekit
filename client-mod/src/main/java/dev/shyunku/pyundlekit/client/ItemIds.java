package dev.shyunku.pyundlekit.client;

import java.util.Optional;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionContents;

/** Item ids as the server's trade data uses them: "minecraft:diamond", or "pyundlekit:jerky" for our items. */
final class ItemIds {
    private static final String BOILED_WATER = "pyundlekit:boiled_water";
    /** The plugin's colour of it (ThirstService). */
    private static final int BOILED_WATER_COLOR = 0x9FE4FF;

    private ItemIds() {
    }

    static String of(ItemStack stack) {
        String ours = ItemIdTooltip.id(stack);
        return ours == null ? BuiltInRegistries.ITEM.getKey(stack.getItem()).toString() : "pyundlekit:" + ours;
    }

    /** A shulker box or bundle with items in it. */
    static boolean filled(ItemStack stack) {
        var box = stack.get(DataComponents.CONTAINER);
        var bundle = stack.get(DataComponents.BUNDLE_CONTENTS);
        return box != null && box.nonEmptyItems().iterator().hasNext() || bundle != null && !bundle.isEmpty();
    }

    /** One of the item, to draw. kind: see ItemKinds, or empty. */
    static ItemStack stack(String id, String kind) {
        ItemStack stack = kind.isEmpty() ? ItemStack.EMPTY : ItemKinds.stack(id, kind);
        return stack.isEmpty() ? stack(id) : stack;
    }

    /** One of the item, to draw; empty when there is no such item. */
    static ItemStack stack(String id) {
        if (id.equals(BOILED_WATER)) {
            ItemStack stack = new ItemStack(Items.POTION);
            stack.set(DataComponents.POTION_CONTENTS, new PotionContents(Optional.empty(), Optional.of(BOILED_WATER_COLOR), java.util.List.of(), Optional.empty()));
            return stack;
        }
        ItemStack stack = AchievementIcon.stack(id);
        // without a kind it would be called "uncraftable potion"
        stack.remove(DataComponents.POTION_CONTENTS);
        return stack;
    }
}
