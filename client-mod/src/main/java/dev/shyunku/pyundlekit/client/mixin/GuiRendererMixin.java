package dev.shyunku.pyundlekit.client.mixin;

import dev.shyunku.pyundlekit.client.Silhouette;
import net.minecraft.client.gui.render.GuiItemAtlas;
import net.minecraft.client.gui.render.GuiRenderer;
import net.minecraft.client.renderer.state.gui.GuiItemRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(GuiRenderer.class)
abstract class GuiRendererMixin {
    @Unique
    private boolean pyundlekit$silhouette;

    @Inject(method = "submitBlitFromItemAtlas", at = @At("HEAD"))
    private void pyundlekit$checkSilhouette(GuiItemRenderState state, GuiItemAtlas.SlotView slot, CallbackInfo info) {
        pyundlekit$silhouette = Silhouette.marked(state);
    }

    /** The atlas blit's colour: black for marked items, so only the item's shape remains. */
    @ModifyArg(method = "submitBlitFromItemAtlas",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/state/gui/BlitRenderState;<init>(Lcom/mojang/renderpearl/api/pipeline/RenderPipeline;Lnet/minecraft/client/gui/render/TextureSetup;Lorg/joml/Matrix3x2fc;IIIIFFFFILnet/minecraft/client/gui/navigation/ScreenRectangle;Lnet/minecraft/client/gui/navigation/ScreenRectangle;)V"),
        index = 11)
    private int pyundlekit$silhouetteColor(int color) {
        return pyundlekit$silhouette ? 0xFF000000 : color;
    }
}
