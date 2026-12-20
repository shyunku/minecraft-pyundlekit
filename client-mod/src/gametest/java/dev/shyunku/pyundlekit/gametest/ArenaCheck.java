package dev.shyunku.pyundlekit.gametest;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.GameType;

/**
 * #36 plan 3 boss arena, end to end on the test server: entry moves the player into the arena world after the
 * countdown, the floor is the boss's, blocks cannot be broken, a death costs a life and comes back after 8 s, losing
 * every life fails the run and sends the player home; a second run ends in a kill and the player goes home 30 s later.
 * Runs only when PYUNDLE_ARENA_CHECK (host:port) is set. Prints "[ArenaCheck] PASS/FAIL ..." lines.
 */
public final class ArenaCheck implements FabricClientGameTest {
    private int fails;

    @Override
    public void runTest(ClientGameTestContext context) {
        String address = System.getenv("PYUNDLE_ARENA_CHECK");
        if (address == null || address.isBlank()) {
            return;
        }
        context.getInput().resizeWindow(1280, 720);
        context.runOnClient(client -> {
            client.options.guiScale().set(2);
            org.lwjgl.sdl.SDLVideo.SDL_SetWindowPosition(client.getWindow().handle(), 2560 + 200, 120);
            String pack = System.getenv("PYUNDLE_BM_PACK");
            if (pack != null && !pack.isBlank()) {
                try {
                    java.nio.file.Files.copy(java.nio.file.Path.of(pack), client.getResourcePackDirectory().resolve("bettermodel.zip"),
                        java.nio.file.StandardCopyOption.REPLACE_EXISTING);
                } catch (java.io.IOException exception) {
                    throw new RuntimeException(exception);
                }
                client.getResourcePackRepository().reload();
                client.getResourcePackRepository().addPack("file/bettermodel.zip");
                client.options.updateResourcePacks(client.getResourcePackRepository());
            }
        });
        context.runOnClient(net.minecraft.client.Minecraft::reloadResourcePacks);
        context.waitTicks(40);
        context.runOnClient(client -> ConnectScreen.startConnecting(new TitleScreen(), client, ServerAddress.parseString(address),
            new ServerData("pyundle-test", address, ServerData.Type.OTHER), false, null));
        context.waitFor(client -> client.player != null && client.level != null, 20 * 60);
        context.waitTicks(100);
        context.setScreen(() -> null);
        cmd(context, "difficulty normal");
        cmd(context, "tp @s 700.5 -60 700.5");
        cmd(context, "gamemode survival");
        cmd(context, "pyundle boss close");
        context.waitTicks(40);
        if (System.getenv("PYUNDLE_ARENA_SCREENS") != null) {
            screens(context);
            context.runOnClient(net.minecraft.client.Minecraft::disconnectWithProgressScreen);
            context.waitFor(client -> client.level == null, 20 * 20);
            context.setScreen(TitleScreen::new);
            return;
        }
        if (System.getenv("PYUNDLE_ARENA_MENU_ONLY") != null) {
            // the menu snapshot now carries the party tab; it must still build and open
            context.runOnClient(client -> dev.shyunku.pyundlekit.client.PyundleKitClient.requestMenu("friends"));
            context.waitFor(client -> client.gui.screen() instanceof dev.shyunku.pyundlekit.client.PyundleMenuScreen, 20 * 10);
            context.waitTicks(10);
            context.takeScreenshot("party-menu-friends");
            context.setScreen(() -> null);
            context.runOnClient(client -> client.player.connection.sendCommand("파티 초대 Player0"));
            context.waitTicks(20);
            context.runOnClient(net.minecraft.client.Minecraft::disconnectWithProgressScreen);
            context.waitFor(client -> client.level == null, 20 * 20);
            context.setScreen(TitleScreen::new);
            return;
        }
        if (System.getenv("PYUNDLE_ARENA_RAYS_ONLY") != null) {
            String only = System.getenv("PYUNDLE_ARENA_RAYS_ONLY");
            for (String boss : new String[] {"gravekeeper", "ember_lord", "void_hunter"}) {
                if (only.equals("1") || only.contains(boss)) {
                    rays(context, boss);
                }
            }
            context.runOnClient(net.minecraft.client.Minecraft::disconnectWithProgressScreen);
            context.waitFor(client -> client.level == null, 20 * 20);
            context.setScreen(TitleScreen::new);
            return;
        }

        // run 1: entry, rules, deaths, fail
        cmd(context, "pyundle boss enter gravekeeper");
        context.waitTicks(40);
        check("still home during the countdown (" + dim(context) + ")", dim(context).equals("overworld"));
        context.waitFor(client -> dim(client).equals("pyundle_boss"), 20 * 15);
        context.waitTicks(20);
        check("moved into the arena world (" + dim(context) + ")", dim(context).equals("pyundle_boss"));
        BlockPos feet = context.computeOnClient(client -> client.player.blockPosition());
        String floor = block(context, feet.below());
        check("floor under the player is dirt (" + floor + " at " + feet.below() + ")", floor.equals("minecraft:dirt"));
        double fromCenter = context.computeOnClient(client -> Math.hypot(client.player.getX() - 0.5, client.player.getZ() - 0.5));
        check("came in at the edge (" + Math.round(fromCenter) + " from the centre)", fromCenter > 40 && fromCenter < 50);
        String roof = block(context, new BlockPos(0, 64 + 24, 0));
        check("roof at height 24 (" + roof + ")", !roof.equals("minecraft:air"));
        context.waitTicks(60);
        int bosses = context.computeOnClient(client -> {
            int n = 0;
            for (var e : client.level.entitiesForRendering()) {
                if (e instanceof net.minecraft.world.entity.monster.zombie.Husk) {
                    n++;
                }
            }
            return n;
        });
        check("the boss is there (" + bosses + " husk)", bosses >= 1);

        // a block of the floor cannot be broken
        BlockPos under = feet.below();
        context.runOnClient(client -> client.gameMode.startDestroyBlock(under, net.minecraft.core.Direction.UP));
        context.waitTicks(60);
        context.runOnClient(client -> client.gameMode.stopDestroyBlock());
        context.waitTicks(10);
        check("floor block survives mining (" + block(context, under) + ")", block(context, under).equals("minecraft:dirt"));

        // first death: spectator, back after 8 s
        cmd(context, "kill @s");
        context.waitTicks(30);
        check("first death: spectator in the arena (" + mode(context) + ", " + dim(context) + ")",
            mode(context) == GameType.SPECTATOR && dim(context).equals("pyundle_boss"));
        context.waitTicks(20 * 6);
        check("still waiting at 7 s (" + mode(context) + ")", mode(context) == GameType.SPECTATOR);
        context.waitTicks(20 * 3);
        check("back on foot after 8 s (" + mode(context) + ")", mode(context) == GameType.SURVIVAL);
        float hp = context.computeOnClient(client -> client.player.getHealth());
        check("full health after coming back (" + hp + ")", hp >= 19.9f);
        // second death: 16 s
        cmd(context, "kill @s");
        context.waitTicks(20 * 12);
        check("second death still waiting at 12 s (" + mode(context) + ")", mode(context) == GameType.SPECTATOR);
        context.waitTicks(20 * 6);
        check("back on foot after 16 s (" + mode(context) + ")", mode(context) == GameType.SURVIVAL);
        // third death: no life left, the run fails, home after 5 s
        cmd(context, "kill @s");
        context.waitTicks(20 * 3);
        check("last life lost: watching (" + mode(context) + ")", mode(context) == GameType.SPECTATOR);
        context.waitFor(client -> dim(client).equals("overworld"), 20 * 15);
        context.waitTicks(20);
        check("failed run sends the player home (" + dim(context) + ", " + mode(context) + ")",
            dim(context).equals("overworld") && mode(context) == GameType.SURVIVAL);
        double homeD = context.computeOnClient(client -> Math.hypot(client.player.getX() - 700.5, client.player.getZ() - 700.5));
        check("home is where the player stood (" + Math.round(homeD) + " away)", homeD < 2);

        // run 2: kill, out 30 s later
        cmd(context, "pyundle boss enter gravekeeper");
        context.waitFor(client -> dim(client).equals("pyundle_boss"), 20 * 15);
        context.waitTicks(20 * 4);
        cmd(context, "pyundle boss health 1");
        cmd(context, "damage @e[tag=pyundle_boss,limit=1] 60 minecraft:player_attack by @s");
        context.waitTicks(20 * 5);
        check("boss killed: still in the arena (" + dim(context) + ")", dim(context).equals("pyundle_boss"));
        context.waitFor(client -> dim(client).equals("overworld"), 20 * 40);
        check("home 30 s after the kill (" + dim(context) + ")", dim(context).equals("overworld"));

        // death rays of all three, as pictures
        for (String boss : new String[] {"gravekeeper", "ember_lord", "void_hunter"}) {
            rays(context, boss);
        }

        System.out.println("[ArenaCheck] DONE fails=" + fails);
        context.runOnClient(net.minecraft.client.Minecraft::disconnectWithProgressScreen);
        context.waitFor(client -> client.level == null, 20 * 20);
        context.setScreen(TitleScreen::new);
    }

    private void rays(ClientGameTestContext context, String boss) {
        cmd(context, "pyundle boss enter " + boss);
        context.waitFor(client -> dim(client).equals("pyundle_boss"), 20 * 15);
        context.waitTicks(20 * 4);
        cmd(context, "effect give @s resistance 60 4 true");
        // stand 12 blocks from the boss, looking at it
        context.runOnClient(client -> {
            for (var e : client.level.entitiesForRendering()) {
                if (e instanceof net.minecraft.world.entity.monster.zombie.Husk) {
                    double x = e.getX();
                    double z = e.getZ() + 12;
                    client.getConnection().sendCommand(String.format(java.util.Locale.ROOT, "tp @s %.1f %.1f %.1f facing %.1f %.1f %.1f",
                        x, e.getY(), z, x, e.getY() + 2.5, e.getZ()));
                    client.getConnection().sendCommand("attribute @e[type=husk,limit=1,sort=nearest] movement_speed base set 0");
                    break;
                }
            }
        });
        context.waitTicks(20);
        context.runOnClient(client -> client.options.chatVisibility().set(net.minecraft.world.entity.player.ChatVisiblity.HIDDEN));
        context.waitTicks(5);
        context.takeScreenshot("rays-" + boss + "-before");
        cmd(context, "pyundle boss health 0.3");
        cmd(context, "damage @e[tag=pyundle_boss,limit=1] 60 minecraft:player_attack by @s");
        for (int i = 0; i < 12; i++) {
            context.waitTicks(10);
            context.takeScreenshot("rays-" + boss + "-" + String.format("%02d", i));
        }
        context.runOnClient(client -> client.options.chatVisibility().set(net.minecraft.world.entity.player.ChatVisiblity.FULL));
        cmd(context, "pyundle boss close");
        context.waitFor(client -> dim(client).equals("overworld"), 20 * 20);
        context.waitTicks(40);
    }

    private static String dim(ClientGameTestContext context) {
        return context.computeOnClient(ArenaCheck::dim);
    }

    private static String dim(net.minecraft.client.Minecraft client) {
        return client.level == null ? "" : client.level.dimension().identifier().getPath();
    }

    private static GameType mode(ClientGameTestContext context) {
        return context.computeOnClient(client -> client.gameMode.getPlayerMode());
    }

    private static String block(ClientGameTestContext context, BlockPos pos) {
        return context.computeOnClient(client -> net.minecraft.core.registries.BuiltInRegistries.BLOCK
            .getKey(client.level.getBlockState(pos).getBlock()).toString());
    }

    private void check(String what, boolean ok) {
        if (!ok) {
            fails++;
        }
        System.out.println("[ArenaCheck] " + (ok ? "PASS " : "FAIL ") + what);
    }

    /** Arena mock round 2 screens: the party tab, the entry window, the loading screen, then the arena. */
    private void screens(ClientGameTestContext context) {
        context.runOnClient(client -> dev.shyunku.pyundlekit.client.PyundleKitClient.requestMenu("party"));
        context.waitFor(client -> client.gui.screen() instanceof dev.shyunku.pyundlekit.client.PyundleMenuScreen, 20 * 10);
        context.waitTicks(10);
        context.takeScreenshot("arena-party-tab");
        context.setScreen(() -> null);
        cmd(context, "clear @s");
        cmd(context, "pyundle boss seal gravekeeper 1");
        context.waitTicks(10);
        context.runOnClient(client -> client.player.getInventory().setSelectedSlot(0));
        context.waitTicks(5);
        context.runOnClient(client -> client.gameMode.useItem(client.player, net.minecraft.world.InteractionHand.MAIN_HAND));
        boolean asked = context.computeOnClient(client -> true);
        context.waitFor(client -> client.gui.screen() instanceof dev.shyunku.pyundlekit.client.ArenaScreens.Ask, 20 * 10);
        context.waitTicks(10);
        context.takeScreenshot("arena-ask");
        check("entry window opened", asked);
        context.runOnClient(client -> {
            if (client.gui.screen() instanceof dev.shyunku.pyundlekit.client.ArenaScreens.Ask ask) {
                com.google.gson.JsonObject m = new com.google.gson.JsonObject();
                m.addProperty("t", "arena");
                m.addProperty("id", ask.id);
                m.addProperty("a", "enter");
                dev.shyunku.pyundlekit.client.PyundleKitClient.send(m);
            }
        });
        context.waitFor(client -> client.gui.screen() instanceof dev.shyunku.pyundlekit.client.ArenaScreens.Loading, 20 * 10);
        context.waitTicks(40);
        context.takeScreenshot("arena-loading");
        int seals = context.computeOnClient(client -> client.player.getInventory().countItem(net.minecraft.world.item.Items.ECHO_SHARD));
        check("loading screen up", true);
        context.waitFor(client -> dim(client).equals("pyundle_boss"), 20 * 20);
        context.waitTicks(40);
        context.takeScreenshot("arena-in");
        check("in the arena, loading screen gone (" + context.computeOnClient(client -> String.valueOf(client.gui.screen())) + ")",
            context.computeOnClient(client -> !(client.gui.screen() instanceof dev.shyunku.pyundlekit.client.ArenaScreens.Loading)));
        System.out.println("[ArenaCheck] seal-like echo shards left: " + seals);
        // HUD mock round 3: layered bar, time bar, party panel
        double[] a = dev.shyunku.pyundlekit.client.ArenaHud.layers(13262, 13262);
        check("13262: 132 layers, full (" + a[0] + "/" + a[1] + ")", a[0] == 132 && a[1] == 132 && a[2] == 1);
        double[] b = dev.shyunku.pyundlekit.client.ArenaHud.layers(150, 13262);
        check("150 of 13262: last layer of 162 (" + a[2] + ")", b[0] == 1 && Math.abs(b[2] - 150 / 162.0) < 1e-9);
        double[] c = dev.shyunku.pyundlekit.client.ArenaHud.layers(213, 13262);
        check("213 of 13262: second layer half (" + c[0] + ", " + c[2] + ")", c[0] == 2 && Math.abs(c[2] - 0.51) < 1e-9);
        context.waitTicks(80);
        cmd(context, "pyundle boss health 57.3");
        context.waitTicks(20);
        context.takeScreenshot("arena-hud");
        cmd(context, "pyundle boss health 1.5");
        context.waitTicks(20);
        context.takeScreenshot("arena-hud-last");
        cmd(context, "kill @s");
        context.waitTicks(50);
        context.takeScreenshot("arena-hud-down");
        context.waitTicks(200);
        cmd(context, "pyundle boss close");
        context.waitTicks(60);
    }

    private static void cmd(ClientGameTestContext context, String command) {
        context.runOnClient(client -> client.getConnection().sendCommand(command));
        context.waitTicks(4);
    }
}
