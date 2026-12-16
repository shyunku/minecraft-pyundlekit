package dev.shyunku.pyundlekit.client.mixin;

import dev.shyunku.pyundlekit.client.SocialHud;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Name tags above players show the server's display name alone, instead of "[display] account". */
@Mixin(EntityRenderer.class)
public class EntityRendererNameMixin {
    @Inject(method = "getNameTag", at = @At("RETURN"), cancellable = true)
    private void pyundlekit$displayName(Entity entity, CallbackInfoReturnable<Component> cir) {
        if (!(entity instanceof Player) || cir.getReturnValue() == null) {
            return;
        }
        String name = SocialHud.nameOf(entity.getUUID().toString());
        if (name != null) {
            cir.setReturnValue(Component.literal(name));
        }
    }
}
