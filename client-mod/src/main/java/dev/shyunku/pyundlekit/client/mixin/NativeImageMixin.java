package dev.shyunku.pyundlekit.client.mixin;

import com.mojang.blaze3d.platform.NativeImage;
import dev.shyunku.pyundlekit.client.SmoothText;
import org.lwjgl.util.freetype.FT_Face;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/** Rasterizes the mod's glyphs with the same light hinting their metrics were loaded with. */
@Mixin(NativeImage.class)
abstract class NativeImageMixin {
    @ModifyArg(method = "copyFromFont", at = @At(value = "INVOKE", target = "Lorg/lwjgl/util/freetype/FreeType;FT_Load_Glyph(Lorg/lwjgl/util/freetype/FT_Face;II)I"), index = 2)
    private int pyundlekit$lightHinting(FT_Face face, int glyph, int flags) {
        return SmoothText.loadFlags(face.address(), flags);
    }
}
