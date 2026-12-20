package dev.shyunku.pyundlekit.client;

import com.google.gson.JsonObject;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.world.phys.Vec3;

/**
 * Boss death rays (#36 plan 3): beams of light that grow out of a dying boss for a few seconds, in the boss's
 * colour, like the ender dragon's but smaller. The server sends where, what colour, how big and how long.
 */
public final class BossRays {
    private record Burst(double x, double y, double z, int color, double size, long start, long millis, long seed) {
    }

    private static final List<Burst> BURSTS = new ArrayList<>();
    private static final int MAX_RAYS = 48;

    private BossRays() {
    }

    public static void register() {
        LevelRenderEvents.COLLECT_SUBMITS.register(BossRays::submit);
    }

    public static void handle(JsonObject m) {
        long now = System.currentTimeMillis();
        BURSTS.add(new Burst(m.get("x").getAsDouble(), m.get("y").getAsDouble(), m.get("z").getAsDouble(),
            m.get("color").getAsInt(), m.get("size").getAsDouble(), now, Math.max(1, m.get("ticks").getAsInt()) * 50L,
            now ^ 0x5DEECE66DL));
    }

    private static void submit(LevelRenderContext context) {
        if (BURSTS.isEmpty()) {
            return;
        }
        long now = System.currentTimeMillis();
        BURSTS.removeIf(b -> now - b.start > b.millis + 150);
        Vec3 cam = context.levelState().cameraRenderState.pos;
        PoseStack pose = context.poseStack();
        for (Burst b : BURSTS) {
            float p = Math.min(1f, (now - b.start) / (float) b.millis);
            pose.pushPose();
            pose.translate(b.x - cam.x, b.y - cam.y, b.z - cam.z);
            draw(pose, context, b, p);
            pose.popPose();
        }
    }

    /** p goes 0 to 1: more and longer rays, fading out over the last fifth. */
    private static void draw(PoseStack pose, LevelRenderContext context, Burst b, float p) {
        float fade = p > 0.8f ? (p - 0.8f) / 0.2f : 0f;
        int count = Math.min(MAX_RAYS, (int) ((p + p * p) / 2f * MAX_RAYS) + 1);
        int alpha = (int) (255 * (1f - fade));
        int core = (alpha << 24) | (b.color & 0xFFFFFF);
        int edge = b.color & 0xFFFFFF;
        Random random = new Random(b.seed);
        float size = (float) b.size;
        for (int i = 0; i < count; i++) {
            pose.pushPose();
            pose.rotateDegrees(Axis.XP, random.nextFloat() * 360f);
            pose.rotateDegrees(Axis.YP, random.nextFloat() * 360f);
            pose.rotateDegrees(Axis.ZP, random.nextFloat() * 360f);
            pose.rotateDegrees(Axis.XP, random.nextFloat() * 360f);
            pose.rotateDegrees(Axis.YP, random.nextFloat() * 360f);
            pose.rotateDegrees(Axis.ZP, random.nextFloat() * 360f + p * 90f);
            float length = (random.nextFloat() * 0.8f + 0.3f + p * 0.5f) * size * 1.6f;
            float width = (random.nextFloat() * 0.12f + 0.06f + p * 0.1f) * size;
            float h = width * 0.8660254f;
            float half = width * 0.5f;
            context.submitNodeCollector().submitCustomGeometry(pose, RenderTypes.dragonRays(), (at, vc) -> {
                vc.addVertex(at, 0, 0, 0).setColor(core);
                vc.addVertex(at, -h, length, -half).setColor(edge);
                vc.addVertex(at, h, length, -half).setColor(edge);
                vc.addVertex(at, 0, 0, 0).setColor(core);
                vc.addVertex(at, h, length, -half).setColor(edge);
                vc.addVertex(at, 0, length, width).setColor(edge);
                vc.addVertex(at, 0, 0, 0).setColor(core);
                vc.addVertex(at, 0, length, width).setColor(edge);
                vc.addVertex(at, -h, length, -half).setColor(edge);
            });
            pose.popPose();
        }
    }
}
