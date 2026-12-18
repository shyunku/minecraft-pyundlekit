package dev.shyunku.pyundlekit.gametest;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.resolver.ServerAddress;

/**
 * Background captures for the gun mock (#35): a first-person view of a small shooting range at 1280x720,
 * GUI 2, with the HUD hidden (the mock draws the HUD itself). Runs only when PYUNDLE_GUN_CAPTURE (host:port) is set.
 */
public final class GunMockCapture implements FabricClientGameTest {
    @Override
    public void runTest(ClientGameTestContext context) {
        String address = System.getenv("PYUNDLE_GUN_CAPTURE");
        if (address == null || address.isBlank()) {
            return;
        }
        context.runOnClient(client -> ConnectScreen.startConnecting(new TitleScreen(), client, ServerAddress.parseString(address),
            new ServerData("pyundle-test", address, ServerData.Type.OTHER), false, null));
        context.waitFor(client -> client.player != null && client.level != null, 20 * 60);
        context.waitTicks(40);
        context.setScreen(() -> null);
        context.getInput().resizeWindow(1280, 720);
        context.runOnClient(client -> client.options.guiScale().set(2));
        cmd(context, "gamemode creative");
        cmd(context, "time set 1000");
        cmd(context, "weather clear");
        cmd(context, "fill 180 -61 180 230 -61 240 minecraft:grass_block");
        cmd(context, "fill 180 -60 180 230 -50 240 air");
        // a small range: a fence line, target blocks on posts, hay bales, two trees
        cmd(context, "fill 192 -60 214 218 -60 214 minecraft:oak_fence");
        cmd(context, "setblock 198 -60 222 minecraft:oak_log");
        cmd(context, "setblock 198 -59 222 minecraft:target");
        cmd(context, "setblock 205 -60 226 minecraft:oak_log");
        cmd(context, "setblock 205 -59 226 minecraft:oak_log");
        cmd(context, "setblock 205 -58 226 minecraft:target");
        cmd(context, "setblock 212 -60 220 minecraft:oak_log");
        cmd(context, "setblock 212 -59 220 minecraft:target");
        cmd(context, "fill 194 -60 228 196 -59 229 minecraft:hay_block");
        cmd(context, "fill 214 -60 230 215 -60 231 minecraft:hay_block");
        cmd(context, "place feature minecraft:oak 188 -60 232");
        cmd(context, "place feature minecraft:birch 222 -60 236");
        cmd(context, "summon armor_stand 205.5 -60 219.5 {Rotation:[180f,0f],ShowArms:1b,ArmorItems:[{id:\"minecraft:leather_boots\",count:1},{id:\"minecraft:leather_leggings\",count:1},{id:\"minecraft:iron_chestplate\",count:1},{id:\"minecraft:carved_pumpkin\",count:1}]}");
        cmd(context, "kill @e[type=item]");
        cmd(context, "tp @s 205.5 -60 204.5 0 4");
        context.runOnClient(client -> {
            client.gui.hud.getChat().clearMessages(false);
            client.gui.toastManager().clear();
            if (!client.gui.hud.isHidden()) client.gui.hud.toggle();
        });
        context.waitTicks(80);
        context.takeScreenshot("gun-mock-range");
        context.runOnClient(client -> { if (client.gui.hud.isHidden()) client.gui.hud.toggle(); });
        cmd(context, "fill 180 -60 180 230 -50 240 air");
        cmd(context, "kill @e[type=armor_stand]");
        context.runOnClient(Minecraft::disconnectWithProgressScreen);
        context.waitFor(client -> client.level == null, 20 * 20);
        context.setScreen(TitleScreen::new);
    }

    private static void cmd(ClientGameTestContext context, String command) {
        context.runOnClient(client -> client.getConnection().sendCommand(command));
        context.waitTicks(4);
    }
}
