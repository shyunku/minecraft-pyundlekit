package dev.shyunku.pyundlekit.client;

import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudStatusBarHeightRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Player;

/**
 * Armor above 20 (Lunite and Adamantite sets reach 24): gold armor icons drawn over the vanilla row,
 * one point per half icon from the left. 24 colours the first two icons; 21 half of the first.
 */
public final class ArmorOverHud {
    private static final Identifier ID = Identifier.fromNamespaceAndPath("pyundlekit", "armor_over");
    private static final Identifier FULL = Identifier.fromNamespaceAndPath("pyundlekit", "hud/armor_over_full");
    private static final Identifier HALF = Identifier.fromNamespaceAndPath("pyundlekit", "hud/armor_over_half");

    private ArmorOverHud() {
    }

    public static void register() {
        HudElementRegistry.attachElementAfter(VanillaHudElements.ARMOR_BAR, ID, ArmorOverHud::extract);
    }

    private static void extract(GuiGraphicsExtractor g, DeltaTracker delta) {
        Minecraft client = Minecraft.getInstance();
        Player player = client.player;
        if (player == null || client.gameMode == null || !client.gameMode.canHurtPlayer()) {
            return;
        }
        int over = player.getArmorValue() - 20;
        if (over <= 0) {
            return;
        }
        int left = g.guiWidth() / 2 - 91;
        int top = g.guiHeight() - HudStatusBarHeightRegistry.getHeight(VanillaHudElements.ARMOR_BAR);
        for (int i = 0; i < 10 && i * 2 < over; i++) {
            g.blitSprite(RenderPipelines.GUI_TEXTURED, i * 2 + 1 < over ? FULL : HALF, left + i * 8, top, 9, 9);
        }
    }
}
