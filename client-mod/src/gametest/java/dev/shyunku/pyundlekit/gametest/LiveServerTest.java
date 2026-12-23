package dev.shyunku.pyundlekit.gametest;

import dev.shyunku.pyundlekit.client.PyundleKitClient;
import dev.shyunku.pyundlekit.client.PyundleMenuScreen;
import java.util.List;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.DisconnectedScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.resolver.ServerAddress;

/**
 * Joins a real local Paper test server and drives the menu end to end.
 * Runs only when PYUNDLE_LIVE_SERVER (host:port) is set; the test server
 * must be in offline mode with the dev user whitelisted and opped.
 * With -Dpyundlekit.test.skipHello=true it instead checks the no-mod kick.
 */
public final class LiveServerTest implements FabricClientGameTest {
    private static final int JOIN_TIMEOUT = 20 * 60;

    @Override
    public void runTest(ClientGameTestContext context) {
        // Test clients run silent.
        context.runOnClient(client -> client.options.getSoundSourceOptionInstance(net.minecraft.sounds.SoundSource.MASTER).set(0.0));
        String address = System.getenv("PYUNDLE_LIVE_SERVER");
        if (address == null || address.isBlank()) {
            return;
        }
        if ("1".equals(System.getenv("PYUNDLE_SKIP_HELLO"))) {
            System.setProperty("pyundlekit.test.skipHello", "true");
        }
        context.getInput().resizeWindow(1280, 720);
        connect(context, address);

        if (Boolean.getBoolean("pyundlekit.test.skipHello")) {
            context.waitFor(client -> client.player != null, JOIN_TIMEOUT);
            context.takeScreenshot("live-nomod-joined");
            context.waitForScreen(DisconnectedScreen.class);
            context.waitTicks(10);
            context.takeScreenshot("live-nomod-kicked");
            context.setScreen(TitleScreen::new);
            return;
        }

        context.waitFor(client -> client.player != null && client.level != null, JOIN_TIMEOUT);
        // Keep the test player alive on the HARD test world (the dev user is opped).
        context.runOnClient(client -> {
            if (client.player.isDeadOrDying()) {
                client.player.respawn();
            }
        });
        context.waitTicks(20);
        context.runOnClient(client -> {
            client.getConnection().sendCommand("gamemode creative");
            client.getConnection().sendCommand("time set day");
        });
        context.setScreen(() -> null);
        context.waitTicks(240);
        context.takeScreenshot("live-joined-sidebar");

        // menu key
        context.getInput().pressKey(PyundleKitClient.openMenuKey());
        context.waitForScreen(PyundleMenuScreen.class);
        context.waitTicks(10);
        context.takeScreenshot("live-menu-home");

        for (String tab : List.of("achievements", "stats", "friends", "coords", "trade", "settings", "admin")) {
            context.runOnClient(client -> PyundleKitClient.requestMenu(tab));
            context.waitTicks(15);
            context.takeScreenshot("live-menu-" + tab);
        }

        // admin: difficulty EASY then back to HARD, send a notice
        clickEither(context, "보통");
        context.waitTicks(15);
        context.takeScreenshot("live-admin-normal");
        clickEither(context, "어려움");
        context.waitTicks(15);
        context.takeScreenshot("live-admin-hard");
        context.getInput().setCursorPos(700, 205);
        context.getInput().pressMouse(com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_LEFT);
        context.getInput().typeChars("test notice from menu");
        context.waitTicks(2);
        context.takeScreenshot("live-admin-notice-typed");
        java.util.concurrent.atomic.AtomicBoolean arrived = new java.util.concurrent.atomic.AtomicBoolean();
        net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents.GAME.register((message, overlay) -> {
            if (message.getString().contains("test notice from menu")) {
                arrived.set(true);
            }
        });
        context.clickScreenButton("보내기");
        context.waitTicks(15);
        if (!arrived.get()) {
            throw new AssertionError("the notice sent from the admin tab did not arrive");
        }

        context.setScreen(() -> null);
        context.runOnClient(client -> client.disconnectWithProgressScreen());
        context.waitFor(client -> client.level == null);
        context.setScreen(TitleScreen::new);
    }

    /** Difficulty buttons carry a check mark when they are the current one. */
    private static void clickEither(ClientGameTestContext context, String label) {
        if (!context.tryClickScreenButton(label)) {
            context.clickScreenButton(label + " ✔");
        }
    }

    private static void connect(ClientGameTestContext context, String address) {
        context.runOnClient(client -> ConnectScreen.startConnecting(
            new TitleScreen(), client, ServerAddress.parseString(address),
            new ServerData("pyundle-test", address, ServerData.Type.OTHER), false, null));
    }
}
