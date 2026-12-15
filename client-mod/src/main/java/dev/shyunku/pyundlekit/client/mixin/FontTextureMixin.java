package dev.shyunku.pyundlekit.client.mixin;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.textures.FilterMode;
import java.util.function.Supplier;
import net.minecraft.client.gui.font.FontTexture;
import net.minecraft.client.gui.font.GlyphRenderTypes;
import net.minecraft.client.renderer.texture.AbstractTexture;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Glyph sheets of the mod's own fonts (Oxanium, Noto Sans KR) are sampled with a linear filter.
 * The game samples every glyph sheet with nearest, which is right for the pixel font but makes
 * anti-aliased TTF glyphs look jagged whenever the sheet is not drawn 1:1 with the screen.
 * The game's own fonts keep nearest.
 */
@Mixin(FontTexture.class)
abstract class FontTextureMixin extends AbstractTexture {
    @Inject(method = "<init>", at = @At("TAIL"))
    private void pyundlekit$linearForOwnFonts(Supplier<String> name, GlyphRenderTypes renderTypes, boolean colored, CallbackInfo info) {
        if (name.get().startsWith("pyundlekit:")) {
            this.sampler = RenderSystem.getSamplerCache().getRepeat(FilterMode.LINEAR);
            // the gaps between glyphs are never written; a linear filter reads them at glyph edges
            com.mojang.blaze3d.platform.NativeImage.Format format = colored
                ? com.mojang.blaze3d.platform.NativeImage.Format.RGBA : com.mojang.blaze3d.platform.NativeImage.Format.LUMINANCE;
            try (com.mojang.blaze3d.platform.NativeImage empty = new com.mojang.blaze3d.platform.NativeImage(format,
                this.texture.getWidth(0), this.texture.getHeight(0), true)) {
                RenderSystem.getDevice().createCommandEncoder().writeToTexture(this.texture, empty);
            }
            dev.shyunku.pyundlekit.client.SmoothFonts.add(this.textureView);
        }
    }
}
