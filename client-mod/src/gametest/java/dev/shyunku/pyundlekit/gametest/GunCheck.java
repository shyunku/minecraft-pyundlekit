package dev.shyunku.pyundlekit.gametest;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.phys.AABB;

/**
 * #35 pistol, server side and input: reload with R, left click fires (tap and hold), shots hit villagers
 * and pets like arrows do, stop at armor stands, no mining with the pistol, aiming is item use, empty magazine reloads by itself.
 * Runs only when PYUNDLE_GUN_CHECK (host:port) is set. Prints "[GunCheck] PASS/FAIL ..." lines.
 */
public final class GunCheck implements FabricClientGameTest {
    private static final InputConstants.Key LEFT = InputConstants.getKey("key.mouse.left");
    private static final InputConstants.Key RIGHT = InputConstants.getKey("key.mouse.right");
    private static final InputConstants.Key R = InputConstants.getKey("key.keyboard.r");
    private int fails;

    @Override
    public void runTest(ClientGameTestContext context) {
        String address = System.getenv("PYUNDLE_GUN_CHECK");
        if (address == null || address.isBlank()) {
            return;
        }
        context.getInput().resizeWindow(1280, 720);
        context.runOnClient(client -> {
            client.options.guiScale().set(2);
            // right monitor, out of the way
            org.lwjgl.sdl.SDLVideo.SDL_SetWindowPosition(client.getWindow().handle(), 2560 + 200, 120);
        });
        context.runOnClient(client -> ConnectScreen.startConnecting(new TitleScreen(), client, ServerAddress.parseString(address),
            new ServerData("pyundle-test", address, ServerData.Type.OTHER), false, null));
        context.waitFor(client -> client.player != null && client.level != null, 20 * 60);
        context.waitTicks(100);
        context.setScreen(() -> null);
        cmd(context, "difficulty peaceful");
        cmd(context, "gamemode creative");
        cmd(context, "fill 100 -61 100 140 -61 130 minecraft:grass_block");
        cmd(context, "fill 100 -60 100 140 -50 130 air");
        cmd(context, "kill @e[type=!player,x=120,y=-60,z=115,distance=..40]");
        cmd(context, "tp @s 110.5 -60 110.5 0 0");
        context.waitTicks(20);
        cmd(context, "gamemode survival");
        cmd(context, "clear @s");
        cmd(context, "pyundle gun give pistol 1");
        cmd(context, "pyundle gun give bullet 20");
        context.runOnClient(client -> client.player.getInventory().setSelectedSlot(0));
        context.waitTicks(10);
        check("pistol in hand, magazine empty (" + loaded(context) + ")", holdsPistol(context) && loaded(context) == 0);

        // reload with R
        context.runOnClient(client -> KeyMapping.click(R));
        context.waitTicks(50);
        check("R reloads 8 (" + loaded(context) + "), 12 bullets left (" + bullets(context) + ")", loaded(context) == 8 && bullets(context) == 12);

        // tap fires one shot at a cow 5 blocks ahead: 10 -> 4 health
        cmd(context, "summon cow 110.5 -60 115.5 {NoAI:1b}");
        context.waitTicks(10);
        cmd(context, "tp @s 110.5 -60 110.5 facing 110.5 -60.92 115.5");
        context.waitTicks(10);
        aimOn(context);
        context.waitTicks(15);
        check("right click held aims (using the pistol: " + usingPistol(context) + ")", usingPistol(context));
        check("aiming slows and stops sprinting (sprinting: " + sprinting(context) + ")", !sprinting(context));
        tap(context);
        context.waitTicks(10);
        float cow = health(context, 110.5, 115.5);
        check("one tap: cow took 7 (health " + cow + "), magazine 7 (" + loaded(context) + ")", Math.abs(cow - 3) < 0.01 && loaded(context) == 7);
        check("one shot used one durability (" + damage(context) + ")", damage(context) == 1);
        context.waitTicks(20);
        tap(context);
        context.waitTicks(20);
        check("second tap kills the cow", health(context, 110.5, 115.5) <= 0);

        // head hit: x1.25 (10 -> 1.25 health)
        cmd(context, "summon cow 110.5 -60 115.5 {NoAI:1b}");
        cmd(context, "tp @s 110.5 -60 110.5 facing 110.5 -60.37 115.5");
        context.waitTicks(15);
        tap(context);
        context.waitTicks(10);
        float head = health(context, 110.5, 115.5);
        check("head hit: cow took 8.75 (health " + head + ")", Math.abs(head - 1.25) < 0.01);
        cmd(context, "kill @e[type=cow]");
        context.waitTicks(20);

        // a villager in front of a cow: the shot hits the villager, like an arrow, and stops there
        cmd(context, "kill @e[type=item]");
        cmd(context, "summon villager 110.5 -60 113.5 {NoAI:1b}");
        cmd(context, "summon cow 110.5 -60 117.5 {NoAI:1b}");
        context.waitTicks(10);
        cmd(context, "tp @s 110.5 -60 110.5 facing 110.5 -60.92 117.5");
        context.waitTicks(15);
        tap(context);
        context.waitTicks(10);
        float villager = health(context, 110.5, 113.5);
        check("villager hit (" + villager + "), cow behind it not (" + health(context, 110.5, 117.5) + ")",
            villager > 0 && villager < 20 && health(context, 110.5, 117.5) >= 10);
        cmd(context, "kill @e[type=villager]");
        cmd(context, "kill @e[type=cow]");
        // a tamed wolf with a name tag is hit as well (somebody else's pet)
        cmd(context, "summon wolf 110.5 -60 115.5 {NoAI:1b,Owner:[I;1,2,3,4],CustomName:\"pet\"}");
        cmd(context, "tp @s 110.5 -60 110.5 facing 110.5 -61.1 115.5");
        context.waitTicks(15);
        float wolf0 = health(context, 110.5, 115.5);
        tap(context);
        context.waitTicks(10);
        float wolf = health(context, 110.5, 115.5);
        check("named pet hit (" + wolf0 + " -> " + wolf + ")", wolf0 > 0 && wolf < wolf0);
        cmd(context, "kill @e[type=wolf]");

        // an armor stand stops the shot and is not broken
        cmd(context, "kill @e[type=cow]");
        cmd(context, "summon armor_stand 114.5 -60 113.5");
        cmd(context, "summon cow 114.5 -60 117.5 {NoAI:1b}");
        context.waitTicks(10);
        cmd(context, "tp @s 114.5 -60 110.5 facing 114.5 -60.92 117.5");
        context.waitTicks(15);
        tap(context);
        context.waitTicks(10);
        boolean stand = context.computeOnClient(client -> !client.level.getEntitiesOfClass(net.minecraft.world.entity.decoration.ArmorStand.class,
            new AABB(113, -61, 112, 116, -57, 115)).isEmpty());
        check("armor stand still there (" + stand + "), cow behind not hit (" + health(context, 114.5, 117.5) + ")",
            stand && health(context, 114.5, 117.5) >= 10);

        // single shot: a click held down fires once; clicks faster than 0.5 s are dropped
        aimOff(context);
        context.runOnClient(client -> KeyMapping.click(R));
        context.waitTicks(50);
        int before = loaded(context);
        cmd(context, "tp @s 120.5 -60 110.5 0 -30");
        context.waitTicks(10);
        context.runOnClient(client -> {
            KeyMapping.click(LEFT);
            KeyMapping.set(LEFT, true);
        });
        context.waitTicks(31);
        context.runOnClient(client -> KeyMapping.set(LEFT, false));
        context.waitTicks(5);
        int held = before - loaded(context);
        check("a click held 1.5 s fires once (" + held + ")", held == 1);
        before = loaded(context);
        for (int i = 0; i < 5; i++) {
            tap(context);
            context.waitTicks(1);
        }
        context.waitTicks(5);
        int fast = before - loaded(context);
        check("5 clicks within 0.25 s fire once (" + fast + ")", fast == 1);
        for (int i = 0; i < 12; i++) {
            context.waitTicks(11);
            tap(context);
        }
        context.waitTicks(60);
        check("after emptying, it reloaded by itself (" + loaded(context) + " loaded, " + bullets(context) + " bullets)",
            loaded(context) > 0 && bullets(context) < 12);

        // no mining with the pistol (the shots land on the dirt and leave it there)
        cmd(context, "setblock 120 -60 112 minecraft:dirt");
        cmd(context, "tp @s 120.5 -60 110.5 facing 120.5 -61.12 112.5");
        context.waitTicks(10);
        context.runOnClient(client -> KeyMapping.set(LEFT, true));
        context.waitTicks(40);
        context.runOnClient(client -> KeyMapping.set(LEFT, false));
        context.waitTicks(10);
        check("dirt in front is not mined while holding the pistol",
            context.computeOnClient(client -> !client.level.getBlockState(new BlockPos(120, -60, 112)).isAir()));

        // out of ammo: firing does nothing
        cmd(context, "clear @s minecraft:netherite_scrap[minecraft:item_model=\"pyundlekit:bullet\"]");
        cmd(context, "tp @s 120.5 -60 110.5 0 -30");
        context.waitTicks(10);
        for (int i = 0; i < 12; i++) {
            tap(context);
            context.waitTicks(11);
        }
        context.waitTicks(30);
        check("no bullets: magazine ends empty and nothing reloads (" + loaded(context) + ", " + bullets(context) + ")",
            loaded(context) == 0 && bullets(context) == 0);

        // HUD captures (first person, GUI 2): hip, aiming, reloading, hit X; third person aiming
        cmd(context, "pyundle gun give bullet 20");
        cmd(context, "kill @e[type=!player,x=120,y=-60,z=115,distance=..40]");
        cmd(context, "summon cow 110.5 -60 118.5 {NoAI:1b}");
        cmd(context, "tp @s 110.5 -60 110.5 facing 110.5 -60.92 118.5");
        context.runOnClient(client -> KeyMapping.click(R));
        context.waitTicks(60);
        tap(context);
        context.waitTicks(12);
        clearChat(context);
        context.takeScreenshot("gun-hud-hip");
        aimOn(context);
        context.waitTicks(15);
        clearChat(context);
        context.takeScreenshot("gun-hud-aim");
        tap(context);
        context.waitTicks(1);
        context.takeScreenshot("gun-hud-hit");
        aimOff(context);
        context.waitTicks(15);
        context.runOnClient(client -> KeyMapping.click(R));
        context.waitTicks(10);
        context.takeScreenshot("gun-hud-reload");
        context.waitTicks(40);
        context.runOnClient(client -> client.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_FRONT));
        aimOn(context);
        context.waitTicks(15);
        context.takeScreenshot("gun-third-aim");
        aimOff(context);
        context.takeScreenshot("gun-third-hold");
        context.runOnClient(client -> client.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_BACK));
        aimOn(context);
        context.waitTicks(15);
        context.takeScreenshot("gun-third-aim-back");
        aimOff(context);
        context.runOnClient(client -> client.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON));
        enchantments(context);
        craftCaptures(context);
        finish(context);
    }

    private static final String ALL_BOOK = "enchanted_book[stored_enchantments={\"minecraft:power\":5,\"minecraft:quick_charge\":3,"
        + "\"minecraft:piercing\":4,\"minecraft:flame\":1,\"minecraft:punch\":2,\"minecraft:unbreaking\":3,\"minecraft:mending\":1}]";
    private static final BlockPos ANVIL = new BlockPos(112, -60, 104);
    private static final BlockPos GRINDSTONE = new BlockPos(114, -60, 104);

    /** Anvil + book only, vanilla costs and merging; each allowed enchantment changes the shot; grindstone takes them off. */
    private void enchantments(ClientGameTestContext context) {
        cmd(context, "kill @e[type=!player,x=120,y=-60,z=115,distance=..40]");
        cmd(context, "clear @s");
        cmd(context, "setblock 112 -60 104 minecraft:anvil");
        cmd(context, "setblock 114 -60 104 minecraft:grindstone[face=floor]");
        cmd(context, "tp @s 113 -60 106.5 180 30");
        cmd(context, "xp set @s 60 levels");
        cmd(context, "pyundle gun give pistol 1");
        cmd(context, "give @s enchanted_book[stored_enchantments={\"minecraft:sharpness\":5,\"minecraft:infinity\":1}]");
        context.waitTicks(10);

        // a book of enchantments the pistol does not take: no result
        open(context, ANVIL);
        moveIn(context, true);
        moveIn(context, false);
        check("sharpness + infinity book: no anvil result", resultSlot(context).isEmpty());
        close(context);
        cmd(context, "clear @s minecraft:enchanted_book");
        cmd(context, "give @s " + ALL_BOOK);
        context.waitTicks(5);

        // all seven at once: vanilla book cost 5+3+4+2+4+3+2 = 23 levels
        open(context, ANVIL);
        moveIn(context, true);
        moveIn(context, false);
        ItemStack result = resultSlot(context);
        int cost = context.computeOnClient(client -> ((net.minecraft.world.inventory.AnvilMenu) client.player.containerMenu).getCost());
        String tip = tooltip(context, result);
        System.out.println("[GunCheck] enchanted tooltip: " + tip);
        check("all-seven book: 7 enchantments (" + result.getEnchantments().size() + "), cost 23 (" + cost + ")",
            result.getEnchantments().size() == 7 && cost == 23);
        boolean ko = tip.contains("힘 V") && tip.contains("빠른 장전 III") && tip.contains("관통 IV") && tip.contains("화염")
            && tip.contains("밀어내기 II") && tip.contains("내구성 III") && tip.contains("수선");
        boolean en = tip.contains("Power V") && tip.contains("Quick Charge III") && tip.contains("Piercing IV") && tip.contains("Flame")
            && tip.contains("Punch II") && tip.contains("Unbreaking III") && tip.contains("Mending");
        check("tooltip names them like vanilla (Power V ... Mending)", ko || en);
        check("lore shows 9 damage and 1.4 s reload", tip.contains("9 피해") && tip.contains("장전 1.4초"));
        context.runOnClient(client -> client.gameMode.handleContainerInput(client.player.containerMenu.containerId, 2, 0,
            net.minecraft.world.inventory.ContainerInput.QUICK_MOVE, client.player));
        context.waitTicks(5);
        int levels = context.computeOnClient(client -> client.player.experienceLevel);
        check("took it for 23 levels (60 -> " + levels + ")", levels == 37);
        close(context);
        selectPistol(context);
        boolean foil = context.computeOnClient(client -> client.player.getMainHandItem().hasFoil());
        check("enchanted pistol has the glint", foil);
        clearChat(context);
        context.takeScreenshot("gun-enchanted-hand");

        // Quick Charge III: reload in 1.4 s
        cmd(context, "pyundle gun give bullet 64");
        cmd(context, "tp @s 110.5 -60 110.5 0 -30");
        context.waitTicks(5);
        context.runOnClient(client -> KeyMapping.click(R));
        context.waitTicks(32);
        check("Quick Charge III reloads within 32 ticks (" + loaded(context) + ")", loaded(context) == 8);

        // Power V + Piercing + Flame: three cows in a row each take 9 and burn
        cmd(context, "summon cow 110.5 -60 114.5 {NoAI:1b}");
        cmd(context, "summon cow 110.5 -60 116.5 {NoAI:1b}");
        cmd(context, "summon cow 110.5 -60 118.5 {NoAI:1b}");
        context.waitTicks(10);
        cmd(context, "tp @s 110.5 -60 110.5 facing 110.5 -61.3 118.5");
        context.waitTicks(5);
        aimOn(context);
        context.waitTicks(15);
        tap(context);
        context.waitTicks(4);
        float c1 = health(context, 110.5, 114.5);
        float c2 = health(context, 110.5, 116.5);
        float c3 = health(context, 110.5, 118.5);
        boolean fire = context.computeOnClient(client -> client.level.getEntitiesOfClass(net.minecraft.world.entity.animal.cow.Cow.class,
            new AABB(109, -61, 113, 112, -57, 120)).stream().filter(Entity::isOnFire).count() == 3);
        check(String.format("Power V + Piercing: three cows hit for 9 (%.1f %.1f %.1f), Flame: all burning (%s)", c1, c2, c3, fire),
            c1 > 0 && c1 <= 1.01 && c2 > 0 && c2 <= 1.01 && c3 > 0 && c3 <= 1.01 && fire);
        aimOff(context);
        cmd(context, "kill @e[type=cow]");

        // Punch II: a walking cow is thrown back a few blocks
        cmd(context, "summon cow 110.5 -60 113.5");
        context.waitTicks(10);
        double z0 = cowZ(context);
        cmd(context, "tp @s 110.5 -60 110.5 facing 110.5 -60.92 " + z0);
        context.waitTicks(5);
        aimOn(context);
        context.waitTicks(15);
        tap(context);
        context.waitTicks(25);
        aimOff(context);
        double z1 = cowZ(context);
        check(String.format("Punch II knocks the cow back (%.2f -> %.2f)", z0, z1), z1 - z0 > 2);
        cmd(context, "kill @e[type=cow]");

        // Unbreaking III: far less than one durability per shot
        cmd(context, "tp @s 110.5 -60 110.5 0 -30");
        context.waitTicks(5);
        int d0 = damage(context);
        int ammo0 = loaded(context) + bullets(context);
        for (int i = 0; i < 40; i++) {
            context.waitTicks(11);
            tap(context);
        }
        context.waitTicks(20);
        int shots = ammo0 - loaded(context) - bullets(context);
        int used = damage(context) - d0;
        check("Unbreaking III: " + shots + " shots used " + used + " durability", shots >= 20 && used * 2 <= shots);

        // Mending: experience repairs it
        if (damage(context) == 0) {
            cmd(context, "pyundle gun give bullet 1"); // keep going; nothing to mend
        }
        int before = damage(context);
        cmd(context, "summon experience_orb ~ ~ ~ {Value:20}");
        context.waitTicks(20);
        check("Mending: experience repaired it (" + before + " -> " + damage(context) + ")", before == 0 || damage(context) < before);

        // two pistols merge like vanilla: enchantments kept, durability added
        cmd(context, "pyundle gun give pistol 1");
        cmd(context, "tp @s 113 -60 106.5 180 30");
        context.waitTicks(5);
        int worn = damage(context);
        open(context, ANVIL);
        moveIn(context, true);
        moveIn(context, true);
        ItemStack merged = resultSlot(context);
        check("pistol + pistol: enchantments kept (" + merged.getEnchantments().size() + "), worn " + worn + " -> "
            + merged.getDamageValue(), merged.getEnchantments().size() == 7 && (worn == 0 || merged.getDamageValue() < worn));
        close(context);
        cmd(context, "clear @s");

        // same level twice goes one up: Unbreaking II + II = III; prior work raises the second cost (1 + 3)
        cmd(context, "pyundle gun give pistol 1");
        cmd(context, "give @s enchanted_book[stored_enchantments={\"minecraft:unbreaking\":2}] 2");
        context.waitTicks(5);
        open(context, ANVIL);
        moveIn(context, true);
        moveIn(context, false);
        context.runOnClient(client -> client.gameMode.handleContainerInput(client.player.containerMenu.containerId, 2, 0,
            net.minecraft.world.inventory.ContainerInput.QUICK_MOVE, client.player));
        context.waitTicks(5);
        moveIn(context, true);
        moveIn(context, false);
        ItemStack twice = resultSlot(context);
        int cost2 = context.computeOnClient(client -> ((net.minecraft.world.inventory.AnvilMenu) client.player.containerMenu).getCost());
        String tip2 = tooltip(context, twice);
        boolean ub3 = tip2.contains("내구성 III") || tip2.contains("Unbreaking III");
        check("Unbreaking II + II = III (" + ub3 + "), second cost 4 (" + cost2 + ")", ub3 && cost2 == 4);
        context.runOnClient(client -> client.gameMode.handleContainerInput(client.player.containerMenu.containerId, 2, 0,
            net.minecraft.world.inventory.ContainerInput.QUICK_MOVE, client.player));
        context.waitTicks(5);
        close(context);

        // the grindstone takes them off and the lore goes back to the base numbers
        cmd(context, "clear @s");
        cmd(context, "pyundle gun give pistol 1");
        cmd(context, "give @s " + ALL_BOOK);
        context.waitTicks(5);
        open(context, ANVIL);
        moveIn(context, true);
        moveIn(context, false);
        context.runOnClient(client -> client.gameMode.handleContainerInput(client.player.containerMenu.containerId, 2, 0,
            net.minecraft.world.inventory.ContainerInput.QUICK_MOVE, client.player));
        context.waitTicks(5);
        close(context);
        open(context, GRINDSTONE);
        moveIn(context, true);
        ItemStack ground = resultSlot(context);
        String tip3 = tooltip(context, ground);
        check("grindstone: no enchantments left (" + ground.getEnchantments().size() + "), lore back to 7 damage / 2 s",
            !ground.isEmpty() && ground.getEnchantments().isEmpty() && tip3.contains("7 피해") && tip3.contains("장전 2초"));
        close(context);
        cmd(context, "setblock 112 -60 104 air");
        cmd(context, "setblock 114 -60 104 air");
    }

    /** Inventory and crafting table captures of the cylinder and pistol recipes (art check). */
    private void craftCaptures(ClientGameTestContext context) {
        cmd(context, "clear @s");
        cmd(context, "setblock 112 -60 104 minecraft:crafting_table");
        cmd(context, "tp @s 113 -60 106.5 180 30");
        cmd(context, "give @s minecraft:iron_ingot 7");
        cmd(context, "give @s minecraft:copper_ingot 1");
        cmd(context, "give @s minecraft:stick 1");
        cmd(context, "pyundle gun give pistol_part 2");
        cmd(context, "pyundle gun give pistol_cylinder 3");
        cmd(context, "pyundle gun give pistol 1");
        context.waitTicks(10);
        context.setScreen(() -> new net.minecraft.client.gui.screens.inventory.InventoryScreen(Minecraft.getInstance().player));
        context.waitTicks(10);
        context.takeScreenshot("gun-inventory-cylinder");
        context.setScreen(() -> null);
        context.waitTicks(5);

        // cylinder: iron ingots around a copper ingot
        open(context, new BlockPos(112, -60, 104));
        place(context, "minecraft:iron_ingot", 2, 4, 6, 8);
        place(context, "minecraft:copper_ingot", 5);
        ItemStack cyl = context.computeOnClient(client -> client.player.containerMenu.getSlot(0).getItem().copy());
        check("cylinder recipe gives the cylinder (" + cyl.get(DataComponents.ITEM_MODEL) + ")",
            String.valueOf(cyl.get(DataComponents.ITEM_MODEL)).equals("pyundlekit:pistol_cylinder"));
        context.takeScreenshot("gun-craft-cylinder");
        close(context);

        // pistol: iron x3 / part, cylinder, part / stick
        open(context, new BlockPos(112, -60, 104));
        place(context, "minecraft:iron_ingot", 1, 2, 3);
        place(context, "pyundlekit:pistol_part", 4, 6);
        place(context, "pyundlekit:pistol_cylinder", 5);
        place(context, "minecraft:stick", 7);
        ItemStack gun = context.computeOnClient(client -> client.player.containerMenu.getSlot(0).getItem().copy());
        check("pistol recipe gives the pistol", dev.shyunku.pyundlekit.client.Guns.isPistol(gun));
        context.takeScreenshot("gun-craft-pistol");
        close(context);
        cmd(context, "setblock 112 -60 104 air");
    }

    /** Picks up the stack whose item model (or item id) is id and drops one into each crafting grid slot. */
    private static void place(ClientGameTestContext context, String id, int... grid) {
        context.runOnClient(client -> {
            var menu = client.player.containerMenu;
            for (int i = 10; i < menu.slots.size(); i++) {
                ItemStack st = menu.getSlot(i).getItem();
                if (!st.isEmpty() && String.valueOf(st.get(DataComponents.ITEM_MODEL)).equals(id)) {
                    var gm = client.gameMode;
                    gm.handleContainerInput(menu.containerId, i, 0, net.minecraft.world.inventory.ContainerInput.PICKUP, client.player);
                    for (int g : grid) {
                        gm.handleContainerInput(menu.containerId, g, 1, net.minecraft.world.inventory.ContainerInput.PICKUP, client.player);
                    }
                    gm.handleContainerInput(menu.containerId, i, 0, net.minecraft.world.inventory.ContainerInput.PICKUP, client.player);
                    return;
                }
            }
        });
        context.waitTicks(8);
    }

    private static void open(ClientGameTestContext context, BlockPos pos) {
        context.runOnClient(client -> client.gameMode.useItemOn(client.player, net.minecraft.world.InteractionHand.MAIN_HAND,
            new net.minecraft.world.phys.BlockHitResult(net.minecraft.world.phys.Vec3.atCenterOf(pos), net.minecraft.core.Direction.UP, pos, false)));
        context.waitTicks(10);
    }

    private static void close(ClientGameTestContext context) {
        context.runOnClient(client -> client.player.closeContainer());
        context.waitTicks(5);
    }

    /** Shift-clicks the first pistol (or enchanted book) from the inventory part of the open menu. */
    private static void moveIn(ClientGameTestContext context, boolean pistol) {
        context.runOnClient(client -> {
            var menu = client.player.containerMenu;
            for (int i = 3; i < menu.slots.size(); i++) {
                ItemStack s = menu.getSlot(i).getItem();
                boolean match = pistol ? dev.shyunku.pyundlekit.client.Guns.isPistol(s) : s.is(net.minecraft.world.item.Items.ENCHANTED_BOOK);
                if (match) {
                    client.gameMode.handleContainerInput(menu.containerId, i, 0, net.minecraft.world.inventory.ContainerInput.QUICK_MOVE, client.player);
                    return;
                }
            }
        });
        context.waitTicks(8);
    }

    private static ItemStack resultSlot(ClientGameTestContext context) {
        return context.computeOnClient(client -> client.player.containerMenu.getSlot(2).getItem().copy());
    }

    private static String tooltip(ClientGameTestContext context, ItemStack stack) {
        return context.computeOnClient(client -> String.join(" | ", stack.getTooltipLines(net.minecraft.world.item.Item.TooltipContext.of(client.level),
            client.player, net.minecraft.world.item.TooltipFlag.Default.NORMAL).stream().map(net.minecraft.network.chat.Component::getString).toList()));
    }

    private static void selectPistol(ClientGameTestContext context) {
        context.runOnClient(client -> {
            for (int i = 0; i < 9; i++) {
                if (dev.shyunku.pyundlekit.client.Guns.isPistol(client.player.getInventory().getItem(i))) {
                    client.player.getInventory().setSelectedSlot(i);
                    return;
                }
            }
        });
        context.waitTicks(5);
    }

    private static double cowZ(ClientGameTestContext context) {
        return context.computeOnClient(client -> client.level.getEntitiesOfClass(net.minecraft.world.entity.animal.cow.Cow.class,
            new AABB(100, -61, 100, 140, -55, 130)).stream().findFirst().map(Entity::getZ).orElse(-1.0));
    }

    private static void clearChat(ClientGameTestContext context) {
        context.runOnClient(client -> client.gui.hud.getChat().clearMessages(false));
    }

    private static void tap(ClientGameTestContext context) {
        context.runOnClient(client -> KeyMapping.click(LEFT));
    }

    private static void aimOn(ClientGameTestContext context) {
        context.runOnClient(client -> {
            KeyMapping.click(RIGHT);
            KeyMapping.set(RIGHT, true);
        });
    }

    private static void aimOff(ClientGameTestContext context) {
        context.runOnClient(client -> KeyMapping.set(RIGHT, false));
        context.waitTicks(5);
    }

    private static boolean holdsPistol(ClientGameTestContext context) {
        return context.computeOnClient(client -> dev.shyunku.pyundlekit.client.Guns.isPistol(client.player.getMainHandItem()));
    }

    private static boolean usingPistol(ClientGameTestContext context) {
        return context.computeOnClient(client -> client.player.isUsingItem()
            && dev.shyunku.pyundlekit.client.Guns.isPistol(client.player.getUseItem()));
    }

    private static boolean sprinting(ClientGameTestContext context) {
        return context.computeOnClient(client -> client.player.isSprinting());
    }

    private static int loaded(ClientGameTestContext context) {
        return context.computeOnClient(client -> {
            ItemStack s = client.player.getMainHandItem();
            CustomData data = s.get(DataComponents.CUSTOM_DATA);
            if (data == null) {
                return -1;
            }
            CompoundTag tag = data.copyTag();
            return tag.getCompound("PublicBukkitValues").flatMap(t -> t.getInt("pyundlekit:loaded")).orElse(-1);
        });
    }

    private static int damage(ClientGameTestContext context) {
        return context.computeOnClient(client -> client.player.getMainHandItem().getDamageValue());
    }

    private static int bullets(ClientGameTestContext context) {
        return context.computeOnClient(client -> {
            int n = 0;
            var inv = client.player.getInventory();
            for (int i = 0; i < inv.getContainerSize(); i++) {
                ItemStack s = inv.getItem(i);
                var model = s.get(DataComponents.ITEM_MODEL);
                if (model != null && model.toString().equals("pyundlekit:bullet")) {
                    n += s.getCount();
                }
            }
            return n;
        });
    }

    /** Health of the living entity standing at (x, z); 0 when none is left there. */
    private static float health(ClientGameTestContext context, double x, double z) {
        return context.computeOnClient(client -> {
            for (Entity e : client.level.getEntitiesOfClass(LivingEntity.class, new AABB(x - 0.6, -61, z - 0.6, x + 0.6, -57, z + 0.6))) {
                if (e instanceof LivingEntity le && !(e instanceof net.minecraft.world.entity.player.Player) && le.isAlive()) {
                    return le.getHealth();
                }
            }
            return 0f;
        });
    }

    private void finish(ClientGameTestContext context) {
        System.out.println("[GunCheck] done, fails " + fails);
        context.runOnClient(Minecraft::disconnectWithProgressScreen);
        context.waitFor(client -> client.level == null, 20 * 20);
        context.setScreen(TitleScreen::new);
    }

    private void check(String what, boolean ok) {
        if (!ok) {
            fails++;
        }
        System.out.println("[GunCheck] " + (ok ? "PASS " : "FAIL ") + what);
    }

    private static void cmd(ClientGameTestContext context, String command) {
        context.runOnClient(client -> client.getConnection().sendCommand(command));
        context.waitTicks(4);
    }
}
