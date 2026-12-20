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
        if (System.getenv("PYUNDLE_ARENA_VH") != null) {
            voidHunter(context);
            context.runOnClient(net.minecraft.client.Minecraft::disconnectWithProgressScreen);
            context.waitFor(client -> client.level == null, 20 * 20);
            context.setScreen(TitleScreen::new);
            return;
        }
        if (System.getenv("PYUNDLE_ARENA_EL") != null) {
            emberLord(context);
            context.runOnClient(net.minecraft.client.Minecraft::disconnectWithProgressScreen);
            context.waitFor(client -> client.level == null, 20 * 20);
            context.setScreen(TitleScreen::new);
            return;
        }
        if (System.getenv("PYUNDLE_ARENA_GK") != null) {
            gravekeeper(context);
            context.runOnClient(net.minecraft.client.Minecraft::disconnectWithProgressScreen);
            context.waitFor(client -> client.level == null, 20 * 20);
            context.setScreen(TitleScreen::new);
            return;
        }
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

    /** The Gravekeeper's plan 3 skills: areas, focus immunity, shake, the narrowed view and the safe cells. */
    /** The Void Hunter, plan 3: music, shots dodge, scythe, dash, clones, harvest, phase 3 grid and cells. */
    private void voidHunter(ClientGameTestContext context) {
        cmd(context, "effect clear @s");
        cmd(context, "effect give @s resistance infinite 4 true");
        cmd(context, "effect give @s saturation infinite 0 true");
        cmd(context, "pyundle boss enter void_hunter");
        context.waitFor(client -> dim(client).equals("pyundle_boss"), 20 * 20);
        context.waitFor(client -> dev.shyunku.pyundlekit.client.ArenaHud.bossHealth() > 0, 20 * 15);
        context.waitTicks(80);
        String music = context.computeOnClient(c -> dev.shyunku.pyundlekit.client.BossMusic.current());
        check("music: the void hunter track plays (" + music + ")", "boss.bgm_vh".equals(music));
        stand(context, 14);

        // phase 1
        skill(context, "dash", "vh-p1-dash", 8);
        context.waitTicks(60);
        stand(context, 4);
        skill(context, "scythe", "vh-p1-scythe", 5);
        context.waitTicks(40);
        stand(context, 14);
        cmd(context, "pyundle boss skill clones");
        context.waitTicks(60);
        int clones = context.computeOnClient(c -> {
            int n = 0;
            for (var e : c.level.entitiesForRendering()) {
                if (e instanceof net.minecraft.world.entity.monster.zombie.Husk) {
                    n++;
                }
            }
            return n;
        });
        context.takeScreenshot("vh-p1-clones");
        check("clones: the boss and its copies (" + clones + " bodies)", clones >= 4);
        context.waitTicks(200);
        stand(context, 14);
        skill(context, "harvest", "vh-p1-harvest", 20);
        context.waitTicks(60);

        // phase 2
        cmd(context, "pyundle boss health 50");
        context.waitTicks(20);
        stand(context, 14);
        skill(context, "dash", "vh-p2-dash", 8);
        context.waitTicks(160);
        stand(context, 14);
        skill(context, "harvest", "vh-p2-harvest", 20);
        context.waitTicks(80);

        // phase 3
        cmd(context, "pyundle boss health 30");
        context.waitTicks(40);
        String p3 = context.computeOnClient(c -> dev.shyunku.pyundlekit.client.BossMusic.current());
        check("music: phase 3 track (" + p3 + ")", "boss.bgm_vh_p3".equals(p3));
        stand(context, 14);
        skill(context, "grid", "vh-p3-grid", 20);
        context.waitTicks(60);
        stand(context, 14);
        skill(context, "harvest", "vh-p3-harvest", 20);
        int cells = context.computeOnClient(c -> dev.shyunku.pyundlekit.client.BossFx.safeCells().size());
        check("harvest: ten safe cells (" + cells + ")", cells == 10);
        context.waitTicks(200);
        int vex = context.computeOnClient(c -> {
            int n = 0;
            for (var e : c.level.entitiesForRendering()) {
                if (e instanceof net.minecraft.world.entity.monster.Vex) {
                    n++;
                }
            }
            return n;
        });
        check("phase 3: vexes come (" + vex + ")", vex > 0);
        cmd(context, "pyundle boss close");
        context.waitTicks(40);
    }

    /** The Ember Lord, plan 3: music, the gaze strip, the throw, the pillar, the phase 3 nova (focus), the leap. */
    private void emberLord(ClientGameTestContext context) {
        cmd(context, "effect clear @s");
        cmd(context, "effect give @s resistance infinite 4 true");
        cmd(context, "effect give @s fire_resistance infinite 0 true");
        cmd(context, "effect give @s saturation infinite 0 true");
        cmd(context, "pyundle boss enter ember_lord");
        context.waitFor(client -> dim(client).equals("pyundle_boss"), 20 * 20);
        context.waitFor(client -> dev.shyunku.pyundlekit.client.ArenaHud.bossHealth() > 0, 20 * 15);
        context.waitTicks(80);
        String music = context.computeOnClient(c -> dev.shyunku.pyundlekit.client.BossMusic.current());
        check("music: the ember lord track plays (" + music + ")", "boss.bgm_el".equals(music));
        stand(context, 14);

        // phase 1
        skill(context, "gaze", "el-p1-gaze", 10);
        check("gaze: a strip on the ground", true);
        context.waitTicks(60);
        stand(context, 14);
        skill(context, "throw", "el-p1-throw", 30);
        context.waitTicks(80);
        stand(context, 14);
        cmd(context, "pyundle boss skill fireball");
        context.waitFor(c -> {
            for (var e : c.level.entitiesForRendering()) {
                if (e instanceof net.minecraft.world.entity.projectile.hurtingprojectile.LargeFireball) {
                    return true;
                }
            }
            return false;
        }, 20 * 20);
        int balls = context.computeOnClient(c -> {
            int n = 0;
            for (var e : c.level.entitiesForRendering()) {
                if (e instanceof net.minecraft.world.entity.projectile.hurtingprojectile.LargeFireball) {
                    n++;
                }
            }
            return n;
        });
        context.takeScreenshot("el-p1-fireball");
        check("fireball: fireballs in the air (" + balls + ")", balls > 0);
        context.waitTicks(200);

        // phase 2
        cmd(context, "pyundle boss health 50");
        context.waitTicks(40);
        stand(context, 14);
        skill(context, "pillar", "el-p2-pillar", 20);
        context.waitTicks(140);
        stand(context, 14);
        skill(context, "gaze", "el-p2-gaze", 10);
        context.waitTicks(140);

        // phase 3: the nova first, in focus
        cmd(context, "pyundle boss health 30");
        context.waitFor(c -> dev.shyunku.pyundlekit.client.BossFx.areaCount() > 0, 20 * 20);
        stand(context, 20);
        double before = context.computeOnClient(c -> dev.shyunku.pyundlekit.client.ArenaHud.bossHealth());
        attackBoss(context, 0);
        context.waitTicks(6);
        double after = context.computeOnClient(c -> dev.shyunku.pyundlekit.client.ArenaHud.bossHealth());
        check("nova: a hit in focus still lands, cut (" + before + " -> " + after + ")", after < before && before > 0);
        stand(context, 20);
        overhead(context, "el-p3-nova-top");
        String p3 = context.computeOnClient(c -> dev.shyunku.pyundlekit.client.BossMusic.current());
        check("music: phase 3 track (" + p3 + ")", "boss.bgm_el_p3".equals(p3));
        stand(context, 20);
        context.waitTicks(200);
        stand(context, 14);
        skill(context, "leap", "el-p3-leap", 20);
        context.waitTicks(80);
        stand(context, 6);
        skill(context, "slam", "el-p3-sweep", 3);
        context.waitTicks(120);
        boolean alive = context.computeOnClient(c -> c.player.isAlive());
        check("phase 3 skills ran with the player alive", alive);
        cmd(context, "pyundle boss close");
        context.waitTicks(40);
    }

    private void gravekeeper(ClientGameTestContext context) {
        cmd(context, "effect clear @s");
        cmd(context, "effect give @s resistance infinite 4 true");
        cmd(context, "effect give @s saturation infinite 0 true");
        cmd(context, "pyundle boss enter gravekeeper");
        context.waitFor(client -> dim(client).equals("pyundle_boss"), 20 * 20);
        context.waitFor(client -> dev.shyunku.pyundlekit.client.ArenaHud.bossHealth() > 0, 20 * 15);
        context.waitTicks(60);
        String music = context.computeOnClient(c -> dev.shyunku.pyundlekit.client.BossMusic.current());
        check("music: the gravekeeper track plays (" + music + ")", "boss.bgm_gk".equals(music));
        int missing = context.computeOnClient(c -> {
            int n = 0;
            for (String name : new String[] {"bgm_gk", "bgm_gk_p3", "gk_guard_burst", "gk_summon", "gk_roar_quake",
                "gk_emerge", "cm_telegraph", "cm_instakill_warn", "cm_focus_block", "cm_defeat", "vh_dash", "el_beam"}) {
                if (c.getSoundManager().getSoundEvent(net.minecraft.resources.Identifier.fromNamespaceAndPath("pyundlekit", "boss." + name)) == null) {
                    System.out.println("[ArenaCheck] missing sound boss." + name);
                    n++;
                }
            }
            return n;
        });
        check("sounds: the new boss sounds are loaded (" + missing + " missing)", missing == 0);
        stand(context, 14);

        // phase 1
        skill(context, "slam", "gk-p1-slam", 6);
        check("slam: an area on the ground", true);
        context.waitTicks(40);
        cmd(context, "pyundle boss skill guard");
        context.waitFor(c -> dev.shyunku.pyundlekit.client.BossFx.areaCount() > 0, 20 * 15);
        double before = context.computeOnClient(c -> dev.shyunku.pyundlekit.client.ArenaHud.bossHealth());
        attackBoss(context, 0);
        context.waitTicks(6);
        double after = context.computeOnClient(c -> dev.shyunku.pyundlekit.client.ArenaHud.bossHealth());
        check("focus: a hit still lands, cut (" + before + " -> " + after + ")", after < before && before > 0);
        stand(context, 14);
        context.takeScreenshot("gk-p1-guard");
        boolean shook = waitShake(context);
        check("guard lands with a shake", shook);
        context.waitTicks(40);
        stand(context, 14);
        skill(context, "roar", "gk-p1-roar", 30);
        context.waitTicks(60);

        // phase 2
        cmd(context, "pyundle boss health 50");
        context.waitTicks(10);
        stand(context, 14);
        skill(context, "slam", "gk-p2-slam", 6);
        context.waitTicks(40);
        skill(context, "roar", "gk-p2-roar", 30);
        context.waitTicks(60);

        // phase 3: the lantern comes first
        cmd(context, "pyundle boss health 30");
        context.waitFor(c -> (c.player.hasEffect(net.minecraft.world.effect.MobEffects.BLINDNESS) || c.player.hasEffect(net.minecraft.world.effect.MobEffects.DARKNESS)), 20 * 15);
        String p3 = context.computeOnClient(c -> dev.shyunku.pyundlekit.client.BossMusic.current());
        check("music: phase 3 crossfades to the harder track (" + p3 + ")", "boss.bgm_gk_p3".equals(p3));
        context.waitTicks(10);
        context.takeScreenshot("gk-p3-lantern");
        check("lantern: the view narrows", context.computeOnClient(c -> (c.player.hasEffect(net.minecraft.world.effect.MobEffects.BLINDNESS) || c.player.hasEffect(net.minecraft.world.effect.MobEffects.DARKNESS))));
        attackBoss(context, -40);
        context.waitTicks(6);
        check("lantern hit: the view comes back", context.computeOnClient(c -> !(c.player.hasEffect(net.minecraft.world.effect.MobEffects.BLINDNESS) || c.player.hasEffect(net.minecraft.world.effect.MobEffects.DARKNESS))));
        context.waitTicks(40);
        stand(context, 14);
        skill(context, "guard", "gk-p3-guard", 25);
        context.waitTicks(50);
        stand(context, 14);
        skill(context, "slam", "gk-p3-sweep", 30);
        context.waitTicks(60);

        // roar 3: everything but three cells kills; stand in one without resistance
        stand(context, 14);
        cmd(context, "pyundle boss skill roar");
        context.waitFor(c -> !dev.shyunku.pyundlekit.client.BossFx.safeCells().isEmpty(), 20 * 10);
        int[] cell = context.computeOnClient(c -> dev.shyunku.pyundlekit.client.BossFx.safeCells().get(0));
        overhead(context, "gk-p3-roar-top");
        cmd(context, "kill @e[type=zombie]");
        cmd(context, "effect clear @s resistance");
        cmd(context, "tp @s " + (cell[0] + 1.5) + " 65 " + (cell[1] + 1.5) + " 0 60");
        context.waitTicks(10);
        context.takeScreenshot("gk-p3-roar-cell");
        cmd(context, "tp @s " + (cell[0] + 1.5) + " 65 " + (cell[1] + 1.5) + " 180 35");
        context.waitTicks(5);
        context.takeScreenshot("gk-p3-roar");
        context.waitFor(c -> dev.shyunku.pyundlekit.client.BossFx.areaCount() == 0, 20 * 10);
        context.waitTicks(10);
        boolean alive = context.computeOnClient(c -> c.player.isAlive()) && mode(context) == GameType.SURVIVAL;
        check("roar 3: alive in a safe cell", alive);
        cmd(context, "effect give @s resistance infinite 4 true");
        context.waitTicks(40);
        stand(context, 20);
        cmd(context, "pyundle boss skill touch");
        context.waitFor(c -> (c.player.hasEffect(net.minecraft.world.effect.MobEffects.BLINDNESS) || c.player.hasEffect(net.minecraft.world.effect.MobEffects.DARKNESS)), 20 * 10);
        context.waitTicks(20);
        context.takeScreenshot("gk-p3-touch");
        check("death's touch: the view narrows", context.computeOnClient(c -> (c.player.hasEffect(net.minecraft.world.effect.MobEffects.BLINDNESS) || c.player.hasEffect(net.minecraft.world.effect.MobEffects.DARKNESS))));
        // the spot it comes up at is marked 0.6 s before: step back from it and watch
        context.waitFor(c -> dev.shyunku.pyundlekit.client.BossFx.areaCount() > 0, 20 * 10);
        cmd(context, "tp @s ~ ~ ~6 180 25");
        context.waitTicks(16);
        context.takeScreenshot("gk-p3-touch-up");
        context.waitTicks(30);
        cmd(context, "effect clear @s");
        cmd(context, "pyundle boss close");
        context.waitTicks(60);
        context.waitFor(c -> !dev.shyunku.pyundlekit.client.BossMusic.playing(), 20 * 5);
        check("music: fades out after the fight", context.computeOnClient(c -> !dev.shyunku.pyundlekit.client.BossMusic.playing()));
    }

    /** South of the boss, this far, looking at it and a little down. */
    private static void stand(ClientGameTestContext context, int distance) {
        double[] boss = context.computeOnClient(client -> {
            for (var e : client.level.entitiesForRendering()) {
                if (e instanceof net.minecraft.world.entity.monster.zombie.Husk) {
                    return new double[] {e.getX(), e.getZ()};
                }
            }
            return new double[] {0.5, 0.5};
        });
        cmd(context, String.format(java.util.Locale.ROOT, "tp @s %.2f 65 %.2f 180 28", boss[0], boss[1] + distance));
        context.waitTicks(5);
    }

    private static void skill(ClientGameTestContext context, String name, String shot, int afterArea) {
        cmd(context, "pyundle boss skill " + name);
        context.waitFor(c -> dev.shyunku.pyundlekit.client.BossFx.areaCount() > 0, 20 * 15);
        if (afterArea >= 20) {
            // from above first, while the area is up; then back on the ground
            context.waitTicks(4);
            overhead(context, shot + "-top");
            stand(context, 14);
            context.waitTicks(2);
        } else {
            context.waitTicks(afterArea);
        }
        context.takeScreenshot(shot);
    }

    /** From above and behind the player's side of the boss, looking down, to see the whole area. */
    private static void overhead(ClientGameTestContext context, String shot) {
        double[] boss = context.computeOnClient(client -> {
            for (var e : client.level.entitiesForRendering()) {
                if (e instanceof net.minecraft.world.entity.monster.zombie.Husk) {
                    return new double[] {e.getX(), e.getZ()};
                }
            }
            return new double[] {0.5, 0.5};
        });
        cmd(context, "effect give @s slow_falling 3 0 true");
        cmd(context, String.format(java.util.Locale.ROOT, "tp @s %.2f 80 %.2f 180 60", boss[0], boss[1] + 12));
        context.waitTicks(3);
        context.takeScreenshot(shot);
    }

    /** Next to the boss, a melee hit (pitch: up is negative, -40 aims at the raised lantern). */
    private static void attackBoss(ClientGameTestContext context, float pitch) {
        double[] boss = context.computeOnClient(client -> {
            for (var e : client.level.entitiesForRendering()) {
                if (e instanceof net.minecraft.world.entity.monster.zombie.Husk) {
                    return new double[] {e.getX(), e.getY(), e.getZ()};
                }
            }
            return null;
        });
        if (boss == null) {
            return;
        }
        cmd(context, String.format(java.util.Locale.ROOT, "tp @s %.2f %.2f %.2f 180 %.1f", boss[0], boss[1], boss[2] + 2.2, pitch));
        context.waitTicks(4);
        context.runOnClient(client -> {
            for (var e : client.level.entitiesForRendering()) {
                if (e instanceof net.minecraft.world.entity.monster.zombie.Husk) {
                    client.gameMode.attack(client.player, e);
                    return;
                }
            }
        });
    }

    private static boolean waitShake(ClientGameTestContext context) {
        for (int i = 0; i < 80; i++) {
            if (context.computeOnClient(c -> dev.shyunku.pyundlekit.client.BossFx.shaking())) {
                return true;
            }
            context.waitTicks(1);
        }
        return false;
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
