package dev.shyunku.pyundlekit.client.mixin;

import dev.shyunku.pyundlekit.client.Pings;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Entities with a ping on them glow (outlined) for the viewers that got the ping. */
@Mixin(Minecraft.class)
public class MinecraftPingGlowMixin {
    @Inject(method = "shouldEntityAppearGlowing", at = @At("HEAD"), cancellable = true)
    private void pyundlekit$pinged(Entity entity, CallbackInfoReturnable<Boolean> cir) {
        if (Pings.outlineColor(entity) != 0) {
            cir.setReturnValue(true);
        }
    }
}
