package dev.shyunku.pyundlekit.gametest;

import com.mojang.datafixers.util.Pair;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;

/**
 * Captures plain game screens (a player standing in front of you, an open landscape, the inventory)
 * used as backgrounds for design mocks. Runs only with PYUNDLE_JOIN_MOCK=1.
 */
public final class JoinMockCaptureTest implements FabricClientGameTest {
    @Override
    public void runTest(ClientGameTestContext context) {
        if (!"1".equals(System.getenv("PYUNDLE_JOIN_MOCK"))) {
            return;
        }
        context.runOnClient(client -> {
            client.options.getSoundSourceOptionInstance(net.minecraft.sounds.SoundSource.MASTER).set(0.0);
            client.options.guiScale().set(2);
            client.resizeGui();
        });
        context.getInput().resizeWindow(1280, 720);
        String seed = System.getenv().getOrDefault("PYUNDLE_JOIN_MOCK_SEED", "pyundle");
        try (TestSingleplayerContext world = context.worldBuilder()
            .setUseConsistentSettings(false)
            .adjustSettings(state -> state.setSeed(seed))
            .create()) {
            world.getConnection().waitForChunksRender();
            TestServerContext server = world.getServer();
            String fixed = System.getenv("PYUNDLE_JOIN_MOCK_POS");
            BlockPos plains = fixed != null ? parsePos(fixed) : server.computeOnServer(s -> {
                Pair<BlockPos, ?> found = s.overworld().findClosestBiome3d(
                    biome -> biome.is(Biomes.PLAINS), BlockPos.ZERO.atY(80), 3000, 32, 64);
                BlockPos center = found == null ? BlockPos.ZERO : found.getFirst();
                return findFlatGrass(s.overworld(), center);
            });
            for (String command : new String[] {
                "gamerule announce_advancements false", "time set 1000", "weather clear",
                "gamerule advance_time false", "gamerule advance_weather false",
                "gamerule locator_bar false", "gamerule spawn_mobs false", "difficulty peaceful",
                "gamemode survival @a", "effect give @a resistance infinite 4 true",
                "clear @a", "xp set @a 12 levels", "xp set @a 40 points",
                "item replace entity @a hotbar.0 with iron_sword",
                "item replace entity @a hotbar.1 with iron_pickaxe",
                "item replace entity @a hotbar.2 with bread 24",
                "item replace entity @a hotbar.3 with torch 48",
                "item replace entity @a hotbar.4 with oak_log 37",
                "item replace entity @a hotbar.5 with cobblestone 64",
                "item replace entity @a hotbar.6 with potion[potion_contents={potion:\"water\"}] 3",
                "item replace entity @a hotbar.7 with compass",
                "item replace entity @a inventory.0 with diamond 5",
                "item replace entity @a inventory.1 with iron_ingot 21",
                "item replace entity @a inventory.2 with emerald 7",
                "item replace entity @a inventory.3 with white_wool 16",
                "item replace entity @a inventory.9 with wheat_seeds 12",
                "item replace entity @a inventory.10 with coal 30",
                "tp @a " + plains.getX() + " 200 " + plains.getZ() + " 0 0",
            }) {
                server.runCommand(command);
            }
            context.waitTicks(40);
            server.runCommand("tp @a " + plains.getX() + ".5 " + plains.getY() + " " + plains.getZ() + ".5 0 0");
            context.waitTicks(20);
            // Clear plants and leaves in front so the person is visible.
            server.runCommand("execute as @a at @s run fill ~-5 ~ ~1 ~5 ~1 ~12 air replace short_grass");
            server.runCommand("execute as @a at @s run fill ~-5 ~ ~1 ~5 ~1 ~12 air replace tall_grass");
            world.getConnection().waitForChunksRender();
            context.runOnClient(client -> client.player.getInventory().setSelectedSlot(8));
            context.waitTicks(20);

            // A player-looking mannequin 5 blocks ahead, facing us.
            server.runCommand("execute as @a at @s rotated ~ 0 positioned ^ ^ ^5 positioned over motion_blocking_no_leaves run summon minecraft:mannequin ~ ~ ~ {CustomName:{text:\"민수\"},CustomNameVisible:true,hide_description:true,Tags:[\"m1\"]}");
            server.runCommand("execute as @e[tag=m1] at @s run tp @s ~ ~ ~ facing entity @p");
            context.waitTicks(10);
            server.runCommand("execute as @a at @s anchored eyes facing entity @e[tag=m1,limit=1] feet run tp @s ~ ~ ~ ~ ~-7");
            context.waitTicks(20);
            clearOverlays(context);
            context.takeScreenshot("mock-near");
            shootClean(context, "mock-near-clean");

            // Farther (9 blocks) for the label size comparison.
            server.runCommand("execute as @e[tag=m1] at @s rotated as @p positioned ^ ^ ^4 positioned over motion_blocking_no_leaves run tp @s ~ ~ ~");
            server.runCommand("execute as @e[tag=m1] at @s run tp @s ~ ~ ~ facing entity @p");
            context.waitTicks(10);
            server.runCommand("execute as @a at @s anchored eyes facing entity @e[tag=m1,limit=1] feet run tp @s ~ ~ ~ ~ ~-4");
            context.waitTicks(20);
            clearOverlays(context);
            context.takeScreenshot("mock-near9");
            shootClean(context, "mock-near9-clean");

            // Open landscape from a little higher, four directions.
            server.runCommand("kill @e[tag=m1]");
            server.runCommand("execute as @a at @s run tp @s ~ ~2 ~");
            for (int i = 0; i < 4; i++) {
                server.runCommand("execute as @a at @s run tp @s ~ ~ ~ " + (i * 90) + " 4");
                context.waitTicks(30);
                world.getConnection().waitForChunksRender();
                clearOverlays(context);
                context.takeScreenshot("mock-far" + i);
                shootClean(context, "mock-far" + i + "-clean");
            }

            context.setScreen(() -> new InventoryScreen(context.computeOnClient(client -> client.player)));
            context.waitTicks(5);
            context.takeScreenshot("mock-inventory");
            context.setScreen(() -> null);

            // Single items in known slots, so icons can be cut out without stack counts.
            String[] items = {
                "diamond", "iron_ingot", "emerald", "gold_ingot", "white_wool", "wheat_seeds", "coal", "bread", "torch",
                "oak_log", "cobblestone", "potion[potion_contents={potion:\"water\"}]", "iron_sword", "iron_pickaxe",
                "compass", "apple", "cooked_beef", "book", "arrow", "bow", "redstone", "lapis_lazuli", "string",
                "leather", "feather", "oak_planks", "glass", "chest", "furnace", "crafting_table", "iron_helmet",
                "iron_chestplate", "shield", "enchanted_book", "experience_bottle", "name_tag",
            };
            server.runCommand("clear @a");
            for (int i = 0; i < items.length; i++) {
                String slot = i < 27 ? "inventory." + i : "hotbar." + (i - 27);
                server.runCommand("item replace entity @a " + slot + " with " + items[i]);
            }
            context.waitTicks(5);
            context.setScreen(() -> new InventoryScreen(context.computeOnClient(client -> client.player)));
            context.waitTicks(5);
            context.takeScreenshot("mock-items");
            context.setScreen(() -> null);
        }
    }

    /** Finds a spot whose surface is grass and stays within 1 block of height for 12 blocks ahead. */
    private static BlockPos findFlatGrass(ServerLevel level, BlockPos center) {
        for (int r = 0; r <= 400; r += 16) {
            for (int dx = -r; dx <= r; dx += 16) {
                for (int dz = -r; dz <= r; dz += 16) {
                    if (Math.max(Math.abs(dx), Math.abs(dz)) != r) {
                        continue;
                    }
                    int x = center.getX() + dx;
                    int z = center.getZ() + dz;
                    int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
                    if (isFlatGrass(level, x, y, z)) {
                        return new BlockPos(x, y, z);
                    }
                }
            }
        }
        return center;
    }

    private static boolean isFlatGrass(ServerLevel level, int x, int y, int z) {
        for (int ox = -5; ox <= 5; ox++) {
            for (int oz = 0; oz <= 14; oz++) {
                int h = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x + ox, z + oz);
                if (Math.abs(h - y) > 1 || !level.getBlockState(new BlockPos(x + ox, h - 1, z + oz)).is(Blocks.GRASS_BLOCK)) {
                    return false;
                }
            }
        }
        return true;
    }

    /** Same view with the HUD, hand and crosshair hidden (F1). */
    private static void shootClean(ClientGameTestContext context, String name) {
        context.runOnClient(client -> { if (!client.gui.hud.isHidden()) client.gui.hud.toggle(); });
        context.waitTicks(2);
        context.takeScreenshot(name);
        context.runOnClient(client -> { if (client.gui.hud.isHidden()) client.gui.hud.toggle(); });
        context.waitTicks(2);
    }

    private static BlockPos parsePos(String text) {
        String[] parts = text.trim().split("\\s+");
        return new BlockPos(Integer.parseInt(parts[0]), Integer.parseInt(parts[1]), Integer.parseInt(parts[2]));
    }

    private static void clearOverlays(ClientGameTestContext context) {
        context.runOnClient(client -> {
            client.gui.toastManager().clear();
            client.gui.hud.getChat().clearMessages(true);
        });
        context.waitTicks(2);
    }
}
