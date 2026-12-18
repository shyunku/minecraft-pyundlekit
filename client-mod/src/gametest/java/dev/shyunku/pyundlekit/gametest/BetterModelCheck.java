package dev.shyunku.pyundlekit.gametest;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;

/**
 * #36 BetterModel trial: loads the pack BetterModel generated (PYUNDLE_BM_PACK, a zip path) as a local resource pack,
 * joins the local test server (PYUNDLE_BM_CHECK, host:port) and shows its sample model next to our items and HUD.
 * Screenshots: idle, walking, attack animation, hit flash, our sword and HUD, many models. Results go to stdout as
 * "[BM] ..." lines.
 */
public final class BetterModelCheck implements FabricClientGameTest {
    private final List<String> results = new ArrayList<>();

    @Override
    public void runTest(ClientGameTestContext context) {
        String address = System.getenv("PYUNDLE_BM_CHECK");
        String pack = System.getenv("PYUNDLE_BM_PACK");
        if (address == null || address.isBlank() || pack == null || pack.isBlank()) {
            return;
        }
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
            // PYUNDLE_BM_SKIP_PACK=1 runs the same steps without the pack (to tell its effects apart)
            boolean added = System.getenv("PYUNDLE_BM_SKIP_PACK") == null && client.getResourcePackRepository().addPack("file/bettermodel.zip");
            results.add("[BM] pack added " + added + ", selected " + client.getResourcePackRepository().getSelectedIds());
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
                System.out.println("[BM] chat: " + message.getString());
            }
        });
        cmd(context, "gamemode creative");
        cmd(context, "clear @s");
        // night with night vision: the undead do not burn and the model stays bright
        cmd(context, "time set 18000");
        cmd(context, "effect give @s night_vision infinite 0 true");
        cmd(context, "weather clear");
        cmd(context, "difficulty easy");
        cmd(context, "fill 250 -61 240 300 -61 300 minecraft:grass_block");
        cmd(context, "fill 250 -60 240 300 -50 300 air");
        cmd(context, "kill @e[type=!player,x=275,y=-60,z=270,distance=..40]");
        cmd(context, "tps");
        cmd(context, "mspt");

        // one model on a husk; no AI yet so it stands still
        cmd(context, "tp @s 275.5 -60 272.5 180 0");
        cmd(context, "bm spawn demon_knight husk 1");
        context.waitTicks(10);
        cmd(context, "execute as @e[type=husk] run data merge entity @s {NoAI:1b,Rotation:[0f,0f],PersistenceRequired:1b}");
        cmd(context, "tp @s 275.5 -60 264 0 5");
        cmd(context, "gamemode spectator");
        context.waitTicks(60);
        context.takeScreenshot("bm-01-idle");

        // the hitbox: is the model what the crosshair targets? hit it like a player does
        cmd(context, "gamemode survival");
        cmd(context, "effect give @s resistance infinite 4 true");
        cmd(context, "pyundle ore give adamantite_sword 1");
        context.runOnClient(client -> client.player.getInventory().setSelectedSlot(0));
        cmd(context, "tp @s 275.5 -60 269.6 0 8");
        context.waitTicks(20);
        cmd(context, "execute as @e[type=husk] run data get entity @s Health");
        String target = context.computeOnClient(client -> client.hitResult instanceof EntityHitResult hit
            ? hit.getEntity().getType().toString() + " id " + hit.getEntity().getId()
            : client.hitResult == null ? "none" : client.hitResult.getType().toString());
        results.add("[BM] crosshair target at the model: " + target);
        context.runOnClient(client -> {
            if (client.hitResult instanceof EntityHitResult hit) {
                client.gameMode.attack(client.player, hit.getEntity());
            }
        });
        context.waitTicks(1);
        context.takeScreenshot("bm-02-hit-flash-1t");
        context.waitTicks(4);
        context.takeScreenshot("bm-03-hit-flash-5t");
        context.waitTicks(15);
        cmd(context, "execute as @e[type=husk] run data get entity @s Health");
        cmd(context, "tp @s 275.5 -60 265 0 5");
        context.waitTicks(20);
        context.takeScreenshot("bm-04-hud-sword");

        // let it walk to the player and attack
        cmd(context, "execute as @e[type=husk] run data merge entity @s {NoAI:0b}");
        cmd(context, "tp @s 275.5 -60 258 0 5");
        context.waitTicks(30);
        context.takeScreenshot("bm-05-walk");
        for (int i = 0; i < 6; i++) {
            context.waitTicks(10);
            context.takeScreenshot("bm-06-near-" + i);
        }

        // ten models for the server cost
        cmd(context, "gamemode spectator");
        cmd(context, "kill @e[type=husk]");
        for (int i = 0; i < 10; i++) {
            cmd(context, String.format("tp @s %.1f -60 %.1f", 266.5 + (i % 5) * 4.0, 276.5 + (i / 5) * 5.0));
            cmd(context, i % 2 == 0 ? "bm spawn demon_knight zombie 1" : "bm spawn blue_wizard zombie 1");
        }
        cmd(context, "execute as @e[type=zombie] run data merge entity @s {NoAI:1b,PersistenceRequired:1b}");
        cmd(context, "tp @s 275.5 -57 262 0 15");
        context.waitTicks(200);
        cmd(context, "tps");
        cmd(context, "mspt");
        context.waitTicks(10);
        context.takeScreenshot("bm-07-ten");

        cmd(context, "kill @e[type=zombie]");
        cmd(context, "kill @e[type=husk]");
        cmd(context, "kill @e[type=item]");
        cmd(context, "effect clear @s");
        cmd(context, "clear @s");
        cmd(context, "gamemode creative");
        cmd(context, "difficulty peaceful");
        results.forEach(System.out::println);
        context.runOnClient(Minecraft::disconnectWithProgressScreen);
        context.waitFor(client -> client.level == null, 20 * 20);
        // take the pack out again and wait for the reload, so the next test starts without it
        context.runOnClient(client -> {
            client.getResourcePackRepository().removePack("file/bettermodel.zip");
            client.options.updateResourcePacks(client.getResourcePackRepository());
        });
        context.runOnClient(Minecraft::reloadResourcePacks);
        context.waitTicks(200);
        context.setScreen(TitleScreen::new);
    }

    private static void cmd(ClientGameTestContext context, String command) {
        context.runOnClient(client -> client.getConnection().sendCommand(command));
        context.waitTicks(4);
    }
}
