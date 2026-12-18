package dev.shyunku.pyundlekit.client.mixin;

import dev.shyunku.pyundlekit.client.Guns;
import net.minecraft.client.renderer.FirstPersonHandsAndItemsRenderer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUseAnimation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * Aiming uses the bow pose so other players see the arms raised, but in first person the pistol must not
 * pull back and shake like a drawn bow: it is held still, as when not aiming.
 */
@Mixin(FirstPersonHandsAndItemsRenderer.class)
public class GunHandMixin {
    @Redirect(method = "submitArmWithItem", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/world/item/ItemStack;getUseAnimation()Lnet/minecraft/world/item/ItemUseAnimation;"))
    private ItemUseAnimation pyundlekit$pistolHeldStill(ItemStack stack) {
        return Guns.isPistol(stack) ? ItemUseAnimation.NONE : stack.getUseAnimation();
    }
}
