package dev.shyunku.pyundlekit.gametest;

import com.google.gson.JsonObject;
import dev.shyunku.pyundlekit.client.Pings;
import dev.shyunku.pyundlekit.client.PyundleKitClient;
import dev.shyunku.pyundlekit.client.SocialHud;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.world.phys.Vec3;

/**
 * #33 pings with the TestBot "Minsu" (a friend; the social live test makes them friends). The bot pings
 * where it looks when "!핑" is said: the floor, a ceiling, a wall and water arrive here with the right
 * spot and face; looking at the sky (nothing within 128 blocks) sends nothing; a new ping replaces the
 * old one; a second ping within half a second is dropped; after unfriending nothing arrives. My own ping
 * shows at once as "나". Runs only when PYUNDLE_PING_LIVE (host:port) is set; dev user op, flat world.
 */
public final class PingLiveTest implements FabricClientGameTest {
    private static final String BOT = "Minsu";
    private final List<String> failures = new ArrayList<>();

    @Override
    public void runTest(ClientGameTestContext context) {
        String address = System.getenv("PYUNDLE_PING_LIVE");
        if (address == null || address.isBlank()) {
            return;
        }
        context.runOnClient(client -> ConnectScreen.startConnecting(new TitleScreen(), client, ServerAddress.parseString(address),
            new ServerData("pyundle-test", address, ServerData.Type.OTHER), false, null));
        context.waitFor(client -> client.player != null && client.level != null, 20 * 60);
        context.waitTicks(40);
        context.setScreen(() -> null);
        cmd(context, "gamemode creative");
        cmd(context, "fill 60 -60 26 80 -50 50 air");
        cmd(context, "fill 60 -61 26 80 -61 50 minecraft:grass_block");
        // a ceiling over z 36..44, a wall at z 47, a pool at x 76..78
        cmd(context, "fill 64 -56 36 74 -56 44 minecraft:stone");
        cmd(context, "fill 64 -60 47 74 -57 47 minecraft:stone");
        cmd(context, "fill 76 -61 36 78 -61 40 minecraft:water");
        cmd(context, "tp @s 63.5 -60 29.5 facing 72 -58 42");
        context.waitFor(client -> !botId(client).isEmpty()
            && SocialHud.people().stream().anyMatch(p -> p.uuid().equals(botId(client)) && p.friend()), 20 * 30);

        Pings.Ping floor = botPing(context, "70 -60 32", "70 -61 40", null);
        expect(floor != null && near(floor.at().y, -60) && floor.normal().y == 1, "floor: on the top face, normal up: " + floor);
        shot(context, "ping-floor");

        Pings.Ping ceiling = botPing(context, "70 -60 32", "69.5 -56 40", floor);
        expect(ceiling != null && near(ceiling.at().y, -56) && ceiling.normal().y == -1, "ceiling: on the bottom face, normal down: " + ceiling);
        expect(context.computeOnClient(client -> Pings.active().size()) == 1, "one ping per person: the ceiling replaced the floor");
        shot(context, "ping-ceiling");

        Pings.Ping wall = botPing(context, "70 -60 32", "71.5 -58.5 47", ceiling);
        expect(wall != null && near(wall.at().z, 47) && wall.normal().z == -1, "wall: on its north face, normal -Z: " + wall);
        shot(context, "ping-wall");

        // facing an explicit angle: /tp ... facing aims from the feet, not the eyes
        Pings.Ping water = botPing(context, "77.5 -60 33 0 19", null, wall);
        expect(water != null && water.at().y > -61 && water.at().y < -60.05 && water.at().z > 36 && water.at().z < 41 && water.normal().y == 1,
            "water: on the water surface, normal up: " + water);
        shot(context, "ping-water");

        // the sky: nothing within 128 blocks, no ping
        cmd(context, "tp " + BOT + " 70 -60 30 0 -90");
        context.waitTicks(10);
        say(context, "!핑");
        context.waitTicks(30);
        Pings.Ping after = current(context);
        expect(after != null && after.start() == water.start(), "the sky: no ping sent");

        // twice within half a second: the second is dropped (the bot's own limit, the server's is unit tested)
        context.waitTicks(12);
        cmd(context, "tp " + BOT + " 70 -60 32 facing 70 -61 40");
        context.waitTicks(10);
        say(context, "!핑");
        cmd(context, "tp " + BOT + " 70 -60 32 facing 71.5 -58.5 47");
        say(context, "!핑");
        context.waitTicks(30);
        Pings.Ping dropped = current(context);
        expect(dropped != null && dropped.start() > water.start() && dropped.normal().y == 1,
            "a ping within half a second of the last is dropped (the floor stays, not the wall): " + dropped);

        // my own ping through the real mouse input: Left Alt held + left click, on a grass block straight down
        cmd(context, "tp @s 63.5 -60 29.5 0 90");
        context.waitTicks(10);
        boolean grabbed = context.computeOnClient(client -> client.mouseHandler.isMouseGrabbed());
        System.out.println("[PingLiveTest] mouse grabbed: " + grabbed);
        context.getInput().holdKey(InputConstants.KEY_LALT);
        context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
        context.getInput().releaseKey(InputConstants.KEY_LALT);
        context.waitTicks(5);
        Pings.Ping mine = context.computeOnClient(client -> Pings.active().get(client.player.getUUID().toString()));
        expect(mine != null && "나".equals(mine.name()) && mine.normal().y == 1, "Alt + left click pings, my own ping shows as 나: " + mine);
        boolean grass = context.computeOnClient(client -> client.level.getBlockState(new net.minecraft.core.BlockPos(63, -61, 29))
            .is(net.minecraft.world.level.block.Blocks.GRASS_BLOCK));
        expect(grass, "Alt + left click does not break the block (creative)");
        // a plain left click is not a ping
        context.waitTicks(12);
        context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
        context.waitTicks(5);
        Pings.Ping plain = context.computeOnClient(client -> Pings.active().get(client.player.getUUID().toString()));
        expect(plain == null || mine != null && plain.start() == mine.start(), "a left click without Alt does not ping");
        cmd(context, "setblock 63 -61 29 minecraft:grass_block");

        // not friends: nothing arrives
        context.waitTicks(20);
        friend(context, "remove");
        context.waitFor(client -> SocialHud.people().stream().anyMatch(p -> p.uuid().equals(botId(client)) && !p.friend()), 20 * 10);
        context.waitTicks(10);
        Pings.Ping before = current(context);
        cmd(context, "tp " + BOT + " 70 -60 32 facing 70 -61 40");
        context.waitTicks(10);
        say(context, "!핑");
        context.waitTicks(30);
        Pings.Ping stranger = current(context);
        expect(stranger == null || before != null && stranger.start() == before.start(), "a non-friend's ping does not arrive: " + stranger);

        // friends again (the bot accepts requests by itself)
        friend(context, "request");
        context.waitFor(client -> SocialHud.people().stream().anyMatch(p -> p.uuid().equals(botId(client)) && p.friend()), 20 * 15);

        context.runOnClient(Minecraft::disconnectWithProgressScreen);
        context.waitFor(client -> client.level == null, 20 * 20);
        context.setScreen(TitleScreen::new);
        if (!failures.isEmpty()) {
            throw new AssertionError("ping checks failed:\n" + String.join("\n", failures));
        }
    }

    /** Puts the bot at {@code from} facing {@code target}, has it ping and waits for a ping newer than {@code last}. */
    private Pings.Ping botPing(ClientGameTestContext context, String from, String target, Pings.Ping last) {
        cmd(context, "tp " + BOT + " " + from + (target == null ? "" : " facing " + target));
        context.waitTicks(10);
        say(context, "!핑");
        long since = last == null ? 0 : last.start();
        for (int i = 0; i < 60; i++) {
            Pings.Ping ping = current(context);
            if (ping != null && ping.start() > since) {
                context.waitTicks(10);
                return ping;
            }
            context.waitTicks(1);
        }
        return null;
    }

    /** A screenshot without the command lines in chat. */
    private static void shot(ClientGameTestContext context, String name) {
        context.runOnClient(client -> client.gui.hud.getChat().clearMessages(false));
        context.waitTicks(2);
        context.takeScreenshot(name);
    }

    private static Pings.Ping current(ClientGameTestContext context) {
        return context.computeOnClient(client -> Pings.active().get(botId(client)));
    }

    private static boolean near(double a, double b) {
        return Math.abs(a - b) < 0.01;
    }

    private void expect(boolean ok, String what) {
        System.out.println("[PingLiveTest] " + (ok ? "ok" : "FAIL") + ": " + what);
        if (!ok) {
            failures.add(what);
        }
    }

    private static void friend(ClientGameTestContext context, String action) {
        context.runOnClient(client -> {
            JsonObject message = new JsonObject();
            message.addProperty("t", "friend");
            message.addProperty("a", action);
            message.addProperty("target", botId(client));
            PyundleKitClient.send(message);
        });
        context.waitTicks(10);
    }

    private static void say(ClientGameTestContext context, String text) {
        context.runOnClient(client -> client.getConnection().sendCommand("say " + text));
        context.waitTicks(4);
    }

    private static void cmd(ClientGameTestContext context, String command) {
        context.runOnClient(client -> client.getConnection().sendCommand(command));
        context.waitTicks(4);
    }

    private static String botId(Minecraft client) {
        var info = client.getConnection() == null ? null : client.getConnection().getPlayerInfoIgnoreCase(BOT);
        return info == null ? "" : info.getProfile().id().toString();
    }
}
