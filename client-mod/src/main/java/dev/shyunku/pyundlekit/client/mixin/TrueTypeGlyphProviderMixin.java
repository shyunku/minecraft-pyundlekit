package dev.shyunku.pyundlekit.client.mixin;

import com.mojang.blaze3d.font.TrueTypeGlyphProvider;
import dev.shyunku.pyundlekit.client.SmoothText;
import java.nio.ByteBuffer;
import org.lwjgl.util.freetype.FT_Face;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(TrueTypeGlyphProvider.class)
abstract class TrueTypeGlyphProviderMixin {
    @org.spongepowered.asm.mixin.Shadow
    private FT_Face face;

    @Inject(method = "close", at = @At("HEAD"))
    private void pyundlekit$forgetFace(CallbackInfo info) {
        if (face != null) {
            SmoothText.faceClosed(face.address());
        }
    }

    @Inject(method = "<init>", at = @At("TAIL"))
    private void pyundlekit$noteFace(ByteBuffer memory, FT_Face face, float size, float oversample, float shiftX, float shiftY, String skip, CallbackInfo info) {
        SmoothText.faceCreated(face.address());
    }

    @ModifyArg(method = "loadGlyph", at = @At(value = "INVOKE", target = "Lorg/lwjgl/util/freetype/FreeType;FT_Load_Glyph(Lorg/lwjgl/util/freetype/FT_Face;II)I"), index = 2)
    private int pyundlekit$lightHinting(FT_Face face, int glyph, int flags) {
        return SmoothText.loadFlags(face.address(), flags);
    }
}
