package dev.shyunku.pyundlekit.gametest;

import com.google.gson.JsonObject;
import dev.shyunku.pyundlekit.client.MenuData;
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
 * Reputation limits with the TestBot "Minsu" (met earlier): a 👍 goes through, a second vote on the same
 * person the same day is refused, and the daily 👎 count shows. Runs only when PYUNDLE_VOTE_LIVE (host:port)
 * is set and nobody has voted on the bot today (clear today's votes in the test database first).
 */
public final class VoteLiveTest implements FabricClientGameTest {
    private static final String BOT = "Minsu";

    @Override
    public void runTest(ClientGameTestContext context) {
        String address = System.getenv("PYUNDLE_VOTE_LIVE");
        if (address == null || address.isBlank()) {
            return;
        }
        context.runOnClient(client -> ConnectScreen.startConnecting(new TitleScreen(), client, ServerAddress.parseString(address),
            new ServerData("pyundle-test", address, ServerData.Type.OTHER), false, null));
        context.waitFor(client -> client.player != null && client.level != null, 20 * 60);
        context.waitTicks(40);
        context.setScreen(() -> null);
        context.waitFor(client -> !botId(client).isEmpty(), 20 * 20);

        context.runOnClient(client -> PyundleKitClient.requestMenu("friends"));
        context.waitFor(client -> client.gui.screen() instanceof PyundleMenuScreen, 20 * 10);
        context.waitTicks(10);
        MenuData.Person before = bot(context);
        int dislikes = context.computeOnClient(client -> ((PyundleMenuScreen) client.gui.screen()).data().social().dislikesLeft());
        check(before != null && before.voteAt() == 0, "the bot can be voted on before voting: " + before);
        check(dislikes == 3, "three dislikes left at the start of the day, got " + dislikes);

        vote(context, 1);
        MenuData.Person after = bot(context);
        check(after != null && after.voteAt() > 0, "after a like the same person is locked until tomorrow: " + after);
        int rep = after == null ? 0 : after.rep();

        vote(context, -1);
        MenuData.Person again = bot(context);
        int dislikesAfter = context.computeOnClient(client -> ((PyundleMenuScreen) client.gui.screen()).data().social().dislikesLeft());
        check(again != null && again.rep() == rep, "a second vote on the same person the same day is refused (rep " + rep + " -> "
            + (again == null ? "?" : again.rep()) + ")");
        check(dislikesAfter == 3, "a refused dislike does not use one up, got " + dislikesAfter);

        context.setScreen(() -> null);
        context.runOnClient(Minecraft::disconnectWithProgressScreen);
        context.waitFor(client -> client.level == null, 20 * 20);
        context.setScreen(TitleScreen::new);
    }

    private static void vote(ClientGameTestContext context, int value) {
        context.runOnClient(client -> {
            JsonObject message = new JsonObject();
            message.addProperty("t", "vote");
            message.addProperty("target", botId(client));
            message.addProperty("v", value);
            message.addProperty("refresh", "friends");
            PyundleKitClient.send(message);
        });
        context.waitTicks(20);
    }

    private static MenuData.Person bot(ClientGameTestContext context) {
        return context.computeOnClient(client -> {
            MenuData.Social social = ((PyundleMenuScreen) client.gui.screen()).data().social();
            String id = botId(client);
            return java.util.stream.Stream.concat(social.friends().stream(), social.met().stream())
                .filter(p -> p.uuid().equals(id)).findFirst().orElse(null);
        });
    }

    private static void check(boolean ok, String what) {
        if (!ok) {
            throw new AssertionError(what);
        }
        System.out.println("[VoteLiveTest] ok: " + what);
    }

    private static String botId(Minecraft client) {
        var info = client.getConnection() == null ? null : client.getConnection().getPlayerInfoIgnoreCase(BOT);
        return info == null ? "" : info.getProfile().id().toString();
    }
}
