package dev.shyunku.pyundlekit.gametest;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.resolver.ServerAddress;

/**
 * #49 B5/B6 on a local test server: eats our dishes (meat, vegetable, drink) and takes jerky out of a smoker, so the
 * vegetarian/carnivore streaks, the unique-food markers and cook_count can be read from the server database afterwards.
 * Runs only when PYUNDLE_ACHFOOD (host:port) is set. Prints "[ACHFOOD] step ..." lines with the times of each step.
 */
public final class AchFoodCheck implements FabricClientGameTest {
    @Override
    public void runTest(ClientGameTestContext context) {
        String address = System.getenv("PYUNDLE_ACHFOOD");
        if (address == null || address.isBlank()) {
            return;
        }
        context.getInput().resizeWindow(1280, 720);
        context.runOnClient(client -> client.options.guiScale().set(2));
        join(context, address);
        // achievements only track players who join in survival
        cmd(context, "gamemode survival");
        context.runOnClient(Minecraft::disconnectWithProgressScreen);
        context.waitFor(client -> client.level == null, 20 * 20);
        context.waitTicks(60);
        join(context, address);

        cmd(context, "time set day");
        cmd(context, "weather clear");
        cmd(context, "clear @s");
        cmd(context, "effect give @s resistance 600 4 true");
        cmd(context, "tp @s 200.5 -60 200.5 0 -90"); // look at the sky so right-click eats
        cmd(context, "fill 199 -61 199 203 -61 203 minecraft:stone");
        cmd(context, "fill 199 -60 199 203 -55 203 minecraft:air");
        context.waitTicks(20);

        step(context, "start");
        eatOne(context, "beef_stew");
        step(context, "after beef_stew");
        eatOne(context, "vegetable_stew");
        step(context, "after vegetable_stew");
        eatOne(context, "hot_chocolate");
        step(context, "after hot_chocolate");

        // jerky in a smoker, taken out by hand with a shift-click
        cmd(context, "setblock 202 -60 200 minecraft:smoker[facing=west]");
        cmd(context, "item replace block 202 -60 200 container.0 with minecraft:cooked_beef 1");
        cmd(context, "item replace block 202 -60 200 container.1 with minecraft:coal 1");
        context.waitTicks(20 * 13);
        cmd(context, "tp @s 200.5 -60 200.5 -90 20");
        context.waitTicks(10);
        context.runOnClient(client -> {
            net.minecraft.core.BlockPos pos = new net.minecraft.core.BlockPos(202, -60, 200);
            client.gameMode.useItemOn(client.player, net.minecraft.world.InteractionHand.MAIN_HAND,
                new net.minecraft.world.phys.BlockHitResult(net.minecraft.world.phys.Vec3.atCenterOf(pos),
                    net.minecraft.core.Direction.WEST, pos, false));
        });
        context.waitFor(client -> client.player.containerMenu != client.player.inventoryMenu, 100);
        String result = context.computeOnClient(client -> {
            var stack = client.player.containerMenu.getSlot(2).getItem();
            return stack.isEmpty() ? "empty" : stack.getCount() + " " + stack.getHoverName().getString();
        });
        System.out.println("[ACHFOOD] smoker result before take: " + result);
        context.runOnClient(client -> client.gameMode.handleContainerInput(client.player.containerMenu.containerId, 2, 0,
            net.minecraft.world.inventory.ContainerInput.QUICK_MOVE, client.player));
        context.waitTicks(20);
        context.setScreen(() -> null);
        step(context, "after jerky take");
        context.waitTicks(40);
        context.runOnClient(Minecraft::disconnectWithProgressScreen);
        context.waitFor(client -> client.level == null, 20 * 20);
        context.setScreen(TitleScreen::new);
        System.out.println("[ACHFOOD] done");
    }

    private static void eatOne(ClientGameTestContext context, String id) {
        cmd(context, "effect give @s hunger 20 255 true");
        context.waitFor(client -> client.player.getFoodData().getFoodLevel() <= 10, 20 * 20);
        cmd(context, "effect clear @s hunger");
        cmd(context, "pyundle food give " + id + " 1");
        context.waitTicks(10);
        context.runOnClient(client -> {
            var inv = client.player.getInventory();
            for (int i = 0; i < 9; i++) {
                if (!inv.getItem(i).isEmpty()) {
                    inv.setSelectedSlot(i);
                    break;
                }
            }
        });
        context.waitTicks(4);
        context.getInput().holdKey(options -> options.keyUse);
        context.waitTicks(60);
        context.getInput().releaseKey(options -> options.keyUse);
        context.waitTicks(20);
        cmd(context, "clear @s");
        context.waitTicks(10);
    }

    private static void step(ClientGameTestContext context, String what) {
        System.out.println("[ACHFOOD] step " + what + " at " + System.currentTimeMillis());
        context.waitTicks(40);
    }

    private static void join(ClientGameTestContext context, String address) {
        context.runOnClient(client -> ConnectScreen.startConnecting(new TitleScreen(), client, ServerAddress.parseString(address),
            new ServerData("pyundle-test", address, ServerData.Type.OTHER), false, null));
        context.waitFor(client -> client.player != null && client.level != null, 20 * 60);
        context.waitTicks(40);
        context.setScreen(() -> null);
    }

    private static void cmd(ClientGameTestContext context, String command) {
        context.runOnClient(client -> client.getConnection().sendCommand(command));
        context.waitTicks(4);
    }
}
