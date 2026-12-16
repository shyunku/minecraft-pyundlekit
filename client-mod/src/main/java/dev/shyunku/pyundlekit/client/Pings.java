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
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * #33 location pings. Alt + left click (or the mouse wheel, in settings) marks the block under the
 * crosshair up to 128 blocks away; the server passes it on to my friends in the same world. A ping is
 * a pin pointing at the spot from the side of the face that was hit, a ring lying on that face and the
 * pinger's name, in the pinger's friend color, for five seconds. One ping per person: a new one replaces
 * the old. Seen through blocks, but fainter.
 */
public final class Pings {
    private static final Identifier ID = Identifier.fromNamespaceAndPath("pyundlekit", "pings");
    public static final double RANGE = 128;
    public static final long LIFE_MILLIS = 5000;
    private static final long FADE_IN_MILLIS = 150;
    private static final long FADE_OUT_MILLIS = 1000;
    /** How far from the face the pin's tip sits, in blocks. */
    private static final double PIN_OUT = 1.2;
    private static final double OCCLUDED_ALPHA = 0.45;
    private static final long SIGHT_CHECK_MILLIS = 200;
    private static final FontDescription NAME = new FontDescription.Resource(Identifier.fromNamespaceAndPath("pyundlekit", "strip_name"));

    /** One ping on screen. The normal is one of the six axes. */
    public record Ping(String uuid, String name, int color, Vec3 at, Vec3 normal, long start, ClientLevel level) {
    }

    private static final Map<String, Ping> pings = new LinkedHashMap<>();
    private static final Map<String, boolean[]> sight = new java.util.HashMap<>();
    private static final Map<String, Long> sightAt = new java.util.HashMap<>();
    /** My own recent pings, the same limit the server keeps, so I never see a ping my friends don't. */
    private static final ArrayDeque<Long> myTimes = new ArrayDeque<>();
    private static final long GAP_MILLIS = 500;
    private static final int WINDOW_MAX = 10;
    private static final long WINDOW_MILLIS = 10_000;

    private Pings() {
    }

    public static void register() {
        HudElementRegistry.attachElementAfter(VanillaHudElements.CROSSHAIR, ID, Pings::extract);
    }

    public static void clear() {
        pings.clear();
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

    /** Marks the block under the crosshair. Called from the mouse handler with no screen open. */
    public static void fire(Minecraft client) {
        if (client.player == null || client.level == null || client.player.isSpectator()) {
            return;
        }
        float partial = client.getDeltaTracker().getGameTimeDeltaPartialTick(true);
        var camera = client.getCameraEntity() == null ? client.player : client.getCameraEntity();
        HitResult hit = camera.pick(RANGE, partial, true);
        if (!(hit instanceof BlockHitResult block) || hit.getType() != HitResult.Type.BLOCK) {
            LOG.info("ping: nothing within {} blocks", (int) RANGE);
            client.player.sendOverlayMessage(Component.literal("너무 멀어요 (128칸까지)"));
            return;
        }
        long now = System.currentTimeMillis();
        while (!myTimes.isEmpty() && now - myTimes.peekFirst() >= WINDOW_MILLIS) {
            myTimes.pollFirst();
        }
        if ((!myTimes.isEmpty() && now - myTimes.peekLast() < GAP_MILLIS) || myTimes.size() >= WINDOW_MAX) {
            if (myTimes.size() >= WINDOW_MAX) {
                client.player.sendOverlayMessage(Component.literal("핑을 너무 자주 찍었어요. 잠깐 뒤에 다시"));
            }
            return;
        }
        myTimes.addLast(now);
        Vec3 at = block.getLocation();
        var dir = block.getDirection();
        Vec3 normal = new Vec3(dir.getStepX(), dir.getStepY(), dir.getStepZ());
        String me = client.player.getUUID().toString();
        String name = "나";
        add(client, new Ping(me, name, SocialHud.colorOf(me), at, normal, now, client.level));

        JsonObject message = new JsonObject();
        message.addProperty("t", "ping");
        message.addProperty("x", at.x);
        message.addProperty("y", at.y);
        message.addProperty("z", at.z);
        message.addProperty("nx", normal.x);
        message.addProperty("ny", normal.y);
        message.addProperty("nz", normal.z);
        PyundleKitClient.send(message);
        LOG.info("ping sent at {} face {}", block.getBlockPos().toShortString(), dir);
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
        LOG.info("ping received from {}", name);
        add(client, new Ping(uuid, name, SocialHud.colorOf(uuid), at, normal, System.currentTimeMillis(), client.level));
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
        float partial = delta.getGameTimeDeltaPartialTick(true);
        Vec3 eye = client.player.getEyePosition(partial);
        for (Ping ping : pings.values()) {
            if (ping.level() != client.level) {
                continue;
            }
            long age = now - ping.start();
            double alpha = Math.min(1, age / (double) FADE_IN_MILLIS);
            if (age > LIFE_MILLIS - FADE_OUT_MILLIS) {
                alpha = Math.max(0, (LIFE_MILLIS - age) / (double) FADE_OUT_MILLIS);
            }
            if (!visible(client, ping, eye, now)) {
                alpha *= OCCLUDED_ALPHA;
            }
            draw(g, client, ping, age, alpha);
        }
    }

    /** Whether the hit spot can be seen from my eyes (checked a few times a second). */
    private static boolean visible(Minecraft client, Ping ping, Vec3 eye, long now) {
        Long checked = sightAt.get(ping.uuid());
        boolean[] seen = sight.computeIfAbsent(ping.uuid(), key -> new boolean[] {true});
        if (checked == null || now - checked >= SIGHT_CHECK_MILLIS) {
            sightAt.put(ping.uuid(), now);
            Vec3 spot = ping.at().add(ping.normal().scale(0.05));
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

        // the ring on the face, and a pulse spreading out of it
        ring(g, client, center, u, v, 0.35, alpha(alpha * 0.9) | rgb);
        double phase = (age % 1200) / 1200.0;
        ring(g, client, center, u, v, 0.35 + phase * 0.9, alpha(alpha * (1 - phase) * 0.8) | rgb);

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
        fillF(g, lx - w / 2.0 - 2, ly - 4.5, w + 4, 7, alpha(alpha * 0x70 / 255.0));
        int color = alpha(Math.max(alpha, 28 / 255.0)) | rgb;
        if ((color >>> 24) >= 5) {
            g.pose().pushMatrix();
            g.pose().translate((float) FontScale.snap(lx - w / 2.0), (float) FontScale.snap(ly - 4.5 + 0.79 * 6 - 7.25));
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

    /** A line of half-pixel dots. */
    private static void line(GuiGraphicsExtractor g, double x0, double y0, double x1, double y1, int color) {
        double len = Math.hypot(x1 - x0, y1 - y0);
        if (len > 2000) {
            return;
        }
        int n = Math.max(1, (int) Math.ceil(len * 2));
        for (int i = 0; i <= n; i++) {
            double t = i / (double) n;
            fillF(g, x0 + (x1 - x0) * t - 0.5, y0 + (y1 - y0) * t - 0.5, 1, 1, color);
        }
    }

    private static double[] project(Minecraft client, GuiGraphicsExtractor g, Vec3 point) {
        var camera = client.gameRenderer.mainCamera();
        Vec3 forward = new Vec3(camera.forwardVector());
        if (point.subtract(camera.position()).dot(forward) <= 0.05) {
            return null;
        }
        Vec3 ndc = client.gameRenderer.projectPointToScreen(point);
        if (Math.abs(ndc.x) > 3 || Math.abs(ndc.y) > 3) {
            return null;
        }
        return new double[] {(ndc.x + 1) / 2 * g.guiWidth(), (1 - ndc.y) / 2 * g.guiHeight()};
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
