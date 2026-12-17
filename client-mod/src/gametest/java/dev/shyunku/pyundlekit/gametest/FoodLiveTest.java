package dev.shyunku.pyundlekit.gametest;

import dev.shyunku.pyundlekit.client.PotScreen;
import dev.shyunku.pyundlekit.client.ThirstHud;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.ItemStack;

/**
 * New food (#44): item pictures, the cooking pot block on a campfire, the pot screen, cooking, hoppers and
 * eating (hunger, saturation, thirst, effects, 갈증 완화). Runs only when PYUNDLE_FOOD_LIVE (host:port) is set;
 * dev user op. Screenshots go to the game's screenshots folder as food-*.png. Problems are printed as
 * "[FoodLiveTest] FAIL" lines so one run shows all of them.
 */
public final class FoodLiveTest implements FabricClientGameTest {
    private static int fails;

    @Override
    public void runTest(ClientGameTestContext context) {
        String address = System.getenv("PYUNDLE_FOOD_LIVE");
        if (address == null || address.isBlank()) {
            return;
        }
        context.runOnClient(client -> ConnectScreen.startConnecting(new TitleScreen(), client, ServerAddress.parseString(address),
            new ServerData("pyundle-test", address, ServerData.Type.OTHER), false, null));
        context.waitFor(client -> client.player != null && client.level != null, 20 * 60);
        context.waitTicks(40);
        context.setScreen(() -> null);
        String me = context.computeOnClient(client -> client.player.getName().getString());
        context.runOnClient(client -> {
            if (client.player.isDeadOrDying()) {
                client.player.respawn();
            }
        });
        context.waitTicks(40);
        cmd(context, "gamemode creative");
        cmd(context, "clear @s");
        cmd(context, "time set noon");
        cmd(context, "weather clear");
        cmd(context, "effect clear @s");
        cmd(context, "fill 56 -61 20 72 -61 38 minecraft:grass_block");
        cmd(context, "fill 56 -60 20 72 -54 38 air");
        cmd(context, "tp @s 64.5 -60 28.5 0 0");
        cmd(context, "kill @e[type=item,distance=..20]");
        context.waitTicks(20);

        // 0. recipe book: food (netherite scrap underneath) must not make ore recipes look craftable
        cmd(context, "recipe give @s *");
        cmd(context, "pyundle food give all");
        cmd(context, "pyundle food give all");
        context.waitTicks(20);
        recipeBook(context, "food only", false);
        cmd(context, "pyundle ore give astrite_block 1");
        context.waitTicks(10);
        recipeBook(context, "one astrite block", true);
        cmd(context, "clear @s");
        context.waitTicks(5);

        // 1. every food in the inventory
        cmd(context, "pyundle food give all");
        context.waitTicks(10);
        context.setScreen(() -> new InventoryScreen(Minecraft.getInstance().player));
        context.waitTicks(20);
        context.takeScreenshot("food-inventory");
        context.setScreen(() -> null);

        // 2. place pots: one on a campfire (by hand), one on the ground, one on magma
        cmd(context, "clear @s");
        cmd(context, "setblock 64 -60 30 minecraft:campfire");
        cmd(context, "setblock 62 -60 30 minecraft:magma_block");
        cmd(context, "pyundle food give cooking_pot 3");
        context.waitTicks(5);
        context.runOnClient(client -> client.player.getInventory().setSelectedSlot(0));
        context.waitTicks(5);
        useOn(context, 64, -60, 30);
        context.waitTicks(4);
        useOn(context, 64, -59, 30); // the held button repeating onto the new pot
        context.waitTicks(4);
        useOn(context, 64, -59, 30);
        context.waitTicks(10);
        check(!context.computeOnClient(client -> client.gui.screen() instanceof PotScreen), "placing a pot (button held) does not open it");
        context.setScreen(() -> null);
        context.waitTicks(10);
        openAt(context, 64, -59, 30);
        check(true, "a fresh right-click opens it");
        context.setScreen(() -> null);
        context.runOnClient(client -> client.player.closeContainer());
        context.waitTicks(10);
        String state = context.computeOnClient(client -> client.level.getBlockState(new net.minecraft.core.BlockPos(64, -59, 30)).toString());
        System.out.println("[FoodLiveTest] pot on campfire state " + state);
        check(state.contains("type=top"), "pot on a campfire uses the legs model");
        boolean placed = context.computeOnClient(client -> client.level.getBlockState(new net.minecraft.core.BlockPos(64, -59, 30))
            .toString().contains("petrified_oak_slab"));
        check(placed, "placing the pot item on the campfire");
        cmd(context, "setblock 60 -60 30 minecraft:chest");
        context.waitTicks(5);
        useOn(context, 60, -60, 30);
        context.waitTicks(10);
        boolean chestOpened = context.computeOnClient(client -> client.gui.screen() instanceof net.minecraft.client.gui.screens.inventory.ContainerScreen);
        boolean potOnChest = context.computeOnClient(client -> client.level.getBlockState(new net.minecraft.core.BlockPos(60, -59, 30)).toString().contains("petrified"));
        check(chestOpened && !potOnChest, "right-clicking a chest with a pot opens the chest (opened " + chestOpened + ", pot placed " + potOnChest + ")");
        context.runOnClient(client -> client.player.closeContainer());
        context.waitTicks(5);
        cmd(context, "setblock 60 -60 30 air");
        cmd(context, "setblock 66 -60 30 minecraft:petrified_oak_slab[type=bottom]");
        cmd(context, "setblock 62 -59 30 minecraft:petrified_oak_slab[type=bottom]");
        cmd(context, "tp @s 64.5 -59 26.5 0 25");
        cmd(context, "clear @s");
        clearChat(context);
        context.waitTicks(30);
        context.takeScreenshot("food-pots");
        cmd(context, "tp @s 66 -58.5 27.5 30 40");
        context.runOnClient(client -> client.options.setCameraType(CameraType.FIRST_PERSON));
        context.waitTicks(20);
        context.takeScreenshot("food-pots-close");
        cmd(context, "tp @s 64.5 -60 28.5 0 10");
        context.waitTicks(10);

        // 3. the pot screen: beef stew x3 with 3 bowls and a water bucket
        cmd(context, "give @s cooked_beef 3");
        cmd(context, "give @s baked_potato 3");
        cmd(context, "give @s carrot 3");
        cmd(context, "give @s bowl 3");
        cmd(context, "give @s water_bucket");
        context.waitTicks(10);
        openAt(context, 64, -59, 30);
        context.waitTicks(10);
        context.takeScreenshot("food-screen-empty");
        for (int i = 0; i < 5; i++) {
            int hotbar = 27 + 27 + i;
            context.runOnClient(client -> client.gameMode.handleContainerInput(client.player.containerMenu.containerId,
                hotbar, 0, ContainerInput.QUICK_MOVE, client.player));
            context.waitTicks(5);
        }
        context.waitTicks(20 * 5);
        context.takeScreenshot("food-screen-cooking");
        context.waitTicks(20 * 26);
        String result = slot(context, 16);
        System.out.println("[FoodLiveTest] pot result after 31 s: " + result + ", water slot " + slot(context, 20) + ", empties " + slot(context, 24) + ", bowls " + slot(context, 23));
        check(result.startsWith("소고기 스튜 x3"), "three beef stews in the result slot, got " + result);
        check(slot(context, 24).startsWith("Bucket") && slot(context, 20).equals("empty") && slot(context, 23).equals("empty"),
            "empty bucket in the empties slot (not water or bowl slot), got " + slot(context, 24) + " / " + slot(context, 20) + " / " + slot(context, 23));
        context.takeScreenshot("food-screen-done");
        int xpBefore = context.computeOnClient(client -> client.player.totalExperience);
        context.runOnClient(client -> client.gameMode.handleContainerInput(client.player.containerMenu.containerId,
            16, 0, ContainerInput.QUICK_MOVE, client.player));
        context.waitTicks(20);
        context.runOnClient(client -> client.player.closeContainer());
        context.waitTicks(30);
        int xpAfter = context.computeOnClient(client -> client.player.totalExperience);
        System.out.println("[FoodLiveTest] xp from taking 3 stews: " + (xpAfter - xpBefore) + " (creative may not pick up)");

        // 3b. baking: raw beef turns into steak, one at a time, 4 s each
        cmd(context, "clear @s");
        cmd(context, "give @s beef 3");
        context.waitTicks(10);
        openAt(context, 64, -59, 30);
        context.runOnClient(client -> client.gameMode.handleContainerInput(client.player.containerMenu.containerId,
            54, 0, ContainerInput.QUICK_MOVE, client.player));
        context.waitTicks(20 * 5);
        String half = slot(context, 16);
        System.out.println("[FoodLiveTest] baking after 5 s: result " + half + ", left " + slot(context, 1));
        check(half.endsWith("x1"), "one steak after 4 s, got " + half);
        context.waitTicks(20 * 8);
        String baked = slot(context, 16);
        System.out.println("[FoodLiveTest] baking after 13 s: " + baked + ", left " + slot(context, 1));
        check(baked.endsWith("x3") && slot(context, 1).equals("empty"), "three steaks after 12 s, got " + baked);
        context.takeScreenshot("food-screen-bake");
        context.runOnClient(client -> client.gameMode.handleContainerInput(client.player.containerMenu.containerId,
            16, 0, ContainerInput.QUICK_MOVE, client.player));
        context.waitTicks(10);
        context.runOnClient(client -> client.player.closeContainer());
        context.waitTicks(10);

        // 4. eating: hunger, saturation, thirst, effects
        cmd(context, "difficulty easy");
        cmd(context, "tp @s 64.5 -60 26.5 0 -90"); // look at the sky so right-click eats instead of opening a pot
        cmd(context, "gamemode survival");
        cmd(context, "effect give @s resistance 600 4 true");
        cmd(context, "clear @s");
        cmd(context, "pyundle food give beef_stew 1");
        cmd(context, "pyundle food give chicken_soup 1");
        cmd(context, "pyundle food give iced_water 1");
        cmd(context, "pyundle food give jerky 2");
        starve(context);
        cmd(context, "pyundle thirst " + me + " 5");
        cmd(context, "pyundle relief " + me + " 0");
        context.waitTicks(20);
        int food0 = context.computeOnClient(client -> client.player.getFoodData().getFoodLevel());
        float sat0 = context.computeOnClient(client -> client.player.getFoodData().getSaturationLevel());
        int t0 = context.computeOnClient(client -> ThirstHud.current());
        eat(context, 0, 1.6);
        int food1 = context.computeOnClient(client -> client.player.getFoodData().getFoodLevel());
        float sat1 = context.computeOnClient(client -> client.player.getFoodData().getSaturationLevel());
        int t1 = context.computeOnClient(client -> ThirstHud.current());
        String bowl = context.computeOnClient(client -> client.player.getInventory().getItem(0).getItem().toString());
        System.out.println("[FoodLiveTest] beef stew: hunger " + food0 + "->" + food1 + ", saturation " + sat0 + "->" + sat1
            + ", thirst " + t0 + "->" + t1 + ", hand after " + bowl);
        check(food1 - food0 == 10, "beef stew hunger +10");
        check(t1 - t0 == 3, "beef stew thirst +3");
        check(bowl.contains("bowl"), "bowl back after eating");

        eat(context, 1, 1.6);
        boolean regen = context.computeOnClient(client -> client.player.hasEffect(MobEffects.REGENERATION));
        check(regen, "chicken soup gives regeneration");

        cmd(context, "pyundle thirst " + me + " 5");
        context.waitTicks(10);
        int t2 = context.computeOnClient(client -> ThirstHud.current());
        eat(context, 2, 1.6);
        int t3 = context.computeOnClient(client -> ThirstHud.current());
        int relief = context.computeOnClient(client -> ThirstHud.reliefTicks()) / 20;
        boolean fireRes = context.computeOnClient(client -> client.player.hasEffect(MobEffects.FIRE_RESISTANCE));
        String bottle = context.computeOnClient(client -> client.player.getInventory().getItem(2).getItem().toString());
        System.out.println("[FoodLiveTest] iced water: thirst " + t2 + "->" + t3 + ", relief " + relief + " s, fire resistance " + fireRes + ", hand after " + bottle);
        check(t3 - t2 == 10, "iced water thirst +10");
        check(relief >= 170, "iced water 갈증 완화 about 180 s");
        check(fireRes, "iced water fire resistance");
        check(bottle.contains("glass_bottle"), "glass bottle back after iced water");

        long before = System.nanoTime();
        eat(context, 3, 0.8);
        System.out.println("[FoodLiveTest] jerky eaten, count left " + context.computeOnClient(client -> client.player.getInventory().getItem(3).getCount())
            + " (" + (System.nanoTime() - before) / 1_000_000 + " ms incl. waits)");
        cmd(context, "difficulty peaceful");
        cmd(context, "gamemode creative");
        cmd(context, "effect clear @s");

        // 5. hoppers: ingredients from above, bowls and water from the side, results out below
        cmd(context, "clear @s");
        cmd(context, "fill 56 -60 20 72 -54 38 air");
        cmd(context, "tp @s 64.5 -60 28.5 0 10");
        cmd(context, "setblock 64 -60 31 minecraft:campfire");
        cmd(context, "setblock 64 -59 31 minecraft:petrified_oak_slab[type=bottom]");
        cmd(context, "setblock 64 -58 31 minecraft:hopper[facing=down]{Items:[{Slot:0b,id:\"minecraft:baked_potato\",count:2},{Slot:1b,id:\"minecraft:carrot\",count:2},{Slot:2b,id:\"minecraft:beetroot\",count:2}]}");
        cmd(context, "setblock 65 -59 31 minecraft:hopper[facing=west]{Items:[{Slot:0b,id:\"minecraft:bowl\",count:2},{Slot:1b,id:\"minecraft:water_bucket\",count:1}]}");
        context.waitTicks(20);
        openAt(context, 64, -59, 31); // registers the pot (opens its screen)
        context.waitTicks(20 * 4);
        String ing = slot(context, 1) + " / " + slot(context, 2) + " / " + slot(context, 3) + " | bowls " + slot(context, 23) + " | water " + slot(context, 20) + " | empties " + slot(context, 24);
        System.out.println("[FoodLiveTest] after hoppers: " + ing);
        check(!slot(context, 23).equals("empty"), "side hopper put bowls in");
        context.waitTicks(20 * 12);
        String veg = slot(context, 16);
        System.out.println("[FoodLiveTest] vegetable stew from hoppers: " + veg);
        check(veg.startsWith("채소 스튜"), "vegetable stew cooked from hopper input, got " + veg);
        context.takeScreenshot("food-screen-hopper");
        context.runOnClient(client -> client.player.closeContainer());

        cmd(context, "fill 56 -60 20 72 -54 38 air");
        cmd(context, "kill @e[type=item,distance=..20]");
        cmd(context, "clear @s");
        System.out.println("[FoodLiveTest] done, fails " + fails);
        context.runOnClient(Minecraft::disconnectWithProgressScreen);
        context.waitFor(client -> client.level == null, 20 * 20);
        context.setScreen(TitleScreen::new);
    }

    /** Checks the ore ingot and block recipes the way the recipe book does; blockToIngot = astrite block in hand. */
    private static void recipeBook(ClientGameTestContext context, String what, boolean blockToIngot) {
        String out = context.computeOnClient(client -> {
            net.minecraft.world.entity.player.StackedItemContents contents = new net.minecraft.world.entity.player.StackedItemContents();
            client.player.getInventory().fillStackedContents(contents);
            StringBuilder b = new StringBuilder();
            for (var collection : client.player.getRecipeBook().getCollections()) {
                for (var entry : collection.getRecipes()) {
                    var results = entry.resultItems(net.minecraft.world.item.crafting.display.SlotDisplayContext.fromLevel(client.level));
                    if (results.isEmpty()) {
                        continue;
                    }
                    var model = results.get(0).get(DataComponents.ITEM_MODEL);
                    if (model == null || !model.getNamespace().equals("pyundlekit") || !model.getPath().matches("(astrite|adamantite)_(ingot|block)")) {
                        continue;
                    }
                    b.append(model.getPath()).append(results.get(0).getCount() > 1 ? "x" + results.get(0).getCount() : "")
                        .append('=').append(entry.canCraft(contents)).append(' ');
                }
            }
            return b.toString();
        });
        System.out.println("[FoodLiveTest] recipe book (" + what + "): " + out);
        boolean wrong = false;
        for (String part : out.trim().split(" ")) {
            boolean can = part.endsWith("=true");
            boolean expect = blockToIngot && part.startsWith("astrite_ingotx9");
            wrong |= can != expect;
        }
        check(!out.isBlank() && !wrong, "recipe book shows ore recipes craftable only when they are (" + what + ")");
    }

    private static void check(boolean ok, String what) {
        if (!ok) {
            fails++;
        }
        System.out.println("[FoodLiveTest] " + (ok ? "OK " : "FAIL ") + what);
    }

    /** Hunger down to about 6 with a strong hunger effect, then clear it. */
    private static void starve(ClientGameTestContext context) {
        cmd(context, "effect give @s hunger 30 200 true");
        context.waitFor(client -> client.player.getFoodData().getFoodLevel() <= 6, 20 * 30);
        cmd(context, "effect clear @s hunger");
        cmd(context, "effect give @s resistance 600 4 true");
        context.waitTicks(10);
    }

    private static void eat(ClientGameTestContext context, int hotbar, double seconds) {
        context.runOnClient(client -> client.player.getInventory().setSelectedSlot(hotbar));
        context.waitTicks(4);
        context.getInput().holdKey(options -> options.keyUse);
        context.waitTicks((int) Math.ceil(seconds * 20) + 8);
        context.getInput().releaseKey(options -> options.keyUse);
        context.waitTicks(20);
    }

    private static String slot(ClientGameTestContext context, int slot) {
        return context.computeOnClient(client -> {
            ItemStack stack = client.player.containerMenu.getSlot(slot).getItem();
            if (stack.isEmpty()) {
                return "empty";
            }
            return stack.getHoverName().getString() + " x" + stack.getCount();
        });
    }

    /** Right-clicks the top of a block with the held item. */
    private static void useOn(ClientGameTestContext context, int x, int y, int z) {
        context.runOnClient(client -> {
            net.minecraft.core.BlockPos pos = new net.minecraft.core.BlockPos(x, y, z);
            client.gameMode.useItemOn(client.player, net.minecraft.world.InteractionHand.MAIN_HAND,
                new net.minecraft.world.phys.BlockHitResult(net.minecraft.world.phys.Vec3.atCenterOf(pos).add(0, 0.4, 0), net.minecraft.core.Direction.UP, pos, false));
        });
    }

    /** Right-clicks a pot and waits for its screen. */
    private static void openAt(ClientGameTestContext context, int x, int y, int z) {
        useOn(context, x, y, z);
        context.waitFor(client -> client.gui.screen() instanceof PotScreen, 100);
    }

    private static void use(ClientGameTestContext context) {
        context.getInput().pressKey(options -> options.keyUse);
        context.waitTicks(10);
    }

    private static void clearChat(ClientGameTestContext context) {
        context.runOnClient(client -> client.gui.hud.getChat().clearMessages(false));
    }

    private static void cmd(ClientGameTestContext context, String command) {
        context.runOnClient(client -> client.getConnection().sendCommand(command));
        context.waitTicks(4);
    }

    static boolean unused() {
        return DataComponents.ITEM_MODEL != null;
    }
}
