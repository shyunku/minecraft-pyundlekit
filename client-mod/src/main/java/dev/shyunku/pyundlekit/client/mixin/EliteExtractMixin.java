package dev.shyunku.pyundlekit.client.mixin;

import dev.shyunku.pyundlekit.client.EliteLook;
import dev.shyunku.pyundlekit.client.Elites;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Marks the render state of an elite mob with its kind (render states are reused, so always set). */
@Mixin(EntityRenderer.class)
public class EliteExtractMixin {
    @Inject(method = "extractRenderState", at = @At("TAIL"))
    private void pyundlekit$elite(Entity entity, EntityRenderState state, float partialTick, CallbackInfo ci) {
        ((EliteLook) state).pyundlekit$setElite(Elites.kindOf(entity.getId()));
    }
}
