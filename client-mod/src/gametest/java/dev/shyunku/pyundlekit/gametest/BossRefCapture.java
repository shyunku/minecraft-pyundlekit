package dev.shyunku.pyundlekit.gametest;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.resolver.ServerAddress;

/**
 * #36 boss modeling references: vanilla mobs one by one, front and side, in a plain white room without name tags or
 * HUD, and one size line-up (player, iron golem, warden, wither, the three boss target heights). 1280x720.
 * Runs only when PYUNDLE_REF_CAPTURE (host:port) is set.
 */
public final class BossRefCapture implements FabricClientGameTest {
    private record Mob(String id, double height, String extra) {
    }

    private static final Mob[] MOBS = {
        new Mob("warden", 2.9, ""),
        new Mob("iron_golem", 2.7, ""),
        new Mob("wither", 3.5, ""),
        new Mob("wither_skeleton", 2.4, "item replace entity @e[tag=ref,limit=1] weapon.mainhand with stone_sword"),
        new Mob("enderman", 2.9, ""),
        new Mob("zombie", 1.95, ""),
        new Mob("skeleton", 1.99, "item replace entity @e[tag=ref,limit=1] weapon.mainhand with bow"),
        new Mob("blaze", 1.8, ""),
        new Mob("vex", 0.8, "item replace entity @e[tag=ref,limit=1] weapon.mainhand with iron_sword"),
        new Mob("evoker", 1.95, ""),
        new Mob("ravager", 2.2, ""),
    };

    private static final double X = 400.5;
    private static final double Z = 300.5;

    @Override
    public void runTest(ClientGameTestContext context) {
        String address = System.getenv("PYUNDLE_REF_CAPTURE");
        if (address == null || address.isBlank()) {
            return;
        }
        context.getInput().resizeWindow(1280, 720);
        context.runOnClient(client -> {
            client.options.guiScale().set(2);
            client.options.getSoundSourceOptionInstance(net.minecraft.sounds.SoundSource.MASTER).set(0.0);
            org.lwjgl.sdl.SDLVideo.SDL_SetWindowPosition(client.getWindow().handle(), 2560 + 200, 120);
        });
        context.runOnClient(client -> ConnectScreen.startConnecting(new TitleScreen(), client, ServerAddress.parseString(address),
            new ServerData("pyundle-test", address, ServerData.Type.OTHER), false, null));
        context.waitFor(client -> client.player != null && client.level != null, 20 * 60);
        context.waitTicks(40);
        context.setScreen(() -> null);

        cmd(context, "gamemode creative");
        cmd(context, "time set 6000");
        cmd(context, "weather clear");
        cmd(context, "difficulty easy");
        cmd(context, "tp @s 400 -50 300");
        context.waitTicks(40);
        // a plain white room: floor, back walls on the south and east side, an invisible roof against sunburn
        cmd(context, "fill 370 -61 270 430 -61 330 white_concrete");
        cmd(context, "fill 370 -60 270 430 -30 330 air");
        cmd(context, "fill 370 -60 330 430 -35 330 white_concrete");
        cmd(context, "fill 430 -60 270 430 -35 330 white_concrete");
        cmd(context, "fill 370 -60 270 370 -35 330 white_concrete");
        cmd(context, "fill 370 -60 270 430 -35 270 white_concrete");
        cmd(context, "fill 370 -34 270 430 -34 330 barrier");
        cmd(context, "kill @e[type=!player,x=400,y=-50,z=300,distance=..50]");
        cmd(context, "gamemode spectator");
        cmd(context, "effect give @s night_vision infinite 0 true");
        context.getInput().pressKey(options -> options.keyToggleGui);

        for (Mob mob : "lineup".equals(System.getenv("PYUNDLE_REF_ONLY")) ? new Mob[0] : MOBS) {
            cmd(context, "kill @e[tag=ref]");
            cmd(context, String.format("summon %s %.1f -60 %.1f {NoAI:1b,Silent:1b,PersistenceRequired:1b,Rotation:[180f,0f],Tags:[\"ref\"]}",
                mob.id, X, Z));
            if (!mob.extra.isEmpty()) {
                cmd(context, mob.extra);
            }
            double d = Math.max(3.2, mob.height * 1.25 + 2.0);
            double eye = -60 + mob.height * 0.55 - 1.62;
            // front: the mob faces north, the camera stands north of it looking south at the south wall
            cmd(context, String.format("tp @s %.2f %.2f %.2f 0 0", X, eye, Z - d));
            context.waitTicks(30);
            context.takeScreenshot("ref-" + mob.id + "-front");
            // side: the camera stands west of it looking east at the east wall
            cmd(context, String.format("tp @s %.2f %.2f %.2f -90 0", X - d, eye, Z));
            context.waitTicks(30);
            context.takeScreenshot("ref-" + mob.id + "-side");
            // three-quarter view
            double q = d / Math.sqrt(2);
            cmd(context, String.format("tp @s %.2f %.2f %.2f -45 0", X - q, eye, Z - q));
            context.waitTicks(20);
            context.takeScreenshot("ref-" + mob.id + "-quarter");
        }
        cmd(context, "kill @e[tag=ref]");

        // size line-up, left to right: player, iron golem, warden, wither, then the boss target heights.
        // The camera stands south looking north, so x grows to the right.
        lineup(context, "summon mannequin %.1f -60 %.1f {Rotation:[0f,0f],Tags:[\"ref\"]}", 393.0);
        lineup(context, "summon iron_golem %.1f -60 %.1f {NoAI:1b,Silent:1b,Rotation:[0f,0f],Tags:[\"ref\"]}", 395.0);
        lineup(context, "summon warden %.1f -60 %.1f {NoAI:1b,Silent:1b,Rotation:[0f,0f],Tags:[\"ref\"]}", 397.5);
        lineup(context, "summon wither %.1f -60 %.1f {NoAI:1b,Silent:1b,Rotation:[0f,0f],Tags:[\"ref\"]}", 400.5);
        pillar(context, 403.5, 3.5, "gray_concrete", "그레이브키퍼 3.5칸");
        pillar(context, 405.5, 5.0, "orange_concrete", "잿불 군주 5칸");
        pillar(context, 407.5, 2.8, "purple_concrete", "보이드 리퍼 2.8칸");
        cmd(context, String.format("tp @s 400.25 -59.2 %.2f 180 -2", Z + 13.0));
        context.waitTicks(40);
        context.takeScreenshot("ref-size-lineup");
        cmd(context, "kill @e[tag=ref]");

        context.getInput().pressKey(options -> options.keyToggleGui);
        cmd(context, "effect clear @s");
        cmd(context, "gamemode creative");
        cmd(context, "difficulty peaceful");
        context.runOnClient(Minecraft::disconnectWithProgressScreen);
        context.waitFor(client -> client.level == null, 20 * 20);
        context.setScreen(TitleScreen::new);
    }

    private static void lineup(ClientGameTestContext context, String summon, double x) {
        cmd(context, String.format(summon, x, Z));
    }

    /** A thin pillar of the given height with a label above it. */
    private static void pillar(ClientGameTestContext context, double x, double height, String block, String label) {
        cmd(context, String.format("summon block_display %.2f -60 %.2f {block_state:\"%s\",Tags:[\"ref\"],"
            + "transformation:{left_rotation:[0f,0f,0f,1f],right_rotation:[0f,0f,0f,1f],translation:[-0.4f,0f,-0.4f],"
            + "scale:[0.8f,%.2ff,0.8f]}}", x, Z, block, height));
        cmd(context, String.format("summon text_display %.2f %.2f %.2f {text:\"%s\",billboard:\"center\",Tags:[\"ref\"],"
            + "transformation:{left_rotation:[0f,0f,0f,1f],right_rotation:[0f,0f,0f,1f],translation:[0f,0f,0f],scale:[0.7f,0.7f,0.7f]}}",
            x, -60 + height + 0.25, Z, label));
    }

    private static void cmd(ClientGameTestContext context, String command) {
        context.runOnClient(client -> client.getConnection().sendCommand(command));
        context.waitTicks(4);
    }
}
