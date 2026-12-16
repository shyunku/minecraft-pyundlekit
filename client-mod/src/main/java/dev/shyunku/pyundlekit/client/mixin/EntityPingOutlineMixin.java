package dev.shyunku.pyundlekit.client.mixin;

import dev.shyunku.pyundlekit.client.Pings;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** A pinged entity's glowing outline takes the pinger's color instead of the team color. */
@Mixin(EntityRenderer.class)
public class EntityPingOutlineMixin {
    @Redirect(method = "extractRenderState", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Entity;getTeamColor()I"))
    private int pyundlekit$pingColor(Entity entity) {
        int color = Pings.outlineColor(entity);
        return color != 0 ? color : entity.getTeamColor();
    }
}
