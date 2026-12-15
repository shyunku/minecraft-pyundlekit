package dev.shyunku.pyundlekit.client.mixin;

import com.mojang.renderpearl.api.textures.FilterMode;
import dev.shyunku.pyundlekit.client.SmoothFonts;
import net.minecraft.client.gui.font.TextRenderable;
import net.minecraft.client.renderer.state.gui.GlyphRenderState;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/** GUI text from the mod's own font sheets is sampled linearly; everything else stays nearest. */
@Mixin(GlyphRenderState.class)
abstract class GlyphRenderStateMixin {
    @Shadow
    @Final
    private TextRenderable renderable;

    @ModifyArg(method = "textureSetup",
        at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/systems/SamplerCache;getClampToEdge(Lcom/mojang/renderpearl/api/textures/FilterMode;)Lcom/mojang/renderpearl/api/textures/GpuSampler;"))
    private FilterMode pyundlekit$linearForOwnFonts(FilterMode mode) {
        return SmoothFonts.has(renderable.textureView()) ? FilterMode.LINEAR : mode;
    }
}
