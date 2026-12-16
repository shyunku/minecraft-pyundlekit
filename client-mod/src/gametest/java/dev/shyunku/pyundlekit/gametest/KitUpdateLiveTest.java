package dev.shyunku.pyundlekit.gametest;

import dev.shyunku.pyundlekit.client.AutoConnect;
import dev.shyunku.pyundlekit.client.KitUpdate;
import java.io.File;
import java.io.IOException;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.gui.screens.TitleScreen;

/**
 * Update on kick: a server that needs a newer mod sends the update signal, the disconnect screen turns into the
 * 10-second countdown, and the kit is started with --auto (dry run here). Runs only when PYUNDLE_KIT_LIVE
 * (host:port of a server whose clientMod.minVersion is above this mod) is set.
 */
public final class KitUpdateLiveTest implements FabricClientGameTest {
    @Override
    public void runTest(ClientGameTestContext context) {
        String address = System.getenv("PYUNDLE_KIT_LIVE");
        if (address == null || address.isBlank()) {
            return;
        }
        File kit;
        try {
            kit = File.createTempFile("pyundle-kit", ".exe");
        } catch (IOException exception) {
            throw new AssertionError(exception);
        }
        kit.deleteOnExit();
        System.setProperty("pyundlekit.kitPath", kit.getPath());
        System.setProperty("pyundlekit.kitDryRun", "true");
        System.setProperty("pyundlekit.server", address);
        KitUpdate.testClear();

        context.runOnClient(client -> client.setScreenAndShow(new TitleScreen()));
        context.waitTicks(5);
        context.runOnClient(client -> AutoConnect.testConnect(client));
        context.waitFor(client -> client.gui.screen() != null && "Prompt".equals(client.gui.screen().getClass().getSimpleName()), 20 * 40);
        context.waitTicks(20 * 3);
        context.takeScreenshot("kit-update-countdown");
        check("not started before the countdown ends", KitUpdate.testLaunched() == null);
        context.waitFor(client -> KitUpdate.testLaunched() != null, 20 * 12);
        check("kit started with --auto: " + KitUpdate.testLaunched(), KitUpdate.testLaunched().endsWith(" --auto"));

        System.clearProperty("pyundlekit.kitPath");
        System.clearProperty("pyundlekit.kitDryRun");
        System.clearProperty("pyundlekit.server");
        context.runOnClient(client -> client.setScreenAndShow(new TitleScreen()));
    }

    private static void check(String what, boolean ok) {
        if (!ok) {
            throw new AssertionError(what);
        }
        System.out.println("[KitUpdateLiveTest] ok: " + what);
    }
}
