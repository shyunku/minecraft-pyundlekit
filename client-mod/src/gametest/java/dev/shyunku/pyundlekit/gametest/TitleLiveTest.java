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
 * Titles (#37) against the local test server: a title I do not own is refused, one I own is worn, stays after joining
 * again and comes off; an operator can put one on and take it off. Runs only with PYUNDLE_TITLE_LIVE (host:port); the test
 * account must be an operator.
 */
public final class TitleLiveTest implements FabricClientGameTest {
    @Override
    public void runTest(ClientGameTestContext context) {
        String address = System.getenv("PYUNDLE_TITLE_LIVE");
        if (address == null || address.isBlank()) {
            return;
        }
        context.runOnClient(client -> client.options.getSoundSourceOptionInstance(net.minecraft.sounds.SoundSource.MASTER).set(0.0));
        join(context, address);
        MenuData.Titles start = titles(context);
        System.out.println("[TitleLiveTest] owned " + start.list().size() + " of " + start.total() + ", worn '" + start.worn() + "'");
        check(start.total() == 30, "the server knows 30 titles");

        wear(context, "");
        check(titles(context).worn().isEmpty(), "no title after taking it off");
        java.util.Set<String> owned = new java.util.HashSet<>();
        start.list().forEach(title -> owned.add(title.id()));
        for (String id : new String[] {"diamond_7", "days_365", "no_such_title"}) {
            if (!owned.contains(id)) {
                wear(context, id);
                check(titles(context).worn().isEmpty(), "a title that is not mine is refused");
            }
        }
        check(!start.list().isEmpty(), "the test account owns a title (else add an unlock to the test database first)");
        String mine = start.list().getFirst().id();
        wear(context, mine);
        check(titles(context).worn().equals(mine), "my own title is worn");
        leave(context);
        join(context, address);
        check(titles(context).worn().equals(mine), "it is still worn after joining again");
        context.takeScreenshot("titlelive-achievements");
        wear(context, "");
        check(titles(context).worn().isEmpty(), "and comes off");
        String me = context.computeOnClient(client -> client.player.getGameProfile().name());
        command(context, "pyundle title " + me + " wood_6");
        check(titles(context).worn().equals("wood_6"), "an operator puts one on");
        command(context, "pyundle title " + me + " none");
        check(titles(context).worn().isEmpty(), "an operator takes it off");
        leave(context);
        context.setScreen(TitleScreen::new);
    }

    private static void join(ClientGameTestContext context, String address) {
        context.runOnClient(client -> ConnectScreen.startConnecting(new TitleScreen(), client, ServerAddress.parseString(address),
            new ServerData("pyundle-test", address, ServerData.Type.OTHER), false, null));
        context.waitFor(client -> client.player != null && client.level != null, 20 * 60);
        context.waitTicks(40);
        context.setScreen(() -> null);
    }

    private static void leave(ClientGameTestContext context) {
        context.setScreen(() -> null);
        context.runOnClient(Minecraft::disconnectWithProgressScreen);
        context.waitFor(client -> client.level == null, 20 * 20);
    }

    /** Asks the server for the menu and reads the titles in it. */
    private static MenuData.Titles titles(ClientGameTestContext context) {
        context.setScreen(() -> null);
        context.runOnClient(client -> PyundleKitClient.requestMenu("achievements"));
        context.waitFor(client -> client.gui.screen() instanceof PyundleMenuScreen, 20 * 10);
        context.waitTicks(4);
        return context.computeOnClient(client -> ((PyundleMenuScreen) client.gui.screen()).data().titles());
    }

    private static void wear(ClientGameTestContext context, String id) {
        context.runOnClient(client -> {
            JsonObject message = new JsonObject();
            message.addProperty("t", "title");
            message.addProperty("id", id);
            PyundleKitClient.send(message);
        });
        context.waitTicks(10);
    }

    private static void command(ClientGameTestContext context, String command) {
        context.runOnClient(client -> client.getConnection().sendCommand(command));
        context.waitTicks(10);
    }

    private static void check(boolean ok, String what) {
        if (!ok) {
            throw new AssertionError(what);
        }
        System.out.println("[TitleLiveTest] ok: " + what);
    }
}
