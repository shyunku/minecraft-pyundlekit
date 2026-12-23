package dev.shyunku.pyundlekit.client;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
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
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BindGroupLayouts;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.attribute.EnvironmentAttributes;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * Meteors (#39.6, mock confirmed 2026-12-22): a round rock, a little longer in the direction it flies, with a tail of
 * fire squares; and a column of smoke over a fresh crater that thins out until it is gone. Both are drawn here because
 * the server only shows entities and blocks a short way around the player: a meteor is seen from anywhere in the
 * overworld (like a shooting star when far) and the smoke from about 500 blocks. Things further away than the world is
 * drawn are drawn closer and smaller, at the same place on the screen.
 */
public final class EventMeteor {
    private static final Identifier ROCK = Identifier.fromNamespaceAndPath("pyundlekit", "textures/block/meteor_hot.png");
    /** How far from the landing place the fall starts. */
    private static final double START = 780;
    /** It fades in over the first two seconds instead of popping up in the sky. */
    private static final double FADE_TICKS = 40;
    /** About this many squares of the tail lie over each other. */
    private static final double TAIL_LAYERS = 8;
    private static final float RADIUS = 3.5f;
    private static final float STRETCH = 1.3f;
    private static final int TAIL_TICKS = 36;
    private static final int TAIL_PER_TICK = 4;
    private static final int[] FIRE = {0xFFC24A, 0xFF8A1E, 0xE8521A, 0x8A2F1C, 0x4A3A38};
    private static final int[] FIRE_FROM = {0, 5, 11, 17, 23};
    private static final int BURST_TICKS = 40;
    private static final int PUFF_TICKS = 300;
    private static final float PUFF_EVERY = 4.6f;
    private static final double RISE = 125;
    private static final double PUFF_SIZE = 0.72;
    private static final double SOUND_PER_TICK = 17;
    /** Closer than this the sounds are sharp, further away dull. */
    private static final double NEAR = 300;

    private record Fall(double x, double y, double z, double dx, double dy, double dz, long start, int ticks, int seed) {
        /** Where it is after t ticks. */
        Vec3 at(double t) {
            double p = 1 - t / ticks;
            return new Vec3(x + dx * p, y + dy * p, z + dz * p);
        }
    }

    private record Burst(double x, double y, double z, long start, int seed) {
    }

    private record Smoke(long id, double x, double y, double z, long age, long received) {
    }

    private record Quad(Vec3 at, float half, int color) {
    }

    private static Fall fall;
    private static Burst burst;
    private static List<Smoke> smokes = List.of();
    private static long smokeFull = 12000;
    private static long smokeTotal = 24000;
    private static double smokeRange = 500;
    private static RenderType rock;
    /** The impact is heard later the further away it is. */
    private static int hitIn = -1;
    private static Vec3 hitAt;

    private EventMeteor() {
    }

    public static void register() {
        LevelRenderEvents.COLLECT_SUBMITS.register(EventMeteor::submit);
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (hitIn >= 0 && hitIn-- == 0 && client.player != null) {
                hitSound(client);
            }
        });
    }

    static void clear() {
        fall = null;
        burst = null;
        smokes = List.of();
        hitIn = -1;
    }

    /** For tests: {falling 0/1, smoking craters}. */
    public static int[] showing() {
        return new int[] {fall == null ? 0 : 1, smokes.size()};
    }

    static void handle(JsonObject m) {
        Minecraft client = Minecraft.getInstance();
        switch (m.get("a").getAsString()) {
            case "blood" -> EventSky.handle(m);
            case "fall" -> {
                double angle = m.get("angle").getAsDouble();
                double slope = Math.toRadians(m.get("slope").getAsDouble());
                double side = Math.cos(slope) * START;
                fall = new Fall(m.get("x").getAsDouble(), m.get("y").getAsDouble(), m.get("z").getAsDouble(), Math.cos(angle) * side, Math.sin(slope) * START,
                    Math.sin(angle) * side, System.currentTimeMillis(), m.get("ticks").getAsInt(), m.get("seed").getAsInt());
                Vec3 ear = client.gameRenderer.mainCamera().position();
                client.getSoundManager().playDelayed(new FallSound(fall, ear), soundTicks(fall.at(0).distanceTo(ear)));
            }
            case "hit" -> {
                hitAt = new Vec3(m.get("x").getAsDouble(), m.get("y").getAsDouble(), m.get("z").getAsDouble());
                burst = new Burst(hitAt.x, hitAt.y, hitAt.z, System.currentTimeMillis(), fall == null ? 1 : fall.seed);
                fall = null;
                double d = client.gameRenderer.mainCamera().position().distanceTo(hitAt);
                hitIn = soundTicks(d);
                if (d < 400) {
                    JsonObject shake = new JsonObject();
                    shake.addProperty("a", "shake");
                    shake.addProperty("power", d < 40 ? 1.6 : 1.6 * Math.pow(1 - (d - 40) / 360, 2));
                    shake.addProperty("ticks", 30);
                    BossFx.handle(shake);
                }
            }
            case "smoke" -> {
                smokeFull = m.get("full").getAsLong();
                smokeTotal = m.get("total").getAsLong();
                smokeRange = m.get("range").getAsDouble();
                long now = System.currentTimeMillis();
                List<Smoke> next = new ArrayList<>();
                for (JsonElement e : m.getAsJsonArray("list")) {
                    JsonArray s = e.getAsJsonArray();
                    next.add(new Smoke(s.get(0).getAsLong(), s.get(1).getAsInt() + 0.5, s.get(2).getAsInt(), s.get(3).getAsInt() + 0.5, s.get(4).getAsLong(), now));
                }
                smokes = next;
            }
            default -> {
            }
        }
    }

    // ---------------------------------------------------------------- drawing

    private static void submit(LevelRenderContext context) {
        Minecraft client = Minecraft.getInstance();
        if (fall == null && burst == null && smokes.isEmpty() || client.level == null || client.level.dimension() != Level.OVERWORLD) {
            return;
        }
        var camera = context.levelState().cameraRenderState;
        long now = System.currentTimeMillis();
        double far = Math.max(120, camera.depthFar * 0.85);
        if (fall != null) {
            double t = (now - fall.start) / 50.0;
            if (t > fall.ticks + 60) {
                fall = null; // the landing never came (left the area, server trouble)
            } else {
                drawFall(context, camera.pos, camera.orientation, Math.min(t, fall.ticks), far);
            }
        }
        if (burst != null) {
            double t = (now - burst.start) / 50.0;
            if (t > BURST_TICKS) {
                burst = null;
            } else {
                drawBurst(context, camera.pos, camera.orientation, t, far);
            }
        }
        if (!smokes.isEmpty()) {
            float light = client.gameRenderer.mainCamera().attributeProbe().getValue(EnvironmentAttributes.SKY_LIGHT_FACTOR, 1f);
            for (Smoke s : smokes) {
                drawSmoke(context, camera.pos, camera.orientation, s, s.age + (now - s.received) / 50.0, far, light);
            }
        }
    }

    /** Far away it is drawn bigger than it is, or it would be a dot. */
    private static float boost(double distance) {
        return (float) Math.clamp(distance / 450, 1, 2.6);
    }

    /** How much of it shows t ticks into the fall: 0 to 1, slow at both ends. */
    private static double shown(double t) {
        double p = Math.clamp(t / FADE_TICKS, 0, 1);
        return p * p * (3 - 2 * p);
    }

    private static void drawFall(LevelRenderContext context, Vec3 cam, Quaternionf facing, double t, double far) {
        Vec3 at = fall.at(t);
        double distance = at.distanceTo(cam);
        float big = boost(distance);
        Vector3f back = new Vector3f((float) fall.dx, (float) fall.dy, (float) fall.dz).normalize();

        // the tail: squares left behind, bright at the rock and dark smoke at the end
        List<Quad> quads = new ArrayList<>();
        int last = (int) Math.floor(t * TAIL_PER_TICK);
        for (int i = Math.max(0, last - TAIL_TICKS * TAIL_PER_TICK); i <= last; i++) {
            double born = i / (double) TAIL_PER_TICK;
            double age = t - born;
            if (age < 0 || age > TAIL_TICKS) {
                continue;
            }
            Vec3 p = fall.at(born).add(back.x * RADIUS * big, back.y * RADIUS * big, back.z * RADIUS * big)
                .add((hash(fall.seed, i, 0) - 0.5) * 5 * big, (hash(fall.seed, i, 1) - 0.5) * 5 * big, (hash(fall.seed, i, 2) - 0.5) * 5 * big);
            float size = (float) (9.5 + hash(fall.seed, i, 3) * 1.5 - 7.2 * age / TAIL_TICKS) * big;
            // squares over each other add up, so each one is fainter than the whole tail should be
            quads.add(new Quad(p, size / 2, faded(fire(age), 1 - Math.pow(1 - shown(born), 1 / TAIL_LAYERS))));
        }
        double f = Math.min(1, far / Math.max(distance, at.add(new Vec3(back).scale(60)).distanceTo(cam)));
        squares(context, cam, facing, quads, f);

        PoseStack pose = context.poseStack();
        pose.pushPose();
        pose.translate((at.x - cam.x) * f, (at.y - cam.y) * f, (at.z - cam.z) * f);
        float s = (float) (f * big);
        pose.mulPose(new Matrix4f().rotation(new Quaternionf().rotationTo(new Vector3f(0, 1, 0), back)).rotateY((float) (t * 0.12)).scale(s, s * STRETCH, s));
        context.submitNodeCollector().submitCustomGeometry(pose, rockType(), (entry, vc) -> ball(entry, vc, shown(t)));
        pose.popPose();
    }

    private static int faded(int color, double share) {
        return (int) Math.round((color >>> 24) * share) << 24 | color & 0xFFFFFF;
    }

    private static int fire(double age) {
        int i = FIRE.length - 1;
        while (i > 0 && age < FIRE_FROM[i]) {
            i--;
        }
        int alpha = age < FIRE_FROM[FIRE.length - 1] ? 255 : (int) (150 * (1 - (age - 23) / (TAIL_TICKS - 23)));
        return Math.clamp(alpha, 0, 255) << 24 | FIRE[i];
    }

    /** Fire and dirt thrown up where it lands. */
    private static void drawBurst(LevelRenderContext context, Vec3 cam, Quaternionf facing, double t, double far) {
        List<Quad> quads = new ArrayList<>();
        Vec3 from = new Vec3(burst.x, burst.y + 1, burst.z);
        float big = boost(from.distanceTo(cam));
        for (int i = 0; i < 60; i++) {
            double a = hash(burst.seed, i, 4) * Math.PI * 2;
            double out = (0.15 + hash(burst.seed, i, 5) * 0.75) * big;
            double up = (0.5 + hash(burst.seed, i, 6) * 1.1) * big;
            Vec3 p = from.add(Math.cos(a) * out * t, up * t - 0.028 * big * t * t, Math.sin(a) * out * t);
            double age = t * (0.7 + hash(burst.seed, i, 7) * 0.6);
            if (age < TAIL_TICKS && p.y > burst.y - 1) {
                quads.add(new Quad(p, (float) (2.6 - 1.9 * age / TAIL_TICKS) * big, fire(age)));
            }
        }
        squares(context, cam, facing, quads, Math.min(1, far / Math.max(1, from.distanceTo(cam))));
    }

    /** How strong a crater smokes at this age; the same rule as the server's. */
    private static double strength(double age) {
        return age < 0 || age >= smokeTotal ? 0 : age <= smokeFull ? 1 : (smokeTotal - age) / Math.max(1, smokeTotal - smokeFull);
    }

    /** Squares rising 125 blocks and drifting off with the wind. As it weakens, fewer, smaller and fainter ones come. */
    private static void drawSmoke(LevelRenderContext context, Vec3 cam, Quaternionf facing, Smoke s, double age, double far, float light) {
        double distance = Math.hypot(s.x - cam.x, s.z - cam.z);
        double seen = Math.clamp((smokeRange - distance) / 60, 0, 1);
        if (seen <= 0) {
            return;
        }
        int id = Long.hashCode(s.id);
        List<Quad> quads = new ArrayList<>();
        int last = (int) Math.floor(age / PUFF_EVERY);
        for (int i = Math.max(0, last - (int) (PUFF_TICKS / PUFF_EVERY) - 1); i <= last; i++) {
            double born = i * PUFF_EVERY;
            double p = (age - born) / PUFF_TICKS;
            double strong = strength(born);
            if (p < 0 || p >= 1 || hash(id, i, 0) > 0.15 + strong * 0.85) {
                continue;
            }
            Vec3 at = new Vec3(s.x + (hash(id, i, 1) - 0.5) * 4 + p * (4 + 6 * hash(id, i, 2)), s.y + 2 + RISE * p, s.z + (hash(id, i, 3) - 0.5) * 4 + p * (27 + 5 * hash(id, i, 4)));
            float size = (float) (PUFF_SIZE * (3.4 + 9 * p + 1.6 * hash(id, i, 5)) * (0.55 + 0.45 * strong));
            double close = Math.clamp((at.distanceTo(cam) - 5) / 8, 0, 1); // not in the face of whoever stands in the crater
            double alpha = (225 - 85 * p) * Math.min(1, (1 - p) * 6) * Math.min(1, p * 25) * Math.min(1, strong * 1.6) * seen * close;
            int grey = (int) ((0x84 + 0x20 * hash(id, i, 6)) * Math.clamp(0.25 + light * 0.75, 0, 1));
            quads.add(new Quad(at, size / 2, Math.clamp((int) alpha, 0, 255) << 24 | grey << 16 | grey << 8 | Math.min(255, grey + 6)));
        }
        double top = new Vec3(s.x, s.y + RISE, s.z + 30).distanceTo(cam);
        squares(context, cam, facing, quads, Math.min(1, far / Math.max(distance, top)));
    }

    /** Squares facing the camera, the furthest first; f pulls everything towards the camera without moving it on the screen. */
    private static void squares(LevelRenderContext context, Vec3 cam, Quaternionf facing, List<Quad> quads, double f) {
        if (quads.isEmpty()) {
            return;
        }
        quads.sort(Comparator.comparingDouble((Quad q) -> -q.at.distanceToSqr(cam)));
        Vector3f right = new Vector3f(1, 0, 0).rotate(facing);
        Vector3f up = new Vector3f(0, 1, 0).rotate(facing);
        context.submitNodeCollector().submitCustomGeometry(context.poseStack(), RenderTypes.debugQuads(), (pose, vc) -> {
            for (Quad q : quads) {
                float x = (float) ((q.at.x - cam.x) * f);
                float y = (float) ((q.at.y - cam.y) * f);
                float z = (float) ((q.at.z - cam.z) * f);
                float h = (float) (q.half * f);
                corner(vc, pose, x, y, z, right, up, -h, -h, q.color);
                corner(vc, pose, x, y, z, right, up, h, -h, q.color);
                corner(vc, pose, x, y, z, right, up, h, h, q.color);
                corner(vc, pose, x, y, z, right, up, -h, h, q.color);
            }
        });
    }

    private static void corner(VertexConsumer vc, PoseStack.Pose pose, float x, float y, float z, Vector3f right, Vector3f up, float a, float b, int color) {
        vc.addVertex(pose, x + right.x * a + up.x * b, y + right.y * a + up.y * b, z + right.z * a + up.z * b).setColor(color);
    }

    // ---------------------------------------------------------------- the rock

    private static synchronized RenderType rockType() {
        if (rock == null) {
            // no fog: it is seen beyond the drawn world
            RenderPipeline pipeline = RenderPipelinesAccessor.pyundlekit$register(RenderPipeline.builder(RenderPipelines.GLOBALS_SNIPPET)
                .withBindGroupLayout(BindGroupLayouts.PROJECTION)
                .withBindGroupLayout(BindGroupLayouts.DYNAMIC_TRANSFORMS)
                .withLocation(Identifier.fromNamespaceAndPath("pyundlekit", "pipeline/meteor"))
                .withVertexShader("core/position_tex_color")
                .withFragmentShader("core/position_tex_color")
                .withBindGroupLayout(BindGroupLayouts.SAMPLER0)
                .withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
                .withDepthStencilState(new DepthStencilState(CompareOp.GREATER_THAN_OR_EQUAL, true))
                .withVertexBinding(0, DefaultVertexFormat.POSITION_TEX_COLOR)
                .withPrimitiveTopology(PrimitiveTopology.QUADS)
                .withCull(false)
                .build());
            rock = RenderTypeInvoker.pyundlekit$create("pyundlekit_meteor", RenderSetup.builder(pipeline).withTexture("Sampler0", ROCK).createRenderSetup());
        }
        return rock;
    }

    private static boolean solid(int x, int y, int z) {
        return x * x + y * y + z * z <= (RADIUS - 0.1f) * (RADIUS - 0.1f);
    }

    /** A ball of whole blocks. y points away from where it flies, so its low side glows. */
    private static void ball(PoseStack.Pose pose, VertexConsumer vc, double share) {
        int r = (int) RADIUS;
        for (int x = -r; x <= r; x++) {
            for (int y = -r; y <= r; y++) {
                for (int z = -r; z <= r; z++) {
                    if (!solid(x, y, z)) {
                        continue;
                    }
                    float hot = Math.clamp(0.55f - y / (2f * RADIUS), 0f, 1f);
                    if (!solid(x, y - 1, z)) {
                        face(pose, vc, x, y, z, 0, -1, 0, faded(tint(hot, 1f), share));
                    }
                    if (!solid(x, y + 1, z)) {
                        face(pose, vc, x, y, z, 0, 1, 0, faded(tint(hot, 0.6f), share));
                    }
                    if (!solid(x - 1, y, z)) {
                        face(pose, vc, x, y, z, -1, 0, 0, faded(tint(hot, 0.75f), share));
                    }
                    if (!solid(x + 1, y, z)) {
                        face(pose, vc, x, y, z, 1, 0, 0, faded(tint(hot, 0.75f), share));
                    }
                    if (!solid(x, y, z - 1)) {
                        face(pose, vc, x, y, z, 0, 0, -1, faded(tint(hot, 0.87f), share));
                    }
                    if (!solid(x, y, z + 1)) {
                        face(pose, vc, x, y, z, 0, 0, 1, faded(tint(hot, 0.87f), share));
                    }
                }
            }
        }
    }

    private static int tint(float hot, float shade) {
        float light = shade * (0.55f + 0.45f * hot);
        int r = (int) (255 * light);
        int g = (int) ((200 + 55 * hot) * light);
        return 0xFF000000 | r << 16 | g << 8 | g;
    }

    private static void face(PoseStack.Pose pose, VertexConsumer vc, int x, int y, int z, int nx, int ny, int nz, int color) {
        // two directions along the face
        float ux = ny != 0 || nz != 0 ? 0.5f : 0;
        float uz = nx != 0 ? 0.5f : 0;
        float vy = ny == 0 ? 0.5f : 0;
        float vz = ny != 0 ? 0.5f : 0;
        float cx = x + nx * 0.5f;
        float cy = y + ny * 0.5f;
        float cz = z + nz * 0.5f;
        vc.addVertex(pose, cx - ux, cy - vy, cz - uz - vz).setUv(0, 1).setColor(color);
        vc.addVertex(pose, cx + ux, cy - vy, cz + uz - vz).setUv(1, 1).setColor(color);
        vc.addVertex(pose, cx + ux, cy + vy, cz + uz + vz).setUv(1, 0).setColor(color);
        vc.addVertex(pose, cx - ux, cy + vy, cz - uz + vz).setUv(0, 0).setColor(color);
    }

    /** A number from 0 to 1 that is always the same for the same square. */
    private static double hash(int seed, int i, int salt) {
        long h = seed * 0x9E3779B97F4A7C15L ^ i * 0xC2B2AE3D27D4EB4FL ^ (salt + 1) * 0x165667B19E3779F9L;
        h = (h ^ h >>> 32) * 0xD6E8FEB86659FD93L;
        h = (h ^ h >>> 32) * 0xD6E8FEB86659FD93L;
        return ((h ^ h >>> 32) & 0xFFFFFF) / (double) 0x1000000;
    }

    // ---------------------------------------------------------------- sound

    private static SoundEvent sound(String name) {
        return SoundEvent.createVariableRangeEvent(Identifier.fromNamespaceAndPath("pyundlekit", "event." + name));
    }

    /** Sound is slower than light (owner 2026-12-22): seen first, heard later, 340 blocks a second. */
    private static int soundTicks(double distance) {
        return (int) Math.round(distance / SOUND_PER_TICK);
    }

    /** Quieter the further away it comes down; half at 900 blocks, and never quite gone. */
    private static float loudness(double distance) {
        return (float) Math.max(0.2, 1 / (1 + Math.pow(distance / 900, 1.5)));
    }

    /** Near the listener, on the side the thing is: far things are heard, from the right direction. */
    private static Vec3 heardAt(Vec3 ear, Vec3 thing) {
        Vec3 way = thing.subtract(ear);
        double d = way.length();
        return d < 12 ? thing : ear.add(way.scale(12 / d));
    }

    private static void hitSound(Minecraft client) {
        Vec3 ear = client.gameRenderer.mainCamera().position();
        double d = ear.distanceTo(hitAt);
        Vec3 at = heardAt(ear, hitAt);
        client.getSoundManager().play(new net.minecraft.client.resources.sounds.SimpleSoundInstance(sound(d < NEAR ? "meteor_hit" : "meteor_hit_far").location(),
            SoundSource.AMBIENT, loudness(d), 1, SoundInstance.createUnseededRandom(), false, 0, SoundInstance.Attenuation.NONE, at.x, at.y, at.z, false));
    }

    /**
     * The howl of the falling rock. The recording itself swells and dies away over ten seconds; here it starts when the
     * first sound gets to the listener, is stretched to end when the impact is heard, and comes from where the rock was
     * when it made the sound, a little behind where it is seen.
     */
    private static final class FallSound extends AbstractTickableSoundInstance {
        private static final double SECONDS = 10;
        private final Fall mine;

        FallSound(Fall fall, Vec3 ear) {
            super(sound(ear.distanceTo(new Vec3(fall.x, fall.y, fall.z)) < NEAR ? "meteor_fall" : "meteor_fall_far"), SoundSource.AMBIENT, SoundInstance.createUnseededRandom());
            mine = fall;
            attenuation = SoundInstance.Attenuation.NONE;
            int first = soundTicks(fall.at(0).distanceTo(ear));
            int last = fall.ticks + soundTicks(fall.at(fall.ticks).distanceTo(ear));
            pitch = (float) Math.clamp(SECONDS * 20 / Math.max(1, last - first), 0.8, 1.4);
            tick();
        }

        @Override
        public void tick() {
            Minecraft client = Minecraft.getInstance();
            if (client.level == null || client.level.dimension() != Level.OVERWORLD) {
                stop();
                return;
            }
            Vec3 ear = client.gameRenderer.mainCamera().position();
            double now = (System.currentTimeMillis() - mine.start) / 50.0;
            double made = now;
            for (int i = 0; i < 6; i++) {
                made = Math.clamp(now - mine.at(made).distanceTo(ear) / SOUND_PER_TICK, 0, mine.ticks);
            }
            Vec3 at = heardAt(ear, mine.at(made));
            x = at.x;
            y = at.y;
            z = at.z;
            volume = loudness(ear.distanceTo(new Vec3(mine.x, mine.y, mine.z)));
        }
    }
}
