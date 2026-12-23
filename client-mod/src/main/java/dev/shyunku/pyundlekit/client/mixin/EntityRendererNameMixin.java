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

/**
 * Name tags above players show the server's display name alone, instead of "[display] account". Also
 * tells the friend markers which players have a vanilla name tag this frame, and leaves the tag out for a friend
 * behind blocks, who gets the far marker instead.
 */
@Mixin(EntityRenderer.class)
public class EntityRendererNameMixin {
    @Inject(method = "getNameTag", at = @At("RETURN"), cancellable = true)
    private void pyundlekit$displayName(Entity entity, CallbackInfoReturnable<Component> cir) {
        if (!(entity instanceof Player) || cir.getReturnValue() == null) {
            return;
        }
        if (SocialHud.markedBehindBlocks(entity)) {
            cir.setReturnValue(null);
            return;
        }
        // only called when vanilla shows the tag this frame: the friend marker steps aside for it
        SocialHud.noteNameTag(entity.getUUID().toString());
        String name = SocialHud.nameOf(entity.getUUID().toString());
        if (name != null) {
            int party = dev.shyunku.pyundlekit.client.PartyHud.headColor(entity.getUUID().toString());
            cir.setReturnValue(party < 0 ? Component.literal(name) : Component.literal(name).withColor(party));
        }
    }
}
