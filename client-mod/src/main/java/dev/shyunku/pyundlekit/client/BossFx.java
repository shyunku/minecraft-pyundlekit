package dev.shyunku.pyundlekit.client;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.Vec3;

/**
 * Boss effects drawn by the client mod (#36 plan 3, "bossFx" messages):
 * <ul>
 * <li>area: an attack area on the ground for its focus time. A ring sector (cones, circles, half circles) or the whole
 * arena but some safe cells. A faint fill shows the area; a brighter fill grows from the inside out until it lands,
 * then flashes. Areas that kill are purple; safe cells are green.</li>
 * <li>shake: the camera shakes (big attacks, landings).</li>
 * <li>vignette: everyone's view narrows to a small circle (the Gravekeeper's lantern), ticks 0 ends it.</li>
 * </ul>
 */
public final class BossFx {
    private static final Identifier VIGNETTE_ID = Identifier.fromNamespaceAndPath("pyundlekit", "boss_vignette");

    private record Area(String shape, double x, double y, double z, float yaw, double half, double r0, double r1,
                        double clip, double cx, double cz, List<int[]> cells, long start, long end, boolean kill) {
    }

    private static final List<Area> AREAS = new ArrayList<>();
    private static long shakeUntil;
    private static long shakeStart;
    private static double shakePower;
    private static long vignetteUntil;
    private static long vignetteStart;
    private static final long FLASH = 220;

    private BossFx() {
    }

    public static void register() {
        LevelRenderEvents.COLLECT_SUBMITS.register(BossFx::submit);
        HudElementRegistry.attachElementBefore(VanillaHudElements.CROSSHAIR, VIGNETTE_ID, BossFx::vignette);
    }

    public static void handle(JsonObject m) {
        long now = System.currentTimeMillis();
        String a = m.has("a") ? m.get("a").getAsString() : "";
        switch (a) {
            case "area" -> {
                List<int[]> cells = new ArrayList<>();
                if (m.has("cells")) {
                    for (JsonElement e : m.getAsJsonArray("cells")) {
                        var c = e.getAsJsonArray();
                        cells.add(new int[] {c.get(0).getAsInt(), c.get(1).getAsInt(), c.get(2).getAsInt()});
                    }
                }
                long ticks = m.get("ticks").getAsLong();
                AREAS.add(new Area(m.get("shape").getAsString(), d(m, "x"), d(m, "y"), d(m, "z"), (float) d(m, "yaw"),
                    d(m, "half"), d(m, "r0"), m.has("r1") ? d(m, "r1") : d(m, "r"), m.has("clip") ? d(m, "clip") : d(m, "r"),
                    m.has("cx") ? d(m, "cx") : d(m, "x"), m.has("cz") ? d(m, "cz") : d(m, "z"), cells, now, now + ticks * 50,
                    m.has("kill") && m.get("kill").getAsBoolean()));
            }
            case "laser" -> BossLaser.handle(m);
            case "bleed" -> Bleed.set(m.has("ticks") ? m.get("ticks").getAsInt() : 0);
            case "shake" -> {
                double power = d(m, "power");
                long until = now + m.get("ticks").getAsLong() * 50;
                if (now >= shakeUntil || power >= shakePower) {
                    shakePower = power;
                    shakeStart = now;
                }
                shakeUntil = Math.max(shakeUntil, until);
            }
            case "vignette" -> {
                long ticks = m.get("ticks").getAsLong();
                if (ticks <= 0) {
                    vignetteUntil = 0;
                } else {
                    if (now >= vignetteUntil) {
                        vignetteStart = now;
                    }
                    vignetteUntil = now + ticks * 50;
                }
            }
            default -> {
            }
        }
    }

    private static double d(JsonObject m, String key) {
        return m.has(key) ? m.get(key).getAsDouble() : 0;
    }

    // ---------------------------------------------------------------- for tests

    public static int areaCount() {
        long now = System.currentTimeMillis();
        return (int) AREAS.stream().filter(a -> now <= a.end()).count();
    }

    /** Safe cells of the areas showing now: {x, z, size}. */
    public static List<int[]> safeCells() {
        List<int[]> list = new ArrayList<>();
        long now = System.currentTimeMillis();
        for (Area a : AREAS) {
            if (now <= a.end()) {
                list.addAll(a.cells());
            }
        }
        return list;
    }

    public static boolean vignetteOn() {
        return System.currentTimeMillis() < vignetteUntil;
    }

    public static boolean shaking() {
        return System.currentTimeMillis() < shakeUntil;
    }

    // ---------------------------------------------------------------- shake

    /** Camera shake now (called from the hurt bob, so the level and everything in it moves together). */
    public static void shake(PoseStack pose) {
        long now = System.currentTimeMillis();
        if (now >= shakeUntil) {
            return;
        }
        double left = (shakeUntil - now) / (double) Math.max(1, shakeUntil - shakeStart);
        double p = shakePower * Math.min(1, left * 1.5);
        ThreadLocalRandom r = ThreadLocalRandom.current();
        pose.translate((float) (r.nextGaussian() * 0.035 * p), (float) (r.nextGaussian() * 0.035 * p), 0);
        pose.rotateDegrees(com.mojang.math.Axis.ZP, (float) (r.nextGaussian() * 0.6 * p));
    }

    // ---------------------------------------------------------------- areas on the ground

    private static void submit(LevelRenderContext context) {
        if (AREAS.isEmpty()) {
            return;
        }
        long now = System.currentTimeMillis();
        Vec3 cam = context.levelState().cameraRenderState.pos;
        PoseStack pose = context.poseStack();
        for (Iterator<Area> it = AREAS.iterator(); it.hasNext(); ) {
            Area a = it.next();
            if (now > a.end() + FLASH) {
                it.remove();
                continue;
            }
            float p = (float) Math.min(1, (now - a.start()) / (double) Math.max(1, a.end() - a.start()));
            boolean flash = now >= a.end();
            pose.pushPose();
            pose.translate(a.x() - cam.x, a.y() + 0.03 - cam.y, a.z() - cam.z);
            context.submitNodeCollector().submitCustomGeometry(pose, RenderTypes.debugQuads(), (at, vc) -> {
                if (a.shape().equals("cells")) {
                    cells(at, vc, a, p, flash);
                } else if (a.shape().equals("line")) {
                    line(at, vc, a, p, flash);
                } else {
                    sector(at, vc, a, p, flash);
                }
            });
            pose.popPose();
        }
    }

    private static int argb(int a, int rgb) {
        return (Math.max(0, Math.min(255, a)) << 24) | (rgb & 0xFFFFFF);
    }

    private static int dangerRgb(Area a) {
        // red hurts, purple kills, green is safe (#36, owner 2026-12-21)
        return a.kill() ? 0xA020F0 : 0xFF4020;
    }

    private static void sector(PoseStack.Pose at, VertexConsumer vc, Area a, float p, boolean flash) {
        int rgb = dangerRgb(a);
        double half = Math.min(180, a.half());
        double r0 = a.r0();
        double r1 = a.r1();
        int base = flash ? 200 : 40;
        int fill = flash ? 200 : 95;
        // steps: about one per 4 degrees, more on wide circles
        int steps = Math.max(2, (int) Math.ceil(half * 2 / 4));
        double from = a.yaw() - half;
        for (int i = 0; i < steps; i++) {
            double ya = Math.toRadians(from + half * 2 * i / steps);
            double yb = Math.toRadians(from + half * 2 * (i + 1) / steps);
            ring(at, vc, a, ya, yb, r0, r1, argb(base, rgb));
            if (!flash && p > 0) {
                // fills out to where it really ends (the wall cuts long cones), full right as it hits
                fillRing(at, vc, a, ya, yb, r0, r1, p, argb(fill, rgb));
            }
            // the bright rim where it ends
            ring(at, vc, a, ya, yb, Math.max(r0, r1 - 0.18), r1, argb(200, rgb));
        }
        if (half < 180) {
            edge(at, vc, a, Math.toRadians(from), r0, r1, argb(200, rgb));
            edge(at, vc, a, Math.toRadians(from + half * 2), r0, r1, argb(200, rgb));
        }
    }

    /**
     * A straight strip (the Ember Lord's gaze): from the point along yaw, half = half its width, r0 to r1 long, cut at
     * the arena wall. It fills from the near end, full as it hits.
     */
    private static void line(PoseStack.Pose at, VertexConsumer vc, Area a, float p, boolean flash) {
        int rgb = dangerRgb(a);
        double yaw = Math.toRadians(a.yaw());
        double dx = -Math.sin(yaw);
        double dz = Math.cos(yaw);
        double nx = -dz * a.half();
        double nz = dx * a.half();
        double end = Math.min(a.r1(), wallDistance(a, dx, dz));
        double start = Math.min(a.r0(), end);
        strip(at, vc, dx, dz, nx, nz, start, end, argb(flash ? 200 : 40, rgb));
        if (!flash && p > 0) {
            strip(at, vc, dx, dz, nx, nz, start, start + (end - start) * p, argb(95, rgb));
        }
        double w = 0.09 / Math.max(0.1, a.half());
        strip(at, vc, dx, dz, nx, nz, Math.max(start, end - 0.18), end, argb(200, rgb));
        // the long edges
        quad(at, vc, new double[] {dx * start + nx, dz * start + nz}, new double[] {dx * end + nx, dz * end + nz},
            new double[] {dx * end + nx * (1 - w * 2), dz * end + nz * (1 - w * 2)},
            new double[] {dx * start + nx * (1 - w * 2), dz * start + nz * (1 - w * 2)}, argb(200, rgb));
        quad(at, vc, new double[] {dx * start - nx * (1 - w * 2), dz * start - nz * (1 - w * 2)},
            new double[] {dx * end - nx * (1 - w * 2), dz * end - nz * (1 - w * 2)},
            new double[] {dx * end - nx, dz * end - nz}, new double[] {dx * start - nx, dz * start - nz}, argb(200, rgb));
    }

    private static void strip(PoseStack.Pose at, VertexConsumer vc, double dx, double dz, double nx, double nz,
                              double from, double to, int color) {
        if (to <= from || (color >>> 24) == 0) {
            return;
        }
        quad(at, vc, new double[] {dx * from - nx, dz * from - nz}, new double[] {dx * to - nx, dz * to - nz},
            new double[] {dx * to + nx, dz * to + nz}, new double[] {dx * from + nx, dz * from + nz}, color);
    }

    /** Offsets from the area's own point; r is cut at the arena wall so long cones stop at the edge. */
    private static double[] point(Area a, double yawRad, double r) {
        double dx = -Math.sin(yawRad);
        double dz = Math.cos(yawRad);
        double cap = wallDistance(a, dx, dz);
        double d = Math.min(r, cap);
        return new double[] {dx * d, dz * d};
    }

    /** How far from the area's point along (dx, dz) the arena wall is. */
    private static double wallDistance(Area a, double dx, double dz) {
        double ox = a.x() - a.cx();
        double oz = a.z() - a.cz();
        double b = ox * dx + oz * dz;
        double c = ox * ox + oz * oz - a.clip() * a.clip();
        double disc = b * b - c;
        return disc < 0 ? 0 : -b + Math.sqrt(disc);
    }

    private static void ring(PoseStack.Pose at, VertexConsumer vc, Area a, double ya, double yb, double r0, double r1, int color) {
        double[] p0 = point(a, ya, r0);
        double[] p1 = point(a, ya, r1);
        double[] p2 = point(a, yb, r1);
        double[] p3 = point(a, yb, r0);
        quad(at, vc, p0, p1, p2, p3, color);
    }

    private static void fillRing(PoseStack.Pose at, VertexConsumer vc, Area a, double ya, double yb, double r0, double r1,
                                 float p, int color) {
        double ea = r0 + (Math.min(r1, wallDistance(a, -Math.sin(ya), Math.cos(ya))) - r0) * p;
        double eb = r0 + (Math.min(r1, wallDistance(a, -Math.sin(yb), Math.cos(yb))) - r0) * p;
        double[] p0 = point(a, ya, r0);
        double[] p1 = point(a, ya, Math.max(r0, ea));
        double[] p2 = point(a, yb, Math.max(r0, eb));
        double[] p3 = point(a, yb, r0);
        quad(at, vc, p0, p1, p2, p3, color);
    }

    private static void edge(PoseStack.Pose at, VertexConsumer vc, Area a, double y, double r0, double r1, int color) {
        double w = 0.09;
        double nx = Math.cos(y) * w;
        double nz = Math.sin(y) * w;
        double[] s = point(a, y, r0);
        double[] e = point(a, y, r1);
        quad(at, vc, new double[] {s[0] - nx, s[1] - nz}, new double[] {e[0] - nx, e[1] - nz},
            new double[] {e[0] + nx, e[1] + nz}, new double[] {s[0] + nx, s[1] + nz}, color);
    }

    private static void quad(PoseStack.Pose at, VertexConsumer vc, double[] a, double[] b, double[] c, double[] d, int color) {
        vc.addVertex(at, (float) a[0], 0, (float) a[1]).setColor(color);
        vc.addVertex(at, (float) b[0], 0, (float) b[1]).setColor(color);
        vc.addVertex(at, (float) c[0], 0, (float) c[1]).setColor(color);
        vc.addVertex(at, (float) d[0], 0, (float) d[1]).setColor(color);
    }

    private static void rect(PoseStack.Pose at, VertexConsumer vc, double x0, double z0, double x1, double z1, int color) {
        quad(at, vc, new double[] {x0, z0}, new double[] {x0, z1}, new double[] {x1, z1}, new double[] {x1, z0}, color);
    }

    /** The whole arena but the safe cells; drawn row by row (one block high rows), cells cut out. */
    private static void cells(PoseStack.Pose at, VertexConsumer vc, Area a, float p, boolean flash) {
        int rgb = dangerRgb(a);
        double pulse = 0.5 + 0.5 * Math.sin((System.currentTimeMillis() - a.start()) / 1000.0 * Math.PI * (2 + 4 * p));
        int alpha = flash ? 150 : (int) (40 + 50 * p + 25 * pulse);
        int color = argb(alpha, rgb);
        double r = a.r1();
        int zMin = (int) Math.floor(a.z() - r);
        int zMax = (int) Math.ceil(a.z() + r);
        for (int z = zMin; z < zMax; z++) {
            double mid = z + 0.5 - a.z();
            if (Math.abs(mid) >= r) {
                continue;
            }
            double span = Math.sqrt(r * r - mid * mid);
            double left = a.x() - span;
            double right = a.x() + span;
            List<double[]> cuts = new ArrayList<>();
            for (int[] c : a.cells()) {
                if (z >= c[1] && z < c[1] + c[2]) {
                    cuts.add(new double[] {c[0], c[0] + c[2]});
                }
            }
            cuts.sort((u, v) -> Double.compare(u[0], v[0]));
            double x = left;
            for (double[] cut : cuts) {
                if (cut[0] > x) {
                    rect(at, vc, x - a.x(), z - a.z(), Math.min(cut[0], right) - a.x(), z + 1 - a.z(), color);
                }
                x = Math.max(x, cut[1]);
            }
            if (x < right) {
                rect(at, vc, x - a.x(), z - a.z(), right - a.x(), z + 1 - a.z(), color);
            }
        }
        // the safe cells: green, with a bright rim
        for (int[] c : a.cells()) {
            double x0 = c[0] - a.x();
            double z0 = c[1] - a.z();
            double s = c[2];
            rect(at, vc, x0, z0, x0 + s, z0 + s, argb(70, 0x5FE36A));
            double w = 0.12;
            int rim = argb(220, 0x7EF08A);
            rect(at, vc, x0, z0, x0 + s, z0 + w, rim);
            rect(at, vc, x0, z0 + s - w, x0 + s, z0 + s, rim);
            rect(at, vc, x0, z0, x0 + w, z0 + s, rim);
            rect(at, vc, x0 + s - w, z0, x0 + s, z0 + s, rim);
        }
    }

    // ---------------------------------------------------------------- narrowed view

    private static void vignette(GuiGraphicsExtractor g, DeltaTracker delta) {
        long now = System.currentTimeMillis();
        if (now >= vignetteUntil) {
            return;
        }
        // closes in over 0.4 s, opens over 0.3 s at the end
        double in = Math.min(1, (now - vignetteStart) / 400.0);
        double out = Math.min(1, (vignetteUntil - now) / 300.0);
        double k = Math.min(in, out);
        int w = g.guiWidth();
        int h = g.guiHeight();
        double cx = w / 2.0;
        double cy = h / 2.0;
        double full = Math.hypot(cx, cy) + 4;
        double hole = full + (h * 0.22 - full) * k;
        double soft = Math.max(6, h * 0.10);
        for (int y = 0; y < h; y++) {
            double dy = y + 0.5 - cy;
            // bands from the soft edge outward
            for (int band = 0; band < 6; band++) {
                double r = hole + soft * band / 6.0;
                int alpha = (int) (245 * k * (band + 1) / 6.0);
                double r2 = hole + soft * (band + 1) / 6.0;
                span(g, y, cx, dy, r, band == 5 ? Double.MAX_VALUE : r2, alpha);
            }
        }
    }

    /** Fills a screen row between the circles of radius r (inner) and r2 (outer), both sides. */
    private static void span(GuiGraphicsExtractor g, int y, double cx, double dy, double r, double r2, int alpha) {
        if (alpha <= 0 || (r2 != Double.MAX_VALUE && Math.abs(dy) >= r2)) {
            return;
        }
        int color = alpha << 24;
        double inner = Math.abs(dy) >= r ? 0 : Math.sqrt(r * r - dy * dy);
        double outer = r2 == Double.MAX_VALUE || Math.abs(dy) >= r2 ? Double.MAX_VALUE : Math.sqrt(r2 * r2 - dy * dy);
        int w = g.guiWidth();
        int a0 = (int) Math.round(cx - Math.min(outer, cx + 1));
        int a1 = (int) Math.round(cx - inner);
        int b0 = (int) Math.round(cx + inner);
        int b1 = (int) Math.round(cx + Math.min(outer, w - cx + 1));
        if (Math.abs(dy) >= r && (r2 == Double.MAX_VALUE || Math.abs(dy) < r2)) {
            // the whole row lies outside the inner circle
            g.fill(a0, y, b1, y + 1, color);
            return;
        }
        if (a1 > a0) {
            g.fill(Math.max(0, a0), y, a1, y + 1, color);
        }
        if (b1 > b0) {
            g.fill(b0, y, Math.min(w, b1), y + 1, color);
        }
    }
}
