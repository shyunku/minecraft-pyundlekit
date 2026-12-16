package dev.shyunku.pyundlekit.gametest;

import dev.shyunku.pyundlekit.client.PyundleKitClient;
import dev.shyunku.pyundlekit.client.PyundleMenuScreen;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.resolver.ServerAddress;

/**
 * Live menu refresh against the local test server with the TestBot "Minsu": while my menu is open on the
 * free market, the bot posts an offer and it must show up within a second without reopening the menu,
 * on the same tab. Then the bot leaves and the online list must follow. Runs only when PYUNDLE_MENU_LIVE
 * (host:port) is set; the dev user must be op. The bot is kicked at the end, so relaunch it afterwards.
 * The bot can keep 10 open offers; clear old test offers if it has that many.
 */
public final class MenuLiveTest implements FabricClientGameTest {
    private static final String BOT = "Minsu";

    @Override
    public void runTest(ClientGameTestContext context) {
        String address = System.getenv("PYUNDLE_MENU_LIVE");
        if (address == null || address.isBlank()) {
            return;
        }
        context.runOnClient(client -> client.options.getSoundSourceOptionInstance(net.minecraft.sounds.SoundSource.MASTER).set(0.0));
        context.runOnClient(client -> ConnectScreen.startConnecting(new TitleScreen(), client, ServerAddress.parseString(address),
            new ServerData("pyundle-test", address, ServerData.Type.OTHER), false, null));
        context.waitFor(client -> client.player != null && client.level != null, 20 * 60);
        context.waitTicks(40);
        context.setScreen(() -> null);
        context.waitFor(client -> client.getConnection().getPlayerInfoIgnoreCase(BOT) != null, 20 * 20);
        cmd(context, "clear " + BOT);
        cmd(context, "give " + BOT + " minecraft:dirt 5");
        context.waitTicks(20);

        context.runOnClient(client -> PyundleKitClient.requestMenu("trade:market"));
        context.waitFor(client -> client.gui.screen() instanceof PyundleMenuScreen, 20 * 10);
        context.waitTicks(20);
        PyundleMenuScreen[] first = new PyundleMenuScreen[1];
        int[] before = new int[2];
        context.runOnClient(client -> {
            first[0] = (PyundleMenuScreen) client.gui.screen();
            before[0] = first[0].data().market().offers().size();
            before[1] = first[0].data().online().size();
        });

        // I'm typing in the search box when the refresh comes in
        context.runOnClient(client -> first[0].testFocusSearch());
        context.getInput().typeChars("dirt");
        context.waitTicks(2);

        // the bot posts an offer while my menu stays open
        context.runOnClient(client -> client.player.connection.sendChat("!시장"));
        int waited = 0;
        while (waited < 20 * 5 && offers(context) <= before[0]) {
            context.waitTicks(1);
            waited++;
        }
        int after = offers(context);
        if (after <= before[0]) {
            throw new AssertionError("the bot's new offer did not show up in the open menu (" + before[0] + " -> " + after + ")");
        }
        System.out.println("[MenuLiveTest] new offer showed up after " + waited + " ticks");
        same(context, first[0], "after the new offer");
        String search = context.computeOnClient(client -> first[0].testSearchState());
        if (!"dirt|focused".equals(search)) {
            throw new AssertionError("typing in the search box was lost by the refresh: " + search);
        }

        // the bot leaves: the header's online list follows
        cmd(context, "kick " + BOT);
        waited = 0;
        while (waited < 20 * 5 && online(context) >= before[1]) {
            context.waitTicks(1);
            waited++;
        }
        if (online(context) >= before[1]) {
            throw new AssertionError("the online list did not follow the bot leaving (" + before[1] + " -> " + online(context) + ")");
        }
        System.out.println("[MenuLiveTest] online list followed after " + waited + " ticks");
        same(context, first[0], "after the bot left");
        context.setScreen(() -> null);
        context.runOnClient(Minecraft::disconnectWithProgressScreen);
        context.waitFor(client -> client.level == null, 20 * 20);
        context.setScreen(TitleScreen::new);
    }

    private static int offers(ClientGameTestContext context) {
        return context.computeOnClient(client -> client.gui.screen() instanceof PyundleMenuScreen screen
            ? screen.data().market().offers().size() : -1);
    }

    private static int online(ClientGameTestContext context) {
        return context.computeOnClient(client -> client.gui.screen() instanceof PyundleMenuScreen screen
            ? screen.data().online().size() : -1);
    }

    private static void same(ClientGameTestContext context, PyundleMenuScreen first, String when) {
        String problem = context.computeOnClient(client -> {
            if (client.gui.screen() != first) {
                return "the menu was reopened " + when;
            }
            if (!"trade:market".equals(first.testTab())) {
                return "the tab changed to " + first.testTab() + " " + when;
            }
            return null;
        });
        if (problem != null) {
            throw new AssertionError(problem);
        }
    }

    private static void cmd(ClientGameTestContext context, String command) {
        context.runOnClient(client -> client.getConnection().sendCommand(command));
        context.waitTicks(4);
    }
}
