package dev.shyunku.pyundlekit.client;

import com.google.gson.JsonObject;
import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;

/**
 * The pistol (#35) on the client: left click is the trigger instead of mining or hitting, R reloads.
 * The client only reports the trigger; the server decides cooldown, ammo, spread and hits.
 */
public final class Guns {
    private static final Identifier PISTOL = Identifier.fromNamespaceAndPath("pyundlekit", "pistol");
    private static KeyMapping reloadKey;
    private static boolean sentDown;

    private Guns() {
    }

    public static boolean isPistol(ItemStack stack) {
        return stack != null && !stack.isEmpty() && PISTOL.equals(stack.get(DataComponents.ITEM_MODEL));
    }

    /** True while the local player holds the pistol in the main hand. */
    public static boolean holding() {
        Minecraft client = Minecraft.getInstance();
        return client.player != null && isPistol(client.player.getMainHandItem());
    }

    public static void register(KeyMapping.Category category) {
        reloadKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(
            "key.pyundlekit.reload", InputConstants.Type.KEYBOARD, InputConstants.KEY_R, category));
        // before vanilla handles the keys in this tick, so the attack clicks never reach mining or hitting
        ClientTickEvents.START_CLIENT_TICK.register(Guns::tick);
    }

    private static void tick(Minecraft client) {
        if (client.player == null || client.getConnection() == null) {
            sentDown = false;
            return;
        }
        boolean holding = isPistol(client.player.getMainHandItem()) && client.gui.screen() == null;
        if (!holding) {
            if (sentDown) {
                trigger(false, false);
            }
            return;
        }
        boolean tap = false;
        while (client.options.keyAttack.consumeClick()) {
            tap = true;
        }
        boolean down = client.options.keyAttack.isDown();
        if (tap || down != sentDown) {
            trigger(down, tap);
        }
        while (reloadKey.consumeClick()) {
            JsonObject reload = new JsonObject();
            reload.addProperty("t", "gun");
            reload.addProperty("a", "reload");
            PyundleKitClient.send(reload);
        }
    }

    private static void trigger(boolean down, boolean tap) {
        sentDown = down;
        JsonObject msg = new JsonObject();
        msg.addProperty("t", "gun");
        msg.addProperty("a", "trigger");
        msg.addProperty("down", down);
        msg.addProperty("tap", tap);
        PyundleKitClient.send(msg);
    }
}
