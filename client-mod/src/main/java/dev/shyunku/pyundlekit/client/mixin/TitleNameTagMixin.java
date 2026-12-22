package dev.shyunku.pyundlekit.client.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.shyunku.pyundlekit.client.SocialHud;
import dev.shyunku.pyundlekit.client.TitleLook;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.network.chat.Component;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** A player's title as one small line right above the name tag, whenever that shows. Sneaking hides it. */
@Mixin(EntityRenderer.class)
public class TitleNameTagMixin {
    /** Size of the title next to the name (owner 2026-12-22). */
    @Unique
    private static final float TITLE_SCALE = 0.62F;

    @Inject(method = "extractNameTags(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/client/renderer/entity/state/EntityRenderState;FDD)V",
        at = @At("TAIL"))
    private void pyundlekit$title(Entity entity, EntityRenderState state, float partialTick, double nameRange, double scoreRange, CallbackInfo ci) {
        // render states are reused, so always set
        ((TitleLook) state).pyundlekit$setTitle(entity instanceof Player && state.nameTag != null && !entity.isDiscrete()
            ? SocialHud.titleOf(entity.getUUID().toString()) : null);
    }

    @Inject(method = "submitNameDisplay(Lnet/minecraft/client/renderer/entity/state/EntityRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;"
        + "Lnet/minecraft/client/renderer/SubmitNodeCollector;Lnet/minecraft/client/renderer/state/level/CameraRenderState;I)V", at = @At("TAIL"))
    private void pyundlekit$drawTitle(EntityRenderState state, PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera, int offset,
                                      CallbackInfo ci) {
        Component title = ((TitleLook) state).pyundlekit$title();
        Vec3 at = state.nameTagAttachment;
        if (title == null || at == null || state.nameTag == null) {
            return;
        }
        pose.pushPose();
        if (state.scoreText != null) {
            pose.translate(0F, 9F * 1.15F * 0.025F, 0F); // the name moved up over the score line
        }
        // shrink around the point the game hangs name tags on; a line covers its y - 1 .. y + 9, so end it on the name's box
        int line = Mth.floor((offset - 1) / TITLE_SCALE) - 9;
        float gap = offset - 1 - (line + 9) * TITLE_SCALE;
        pose.translate(at.x, at.y + 0.5 - gap * 0.025, at.z);
        pose.scale(TITLE_SCALE, TITLE_SCALE, TITLE_SCALE);
        pose.translate(-at.x, -at.y - 0.5, -at.z);
        // always at full light: the colours are what tells titles apart
        collector.submitNameTag(pose, at, line, title, true, LightCoordsUtil.FULL_BRIGHT, camera);
        pose.popPose();
    }
}
