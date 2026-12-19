package dev.shyunku.pyundlekit.gametest;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.resolver.ServerAddress;

/**
 * #36 boss modeling: shows our own BetterModel models (PYUNDLE_BOSS_MODELS, comma separated model ids) in a plain white
 * room next to a player mannequin and an iron golem, front, side and three-quarter, then walking and one named
 * animation, plus close-ups of the lower, middle and upper body. A model entry may be {@code id:animation:height} to
 * pick the animation and the close-up heights (blocks) per model. Loads the pack BetterModel generated
 * (PYUNDLE_BM_PACK) as a local resource pack. Runs only when PYUNDLE_BOSS_CAP (host:port) is set. 1280x720, HUD hidden.
 */
public final class BossModelCapture implements FabricClientGameTest {
    private static final double X = 400.5;
    private static final double Z = 300.5;

    @Override
    public void runTest(ClientGameTestContext context) {
        String address = System.getenv("PYUNDLE_BOSS_CAP");
        String pack = System.getenv("PYUNDLE_BM_PACK");
        if (address == null || address.isBlank() || pack == null || pack.isBlank()) {
            return;
        }
        String[] models = System.getenv().getOrDefault("PYUNDLE_BOSS_MODELS", "pipe_test").split(",");
        String attack = System.getenv().getOrDefault("PYUNDLE_BOSS_ANIM", "attack");
        context.getInput().resizeWindow(1280, 720);
        context.runOnClient(client -> {
            client.options.guiScale().set(2);
            client.options.getSoundSourceOptionInstance(net.minecraft.sounds.SoundSource.MASTER).set(0.0);
            org.lwjgl.sdl.SDLVideo.SDL_SetWindowPosition(client.getWindow().handle(), 2560 + 200, 120);
            try {
                Files.copy(Path.of(pack), client.getResourcePackDirectory().resolve("bettermodel.zip"), StandardCopyOption.REPLACE_EXISTING);
            } catch (java.io.IOException exception) {
                throw new RuntimeException(exception);
            }
            client.getResourcePackRepository().reload();
            client.getResourcePackRepository().addPack("file/bettermodel.zip");
            client.options.updateResourcePacks(client.getResourcePackRepository());
            client.options.languageCode = "ko_kr";
            client.getLanguageManager().setSelected("ko_kr");
        });
        context.runOnClient(Minecraft::reloadResourcePacks);
        context.waitTicks(200);
        context.setScreen(() -> null);

        context.runOnClient(client -> ConnectScreen.startConnecting(new TitleScreen(), client, ServerAddress.parseString(address),
            new ServerData("pyundle-test", address, ServerData.Type.OTHER), false, null));
        context.waitFor(client -> client.player != null && client.level != null, 20 * 60);
        context.waitTicks(40);
        context.setScreen(() -> null);
        net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents.GAME.register((message, overlay) -> {
            if (!overlay) {
                System.out.println("[BOSSCAP] chat: " + message.getString());
            }
        });

        cmd(context, "gamemode creative");
        cmd(context, "time set 6000");
        cmd(context, "weather clear");
        cmd(context, "difficulty easy");
        cmd(context, "tp @s 400 -50 300");
        context.waitTicks(40);
        cmd(context, "fill 370 -61 270 430 -61 330 white_concrete");
        cmd(context, "fill 370 -60 270 430 -30 330 air");
        cmd(context, "fill 370 -60 330 430 -35 330 white_concrete");
        cmd(context, "fill 430 -60 270 430 -35 330 white_concrete");
        cmd(context, "fill 370 -60 270 370 -35 330 white_concrete");
        cmd(context, "fill 370 -60 270 430 -35 270 white_concrete");
        cmd(context, "fill 370 -34 270 430 -34 330 barrier");
        cmd(context, "kill @e[type=!player,x=400,y=-50,z=300,distance=..50]");
        cmd(context, "effect give @s night_vision infinite 0 true");
        cmd(context, "bm help");

        if ("1".equals(System.getenv("PYUNDLE_BOSS_LITE"))) {
            lite(context, models, attack);
        } else for (String entry : models) {
            String[] parts = entry.split(":");
            String model = parts[0];
            String anim = parts.length > 1 ? parts[1] : attack;
            double height = parts.length > 2 ? Double.parseDouble(parts[2]) : 3.0;
            cmd(context, "kill @e[tag=cap]");
            cmd(context, "gamemode creative");
            cmd(context, String.format("tp @s %.1f -60 %.1f 180 0", X, Z));
            cmd(context, "bm spawn " + model + " husk 1");
            context.waitTicks(10);
            cmd(context, String.format("execute as @e[type=husk,x=%.1f,y=-60,z=%.1f,distance=..2] run data merge entity @s "
                + "{NoAI:1b,Silent:1b,PersistenceRequired:1b,Rotation:[180f,0f],Tags:[\"cap\"]}", X, Z));
            // a player and an iron golem to the right of it (camera in front looks south, so -x is screen right)
            cmd(context, String.format("summon mannequin %.1f -60 %.1f {Rotation:[180f,0f],Tags:[\"cap\"]}", X - 3.5, Z));
            cmd(context, String.format("summon iron_golem %.1f -60 %.1f {NoAI:1b,Silent:1b,Rotation:[180f,0f],Tags:[\"cap\"]}", X - 5.5, Z));
            cmd(context, "gamemode spectator");
            context.getInput().pressKey(options -> options.keyToggleGui);
            double d = 9.0;
            double eye = -60 + 2.6 - 1.62;
            cmd(context, String.format("tp @s %.2f %.2f %.2f 0 0", X - 2.5, eye, Z - d));
            context.waitTicks(40);
            context.takeScreenshot("boss-" + model + "-front");
            // side: the model's right side (the camera stands east of it looking west, the others are behind it)
            cmd(context, String.format("tp @s %.2f %.2f %.2f 90 0", X + d, eye, Z));
            context.waitTicks(30);
            context.takeScreenshot("boss-" + model + "-side");
            double q = d / Math.sqrt(2);
            cmd(context, String.format("tp @s %.2f %.2f %.2f 45 0", X + q, eye, Z - q));
            context.waitTicks(30);
            context.takeScreenshot("boss-" + model + "-quarter");
            cmd(context, String.format("tp @s %.2f %.2f %.2f -45 0", X + 3.0, eye, Z - 3.0));
            context.waitTicks(10);
            cmd(context, String.format("tp @s %.2f %.2f %.2f 135 0", X + 3.0, eye, Z + 3.0));
            context.waitTicks(30);
            context.takeScreenshot("boss-" + model + "-back");

            // close-ups: lower body from the front and the back, middle from three-quarter, upper body from the front
            double[][] close = {{0, 0.22, 0}, {180, 0.22, 0}, {45, 0.5, 0}, {0, 0.82, 0}, {-45, 0.82, 0}};
            String[] closeNames = {"close-front-low", "close-back-low", "close-quarter-mid", "close-front-high", "close-quarter-high"};
            for (int i = 0; i < close.length; i++) {
                double yaw = close[i][0];
                double dist = 2.2 + height * 0.45;
                double cx = X + Math.sin(Math.toRadians(yaw)) * dist;
                double cz = Z - Math.cos(Math.toRadians(yaw)) * dist;
                double cy = -60 + height * close[i][1] - 1.62;
                cmd(context, String.format("tp @s %.2f %.2f %.2f %.1f 0", X + 1.5, eye, Z + (yaw == 180 ? 4.0 : -4.0), yaw));
                context.waitTicks(4);
                cmd(context, String.format("tp @s %.2f %.2f %.2f %.1f 0", cx, cy, cz, yaw));
                context.waitTicks(30);
                context.takeScreenshot("boss-" + model + "-" + closeNames[i]);
            }

            // named animation: try the BetterModel test command on the spawned model
            cmd(context, String.format("tp @s %.2f %.2f %.2f -30 0", X - 4.0, eye, Z - 7.0));
            cmd(context, "gamemode creative");
            cmd(context, "bm test " + model + " " + anim);
            cmd(context, "gamemode spectator");
            for (int i = 0; i < 5; i++) {
                context.waitTicks(6);
                context.takeScreenshot("boss-" + model + "-anim-" + i);
            }

            // walking: let it chase a survival player across the room
            cmd(context, "kill @e[type=mannequin,tag=cap]");
            cmd(context, "kill @e[type=iron_golem,tag=cap]");
            cmd(context, "gamemode survival");
            cmd(context, "effect give @s resistance infinite 4 true");
            cmd(context, String.format("execute as @e[type=husk,tag=cap] run data merge entity @s {NoAI:0b}"));
            cmd(context, String.format("tp @s %.2f -60 %.2f 30 5", X + 8.0, Z - 14.0));
            for (int i = 0; i < 4; i++) {
                context.waitTicks(12);
                context.takeScreenshot("boss-" + model + "-walk-" + i);
            }
            context.getInput().pressKey(options -> options.keyToggleGui);
        }

        cmd(context, "kill @e[tag=cap]");
        cmd(context, "kill @e[type=husk]");
        cmd(context, "effect clear @s");
        cmd(context, "gamemode creative");
        cmd(context, "difficulty peaceful");
        context.runOnClient(Minecraft::disconnectWithProgressScreen);
        context.waitFor(client -> client.level == null, 20 * 20);
        context.runOnClient(client -> {
            client.getResourcePackRepository().removePack("file/bettermodel.zip");
            client.options.updateResourcePacks(client.getResourcePackRepository());
        });
        context.runOnClient(Minecraft::reloadResourcePacks);
        context.waitTicks(200);
        context.setScreen(TitleScreen::new);
    }

    /**
     * Lite pass (PYUNDLE_BOSS_LITE=1): for each model, at noon and at midnight, front, three-quarter and side views of
     * the idle model, then frames of its named animation. Night shots drop night vision so only the model's own
     * light (glow bones) shows.
     */
    private static void lite(ClientGameTestContext context, String[] models, String attack) {
        double d = 9.0;
        double eye = -60 + 2.6 - 1.62;
        double q = d / Math.sqrt(2);
        for (String entry : models) {
            String[] parts = entry.split(":");
            String model = parts[0];
            String anim = parts.length > 1 ? parts[1] : attack;
            for (String[] time : new String[][] {{"day", "6000"}, {"night", "18000"}}) {
                String tag = "boss-" + model + "-" + time[0];
                cmd(context, "kill @e[tag=cap]");
                cmd(context, "kill @e[type=husk]");
                cmd(context, "gamemode creative");
                cmd(context, "time set " + time[1]);
                cmd(context, time[0].equals("day") ? "effect give @s night_vision infinite 0 true" : "effect clear @s night_vision");
                cmd(context, String.format("tp @s %.1f -60 %.1f 180 0", X, Z));
                cmd(context, "bm spawn " + model + " husk 1");
                context.waitTicks(10);
                cmd(context, String.format("execute as @e[type=husk,x=%.1f,y=-60,z=%.1f,distance=..2] run data merge entity @s "
                    + "{NoAI:1b,Silent:1b,PersistenceRequired:1b,Rotation:[180f,0f],Tags:[\"cap\"]}", X, Z));
                cmd(context, "gamemode spectator");
                context.getInput().pressKey(options -> options.keyToggleGui);
                cmd(context, String.format("tp @s %.2f %.2f %.2f 0 0", X, eye, Z - d));
                context.waitTicks(40);
                context.takeScreenshot(tag + "-front");
                cmd(context, String.format("tp @s %.2f %.2f %.2f 45 0", X + q, eye, Z - q));
                context.waitTicks(30);
                context.takeScreenshot(tag + "-quarter");
                cmd(context, String.format("tp @s %.2f %.2f %.2f 90 0", X + d, eye, Z));
                context.waitTicks(30);
                context.takeScreenshot(tag + "-side");
                cmd(context, String.format("tp @s %.2f %.2f %.2f -30 0", X - 4.0, eye, Z - 7.0));
                context.waitTicks(10);
                cmd(context, "gamemode creative");
                cmd(context, "bm test " + model + " " + anim);
                cmd(context, "gamemode spectator");
                for (int i = 0; i < 8; i++) {
                    context.waitTicks(5);
                    context.takeScreenshot(tag + "-anim-" + i);
                }
                context.getInput().pressKey(options -> options.keyToggleGui);
            }
        }
    }

    private static void cmd(ClientGameTestContext context, String command) {
        context.runOnClient(client -> client.getConnection().sendCommand(command));
        context.waitTicks(4);
    }
}
