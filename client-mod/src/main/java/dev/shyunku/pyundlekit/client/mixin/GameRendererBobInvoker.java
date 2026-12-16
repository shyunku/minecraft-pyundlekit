package dev.shyunku.pyundlekit.client.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/** The view bobbing the level is drawn with, so pings can be projected with the same matrix. */
@Mixin(GameRenderer.class)
public interface GameRendererBobInvoker {
    @Invoker("bobHurt")
    void pyundlekit$bobHurt(CameraRenderState camera, PoseStack pose);

    @Invoker("bobView")
    void pyundlekit$bobView(CameraRenderState camera, PoseStack pose);
}
