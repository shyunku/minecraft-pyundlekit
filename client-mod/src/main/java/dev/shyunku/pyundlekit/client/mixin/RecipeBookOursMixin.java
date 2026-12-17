package dev.shyunku.pyundlekit.client.mixin;

import dev.shyunku.pyundlekit.client.RecipeBookOurs;
import net.minecraft.world.entity.player.StackedItemContents;
import net.minecraft.world.item.crafting.display.RecipeDisplayEntry;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Recipes that need our items are judged by our item ids (see RecipeBookOurs). */
@Mixin(RecipeDisplayEntry.class)
public abstract class RecipeBookOursMixin {
    @Inject(method = "canCraft", at = @At("HEAD"), cancellable = true)
    private void pyundlekit$ours(StackedItemContents contents, CallbackInfoReturnable<Boolean> cir) {
        Boolean ours = RecipeBookOurs.canCraft((RecipeDisplayEntry) (Object) this, contents);
        if (ours != null) {
            cir.setReturnValue(ours);
        }
    }
}
