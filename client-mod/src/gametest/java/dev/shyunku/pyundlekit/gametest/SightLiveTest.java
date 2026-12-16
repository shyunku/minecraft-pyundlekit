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
 * social live test makes them friends). Runs only when PYUNDLE_SIGHT_LIVE (host:port) is set; dev user op.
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

    private static void cmd(ClientGameTestContext context, String command) {
        context.runOnClient(client -> client.getConnection().sendCommand(command));
        context.waitTicks(4);
    }

    private static String botId(Minecraft client) {
        var info = client.getConnection() == null ? null : client.getConnection().getPlayerInfoIgnoreCase(BOT);
        return info == null ? "" : info.getProfile().id().toString();
    }
}
