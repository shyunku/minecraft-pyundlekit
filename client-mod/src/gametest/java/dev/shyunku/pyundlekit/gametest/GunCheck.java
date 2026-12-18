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
 * #35 pistol, server side and input: reload with R, left click fires (tap and hold), hits pass villagers,
 * stop at armor stands, no mining with the pistol, aiming is item use, empty magazine reloads by itself.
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
        context.waitTicks(30);
        check("R reloads 8 (" + loaded(context) + "), 12 bullets left (" + bullets(context) + ")", loaded(context) == 8 && bullets(context) == 12);

        // tap fires one shot at a cow 5 blocks ahead: 10 -> 5 health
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
        check("one tap: cow took 5 (health " + cow + "), magazine 7 (" + loaded(context) + ")", Math.abs(cow - 5) < 0.01 && loaded(context) == 7);
        check("one shot used one durability (" + damage(context) + ")", damage(context) == 1);
        context.waitTicks(20);
        tap(context);
        context.waitTicks(20);
        check("second tap kills the cow", health(context, 110.5, 115.5) <= 0);

        // a villager in front of a cow: the shot passes the villager and hits the cow
        cmd(context, "kill @e[type=item]");
        cmd(context, "summon villager 110.5 -60 113.5 {NoAI:1b}");
        cmd(context, "summon cow 110.5 -60 117.5 {NoAI:1b}");
        context.waitTicks(10);
        cmd(context, "tp @s 110.5 -60 110.5 facing 110.5 -60.92 117.5");
        context.waitTicks(15);
        tap(context);
        context.waitTicks(10);
        check("villager untouched (" + health(context, 110.5, 113.5) + "), cow behind it hit (" + health(context, 110.5, 117.5) + ")",
            health(context, 110.5, 113.5) >= 20 && Math.abs(health(context, 110.5, 117.5) - 5) < 0.01);
        cmd(context, "kill @e[type=villager]");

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
        context.waitTicks(30);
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
        context.waitTicks(40);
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
        context.waitTicks(40);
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
        context.waitTicks(20);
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
        finish(context);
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
