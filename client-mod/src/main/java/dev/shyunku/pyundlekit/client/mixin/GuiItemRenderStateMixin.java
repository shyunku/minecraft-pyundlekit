package dev.shyunku.pyundlekit.client.mixin;

import dev.shyunku.pyundlekit.client.Silhouette;
import net.minecraft.client.renderer.state.gui.GuiItemRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(GuiItemRenderState.class)
abstract class GuiItemRenderStateMixin {
    @Inject(method = "<init>", at = @At("TAIL"))
    private void pyundlekit$markSilhouette(CallbackInfo info) {
        Silhouette.created(this);
    }
}
