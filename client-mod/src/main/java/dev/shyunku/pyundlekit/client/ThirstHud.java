package dev.shyunku.pyundlekit.client;

import com.google.gson.JsonObject;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudStatusBarHeightRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;

/**
 * Thirst row above the hunger bar (the server sends the value). It is registered as a right-side
 * status bar, so the vanilla air bubbles move one row up while it is shown, and while riding it sits
 * above the mount's hearts.
 */
public final class ThirstHud {
    private static final Identifier ID = Identifier.fromNamespaceAndPath("pyundlekit", "thirst");
    private static final Identifier FULL = Identifier.fromNamespaceAndPath("pyundlekit", "hud/thirst_full");
    private static final Identifier HALF = Identifier.fromNamespaceAndPath("pyundlekit", "hud/thirst_half");
    private static final Identifier EMPTY = Identifier.fromNamespaceAndPath("pyundlekit", "hud/thirst_empty");
    private static final RandomSource RANDOM = RandomSource.create();

    /** -1 = hidden (no value from the server, or not in survival). */
    private static int thirst = Integer.getInteger("pyundlekit.test.thirst", -1);
    private static int ticks;
    /** Ticks left of the starter half drain ("갈증 완화"); the server resends it every 10 s. */
    private static int reliefTicks = Integer.getInteger("pyundlekit.test.relief", 0) * 20;
    private static int drinkCooldown;
    /** This press of the use key already did something else (placed or boarded a boat, ate): no drinking until it is let go. */
    private static boolean pressUsed;

    private ThirstHud() {
    }

    public static void register() {
        // Before the air bubbles: vanilla skips the food bar (and anything attached to it) while riding.
        HudElementRegistry.attachElementBefore(VanillaHudElements.AIR_BAR, ID, ThirstHud::extract);
        HudStatusBarHeightRegistry.addRight(ID, player -> visible() ? 10 : 0);
    }

    public static int current() {
        return thirst;
    }

    public static void setThirst(int value) {
        thirst = value;
    }

    public static void setRelief(int seconds) {
        reliefTicks = Math.max(0, seconds) * 20;
    }

    /** Ticks left of 갈증 완화 while it is counting (survival or adventure), else 0. */
    public static int reliefTicks() {
        return visible() ? reliefTicks : 0;
    }

    private static boolean visible() {
        Minecraft client = Minecraft.getInstance();
        return thirst >= 0 && client.gameMode != null && client.gameMode.canHurtPlayer();
    }

    private static void extract(GuiGraphicsExtractor g, DeltaTracker delta) {
        if (!visible() || Minecraft.getInstance().player == null) {
            return;
        }
        int right = g.guiWidth() / 2 + 91;
        int top = g.guiHeight() - HudStatusBarHeightRegistry.getHeight(ID);
        for (int i = 0; i < 10; i++) {
            int y = top;
            if (thirst <= 6 && ticks % (thirst * 3 + 1) == 0) {
                y += RANDOM.nextInt(3) - 1;
            }
            int x = right - i * 8 - 9;
            g.blitSprite(RenderPipelines.GUI_TEXTURED, EMPTY, x, y, 9, 9);
            if (i * 2 + 1 < thirst) {
                g.blitSprite(RenderPipelines.GUI_TEXTURED, FULL, x, y, 9, 9);
            } else if (i * 2 + 1 == thirst) {
                g.blitSprite(RenderPipelines.GUI_TEXTURED, HALF, x, y, 9, 9);
            }
        }
    }

    /**
     * A use click did something in the game. An off-hand item that is only held up (a shield) does not count,
     * so an empty main hand still drinks next to it.
     */
    public static void onUse(Player player, InteractionHand hand, InteractionResult result) {
        if (result.consumesAction() && !(hand == InteractionHand.OFF_HAND && player.isUsingItem())) {
            pressUsed = true;
        }
    }

    /**
     * Client tick: drives the shake animation, and asks the server to drink when the use key is held
     * with an empty hand on water (clicks on deep water reach the server as nothing at all).
     */
    public static void tick(Minecraft client) {
        ticks++;
        // the server counts it down only while the thirst bar runs (survival or adventure, alive)
        if (reliefTicks > 0 && visible() && client.player != null && client.player.isAlive()) {
            reliefTicks--;
        }
        if (drinkCooldown > 0) {
            drinkCooldown--;
        }
        if (!client.options.keyUse.isDown()) {
            pressUsed = false;
        }
        if (thirst < 0 || client.player == null || client.level == null || client.gui.screen() != null
            || !client.options.keyUse.isDown() || pressUsed || drinkCooldown > 0 || !client.player.getMainHandItem().isEmpty()) {
            return;
        }
        HitResult hit = client.player.pick(4.5D, 1.0F, true);
        if (hit instanceof BlockHitResult blockHit && hit.getType() == HitResult.Type.BLOCK) {
            BlockPos pos = blockHit.getBlockPos();
            if (client.level.getFluidState(pos).is(FluidTags.WATER)) {
                JsonObject drink = new JsonObject();
                drink.addProperty("t", "drink");
                PyundleKitClient.send(drink);
                drinkCooldown = 16;
            }
        }
    }
}
