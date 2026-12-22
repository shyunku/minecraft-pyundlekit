package dev.shyunku.pyundlekit.gametest;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.TitleScreen;

/**
 * Title screen: the game stays there by itself (#60), and the "편들 서버 접속" button joins the server.
 * Runs only when PYUNDLE_JOIN_LIVE (host:port) is set.
 */
public final class JoinButtonLiveTest implements FabricClientGameTest {
    @Override
    public void runTest(ClientGameTestContext context) {
        String address = System.getenv("PYUNDLE_JOIN_LIVE");
        if (address == null || address.isBlank()) {
            return;
        }
        System.setProperty("pyundlekit.server", address);

        context.setScreen(TitleScreen::new);
        context.waitTicks(20 * 6);
        context.takeScreenshot("join-button-title");
        check("6 seconds on the title screen: nothing joins by itself", onTitle(context));

        context.runOnClient(client -> Screens.getWidgets(client.gui.screen()).stream()
            .filter(widget -> widget instanceof Button && "편들 서버 접속".equals(widget.getMessage().getString()))
            .map(Button.class::cast).findFirst().orElseThrow(() -> new AssertionError("no join button")).onPress(null));
        context.waitFor(client -> client.player != null && client.level != null, 20 * 30);
        check("the button joins " + address, true);
        context.waitTicks(40);

        context.runOnClient(Minecraft::disconnectWithProgressScreen);
        context.waitFor(client -> client.level == null, 20 * 20);
        context.setScreen(TitleScreen::new);
        context.waitTicks(20 * 4);
        check("back on the title screen after leaving", onTitle(context));
        System.clearProperty("pyundlekit.server");
    }

    private static boolean onTitle(ClientGameTestContext context) {
        return context.computeOnClient(client -> client.level == null && client.gui.screen() instanceof TitleScreen);
    }

    private static void check(String what, boolean ok) {
        if (!ok) {
            throw new AssertionError(what);
        }
        System.out.println("[JoinButtonLiveTest] ok: " + what);
    }
}
