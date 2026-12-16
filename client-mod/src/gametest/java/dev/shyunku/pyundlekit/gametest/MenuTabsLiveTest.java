package dev.shyunku.pyundlekit.gametest;

import dev.shyunku.pyundlekit.client.MenuData;
import dev.shyunku.pyundlekit.client.PyundleKitClient;
import dev.shyunku.pyundlekit.client.PyundleMenuScreen;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.resolver.ServerAddress;

/**
 * Open menu tabs follow changes without reopening: the bot likes me (friends tab, my reputation), the bot
 * earns an achievement (ranking score on the home tab), and stats follow the periodic refresh. Before
 * running, clear the bot's votes on me today and the bot's pumpkin_head unlock and stat in the test
 * databases; the bot must have joined in survival. Runs only when PYUNDLE_MENUTABS_LIVE (host:port) is set; dev user op.
 */
public final class MenuTabsLiveTest implements FabricClientGameTest {
    private static final String BOT = "Minsu";
    private final List<String> failures = new ArrayList<>();

    @Override
    public void runTest(ClientGameTestContext context) {
        String address = System.getenv("PYUNDLE_MENUTABS_LIVE");
        if (address == null || address.isBlank()) {
            return;
        }
        context.runOnClient(client -> client.options.getSoundSourceOptionInstance(net.minecraft.sounds.SoundSource.MASTER).set(0.0));
        connect(context, address);
        context.setScreen(() -> null);
        context.waitFor(client -> client.getConnection().getPlayerInfoIgnoreCase(BOT) != null, 20 * 20);

        // friends tab: the bot likes me, my reputation goes up
        open(context, "friends");
        int repBefore = data(context, d -> d.social().rep());
        context.runOnClient(client -> client.player.connection.sendChat("!좋아요"));
        follow(context, "friends tab: my reputation after the bot's like", d -> d.social().rep() > repBefore, 20 * 5);

        // home tab: the bot earns an achievement (pumpkin on its head, checked on damage; my own damage
        // would close my menu on purpose), and its score in the ranking follows
        open(context, "home");
        String bot = "76e85983-a084-3892-aaef-602efcd9764b";
        long botBefore = data(context, d -> d.ranking().stream().filter(r -> r.uuid().equals(bot)).mapToLong(MenuData.RankEntry::score).sum());
        cmd(context, "item replace entity " + BOT + " armor.head with minecraft:carved_pumpkin");
        cmd(context, "damage " + BOT + " 1");
        follow(context, "home tab: the bot's score after its achievement", d -> d.ranking().stream()
            .anyMatch(r -> r.uuid().equals(bot) && r.score() > botBefore), 20 * 5);
        cmd(context, "item replace entity " + BOT + " armor.head with minecraft:air");

        // stats: the periodic refresh brings new play time without any event
        open(context, "stats");
        String cardsBefore = data(context, d -> d.statCards().toString());
        long playBefore = data(context, d -> d.me().playtimeMinutes());
        System.out.println("[MenuTabsLiveTest] waiting for the periodic refresh (play " + playBefore + " min)");
        PyundleMenuScreen screen = context.computeOnClient(client -> (PyundleMenuScreen) client.gui.screen());
        MenuData first = context.computeOnClient(client -> screen.data());
        int waited = 0;
        while (waited < 20 * 25 && context.computeOnClient(client -> screen.data()) == first) {
            context.waitTicks(10);
            waited += 10;
        }
        boolean refreshed = context.computeOnClient(client -> screen.data()) != first;
        System.out.println("[MenuTabsLiveTest] periodic refresh after " + waited + " ticks: " + refreshed
            + ", cards changed " + !cardsBefore.equals(data(context, d -> d.statCards().toString())));
        if (!refreshed) {
            failures.add("stats tab: no periodic refresh within 25 s");
        }
        boolean sameScreen = context.computeOnClient(client -> client.gui.screen() == screen);
        if (!sameScreen) {
            failures.add("stats tab: the refresh reopened the menu");
        }

        context.setScreen(() -> null);
        context.runOnClient(Minecraft::disconnectWithProgressScreen);
        context.waitFor(client -> client.level == null, 20 * 20);
        context.setScreen(TitleScreen::new);
        if (!failures.isEmpty()) {
            throw new AssertionError("menu tab live checks failed:\n" + String.join("\n", failures));
        }
    }

    private static void connect(ClientGameTestContext context, String address) {
        context.runOnClient(client -> ConnectScreen.startConnecting(new TitleScreen(), client, ServerAddress.parseString(address),
            new ServerData("pyundle-test", address, ServerData.Type.OTHER), false, null));
        context.waitFor(client -> client.player != null && client.level != null, 20 * 60);
        context.waitTicks(40);
    }

    private static void open(ClientGameTestContext context, String tab) {
        context.setScreen(() -> null);
        context.runOnClient(client -> PyundleKitClient.requestMenu(tab));
        context.waitFor(client -> client.gui.screen() instanceof PyundleMenuScreen, 20 * 10);
        context.waitTicks(20);
    }

    private static <T> T data(ClientGameTestContext context, Function<MenuData, T> read) {
        return context.computeOnClient(client -> read.apply(((PyundleMenuScreen) client.gui.screen()).data()));
    }

    /** Waits for the open menu's data to show the change, on the same screen. */
    private void follow(ClientGameTestContext context, String what, java.util.function.Predicate<MenuData> test, int ticks) {
        PyundleMenuScreen screen = context.computeOnClient(client -> client.gui.screen() instanceof PyundleMenuScreen s ? s : null);
        int waited = 0;
        while (waited < ticks && !context.computeOnClient(client -> client.gui.screen() instanceof PyundleMenuScreen s && test.test(s.data()))) {
            context.waitTicks(2);
            waited += 2;
        }
        boolean ok = context.computeOnClient(client -> client.gui.screen() instanceof PyundleMenuScreen s && test.test(s.data()));
        boolean same = context.computeOnClient(client -> client.gui.screen() == screen);
        System.out.println("[MenuTabsLiveTest] " + (ok && same ? "ok" : "FAIL") + ": " + what + " (" + waited + " ticks)");
        if (!ok) {
            failures.add(what + ": not shown within " + ticks / 20 + " s");
        } else if (!same) {
            failures.add(what + ": the menu was reopened");
        }
    }

    private static void cmd(ClientGameTestContext context, String command) {
        context.runOnClient(client -> client.getConnection().sendCommand(command));
        context.waitTicks(4);
    }
}
