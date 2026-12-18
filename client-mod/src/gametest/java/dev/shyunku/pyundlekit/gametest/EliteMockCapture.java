package dev.shyunku.pyundlekit.gametest;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.resolver.ServerAddress;

/**
 * Captures for the #36 elite mob and boss mock: each candidate mob as vanilla (left) and as the "super" mob
 * (right, named, scaled) at each size candidate, and an empty arena with a player-sized armor stand for the
 * boss silhouettes. 1280x720, GUI 2. Runs only when PYUNDLE_ELITE_CAPTURE (host:port) is set.
 */
public final class EliteMockCapture implements FabricClientGameTest {
    private record Mob(String id, String name, double gap, String extra, double[] sizes) {
    }

    private static final Mob[] MOBS = {
        new Mob("zombie", "광전사 좀비", 1.6, "", new double[] {1.0, 1.2, 1.35}),
        new Mob("creeper", "대폭발 크리퍼", 1.6, "", new double[] {1.0, 1.3, 1.5}),
        new Mob("skeleton", "명사수 해골", 1.6,
            "item replace entity @e[tag=elite_cap,limit=1] armor.head with leather_helmet[dyed_color=7029286]",
            new double[] {1.0, 1.1, 0.9}),
        new Mob("spider", "도약 거미", 2.6, "", new double[] {1.0, 1.5, 1.25}),
        new Mob("enderman", "그림자 엔더맨", 1.6, "", new double[] {1.0, 0.85, 1.15}),
        new Mob("witch", "연금술사 마녀", 1.6, "", new double[] {1.0, 1.15, 0.9}),
        new Mob("drowned", "심해 드라운드", 1.6, "item replace entity @e[tag=elite_cap,limit=1] weapon.mainhand with trident", new double[] {1.0, 1.15, 0.9}),
        new Mob("blaze", "폭주 블레이즈", 1.8, "", new double[] {1.0, 1.25, 0.85}),
    };

    @Override
    public void runTest(ClientGameTestContext context) {
        String address = System.getenv("PYUNDLE_ELITE_CAPTURE");
        if (address == null || address.isBlank()) {
            return;
        }
        context.getInput().resizeWindow(1280, 720);
        context.runOnClient(client -> {
            client.options.guiScale().set(2);
            org.lwjgl.sdl.SDLVideo.SDL_SetWindowPosition(client.getWindow().handle(), 2560 + 200, 120);
        });
        context.runOnClient(client -> ConnectScreen.startConnecting(new TitleScreen(), client, ServerAddress.parseString(address),
            new ServerData("pyundle-test", address, ServerData.Type.OTHER), false, null));
        context.waitFor(client -> client.player != null && client.level != null, 20 * 60);
        context.waitTicks(40);
        context.setScreen(() -> null);
        cmd(context, "gamemode creative");
        cmd(context, "clear @s");
        cmd(context, "time set 6000");
        cmd(context, "weather clear");
        cmd(context, "gamerule doDaylightCycle false");
        cmd(context, "difficulty hard");
        cmd(context, "fill 250 -61 240 300 -61 300 minecraft:grass_block");
        cmd(context, "fill 250 -60 240 300 -50 300 air");
        // invisible roof so the undead do not burn
        cmd(context, "fill 262 -52 262 288 -52 282 minecraft:barrier");
        cmd(context, "place feature minecraft:oak 262 -60 290");
        cmd(context, "place feature minecraft:birch 290 -60 288");
        cmd(context, "kill @e[type=!player,x=275,y=-60,z=270,distance=..40]");
        context.runOnClient(client -> client.player.getInventory().setSelectedSlot(0));
        // night (the undead do not burn), night vision so it stays bright; spectator hides the hand and hotbar
        cmd(context, "gamemode spectator");
        cmd(context, "time set 18000");
        cmd(context, "effect give @s night_vision infinite 0 true");
        String only = System.getenv("PYUNDLE_ELITE_ONLY");
        for (Mob mob : only != null ? new Mob[0] : MOBS) {
            for (double size : mob.sizes) {
                String tag = String.format("elite-%s-%.2f", mob.id, size);
                String vanilla = String.format("summon %s %.2f -60 270.5 {NoAI:1b,Rotation:[180f,0f]}",
                    mob.id, 275.5 + mob.gap);
                String elite = String.format("summon %s %.2f -60 270.5 {NoAI:1b,Rotation:[180f,0f],Tags:[\"elite_cap\"],"
                    + "CustomName:\"%s\",CustomNameVisible:%s,attributes:[{id:\"scale\",base:%.2f}]}",
                    mob.id, 275.5 - mob.gap, mob.name, "%s", size);
                wipe(context);
                cmd(context, vanilla);
                cmd(context, elite.replace("CustomNameVisible:%s", "CustomNameVisible:1b"));
                if (!mob.extra.isEmpty()) {
                    cmd(context, mob.extra);
                }
                cmd(context, "kill @e[type=item]");
                cmd(context, "tp @s 275.5 -59.3 265 facing 275.5 -59.2 270.5");
                clear(context);
                context.waitTicks(40);
                context.takeScreenshot(tag + "-a");
                // the same without the name (mask of the elite) and without the elite (background)
                cmd(context, "data merge entity @e[tag=elite_cap,limit=1] {CustomNameVisible:0b}");
                clear(context);
                context.waitTicks(10);
                context.takeScreenshot(tag + "-c");
                cmd(context, "tp @e[tag=elite_cap] 275.5 -80 300");
                cmd(context, "kill @e[tag=elite_cap]");
                clear(context);
                context.waitTicks(10);
                context.takeScreenshot(tag + "-b");
            }
        }
        // bosses: rough block-display silhouettes next to a player-sized armor stand, an iron golem and a wither
        cmd(context, "time set 6000");
        cmd(context, "effect clear @s");
        for (String boss : "dragon".equals(only) ? new String[0] : new String[] {"gravekeeper", "ember_lord", "void_stalker", "all"}) {
            wipe(context);
            cmd(context, "summon armor_stand 279.5 -60 272.5 {Rotation:[180f,0f],ShowArms:1b,Tags:[\"ref_stand\"]}");
            for (String slot : new String[] {"armor.feet with iron_boots", "armor.legs with iron_leggings", "armor.chest with iron_chestplate",
                "armor.head with iron_helmet", "weapon.mainhand with diamond_sword"}) {
                cmd(context, "item replace entity @e[tag=ref_stand,limit=1] " + slot);
            }
            cmd(context, "summon iron_golem 282 -60 272.5 {NoAI:1b,Silent:1b,Rotation:[180f,0f]}");
            cmd(context, "summon wither 285.8 -60 272.5 {NoAI:1b,Silent:1b,Invul:0,Rotation:[180f,0f]}");
            if (boss.equals("all")) {
                build(context, "gravekeeper", 275.5, 272.5);
                build(context, "ember_lord", 271.0, 273.0);
                build(context, "void_stalker", 266.8, 272.5);
            } else {
                build(context, boss, 273.0, 272.5);
            }
            cmd(context, "kill @e[type=item]");
            cmd(context, boss.equals("all") ? "tp @s 276 -59.6 259 0 -4" : "tp @s 277.5 -59.6 263 0 -8");
            clear(context);
            context.waitTicks(40);
            context.takeScreenshot("elite-boss-" + boss);
        }
        if ("dragon".equals(only)) {
            zombieDoor(context);
            dragon(context);
        }

        cmd(context, "kill @e[type=!player,x=275,y=-60,z=270,distance=..30]");
        cmd(context, "kill @e[type=ender_dragon]");
        cmd(context, "fill 250 -60 240 300 -50 300 air");
        cmd(context, "gamemode creative");
        cmd(context, "difficulty peaceful");
        cmd(context, "gamerule doDaylightCycle true");
        context.runOnClient(Minecraft::disconnectWithProgressScreen);
        context.waitFor(client -> client.level == null, 20 * 20);
        context.setScreen(TitleScreen::new);
    }

    /** Round 2: the berserker zombie (scale 1.1) in a 2-high doorway, and breaking a wall the player just placed. */
    private static void zombieDoor(ClientGameTestContext context) {
        String zombie = "summon zombie %s {NoAI:1b,Silent:1b,Rotation:[%sf,0f],Tags:[\"elite_cap\"],attributes:[{id:\"scale\",base:1.1}]}";
        wipe(context);
        cmd(context, "kill @e[type=slime]");
        cmd(context, "time set 18000");
        cmd(context, "effect give @s night_vision infinite 0 true");
        cmd(context, "fill 272 -60 270 279 -58 270 oak_planks");
        cmd(context, "fill 275 -60 270 275 -59 270 air");
        cmd(context, String.format(zombie, "275.5 -60 270.5", "180"));
        cmd(context, "tp @s 275.5 -59.3 265 facing 275.5 -59.0 270.5");
        clear(context);
        context.waitTicks(40);
        context.takeScreenshot("elite-zdoor-a");
        cmd(context, "tp @e[tag=elite_cap] 275.5 -80 300");
        cmd(context, "kill @e[tag=elite_cap]");
        clear(context);
        context.waitTicks(10);
        context.takeScreenshot("elite-zdoor-b");
        cmd(context, "fill 272 -60 270 279 -58 270 air");
        // the wall: player (armor stand) on the left, zombie on the right, freshly placed cobblestone between
        cmd(context, "fill 275 -60 268 275 -59 273 cobblestone");
        cmd(context, "summon armor_stand 278.5 -60 270.5 {Rotation:[90f,0f],ShowArms:1b,Tags:[\"ref_stand\"]}");
        for (String slot : new String[] {"armor.feet with iron_boots", "armor.legs with iron_leggings", "armor.chest with iron_chestplate",
            "armor.head with iron_helmet", "weapon.mainhand with diamond_sword"}) {
            cmd(context, "item replace entity @e[tag=ref_stand,limit=1] " + slot);
        }
        cmd(context, String.format(zombie, "273.6 -60 270.5", "-90"));
        cmd(context, "tp @s 275.5 -58.8 263.5 facing 275.5 -59.2 270.5");
        clear(context);
        context.waitTicks(40);
        context.takeScreenshot("elite-zwall-a");
        cmd(context, "tp @e[tag=elite_cap] 275.5 -80 300");
        cmd(context, "kill @e[tag=elite_cap]");
        clear(context);
        context.waitTicks(10);
        context.takeScreenshot("elite-zwall-b");
        cmd(context, "fill 275 -60 268 275 -59 273 air");
        cmd(context, "time set 6000");
        cmd(context, "effect clear @s");
    }

    /** The ender dragon (round 2): next to the references and the ember lord, and from the ground for the pattern tells. */
    private static void dragon(ClientGameTestContext context) {
        cmd(context, "fill 262 -52 262 288 -52 282 air");
        cmd(context, "kill @e[type=ender_dragon]");
        cmd(context, "kill @e[type=!player,x=275,y=-60,z=270,distance=..90]");
        wipe(context);
        cmd(context, "summon armor_stand 279.5 -60 272.5 {Rotation:[180f,0f],ShowArms:1b,Tags:[\"ref_stand\"]}");
        for (String slot : new String[] {"armor.feet with iron_boots", "armor.legs with iron_leggings", "armor.chest with iron_chestplate",
            "armor.head with iron_helmet", "weapon.mainhand with diamond_sword"}) {
            cmd(context, "item replace entity @e[tag=ref_stand,limit=1] " + slot);
        }
        cmd(context, "summon iron_golem 282 -60 272.5 {NoAI:1b,Silent:1b,Rotation:[180f,0f]}");
        cmd(context, "summon wither 285.8 -60 272.5 {NoAI:1b,Silent:1b,Invul:0,Rotation:[180f,0f]}");
        build(context, "ember_lord", 288.5, 273.0);
        cmd(context, "summon ender_dragon 268 -56 279 {NoAI:1b,Silent:1b,Rotation:[0f,0f]}");
        cmd(context, "kill @e[type=item]");
        cmd(context, "tp @s 277.5 -58.5 257 0 -9");
        clear(context);
        context.waitTicks(40);
        context.takeScreenshot("elite-dragon-wide");
        // from the ground: the dragon diving towards the camera
        wipe(context);
        cmd(context, "kill @e[type=ender_dragon]");
        cmd(context, "summon ender_dragon 275.5 -50 285 {NoAI:1b,Silent:1b,Rotation:[0f,0f]}");
        cmd(context, "tp @s 275.5 -59.4 262 0 -18");
        clear(context);
        context.waitTicks(40);
        context.takeScreenshot("elite-dragon-ground");
        // laser test: an invisible end crystal at the head, beam to the ground in front of the camera
        cmd(context, "summon end_crystal 275.5 -49 280 {Invisible:1b,ShowBottom:0b,Tags:[\"laser\"],beam_target:[I;275,-61,268]}");
        cmd(context, "data merge entity @e[tag=laser,limit=1] {BeamTarget:{X:275,Y:-61,Z:268}}");
        clear(context);
        context.waitTicks(40);
        context.takeScreenshot("elite-dragon-laser");
        cmd(context, "kill @e[type=end_crystal]");
    }

    /** part = block, min corner (x y z, relative, +x = viewer's left, -z = towards the viewer), size. */
    private static final java.util.Map<String, String[]> PARTS = java.util.Map.of(
        "gravekeeper", new String[] {
            "brown_terracotta -0.55 0 -0.2 0.4 1.3 0.4", "brown_terracotta 0.15 0 -0.2 0.4 1.3 0.4",
            "brown_wool -0.7 1.2 -0.45 1.4 1.5 0.8", "brown_wool -0.6 2.6 -0.75 1.2 0.55 0.85",
            "gray_wool -0.75 1.0 -0.5 1.5 0.35 0.9",
            "bone_block -0.33 2.75 -1.05 0.66 0.66 0.66", "lime_concrete -0.22 3.0 -1.08 0.12 0.1 0.05", "lime_concrete 0.1 3.0 -1.08 0.12 0.1 0.05",
            "brown_wool -0.95 1.6 -0.6 0.25 1.1 0.3", "soul_lantern -1.05 1.15 -0.75 0.45 0.45 0.45",
            "brown_wool 0.7 1.5 -0.55 0.25 1.2 0.3", "stripped_dark_oak_log 0.95 0.5 -0.68 0.1 2.6 0.1", "iron_block 0.72 0.0 -0.72 0.56 0.7 0.12"},
        "ember_lord", new String[] {
            "blackstone -1.2 0 -0.45 0.8 1.8 0.9", "blackstone 0.4 0 -0.45 0.8 1.8 0.9",
            "polished_blackstone_bricks -1.5 1.7 -0.8 3.0 2.2 1.6",
            "magma_block -0.45 2.5 -0.86 0.9 0.8 0.08", "magma_block -1.2 2.0 -0.84 0.3 0.12 0.05", "magma_block 0.8 3.4 -0.84 0.4 0.12 0.05",
            "magma_block -0.9 3.5 -0.84 0.12 0.3 0.05",
            "blackstone -2.3 3.2 -0.6 0.8 0.9 1.2", "blackstone 1.5 3.2 -0.6 0.8 0.9 1.2",
            "basalt -2.3 1.4 -0.35 0.7 1.9 0.7", "basalt 1.6 1.4 -0.35 0.7 1.9 0.7",
            "magma_block -2.45 0.8 -0.45 0.9 0.7 0.9", "magma_block 1.55 0.8 -0.45 0.9 0.7 0.9",
            "blackstone -0.6 3.9 -0.6 1.2 0.9 1.2", "shroomlight -0.4 4.3 -0.62 0.25 0.12 0.05", "shroomlight 0.15 4.3 -0.62 0.25 0.12 0.05",
            "magma_block -0.5 4.8 -0.1 0.2 0.25 0.2", "magma_block 0.3 4.8 -0.1 0.2 0.25 0.2", "magma_block -0.1 4.8 -0.1 0.2 0.35 0.2"},
        "void_stalker", new String[] {
            "black_concrete -0.3 0 -0.1 0.2 1.3 0.2", "black_concrete 0.1 0 -0.1 0.2 1.3 0.2",
            "black_concrete -0.35 1.3 -0.18 0.7 0.95 0.36", "purple_concrete -0.05 1.35 -0.2 0.1 0.85 0.03",
            "black_concrete -0.22 2.3 -0.22 0.44 0.5 0.44", "white_concrete -0.21 2.33 -0.26 0.42 0.44 0.04",
            "purple_concrete -0.15 2.55 -0.27 0.1 0.04 0.02", "purple_concrete 0.05 2.55 -0.27 0.1 0.04 0.02",
            "black_concrete -0.5 0.9 -0.08 0.15 1.35 0.16", "black_concrete 0.35 0.9 -0.08 0.15 1.35 0.16",
            "dark_oak_planks -0.56 0.5 -0.3 0.06 2.0 0.06", "dark_oak_planks 0.5 0.5 -0.3 0.06 2.0 0.06",
            "crying_obsidian -1.3 2.38 -0.3 0.74 0.14 0.04", "crying_obsidian 0.56 2.38 -0.3 0.74 0.14 0.04"});

    private static void build(ClientGameTestContext context, String boss, double x, double z) {
        for (String part : PARTS.get(boss)) {
            String[] p = part.split(" ");
            cmd(context, String.format("summon block_display %.2f -60 %.2f {block_state:\"%s\",transformation:{left_rotation:[0f,0f,0f,1f],"
                + "right_rotation:[0f,0f,0f,1f],translation:[%sf,%sf,%sf],scale:[%sf,%sf,%sf]}}", x, z, p[0], p[1], p[2], p[3], p[4], p[5], p[6]));
        }
    }

    /** Moves the test mobs far below before killing them, so no death puffs show in the next capture. */
    private static void wipe(ClientGameTestContext context) {
        cmd(context, "tp @e[type=!player,x=275,y=-60,z=270,distance=..30] 275 -120 330");
        cmd(context, "kill @e[type=!player,x=275,y=-120,z=330,distance=..10]");
        cmd(context, "kill @e[type=item]");
    }

    private static void clear(ClientGameTestContext context) {
        context.runOnClient(client -> {
            client.gui.hud.getChat().clearMessages(false);
            client.gui.toastManager().clear();
        });
    }

    private static void cmd(ClientGameTestContext context, String command) {
        context.runOnClient(client -> client.getConnection().sendCommand(command));
        context.waitTicks(4);
    }
}
