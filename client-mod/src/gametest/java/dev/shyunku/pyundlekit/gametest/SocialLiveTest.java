package dev.shyunku.pyundlekit.gametest;

import com.google.gson.JsonObject;
import dev.shyunku.pyundlekit.client.PyundleKitClient;
import dev.shyunku.pyundlekit.client.PyundleMenuScreen;
import dev.shyunku.pyundlekit.client.SocialHud;
import java.util.function.Consumer;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.world.inventory.ContainerInput;

/**
 * 0.4.0 join + trade scenes against the local test server with a second client (TestBot "Minsu")
 * already online. Runs only when PYUNDLE_SOCIAL_LIVE (host:port) is set; the dev user must be op.
 * Every scene is captured even when an earlier one failed, so one bad step does not hide the rest.
 */
public final class SocialLiveTest implements FabricClientGameTest {
    private static final String BOT = "Minsu";

    @Override
    public void runTest(ClientGameTestContext context) {
        String address = System.getenv("PYUNDLE_SOCIAL_LIVE");
        if (address == null || address.isBlank()) {
            return;
        }
        context.runOnClient(client -> client.options.getSoundSourceOptionInstance(net.minecraft.sounds.SoundSource.MASTER).set(0.0));
        context.getInput().resizeWindow(1280, 720);
        context.runOnClient(client -> ConnectScreen.startConnecting(new TitleScreen(), client, ServerAddress.parseString(address),
            new ServerData("pyundle-test", address, ServerData.Type.OTHER), false, null));
        context.waitFor(client -> client.player != null && client.level != null, 20 * 60);
        context.waitTicks(40);
        context.setScreen(() -> null);
        cmd(context, "gamemode creative");
        cmd(context, "time set day");
        cmd(context, "weather clear");
        cmd(context, "gamerule advance_time false");
        cmd(context, "clear");
        cmd(context, "give @s minecraft:diamond 5");
        cmd(context, "give @s minecraft:oak_log 32");
        cmd(context, "give " + BOT + " minecraft:iron_ingot 20");
        cmd(context, "give " + BOT + " minecraft:bread 16");
        cmd(context, "tp @s 0 -60 0 0 0");
        cmd(context, "tp " + BOT + " 0 -60 4 180 0");
        context.waitFor(client -> botVisible(client), 20 * 20);
        context.waitTicks(60);

        // meeting someone for the first time: toast + chat line
        scene(context, "01-meet-toast", 10, c -> { });

        // friend request; the bot accepts
        send(context, "friend", "request");
        context.waitTicks(60);
        scene(context, "02-friend-accepted-toast", 0, c -> { });
        // M while the card shows: opens its tab and the card is gone (not kept in the recent list)
        context.getInput().pressKey(PyundleKitClient.openMenuKey());
        context.waitTicks(30);
        scene(context, "03-m-opens-friends", 0, c -> { });
        context.setScreen(() -> null);

        // the bot 200 blocks away, a bit to the right: strip arrow + name
        cmd(context, "tp " + BOT + " -40 -60 200");
        context.waitTicks(40);
        scene(context, "04-strip-far-friend", 0, c -> { });
        cmd(context, "tp " + BOT + " 1500 -60 -400");
        context.waitTicks(40);
        scene(context, "05-strip-out-of-view", 0, c -> { });
        // closer: name and distance over the head on screen
        cmd(context, "tp " + BOT + " -6 -60 30");
        context.waitTicks(60);
        scene(context, "06-marker-near", 0, c -> { });

        // waypoints: save two, guide to one, send one to the bot
        cmd(context, "tp @s 0 -60 0 0 0");
        sendWp(context, "save", "name", "집");
        cmd(context, "tp @s 120 -60 -340 0 0");
        sendWp(context, "save", "name", "용암 호수");
        cmd(context, "tp @s 0 -60 0 0 0");
        context.waitTicks(20);
        context.runOnClient(c -> PyundleKitClient.requestMenu("coords"));
        context.waitTicks(30);
        long[] lastWp = {0};
        context.runOnClient(client -> {
            if (client.gui.screen() instanceof PyundleMenuScreen screen && !screen.data().social().waypoints().isEmpty()) {
                lastWp[0] = screen.data().social().waypoints().stream()
                    .filter(p -> !"집".equals(p.name())).findFirst().map(p -> p.id()).orElse(0L);
            }
        });
        if (lastWp[0] > 0) {
            sendWp(context, "nav", "id", String.valueOf(lastWp[0]));
            context.waitTicks(20);
        }
        scene(context, "07-menu-coords", 0, c -> { });
        context.setScreen(() -> null);
        context.waitTicks(20);
        scene(context, "08-strip-nav-flag", 0, c -> { });
        if (lastWp[0] > 0) {
            sendWp(context, "nav", "id", "0");
        }

        // aim menu: the bot right in front, hold Shift (away from spawn, where someone else may be standing)
        cmd(context, "tp " + BOT + " 20 -60 -17 180 0");
        cmd(context, "tp @s 20 -60 -20 0 0");
        context.waitTicks(80);
        context.getInput().holdKey(options -> options.keyShift);
        context.waitTicks(10);
        scene(context, "09-aim-menu", 0, c -> { });
        String[] header = {""};
        context.runOnClient(client -> header[0] = dev.shyunku.pyundlekit.client.SocialHud.aimHeader());
        if (!header[0].startsWith("김민수 ")) {
            throw new AssertionError("aim menu should show the bot's display name 김민수, got: " + header[0]);
        }
        context.getInput().releaseKey(options -> options.keyShift);

        // direct trade: I ask, the bot asks back (accepts), both put items in and confirm
        send(context, "trade", "request");
        boolean opened = waitFor(context, client -> client.gui.screen() instanceof AbstractContainerScreen<?> s
            && s.getTitle().getString().endsWith("와 거래"), 20 * 10);
        if (opened) {
            context.waitTicks(30);
            scene(context, "10-trade-open", 0, c -> { });
            // put my diamonds in (first non-empty player slot)
            context.runOnClient(client -> {
                if (client.gui.screen() instanceof AbstractContainerScreen<?> s) {
                    var menu = s.getMenu();
                    for (int slot = 54; slot < menu.slots.size(); slot++) {
                        if (!menu.getSlot(slot).getItem().isEmpty()) {
                            client.gameMode.handleContainerInput(menu.containerId, slot, 0, ContainerInput.QUICK_MOVE, client.player);
                            break;
                        }
                    }
                }
            });
            context.waitTicks(30);
            scene(context, "11-trade-both-placed", 0, c -> { });
            context.runOnClient(client -> {
                if (client.gui.screen() instanceof AbstractContainerScreen<?> s) {
                    client.gameMode.handleContainerInput(s.getMenu().containerId, 45, 0, ContainerInput.PICKUP, client.player);
                }
            });
            // only I confirmed: after 5 s the window is still open and the bot still shows not confirmed
            context.waitTicks(100);
            context.runOnClient(client -> {
                if (!(client.gui.screen() instanceof AbstractContainerScreen<?> s) || !s.getTitle().getString().endsWith("와 거래")) {
                    throw new AssertionError("trade finished with only one side confirmed");
                }
                if (net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(s.getMenu().getSlot(43).getItem().getItem()).getPath().equals("lime_dye")) {
                    throw new AssertionError("the partner shows confirmed without confirming");
                }
            });
            scene(context, "12-trade-one-side", 0, c -> { });
            // now the bot confirms on request, and the swap follows 3 s later
            context.runOnClient(client -> client.player.connection.sendChat("!확정"));
            context.waitTicks(40);
            scene(context, "12-trade-confirming", 0, c -> { });
            context.waitTicks(100);
            scene(context, "13-trade-done", 0, c -> { });
        }
        context.setScreen(() -> null);

        // market: the bot posts its first stack after a while; look and buy it
        context.waitTicks(200);
        cmd(context, "give @s minecraft:dirt 4");
        context.runOnClient(c -> PyundleKitClient.requestMenu("trade"));
        context.waitTicks(30);
        scene(context, "14-market", 0, c -> { });
        long[] offer = {0};
        context.runOnClient(client -> {
            if (client.gui.screen() instanceof PyundleMenuScreen screen) {
                screen.data().market().offers().stream().filter(o -> !o.mine()).findFirst().ifPresent(o -> offer[0] = o.id());
            }
        });
        if (offer[0] > 0) {
            context.runOnClient(client -> ((PyundleMenuScreen) client.gui.screen()).testOpenDialog("buy:" + offer[0]));
            context.waitTicks(5);
            scene(context, "15-market-buy-dialog", 0, c -> { });
            JsonObject buy = new JsonObject();
            buy.addProperty("t", "market");
            buy.addProperty("a", "buy");
            buy.addProperty("id", String.valueOf(offer[0]));
            buy.addProperty("refresh", "trade");
            context.runOnClient(client -> PyundleKitClient.send(buy));
            context.waitTicks(40);
            scene(context, "16-market-bought", 0, c -> { });
        }
        context.setScreen(() -> null);

        // home: recent notifications that ran out
        context.waitTicks(200);
        context.runOnClient(c -> PyundleKitClient.requestMenu("home"));
        context.waitTicks(30);
        scene(context, "17-home-recent", 0, c -> { });
        context.setScreen(() -> null);

        context.runOnClient(Minecraft::disconnectWithProgressScreen);
        context.waitFor(client -> client.level == null, 20 * 20);
        context.setScreen(TitleScreen::new);
    }

    private static boolean botVisible(Minecraft client) {
        return !botId(client).isEmpty() && SocialHud.people().stream().anyMatch(p -> p.uuid().equals(botId(client)));
    }

    private static String botUuid() {
        return botId(Minecraft.getInstance());
    }

    private static void cmd(ClientGameTestContext context, String command) {
        context.runOnClient(client -> client.getConnection().sendCommand(command));
        context.waitTicks(4);
    }

    private static void send(ClientGameTestContext context, String type, String action) {
        context.runOnClient(client -> {
            JsonObject message = new JsonObject();
            message.addProperty("t", type);
            message.addProperty("a", action);
            message.addProperty("target", botUuid());
            PyundleKitClient.send(message);
        });
    }

    private static void sendWp(ClientGameTestContext context, String action, String key, String value) {
        context.runOnClient(client -> {
            JsonObject message = new JsonObject();
            message.addProperty("t", "wp");
            message.addProperty("a", action);
            message.addProperty(key, value);
            message.addProperty("refresh", "coords");
            PyundleKitClient.send(message);
        });
        context.waitTicks(10);
    }

    private static boolean waitFor(ClientGameTestContext context, java.util.function.Predicate<Minecraft> check, int ticks) {
        for (int i = 0; i < ticks; i++) {
            boolean[] ok = {false};
            context.runOnClient(client -> ok[0] = check.test(client));
            if (ok[0]) {
                return true;
            }
            context.waitTicks(1);
        }
        return false;
    }

    private static void scene(ClientGameTestContext context, String name, int wait, Consumer<Minecraft> before) {
        context.runOnClient(before::accept);
        if (wait > 0) {
            context.waitTicks(wait);
        }
        context.takeScreenshot("social-" + name);
    }

    /** The bot by its account name; its display name may be anything (e.g. Korean). */
    private static String botId(Minecraft client) {
        var info = client.getConnection() == null ? null : client.getConnection().getPlayerInfoIgnoreCase(BOT);
        return info == null ? "" : info.getProfile().id().toString();
    }
}
