package dev.shyunku.pyundlekit.client;

import com.google.gson.JsonObject;
import java.util.ArrayDeque;
import java.util.LinkedHashMap;
import java.util.Map;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector4f;

/**
 * #33 location pings. Alt + left click (or the mouse wheel, in settings) marks the block under the
 * crosshair up to 128 blocks away; the server passes it on to my friends in the same world. A ping is
 * a pin pointing at the spot from the side of the face that was hit, a ring lying on that face and the
 * pinger's name, in the pinger's friend color, for eight seconds. One ping per person: a new one replaces
 * the old. Seen through blocks, but fainter. A ping on an entity (mob, animal, item, boat, player) follows
 * it: the entity glows in the pinger's color and the pin stands over it; a viewer that doesn't have the
 * entity loaded sees a location ping where the server last saw it.
 */
public final class Pings {
    private static final Identifier ID = Identifier.fromNamespaceAndPath("pyundlekit", "pings");
    public static final double RANGE = 128;
    public static final long LIFE_MILLIS = 8000;
    private static final long FADE_IN_MILLIS = 150;
    private static final long FADE_OUT_MILLIS = 1000;
    /** How far from the face the pin's tip sits, in blocks. */
    private static final double PIN_OUT = 1.2;
    private static final double OCCLUDED_ALPHA = 0.45;
    private static final long SIGHT_CHECK_MILLIS = 200;
    private static final FontDescription NAME = new FontDescription.Resource(Identifier.fromNamespaceAndPath("pyundlekit", "strip_name"));

    /** One ping on screen. The normal is one of the six axes. {@code entity} is the pinged entity's UUID, or null. */
    public record Ping(String uuid, String name, int color, Vec3 at, Vec3 normal, long start, ClientLevel level, java.util.UUID entity) {
    }

    private static final Map<String, Ping> pings = new LinkedHashMap<>();
    private static final Map<String, boolean[]> sight = new java.util.HashMap<>();
    private static final Map<String, Long> sightAt = new java.util.HashMap<>();
    /** My own recent pings, the same limit the server keeps, so I never see a ping my friends don't. */
    private static final ArrayDeque<Long> myTimes = new ArrayDeque<>();
    /** Only a guard against double clicks. */
    public static final long GAP_MILLIS = 100;
    public static final int WINDOW_MAX = 8;
    public static final long WINDOW_MILLIS = 30_000;
    private static final long LIMIT_NOTICE_MILLIS = 2000;
    private static long lastLimitNotice;
    /** The seconds the last limit notice gave (tests). */
    public static volatile long lastLimitSeconds;
    /** The last drawn name label's background {x, y, w, h} in GUI units (tests). */
    public static volatile double[] lastLabelBox;
    /** Time the last frame spent drawing pings, in nanoseconds (tests). */
    public static volatile long lastDrawNanos;

    private Pings() {
    }

    public static void register() {
        HudElementRegistry.attachElementAfter(VanillaHudElements.CROSSHAIR, ID, Pings::extract);
    }

    public static void clear() {
        pings.clear();
        myTimes.clear();
        lastLimitNotice = 0;
        sight.clear();
        sightAt.clear();
    }

    /** Pings on screen now (tests). */
    public static Map<String, Ping> active() {
        prune(System.currentTimeMillis());
        return Map.copyOf(pings);
    }

    private static final org.slf4j.Logger LOG = org.slf4j.LoggerFactory.getLogger("pyundlekit/ping");

    /**
     * Whether this mouse button press is the ping input under the current setting. Button numbers are the
     * game's (SDL: left 1, middle 2), not GLFW's. Alt counts from the event's modifiers or, as a fallback,
     * either Alt key held down.
     */
    public static boolean isPingButton(int button, boolean altMod) {
        if ("wheel".equals(ClientSettings.get().pingKey)) {
            return button == com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_MIDDLE;
        }
        return button == com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_LEFT && (altMod || altHeld());
    }

    private static boolean altHeld() {
        return com.mojang.blaze3d.platform.InputConstants.isKeyDown(com.mojang.blaze3d.platform.InputConstants.KEY_LALT)
            || com.mojang.blaze3d.platform.InputConstants.isKeyDown(com.mojang.blaze3d.platform.InputConstants.KEY_RALT);
    }

    /**
     * Marks what is under the crosshair, up to 128 blocks away: the nearest entity in front of the hit
     * block, else the block. Nothing hit: nothing happens. Called from the mouse handler with no screen open.
     */
    public static void fire(Minecraft client) {
        if (client.player == null || client.level == null || client.player.isSpectator()) {
            return;
        }
        float partial = client.getDeltaTracker().getGameTimeDeltaPartialTick(true);
        Entity camera = client.getCameraEntity() == null ? client.player : client.getCameraEntity();
        HitResult hit = camera.pick(RANGE, partial, true);
        Vec3 eye = camera.getEyePosition(partial);
        Vec3 view = camera.getViewVector(partial);
        double reach = hit.getType() == HitResult.Type.MISS ? RANGE : hit.getLocation().distanceTo(eye);
        Vec3 end = eye.add(view.scale(reach));
        Entity root = camera.getRootVehicle();
        EntityHitResult entityHit = ProjectileUtil.getEntityHitResult(camera, eye, end,
            camera.getBoundingBox().expandTowards(view.scale(reach)).inflate(1),
            entity -> !entity.isSpectator() && entity.getRootVehicle() != root && (entity.isPickable() || entity instanceof ItemEntity),
            reach * reach);
        if (entityHit == null && (!(hit instanceof BlockHitResult) || hit.getType() != HitResult.Type.BLOCK)) {
            LOG.info("ping: nothing within {} blocks", (int) RANGE);
            return;
        }
        long now = System.currentTimeMillis();
        while (!myTimes.isEmpty() && now - myTimes.peekFirst() >= WINDOW_MILLIS) {
            myTimes.pollFirst();
        }
        if (!myTimes.isEmpty() && now - myTimes.peekLast() < GAP_MILLIS) {
            return;
        }
        if (myTimes.size() >= WINDOW_MAX) {
            // the limit is full: a soft click, and in my chat (at most every two seconds) when I can ping again.
            // The server's window is a little shorter, so this check always blocks first and the server never
            // needs to say it too.
            int volume = ClientSettings.get().pingVolume;
            if (volume > 0) {
                client.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.NOTE_BLOCK_HAT.value(), 0.6F, volume / 100F * 0.5F));
            }
            if (now - lastLimitNotice >= LIMIT_NOTICE_MILLIS) {
                lastLimitNotice = now;
                long seconds = (myTimes.peekFirst() + WINDOW_MILLIS - now + 999) / 1000;
                client.player.sendSystemMessage(Component.literal("핑은 " + seconds + "초 후 다시 사용 가능합니다.")
                    .withStyle(net.minecraft.ChatFormatting.DARK_RED));
                lastLimitSeconds = seconds;
            }
            LOG.info("ping: limit reached");
            return;
        }
        myTimes.addLast(now);
        Vec3 at;
        Vec3 normal;
        java.util.UUID entity = null;
        if (entityHit != null) {
            Entity target = entityHit.getEntity();
            entity = target.getUUID();
            at = target.getPosition(partial).add(0, target.getBbHeight(), 0);
            normal = new Vec3(0, 1, 0);
        } else {
            BlockHitResult block = (BlockHitResult) hit;
            at = block.getLocation();
            var dir = block.getDirection();
            normal = new Vec3(dir.getStepX(), dir.getStepY(), dir.getStepZ());
        }
        String me = client.player.getUUID().toString();
        add(client, new Ping(me, "나", SocialHud.colorOf(me), at, normal, now, client.level, entity));

        JsonObject message = new JsonObject();
        message.addProperty("t", "ping");
        message.addProperty("x", at.x);
        message.addProperty("y", at.y);
        message.addProperty("z", at.z);
        message.addProperty("nx", normal.x);
        message.addProperty("ny", normal.y);
        message.addProperty("nz", normal.z);
        if (entity != null) {
            message.addProperty("e", entity.toString());
        }
        PyundleKitClient.send(message);
        if (entity != null) {
            LOG.info("ping sent on entity {} ({})", entityHit.getEntity().getType().toShortString(), entity);
        } else {
            LOG.info("ping sent at {} face {}", ((BlockHitResult) hit).getBlockPos().toShortString(), ((BlockHitResult) hit).getDirection());
        }
    }

    /** The outline color of an entity someone pinged, or 0 when it has no ping on it. */
    public static int outlineColor(Entity entity) {
        if (pings.isEmpty() || !ClientSettings.get().pingShow) {
            return 0;
        }
        long now = System.currentTimeMillis();
        java.util.UUID id = entity.getUUID();
        for (Ping ping : pings.values()) {
            if (id.equals(ping.entity()) && now - ping.start() < LIFE_MILLIS) {
                return 0xFF000000 | ping.color();
            }
        }
        return 0;
    }

    /** A friend's ping from the server. */
    public static void handle(JsonObject message) {
        Minecraft client = Minecraft.getInstance();
        if (client.level == null) {
            return;
        }
        String uuid = message.get("u").getAsString();
        Vec3 at = new Vec3(message.get("x").getAsDouble(), message.get("y").getAsDouble(), message.get("z").getAsDouble());
        Vec3 normal = new Vec3(message.get("nx").getAsInt(), message.get("ny").getAsInt(), message.get("nz").getAsInt());
        String name = message.has("n") ? message.get("n").getAsString() : "?";
        java.util.UUID entity = null;
        if (message.has("e")) {
            try {
                entity = java.util.UUID.fromString(message.get("e").getAsString());
            } catch (IllegalArgumentException ignored) {
                // a location ping then
            }
        }
        LOG.info("ping received from {}{}", name, entity == null ? "" : " on entity " + entity);
        add(client, new Ping(uuid, name, SocialHud.colorOf(uuid), at, normal, System.currentTimeMillis(), client.level, entity));
    }

    private static void add(Minecraft client, Ping ping) {
        if (!ClientSettings.get().pingShow) {
            return;
        }
        pings.remove(ping.uuid());
        pings.put(ping.uuid(), ping);
        sightAt.remove(ping.uuid());
        int volume = ClientSettings.get().pingVolume;
        if (volume > 0) {
            client.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.NOTE_BLOCK_CHIME.value(), 1.0F, volume / 100F));
        }
    }

    private static void prune(long now) {
        pings.values().removeIf(ping -> now - ping.start() >= LIFE_MILLIS);
    }

    // ------------------------------------------------------------------ drawing

    private static void extract(GuiGraphicsExtractor g, DeltaTracker delta) {
        Minecraft client = Minecraft.getInstance();
        if (client.player == null || client.level == null || pings.isEmpty()) {
            return;
        }
        long now = System.currentTimeMillis();
        prune(now);
        if (!ClientSettings.get().pingShow) {
            return;
        }
        long began = System.nanoTime();
        float partial = delta.getGameTimeDeltaPartialTick(true);
        Vec3 eye = client.player.getEyePosition(partial);
        frame = frameMatrix(client);
        for (Map.Entry<String, Ping> entry : pings.entrySet()) {
            Ping ping = entry.getValue();
            if (ping.level() != client.level) {
                continue;
            }
            long age = now - ping.start();
            double alpha = Math.min(1, age / (double) FADE_IN_MILLIS);
            if (age > LIFE_MILLIS - FADE_OUT_MILLIS) {
                alpha = Math.max(0, (LIFE_MILLIS - age) / (double) FADE_OUT_MILLIS);
            }
            Ping shown = following(client, ping, partial);
            if (shown != ping) {
                // remember where the entity was, so a ping whose entity vanishes (a bee into its hive,
                // a mob killed or unloaded) stays where it was last seen, not where it was pinged
                entry.setValue(shown);
            }
            if (!visible(client, shown, eye, now)) {
                alpha *= OCCLUDED_ALPHA;
            }
            draw(g, client, shown, age, alpha);
        }
        lastDrawNanos = System.nanoTime() - began;
    }

    /** An entity ping moved to where its entity is this frame; a location ping as it is. */
    private static Ping following(Minecraft client, Ping ping, float partial) {
        if (ping.entity() == null) {
            return ping;
        }
        Entity entity = client.level.getEntity(ping.entity());
        if (entity == null || entity.isRemoved()) {
            // not loaded here: a location ping where the server last saw it
            return ping;
        }
        Vec3 top = entity.getPosition(partial).add(0, entity.getBbHeight(), 0);
        return new Ping(ping.uuid(), ping.name(), ping.color(), top, new Vec3(0, 1, 0), ping.start(), ping.level(), ping.entity());
    }

    /** Where a ping is drawn this tick: on its entity when loaded (tests). */
    public static Vec3 shownAt(Ping ping) {
        Minecraft client = Minecraft.getInstance();
        return following(client, ping, client.getDeltaTracker().getGameTimeDeltaPartialTick(true)).at();
    }

    /** Whether the pinged entity is loaded here (tests). */
    public static boolean entityLoaded(Ping ping) {
        Minecraft client = Minecraft.getInstance();
        if (ping.entity() == null || client.level == null) {
            return false;
        }
        Entity entity = client.level.getEntity(ping.entity());
        return entity != null && !entity.isRemoved();
    }

    /** Whether the hit spot can be seen from my eyes (checked a few times a second). */
    private static boolean visible(Minecraft client, Ping ping, Vec3 eye, long now) {
        Long checked = sightAt.get(ping.uuid());
        boolean[] seen = sight.computeIfAbsent(ping.uuid(), key -> new boolean[] {true});
        if (checked == null || now - checked >= SIGHT_CHECK_MILLIS) {
            sightAt.put(ping.uuid(), now);
            // an entity ping is checked a little over the entity, so the entity itself never hides it
            Vec3 spot = ping.entity() != null ? ping.at().add(0, 0.6, 0) : ping.at().add(ping.normal().scale(0.05));
            HitResult hit = client.level.clip(new ClipContext(eye, spot, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, client.player));
            seen[0] = hit.getType() == HitResult.Type.MISS || hit.getLocation().distanceToSqr(spot) < 0.01;
        }
        return seen[0];
    }

    private static void draw(GuiGraphicsExtractor g, Minecraft client, Ping ping, long age, double alpha) {
        Vec3 n = ping.normal();
        // two directions along the face
        Vec3 u = Math.abs(n.y) > 0.5 ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0);
        Vec3 v = n.cross(u).normalize();
        u = v.cross(n).normalize();
        Vec3 center = ping.at().add(n.scale(0.02));
        int rgb = ping.color() & 0xFFFFFF;

        // the ring on the face, and a pulse spreading out of it; an entity that is here has its outline instead
        if (!entityLoaded(ping)) {
            ring(g, client, center, u, v, 0.35, alpha(alpha * 0.9) | rgb);
            double phase = (age % 1200) / 1200.0;
            ring(g, client, center, u, v, 0.35 + phase * 0.9, alpha(alpha * (1 - phase) * 0.8) | rgb);
        }

        double[] spot = project(client, g, ping.at());
        double[] tip = project(client, g, ping.at().add(n.scale(PIN_OUT)));
        if (spot == null || tip == null) {
            return;
        }
        // the stem from the tip down to the spot, fading towards the face
        line(g, tip[0], tip[1], spot[0], spot[1], alpha(alpha * 0.6) | rgb);

        double dx = spot[0] - tip[0];
        double dy = spot[1] - tip[1];
        double len = Math.hypot(dx, dy);
        // looking straight along the normal the stem is a dot: point the pin down
        double angle = len < 2 ? 0 : Math.atan2(-dx, dy);
        g.pose().pushMatrix();
        g.pose().translate((float) tip[0], (float) tip[1]);
        g.pose().rotate((float) angle);
        pin(g, alpha, rgb);
        g.pose().popMatrix();

        // the name on the far side of the pin
        double bx = len < 2 ? 0 : -dx / len;
        double by = len < 2 ? -1 : -dy / len;
        double lx = tip[0] + bx * 19;
        double ly = tip[1] + by * 19;
        Font font = client.font;
        Component label = Component.literal(ping.name()).withStyle(style -> style.withFont(NAME));
        int w = font.width(label);
        // the box on whole screen pixels, the text in its middle by the glyphs' real height
        double boxTop = FontScale.snap(ly - 4.5);
        InkMetrics.box(g, lx - w / 2.0 - 2, boxTop, w + 4, 7, alpha(alpha * 0x70 / 255.0));
        lastLabelBox = new double[] {lx - w / 2.0 - 2, boxTop, w + 4, 7};
        int color = alpha(Math.max(alpha, 28 / 255.0)) | rgb;
        if ((color >>> 24) >= 5) {
            g.pose().pushMatrix();
            g.pose().translate((float) FontScale.snap(lx - w / 2.0), (float) InkMetrics.drawY(ping.name(), 6, boxTop, 7));
            g.text(font, label, 0, 0, color, false);
            g.pose().popMatrix();
        }
    }

    /** Pin rows {y, x0, x1}: outline, then the colored body; tip at (5.5, 13). */
    private static final int[][] OUTLINE = {{0, 2, 9}, {1, 1, 10}, {2, 0, 11}, {3, 0, 11}, {4, 0, 11}, {5, 0, 11}, {6, 0, 11}, {7, 0, 11},
        {8, 1, 10}, {9, 2, 9}, {10, 3, 8}, {11, 4, 7}, {12, 5, 6}};
    private static final int[][] BODY = {{1, 3, 8}, {2, 2, 9}, {3, 1, 10}, {4, 1, 10}, {5, 1, 10}, {6, 1, 10}, {7, 2, 9}, {8, 3, 8},
        {9, 4, 7}, {10, 5, 6}};

    /** The pin with its tip at the origin, pointing down (+y) before the caller's rotation. */
    private static void pin(GuiGraphicsExtractor g, double alpha, int rgb) {
        double ox = -5.5;
        double oy = -13;
        for (int[] row : OUTLINE) {
            fillF(g, ox + row[1], oy + row[0], row[2] - row[1], 1, alpha(alpha * 0.55));
        }
        for (int[] row : BODY) {
            fillF(g, ox + row[1], oy + row[0], row[2] - row[1], 1, alpha(alpha) | rgb);
        }
        fillF(g, ox + 4, oy + 3, 3, 3, alpha(alpha * 0.9) | 0xFFFFFF);
    }

    private static void ring(GuiGraphicsExtractor g, Minecraft client, Vec3 center, Vec3 u, Vec3 v, double r, int color) {
        if ((color >>> 24) < 5) {
            return;
        }
        int steps = 32;
        double[] prev = null;
        for (int i = 0; i <= steps; i++) {
            double a = Math.PI * 2 * i / steps;
            double[] p = project(client, g, center.add(u.scale(Math.cos(a) * r)).add(v.scale(Math.sin(a) * r)));
            if (p != null && prev != null) {
                line(g, prev[0], prev[1], p[0], p[1], color);
            }
            prev = p;
        }
    }

    /** A one-pixel line: one rotated rectangle, so a long line costs no more than a short one. */
    private static void line(GuiGraphicsExtractor g, double x0, double y0, double x1, double y1, int color) {
        if ((color >>> 24) == 0) {
            return;
        }
        double len = Math.hypot(x1 - x0, y1 - y0);
        if (len < 0.01 || len > 4000) {
            return;
        }
        g.pose().pushMatrix();
        g.pose().translate((float) x0, (float) y0);
        g.pose().rotate((float) Math.atan2(y1 - y0, x1 - x0));
        g.pose().scale(0.5F, 0.5F);
        g.fill(0, -1, Math.max(1, (int) Math.round(len * 2)), 1, color);
        g.pose().popMatrix();
    }

    /** The camera position and the matrix the level was drawn with this frame (view bobbing included). */
    private record Frame(Vec3 camera, Matrix4f matrix) {
    }

    private static Frame frame;

    private static Frame frameMatrix(Minecraft client) {
        var renderer = client.gameRenderer;
        var state = renderer.gameRenderState();
        var cameraState = state.levelRenderState.cameraRenderState;
        Vec3 position = renderer.mainCamera().position();
        if (cameraState == null || cameraState.projectionMatrix == null || cameraState.viewRotationMatrix == null) {
            return new Frame(position, renderer.mainCamera().getViewRotationProjectionMatrix(new Matrix4f()));
        }
        Matrix4f matrix = new Matrix4f(cameraState.projectionMatrix);
        com.mojang.blaze3d.vertex.PoseStack bob = new com.mojang.blaze3d.vertex.PoseStack();
        var invoker = (dev.shyunku.pyundlekit.client.mixin.GameRendererBobInvoker) renderer;
        invoker.pyundlekit$bobHurt(cameraState, bob);
        if (state.optionsRenderState.bobView) {
            invoker.pyundlekit$bobView(cameraState, bob);
        }
        matrix.mul(bob.last().pose());
        matrix.mul(cameraState.viewRotationMatrix);
        return new Frame(position, matrix);
    }

    /** Clip-space x/y over w of a point this frame, or null behind the camera. */
    private static double[] ndc(Frame f, Vec3 point) {
        Vec3 rel = point.subtract(f.camera());
        Vector4f clip = f.matrix().transform(new Vector4f((float) rel.x, (float) rel.y, (float) rel.z, 1F));
        if (clip.w <= 0.05F) {
            return null;
        }
        return new double[] {clip.x / clip.w, clip.y / clip.w};
    }

    /** Screen position (GUI pixels) of a point this frame, or null when it is behind the camera or far off screen. */
    private static double[] project(Minecraft client, GuiGraphicsExtractor g, Vec3 point) {
        double[] p = ndc(frame == null ? frameMatrix(client) : frame, point);
        if (p == null || Math.abs(p[0]) > 3 || Math.abs(p[1]) > 3) {
            return null;
        }
        return new double[] {(p[0] + 1) / 2 * g.guiWidth(), (1 - p[1]) / 2 * g.guiHeight()};
    }

    /**
     * Where a world point lands on screen this frame, in GUI pixels, as the pings draw it, and as vanilla's
     * projection (no view bobbing) puts it: {x, y, plainX, plainY} (tests).
     */
    public static double[] screenOf(Vec3 point) {
        Minecraft client = Minecraft.getInstance();
        double[] p = ndc(frameMatrix(client), point);
        if (p == null) {
            return null;
        }
        Vec3 plain = client.gameRenderer.projectPointToScreen(point);
        var window = client.getWindow();
        int w = window.getGuiScaledWidth();
        int h = window.getGuiScaledHeight();
        return new double[] {(p[0] + 1) / 2 * w, (1 - p[1]) / 2 * h, (plain.x + 1) / 2 * w, (1 - plain.y) / 2 * h};
    }

    private static int alpha(double op) {
        return (int) Math.round(Math.max(0, Math.min(1, op)) * 255) << 24;
    }

    private static void fillF(GuiGraphicsExtractor g, double x, double y, double w, double h, int color) {
        if ((color >>> 24) == 0) {
            return;
        }
        g.pose().pushMatrix();
        g.pose().scale(0.5F, 0.5F);
        int x0 = (int) Math.round(x * 2);
        int y0 = (int) Math.round(y * 2);
        g.fill(x0, y0, x0 + Math.max(1, (int) Math.round(w * 2)), y0 + Math.max(1, (int) Math.round(h * 2)), color);
        g.pose().popMatrix();
    }
}
