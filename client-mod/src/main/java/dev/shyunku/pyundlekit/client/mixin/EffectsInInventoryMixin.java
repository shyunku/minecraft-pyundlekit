package dev.shyunku.pyundlekit.client.mixin;

import dev.shyunku.pyundlekit.client.ThirstRelief;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.EffectsInInventory;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** While 갈증 완화 runs, the effect list is drawn by {@link ThirstRelief}: the real effects first, then it. */
@Mixin(EffectsInInventory.class)
public abstract class EffectsInInventoryMixin {
    @Shadow
    @Final
    private AbstractContainerScreen<?> screen;

    @Inject(method = "extractRenderState", at = @At("HEAD"), cancellable = true)
    private void pyundlekit$relief(GuiGraphicsExtractor g, int mouseX, int mouseY, CallbackInfo ci) {
        if (ThirstRelief.extractInventory((EffectsInInventory) (Object) this, screen, g, mouseX, mouseY)) {
            ci.cancel();
        }
    }
}
