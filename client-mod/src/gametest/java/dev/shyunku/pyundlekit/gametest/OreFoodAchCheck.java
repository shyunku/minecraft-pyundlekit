package dev.shyunku.pyundlekit.gametest;

import dev.shyunku.pyundlekit.client.MenuData;
import dev.shyunku.pyundlekit.client.PyundleKitClient;
import dev.shyunku.pyundlekit.client.PyundleMenuScreen;
import java.util.List;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/**
 * The 35 ore and food achievements (#46) on a local test server with an empty achievement database: mines, crafts,
 * fights, cooks and eats like a player and reads the result from the menu's achievement list (found by icon).
 * Runs only when PYUNDLE_OREFOOD_CHECK (host:port) is set (PYUNDLE_OREFOOD_PARTS picks parts); dev user op, no BetterModel, and in the server config
 * beef_stew and baking take 0.5 s and cactus_juice always makes sick. Prints "[OreFoodAchCheck] PASS/FAIL ..." lines.
 */
public final class OreFoodAchCheck implements FabricClientGameTest {
    private static final String NATURAL_ORE = "minecraft:petrified_oak_slab[type=double,waterlogged=false]";
    private static final String AREA = "152 %d 152 176 %d 176 ";
    private int fails;

    @Override
    public void runTest(ClientGameTestContext context) {
        String address = System.getenv("PYUNDLE_OREFOOD_CHECK");
        if (address == null || address.isBlank()) {
            return;
        }
        context.getInput().resizeWindow(1280, 720);
        context.runOnClient(client -> {
            client.options.guiScale().set(2);
            org.lwjgl.sdl.SDLVideo.SDL_SetWindowPosition(client.getWindow().handle(), 2560 + 200, 120);
        });
        join(context, address);
        // achievements only track players who join in survival
        cmd(context, "gamemode survival");
        leave(context);
        join(context, address);
        cmd(context, "difficulty peaceful");
        cmd(context, "time set noon");
        cmd(context, "clear @s");
        cmd(context, "tp @s 160.5 -60 160.5 0 0");
        cmd(context, "fill " + AREA.formatted(-61, -61) + "minecraft:stone");
        cmd(context, "fill " + AREA.formatted(-60, -40) + "minecraft:air");
        cmd(context, "fillbiome " + AREA.formatted(-64, -40) + "minecraft:plains");

        // each part needs the achievements it checks to be still locked, so a part that passed is left out of the next run
        String parts = System.getenv().getOrDefault("PYUNDLE_OREFOOD_PARTS", "mining,crafting,wear,guard,reflect,astrite,pot,eating,nether,shots");
        for (String part : parts.split(",")) {
            long start = System.currentTimeMillis();
            switch (part) {
                case "mining" -> mining(context);
                case "crafting" -> crafting(context);
                case "wear" -> wearing(context);
                case "guard" -> guard(context);
                case "reflect" -> reflect(context);
                case "astrite" -> astrite(context);
                case "pot" -> pot(context);
                case "eating" -> eating(context);
                case "nether" -> nether(context);
                case "shots" -> shots(context);
                default -> check("unknown part " + part, false);
            }
            System.out.println("[OreFoodAchCheck] part " + part + ": " + (System.currentTimeMillis() - start) / 1000 + " s");
        }

        System.out.println("[OreFoodAchCheck] done, fails " + fails);
        cmd(context, "clear @s");
        cmd(context, "difficulty peaceful");
        leave(context);
        context.setScreen(TitleScreen::new);
    }

    // ---------------------------------------------------------------- mining and making

    private void mining(ClientGameTestContext context) {
        cmd(context, "effect give @s minecraft:haste 300 20 true");
        cmd(context, "give @s minecraft:diamond_pickaxe[minecraft:enchantments={\"minecraft:efficiency\":5}]");
        cmd(context, "give @s minecraft:netherite_pickaxe[minecraft:enchantments={\"minecraft:efficiency\":5}]");
        cmd(context, "pyundle give adamantite_ore 1");
        select(context, 0);
        cmd(context, "setblock 160 -60 162 " + NATURAL_ORE);
        mine(context, 0);
        check("ore with a diamond pickaxe: nothing mined, 헛수고", count(context, "adamantite_ore") == 0 && got(context, "adamantite_fragment"));

        select(context, 2);
        useOn(context, new BlockPos(160, -61, 162), Direction.UP);
        context.waitTicks(5);
        select(context, 1);
        mine(context, 1);
        check("an ore I placed does not count: " + count(context, "adamantite_ore"), count(context, "adamantite_ore") == 0);

        cmd(context, "setblock 160 -60 162 " + NATURAL_ORE);
        mine(context, 1);
        long mined = count(context, "adamantite_ore");
        check("natural ore with a netherite pickaxe: " + mined, mined == 1 && got(context, "adamantite_ore"));

        cmd(context, "setblock 160 -60 162 minecraft:stone");
        cmd(context, "tp @s 160.5 -60 160.5 0 29");
        context.waitTicks(4);
        cmd(context, "pyundle ore place meteor_block");
        mine(context, 1);
        long meteor = count(context, "meteor_block");
        check("meteor block: " + meteor, meteor == 1 && got(context, "meteor_block"));
        cmd(context, "effect clear @s minecraft:haste");
    }

    private void crafting(ClientGameTestContext context) {
        cmd(context, "setblock 160 -60 162 minecraft:crafting_table");
        craft(context, "----0----", "pyundle give astrite_block 1");
        check("taking a block apart is not making ingots", !got(context, "astrite_ingot"));
        craft(context, "000000000", "pyundle give adamantite_fragment 9");
        check("adamantite ingot", got(context, "adamantite_ingot"));
        craft(context, "010101111", "pyundle give astrite_fragment 3", "give @s minecraft:gold_ingot 6");
        check("astrite ingot", got(context, "astrite_ingot"));
        craft(context, "000000000", "pyundle give adamantite_ingot 9");
        check("adamantite block", got(context, "adamantite_block"));
        craft(context, "000000000", "pyundle give astrite_ingot 9");
        check("astrite block", got(context, "astrite_block"));
        craft(context, "000-1--1-", "pyundle give adamantite_ingot 3", "give @s minecraft:stick 2");
        check("adamantite pickaxe", got(context, "adamantite_pickaxe"));
        craft(context, "010020000", "give @s minecraft:diamond 7", "pyundle give astrite_upgrade_smithing_template 1",
            "pyundle give astrite_fragment 1");
        check("template copied", got(context, "astrite_upgrade_smithing_template"));

        cmd(context, "setblock 160 -60 162 minecraft:smithing_table");
        cmd(context, "clear @s");
        cmd(context, "pyundle give astrite_upgrade_smithing_template 1");
        cmd(context, "give @s minecraft:diamond_sword 1");
        cmd(context, "pyundle give astrite_ingot 1");
        open(context, new BlockPos(160, -60, 162));
        for (int i = 0; i < 3; i++) {
            click(context, 4 + 27 + i, 0, ContainerInput.QUICK_MOVE);
        }
        context.waitTicks(5);
        click(context, 3, 0, ContainerInput.QUICK_MOVE);
        close(context);
        check("smithing a diamond sword into astrite", got(context, "astrite_sword"));
        cmd(context, "setblock 160 -60 162 minecraft:air");
    }

    // ---------------------------------------------------------------- set and weapon effects

    private void wearing(ClientGameTestContext context) {
        wear(context, "adamantite", 3);
        check("three pieces are not the set", !got(context, "adamantite_chestplate"));
        wear(context, "adamantite", 4);
        check("full adamantite armor", got(context, "adamantite_chestplate"));
    }

    private void guard(ClientGameTestContext context) {
        wear(context, "adamantite", 4);
        cmd(context, "difficulty normal");
        zombie(context, 0.5, 200);
        context.waitTicks(20 * 9);
        long one = count(context, "adamantite_helmet");
        check("hits stopped by the set, 5 a minute from one zombie: " + one, one == 5);
        zombie(context, 0.5, 200);
        context.waitTicks(20 * 8);
        long two = count(context, "adamantite_helmet");
        check("another zombie counts by itself: " + two, two == 10);
        cmd(context, "kill @e[tag=t46]");
    }

    private void reflect(ClientGameTestContext context) {
        wear(context, "astrite", 4);
        check("full astrite armor", got(context, "astrite_chestplate"));

        cmd(context, "difficulty normal");
        cmd(context, "effect give @s minecraft:regeneration 60 10 true");
        for (int i = 0; i < 5; i++) {
            zombie(context, 1.0, 1);
        }
        int waited = 0;
        while (zombies(context) == 5 && waited++ < 80) {
            float yaw = waited % 2 == 0 ? 10 : -10;
            context.runOnClient(client -> client.player.setYRot(yaw));
            context.waitTicks(10);
        }
        cmd(context, "difficulty peaceful");
        context.waitTicks(20);
        long reflected = count(context, "astrite_fragment");
        check("zombies killed by the thrown back damage: " + reflected + " after " + waited / 2 + " s", reflected >= 1);
    }

    private void astrite(ClientGameTestContext context) {
        wear(context, "astrite", 4);
        cmd(context, "effect clear @s");
        cmd(context, "effect give @s minecraft:instant_health 1 10 true");
        cmd(context, "kill @e[type=minecraft:item]");
        cmd(context, "clear @s minecraft:rotten_flesh");
        cmd(context, "pyundle give astrite_sword 1");
        select(context, 0);
        cmd(context, "tp @s 160.5 -60 160.5 0 0");
        cmd(context, "summon minecraft:cow 160.5 -60 162.5 {NoAI:1b,Tags:[\"t46\"],Health:500f,attributes:[{id:\"minecraft:max_health\",base:500}]}");
        context.waitTicks(10);
        hit(context, 6);
        long full = count(context, "astrite_axe");
        cmd(context, "damage @s 12 minecraft:generic");
        hit(context, 10);
        long hurt = count(context, "astrite_axe");
        check("health from the astrite sword: at full health " + full + ", hurt " + hurt, full == 0 && hurt >= 1 && hurt <= 6);
        cmd(context, "kill @e[tag=t46]");

        cmd(context, "attribute @s minecraft:max_health base set 80");
        cmd(context, "effect give @s minecraft:instant_health 1 10 true");
        cmd(context, "tp @s 160.5 -35 160.5 0 0");
        context.waitTicks(80);
        boolean early = got(context, "astrite_boots");
        cmd(context, "effect give @s minecraft:instant_health 1 10 true");
        cmd(context, "tp @s 160.5 -25 160.5 0 0");
        context.waitTicks(90);
        check("fall of 25 blocks: " + early + ", of 35 blocks: " + got(context, "astrite_boots"), !early && got(context, "astrite_boots"));
        cmd(context, "attribute @s minecraft:max_health base reset");
        cmd(context, "clear @s");
    }

    // ---------------------------------------------------------------- food

    private void pot(ClientGameTestContext context) {
        cmd(context, "setblock 160 -61 162 minecraft:magma_block");
        cmd(context, "tp @s 160.5 -60 160.5 0 29");
        cmd(context, "pyundle give cooking_pot 1");
        select(context, 0);
        useOn(context, new BlockPos(160, -61, 162), Direction.UP);
        context.waitTicks(5);
        check("pot placed", got(context, "cooking_pot"));

        cmd(context, "clear @s");
        for (String s : new String[] {"water_bucket 1", "water_bucket 1", "bowl 20", "cooked_beef 20", "baked_potato 20", "carrot 20"}) {
            cmd(context, "give @s minecraft:" + s);
        }
        open(context, new BlockPos(160, -60, 162));
        for (int i = 0; i < 6; i++) {
            click(context, 54 + i, 0, ContainerInput.QUICK_MOVE);
        }
        full(context, 16);
        long before = count(context, "beef_stew");
        open(context, new BlockPos(160, -60, 162));
        click(context, 16, 0, ContainerInput.QUICK_MOVE);
        // the second water bucket goes in once there is room for it
        for (int i = 0; i < 9; i++) {
            if (item(context, 54 + i).contains("water_bucket")) {
                click(context, 54 + i, 0, ContainerInput.QUICK_MOVE);
            }
        }
        full(context, 4);
        long stack = count(context, "beef_stew");
        check("a full stack of 16 by shift-click: " + before + " -> " + stack, before <= 0 && stack == 16 && got(context, "vegetable_stew"));

        open(context, new BlockPos(160, -60, 162));
        click(context, 16, 1, ContainerInput.PICKUP); // half: 2
        click(context, -999, 0, ContainerInput.PICKUP);
        context.runOnClient(client -> { // two single drops in the same tick
            int id = client.player.containerMenu.containerId;
            client.gameMode.handleContainerInput(id, 16, 0, ContainerInput.THROW, client.player);
            client.gameMode.handleContainerInput(id, 16, 0, ContainerInput.THROW, client.player);
        });
        close(context);
        long all = count(context, "beef_stew");
        check("half by right click and two drops in one tick: " + stack + " -> " + all, all == 20);

        cmd(context, "clear @s");
        cmd(context, "give @s minecraft:beef 8");
        open(context, new BlockPos(160, -60, 162));
        click(context, 54, 0, ContainerInput.QUICK_MOVE);
        full(context, 8);
        long cooked = count(context, "minecraft:furnace");
        open(context, new BlockPos(160, -60, 162));
        click(context, 16, 0, ContainerInput.QUICK_MOVE);
        close(context);
        long shift = count(context, "minecraft:furnace");
        check("baked beef by shift-click counts as cooking: " + cooked + " -> " + shift, cooked == 0 && shift == 8);
        check("and not as a dish: " + count(context, "beef_stew"), count(context, "beef_stew") == 20);
        cmd(context, "setblock 160 -60 162 minecraft:air");
        cmd(context, "kill @e[type=minecraft:item]");
    }

    private void eating(ClientGameTestContext context) {
        cmd(context, "tp @s 160.5 -60 160.5 0 -90");
        cmd(context, "difficulty easy"); // hunger does not go down on peaceful
        eat(context, "jerky", 30);
        eat(context, "iced_water", 45);
        check("jerky " + count(context, "jerky") + ", iced water outside the desert " + count(context, "iced_water"),
            count(context, "jerky") == 1 && count(context, "iced_water") == 0);
        cmd(context, "fillbiome " + AREA.formatted(-64, -40) + "minecraft:desert");
        eat(context, "iced_water", 45);
        check("iced water in the desert: " + count(context, "iced_water"), count(context, "iced_water") == 1);
        cmd(context, "fillbiome " + AREA.formatted(-64, -40) + "minecraft:plains");

        eat(context, "fish_soup", 45);
        check("fish soup on land", !got(context, "fish_soup"));
        cmd(context, "fill 159 -60 159 161 -56 161 minecraft:glass");
        cmd(context, "fill 160 -60 160 160 -57 160 minecraft:water");
        eat(context, "fish_soup", 45);
        check("fish soup under water", got(context, "fish_soup"));
        cmd(context, "fill 159 -60 159 161 -56 161 minecraft:air");

        cmd(context, "effect give @s minecraft:fire_resistance 60 0 true");
        cmd(context, "setblock 160 -61 160 minecraft:netherrack");
        cmd(context, "setblock 160 -60 160 minecraft:fire");
        eat(context, "nether_mushroom_hotpot", 45);
        cmd(context, "setblock 160 -60 160 minecraft:air");
        check("hotpot while burning", got(context, "nether_mushroom_hotpot"));
        long kinds = count(context, "honey_glazed_pork");
        check("four kinds are not a full course: " + kinds, kinds == 4 && !got(context, "omelette"));

        eat(context, "cactus_juice", 45);
        check("sick from cactus juice", got(context, "cactus_juice"));
        kinds = count(context, "honey_glazed_pork");
        check("five kinds in a day: " + kinds, kinds == 5 && got(context, "omelette"));
        cmd(context, "effect clear @s");
        cmd(context, "difficulty peaceful");
    }

    private void nether(ClientGameTestContext context) {
        cmd(context, "clear @s");
        cmd(context, "execute in minecraft:the_nether run forceload add 150 150 170 170");
        context.waitTicks(80);
        cmd(context, "execute in minecraft:the_nether run fill 154 97 154 167 103 167 minecraft:netherrack");
        cmd(context, "execute in minecraft:the_nether run fill 160 99 160 160 101 160 minecraft:lava");
        cmd(context, "execute in minecraft:the_nether run setblock 163 98 160 " + NATURAL_ORE);
        cmd(context, "effect clear @s");
        cmd(context, "execute in minecraft:the_nether run tp @s 160.5 99 160.5");
        context.waitFor(client -> client.player != null && client.player.isDeadOrDying(), 20 * 30);
        context.waitTicks(20);
        context.runOnClient(client -> client.player.respawn());
        context.waitFor(client -> client.player != null && !client.player.isDeadOrDying(), 20 * 20);
        context.waitTicks(40);
        context.setScreen(() -> null);
        check("death in lava next to a natural ore", got(context, "minecraft:magma_block"));
        cmd(context, "execute in minecraft:the_nether run forceload remove 150 150 170 170");
    }

    private void shots(ClientGameTestContext context) {
        menu(context);
        context.takeScreenshot("orefood-menu");
        context.setScreen(() -> null);
        List<MenuData.Achievement> all = list(context);
        List<String> ours = all.stream().filter(a -> a.state() == 2 && a.icon().startsWith("pyundlekit:"))
            .map(a -> a.name() + " = " + a.desc()).toList();
        ours.forEach(s -> System.out.println("[OreFoodAchCheck] unlocked " + s));
        check("every unlocked one says how it was earned", ours.stream().noneMatch(s -> s.endsWith("= ")));
    }

    // ---------------------------------------------------------------- the menu's list

    private static void menu(ClientGameTestContext context) {
        context.setScreen(() -> null);
        context.runOnClient(client -> PyundleKitClient.requestMenu("achievements"));
        context.waitFor(client -> client.gui.screen() instanceof PyundleMenuScreen, 20 * 10);
        context.waitTicks(10);
    }

    private static List<MenuData.Achievement> list(ClientGameTestContext context) {
        menu(context);
        List<MenuData.Achievement> all = context.computeOnClient(client -> ((PyundleMenuScreen) client.gui.screen()).data().achievements());
        context.setScreen(() -> null);
        context.waitTicks(2);
        return all;
    }

    private static String icon(String id) {
        return id.contains(":") ? id : "pyundlekit:" + id;
    }

    /** Is an achievement with this icon unlocked? */
    private static boolean got(ClientGameTestContext context, String id) {
        return list(context).stream().anyMatch(a -> a.state() == 2 && a.icon().equals(icon(id)));
    }

    /** Progress shown on the first locked achievement with this icon; -1 when there is none. */
    private static long count(ClientGameTestContext context, String id) {
        return list(context).stream().filter(a -> a.state() != 2 && a.icon().equals(icon(id))).mapToLong(MenuData.Achievement::prog).max().orElse(-1);
    }

    // ---------------------------------------------------------------- playing

    /** Mines the block two in front with the tool in this hotbar slot. */
    private static void mine(ClientGameTestContext context, int slot) {
        select(context, slot);
        cmd(context, "tp @s 160.5 -60 160.5 0 29");
        context.waitTicks(6);
        context.getInput().holdKey(options -> options.keyAttack);
        for (int i = 0; i < 80 && !context.computeOnClient(client -> client.level.getBlockState(new BlockPos(160, -60, 162)).isAir()); i++) {
            context.waitTicks(4);
        }
        context.getInput().releaseKey(options -> options.keyAttack);
        context.waitTicks(6);
        if (!context.computeOnClient(client -> client.level.getBlockState(new BlockPos(160, -60, 162)).isAir())) {
            System.out.println("[OreFoodAchCheck] block not broken with slot " + slot);
        }
    }

    /** Fills the crafting grid from hotbar slots (one digit per cell, - for empty) and shift-clicks the result out. */
    private static void craft(ClientGameTestContext context, String grid, String... gives) {
        cmd(context, "clear @s");
        for (String give : gives) {
            cmd(context, give);
        }
        cmd(context, "tp @s 160.5 -60 160.5 0 29");
        open(context, new BlockPos(160, -60, 162));
        for (int kind = 0; kind < gives.length; kind++) {
            click(context, 37 + kind, 0, ContainerInput.PICKUP);
            for (int cell = 0; cell < 9; cell++) {
                if (grid.charAt(cell) == '0' + kind) {
                    click(context, 1 + cell, 1, ContainerInput.PICKUP);
                }
            }
            click(context, 37 + kind, 0, ContainerInput.PICKUP);
        }
        context.waitTicks(4);
        click(context, 0, 0, ContainerInput.QUICK_MOVE);
        close(context);
    }

    private void wear(ClientGameTestContext context, String set, int pieces) {
        cmd(context, "kill @e[type=minecraft:item]"); // a picked up drop would take the first slot
        cmd(context, "clear @s");
        cmd(context, "tp @s 160.5 -60 160.5 0 -90");
        String[] parts = {"helmet", "chestplate", "leggings", "boots"};
        for (int i = 0; i < pieces; i++) {
            cmd(context, "pyundle give " + set + "_" + parts[i] + " 1");
        }
        for (int i = 0; i < pieces; i++) {
            select(context, i);
            context.runOnClient(client -> client.gameMode.useItem(client.player, InteractionHand.MAIN_HAND));
            context.waitTicks(4);
        }
        cmd(context, "damage @s 1 minecraft:generic");
        context.waitTicks(4);
        cmd(context, "data get entity @s equipment"); // the server's side, printed in the client log as chat
        int worn = context.computeOnClient(client -> {
            int n = 0;
            for (int slot = 36; slot < 40; slot++) {
                n += client.player.getInventory().getItem(slot).isEmpty() ? 0 : 1;
            }
            return n;
        });
        check("wearing " + worn + " of " + pieces + " " + set, worn == pieces);
    }

    private static void zombie(ClientGameTestContext context, double damage, int health) {
        // a command may not be longer than 256 characters
        cmd(context, "summon zombie 160.5 -60 162.0 {Tags:[\"t46\"],IsBaby:0b,Health:" + health
            + "f,equipment:{head:{id:\"stone_button\"}},attributes:[{id:\"attack_damage\",base:" + damage
            + "},{id:\"max_health\",base:" + health + "}]}");
    }

    private static int zombies(ClientGameTestContext context) {
        return context.computeOnClient(client -> {
            int n = 0;
            for (Entity e : client.level.entitiesForRendering()) {
                if (e instanceof LivingEntity l && l.isAlive() && e.typeHolder().is(net.minecraft.resources.Identifier.withDefaultNamespace("zombie"))) {
                    n++;
                }
            }
            return n;
        });
    }

    private static void hit(ClientGameTestContext context, int times) {
        for (int i = 0; i < times; i++) {
            context.runOnClient(client -> {
                for (Entity e : client.level.entitiesForRendering()) {
                    if (e != client.player && e instanceof LivingEntity && e.distanceTo(client.player) < 4) {
                        client.gameMode.attack(client.player, e);
                        return;
                    }
                }
            });
            context.waitTicks(16);
        }
    }

    /** Waits (menu closed) until the pot's result slot holds this many. */
    private static void full(ClientGameTestContext context, int amount) {
        int have = 0;
        for (int i = 0; i < 60 && have < amount; i++) {
            context.waitTicks(10);
            have = context.computeOnClient(client -> client.player.containerMenu.getSlot(16).getItem().getCount());
        }
        System.out.println("[OreFoodAchCheck] pot result " + have + " of " + item(context, 16));
        close(context);
    }

    private static String item(ClientGameTestContext context, int slot) {
        return context.computeOnClient(client -> client.player.containerMenu.getSlot(slot).getItem().toString());
    }

    private static void eat(ClientGameTestContext context, String id, int ticks) {
        cmd(context, "kill @e[type=minecraft:item]");
        cmd(context, "clear @s");
        cmd(context, "effect give @s minecraft:hunger 20 255 true");
        context.waitFor(client -> client.player.getFoodData().getFoodLevel() <= 12, 20 * 20);
        cmd(context, "effect clear @s minecraft:hunger");
        cmd(context, "pyundle give " + id + " 1");
        select(context, 0);
        context.getInput().holdKey(options -> options.keyUse);
        context.waitTicks(ticks);
        context.getInput().releaseKey(options -> options.keyUse);
        context.waitTicks(6);
    }

    private static void select(ClientGameTestContext context, int slot) {
        context.runOnClient(client -> client.player.getInventory().setSelectedSlot(slot));
        context.waitTicks(3);
    }

    private static void useOn(ClientGameTestContext context, BlockPos pos, Direction side) {
        context.runOnClient(client -> client.gameMode.useItemOn(client.player, InteractionHand.MAIN_HAND,
            new BlockHitResult(Vec3.atCenterOf(pos), side, pos, false)));
    }

    private static void open(ClientGameTestContext context, BlockPos pos) {
        context.runOnClient(client -> client.player.getInventory().setSelectedSlot(8));
        context.waitTicks(3);
        useOn(context, pos, Direction.NORTH);
        context.waitFor(client -> client.player.containerMenu != client.player.inventoryMenu, 100);
        context.waitTicks(5);
    }

    private static void click(ClientGameTestContext context, int slot, int button, ContainerInput input) {
        context.runOnClient(client -> client.gameMode.handleContainerInput(client.player.containerMenu.containerId, slot, button, input, client.player));
        context.waitTicks(2);
    }

    private static void close(ClientGameTestContext context) {
        context.waitTicks(3);
        context.runOnClient(client -> client.player.closeContainer());
        context.waitTicks(4);
    }

    private static void join(ClientGameTestContext context, String address) {
        context.runOnClient(client -> ConnectScreen.startConnecting(new TitleScreen(), client, ServerAddress.parseString(address),
            new ServerData("pyundle-test", address, ServerData.Type.OTHER), false, null));
        context.waitFor(client -> client.player != null && client.level != null, 20 * 60);
        context.waitTicks(60);
        context.setScreen(() -> null);
    }

    private static void leave(ClientGameTestContext context) {
        context.runOnClient(Minecraft::disconnectWithProgressScreen);
        context.waitFor(client -> client.level == null, 20 * 20);
        context.waitTicks(40);
    }

    private void check(String what, boolean ok) {
        if (!ok) {
            fails++;
        }
        System.out.println("[OreFoodAchCheck] " + (ok ? "PASS " : "FAIL ") + what);
    }

    private static void cmd(ClientGameTestContext context, String command) {
        context.runOnClient(client -> client.getConnection().sendCommand(command));
        context.waitTicks(4);
    }
}
