package dev.shyunku.pyundlekit.gametest;

import com.google.gson.JsonObject;
import dev.shyunku.pyundlekit.client.ClientSettings;
import dev.shyunku.pyundlekit.client.MarketPostScreen;
import dev.shyunku.pyundlekit.client.Pings;
import dev.shyunku.pyundlekit.client.PyundleKitClient;
import dev.shyunku.pyundlekit.client.PyundleMenuScreen;
import dev.shyunku.pyundlekit.client.SocialHud;
import dev.shyunku.pyundlekit.client.Toasts;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.resolver.ServerAddress;

/**
 * Final QA of the menu (#47): a hit closes it and the next key press reopens the same tab, settings survive a restart
 * of the game, a friend who hides from me is gone from the screen with their pings, a coordinate someone sends arrives
 * and can be saved, the live menu fits at GUI scales 1 to 4 in three window sizes, and Korean typed through the input
 * method reaches the market search. Runs only when PYUNDLE_MENUQA_LIVE (host:port) is set; dev user op, and the server
 * needs the simulated player "Minsu" (/qabot mod Minsu {json} sends what its mod would send). Every failure is listed.
 */
public final class MenuQaLiveTest implements FabricClientGameTest {
    private static final String BOT = "Minsu";
    private final List<String> failures = new ArrayList<>();
    private ClientGameTestContext context;

    @Override
    public void runTest(ClientGameTestContext context) {
        String address = System.getenv("PYUNDLE_MENUQA_LIVE");
        if (address == null || address.isBlank()) {
            return;
        }
        this.context = context;
        context.runOnClient(client -> client.options.getSoundSourceOptionInstance(net.minecraft.sounds.SoundSource.MASTER).set(0.0));
        context.runOnClient(client -> {
            client.options.languageCode = "ko_kr";
            client.getLanguageManager().setSelected("ko_kr");
            client.reloadResourcePacks();
        });
        context.waitFor(client -> client.gui.overlay() == null && net.minecraft.network.chat.Component.translatable("item.minecraft.diamond").getString().equals("다이아몬드"), 20 * 60);
        context.getInput().resizeWindow(1280, 720);
        scale(2);
        context.runOnClient(client -> ConnectScreen.startConnecting(new TitleScreen(), client, ServerAddress.parseString(address),
            new ServerData("pyundle-test", address, ServerData.Type.OTHER), false, null));
        context.waitFor(client -> client.player != null && client.level != null, 20 * 60);
        context.waitTicks(40);
        context.setScreen(() -> null);
        command("gamemode survival");
        command("effect clear @s");
        command("tp @s 400 -60 400 0 0");
        command("tp " + BOT + " 400 -60 406 180 0");
        waitFor("the bot is here", client -> person(client) != null);
        context.waitTicks(60);
        context.runOnClient(client -> send("friend", "a", "request", "target", person(client).uuid()));
        waitFor("friends", client -> person(client) != null && person(client).friend());

        hit();
        settings();
        hiding();
        coordinates();
        sizes();
        market();

        context.setScreen(() -> null);
        context.runOnClient(Minecraft::disconnectWithProgressScreen);
        context.waitFor(client -> client.level == null, 20 * 20);
        context.setScreen(TitleScreen::new);
        if (!failures.isEmpty()) {
            throw new AssertionError("menu checks failed:\n" + String.join("\n", failures));
        }
    }

    private void hit() {
        for (String tab : List.of("coords", "friends", "trade:mine", "settings:hud")) {
            String name = tab.contains(":") ? tab.substring(0, tab.indexOf(':')) : tab;
            context.runOnClient(client -> Toasts.clear());
            context.runOnClient(client -> PyundleKitClient.requestMenu(tab));
            waitFor("menu opens at " + tab, client -> client.gui.screen() instanceof PyundleMenuScreen);
            context.waitTicks(5);
            command("damage @s 1");
            context.waitTicks(10);
            check("a hit closes the menu at " + tab, context.computeOnClient(client -> client.gui.screen() == null));
            context.setScreen(() -> null);
            context.runOnClient(client -> Toasts.clear());
            context.getInput().pressKey(PyundleKitClient.openMenuKey());
            waitFor("menu opens again after " + tab, client -> client.gui.screen() instanceof PyundleMenuScreen);
            String now = context.computeOnClient(client -> client.gui.screen() instanceof PyundleMenuScreen screen ? screen.testTab() : "(closed)");
            check("the same tab after a hit at " + tab + ", got " + now, now.startsWith(name));
            context.setScreen(() -> null);
            context.waitTicks(12);
        }
    }

    /** What a restart of the game does: the settings are read from the file again. */
    private void settings() {
        context.runOnClient(client -> {
            ClientSettings settings = ClientSettings.get();
            settings.compassStrip = false;
            settings.friendMarkers = false;
            settings.pingShow = false;
            settings.navArriveAlerts = false;
            settings.pingVolume = 15;
            settings.pingKey = "wheel";
            settings.menuSize = "small";
            settings.save();
            try {
                var field = ClientSettings.class.getDeclaredField("instance");
                field.setAccessible(true);
                field.set(null, null);
            } catch (ReflectiveOperationException exception) {
                throw new AssertionError(exception);
            }
            ClientSettings again = ClientSettings.get();
            check("settings are read back", again != settings && !again.compassStrip && !again.friendMarkers && !again.pingShow
                && !again.navArriveAlerts && again.pingVolume == 15 && again.pingKey.equals("wheel") && again.menuSize.equals("small") && again.navFlag);
        });
        context.waitTicks(5);
        context.takeScreenshot("menuqa-hud-off");
        context.runOnClient(client -> {
            ClientSettings settings = ClientSettings.get();
            settings.compassStrip = true;
            settings.friendMarkers = true;
            settings.pingShow = true;
            settings.navArriveAlerts = true;
            settings.pingVolume = 70;
            settings.pingKey = "alt";
            settings.menuSize = "auto";
            settings.save();
        });
        context.waitTicks(5);
        context.takeScreenshot("menuqa-hud-on");
    }

    private void hiding() {
        command("tp " + BOT + " 400 -60 406 0 40");
        context.waitTicks(20);
        check("a friend's place shows", context.computeOnClient(client -> person(client).hasPos()));
        context.runOnClient(client -> Pings.clear());
        chat("!핑");
        context.waitTicks(20);
        check("a friend's ping shows", context.computeOnClient(client -> Pings.active().containsKey(person(client).uuid())));
        bot("{\"t\":\"hide\",\"target\":\"" + me() + "\",\"hide\":true}");
        context.waitTicks(30);
        check("a friend who hides has no place", !context.computeOnClient(client -> person(client).hasPos()));
        context.runOnClient(client -> Pings.clear());
        chat("!핑");
        context.waitTicks(20);
        check("a friend who hides sends no ping", !context.computeOnClient(client -> Pings.active().containsKey(person(client).uuid())));
        bot("{\"t\":\"hide\",\"target\":\"" + me() + "\",\"hide\":false}");
        context.waitTicks(30);
        check("the place is back", context.computeOnClient(client -> person(client).hasPos()));
    }

    private void coordinates() {
        context.runOnClient(client -> Toasts.clear());
        int before = saved();
        context.setScreen(() -> null);
        bot("{\"t\":\"wp\",\"a\":\"save\",\"name\":\"큐에이 광산\"}");
        command("qabot sendwp " + BOT + " " + context.computeOnClient(client -> client.player.getGameProfile().name()));
        context.waitTicks(20);
        check("a notice about the sent coordinate", context.computeOnClient(client -> Toasts.queued().stream().anyMatch(t -> t.title().endsWith("님이 좌표를 보냄"))));
        context.takeScreenshot("menuqa-sent-coordinate");
        context.runOnClient(client -> Toasts.clear());
        context.runOnClient(client -> PyundleKitClient.requestMenu("coords"));
        waitFor("the menu", client -> client.gui.screen() instanceof PyundleMenuScreen);
        context.waitTicks(5);
        context.takeScreenshot("menuqa-received");
        long id = context.computeOnClient(client -> ((PyundleMenuScreen) client.gui.screen()).data().social().received().stream().mapToLong(p -> p.id()).max().orElse(0));
        check("it is in the received list", id > 0);
        context.runOnClient(client -> send("wp", "a", "accept", "id", String.valueOf(id)));
        context.waitTicks(10);
        context.setScreen(() -> null);
        int after = saved();
        check("accepting saves it: " + before + " -> " + after, after == before + 1);
        context.setScreen(() -> null);
    }

    private int saved() {
        context.setScreen(() -> null);
        context.runOnClient(client -> PyundleKitClient.requestMenu("coords"));
        waitFor("the menu", client -> client.gui.screen() instanceof PyundleMenuScreen);
        context.waitTicks(5);
        return context.computeOnClient(client -> ((PyundleMenuScreen) client.gui.screen()).data().social().waypoints().size());
    }

    /** The menu with the server's own data, and the market window, at every GUI scale. */
    private void sizes() {
        for (int[] size : new int[][] {{854, 480}, {1280, 720}, {1920, 1080}}) {
            context.getInput().resizeWindow(size[0], size[1]);
            for (int scale = 1; scale <= 4; scale++) {
                scale(scale);
                for (String tab : List.of("home", "friends", "party", "coords", "trade", "trade:mine", "trade:inbox", "achievements", "stats", "titles", "settings", "settings:hud",
                    "settings:alerts", "settings:voice", "admin")) {
                    context.runOnClient(client -> PyundleKitClient.requestMenu(tab));
                    waitFor("menu " + tab, client -> client.gui.screen() instanceof PyundleMenuScreen);
                    context.waitTicks(3);
                    String at = size[0] + "x" + size[1] + " scale " + scale + " " + tab;
                    context.runOnClient(client -> {
                        if (client.gui.screen() instanceof PyundleMenuScreen screen) {
                            screen.layoutProblems().forEach(problem -> failures.add(at + ": " + problem));
                        }
                    });
                    if (size[0] == 1280 && scale == 2 || tab.equals("home") || tab.equals("coords")) {
                        context.takeScreenshot("menuqa-" + size[0] + "-" + scale + "-" + tab.replace(':', '-'));
                    }
                    context.setScreen(() -> null);
                }
            }
        }
        context.getInput().resizeWindow(1280, 720);
        scale(2);
    }

    /** Text the way the system's input method sends it: unfinished syllables first, then the finished one. */
    private void market() {
        context.runOnClient(client -> {
            JsonObject message = new JsonObject();
            message.addProperty("t", "market");
            message.addProperty("a", "open");
            PyundleKitClient.send(message);
        });
        waitFor("the market window", client -> client.gui.screen() instanceof MarketPostScreen);
        context.waitTicks(5);
        int[] at = context.computeOnClient(client -> ((MarketPostScreen) client.gui.screen()).testPlace("search", 0));
        context.getInput().setCursorPos(at[0] * 2, at[1] * 2);
        context.waitTicks(1);
        context.getInput().pressMouse(com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_LEFT);
        context.waitTicks(3);
        int all = list();
        for (String text : List.of("ㅊ", "처", "철")) {
            compose(text);
        }
        context.takeScreenshot("menuqa-market-composing");
        int during = list();
        context.runOnClient(client -> client.keyboardHandler.textInput(client.getWindow().handle(), "철"));
        context.waitTicks(3);
        int found = list();
        check("a syllable being written does not break the list: " + during + " of " + all, during > 0);
        check("the finished syllable searches: " + found + " of " + all, found > 0 && found < all);
        context.runOnClient(client -> client.keyboardHandler.textInput(client.getWindow().handle(), " 주괴"));
        context.waitTicks(3);
        check("'철 주괴' finds the iron ingot, " + list() + " found", context.computeOnClient(client ->
            ((MarketPostScreen) client.gui.screen()).testList().stream().anyMatch(line -> line.startsWith("minecraft:iron_ingot "))));
        check("the window is still open", context.computeOnClient(client -> client.gui.screen() instanceof MarketPostScreen));
        context.takeScreenshot("menuqa-market-search");
        context.runOnClient(client -> client.player.closeContainer());
    }

    private void compose(String text) {
        context.runOnClient(client -> client.keyboardHandler.textEditing(client.getWindow().handle(), new net.minecraft.client.input.PreeditEvent(text, text.length(), List.of(text), 0)));
        context.waitTicks(2);
    }

    private int list() {
        return context.computeOnClient(client -> ((MarketPostScreen) client.gui.screen()).testList().size());
    }

    // ---------------------------------------------------------------- helpers

    private void scale(int scale) {
        context.runOnClient(client -> {
            client.options.guiScale().set(scale);
            client.resizeGui();
        });
        context.waitTicks(2);
    }

    private static SocialHud.Person person(Minecraft client) {
        var info = client.getConnection() == null ? null : client.getConnection().getPlayerInfoIgnoreCase(BOT);
        return info == null ? null : SocialHud.people().stream().filter(p -> p.uuid().equals(info.getProfile().id().toString())).findFirst().orElse(null);
    }

    private String me() {
        return context.computeOnClient(client -> client.player.getUUID().toString());
    }

    private void bot(String json) {
        command("qabot mod " + BOT + " " + json);
        context.waitTicks(5);
    }

    private void chat(String text) {
        context.runOnClient(client -> client.player.connection.sendChat(text));
    }

    private void command(String command) {
        context.runOnClient(client -> client.getConnection().sendCommand(command));
        context.waitTicks(3);
    }

    private static void send(String type, String... pairs) {
        JsonObject message = new JsonObject();
        message.addProperty("t", type);
        for (int i = 0; i < pairs.length; i += 2) {
            message.addProperty(pairs[i], pairs[i + 1]);
        }
        PyundleKitClient.send(message);
    }

    private void waitFor(String what, Predicate<Minecraft> test) {
        try {
            context.waitFor(test::test, 20 * 15);
        } catch (AssertionError error) {
            throw new AssertionError(what + " (so far " + failures + ")", error);
        }
    }

    private void check(String what, boolean ok) {
        System.out.println("[MenuQaLiveTest] " + (ok ? "PASS " : "FAIL ") + what);
        if (!ok) {
            failures.add(what);
        }
    }
}
