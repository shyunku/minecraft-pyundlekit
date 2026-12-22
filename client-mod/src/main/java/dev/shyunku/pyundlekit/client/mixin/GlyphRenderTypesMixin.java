package dev.shyunku.pyundlekit.client.mixin;

import dev.shyunku.pyundlekit.client.SmoothText;
import net.minecraft.client.gui.font.GlyphRenderTypes;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Glyph sheets of the mod's fonts draw GUI text and the see-through part of name tags with the smooth text pipelines. */
@Mixin(GlyphRenderTypes.class)
abstract class GlyphRenderTypesMixin {
    @Inject(method = "createForGrayscaleTexture", at = @At("RETURN"), cancellable = true)
    private static void pyundlekit$smoothGui(Identifier texture, CallbackInfoReturnable<GlyphRenderTypes> info) {
        if (SmoothText.ownTexture(texture)) {
            GlyphRenderTypes types = info.getReturnValue();
            info.setReturnValue(new GlyphRenderTypes(types.normal(), SmoothText.seeThrough(texture), types.polygonOffset(), SmoothText.pipeline()));
        }
    }
}
