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
 * Base shots for the 갈증 완화 mock: the HUD and the inventory with a vanilla effect at 1280x720, GUI 2.
 * Runs only when PYUNDLE_RELIEFSHOT_LIVE (host:port) is set; the dev user must be op.
 */
public final class ReliefShotsTest implements FabricClientGameTest {
    @Override
    public void runTest(ClientGameTestContext context) {
        String address = System.getenv("PYUNDLE_RELIEFSHOT_LIVE");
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
        cmd(context, "gamemode survival");
        cmd(context, "tp @s 0 -60 0 200 10");
        cmd(context, "effect give @s minecraft:speed 1200 0");
        cmd(context, "time set noon");
        cmd(context, "item replace entity @s armor.head with minecraft:air");
        context.runOnClient(client -> {
            client.gui.toastManager().clear();
            client.gui.hud.getChat().clearMessages(false);
        });
        context.waitTicks(60);
        context.takeScreenshot("relief-base-hud");
        context.setScreen(() -> new InventoryScreen(context.computeOnClient(client -> client.player)));
        context.waitTicks(20);
        context.takeScreenshot("relief-base-inventory");
        context.setScreen(() -> null);
        cmd(context, "effect clear @s");
        cmd(context, "gamemode creative");
        context.runOnClient(client -> client.options.guiScale().set(0));
        context.getInput().resizeWindow(854, 480);
        context.runOnClient(Minecraft::disconnectWithProgressScreen);
        context.waitFor(client -> client.level == null, 20 * 20);
        context.setScreen(TitleScreen::new);
    }

    private static void cmd(ClientGameTestContext context, String command) {
        context.runOnClient(client -> client.getConnection().sendCommand(command));
        context.waitTicks(4);
    }
}
