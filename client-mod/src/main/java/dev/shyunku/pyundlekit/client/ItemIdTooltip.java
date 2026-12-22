package dev.shyunku.pyundlekit.client;

import java.util.List;
import net.fabricmc.fabric.api.client.item.v1.ItemTooltipCallback;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;

/**
 * F3+H advanced tooltips (owner 2026-12-21): our items show their own id, pyundlekit:&lt;id&gt;, where vanilla shows
 * the base item's id, and the base item on a line below.
 */
public final class ItemIdTooltip {
    private ItemIdTooltip() {
    }

    public static void register() {
        ItemTooltipCallback.EVENT.register((stack, context, flag, lines) -> {
            if (!flag.isAdvanced()) {
                return;
            }
            String id = id(stack);
            if (id == null) {
                return;
            }
            String base = BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
            for (int i = lines.size() - 1; i >= 0; i--) {
                if (lines.get(i).getString().equals(base)) {
                    lines.set(i, Component.literal("pyundlekit:" + id).withStyle(ChatFormatting.DARK_GRAY));
                    lines.add(i + 1, Component.literal("바탕 " + base).withStyle(ChatFormatting.DARK_GRAY, ChatFormatting.ITALIC));
                    return;
                }
            }
        });
    }

    /**
     * Our item id (the plugin's pyundlekit:item tag), or null for vanilla items. Boiled water only has its own marker:
     * giving it the tag too would keep new bottles from stacking with the ones players already have.
     */
    public static String id(ItemStack stack) {
        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        if (data == null) {
            return null;
        }
        return data.copyTag().getCompound("PublicBukkitValues")
            .flatMap(t -> t.getString("pyundlekit:item").or(() -> t.contains("pyundlekit:boiled_water")
                ? java.util.Optional.of("boiled_water") : java.util.Optional.empty()))
            .orElse(null);
    }
}
