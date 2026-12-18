package dev.shyunku.pyundlekit.gametest;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.entity.item.ItemEntity;

/**
 * Check: can a vanilla mushroom stem / mushroom block with every face off (made by surrounding it with the same
 * block) pass for one of our ore blocks (astrite, adamantite, meteor block) and drop it when mined in survival?
 * Runs only when PYUNDLE_MUSHROOM_CHECK (host:port) is set. Prints "[MushroomOreCheck]" lines.
 */
public final class MushroomOreCheck implements FabricClientGameTest {
    @Override
    public void runTest(ClientGameTestContext context) {
        String address = System.getenv("PYUNDLE_MUSHROOM_CHECK");
        if (address == null || address.isBlank()) {
            return;
        }
        context.runOnClient(client -> ConnectScreen.startConnecting(new TitleScreen(), client, ServerAddress.parseString(address),
            new ServerData("pyundle-test", address, ServerData.Type.OTHER), false, null));
        context.waitFor(client -> client.player != null && client.level != null, 20 * 60);
        context.waitTicks(100);
        context.setScreen(() -> null);
        cmd(context, "gamemode creative");
        cmd(context, "difficulty peaceful");
        cmd(context, "fill 20 -61 40 40 -61 50 minecraft:grass_block");
        cmd(context, "fill 20 -60 40 40 -54 50 air");
        String[] kinds = {"mushroom_stem", "brown_mushroom_block", "red_mushroom_block"};
        for (int k = 0; k < kinds.length; k++) {
            int x = 24 + k * 6;
            String b = "minecraft:" + kinds[k];
            int cy = -58;
            cmd(context, "setblock " + x + " " + cy + " 45 " + b);
            cmd(context, "setblock " + (x + 1) + " " + cy + " 45 " + b);
            cmd(context, "setblock " + (x - 1) + " " + cy + " 45 " + b);
            cmd(context, "setblock " + x + " " + (cy + 1) + " 45 " + b);
            cmd(context, "setblock " + x + " " + (cy - 1) + " 45 " + b);
            cmd(context, "setblock " + x + " " + cy + " 46 " + b);
            cmd(context, "setblock " + x + " " + cy + " 44 " + b);
            context.waitTicks(10);
            String state = context.computeOnClient(client -> client.level.getBlockState(new BlockPos(x, cy, 45)).toString());
            System.out.println("[MushroomOreCheck] " + kinds[k] + " center after surrounding: " + state);
            cmd(context, "setblock " + x + " " + cy + " 44 air");
            context.waitTicks(10);
            String after = context.computeOnClient(client -> client.level.getBlockState(new BlockPos(x, cy, 45)).toString());
            System.out.println("[MushroomOreCheck] " + kinds[k] + " center after opening the north side: " + after);
        }
        cmd(context, "tp @s 30.5 -60 41.5 0 0");
        context.waitTicks(20);
        context.takeScreenshot("mushroom-ore-check");

        cmd(context, "gamemode survival");
        cmd(context, "clear @s");
        cmd(context, "kill @e[type=item]");
        cmd(context, "item replace entity @s hotbar.0 with minecraft:netherite_pickaxe");
        context.runOnClient(client -> client.player.getInventory().setSelectedSlot(0));
        for (int k = 0; k < kinds.length; k++) {
            int x = 24 + k * 6;
            int cy = -58;
            cmd(context, "tp @s " + x + ".5 " + (cy - 1) + " 42.5 0 0");
            context.waitTicks(10);
            context.getInput().lookAt(new BlockPos(x, cy, 45));
            context.waitTicks(4);
            context.getInput().holdKey(o -> o.keyAttack);
            context.waitFor(client -> client.level.getBlockState(new BlockPos(x, cy, 45)).isAir(), 20 * 40);
            context.getInput().releaseKey(o -> o.keyAttack);
            context.waitTicks(30);
            int fx = x;
            String drops = context.computeOnClient(client -> {
                StringBuilder sb = new StringBuilder();
                for (var e : client.level.entitiesForRendering()) {
                    if (e instanceof ItemEntity item && Math.abs(e.getX() - (fx + 0.5)) < 3 && Math.abs(e.getZ() - 45.5) < 4) {
                        var model = item.getItem().get(DataComponents.ITEM_MODEL);
                        sb.append(item.getItem().getItem()).append(" x").append(item.getItem().getCount())
                            .append(model == null ? "" : " model " + model).append("; ");
                    }
                }
                return sb.toString();
            });
            System.out.println("[MushroomOreCheck] " + kinds[k] + " mined with netherite pickaxe, drops: " + (drops.isEmpty() ? "none" : drops));
            cmd(context, "kill @e[type=item]");
        }
        cmd(context, "gamemode creative");
        cmd(context, "fill 20 -60 40 40 -54 50 air");
        System.out.println("[MushroomOreCheck] done");
        context.runOnClient(Minecraft::disconnectWithProgressScreen);
        context.waitFor(client -> client.level == null, 20 * 20);
        context.setScreen(TitleScreen::new);
    }

    private static void cmd(ClientGameTestContext context, String command) {
        context.runOnClient(client -> client.getConnection().sendCommand(command));
        context.waitTicks(4);
    }
}
