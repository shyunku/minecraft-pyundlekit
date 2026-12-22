package dev.shyunku.pyundlekit.client.mixin;

import dev.shyunku.pyundlekit.client.EventSky;
import net.minecraft.client.renderer.SkyRenderer;
import org.joml.Vector4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.ModifyConstant;

/** Blood moon (#39.4): the moon's size and colour. */
@Mixin(SkyRenderer.class)
public abstract class EventMoonMixin {
    @ModifyConstant(method = "renderMoon", constant = @Constant(floatValue = 20.0F))
    private float pyundlekit$moonSize(float size) {
        return EventSky.moonSize(size);
    }

    @ModifyArg(method = "renderMoon", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/client/renderer/DynamicGpuData;writeTransform(Lorg/joml/Matrix4f;Lorg/joml/Vector4f;)Lcom/mojang/renderpearl/api/buffers/GpuBufferSlice;"), index = 1)
    private Vector4f pyundlekit$moonColor(Vector4f color) {
        return EventSky.moonColor(color);
    }
}
