package dev.shyunku.pyundlekit.gametest;

import com.mojang.blaze3d.platform.InputConstants;
import dev.shyunku.pyundlekit.client.AutoConnect;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.TitleScreen;

/**
 * Title screen auto-connect: the countdown shows, Esc cancels it, without Esc it joins the server, and after
 * leaving it does not count down again. Runs only when PYUNDLE_AUTO_LIVE (host:port) is set.
 */
public final class AutoConnectLiveTest implements FabricClientGameTest {
    @Override
    public void runTest(ClientGameTestContext context) {
        String address = System.getenv("PYUNDLE_AUTO_LIVE");
        if (address == null || address.isBlank()) {
            return;
        }
        System.setProperty("pyundlekit.server", address);

        AutoConnect.testReset();
        context.setScreen(TitleScreen::new);
        context.waitTicks(10);
        String shown = context.computeOnClient(client -> client.gui.screen() == null ? "none" : client.gui.screen().getClass().getSimpleName());
        context.takeScreenshot("auto-connect-countdown");
        check("countdown shows on the title screen (" + shown + ")", "Countdown".equals(shown));
        context.getInput().pressKey(InputConstants.KEY_ESCAPE);
        context.waitTicks(20 * 4);
        boolean cancelled = context.computeOnClient(client -> client.level == null && client.gui.screen() instanceof TitleScreen);
        check("Esc cancels and stays on the title screen", cancelled);

        AutoConnect.testReset();
        context.setScreen(TitleScreen::new);
        context.waitFor(client -> client.player != null && client.level != null, 20 * 30);
        check("without Esc it joins " + address, true);
        context.waitTicks(40);

        context.runOnClient(Minecraft::disconnectWithProgressScreen);
        context.waitFor(client -> client.level == null, 20 * 20);
        context.setScreen(TitleScreen::new);
        context.waitTicks(20 * 4);
        boolean stayed = context.computeOnClient(client -> client.level == null && client.gui.screen() instanceof TitleScreen);
        check("no second countdown after leaving", stayed);
        System.clearProperty("pyundlekit.server");
    }

    private static void check(String what, boolean ok) {
        if (!ok) {
            throw new AssertionError(what);
        }
        System.out.println("[AutoConnectLiveTest] ok: " + what);
    }
}
