package dev.shyunku.pyundlekit.client.mixin;

import dev.shyunku.pyundlekit.client.Guns;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Holding the pistol, left click fires (Guns) and never mines blocks or hits entities. */
@Mixin(Minecraft.class)
public class GunAttackMixin {
    @Inject(method = "startAttack", at = @At("HEAD"), cancellable = true)
    private void pyundlekit$noAttack(CallbackInfoReturnable<Boolean> cir) {
        if (Guns.holding()) {
            cir.setReturnValue(false);
        }
    }

    @Inject(method = "continueAttack", at = @At("HEAD"), cancellable = true)
    private void pyundlekit$noMining(boolean down, CallbackInfo ci) {
        if (Guns.holding()) {
            ci.cancel();
        }
    }
}
