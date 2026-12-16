package dev.shyunku.pyundlekit.gametest;

import dev.shyunku.pyundlekit.client.AchievementToast;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.resolver.ServerAddress;

/**
 * My own unlocks show as top-right cards: a first vote on the TestBot "Minsu" unlocks "한 표 행사" through the
 * server, then two more cards are added at once to check stacking. Runs only when PYUNDLE_ACH_LIVE (host:port)
 * is set and vote_cast_1, the vote_cast stat and today's votes were deleted from the test databases first.
 */
public final class AchievementToastLiveTest implements FabricClientGameTest {
    @Override
    public void runTest(ClientGameTestContext context) {
        String address = System.getenv("PYUNDLE_ACH_LIVE");
        if (address == null || address.isBlank()) {
            return;
        }
        context.runOnClient(client -> ConnectScreen.startConnecting(new TitleScreen(), client, ServerAddress.parseString(address),
            new ServerData("pyundle-test", address, ServerData.Type.OTHER), false, null));
        context.waitFor(client -> client.player != null && client.level != null, 20 * 60);
        context.waitTicks(40);
        context.setScreen(() -> null);
        cmd(context, "gamemode survival");
        // Achievements only count for players who join in survival, so join again.
        context.runOnClient(Minecraft::disconnectWithProgressScreen);
        context.waitFor(client -> client.level == null, 20 * 20);
        context.runOnClient(client -> ConnectScreen.startConnecting(new TitleScreen(), client, ServerAddress.parseString(address),
            new ServerData("pyundle-test", address, ServerData.Type.OTHER), false, null));
        context.waitFor(client -> client.player != null && client.level != null, 20 * 60);
        context.waitTicks(40);
        context.setScreen(() -> null);
        context.waitFor(client -> client.getConnection().getPlayerInfoIgnoreCase("Minsu") != null, 20 * 20);
        int before = context.computeOnClient(client -> AchievementToast.testShown());
        // Server path: the first vote unlocks "한 표 행사" (a server first after the test reset).
        context.runOnClient(client -> {
            com.google.gson.JsonObject vote = new com.google.gson.JsonObject();
            vote.addProperty("t", "vote");
            vote.addProperty("target", client.getConnection().getPlayerInfoIgnoreCase("Minsu").getProfile().id().toString());
            vote.addProperty("v", 1);
            dev.shyunku.pyundlekit.client.PyundleKitClient.send(vote);
        });
        context.waitTicks(20);
        int fromServer = context.computeOnClient(client -> AchievementToast.testShown()) - before;
        // Two more at once (client side), to see the cards stack like vanilla.
        context.runOnClient(client -> {
            AchievementToast.handle(com.google.gson.JsonParser.parseString(
                "{\"t\":\"achievement\",\"icon\":\"minecraft:camel_spawn_egg\",\"name\":\"낙타가 무겁다는데요?\",\"order\":3,\"first\":false}").getAsJsonObject());
            AchievementToast.handle(com.google.gson.JsonParser.parseString(
                "{\"t\":\"achievement\",\"icon\":\"minecraft:ghast_tear\",\"name\":\"아주 긴 업적 이름이 들어가면 어떻게 보이는지 확인하는 업적\",\"order\":12,\"first\":false}").getAsJsonObject());
        });
        context.waitTicks(30);
        context.takeScreenshot("achievement-toasts");
        int shown = context.computeOnClient(client -> AchievementToast.testShown()) - before;
        System.out.println("[AchievementToastLiveTest] from server=" + fromServer + " cards shown=" + shown);

        cmd(context, "gamemode creative");
        context.runOnClient(Minecraft::disconnectWithProgressScreen);
        context.waitFor(client -> client.level == null, 20 * 20);
        context.setScreen(TitleScreen::new);
        if (fromServer != 1 || shown != 3) {
            throw new AssertionError("expected 1 card from the server and 3 in all, got " + fromServer + " and " + shown);
        }
    }

    private static void cmd(ClientGameTestContext context, String command) {
        context.runOnClient(client -> client.getConnection().sendCommand(command));
        context.waitTicks(4);
    }
}
