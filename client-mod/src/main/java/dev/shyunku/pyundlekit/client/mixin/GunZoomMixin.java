package dev.shyunku.pyundlekit.client.mixin;

import dev.shyunku.pyundlekit.client.GunHud;
import net.minecraft.client.player.AbstractClientPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Aiming the pistol zooms in a little (config zoomPercent), settling over the same time as the spread. */
@Mixin(AbstractClientPlayer.class)
public class GunZoomMixin {
    @Inject(method = "getFieldOfViewModifier", at = @At("RETURN"), cancellable = true)
    private void pyundlekit$aimZoom(boolean firstPerson, float partialTick, CallbackInfoReturnable<Float> cir) {
        if ((Object) this == net.minecraft.client.Minecraft.getInstance().player) {
            float zoom = GunHud.zoomFactor(partialTick);
            if (zoom < 1f) {
                cir.setReturnValue(cir.getReturnValueF() * zoom);
            }
        }
    }
}
