package dev.shyunku.pyundlekit.client.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BottleItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Water bottles stack on our server, but the game guesses a filled bottle as a vanilla one that does not, and shows
 * it in a slot of its own until the server answers. Guess it like the water bottles the player already carries.
 */
@Mixin(BottleItem.class)
public class BottleFillMixin {
    @ModifyExpressionValue(method = "use", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/world/item/alchemy/PotionContents;createItemStack(Lnet/minecraft/world/item/Item;Lnet/minecraft/core/Holder;)Lnet/minecraft/world/item/ItemStack;"))
    private ItemStack pyundlekit$fillIntoStack(ItemStack water, @Local(argsOnly = true) Player player) {
        if (!player.level().isClientSide()) {
            return water;
        }
        Inventory inventory = player.getInventory();
        for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
            ItemStack have = inventory.getItem(slot);
            if (have.is(Items.POTION) && have.getCount() < have.getMaxStackSize()) {
                ItemStack same = water.copy();
                same.set(DataComponents.MAX_STACK_SIZE, have.getMaxStackSize());
                if (ItemStack.isSameItemSameComponents(have, same)) {
                    return same;
                }
            }
        }
        return water;
    }
}
