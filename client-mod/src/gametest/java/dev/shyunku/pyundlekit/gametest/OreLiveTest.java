package dev.shyunku.pyundlekit.gametest;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.inventory.AnvilScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.gui.screens.inventory.SmithingScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.ItemStack;

/**
 * New ores (#34): item and block pictures, worn armor with a trim, mining tiers and drops, the Astrite set
 * speed, smithing upgrade and anvil repair. Runs only when PYUNDLE_ORE_LIVE (host:port) is set; dev user op.
 * Screenshots go to the game's screenshots folder as ore-*.png.
 */
public final class OreLiveTest implements FabricClientGameTest {
    @Override
    public void runTest(ClientGameTestContext context) {
        String address = System.getenv("PYUNDLE_ORE_LIVE");
        if (address == null || address.isBlank()) {
            return;
        }
        context.runOnClient(client -> ConnectScreen.startConnecting(new TitleScreen(), client, ServerAddress.parseString(address),
            new ServerData("pyundle-test", address, ServerData.Type.OTHER), false, null));
        context.waitFor(client -> client.player != null && client.level != null, 20 * 60);
        context.waitTicks(40);
        context.setScreen(() -> null);
        cmd(context, "gamemode creative");
        cmd(context, "clear @s");
        cmd(context, "time set noon");
        cmd(context, "kill @e[type=item,distance=..20]");
        cmd(context, "tp @s ~ ~ ~ 0 0");
        cmd(context, "pyundle ore selftest");

        // 1. every item in the inventory
        cmd(context, "pyundle ore give all");
        context.waitTicks(10);
        context.setScreen(() -> new InventoryScreen(Minecraft.getInstance().player));
        context.waitTicks(20);
        context.takeScreenshot("ore-inventory");
        context.setScreen(() -> null);

        // 2. the four blocks in a row, and a vanilla netherrack + nether gold ore for comparison
        cmd(context, "fill ~-3 ~ ~3 ~3 ~2 ~3 air");
        cmd(context, "setblock ~-2 ~1 ~3 minecraft:petrified_oak_slab[type=double]");
        cmd(context, "setblock ~-1 ~1 ~3 minecraft:mushroom_stem[north=false,east=false,south=false,west=false,up=false,down=false]");
        cmd(context, "setblock ~0 ~1 ~3 minecraft:brown_mushroom_block[north=false,east=false,south=false,west=false,up=false,down=false]");
        cmd(context, "setblock ~1 ~1 ~3 minecraft:red_mushroom_block[north=false,east=false,south=false,west=false,up=false,down=false]");
        cmd(context, "setblock ~-3 ~1 ~3 minecraft:netherrack");
        cmd(context, "setblock ~2 ~1 ~3 minecraft:nether_gold_ore");
        cmd(context, "setblock ~3 ~1 ~3 minecraft:mushroom_stem");
        cmd(context, "clear @s");
        clearChat(context);
        context.waitTicks(30);
        context.takeScreenshot("ore-blocks");

        // 3. worn armor: Astrite set (speed bonus), then Adamantite with a gold trim
        wear(context, "astrite");
        context.waitTicks(10);
        double speed = context.computeOnClient(client -> client.player.getAttributeValue(Attributes.MOVEMENT_SPEED));
        System.out.println("[OreLiveTest] movement speed with the Astrite set: " + speed);
        if (Math.abs(speed - 0.11) > 0.002) {
            throw new AssertionError("Astrite set speed: expected 0.11, got " + speed);
        }
        int armor = context.computeOnClient(client -> client.player.getArmorValue());
        System.out.println("[OreLiveTest] armor with the Astrite set: " + armor);
        // armor 24: two gold icons over the vanilla row (survival shows the row)
        cmd(context, "gamemode survival");
        clearChat(context);
        context.waitTicks(10);
        context.takeScreenshot("ore-hud-armor24");
        cmd(context, "item replace entity @s armor.head with diamond_helmet");
        context.waitTicks(10);
        int armor21 = context.computeOnClient(client -> client.player.getArmorValue());
        System.out.println("[OreLiveTest] armor with a diamond helmet: " + armor21);
        clearChat(context);
        context.waitTicks(5);
        context.takeScreenshot("ore-hud-armor" + armor21);
        cmd(context, "gamemode creative");
        wear(context, "astrite");
        cmd(context, "tp @s ~ ~ ~ 180 10");
        context.runOnClient(client -> client.options.setCameraType(CameraType.THIRD_PERSON_FRONT));
        clearChat(context);
        context.waitTicks(20);
        context.takeScreenshot("ore-worn-astrite");
        wear(context, "adamantite");
        cmd(context, "item modify entity @s armor.chest {\"type\":\"minecraft:set_components\",\"components\":{\"minecraft:trim\":{\"material\":\"minecraft:gold\",\"pattern\":\"minecraft:sentry\"}}}");
        cmd(context, "item modify entity @s armor.legs {\"type\":\"minecraft:set_components\",\"components\":{\"minecraft:trim\":{\"material\":\"minecraft:diamond\",\"pattern\":\"minecraft:coast\"}}}");
        clearChat(context);
        context.waitTicks(20);
        context.takeScreenshot("ore-worn-adamantite-trim");
        double speed2 = context.computeOnClient(client -> client.player.getAttributeValue(Attributes.MOVEMENT_SPEED));
        if (Math.abs(speed2 - 0.1) > 0.002) {
            throw new AssertionError("speed bonus should go away without the Astrite set, got " + speed2);
        }
        context.runOnClient(client -> client.options.setCameraType(CameraType.FIRST_PERSON));
        cmd(context, "tp @s ~ ~ ~ 0 0");
        cmd(context, "clear @s");

        // 4. mining: Adamantite ore needs a netherite pickaxe or better
        cmd(context, "gamemode survival");
        cmd(context, "effect give @s resistance 600 4 true");
        cmd(context, "fill ~-3 ~ ~3 ~3 ~2 ~3 air");
        cmd(context, "setblock ~ ~1 ~2 minecraft:petrified_oak_slab[type=double]");
        cmd(context, "tp @s ~ ~ ~ 0 0");
        BlockPos ore = context.computeOnClient(client -> client.player.blockPosition().offset(0, 1, 2));
        cmd(context, "give @s diamond_pickaxe");
        select(context, "diamond_pickaxe");
        int diamond = mine(context, ore, 200);
        System.out.println("[OreLiveTest] diamond pickaxe on Adamantite ore after 200 ticks: " + (diamond < 0 ? "still there" : "broken at " + diamond));
        if (diamond >= 0) {
            throw new AssertionError("a diamond pickaxe broke Adamantite ore within 200 ticks");
        }
        cmd(context, "clear @s");
        cmd(context, "give @s netherite_pickaxe");
        select(context, "netherite_pickaxe");
        context.waitTicks(10);
        int netherite = mine(context, ore, 400);
        System.out.println("[OreLiveTest] netherite pickaxe on Adamantite ore: " + (netherite < 0 ? "still there" : "broken after " + netherite + " ticks"));
        if (netherite < 120 || netherite > 230) {
            throw new AssertionError("a netherite pickaxe should break Adamantite ore in about 167 ticks, got " + netherite);
        }
        context.waitTicks(20);
        String drop = context.computeOnClient(client -> {
            java.util.List<String> got = new java.util.ArrayList<>();
            client.level.getEntitiesOfClass(ItemEntity.class, client.player.getBoundingBox().inflate(5))
                .forEach(e -> got.add(e.getItem().getHoverName().getString() + " x" + e.getItem().getCount()));
            for (int i = 0; i < 36; i++) {
                ItemStack stack = client.player.getInventory().getItem(i);
                if (!stack.isEmpty() && !stack.getHoverName().getString().contains("곡괭이")) {
                    got.add(stack.getHoverName().getString() + " x" + stack.getCount());
                }
            }
            return got.toString();
        });
        System.out.println("[OreLiveTest] drops: " + drop);
        if (!drop.matches(".*아다만타이트 조각 x[2345][],].*")) {
            throw new AssertionError("expected 2-5 Adamantite fragments, got " + drop);
        }

        // 5. smithing: template + diamond sword + Astrite ingot
        cmd(context, "gamemode creative");
        cmd(context, "clear @s");
        cmd(context, "kill @e[type=item,distance=..20]");
        cmd(context, "pyundle ore give astrite_upgrade_smithing_template 1");
        cmd(context, "give @s diamond_sword[damage=780]");
        cmd(context, "pyundle ore give astrite_ingot 1");
        cmd(context, "setblock ~ ~1 ~2 minecraft:smithing_table");
        context.waitTicks(10);
        use(context);
        context.waitForScreen(SmithingScreen.class);
        quickMoveAll(context, 4, 3);
        context.waitTicks(10);
        String smith = describe(context, 3);
        System.out.println("[OreLiveTest] smithing result: " + smith);
        if (!smith.startsWith("아스트라이트 칼")) {
            throw new AssertionError("smithing should make a Astrite sword, got " + smith);
        }
        context.runOnClient(client -> client.player.closeContainer());
        context.waitTicks(10);

        // 6. anvil: a Astrite sword at 25% durability (405 damage) + 2 Astrite ingots
        cmd(context, "clear @s");
        cmd(context, "pyundle ore give astrite_sword 1");
        context.runOnClient(client -> client.player.getInventory().setSelectedSlot(0));
        context.waitTicks(4);
        cmd(context, "item modify entity @s weapon.mainhand {\"type\":\"minecraft:set_damage\",\"damage\":0.25}");
        cmd(context, "pyundle ore give astrite_ingot 2");
        cmd(context, "setblock ~ ~1 ~2 air");
        cmd(context, "setblock ~ ~ ~1 minecraft:anvil");
        cmd(context, "tp @s ~ ~ ~ 0 45");
        context.waitTicks(10);
        context.takeScreenshot("ore-anvil-before");
        use(context);
        context.waitForScreen(AnvilScreen.class);
        quickMoveAll(context, 3, 2);
        context.waitTicks(10);
        String anvil = describe(context, 2);
        System.out.println("[OreLiveTest] anvil repair result: " + anvil);
        if (!anvil.contains("damage=135/540")) {
            throw new AssertionError("anvil: 405 damage minus 2 ingots x 135 should leave 135, got " + anvil);
        }
        context.takeScreenshot("ore-anvil");
        context.runOnClient(client -> client.player.closeContainer());
        context.waitTicks(10);

        cmd(context, "setblock ~ ~ ~1 air");
        cmd(context, "tp @s ~ ~ ~ 0 0");
        cmd(context, "clear @s");
        cmd(context, "gamemode creative");
        context.runOnClient(Minecraft::disconnectWithProgressScreen);
        context.waitFor(client -> client.level == null, 20 * 20);
        context.setScreen(TitleScreen::new);
    }

    private static void wear(ClientGameTestContext context, String word) {
        cmd(context, "clear @s");
        for (String part : new String[] {"helmet", "chestplate", "leggings", "boots"}) {
            cmd(context, "pyundle ore give " + word + "_" + part + " 1");
        }
        context.waitTicks(5);
        String[] slots = {"armor.head", "armor.chest", "armor.legs", "armor.feet"};
        for (int i = 0; i < 4; i++) {
            cmd(context, "item replace entity @s " + slots[i] + " from entity @s hotbar." + i);
        }
        context.waitTicks(5);
    }

    private static void select(ClientGameTestContext context, String idPart) {
        context.runOnClient(client -> {
            for (int i = 0; i < 9; i++) {
                ItemStack stack = client.player.getInventory().getItem(i);
                var model = stack.get(DataComponents.ITEM_MODEL);
                if (model != null && model.getPath().equals(idPart)) {
                    client.player.getInventory().setSelectedSlot(i);
                    return;
                }
            }
            for (int i = 0; i < 9; i++) {
                if (client.player.getInventory().getItem(i).getItem().toString().endsWith(idPart)
                    && client.player.getInventory().getItem(i).get(DataComponents.CUSTOM_DATA) == null) {
                    client.player.getInventory().setSelectedSlot(i);
                    return;
                }
            }
        });
        context.waitTicks(4);
    }

    /** Holds attack on the block; returns the tick it broke or -1. */
    private static int mine(ClientGameTestContext context, BlockPos pos, int maxTicks) {
        context.getInput().holdKey(options -> options.keyAttack);
        int broke = -1;
        for (int t = 0; t < maxTicks; t++) {
            context.waitTick();
            boolean gone = context.computeOnClient(client -> client.level.getBlockState(pos).isAir());
            if (gone) {
                broke = t;
                break;
            }
        }
        context.getInput().releaseKey(options -> options.keyAttack);
        context.waitTicks(10);
        return broke;
    }

    private static void use(ClientGameTestContext context) {
        context.getInput().pressKey(options -> options.keyUse);
        context.waitTicks(10);
    }

    /** Shift-clicks the first n hotbar slots into the open menu. The player hotbar follows the menu's own slots. */
    private static void quickMoveAll(ClientGameTestContext context, int menuSlots, int n) {
        for (int i = 0; i < n; i++) {
            int hotbar = menuSlots + 27 + i;
            context.runOnClient(client -> client.gameMode.handleContainerInput(client.player.containerMenu.containerId,
                hotbar, 0, ContainerInput.QUICK_MOVE, client.player));
            context.waitTicks(5);
        }
    }

    private static String describe(ClientGameTestContext context, int slot) {
        return context.computeOnClient(client -> {
            ItemStack stack = client.player.containerMenu.getSlot(slot).getItem();
            if (stack.isEmpty()) {
                return "empty";
            }
            return stack.getHoverName().getString() + " damage=" + stack.getDamageValue() + "/" + stack.getMaxDamage();
        });
    }

    private static void clearChat(ClientGameTestContext context) {
        context.runOnClient(client -> client.gui.hud.getChat().clearMessages(false));
    }

    private static void cmd(ClientGameTestContext context, String command) {
        context.runOnClient(client -> client.getConnection().sendCommand(command));
        context.waitTicks(4);
    }
}
