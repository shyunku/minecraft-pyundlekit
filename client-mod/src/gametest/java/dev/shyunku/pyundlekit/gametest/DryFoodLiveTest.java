package dev.shyunku.pyundlekit.gametest;

import dev.shyunku.pyundlekit.client.ThirstHud;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.resolver.ServerAddress;

/**
 * What dry food costs (#101): whole points at once, half points every second time. Runs only when PYUNDLE_DRY_LIVE
 * (host:port) is set; dev user op.
 */
public final class DryFoodLiveTest implements FabricClientGameTest {
    @Override
    public void runTest(ClientGameTestContext context) {
        String address = System.getenv("PYUNDLE_DRY_LIVE");
        if (address == null || address.isBlank()) {
            return;
        }
        context.runOnClient(client -> ConnectScreen.startConnecting(new TitleScreen(), client, ServerAddress.parseString(address),
            new ServerData("pyundle-test", address, ServerData.Type.OTHER), false, null));
        context.waitFor(client -> client.player != null && client.level != null, 20 * 60);
        context.waitTicks(60);
        context.setScreen(() -> null);
        String me = context.computeOnClient(client -> client.player.getName().getString());
        cmd(context, "gamemode survival");
        cmd(context, "effect give @s resistance 600 4 true");
        cmd(context, "tp @s ~ ~ ~ 0 -90");
        eat(context, me, "give @s cooked_beef 4", 1.6, 10, 9, 9, 8);
        eat(context, me, "give @s bread 2", 1.6, 9, 8);
        eat(context, me, "give @s baked_potato 2", 1.6, 9, 8);
        eat(context, me, "give @s rotten_flesh 1", 1.6, 9);
        eat(context, me, "pyundle food give jerky 1", 0.8, 9);
        eat(context, me, "pyundle food give sandwich 2", 1.6, 10, 9);
        eat(context, me, "pyundle food give field_ration 2", 1.6, 10, 9);
        eat(context, me, "pyundle food give honey_glazed_pork 2", 2.4, 10, 9);
        eat(context, me, "give @s carrot 1", 1.6, 11);
        eat(context, me, "pyundle food give beef_stew 1", 1.6, 13);
        cmd(context, "clear @s");
        cmd(context, "effect clear @s");
        context.runOnClient(Minecraft::disconnectWithProgressScreen);
        context.waitFor(client -> client.level == null, 20 * 20);
        context.setScreen(TitleScreen::new);
    }

    /** From 10 points on, the thirst after each bite has to be the one given. */
    private static void eat(ClientGameTestContext context, String me, String give, double seconds, int... after) {
        cmd(context, "clear @s");
        cmd(context, give);
        cmd(context, "effect give @s hunger 30 200 true");
        context.waitFor(client -> client.player.getFoodData().getFoodLevel() <= 6, 20 * 30);
        cmd(context, "effect clear @s hunger");
        cmd(context, "pyundle thirst " + me + " 10");
        context.runOnClient(client -> client.player.getInventory().setSelectedSlot(0));
        context.waitTicks(10);
        for (int i = 0; i < after.length; i++) {
            if (context.computeOnClient(client -> client.player.getFoodData().getFoodLevel()) >= 20) {
                break;
            }
            int left = context.computeOnClient(client -> client.player.getInventory().getItem(0).getCount());
            context.getInput().holdKey(options -> options.keyUse);
            context.waitFor(client -> client.player.getInventory().getItem(0).getCount() < left
                || client.player.getInventory().getItem(0).getItem().toString().contains("bowl"), (int) (seconds * 20) + 60);
            context.getInput().releaseKey(options -> options.keyUse);
            context.waitTicks(15);
            int thirst = context.computeOnClient(client -> ThirstHud.current());
            System.out.println("[DryFoodLiveTest] " + (thirst == after[i] ? "PASS " : "FAIL ") + give + ", bite " + (i + 1) + ": 10 -> " + thirst + ", expected " + after[i]);
        }
    }

    private static void cmd(ClientGameTestContext context, String command) {
        context.runOnClient(client -> client.getConnection().sendCommand(command));
        context.waitTicks(4);
    }
}
