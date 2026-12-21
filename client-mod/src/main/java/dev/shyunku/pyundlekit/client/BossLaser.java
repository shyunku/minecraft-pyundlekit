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
            // owner 2026-12-21 "still faint": the additive ray type washes out in daylight. Now an unlit core that is
            // fully opaque at the start (ordinary alpha blending, so the fade still works), a coloured sleeve and a
            // soft additive glow around it
            float core = Math.max(0.3f, b.width * 0.4f);
            float sleeve = Math.max(0.55f, b.width * 0.8f);
            float glow = Math.max(0.8f, b.width * 1.6f) * flicker;
            prism(context, pose, false, length, glow, alpha(0.6f * fade) | (b.color & 0xFFFFFF));
            prism(context, pose, true, length, sleeve, alpha(0.75f * fade) | (b.color & 0xFFFFFF));
            prism(context, pose, true, length, core, alpha(fade) | 0xFFF6D8);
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

    /** A square column along +Y, both faces of each side: triangles for the ray type, quads for debug quads. */
    private static void prism(LevelRenderContext context, PoseStack pose, boolean quads, float length, float width, int color) {
        float h = width / 2f;
        float[][] corners = {{-h, -h}, {h, -h}, {h, h}, {-h, h}};
        context.submitNodeCollector().submitCustomGeometry(pose, quads ? RenderTypes.debugQuads() : RenderTypes.dragonRays(), (at, vc) -> {
            for (int i = 0; i < 4; i++) {
                float[] a = corners[i];
                float[] c = corners[(i + 1) % 4];
                float[][] face = {{a[0], 0, a[1]}, {c[0], 0, c[1]}, {c[0], length, c[1]}, {a[0], length, a[1]}};
                for (int side = 0; side < 2; side++) {
                    int[] order = side == 0 ? (quads ? new int[] {0, 1, 2, 3} : new int[] {0, 1, 2, 0, 2, 3})
                        : (quads ? new int[] {3, 2, 1, 0} : new int[] {2, 1, 0, 3, 2, 0});
                    for (int k : order) {
                        vc.addVertex(at, face[k][0], face[k][1], face[k][2]).setColor(color);
                    }
                }
            }
        });
    }
}
