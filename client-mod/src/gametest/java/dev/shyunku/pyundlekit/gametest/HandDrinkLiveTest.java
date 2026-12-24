package dev.shyunku.pyundlekit.gametest;

import dev.shyunku.pyundlekit.client.ThirstHud;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.world.entity.vehicle.boat.AbstractBoat;
import net.minecraft.world.item.Items;

/**
 * A press of the use key that placed or boarded a boat does not drink the water behind it; a press with an
 * empty hand still does. Deep and shallow water take different ways to the server, so both are tried.
 * Runs only when PYUNDLE_DRINK_LIVE (host:port) is set; the dev user must be op.
 */
public final class HandDrinkLiveTest implements FabricClientGameTest {
    private static int failed;

    @Override
    public void runTest(ClientGameTestContext context) {
        String address = System.getenv("PYUNDLE_DRINK_LIVE");
        if (address == null || address.isBlank()) {
            return;
        }
        context.runOnClient(client -> ConnectScreen.startConnecting(new TitleScreen(), client, ServerAddress.parseString(address),
            new ServerData("pyundle-test", address, ServerData.Type.OTHER), false, null));
        context.waitFor(client -> client.player != null && client.level != null, 20 * 60);
        context.waitTicks(100);
        context.setScreen(() -> null);
        String me = context.computeOnClient(client -> client.player.getGameProfile().name());
        cmd(context, "gamemode survival");
        cmd(context, "effect give @s resistance 600 4 true");
        cmd(context, "clear @s");
        // One fixed place: boarding a boat carries the player over the water.
        home = context.computeOnClient(client -> (client.player.getBlockX() + 0.5D) + " 200 " + (client.player.getBlockZ() + 0.5D));
        cmd(context, "tp @s " + home + " 0 50");
        for (int depth : new int[] {1, 6}) {
            String water = depth == 1 ? "shallow" : "deep";
            // The player stands on the edge of a pool, one or six blocks deep.
            cmd(context, "execute at @s run fill ~-4 192 ~-3 ~4 199 ~7 stone");
            cmd(context, "execute at @s run fill ~-2 " + (200 - depth) + " ~1 ~2 199 ~5 water");
            for (int held : new int[] {3, 30}) {
                String press = water + " water, held " + held + " ticks";
                ready(context, me);
                cmd(context, "item replace entity @s weapon.mainhand with oak_boat");
                press(context, held);
                check(context, me, press + ": boat from the main hand", 0, 1);
                if (held < 4) {
                    // a longer press already goes on to board it by itself
                    press(context, held);
                    check(context, me, press + ": boarding it", 0, 1);
                }
                ready(context, me);
                cmd(context, "item replace entity @s weapon.offhand with oak_boat");
                press(context, held);
                check(context, me, press + ": boat from the off hand", 0, 1);
            }
            ready(context, me);
            press(context, 5);
            check(context, me, water + " water: empty hand", 1, 0);
            press(context, 5);
            check(context, me, water + " water: empty hand again", 1, 0);
            cmd(context, "item replace entity @s weapon.offhand with shield");
            press(context, 5);
            check(context, me, water + " water: empty hand with a shield in the off hand", 1, 0);
        }
        // A filled bottle goes into the stack of water bottles at once, not a second later.
        ready(context, me);
        cmd(context, "item replace entity @s hotbar.0 with glass_bottle 8");
        cmd(context, "item replace entity @s hotbar.5 with potion[potion_contents={potion:\"minecraft:water\"},max_stack_size=16] 3");
        context.runOnClient(client -> client.player.getInventory().setSelectedSlot(0));
        int longest = 0;
        for (int fill = 0; fill < 6; fill++) {
            context.waitTicks(23 + fill);
            context.getInput().holdKey(options -> options.keyUse);
            int apart = 0;
            for (int tick = 0; tick < 30; tick++) {
                context.waitTicks(1);
                if (tick == 1) {
                    context.getInput().releaseKey(options -> options.keyUse);
                }
                apart += context.computeOnClient(client -> waterSlots(client)) > 1 ? 1 : 0;
            }
            longest = Math.max(longest, apart);
        }
        int bottles = context.computeOnClient(client -> client.player.getInventory().getItem(5).getCount());
        boolean filled = longest <= 2 && bottles == 9;
        failed += filled ? 0 : 1;
        System.out.println("[HandDrinkLiveTest] " + (filled ? "PASS " : "FAIL ") + "filling 6 bottles: a separate bottle was seen for "
            + longest + " ticks at most (expected 2 or less), stack " + bottles + " (expected 9)");
        cmd(context, "kill @e[type=oak_boat,distance=..10]");
        cmd(context, "clear @s");
        cmd(context, "gamemode creative");
        System.out.println("[HandDrinkLiveTest] done, failed=" + failed);
        context.runOnClient(Minecraft::disconnectWithProgressScreen);
        context.waitFor(client -> client.level == null, 20 * 20);
        context.setScreen(TitleScreen::new);
        if (failed > 0) {
            throw new AssertionError(failed + " hand drink checks failed");
        }
    }

    private static int thirst = 10;
    private static String home;

    /** No boat, empty hands, thirst 10, looking at the water. */
    private static void ready(ClientGameTestContext context, String me) {
        cmd(context, "ride @s dismount");
        cmd(context, "kill @e[type=oak_boat,distance=..10]");
        cmd(context, "clear @s");
        cmd(context, "tp @s " + home + " 0 50");
        cmd(context, "pyundle thirst " + me + " 10");
        context.waitTicks(10);
        thirst = 10;
    }

    private static int waterSlots(Minecraft client) {
        int slots = 0;
        for (int i = 0; i < client.player.getInventory().getContainerSize(); i++) {
            slots += client.player.getInventory().getItem(i).is(Items.POTION) ? 1 : 0;
        }
        return slots;
    }

    private static void press(ClientGameTestContext context, int ticks) {
        context.waitTicks(6);
        context.getInput().holdKey(options -> options.keyUse);
        context.waitTicks(ticks);
        context.getInput().releaseKey(options -> options.keyUse);
        context.waitTicks(25);
    }

    private static void check(ClientGameTestContext context, String me, String what, int drinks, int boats) {
        int now = context.computeOnClient(client -> ThirstHud.current());
        int near = context.computeOnClient(client -> client.level.getEntitiesOfClass(AbstractBoat.class,
            client.player.getBoundingBox().inflate(8)).size());
        boolean riding = context.computeOnClient(client -> client.player.getVehicle() instanceof AbstractBoat);
        boolean ok = now - thirst == drinks && near == boats && (what.contains("held 30") || riding == what.contains("boarding"));
        failed += ok ? 0 : 1;
        System.out.println("[HandDrinkLiveTest] " + (ok ? "PASS " : "FAIL ") + what + ": drank " + (now - thirst)
            + " (expected " + drinks + "), boats " + near + ", riding " + riding);
        thirst = now;
    }

    private static void cmd(ClientGameTestContext context, String command) {
        context.runOnClient(client -> client.player.connection.sendCommand(command));
        context.waitTicks(3);
    }
}
