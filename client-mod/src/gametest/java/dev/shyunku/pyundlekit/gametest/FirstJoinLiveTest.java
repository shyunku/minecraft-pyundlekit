package dev.shyunku.pyundlekit.gametest;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.DisconnectedScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;

/**
 * A first join while the server is slow to pick the start place (#51): the client keeps waiting without being
 * dropped, and the player's first place in the world is the start place, with the starter water. Runs only when
 * PYUNDLE_FIRSTJOIN_LIVE (host:port) is set, with an account the server has no record of; the wait itself has to
 * be made on the test server. PYUNDLE_FIRSTJOIN_WAIT is how many seconds it has to last at least.
 */
public final class FirstJoinLiveTest implements FabricClientGameTest {
    @Override
    public void runTest(ClientGameTestContext context) {
        String address = System.getenv("PYUNDLE_FIRSTJOIN_LIVE");
        if (address == null || address.isBlank()) {
            return;
        }
        int least = Integer.parseInt(System.getenv().getOrDefault("PYUNDLE_FIRSTJOIN_WAIT", "0"));
        context.getInput().resizeWindow(1280, 720);
        context.runOnClient(client -> {
            client.options.languageCode = "ko_kr";
            client.getLanguageManager().setSelected("ko_kr");
            client.reloadResourcePacks();
        });
        context.waitFor(client -> client.gui.overlay() == null, 20 * 60);
        context.runOnClient(client -> ConnectScreen.startConnecting(new TitleScreen(), client, ServerAddress.parseString(address),
            new ServerData("pyundle-test", address, ServerData.Type.OTHER), false, null));
        long start = System.currentTimeMillis();
        String screen = "";
        boolean shown = false;
        while (context.computeOnClient(client -> client.player == null)) {
            String now = context.computeOnClient(client -> client.gui.screen() == null ? "none" : client.gui.screen().getClass().getSimpleName()
                + " '" + client.gui.screen().getTitle().getString() + "'");
            if (!now.equals(screen)) {
                System.out.println("[FirstJoinLiveTest] " + (System.currentTimeMillis() - start) + " ms: screen " + now);
                screen = now;
            }
            if (context.computeOnClient(client -> client.gui.screen() instanceof DisconnectedScreen)) {
                context.takeScreenshot("firstjoin-dropped");
                throw new AssertionError("dropped after " + (System.currentTimeMillis() - start) + " ms");
            }
            if (System.currentTimeMillis() - start > 180_000) {
                throw new AssertionError("still not in after 180 s");
            }
            if (!shown && System.currentTimeMillis() - start > 10_000) {
                context.takeScreenshot("firstjoin-waiting");
                shown = true;
            }
            context.waitTicks(1);
        }
        long waited = (System.currentTimeMillis() - start) / 1000;
        Vec3 first = null;
        for (int i = 0; i < 200; i++) {
            Vec3 at = context.computeOnClient(client -> client.gui.screen() == null ? client.player.position() : null);
            if (at != null && first == null) {
                first = at;
                context.takeScreenshot("firstjoin-first-view");
            }
            context.waitTicks(1);
        }
        Vec3 last = context.computeOnClient(client -> client.player.position());
        boolean water = context.computeOnClient(client -> client.player.getInventory().contains(stack -> stack.is(Items.POTION)));
        System.out.println("[FirstJoinLiveTest] in after " + waited + " s, first at " + first + ", 10 s later at " + last + ", water " + water);
        context.takeScreenshot("firstjoin-in");
        context.runOnClient(Minecraft::disconnectWithProgressScreen);
        context.waitFor(client -> client.level == null, 20 * 20);
        context.setScreen(TitleScreen::new);
        if (waited < least || first == null || first.distanceTo(last) > 2 || !water) {
            throw new AssertionError("first join: waited " + waited + " s of " + least + ", first at " + first + ", then " + last + ", water " + water);
        }
    }
}
