package dev.shyunku.pyundlekit.client;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.ChatFormatting;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ARGB;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffectInstance;

/**
 * 출혈 (#36 bleed mock, owner 2026-12-21): the void hunter's bleed shown like a vanilla harmful effect: an icon in
 * the HUD's harmful row after the real ones (no number, blinking in the last 10 s) and a white "출혈" box with the
 * time left in the inventory effect list (drawn with 갈증 완화 by {@link ThirstRelief}). The server sends the
 * ticks left when a bleed starts or ends ({"t":"bossFx","a":"bleed","ticks":n}); the client counts it down.
 * The icon is its own texture (hud/bleed) so it can be redrawn later.
 */
public final class Bleed {
    private static final Identifier ID = Identifier.fromNamespaceAndPath("pyundlekit", "bleed");
    static final Identifier ICON = Identifier.fromNamespaceAndPath("pyundlekit", "hud/bleed");
    private static final Identifier HUD_BACKGROUND = Identifier.withDefaultNamespace("hud/effect_background");
    static final Component NAME = Component.literal("출혈");
    static final Component DESCRIPTION = Component.literal("1초마다 피해를 입습니다").withStyle(ChatFormatting.GRAY);
    private static int ticks;

    /** Where the last frame drew it, for tests: {x, y, w, h} in GUI pixels, or null. */
    public static volatile int[] lastHudBox;

    private Bleed() {
    }

    public static void register() {
        HudElementRegistry.attachElementAfter(VanillaHudElements.MOB_EFFECTS, ID, Bleed::extractHud);
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (ticks > 0) {
                ticks--;
            }
        });
    }

    public static void set(int t) {
        ticks = Math.max(0, t);
    }

    static int ticksLeft() {
        Minecraft client = Minecraft.getInstance();
        return client.player == null || !client.player.isAlive() ? 0 : ticks;
    }

    private static void extractHud(GuiGraphicsExtractor g, DeltaTracker delta) {
        Minecraft client = Minecraft.getInstance();
        int t = ticksLeft();
        if (t <= 0 || (client.gui.screen() != null && client.gui.screen().showsActiveEffects())) {
            lastHudBox = null;
            return;
        }
        // the harmful row: one slot per shown harmful effect, from the right; this one comes after them
        int harmful = 0;
        for (MobEffectInstance effect : client.player.getActiveEffects()) {
            if (effect.showIcon() && !effect.getEffect().value().isBeneficial()) {
                harmful++;
            }
        }
        int x = g.guiWidth() - 25 * (harmful + 1);
        int y = (client.isDemo() ? 16 : 1) + 25;
        g.blitSprite(RenderPipelines.GUI_TEXTURED, HUD_BACKGROUND, x, y, 24, 24);
        float alpha = Mth.clamp(ThirstRelief.alpha(t), 0.0F, 1.0F);
        g.blitSprite(RenderPipelines.GUI_TEXTURED, ICON, x + 3, y + 3, 18, 18, ARGB.white(alpha));
        lastHudBox = new int[] {x, y, 24, 24};
    }
}
