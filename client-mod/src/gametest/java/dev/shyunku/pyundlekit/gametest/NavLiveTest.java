package dev.shyunku.pyundlekit.gametest;

import com.google.gson.JsonObject;
import dev.shyunku.pyundlekit.client.PyundleKitClient;
import dev.shyunku.pyundlekit.client.PyundleMenuScreen;
import dev.shyunku.pyundlekit.client.SocialHud;
import dev.shyunku.pyundlekit.client.Toasts;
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
 * Guide arrival against the local test server: a guide to a nearby waypoint ends by itself once the player
 * stands there, with exactly one "도착" toast. Runs only when PYUNDLE_NAV_LIVE (host:port) is set; needs op.
 */
public final class NavLiveTest implements FabricClientGameTest {
    private static final String NAME = "도착 테스트";

    private final List<String> failures = new ArrayList<>();

    @Override
    public void runTest(ClientGameTestContext context) {
        String address = System.getenv("PYUNDLE_NAV_LIVE");
        if (address == null || address.isBlank()) {
            return;
        }
        context.runOnClient(client -> client.options.getSoundSourceOptionInstance(net.minecraft.sounds.SoundSource.MASTER).set(0.0));
        context.runOnClient(client -> ConnectScreen.startConnecting(new TitleScreen(), client, ServerAddress.parseString(address),
            new ServerData("pyundle-test", address, ServerData.Type.OTHER), false, null));
        context.waitFor(client -> client.player != null && client.level != null, 20 * 60);
        context.waitTicks(60);
        context.setScreen(() -> null);

        cmd(context, "tp @s 200 -60 200 0 0");
        context.waitTicks(10);
        wp(context, "save", "name", NAME);
        context.runOnClient(c -> PyundleKitClient.requestMenu("coords"));
        context.waitTicks(30);
        long[] id = {0};
        context.runOnClient(client -> {
            if (client.gui.screen() instanceof PyundleMenuScreen screen) {
                id[0] = screen.data().social().waypoints().stream().filter(p -> NAME.equals(p.name()))
                    .mapToLong(p -> p.id()).max().orElse(0L);
            }
        });
        context.setScreen(() -> null);
        if (id[0] == 0) {
            throw new AssertionError("waypoint was not saved");
        }

        // start far away: the guide is on
        cmd(context, "tp @s 200 -60 240 0 0");
        context.runOnClient(client -> Toasts.clear());
        wp(context, "nav", "id", String.valueOf(id[0]));
        context.waitTicks(40);
        expect(context, "guide on when far", client -> SocialHud.nav() != null && SocialHud.nav().id() == id[0]);
        // 7 blocks off: not arrived yet
        cmd(context, "tp @s 200 -60 207 0 0");
        context.waitTicks(60);
        expect(context, "guide still on 7 blocks away", client -> SocialHud.nav() != null);
        // standing above an underground target doesn't count
        cmd(context, "setblock 200 -41 201 minecraft:stone");
        cmd(context, "tp @s 200 -40 201 0 0");
        context.waitTicks(60);
        expect(context, "guide still on 20 blocks above", client -> SocialHud.nav() != null);
        // there: the guide ends and one toast says so
        cmd(context, "tp @s 201 -60 202 0 0");
        cmd(context, "setblock 200 -41 201 minecraft:air");
        context.waitTicks(80);
        expect(context, "guide off on arrival", client -> SocialHud.nav() == null);
        expect(context, "one arrival toast", client -> Toasts.queued().stream().filter(t -> t.title().equals("도착: " + NAME)).count() == 1);
        context.waitTicks(60);
        expect(context, "no second toast", client -> Toasts.queued().stream().filter(t -> t.title().startsWith("도착")).count() == 1);

        // clean up the test waypoint
        wp(context, "delete", "id", String.valueOf(id[0]));
        context.runOnClient(Minecraft::disconnectWithProgressScreen);
        context.waitFor(client -> client.level == null, 20 * 20);
        context.setScreen(TitleScreen::new);
        if (!failures.isEmpty()) {
            throw new AssertionError("guide arrival checks failed:\n" + String.join("\n", failures));
        }
    }

    private void expect(ClientGameTestContext context, String what, java.util.function.Predicate<Minecraft> test) {
        context.runOnClient(client -> {
            if (!test.test(client)) {
                failures.add(what);
            }
        });
    }

    private static void wp(ClientGameTestContext context, String action, String key, String value) {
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

    private static void cmd(ClientGameTestContext context, String command) {
        context.runOnClient(client -> client.getConnection().sendCommand(command));
        context.waitTicks(4);
    }
}
