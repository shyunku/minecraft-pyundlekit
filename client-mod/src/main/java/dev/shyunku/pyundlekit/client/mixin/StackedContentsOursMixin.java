package dev.shyunku.pyundlekit.client.mixin;

import dev.shyunku.pyundlekit.client.RecipeBookOurs;
import net.minecraft.world.entity.player.StackedItemContents;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Our items (netherite scrap underneath) do not count as netherite scrap or as each other in the recipe book. */
@Mixin(StackedItemContents.class)
public abstract class StackedContentsOursMixin {
    @Inject(method = "accountSimpleStack", at = @At("HEAD"), cancellable = true)
    private void pyundlekit$skipSimple(ItemStack stack, CallbackInfo ci) {
        if (RecipeBookOurs.id(stack) != null) {
            ci.cancel();
        }
    }

    @Inject(method = "accountStack(Lnet/minecraft/world/item/ItemStack;I)V", at = @At("HEAD"), cancellable = true)
    private void pyundlekit$skip(ItemStack stack, int max, CallbackInfo ci) {
        if (RecipeBookOurs.id(stack) != null) {
            ci.cancel();
        }
    }
}
