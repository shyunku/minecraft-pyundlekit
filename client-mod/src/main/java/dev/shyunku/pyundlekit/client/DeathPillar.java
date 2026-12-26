package dev.shyunku.pyundlekit.client;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.renderpearl.api.pipeline.BlendFunction;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.CompareOp;
import com.mojang.renderpearl.api.pipeline.DepthStencilState;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import dev.shyunku.pyundlekit.client.mixin.RenderPipelinesAccessor;
import dev.shyunku.pyundlekit.client.mixin.RenderTypeInvoker;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BindGroupLayouts;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.Vec3;

/**
 * The pillar of light where I died (#93, mock confirmed 2026-12-26): from the place up to the sky, at the player's height
 * as wide on the screen from far as from near and narrower further up, fainter through the ground. Only its owner is told about the place. Its diamond and words are
 * in {@link SocialHud}.
 */
public final class DeathPillar {
    /**
     * {from, to, colour} across, in quarter pixels of a screen 720 high: the core (6 wide) and its two glows (11.5 and 17
     * wide). They lie side by side, as squares over each other are drawn in a different order from piece to piece.
     */
    private static final int[][] BANDS = {{-34, -23, 0x4DFFD652}, {-23, -12, 0x8AFFD652}, {-12, 12, 0xF5FFFDF4}, {12, 23, 0x8AFFD652}, {23, 34, 0x4DFFD652}};
    private static final double THROUGH_GROUND = 0.34;
    /** The narrowest it gets towards the sky, as a share of its width. */
    private static final double NARROWEST = 0.2;
    private static final int PIECES = 32;
    private static final double TOP = Math.toRadians(89.5);

    private static RenderType through;

    private DeathPillar() {
    }

    public static void register() {
        LevelRenderEvents.COLLECT_SUBMITS.register(DeathPillar::submit);
    }

    private static void submit(LevelRenderContext context) {
        Minecraft client = Minecraft.getInstance();
        if (client.level == null || client.gui.hud.isHidden()) {
            return;
        }
        for (SocialHud.Death death : SocialHud.deaths()) {
            if (SocialHud.seen(death)) {
                draw(context, death);
            }
        }
    }

    private static void draw(LevelRenderContext context, SocialHud.Death death) {
        var camera = context.levelState().cameraRenderState;
        Vec3 cam = camera.pos;
        double dx = death.x() - cam.x;
        double dy = death.y() - cam.y;
        double dz = death.z() - cam.z;
        double across = Math.hypot(dx, dz);
        if (across < 0.05) {
            return;
        }
        double far = Math.max(120, camera.depthFar * 0.85);
        double pixel = 2 / (720 * camera.projectionMatrix.m11());
        // somebody picking the things up should see them
        double close = Math.clamp((across - 1.5) / 4.5, 0.25, 1);
        double[][] line = new double[PIECES + 1][];
        double from = Math.atan2(dy, across);
        for (int i = 0; i <= PIECES; i++) {
            double h = i == 0 ? dy : across * Math.tan(from + (TOP - from) * i / PIECES);
            double distance = Math.hypot(across, h);
            // what is further away than the game draws is pulled closer along the line of sight
            double pull = Math.min(1, far / distance);
            line[i] = new double[] {dx * pull, h * pull, dz * pull, pixel * Math.max(across, distance * NARROWEST) * pull / 4};
        }
        float sideX = (float) (-dz / across);
        float sideZ = (float) (dx / across);
        context.submitNodeCollector().submitCustomGeometry(context.poseStack(), throughType(), (pose, vc) -> bands(pose, vc, line, sideX, sideZ, close * THROUGH_GROUND));
        context.submitNodeCollector().submitCustomGeometry(context.poseStack(), RenderTypes.debugQuads(), (pose, vc) -> bands(pose, vc, line, sideX, sideZ, close));
    }

    private static void bands(PoseStack.Pose pose, VertexConsumer vc, double[][] line, float sideX, float sideZ, double share) {
        for (int[] band : BANDS) {
            int color = (int) Math.round((band[2] >>> 24) * share) << 24 | band[2] & 0xFFFFFF;
            for (int i = 0; i < line.length - 1; i++) {
                corner(pose, vc, line[i], sideX, sideZ, band[0], color);
                corner(pose, vc, line[i], sideX, sideZ, band[1], color);
                corner(pose, vc, line[i + 1], sideX, sideZ, band[1], color);
                corner(pose, vc, line[i + 1], sideX, sideZ, band[0], color);
            }
        }
    }

    private static void corner(PoseStack.Pose pose, VertexConsumer vc, double[] at, float sideX, float sideZ, int width, int color) {
        float w = (float) (at[3] * width);
        vc.addVertex(pose, (float) at[0] + sideX * w, (float) at[1], (float) at[2] + sideZ * w).setColor(color);
    }

    /** Coloured squares that the ground does not hide. */
    private static synchronized RenderType throughType() {
        if (through == null) {
            RenderPipeline pipeline = RenderPipelinesAccessor.pyundlekit$register(RenderPipeline.builder(RenderPipelines.GLOBALS_SNIPPET)
                .withBindGroupLayout(BindGroupLayouts.PROJECTION)
                .withBindGroupLayout(BindGroupLayouts.DYNAMIC_TRANSFORMS)
                .withLocation(Identifier.fromNamespaceAndPath("pyundlekit", "pipeline/through_ground"))
                .withVertexShader("core/position_color")
                .withFragmentShader("core/position_color")
                .withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
                .withDepthStencilState(new DepthStencilState(CompareOp.ALWAYS_PASS, false))
                .withVertexBinding(0, DefaultVertexFormat.POSITION_COLOR)
                .withPrimitiveTopology(PrimitiveTopology.QUADS)
                .withCull(false)
                .build());
            through = RenderTypeInvoker.pyundlekit$create("pyundlekit_through_ground", RenderSetup.builder(pipeline).createRenderSetup());
        }
        return through;
    }
}
