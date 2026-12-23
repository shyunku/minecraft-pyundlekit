package dev.shyunku.pyundlekit.gametest;

import dev.shyunku.pyundlekit.client.SocialHud;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.resolver.ServerAddress;

/**
 * The in-world friend marker hides only while the friend can really be seen: in the open and behind glass
 * it hides, behind a stone wall or under the floor it stays. Needs the TestBot "Minsu" as a friend (the
 * social live test makes them friends). Then the three stages: near (12 blocks), vanilla draws the name
 * tag and our marker is gone; far but in sight (80 blocks), name + distance without the dot; behind a
 * stone wall, from 8 blocks on, the dot too. Runs only when PYUNDLE_SIGHT_LIVE (host:port) is
 * set; dev user op.
 */
public final class SightLiveTest implements FabricClientGameTest {
    private static final String BOT = "Minsu";
    private final List<String> failures = new ArrayList<>();

    @Override
    public void runTest(ClientGameTestContext context) {
        String address = System.getenv("PYUNDLE_SIGHT_LIVE");
        if (address == null || address.isBlank()) {
            return;
        }
        context.runOnClient(client -> ConnectScreen.startConnecting(new TitleScreen(), client, ServerAddress.parseString(address),
            new ServerData("pyundle-test", address, ServerData.Type.OTHER), false, null));
        context.waitFor(client -> client.player != null && client.level != null, 20 * 60);
        context.waitTicks(40);
        context.setScreen(() -> null);
        cmd(context, "gamemode creative");
        cmd(context, "fill 40 -60 30 52 -55 50 air");
        cmd(context, "tp @s 46 -60 32 0 0");
        cmd(context, "tp " + BOT + " 46 -60 44 180 0");
        context.waitFor(client -> !botId(client).isEmpty()
            && SocialHud.people().stream().anyMatch(p -> p.uuid().equals(botId(client)) && p.friend()), 20 * 20);

        expect(context, "open ground", true);
        cmd(context, "fill 43 -60 38 49 -56 38 minecraft:stone");
        expect(context, "behind a stone wall", false);
        cmd(context, "fill 43 -60 38 49 -56 38 minecraft:glass");
        expect(context, "behind glass", true);
        cmd(context, "fill 43 -60 38 49 -56 38 minecraft:glass_pane");
        expect(context, "behind glass panes", true);
        cmd(context, "fill 43 -60 38 49 -56 38 air");
        cmd(context, "fill 46 -63 44 46 -62 44 air");
        cmd(context, "tp " + BOT + " 46 -63 44 180 0");
        expect(context, "under the floor", false);
        cmd(context, "tp " + BOT + " 46 -60 44 180 0");
        cmd(context, "fill 46 -63 44 46 -62 44 minecraft:dirt");
        expect(context, "back in the open", true);

        // the three stages
        stage(context, "12 blocks in the open: vanilla name tag, no marker", 3);
        cmd(context, "tp " + BOT + " 46 -60 112 180 0");
        stage(context, "80 blocks in the open: name and distance, no dot", 2);
        context.takeScreenshot("marker-stage2");
        LabelShots.shoot(context, "marker", () -> SocialHud.lastMarkerBox);
        cmd(context, "fill 43 -60 100 49 -56 100 minecraft:stone");
        stage(context, "80 blocks behind stone: dot, name and distance", 1);
        context.takeScreenshot("marker-stage1");
        cmd(context, "fill 43 -60 100 49 -56 100 air");
        cmd(context, "tp " + BOT + " 46 -60 44 180 0");
        stage(context, "back near: vanilla name tag again", 3);
        context.takeScreenshot("marker-stage3");
        cmd(context, "fill 43 -60 36 49 -56 36 minecraft:stone");
        stage(context, "12 blocks behind stone: the marker instead of vanilla's faint tag", 1);
        context.takeScreenshot("marker-near-behind");
        cmd(context, "tp " + BOT + " 46 -60 39 180 0");
        stage(context, "7 blocks behind stone: vanilla name tag", 3);
        context.takeScreenshot("marker-close-behind");
        cmd(context, "fill 43 -60 36 49 -56 36 air");
        cmd(context, "tp " + BOT + " 46 -60 44 180 0");

        context.runOnClient(Minecraft::disconnectWithProgressScreen);
        context.waitFor(client -> client.level == null, 20 * 20);
        context.setScreen(TitleScreen::new);
        if (!failures.isEmpty()) {
            throw new AssertionError("friend marker sight checks failed:\n" + String.join("\n", failures));
        }
    }

    private void expect(ClientGameTestContext context, String where, boolean seen) {
        context.waitTicks(30);
        boolean actual = context.computeOnClient(client -> SocialHud.testInSight(botId(client)));
        System.out.println("[SightLiveTest] " + where + ": seen=" + actual);
        if (actual != seen) {
            failures.add(where + ": expected seen=" + seen + " but was " + actual);
        }
    }

    private void stage(ClientGameTestContext context, String where, int expected) {
        context.waitTicks(30);
        int actual = context.computeOnClient(client -> SocialHud.testVanillaNameTag(botId(client)) ? 3 : SocialHud.testInSight(botId(client)) ? 2 : 1);
        System.out.println("[SightLiveTest] " + where + ": stage " + actual);
        if (actual != expected) {
            failures.add(where + ": expected stage " + expected + " but was " + actual);
        }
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
