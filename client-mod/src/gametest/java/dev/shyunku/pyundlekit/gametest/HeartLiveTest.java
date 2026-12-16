package dev.shyunku.pyundlekit.gametest;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.util.Mth;

/**
 * Hearts must blink on each natural (thirst-aware) heal like vanilla: the client only blinks when the
 * health update raises its health, which sets a short damage cooldown. Runs only when PYUNDLE_HEART_LIVE
 * (host:port) is set; the dev user must be op.
 */
public final class HeartLiveTest implements FabricClientGameTest {
    @Override
    public void runTest(ClientGameTestContext context) {
        String address = System.getenv("PYUNDLE_HEART_LIVE");
        if (address == null || address.isBlank()) {
            return;
        }
        context.runOnClient(client -> ConnectScreen.startConnecting(new TitleScreen(), client, ServerAddress.parseString(address),
            new ServerData("pyundle-test", address, ServerData.Type.OTHER), false, null));
        context.waitFor(client -> client.player != null && client.level != null, 20 * 60);
        context.waitTicks(40);
        context.setScreen(() -> null);
        cmd(context, "gamemode survival");
        cmd(context, "effect clear @s");
        cmd(context, "effect give @s saturation 1 20 true");
        context.waitTicks(10);
        cmd(context, "damage @s 8 minecraft:generic");
        context.waitTicks(40);

        int heals = 0;
        int blinked = 0;
        int last = context.computeOnClient(client -> Mth.ceil(client.player.getHealth()));
        for (int tick = 0; tick < 20 * 20 && heals < 4; tick++) {
            context.waitTicks(1);
            int[] now = context.computeOnClient(client -> new int[] {Mth.ceil(client.player.getHealth()), client.player.damageCooldownTime});
            if (now[0] > last) {
                heals++;
                if (now[1] > 0) {
                    blinked++;
                }
            }
            last = now[0];
        }
        System.out.println("[HeartLiveTest] heals " + heals + ", blinked " + blinked);
        context.runOnClient(Minecraft::disconnectWithProgressScreen);
        context.waitFor(client -> client.level == null, 20 * 20);
        context.setScreen(TitleScreen::new);
        if (heals == 0) {
            throw new AssertionError("no heal seen");
        }
        if (blinked < heals) {
            throw new AssertionError("hearts did not blink on " + (heals - blinked) + " of " + heals + " heals");
        }
    }

    private static void cmd(ClientGameTestContext context, String command) {
        context.runOnClient(client -> client.getConnection().sendCommand(command));
        context.waitTicks(4);
    }
}
