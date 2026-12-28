package dev.shyunku.pyundlekit.gametest;

import dev.shyunku.pyundlekit.client.MenuData;
import dev.shyunku.pyundlekit.client.PyundleKitClient;
import dev.shyunku.pyundlekit.client.PyundleMenuScreen;
import java.util.List;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.resolver.ServerAddress;

/**
 * The achievement list (#103) and how each one is earned (#105) as the menu gets them from the local test server. Runs only
 * with PYUNDLE_ORDER_LIVE (host:port); the test account needs a few achievements.
 */
public final class AchievementOrderLiveTest implements FabricClientGameTest {
    @Override
    public void runTest(ClientGameTestContext context) {
        String address = System.getenv("PYUNDLE_ORDER_LIVE");
        if (address == null || address.isBlank()) {
            return;
        }
        context.runOnClient(client -> client.options.getSoundSourceOptionInstance(net.minecraft.sounds.SoundSource.MASTER).set(0.0));
        context.runOnClient(client -> ConnectScreen.startConnecting(new TitleScreen(), client, ServerAddress.parseString(address),
            new ServerData("pyundle-test", address, ServerData.Type.OTHER), false, null));
        context.waitFor(client -> client.player != null && client.level != null, 20 * 60);
        context.waitTicks(40);
        context.setScreen(() -> null);
        context.runOnClient(client -> PyundleKitClient.requestMenu("achievements"));
        context.waitFor(client -> client.gui.screen() instanceof PyundleMenuScreen, 20 * 10);
        context.waitTicks(10);
        List<MenuData.Achievement> all = context.computeOnClient(client -> ((PyundleMenuScreen) client.gui.screen()).data().achievements());
        int place = 0;
        long last = Long.MAX_VALUE;
        int done = 0;
        for (MenuData.Achievement one : all) {
            int part = one.state() == 2 ? 0 : one.hidden() ? 2 : 1;
            check(part >= place, "done, then locked, then hidden");
            place = part;
            if (part == 0) {
                done++;
                check(one.at() <= last, "the latest one first");
                last = one.at();
                check(one.desc().matches(".*[가-힣]{2,}.*") && !one.desc().matches(".*(#[0-9A-Fa-f]{6}|[a-z]+_[a-z]+).*"), "a condition in words");
            }
        }
        check(done >= 2, "the test account has achievements");
        System.out.println("[AchievementOrderLiveTest] ok: " + all.size() + " achievements, " + done + " done, in order, conditions in words");
        context.takeScreenshot("achievement-order");
        context.setScreen(() -> null);
        context.runOnClient(Minecraft::disconnectWithProgressScreen);
        context.waitFor(client -> client.level == null, 20 * 20);
        context.setScreen(TitleScreen::new);
    }

    private static void check(boolean ok, String what) {
        if (!ok) {
            throw new AssertionError(what);
        }
    }
}
