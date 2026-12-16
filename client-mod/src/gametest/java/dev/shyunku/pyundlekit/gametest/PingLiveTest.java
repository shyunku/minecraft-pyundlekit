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
 * old one; quick pings in a row all arrive; a ping on a pig follows the pig with its outline in the bot's
 * color; after unfriending nothing arrives. My own pings: Alt + left click on the floor and on a pig, a
 * ping at my feet costs no more to draw than a far one, walking shakes the projection with the view
 * bobbing, and the 8 per 30 s limit and the double-click guard. Runs only when PYUNDLE_PING_LIVE
 * (host:port) is set; dev user op, flat world.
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
        cmd(context, "kill @e[type=minecraft:pig,distance=..40]");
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

        // two pings a fifth of a second apart: both go through, the second (the wall) stays
        cmd(context, "tp " + BOT + " 70 -60 32 facing 70 -61 40");
        context.waitTicks(10);
        say(context, "!핑");
        cmd(context, "tp " + BOT + " 70 -60 32 facing 71.5 -58.5 47");
        say(context, "!핑");
        context.waitTicks(30);
        Pings.Ping quick = current(context);
        expect(quick != null && quick.start() > water.start() && quick.normal().z == -1,
            "two quick pings both go through (the wall replaced the floor): " + quick);

        // the bot pings a pig: the ping follows the pig, which glows in the bot's color
        cmd(context, "kill @e[type=minecraft:pig,distance=..40]");
        cmd(context, "summon minecraft:pig 70 -60 38 {NoAI:1b,Silent:1b}");
        context.waitTicks(20);
        // a fifth bot ping in the server's 29 s window, under its limit of 8
        Pings.Ping onPig = botPing(context, "70 -60 32 0 15", null, quick);
        String pigId = context.computeOnClient(client -> pig(client) == null ? "" : pig(client).getUUID().toString());
        expect(onPig != null && onPig.entity() != null && onPig.entity().toString().equals(pigId), "the bot's ping is on the pig: " + onPig);
        expect(onPig != null && Math.abs(onPig.at().y - (-60 + 0.9)) < 0.05, "the server sends the top of the pig as the spot: " + onPig);
        boolean glows = context.computeOnClient(client -> pig(client) != null
            && Pings.outlineColor(pig(client)) == (0xFF000000 | SocialHud.colorOf(botId(client)))
            && client.shouldEntityAppearGlowing(pig(client)));
        expect(glows, "the pinged pig glows in the bot's color");
        shot(context, "ping-pig");
        cmd(context, "tp @e[type=minecraft:pig,x=70,y=-60,z=38,distance=..2] 66 -60 36");
        context.waitTicks(15);
        double[] follow = context.computeOnClient(client -> {
            Pings.Ping ping = Pings.active().get(botId(client));
            return ping == null || pig(client) == null ? null : new double[] {pig(client).getX(), pig(client).getZ(), Pings.shownAt(ping).x, Pings.shownAt(ping).z};
        });
        expect(follow != null && Math.abs(follow[0] - 66.5) < 0.1 && Math.abs(follow[2] - follow[0]) < 0.05 && Math.abs(follow[3] - follow[1]) < 0.05,
            "the ping follows the moved pig: " + java.util.Arrays.toString(follow));
        shot(context, "ping-pig-moved");

        // the pig goes away (like a bee into its hive): the ping stays where the pig was last, not where it was pinged
        cmd(context, "kill @e[type=minecraft:pig,x=66,y=-60,z=36,distance=..2]");
        context.waitTicks(40);
        double[] gone = context.computeOnClient(client -> {
            Pings.Ping ping = Pings.active().get(botId(client));
            return ping == null ? null : new double[] {Pings.shownAt(ping).x, Pings.shownAt(ping).z, Pings.entityLoaded(ping) ? 1 : 0};
        });
        expect(gone != null && gone[2] == 0 && Math.abs(gone[0] - 66.5) < 0.1 && Math.abs(gone[1] - 36.5) < 0.1,
            "a ping whose entity is gone stays where the entity was last seen: " + java.util.Arrays.toString(gone));
        shot(context, "ping-pig-gone");
        cmd(context, "summon minecraft:pig 66.5 -60 36.5 {NoAI:1b,Silent:1b}");
        context.waitTicks(5);

        // an entity this client doesn't have: a location ping where the server saw it
        context.runOnClient(client -> {
            JsonObject message = new JsonObject();
            message.addProperty("t", "ping");
            message.addProperty("u", botId(client));
            message.addProperty("n", BOT);
            message.addProperty("x", 72.5);
            message.addProperty("y", -60.0);
            message.addProperty("z", 40.5);
            message.addProperty("nx", 0);
            message.addProperty("ny", 1);
            message.addProperty("nz", 0);
            message.addProperty("e", java.util.UUID.randomUUID().toString());
            Pings.handle(message);
        });
        context.waitTicks(5);
        Pings.Ping unknown = current(context);
        expect(unknown != null && unknown.entity() != null && !context.computeOnClient(client -> Pings.entityLoaded(unknown))
            && near(unknown.at().x, 72.5), "an entity not loaded here falls back to its spot: " + unknown);
        shot(context, "ping-entity-fallback");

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

        // a ping right at my feet costs no more to draw than one far away
        context.waitTicks(3);
        long feet = drawCost(context);
        cmd(context, "tp @s 63.5 -60 29.5 facing 72 -58 42");
        context.waitTicks(5);
        long far = drawCost(context);
        System.out.println("[PingLiveTest] draw cost at my feet " + feet / 1000 + " us, far " + far / 1000 + " us");
        expect(feet < 1_000_000, "a ping at my feet draws in under 1 ms (" + feet / 1000 + " us)");

        // walking: the ping's screen spot moves with the view bobbing, like the world does
        context.runOnClient(client -> client.options.bobView().set(true));
        Vec3 spot = context.computeOnClient(client -> Pings.active().get(client.player.getUUID().toString()).at());
        cmd(context, "tp @s 63.5 -60 26.5 0 30");
        context.waitTicks(5);
        context.getInput().holdKey(InputConstants.KEY_W);
        double maxBob = 0;
        for (int i = 0; i < 12; i++) {
            context.waitTicks(1);
            double[] at = context.computeOnClient(client -> Pings.screenOf(spot));
            if (at != null) {
                maxBob = Math.max(maxBob, Math.hypot(at[0] - at[2], at[1] - at[3]));
            }
        }
        context.takeScreenshot("ping-walking");
        context.getInput().releaseKey(InputConstants.KEY_W);
        System.out.println("[PingLiveTest] view bobbing shift while walking: " + maxBob + " px");
        expect(maxBob > 0.3, "while walking the ping is projected with the view bobbing (shift " + maxBob + " px)");

        // my own ping on the pig, through Alt + left click: on the pig, and the pig is not hit
        cmd(context, "tp @e[type=minecraft:pig,x=66,y=-60,z=36,distance=..2] 70 -60 38");
        cmd(context, "tp @s 70 -60 32 0 15");
        context.waitTicks(10);
        context.runOnClient(client -> Pings.clear());
        context.getInput().holdKey(InputConstants.KEY_LALT);
        context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
        context.getInput().releaseKey(InputConstants.KEY_LALT);
        context.waitTicks(5);
        Pings.Ping minePig = context.computeOnClient(client -> Pings.active().get(client.player.getUUID().toString()));
        String pigNow = context.computeOnClient(client -> pig(client) == null ? "" : pig(client).getUUID().toString());
        expect(minePig != null && minePig.entity() != null && minePig.entity().toString().equals(pigNow), "Alt + left click on the pig pings the pig: " + minePig);
        expect(!pigNow.isEmpty(), "the pig is still there (the click did not hit it)");
        shot(context, "ping-mine-pig");

        // the limit: a double click counts once; eight per 30 s, the ninth only clicks
        context.runOnClient(client -> Pings.clear());
        context.runOnClient(client -> {
            Pings.fire(client);
            Pings.fire(client);
        });
        long firstStart = context.computeOnClient(client -> Pings.active().get(client.player.getUUID().toString()).start());
        int fired = 1;
        long lastStart = firstStart;
        for (int i = 0; i < 8; i++) {
            context.waitTicks(3);
            context.runOnClient(Pings::fire);
            long start = context.computeOnClient(client -> Pings.active().get(client.player.getUUID().toString()).start());
            if (start != lastStart) {
                fired++;
                lastStart = start;
            }
        }
        expect(fired == Pings.WINDOW_MAX, "a double click counts once and 8 pings go through in 30 s, then no more: " + fired);
        long seconds = context.computeOnClient(client -> Pings.lastLimitSeconds);
        expect(seconds >= 27 && seconds <= 30, "the limit notice gives the seconds left (" + seconds + ")");

        // the name label at GUI scales 1 to 4 (my ping on the floor ahead)
        cmd(context, "tp @s 63.5 -60 29.5 0 20");
        context.waitTicks(5);
        LabelShots.shoot(context, "ping", () -> Pings.lastLabelBox, () -> {
            Pings.clear();
            Pings.fire(net.minecraft.client.Minecraft.getInstance());
        });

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

    /** The test pig: the pig nearest to the test spot (the flat world has wandering pigs of its own). */
    private static net.minecraft.world.entity.Entity pig(Minecraft client) {
        net.minecraft.world.entity.Entity best = null;
        double bestD = 10 * 10;
        for (var entity : client.level.entitiesForRendering()) {
            double d = entity.distanceToSqr(68, -60, 37);
            if (entity.getType() == net.minecraft.world.entity.EntityTypes.PIG && d < bestD) {
                best = entity;
                bestD = d;
            }
        }
        return best;
    }

    /** The longest of ten frames' ping drawing, in nanoseconds. */
    private static long drawCost(ClientGameTestContext context) {
        long max = 0;
        for (int i = 0; i < 10; i++) {
            context.waitTicks(1);
            max = Math.max(max, context.computeOnClient(client -> Pings.lastDrawNanos));
        }
        return max;
    }

    private static String botId(Minecraft client) {
        var info = client.getConnection() == null ? null : client.getConnection().getPlayerInfoIgnoreCase(BOT);
        return info == null ? "" : info.getProfile().id().toString();
    }
}
