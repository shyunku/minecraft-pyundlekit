package dev.shyunku.pyundlekit.gametest;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.resolver.ServerAddress;

/**
 * Checks the elite skins and the new item art (#36.4, 2026-12-21): each elite (front row, spawned with the admin
 * command so the server marks it) next to a vanilla one (back row), then the new items in the inventory.
 * 1280x720, GUI 2. Runs only when PYUNDLE_ELITE_SKIN (host:port) is set; needs Player0 as an operator.
 */
public final class EliteSkinCapture implements FabricClientGameTest {
    private static final String[][] MOBS = {
        {"berserker_zombie", "zombie"}, {"blast_creeper", "creeper"}, {"marksman_skeleton", "skeleton"},
        {"leaping_spider", "spider"}, {"deep_drowned", "drowned"}, {"frenzy_blaze", "blaze"},
    };
    private static final String[] ITEMS = {
        "rotten_heart", "unstable_gunpowder", "marksman_feather", "tough_web", "deep_scale", "glowing_rod",
        "dragon_scale", "gravekeeper_seal", "ember_lord_seal", "void_hunter_seal", "gravekeeper_lantern",
        "ember_furnace", "void_pearl",
    };

    @Override
    public void runTest(ClientGameTestContext context) {
        String address = System.getenv("PYUNDLE_ELITE_SKIN");
        if (address == null || address.isBlank()) {
            return;
        }
        context.getInput().resizeWindow(1280, 720);
        context.runOnClient(client -> client.options.guiScale().set(2));
        context.runOnClient(client -> ConnectScreen.startConnecting(new TitleScreen(), client, ServerAddress.parseString(address),
            new ServerData("pyundle-test", address, ServerData.Type.OTHER), false, null));
        context.waitFor(client -> client.player != null && client.level != null, 20 * 60);
        context.waitTicks(60);
        context.setScreen(() -> null);
        cmd(context, "gamemode creative");
        cmd(context, "clear @s");
        cmd(context, "difficulty hard");
        cmd(context, "gamerule doDaylightCycle false");
        cmd(context, "time set 18000");
        cmd(context, "effect give @s night_vision infinite 0 true");
        cmd(context, "kill @e[type=!player]");
        cmd(context, "fill -10 -60 -10 30 -50 20 air");
        for (int i = 0; i < MOBS.length; i++) {
            double x = i * 3.2;
            // the admin command spawns 4 blocks ahead of the player, looking south (+z)
            cmd(context, String.format("tp @s %.1f -60 -4 0 0", x));
            cmd(context, "pyundle boss elite " + MOBS[i][0]);
            context.waitTicks(4);
            cmd(context, String.format("summon %s %.1f -60 4 {NoAI:1b,Rotation:[180f,0f]}", MOBS[i][1], x));
        }
        cmd(context, "execute as @e[type=!player] run data merge entity @s {NoAI:1b,Rotation:[180f,0f]}");
        cmd(context, "kill @e[type=item]");
        cmd(context, "gamemode spectator");
        cmd(context, "tp @s 8 -58.4 -7.5 0 8");
        clear(context);
        context.waitTicks(40);
        context.takeScreenshot("elite-skin-row");
        cmd(context, "tp @s 1.6 -59 -2.2 0 10");
        clear(context);
        context.waitTicks(20);
        context.takeScreenshot("elite-skin-close-a");
        cmd(context, "tp @s 11.2 -59 -2.2 0 10");
        clear(context);
        context.waitTicks(20);
        context.takeScreenshot("elite-skin-close-b");
        // items
        cmd(context, "gamemode survival");
        cmd(context, "tp @s 0 -60 -20 0 0");
        for (String id : ITEMS) {
            cmd(context, "pyundle give " + id);
        }
        cmd(context, "give @s minecraft:furnace");
        context.waitTicks(10);
        context.setScreen(() -> new InventoryScreen(Minecraft.getInstance().player));
        context.waitTicks(20);
        context.takeScreenshot("elite-skin-items");
        context.setScreen(() -> null);
        cmd(context, "kill @e[type=!player]");
        cmd(context, "clear @s");
        context.runOnClient(Minecraft::disconnectWithProgressScreen);
        context.waitFor(client -> client.level == null, 20 * 20);
        context.setScreen(TitleScreen::new);
    }

    private static void clear(ClientGameTestContext context) {
        context.runOnClient(client -> {
            client.gui.hud.getChat().clearMessages(false);
            client.gui.toastManager().clear();
        });
    }

    private static void cmd(ClientGameTestContext context, String command) {
        context.runOnClient(client -> client.getConnection().sendCommand(command));
        context.waitTicks(4);
    }
}
