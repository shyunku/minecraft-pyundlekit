package dev.shyunku.pyundlekit.client;

import com.google.gson.JsonObject;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElement;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;

/**
 * Pistol HUD (#35, docs/designs/previous/pc-0.9.0-gun-mock.html round 2): while the pistol is held the vanilla
 * crosshair is replaced by four lines that open with the spread, the magazine shows as a row of pips
 * at the lower right of the crosshair (yellow = left, grey = used), a ring fills around the crosshair
 * while reloading, and a white X (red on a kill) flashes for 0.2 s on a hit. Sizes are in screen pixels
 * scaled from GUI 2, so they keep the mock's look at any GUI scale.
 */
public final class GunHud {
    // numbers from the server ("gunCfg"); defaults match config.yml
    private static int magazine = 8;
    private static int cooldown = 10;
    private static double hip = 1.2;
    private static double aim = 0.25;
    private static double aimMove = 0.6;
    private static double moveAir = 12;
    private static int settle = 5;
    private static double move = 6;
    private static double air = 9;
    private static double glide = 20;
    private static double perShot = 0.5;
    private static int perShotReset = 10;
    private static int zoomPercent = 10;

    private static int reloadTotal;
    private static int reloadLeft;
    private static int hitTicks;
    private static boolean hitKill;
    private static int lastShotAge = 10_000;
    private static int streak;
    private static int lastLoaded = -1;
    private static double speed;
    private static double lastX;
    private static double lastZ;

    private GunHud() {
    }

    public static void register() {
        HudElementRegistry.replaceElement(VanillaHudElements.CROSSHAIR, vanilla -> new HudElement() {
            @Override
            public void extractRenderState(GuiGraphicsExtractor g, DeltaTracker delta) {
                if (Guns.holding() && Minecraft.getInstance().options.getCameraType().isFirstPerson()) {
                    extract(g, delta);
                } else {
                    vanilla.extractRenderState(g, delta);
                }
            }
        });
        ClientTickEvents.END_CLIENT_TICK.register(GunHud::tick);
    }

    public static void handle(JsonObject m) {
        switch (m.get("t").getAsString()) {
            case "gunCfg" -> {
                magazine = m.get("mag").getAsInt();
                cooldown = m.get("cooldown").getAsInt();
                hip = m.get("hip").getAsDouble();
                aim = m.get("aim").getAsDouble();
                settle = m.get("settle").getAsInt();
                move = m.get("move").getAsDouble();
                air = m.get("air").getAsDouble();
                if (m.has("aimMove")) {
                    aimMove = m.get("aimMove").getAsDouble();
                    moveAir = m.get("moveAir").getAsDouble();
                }
                if (m.has("glide")) {
                    glide = m.get("glide").getAsDouble();
                }
                perShot = m.get("perShot").getAsDouble();
                perShotReset = m.get("perShotReset").getAsInt();
                zoomPercent = m.get("zoom").getAsInt();
            }
            case "gunReload" -> {
                reloadTotal = m.get("ticks").getAsInt();
                reloadLeft = reloadTotal;
            }
            case "gunHit" -> {
                hitTicks = 4;
                hitKill = m.has("kill") && m.get("kill").getAsBoolean();
            }
            default -> {
            }
        }
    }

    public static int loaded(ItemStack stack) {
        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        if (data == null) {
            return 0;
        }
        CompoundTag tag = data.copyTag();
        return tag.getCompound("PublicBukkitValues").flatMap(t -> t.getInt("pyundlekit:loaded")).orElse(0);
    }

    private static void tick(Minecraft client) {
        LocalPlayer player = client.player;
        if (player == null) {
            reloadLeft = 0;
            return;
        }
        speed = Math.hypot(player.getX() - lastX, player.getZ() - lastZ);
        lastX = player.getX();
        lastZ = player.getZ();
        if (reloadLeft > 0) {
            reloadLeft--;
        }
        if (hitTicks > 0) {
            hitTicks--;
        }
        lastShotAge++;
        if (!Guns.isPistol(player.getMainHandItem())) {
            lastLoaded = -1;
            reloadLeft = 0;
            return;
        }
        int n = loaded(player.getMainHandItem());
        if (lastLoaded >= 0 && n == lastLoaded - 1) {
            // the server fired one: the spread opens like it does there
            streak = lastShotAge <= perShotReset ? streak + 1 : 1;
            lastShotAge = 0;
        }
        lastLoaded = n;
    }

    /** 0..1: how far the zoom and the spread have settled while aiming (0 when not aiming). */
    public static float aimProgress(float partialTick) {
        Minecraft client = Minecraft.getInstance();
        LocalPlayer player = client.player;
        if (player == null || !player.isUsingItem() || !Guns.isPistol(player.getUseItem())) {
            return 0;
        }
        if (settle <= 0) {
            return 1;
        }
        return Math.min(1f, player.getTicksUsingItem(partialTick) / settle);
    }

    public static float zoomFactor(float partialTick) {
        return 1f - zoomPercent / 100f * aimProgress(partialTick);
    }

    /** The spread the server would use now, in degrees (display only; the server decides hits). */
    private static double spread(float partialTick) {
        LocalPlayer player = Minecraft.getInstance().player;
        float t = aimProgress(partialTick);
        boolean aiming = t > 0 || (player.isUsingItem() && Guns.isPistol(player.getUseItem()));
        boolean gliding = player.isFallFlying();
        boolean moving = speed > 0.06;
        double base;
        if (gliding) {
            base = glide;
        } else if (!player.onGround() && !player.isPassenger()) {
            base = moving ? moveAir : air;
        } else {
            double from = moving ? move : hip;
            base = aiming ? from + ((moving ? aimMove : aim) - from) * t : from;
        }
        if (lastShotAge <= perShotReset) {
            base += perShot * streak;
        }
        if (player.hasEffect(net.minecraft.world.effect.MobEffects.BLINDNESS)
            || player.hasEffect(net.minecraft.world.effect.MobEffects.DARKNESS)) {
            base *= 2;
        }
        return base;
    }

    private static void extract(GuiGraphicsExtractor g, DeltaTracker delta) {
        Minecraft client = Minecraft.getInstance();
        LocalPlayer player = client.player;
        if (player == null) {
            return;
        }
        float pt = delta.getGameTimeDeltaPartialTick(false);
        int scale = client.getWindow().getGuiScale();
        // draw in screen pixels: the mock is drawn at GUI 2, so 1 mock px = scale/2 screen px
        g.pose().pushMatrix();
        g.pose().scale(1f / scale, 1f / scale);
        int cx = client.getWindow().getWidth() / 2;
        int cy = client.getWindow().getHeight() / 2;
        float u = scale / 2f;

        // four lines: the gap is where a shot can land at the current spread
        double fov = client.options.fov().get() * zoomFactor(pt);
        double half = client.getWindow().getHeight() / 2.0;
        int gap = (int) Math.round(Math.tan(Math.toRadians(spread(pt))) / Math.tan(Math.toRadians(fov / 2)) * half);
        gap = Math.max(Math.round(2 * u), gap);
        int len = Math.round(10 * u);
        int th = Math.max(1, Math.round(2 * u));
        int white = 0xFFFFFFFF;
        int shade = 0x66000000;
        lines(g, cx, cy, gap, len, th, shade, 1);
        lines(g, cx, cy, gap, len, th, white, 0);

        // magazine pips: no border, thin, a small gap between; 21 px off the centre so they clear the reload ring (owner 2026-12-21)
        int n = magazine;
        int left = loaded(player.getMainHandItem());
        int pw = Math.max(1, Math.round(4.8f * u));
        int ph = Math.round(10 * u);
        int step = pw + Math.max(1, Math.round(3 * u));
        int ox = cx + Math.round(21 * u);
        int oy = cy + Math.round(21 * u);
        for (int i = 0; i < n; i++) {
            int x = ox + i * step;
            g.fill(x, oy, x + pw, oy + ph, i < left ? 0xFFFFD84A : 0xFF6B6B6B);
        }

        // reload ring
        if (reloadLeft > 0 && reloadTotal > 0) {
            float done = 1f - (reloadLeft - pt) / reloadTotal;
            ring(g, cx, cy, Math.round(24 * u), Math.max(2, Math.round(4 * u)), 1f, 0x73000000);
            ring(g, cx, cy, Math.round(24 * u), Math.max(2, Math.round(4 * u)), Math.max(0, Math.min(1, done)), white);
        }

        // hit X
        if (hitTicks > 0) {
            int color = hitKill ? 0xFFFF5555 : white;
            int a = Math.round(10 * u);
            int b = Math.round(20 * u);
            for (int sx = -1; sx <= 1; sx += 2) {
                for (int sy = -1; sy <= 1; sy += 2) {
                    for (int d = a; d < b; d++) {
                        g.fill(cx + sx * d - th / 2, cy + sy * d - th / 2, cx + sx * d - th / 2 + th, cy + sy * d - th / 2 + th, color);
                    }
                }
            }
        }
        g.pose().popMatrix();
    }

    private static void lines(GuiGraphicsExtractor g, int cx, int cy, int gap, int len, int th, int color, int off) {
        int h = th / 2;
        g.fill(cx - h + off, cy - gap - len + off, cx - h + th + off, cy - gap + off, color);
        g.fill(cx - h + off, cy + gap + off, cx - h + th + off, cy + gap + len + off, color);
        g.fill(cx - gap - len + off, cy - h + off, cx - gap + off, cy - h + th + off, color);
        g.fill(cx + gap + off, cy - h + off, cx + gap + len + off, cy - h + th + off, color);
    }

    private static void ring(GuiGraphicsExtractor g, int cx, int cy, int r, int th, float part, int color) {
        int steps = Math.max(16, (int) (Math.PI * 2 * r));
        int upto = Math.round(steps * part);
        for (int i = 0; i < upto; i++) {
            double ang = -Math.PI / 2 + Math.PI * 2 * i / steps;
            int x = (int) Math.round(cx + Math.cos(ang) * r);
            int y = (int) Math.round(cy + Math.sin(ang) * r);
            g.fill(x - th / 2, y - th / 2, x - th / 2 + th, y - th / 2 + th, color);
        }
    }
}
