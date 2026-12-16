package dev.shyunku.pyundlekit.gametest;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Items;

/**
 * Drinking a water bottle or boiled water leaves an empty glass bottle, also from a stack of several,
 * and drops it when the inventory is full. Runs only when PYUNDLE_BOTTLE_LIVE (host:port) is set; dev user op.
 */
public final class BottleLiveTest implements FabricClientGameTest {
    @Override
    public void runTest(ClientGameTestContext context) {
        String address = System.getenv("PYUNDLE_BOTTLE_LIVE");
        if (address == null || address.isBlank()) {
            return;
        }
        context.runOnClient(client -> ConnectScreen.startConnecting(new TitleScreen(), client, ServerAddress.parseString(address),
            new ServerData("pyundle-test", address, ServerData.Type.OTHER), false, null));
        context.waitFor(client -> client.player != null && client.level != null, 20 * 60);
        context.waitTicks(40);
        context.setScreen(() -> null);
        String me = context.computeOnClient(client -> client.player.getGameProfile().name());
        cmd(context, "gamemode survival");
        cmd(context, "effect give @s resistance 600 4 true");
        cmd(context, "clear @s");
        cmd(context, "kill @e[type=item,distance=..10]");

        // Plain water bottles, a stack of 3.
        cmd(context, "give @s potion[potion_contents={potion:\"minecraft:water\"}] 3");
        drink(context, me);
        check(context, "water bottle from a stack of 3", 2, 1);

        // Boiled water, a stack of 3 (furnace-made so it is the real item).
        cmd(context, "clear @s");
        cmd(context, "setblock ~3 ~ ~ furnace{Items:[{Slot:0b,id:\"minecraft:potion\",count:3,components:{\"minecraft:potion_contents\":{potion:\"minecraft:water\"}}},{Slot:1b,id:\"minecraft:coal\",count:2}]}");
        context.waitTicks(20 * 31);
        cmd(context, "item replace entity @s hotbar.0 from block ~3 ~ ~ container.2");
        cmd(context, "setblock ~3 ~ ~ air");
        context.runOnClient(client -> System.out.println("[BottleLiveTest] boiled stack: "
            + client.player.getInventory().getItem(0).getHoverName().getString() + " x" + client.player.getInventory().getItem(0).getCount()));
        drink(context, me);
        check(context, "boiled water from a stack of 3", 2, 1);
        drink(context, me);
        drink(context, me);
        check(context, "boiled water, all 3 drunk", 0, 3);

        // Full inventory: the bottle drops at the player's feet.
        cmd(context, "clear @s");
        cmd(context, "give @s potion[potion_contents={potion:\"minecraft:water\"}] 2");
        cmd(context, "give @s stone 2240");
        drink(context, me);
        context.waitTicks(10);
        int dropped = context.computeOnClient(client -> client.level.getEntitiesOfClass(ItemEntity.class,
            client.player.getBoundingBox().inflate(4), item -> item.getItem().is(Items.GLASS_BOTTLE)).size());
        System.out.println("[BottleLiveTest] full inventory: glass bottle items on the ground=" + dropped);
        if (dropped != 1) {
            throw new AssertionError("full inventory: expected one dropped glass bottle, got " + dropped);
        }

        cmd(context, "clear @s");
        cmd(context, "kill @e[type=item,distance=..10]");
        cmd(context, "gamemode creative");
        context.runOnClient(Minecraft::disconnectWithProgressScreen);
        context.waitFor(client -> client.level == null, 20 * 20);
        context.setScreen(TitleScreen::new);
    }

    private static void drink(ClientGameTestContext context, String me) {
        cmd(context, "pyundle thirst " + me + " 2");
        context.runOnClient(client -> {
            for (int i = 0; i < 9; i++) {
                if (client.player.getInventory().getItem(i).is(Items.POTION)) {
                    client.player.getInventory().setSelectedSlot(i);
                    return;
                }
            }
        });
        context.waitTicks(5);
        context.getInput().holdKey(options -> options.keyUse);
        context.waitTicks(45);
        context.getInput().releaseKey(options -> options.keyUse);
        context.waitTicks(15);
    }

    private static void check(ClientGameTestContext context, String what, int potions, int bottles) {
        int[] counts = context.computeOnClient(client -> {
            int p = 0;
            int b = 0;
            for (int i = 0; i < client.player.getInventory().getContainerSize(); i++) {
                var stack = client.player.getInventory().getItem(i);
                if (stack.is(Items.POTION)) {
                    p += stack.getCount();
                } else if (stack.is(Items.GLASS_BOTTLE)) {
                    b += stack.getCount();
                }
            }
            return new int[] {p, b};
        });
        System.out.println("[BottleLiveTest] " + what + ": drinks left=" + counts[0] + " glass bottles=" + counts[1]);
        if (counts[0] != potions || counts[1] != bottles) {
            throw new AssertionError(what + ": expected " + potions + " drinks and " + bottles + " bottles, got "
                + counts[0] + " and " + counts[1]);
        }
    }

    private static void cmd(ClientGameTestContext context, String command) {
        context.runOnClient(client -> client.getConnection().sendCommand(command));
        context.waitTicks(4);
    }
}
