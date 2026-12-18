package dev.shyunku.pyundlekit.gametest;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/**
 * #49 B1: a vanilla mushroom stem / mushroom block surrounded by the same block must not end up with every face off,
 * must never drop our blocks, and our real blocks (placed from the item) must keep working through pistons,
 * explosions, chunk reloads and server restarts. Runs only when PYUNDLE_MUSHROOM_CHECK (host:port) is set.
 * PYUNDLE_MUSHROOM_PHASE=restart only mines the block the main run left at RESTART (run it after a server restart).
 * The server must have plugins/PyundleKit/ore-legacy-exclude.txt with the line "<world name> 45 -58 47".
 * Prints "[MushroomOreCheck] PASS/FAIL ..." lines.
 */
public final class MushroomOreCheck implements FabricClientGameTest {
    private static final BlockPos RESTART = new BlockPos(56, -60, 44);
    private int fails;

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
        cmd(context, "difficulty peaceful");
        if ("restart".equals(System.getenv("PYUNDLE_MUSHROOM_PHASE"))) {
            cmd(context, "tp @s 56.5 -60 41.5 0 0");
            context.waitTicks(40);
            check("after restart, the block left by the main run still looks like ours", allOff(context, RESTART));
            String drop = mine(context, RESTART);
            check("after restart, it still drops an astrite block (" + drop + ")", drop.contains("astrite_block"));
            finish(context);
            return;
        }
        cmd(context, "gamemode creative");
        cmd(context, "fill 20 -61 36 60 -61 66 minecraft:grass_block");
        cmd(context, "fill 20 -60 36 60 -50 66 air");
        cmd(context, "kill @e[type=item]");

        // A: surround a vanilla block with the same block, placed by hand
        String[] kinds = {"mushroom_stem", "brown_mushroom_block", "red_mushroom_block"};
        for (int k = 0; k < kinds.length; k++) {
            BlockPos c = new BlockPos(24 + k * 6, -58, 45);
            String kind = kinds[k];
            cmd(context, "setblock " + c.getX() + " " + c.getY() + " " + c.getZ() + " minecraft:" + kind);
            cmd(context, "item replace entity @s hotbar.0 with minecraft:" + kind + " 64");
            context.runOnClient(client -> client.player.getInventory().setSelectedSlot(0));
            cmd(context, "tp @s " + c.getX() + ".5 -60 41.5 0 0");
            context.waitTicks(10);
            for (Direction dir : Direction.values()) {
                context.runOnClient(client -> client.gameMode.useItemOn(client.player, InteractionHand.MAIN_HAND,
                    new BlockHitResult(Vec3.atCenterOf(c).relative(dir, 0.5), dir, c, false)));
                context.waitTicks(4);
            }
            context.waitTicks(10);
            int placed = context.computeOnClient(client -> {
                int n = 0;
                for (Direction dir : Direction.values()) {
                    n += client.level.getBlockState(c.relative(dir)).getBlock() == client.level.getBlockState(c).getBlock() ? 1 : 0;
                }
                return n;
            });
            check(kind + ": all 6 neighbours were placed by hand (" + placed + ")", placed == 6);
            check(kind + ": surrounded center keeps a face on (" + state(context, c) + ")", !allOff(context, c));
            cmd(context, "setblock " + c.getX() + " " + c.getY() + " " + (c.getZ() - 1) + " air");
            context.waitTicks(10);
            check(kind + ": after opening one side, still not all faces off", !allOff(context, c));
        }
        cmd(context, "tp @s 30.5 -60 41.5 0 0");
        context.waitTicks(20);
        context.takeScreenshot("mushroom-ore-fixed");
        for (int k = 0; k < kinds.length; k++) {
            BlockPos c = new BlockPos(24 + k * 6, -58, 45);
            String drops = mine(context, c);
            check(kinds[k] + ": mining the center drops no custom item (" + drops + ")", !drops.contains("pyundlekit"));
        }

        // B: a forged all-faces-off block made with /setblock is not ours either
        cmd(context, "gamemode creative");
        cmd(context, "setblock 44 -58 45 minecraft:mushroom_stem[north=false,east=false,south=false,west=false,up=false,down=false]");
        String forged = mine(context, new BlockPos(44, -58, 45));
        check("setblock-forged stem drops no custom item (" + forged + ")", !forged.contains("pyundlekit"));

        // C: legacy rescan registers old all-off blocks except the excluded position (<world> 45 -58 47)
        cmd(context, "gamemode creative");
        cmd(context, "setblock 44 -58 47 minecraft:mushroom_stem[north=false,east=false,south=false,west=false,up=false,down=false]");
        cmd(context, "setblock 45 -58 47 minecraft:mushroom_stem[north=false,east=false,south=false,west=false,up=false,down=false]");
        cmd(context, "tp @s 44.5 -60 44.5 0 0");
        context.waitTicks(10);
        cmd(context, "pyundle ore rescan");
        context.waitTicks(10);
        check("rescan: excluded position got a face turned on", !allOff(context, new BlockPos(45, -58, 47)));
        String legacy = mine(context, new BlockPos(44, -58, 47));
        check("rescan: old block is ours and drops an astrite block (" + legacy + ")", legacy.contains("astrite_block"));
        String excluded = mine(context, new BlockPos(45, -58, 47));
        check("rescan: excluded block drops no custom item (" + excluded + ")", !excluded.contains("pyundlekit"));

        // D: our blocks placed from the item
        cmd(context, "gamemode creative");
        cmd(context, "clear @s");
        cmd(context, "pyundle ore give astrite_block 10");
        context.runOnClient(client -> client.player.getInventory().setSelectedSlot(0));
        BlockPos p = new BlockPos(52, -60, 44);
        BlockPos q = new BlockPos(51, -60, 40);
        BlockPos e = new BlockPos(52, -60, 50);
        for (BlockPos at : new BlockPos[] {p, q, e, RESTART}) {
            cmd(context, "tp @s " + at.getX() + ".5 -60 " + (at.getZ() - 3) + ".5 0 0");
            context.waitTicks(6);
            context.runOnClient(client -> client.gameMode.useItemOn(client.player, InteractionHand.MAIN_HAND,
                new BlockHitResult(Vec3.atCenterOf(at.below()).add(0, 0.5, 0), Direction.UP, at.below(), false)));
            context.waitTicks(6);
            check("placed astrite block at " + at.toShortString() + " looks like ours", allOff(context, at));
        }
        // piston against q
        cmd(context, "setblock 50 -60 40 minecraft:piston[facing=east]");
        cmd(context, "setblock 49 -60 40 minecraft:redstone_block");
        context.waitTicks(20);
        check("piston did not push our block", allOff(context, q) && context.computeOnClient(client -> client.level.getBlockState(q.east()).isAir()));
        // explosion next to e, with a forged vanilla block beside it
        cmd(context, "setblock 53 -60 50 minecraft:mushroom_stem[north=false,east=false,south=false,west=false,up=false,down=false]");
        cmd(context, "tp @s 52.5 -60 30.5 0 0");
        cmd(context, "summon tnt 52.5 -60 51.5 {fuse:1}");
        context.waitTicks(30);
        check("explosion left our block", allOff(context, e));
        check("explosion removed the forged vanilla block", context.computeOnClient(client -> client.level.getBlockState(new BlockPos(53, -60, 50)).isAir()));
        // chunk unload and reload
        cmd(context, "tp @s 3000.5 -60 3000.5");
        context.waitTicks(200);
        cmd(context, "tp @s 52.5 -60 41.5 0 0");
        context.waitTicks(60);
        String afterReload = mine(context, p);
        check("after chunk reload our block drops an astrite block (" + afterReload + ")", afterReload.contains("astrite_block"));
        String qDrop = mine(context, q);
        check("block next to the piston still drops an astrite block (" + qDrop + ")", qDrop.contains("astrite_block"));

        // E: generated huge mushrooms have no all-faces-off blocks
        cmd(context, "gamemode creative");
        cmd(context, "tp @s 34.5 -60 52.5 0 0");
        context.waitTicks(10);
        cmd(context, "place feature minecraft:huge_red_mushroom 28 -60 60");
        cmd(context, "place feature minecraft:huge_red_mushroom 31 -60 61");
        cmd(context, "place feature minecraft:huge_brown_mushroom 40 -60 60");
        cmd(context, "place feature minecraft:huge_brown_mushroom 44 -60 61");
        context.waitTicks(20);
        int[] counts = context.computeOnClient(client -> {
            int total = 0;
            int off = 0;
            for (BlockPos pos : BlockPos.betweenClosed(20, -60, 52, 56, -50, 66)) {
                BlockState s = client.level.getBlockState(pos);
                String name = s.getBlock().toString();
                if (name.contains("mushroom_block") || name.contains("mushroom_stem")) {
                    total++;
                    off += allFacesOff(s) ? 1 : 0;
                }
            }
            return new int[] {total, off};
        });
        check("generated huge mushrooms: " + counts[0] + " blocks, " + counts[1] + " with every face off", counts[0] > 0 && counts[1] == 0);
        context.takeScreenshot("mushroom-ore-huge");

        cmd(context, "gamemode creative");
        cmd(context, "fill 20 -60 52 55 -50 66 air");
        cmd(context, "fill 20 -60 36 55 -50 51 air");
        cmd(context, "setblock " + RESTART.getX() + " " + RESTART.getY() + " " + RESTART.getZ() + " air");
        cmd(context, "clear @s");
        cmd(context, "pyundle ore give astrite_block 1");
        context.runOnClient(client -> client.player.getInventory().setSelectedSlot(0));
        cmd(context, "tp @s 56.5 -60 41.5 0 0");
        context.waitTicks(6);
        context.runOnClient(client -> client.gameMode.useItemOn(client.player, InteractionHand.MAIN_HAND,
            new BlockHitResult(Vec3.atCenterOf(RESTART.below()).add(0, 0.5, 0), Direction.UP, RESTART.below(), false)));
        context.waitTicks(6);
        check("left an astrite block at " + RESTART.toShortString() + " for the restart run", allOff(context, RESTART));
        cmd(context, "kill @e[type=item]");
        finish(context);
    }

    private void finish(ClientGameTestContext context) {
        System.out.println("[MushroomOreCheck] done, fails " + fails);
        context.runOnClient(Minecraft::disconnectWithProgressScreen);
        context.waitFor(client -> client.level == null, 20 * 20);
        context.setScreen(TitleScreen::new);
    }

    private void check(String what, boolean ok) {
        if (!ok) {
            fails++;
        }
        System.out.println("[MushroomOreCheck] " + (ok ? "PASS " : "FAIL ") + what);
    }

    private static String state(ClientGameTestContext context, BlockPos pos) {
        return context.computeOnClient(client -> client.level.getBlockState(pos).toString());
    }

    private static boolean allOff(ClientGameTestContext context, BlockPos pos) {
        return context.computeOnClient(client -> allFacesOff(client.level.getBlockState(pos)));
    }

    private static boolean allFacesOff(BlockState s) {
        if (!s.hasProperty(BlockStateProperties.NORTH) || !s.hasProperty(BlockStateProperties.UP)) {
            return false;
        }
        return !s.getValue(BlockStateProperties.NORTH) && !s.getValue(BlockStateProperties.SOUTH) && !s.getValue(BlockStateProperties.EAST)
            && !s.getValue(BlockStateProperties.WEST) && !s.getValue(BlockStateProperties.UP) && !s.getValue(BlockStateProperties.DOWN);
    }

    private static void survival(ClientGameTestContext context) {
        cmd(context, "gamemode survival");
        cmd(context, "clear @s");
        cmd(context, "item replace entity @s hotbar.0 with minecraft:netherite_pickaxe");
        context.runOnClient(client -> client.player.getInventory().setSelectedSlot(0));
    }

    /** Mines the block in survival with a netherite pickaxe from the north and returns what dropped near it. */
    private static String mine(ClientGameTestContext context, BlockPos pos) {
        survival(context);
        cmd(context, "kill @e[type=item]");
        cmd(context, "tp @s " + pos.getX() + ".5 -60 " + (pos.getZ() - 2) + ".5 0 0");
        context.waitTicks(10);
        context.getInput().lookAt(pos);
        context.waitTicks(4);
        context.getInput().holdKey(o -> o.keyAttack);
        context.waitFor(client -> client.level.getBlockState(pos).isAir(), 20 * 40);
        context.getInput().releaseKey(o -> o.keyAttack);
        context.waitTicks(30);
        String drops = context.computeOnClient(client -> {
            StringBuilder sb = new StringBuilder();
            for (var en : client.level.entitiesForRendering()) {
                if (en instanceof ItemEntity item && en.position().distanceTo(Vec3.atCenterOf(pos)) < 3) {
                    var model = item.getItem().get(DataComponents.ITEM_MODEL);
                    sb.append(item.getItem().getItem()).append(" x").append(item.getItem().getCount())
                        .append(model == null ? "" : " model " + model).append("; ");
                }
            }
            var inv = client.player.getInventory();
            for (int i = 0; i < inv.getContainerSize(); i++) {
                var stack = inv.getItem(i);
                if (!stack.isEmpty() && !stack.getItem().toString().contains("netherite_pickaxe")) {
                    var model = stack.get(DataComponents.ITEM_MODEL);
                    sb.append("picked up ").append(stack.getItem()).append(" x").append(stack.getCount())
                        .append(model == null ? "" : " model " + model).append("; ");
                }
            }
            return sb.toString();
        });
        cmd(context, "kill @e[type=item]");
        return drops.isEmpty() ? "none" : drops;
    }

    private static void cmd(ClientGameTestContext context, String command) {
        context.runOnClient(client -> client.getConnection().sendCommand(command));
        context.waitTicks(4);
    }
}
