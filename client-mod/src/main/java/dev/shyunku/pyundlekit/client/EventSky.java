package dev.shyunku.pyundlekit.client;

import com.google.gson.JsonObject;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;
import net.minecraft.world.attribute.EnvironmentAttribute;
import net.minecraft.world.attribute.EnvironmentAttributes;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.MoonPhase;
import org.joml.Vector3f;
import org.joml.Vector3fc;
import org.joml.Vector4f;
import org.joml.Vector4fc;

/**
 * Blood moon (#39.4, mock confirmed 2026-12-22): a dark red sky, fog, clouds and light, a red moon half as big again,
 * and an icon with the time left in the HUD's harmful row. The sky turns over 24 seconds when it starts and ends
 * (owner: never at once). The server sends {"t":"event","a":"blood","on","age","left"} when it changes and every few
 * seconds while it lasts.
 */
public final class EventSky {
    private static final Identifier ID = Identifier.fromNamespaceAndPath("pyundlekit", "blood_moon");
    private static final Identifier HUD_BACKGROUND = Identifier.withDefaultNamespace("hud/effect_background");
    private static final Identifier MOON = Identifier.withDefaultNamespace("textures/environment/celestial/moon/full_moon.png");
    private static final int RAMP_TICKS = 480;

    private static final Vector3f SKY = new Vector3f(0.17f, 0.012f, 0.018f);
    private static final Vector3f FOG = new Vector3f(0.32f, 0.04f, 0.045f);
    private static final Vector3f LIGHT = new Vector3f(1f, 0.42f, 0.40f);
    private static final Vector4f CLOUD = new Vector4f(0.34f, 0.06f, 0.06f, 0.8f);
    private static final float LIGHT_FACTOR = 0.29f;
    private static final float STARS = 0.25f;
    private static final Vector3f MOON_COLOR = new Vector3f(1f, 0.28f, 0.22f);
    private static final float MOON_SIZE = 1.5f;

    private static boolean known;
    private static boolean on;
    private static int left;
    /** 0 to RAMP_TICKS: how far the sky has turned. */
    private static int turned;

    /** Where the last frame drew the icon, for tests: {x, y, w, h} in GUI pixels, or null. */
    public static volatile int[] lastHudBox;

    private EventSky() {
    }

    public static void register() {
        HudElementRegistry.attachElementAfter(VanillaHudElements.MOB_EFFECTS, ID, EventSky::extractHud);
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (client.level == null || client.isPaused()) {
                return;
            }
            turned = Math.clamp(turned + (on ? 1 : -1), 0, RAMP_TICKS);
            if (left > 0) {
                left--;
            }
        });
    }

    static void handle(JsonObject m) {
        on = m.get("on").getAsBoolean();
        left = m.get("left").getAsInt();
        if (!known) {
            // joined in the middle of one: as far along as everybody else's
            known = true;
            turned = on ? Math.min(RAMP_TICKS, m.get("age").getAsInt()) : 0;
        }
    }

    static void clear() {
        known = false;
        on = false;
        left = 0;
        turned = 0;
    }

    /** 0 (plain night) to 1 (full blood moon) in the overworld; always 0 elsewhere. */
    public static float strength() {
        Minecraft client = Minecraft.getInstance();
        if (turned == 0 || client.level == null || client.level.dimension() != Level.OVERWORLD) {
            return 0;
        }
        float k = turned / (float) RAMP_TICKS;
        return k * k * (3 - 2 * k);
    }

    /** For tests: jump to a point of the turn (0 to 1). */
    public static void testTurn(float k) {
        turned = Math.round(k * RAMP_TICKS);
    }

    /** The value the sky, fog and light use, turned towards the blood moon's. */
    @SuppressWarnings("unchecked")
    public static <V> V value(EnvironmentAttribute<V> attribute, V value) {
        float k = strength();
        if (k <= 0) {
            return value;
        }
        if (attribute == EnvironmentAttributes.SKY_COLOR) {
            return (V) mix((Vector3fc) value, SKY, k);
        }
        if (attribute == EnvironmentAttributes.FOG_COLOR) {
            return (V) mix((Vector3fc) value, FOG, k);
        }
        if (attribute == EnvironmentAttributes.SKY_LIGHT_COLOR) {
            return (V) mix((Vector3fc) value, LIGHT, k);
        }
        if (attribute == EnvironmentAttributes.CLOUD_COLOR) {
            return (V) new Vector4f((Vector4fc) value).lerp(CLOUD, k);
        }
        if (attribute == EnvironmentAttributes.SKY_LIGHT_FACTOR) {
            return (V) (Object) (((Float) value) + (LIGHT_FACTOR - (Float) value) * k);
        }
        if (attribute == EnvironmentAttributes.STAR_BRIGHTNESS) {
            return (V) (Object) (((Float) value) + (STARS - (Float) value) * k);
        }
        if (attribute == EnvironmentAttributes.MOON_PHASE) {
            return (V) MoonPhase.FULL_MOON;
        }
        return value;
    }

    private static Vector3f mix(Vector3fc from, Vector3f to, float k) {
        return new Vector3f(from).lerp(to, k);
    }

    public static float moonSize(float size) {
        return size * (1 + (MOON_SIZE - 1) * strength());
    }

    public static Vector4f moonColor(Vector4f c) {
        float k = strength();
        return k <= 0 ? c : new Vector4f(c.x * (1 + (MOON_COLOR.x - 1) * k), c.y * (1 + (MOON_COLOR.y - 1) * k), c.z * (1 + (MOON_COLOR.z - 1) * k), c.w);
    }

    /** 6m, and under a minute 32s. */
    static String time(int ticks) {
        int seconds = (ticks + 19) / 20;
        return seconds >= 60 ? seconds / 60 + "m" : seconds + "s";
    }

    private static void extractHud(GuiGraphicsExtractor g, DeltaTracker delta) {
        Minecraft client = Minecraft.getInstance();
        if (!on || left <= 0 || client.player == null || client.level == null || client.level.dimension() != Level.OVERWORLD
            || (client.gui.screen() != null && client.gui.screen().showsActiveEffects())) {
            lastHudBox = null;
            return;
        }
        // the harmful row, after the real effects and our bleed
        int before = Bleed.ticksLeft() > 0 ? 1 : 0;
        for (MobEffectInstance effect : client.player.getActiveEffects()) {
            if (effect.showIcon() && !effect.getEffect().value().isBeneficial()) {
                before++;
            }
        }
        int x = g.guiWidth() - 25 * (before + 1);
        int y = (client.isDemo() ? 16 : 1) + 25;
        g.blitSprite(RenderPipelines.GUI_TEXTURED, HUD_BACKGROUND, x, y, 24, 24);
        // the lit 8x8 pixels of the vanilla full moon, tinted red
        g.blit(RenderPipelines.GUI_TEXTURED, MOON, x + 4, y + 4, 12, 12, 16, 16, 8, 8, 32, 32, 0xFFFF4D3D);
        String text = time(left);
        int scale = Math.max(1, (int) client.getWindow().getGuiScale());
        float s = Math.max(1, scale - 1) / (float) scale; // whole pixels, a step smaller than normal text
        int w = client.font.width(text);
        g.pose().pushMatrix();
        g.pose().translate(x + 22 - w * s, y + 22 - 8 * s);
        g.pose().scale(s, s);
        g.text(client.font, text, 0, 0, 0xFFFFFFFF, true);
        g.pose().popMatrix();
        lastHudBox = new int[] {x, y, 24, 24};
    }
}
