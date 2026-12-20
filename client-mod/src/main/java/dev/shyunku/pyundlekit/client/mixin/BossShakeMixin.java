package dev.shyunku.pyundlekit.client.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.shyunku.pyundlekit.client.BossFx;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Boss attacks shake the camera (#36 plan 3): added where the hurt bob moves the view. */
@Mixin(GameRenderer.class)
public class BossShakeMixin {
    @Inject(method = "bobHurt", at = @At("TAIL"))
    private void pyundlekit$bossShake(CameraRenderState camera, PoseStack pose, CallbackInfo ci) {
        BossFx.shake(pose);
    }
}
