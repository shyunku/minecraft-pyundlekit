package dev.shyunku.pyundlekit.client;

import com.google.gson.JsonObject;
import com.mojang.blaze3d.vertex.PoseStack;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;

/**
 * Boss lasers (#36, owner 2026-12-21 "레이저 형태로"): a glowing beam from a boss's eye to a point, drawn as a
 * bright core inside a wider glow. The server resends each beam every tick while it lasts ({"t":"bossFx",
 * "a":"laser", from, to, width, color, ticks}); one that is not refreshed fades out.
 */
public final class BossLaser {
    private record Beam(String id, double x1, double y1, double z1, double x2, double y2, double z2, float width,
                        int color, long until, long start, long fadeMillis) {
    }

    private static final List<Beam> BEAMS = new ArrayList<>();

    private BossLaser() {
    }

    public static void register() {
        LevelRenderEvents.COLLECT_SUBMITS.register(BossLaser::submit);
    }

    public static void handle(JsonObject m) {
        String id = m.has("id") ? m.get("id").getAsString() : "";
        long now = System.currentTimeMillis();
        // the same beam keeps the moment it started: full at once, then fading over "fade" ticks (owner 2026-12-21)
        long start = now;
        for (Beam b : BEAMS) {
            if (b.id.equals(id)) {
                start = b.start;
            }
        }
        BEAMS.removeIf(b -> b.id.equals(id));
        long fade = (m.has("fade") ? m.get("fade").getAsInt() : 0) * 50L;
        long until = Math.max(now + Math.max(1, m.get("ticks").getAsInt()) * 50L, start + fade);
        BEAMS.add(new Beam(id, m.get("x1").getAsDouble(), m.get("y1").getAsDouble(), m.get("z1").getAsDouble(),
            m.get("x2").getAsDouble(), m.get("y2").getAsDouble(), m.get("z2").getAsDouble(),
            m.get("width").getAsFloat(), m.get("color").getAsInt(), until, start, fade));
    }

    private static void submit(LevelRenderContext context) {
        if (BEAMS.isEmpty()) {
            return;
        }
        long now = System.currentTimeMillis();
        BEAMS.removeIf(b -> now > b.until + 100 && now > b.start + b.fadeMillis);
        Vec3 cam = context.levelState().cameraRenderState.pos;
        PoseStack pose = context.poseStack();
        for (Beam b : BEAMS) {
            double dx = b.x2 - b.x1;
            double dy = b.y2 - b.y1;
            double dz = b.z2 - b.z1;
            float length = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
            if (length < 0.05f) {
                continue;
            }
            float fade;
            if (b.fadeMillis > 0) {
                // 100% the moment it is drawn, then slowly down to 0
                float p = Math.min(1f, (now - b.start) / (float) b.fadeMillis);
                fade = (float) Math.pow(1f - p, 1.6);
            } else {
                fade = now > b.until ? 1f - (now - b.until) / 100f : 1f;
            }
            if (fade <= 0.01f) {
                continue;
            }
            float flicker = 0.92f + 0.08f * (float) Math.sin(now / 35.0);
            pose.pushPose();
            pose.translate(b.x1 - cam.x, b.y1 - cam.y, b.z1 - cam.z);
            pose.mulPose(new org.joml.Matrix4f().rotation(new Quaternionf().rotationTo(0f, 1f, 0f, (float) (dx / length), (float) (dy / length), (float) (dz / length))));
            pose.mulPose(new org.joml.Matrix4f().rotationY(now / 200f));
            // the wide glow in the boss's colour, then the near-white core
            // the glow is additive: at full it is drawn at full strength, twice for the core, so it reads in daylight
            prism(context, pose, length, b.width * 1.5f * flicker, alpha(0.55f * fade) | (b.color & 0xFFFFFF));
            prism(context, pose, length, b.width * flicker, alpha(fade) | (b.color & 0xFFFFFF));
            prism(context, pose, length, b.width * 0.55f * flicker, alpha(fade) | mix(b.color, 0xFFFFFF, 0.5f));
            prism(context, pose, length, b.width * 0.25f, alpha(fade) | 0xFFFFF0);
            prism(context, pose, length, b.width * 0.25f, alpha(fade) | 0xFFFFF0);
            pose.popPose();
        }
    }

    private static int alpha(float a) {
        return Math.round(Math.max(0f, Math.min(1f, a)) * 255) << 24;
    }

    private static int mix(int a, int b, float t) {
        int r = Math.round(((a >> 16) & 255) * (1 - t) + ((b >> 16) & 255) * t);
        int g = Math.round(((a >> 8) & 255) * (1 - t) + ((b >> 8) & 255) * t);
        int bl = Math.round((a & 255) * (1 - t) + (b & 255) * t);
        return (r << 16) | (g << 8) | bl;
    }

    /** A square column along +Y, width wide and length long, as triangles (the dragon ray type is additive). */
    private static void prism(LevelRenderContext context, PoseStack pose, float length, float width, int color) {
        float h = width / 2f;
        float[][] corners = {{-h, -h}, {h, -h}, {h, h}, {-h, h}};
        context.submitNodeCollector().submitCustomGeometry(pose, RenderTypes.dragonRays(), (at, vc) -> {
            for (int i = 0; i < 4; i++) {
                float[] a = corners[i];
                float[] c = corners[(i + 1) % 4];
                vc.addVertex(at, a[0], 0, a[1]).setColor(color);
                vc.addVertex(at, c[0], 0, c[1]).setColor(color);
                vc.addVertex(at, c[0], length, c[1]).setColor(color);
                vc.addVertex(at, a[0], 0, a[1]).setColor(color);
                vc.addVertex(at, c[0], length, c[1]).setColor(color);
                vc.addVertex(at, a[0], length, a[1]).setColor(color);
                // the back faces too, so it shows from inside and from any side
                vc.addVertex(at, c[0], length, c[1]).setColor(color);
                vc.addVertex(at, c[0], 0, c[1]).setColor(color);
                vc.addVertex(at, a[0], 0, a[1]).setColor(color);
                vc.addVertex(at, a[0], length, a[1]).setColor(color);
                vc.addVertex(at, c[0], length, c[1]).setColor(color);
                vc.addVertex(at, a[0], 0, a[1]).setColor(color);
            }
        });
    }
}
