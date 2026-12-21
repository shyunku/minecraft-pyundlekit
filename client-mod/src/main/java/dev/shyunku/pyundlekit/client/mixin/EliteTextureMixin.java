package dev.shyunku.pyundlekit.client.mixin;

import dev.shyunku.pyundlekit.client.EliteLook;
import dev.shyunku.pyundlekit.client.Elites;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** Elite mobs are drawn with their own skin (same layout as the vanilla one, twice the texel density). */
@Mixin(LivingEntityRenderer.class)
public class EliteTextureMixin {
    @Redirect(method = "getRenderType", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/client/renderer/entity/LivingEntityRenderer;getTextureLocation(Lnet/minecraft/client/renderer/entity/state/LivingEntityRenderState;)Lnet/minecraft/resources/Identifier;"))
    @SuppressWarnings({"rawtypes", "unchecked"})
    private Identifier pyundlekit$eliteSkin(LivingEntityRenderer renderer, LivingEntityRenderState state) {
        String kind = ((EliteLook) state).pyundlekit$elite();
        return kind != null ? Elites.texture(kind) : renderer.getTextureLocation(state);
    }
}
