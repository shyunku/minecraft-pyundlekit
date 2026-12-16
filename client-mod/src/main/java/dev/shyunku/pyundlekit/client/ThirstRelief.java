package dev.shyunku.pyundlekit.client;

import dev.shyunku.pyundlekit.client.mixin.ContainerScreenPosAccessor;
import dev.shyunku.pyundlekit.client.mixin.EffectsInInventoryInvoker;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.ChatFormatting;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.EffectsInInventory;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ARGB;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffectInstance;

/**
 * "갈증 완화": the starter half thirst drain shown like a vanilla beneficial effect, after the real ones:
 * an icon in the HUD effect row (blinking in the last 10 s) and a box in the inventory effect list with
 * the time left and a description on hover. The server sends the time left (see {@link ThirstHud}).
 */
public final class ThirstRelief {
    private static final Identifier ID = Identifier.fromNamespaceAndPath("pyundlekit", "thirst_relief");
    private static final Identifier ICON = Identifier.fromNamespaceAndPath("pyundlekit", "hud/thirst_relief");
    private static final Identifier HUD_BACKGROUND = Identifier.withDefaultNamespace("hud/effect_background");
    private static final Component NAME = Component.literal("갈증 완화");
    private static final Component DESCRIPTION = Component.literal("[적응기] 30분간 갈증 감소량 -50%").withStyle(ChatFormatting.GRAY);

    /** Where the last frame drew it, for tests: {x, y, w, h} in GUI pixels, or null. */
    public static volatile int[] lastHudBox;
    public static volatile int[] lastInventoryBox;

    private ThirstRelief() {
    }

    public static void register() {
        HudElementRegistry.attachElementAfter(VanillaHudElements.MOB_EFFECTS, ID, ThirstRelief::extractHud);
    }

    static int ticksLeft() {
        return ThirstHud.reliefTicks();
    }

    public static String timeText(int ticks) {
        int seconds = Mth.ceil(ticks / 20.0F);
        return String.format("%02d:%02d", seconds / 60, seconds % 60);
    }

    /** The vanilla HUD effect blink for the last 200 ticks. */
    static float alpha(int ticks) {
        if (ticks > 200) {
            return 1.0F;
        }
        int left = 10 - ticks / 20;
        return Mth.clamp(ticks / 10.0F / 5.0F * 0.5F, 0.0F, 0.5F)
            + Mth.cos(ticks * (float) Math.PI / 5.0F) * Mth.clamp(left / 10.0F * 0.25F, 0.0F, 0.25F);
    }

    private static void extractHud(GuiGraphicsExtractor g, DeltaTracker delta) {
        Minecraft client = Minecraft.getInstance();
        int ticks = ticksLeft();
        if (ticks <= 0 || client.player == null
            || (client.gui.screen() != null && client.gui.screen().showsActiveEffects())) {
            lastHudBox = null;
            return;
        }
        // the beneficial row: one slot per shown beneficial effect, from the right; this one comes after them
        int beneficial = 0;
        for (MobEffectInstance effect : client.player.getActiveEffects()) {
            if (effect.showIcon() && effect.getEffect().value().isBeneficial()) {
                beneficial++;
            }
        }
        int x = g.guiWidth() - 25 * (beneficial + 1);
        int y = client.isDemo() ? 16 : 1;
        g.blitSprite(RenderPipelines.GUI_TEXTURED, HUD_BACKGROUND, x, y, 24, 24);
        float alpha = Mth.clamp(alpha(ticks), 0.0F, 1.0F);
        g.blitSprite(RenderPipelines.GUI_TEXTURED, ICON, x + 3, y + 3, 18, 18, ARGB.white(alpha));
        lastHudBox = new int[] {x, y, 24, 24};
    }

    /**
     * Draws the inventory effect list with 갈증 완화 after the real effects. Returns false (vanilla draws it)
     * when 갈증 완화 is not running.
     */
    public static boolean extractInventory(EffectsInInventory list, AbstractContainerScreen<?> screen, GuiGraphicsExtractor g,
                                           int mouseX, int mouseY) {
        Minecraft client = Minecraft.getInstance();
        int ticks = ticksLeft();
        if (ticks <= 0 || client.player == null) {
            lastInventoryBox = null;
            return false;
        }
        ContainerScreenPosAccessor pos = (ContainerScreenPosAccessor) screen;
        int x = pos.pyundlekit$leftPos() + pos.pyundlekit$imageWidth() + 2;
        int room = screen.width - x;
        if (room < 32) {
            lastInventoryBox = null;
            return true;
        }
        int maxWidth = room >= 120 ? room - 7 : 32;
        Collection<MobEffectInstance> effects = client.player.getActiveEffects();
        int count = effects.size() + 1;
        int spacing = count > 5 ? 132 / (count - 1) : 33;
        EffectsInInventoryInvoker vanilla = (EffectsInInventoryInvoker) list;
        if (!effects.isEmpty()) {
            vanilla.pyundlekit$extractEffects(g, effects, x, spacing, mouseX, mouseY, maxWidth);
        }
        Font font = screen.getFont();
        Component time = Component.literal(timeText(ticks));
        int y = pos.pyundlekit$topPos() + spacing * effects.size();
        int w = vanilla.pyundlekit$extractBackground(g, font, NAME, time, x, y, false, maxWidth);
        if (w - 39 > 0) {
            g.text(font, NAME, x + 32, y + 7, -1);
            g.text(font, time, x + 32, y + 16, -8355712);
        }
        g.blitSprite(RenderPipelines.GUI_TEXTURED, ICON, x + 7, y + 7, 18, 18);
        if (mouseX >= x && mouseX <= x + w && mouseY >= y && mouseY <= y + 32) {
            g.setTooltipForNextFrame(font, List.of(NAME.copy().append(" " + timeText(ticks)), DESCRIPTION), Optional.empty(), mouseX, mouseY);
        }
        lastInventoryBox = new int[] {x, y, w, 32};
        return true;
    }
}
