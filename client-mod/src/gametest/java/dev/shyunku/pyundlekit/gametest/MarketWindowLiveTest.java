package dev.shyunku.pyundlekit.gametest;

import com.google.gson.JsonObject;
import com.mojang.blaze3d.platform.InputConstants;
import dev.shyunku.pyundlekit.client.MarketPostScreen;
import dev.shyunku.pyundlekit.client.MenuData;
import dev.shyunku.pyundlekit.client.PyundleKitClient;
import dev.shyunku.pyundlekit.client.PyundleMenuScreen;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.TreeMap;
import java.util.function.Predicate;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.ContainerScreen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.MouseButtonInfo;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/**
 * The market offer window (#62) against the local test server. "chest": the same random clicks, drags and keys
 * on a real chest and on the window must leave the same items in every slot after each step. "use": posting,
 * changing, cancelling, and getting the items back however the window closes. "kinds": potions, arrows and books
 * by kind, and worn gear (#75). Runs only with PYUNDLE_MARKET_LIVE (host:port); PYUNDLE_MARKET_PART picks one part; "stop" stops the server with items in the window. The test account must be an operator.
 */
public final class MarketWindowLiveTest implements FabricClientGameTest {
    /** Elite and boss items (#36), added to the list of the mock later: item -> the one right before it. */
    private static final java.util.Map<String, String> BOSS_ITEMS = java.util.Map.ofEntries(
        java.util.Map.entry("pyundlekit:rotten_heart", "minecraft:rotten_flesh"), java.util.Map.entry("pyundlekit:unstable_gunpowder", "minecraft:gunpowder"),
        java.util.Map.entry("pyundlekit:marksman_feather", "minecraft:feather"), java.util.Map.entry("pyundlekit:tough_web", "minecraft:string"),
        java.util.Map.entry("pyundlekit:deep_scale", "minecraft:prismarine_shard"), java.util.Map.entry("pyundlekit:glowing_rod", "minecraft:blaze_rod"),
        java.util.Map.entry("pyundlekit:dragon_scale", "minecraft:phantom_membrane"), java.util.Map.entry("pyundlekit:gravekeeper_seal", "minecraft:nether_star"),
        java.util.Map.entry("pyundlekit:ember_lord_seal", "pyundlekit:gravekeeper_seal"), java.util.Map.entry("pyundlekit:void_hunter_seal", "pyundlekit:ember_lord_seal"),
        java.util.Map.entry("pyundlekit:gravekeeper_lantern", "minecraft:soul_lantern"), java.util.Map.entry("pyundlekit:ember_furnace", "minecraft:furnace"),
        java.util.Map.entry("pyundlekit:void_pearl", "minecraft:ender_pearl"), java.util.Map.entry("pyundlekit:gravekeeper_trophy", "minecraft:dragon_head"),
        java.util.Map.entry("pyundlekit:ember_lord_trophy", "pyundlekit:gravekeeper_trophy"), java.util.Map.entry("pyundlekit:void_hunter_trophy", "pyundlekit:ember_lord_trophy"));

    private static final int LEFT = InputConstants.MOUSE_BUTTON_LEFT;
    private static final int RIGHT = InputConstants.MOUSE_BUTTON_RIGHT;
    private static final int SHIFT = 1;
    private static final BlockPos CHEST = new BlockPos(41, -60, 42);

    private ClientGameTestContext context;
    private String address;

    @Override
    public void runTest(ClientGameTestContext context) {
        address = System.getenv("PYUNDLE_MARKET_LIVE");
        if (address == null || address.isBlank()) {
            return;
        }
        this.context = context;
        String part = System.getenv().getOrDefault("PYUNDLE_MARKET_PART", "");
        context.runOnClient(client -> {
            client.options.languageCode = "ko_kr";
            client.getLanguageManager().setSelected("ko_kr");
            client.reloadResourcePacks();
        });
        context.waitFor(client -> client.gui.overlay() == null && net.minecraft.network.chat.Component.translatable("item.minecraft.diamond").getString().equals("다이아몬드"), 20 * 60);
        context.getInput().resizeWindow(1280, 720);
        context.runOnClient(client -> {
            client.options.getSoundSourceOptionInstance(net.minecraft.sounds.SoundSource.MASTER).set(0.0);
            client.options.guiScale().set(2);
            client.resizeGui();
        });
        join();
        command("gamemode survival @s");
        command("effect give @s minecraft:resistance 600 4 true");
        command("tp @s 40.5 -60 40.5 0 0");
        AssertionError failed = null;
        for (String name : List.of("chest", "use", "rules", "kinds", "bot", "stop")) {
            if (part.isEmpty() ? name.equals("bot") || name.equals("stop") : !part.equals(name)) {
                continue;
            }
            long start = System.currentTimeMillis();
            try {
                if (name.equals("chest")) {
                    chest(Long.parseLong(System.getenv().getOrDefault("PYUNDLE_MARKET_SEED", "62")));
                } else if (name.equals("use")) {
                    use();
                } else if (name.equals("rules")) {
                    rules();
                } else if (name.equals("kinds")) {
                    kinds();
                } else if (name.equals("bot")) {
                    bot();
                } else {
                    stop();
                    return;
                }
            } catch (AssertionError error) {
                System.out.println("[MarketWindowLiveTest] FAILED " + name + ": " + error.getMessage());
                context.takeScreenshot("market-failed-" + name);
                context.runOnClient(client -> client.player.closeContainer());
                failed = error;
            }
            System.out.println("[MarketWindowLiveTest] " + name + " took " + (System.currentTimeMillis() - start) + " ms");
        }
        leave();
        context.setScreen(TitleScreen::new);
        if (failed != null) {
            throw failed;
        }
    }

    // ---------------------------------------------------------------- the same steps on a chest and on the window

    /** kind: click, double, drag, hotbar, offhand, drop, outside. slots: 0-8 the 3×3, 9-44 the inventory. */
    private record Step(String kind, int button, boolean mod, int... slots) {
        @Override
        public String toString() {
            return kind + " b" + button + (mod ? "+" : "") + " " + java.util.Arrays.toString(slots);
        }
    }

    private void chest(long seed) {
        command("setblock 41 -60 42 minecraft:air");
        command("setblock 41 -60 42 minecraft:chest");
        for (int slot = 9; slot < 27; slot++) {
            // only the first nine slots are free, like the window's 3×3
            command("item replace block 41 -60 42 container." + slot + " with minecraft:barrier 64");
        }
        fill();
        context.runOnClient(client -> client.gameMode.useItemOn(client.player, InteractionHand.MAIN_HAND,
            new BlockHitResult(Vec3.atCenterOf(CHEST), Direction.UP, CHEST, false)));
        waitScreen(screen -> screen instanceof ContainerScreen, "the chest opens");
        Random random = new Random(seed);
        List<Step> steps = new ArrayList<>();
        List<List<String>> chest = new ArrayList<>();
        // a start that covers each way of moving items once
        steps.addAll(List.of(new Step("click", LEFT, true, 9), new Step("click", RIGHT, true, 10), new Step("click", RIGHT, false, 11),
            new Step("drag", LEFT, false, 3, 4, 5), new Step("click", LEFT, false, 9), new Step("click", LEFT, false, 12),
            new Step("drag", RIGHT, false, 6, 7, 8, 3), new Step("double", LEFT, false, 13), new Step("click", LEFT, false, 13)));
        for (Step step : steps) {
            chest.add(run(step));
        }
        while (steps.size() < 110) {
            Step step = random(random, chest.getLast());
            steps.add(step);
            chest.add(run(step));
        }
        List<String> chestEnd = settled();
        context.runOnClient(client -> client.player.closeContainer());
        context.waitTicks(5);

        fill();
        openWindow(0);
        int moved = 0;
        for (int i = 0; i < steps.size(); i++) {
            List<String> now = run(steps.get(i));
            if (!now.equals(chest.get(i))) {
                throw new AssertionError("step " + i + " " + steps.get(i) + "\n chest  " + chest.get(i) + "\n window " + now);
            }
            moved += i > 0 && !now.equals(chest.get(i - 1)) ? 1 : 0;
        }
        check(settled().equals(chestEnd), "the same after " + steps.size() + " steps, " + moved + " of which changed something");
        TreeMap<String, Integer> kinds = new TreeMap<>();
        steps.forEach(step -> kinds.merge(step.kind() + (step.button() == RIGHT ? " right" : "") + (step.mod() ? " mod" : ""), 1, Integer::sum));
        System.out.println("[MarketWindowLiveTest] steps " + kinds);
        context.runOnClient(client -> client.player.closeContainer());
        context.waitTicks(5);
        command("setblock 41 -60 42 minecraft:air");
        command("kill @e[type=minecraft:item,distance=..9]");
    }

    private Step random(Random random, List<String> state) {
        boolean held = !state.getLast().equals("-");
        List<Integer> full = new ArrayList<>();
        for (int i = 0; i < 45; i++) {
            if (!state.get(i).equals("-")) {
                full.add(i);
            }
        }
        // mostly a slot with something in it, half of the time in the 3×3
        int slot = random.nextInt(3) > 0 && !full.isEmpty() ? full.get(random.nextInt(full.size())) : random.nextBoolean() ? random.nextInt(9) : random.nextInt(45);
        int button = random.nextInt(5) < 3 ? LEFT : RIGHT;
        int roll = random.nextInt(100);
        if (held && roll < 45) {
            int[] slots = random.ints(0, 45).distinct().limit(2 + random.nextInt(5)).map(i -> i < 22 ? i % 9 : i).distinct().toArray();
            return new Step("drag", button, false, slots);
        }
        if (roll < 55) {
            return new Step("click", button, false, slot);
        }
        if (roll < 72) {
            return new Step("click", button, true, slot);
        }
        if (roll < 82) {
            return new Step("double", LEFT, random.nextBoolean(), slot);
        }
        if (roll < 92) {
            return new Step("hotbar", random.nextInt(9), false, slot);
        }
        if (roll < 94) {
            return new Step("offhand", 0, false, slot);
        }
        return roll < 98 ? new Step("drop", 0, random.nextInt(3) == 0, slot) : new Step("outside", button, false);
    }

    /** Does the step with the mouse over the right slot; returns every slot and the cursor afterwards. */
    private List<String> run(Step step) {
        int mods = step.mod() ? SHIFT : 0;
        switch (step.kind()) {
            case "click" -> {
                over(step.slots()[0]);
                mouse(step.button(), mods, false, place(step.slots()[0]));
            }
            case "double" -> {
                int[] at = place(step.slots()[0]);
                over(step.slots()[0]);
                mouse(step.button(), mods, false, at);
                mouse(step.button(), mods, true, at);
            }
            case "drag" -> {
                int[][] path = java.util.Arrays.stream(step.slots()).mapToObj(this::place).toArray(int[][]::new);
                over(step.slots()[0]);
                mouse(step.button(), mods, false, path);
            }
            case "hotbar" -> {
                over(step.slots()[0]);
                context.getInput().pressKey(options -> options.keyHotbarSlots[step.button()]);
            }
            case "offhand" -> {
                over(step.slots()[0]);
                context.getInput().pressKey(options -> options.keySwapOffhand);
            }
            case "drop" -> {
                over(step.slots()[0]);
                if (step.mod()) {
                    context.getInput().holdControl();
                }
                context.getInput().pressKey(options -> options.keyDrop);
                if (step.mod()) {
                    context.getInput().releaseControl();
                }
            }
            default -> mouse(step.button(), mods, false, new int[] {4, 4});
        }
        context.waitTicks(2);
        if (step.kind().equals("drop") || step.kind().equals("outside")) {
            // or the player picks it up again
            command("kill @e[type=minecraft:item,distance=..9]");
        }
        return state();
    }

    /** The items after the server had time to correct the client. */
    private List<String> settled() {
        context.waitTicks(10);
        return state();
    }

    private List<String> state() {
        return context.computeOnClient(client -> {
            var menu = ((AbstractContainerScreen<?>) client.gui.screen()).getMenu();
            int skip = menu.slots.size() - 45;
            List<String> items = new ArrayList<>();
            for (int i = 0; i < 45; i++) {
                items.add(name(menu.getSlot(i < 9 ? i : i + skip).getItem()));
            }
            items.add(name(client.player.getOffhandItem()));
            items.add(name(menu.getCarried()));
            return items;
        });
    }

    private static String name(ItemStack stack) {
        return stack.isEmpty() ? "-" : BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath() + "x" + stack.getCount() + "#"
            + Integer.toHexString(ItemStack.hashItemAndComponents(stack) & 0xFFF);
    }

    /** The same inventory every time. */
    private void fill() {
        command("clear @s");
        String[] items = {"dirt 40", "dirt 64", "dirt 10", "diamond 12", "diamond 5", "stick 64", "ender_pearl 16", "ender_pearl 9", "iron_sword 1",
            "diamond_sword[enchantments={sharpness:3}] 1", "bundle[bundle_contents=[{id:\"minecraft:apple\",count:2}]] 1", "apple 3", "stick 20",
            "netherite_scrap[custom_data={PublicBukkitValues:{\"pyundlekit:item\":\"adamantite_fragment\"}},item_model=\"pyundlekit:adamantite_fragment\"] 14",
            "netherite_scrap 7", "potion 1"};
        int[] slots = {0, 1, 2, 3, 8, 9, 10, 11, 14, 17, 18, 20, 22, 25, 30, 35};
        for (int i = 0; i < items.length; i++) {
            give(slots[i], items[i]);
        }
        context.waitTicks(5);
    }

    private void give(int slot, String item) {
        command("item replace entity @s " + (slot < 9 ? "hotbar." + slot : "inventory." + (slot - 9)) + " with minecraft:" + item);
    }

    // ---------------------------------------------------------------- using it

    private void use() {
        // offers a failed run left behind; their items come back first
        for (MenuData.Offer offer : mine()) {
            if ("open".equals(offer.status())) {
                market("delete", offer.id());
            }
        }
        context.waitTicks(5);
        command("clear @s");
        String[] start = ("diamond_sword 1,diamond_pickaxe 1,torch 43,bread 16,oak_log 64,cobblestone 64,water_bucket 1,,,iron_ingot 20,coal 37,diamond 12,"
            + "emerald 8,redstone 64,lapis_lazuli 26,wheat 48,carrot 31,leather 9,oak_log 32,cobblestone 64,cobblestone 51,sand 64,glass 24,string 17,"
            + "gunpowder 11,bone 28,,ender_pearl 5,book 12,paper 30,arrow 64").split(",");
        for (int i = 0; i < start.length; i++) {
            if (!start[i].isEmpty()) {
                give(i, start[i]);
            }
        }
        command("pyundle ore give adamantite_fragment 14");
        context.waitTicks(10);
        String all = total();

        // the list
        openWindow(0);
        List<String> list = list();
        Path file = Path.of(System.getenv().getOrDefault("PYUNDLE_MARKET_LIST", ""));
        if (Files.isRegularFile(file)) {
            try {
                List<String> agreed = Files.readAllLines(file);
                for (int i = 0; i < Math.min(agreed.size(), list.size()); i++) {
                    if (!agreed.get(i).equals(list.get(i))) {
                        System.out.println("[MarketWindowLiveTest] list differs at " + i + ": mock " + agreed.get(i) + " / game " + list.get(i));
                    }
                }
                List<String> without = ids(list).stream().filter(id -> !BOSS_ITEMS.containsKey(id)).toList();
                check(ids(agreed).equals(without), "the list has the " + agreed.size() + " items of the mock, in its order");
            } catch (java.io.IOException exception) {
                throw new AssertionError(exception);
            }
        }
        BOSS_ITEMS.forEach((id, before) -> check(ids(list).indexOf(id) == ids(list).indexOf(before) + 1 && ids(list).contains(before), id + " follows " + before));
        int sword = ids(list).indexOf("minecraft:netherite_sword");
        check(ids(list).subList(sword + 1, sword + 3).equals(List.of("pyundlekit:astrite_sword", "pyundlekit:adamantite_sword")), "our swords follow the netherite one");

        // wanted items
        clickAt("list", 0, LEFT, 0);
        check(wants().equals(List.of(list.getFirst().split(" ")[0] + " 1")), "a click adds one");
        clickAt("list", 0, LEFT, 0);
        clickAt("list", 1, LEFT, SHIFT);
        check(wants().get(0).endsWith(" 2") && wants().get(1).endsWith(" 64"), "a second click adds one more, Shift gives 64");
        clickAt("plus", 0, LEFT, 0);
        check(wants().get(1).endsWith(" 1"), "64 + 1 is 1");
        clickAt("minus", 0, LEFT, 0);
        check(wants().get(1).endsWith(" 64"), "1 - 1 is 64");
        clickAt("want", 0, LEFT, 0);
        over(9);
        String before = state().toString();
        context.getInput().pressKey(InputConstants.KEY_5);
        context.getInput().pressKey(InputConstants.KEY_8);
        context.waitTicks(2);
        check(wants().get(0).endsWith(" 58"), "typed 58, got " + wants().get(0));
        check(state().toString().equals(before), "digits typed into the number do not move items");
        context.getInput().pressKey(InputConstants.KEY_NUMPAD9);
        check(wants().get(0).endsWith(" 64"), "never above 64");
        context.getInput().pressKey(InputConstants.KEY_BACKSPACE);
        check(wants().get(0).endsWith(" 6"), "backspace");
        clickAt("want", 1, RIGHT, 0);
        check(wants().size() == 1, "a right click removes it");
        for (int i = 1; i < 12; i++) {
            clickAt("list", i, LEFT, 0);
        }
        check(wants().size() == 9, "nine kinds at most");
        for (int i = 0; i < 9; i++) {
            clickAt("want", 0, RIGHT, 0);
        }
        check(wants().isEmpty(), "all removed");

        // search
        clickAt("search", 0, LEFT, 0);
        type("칼");
        List<String> swords = list();
        check(swords.stream().anyMatch(s -> s.startsWith("minecraft:diamond_sword ")) && swords.stream().anyMatch(s -> s.startsWith("pyundlekit:astrite_sword "))
            && swords.stream().noneMatch(s -> s.contains("검은")), "칼 finds both kinds of swords: " + swords.size());
        context.takeScreenshot("market-search");
        context.getInput().pressKey(InputConstants.KEY_E);
        type("zzz");
        check(list().isEmpty(), "nothing found");
        check(context.computeOnClient(client -> client.gui.screen() instanceof MarketPostScreen), "typing e in the search keeps the window open");
        context.takeScreenshot("market-search-none");
        for (int i = 0; i < 6; i++) {
            context.getInput().pressKey(InputConstants.KEY_BACKSPACE);
        }
        context.waitTicks(2);
        check(list().size() == list.size(), "the whole list again");
        clickAt("bar", 178, LEFT, 0);
        clickAt("bar", 1, LEFT, 0);

        // the picture of the mock, then post it
        clickAt("slot", slotOf("minecraft:diamond"), LEFT, SHIFT);
        clickAt("slot", 9 + 9, LEFT, SHIFT);
        want(list, "pyundlekit:adamantite_fragment", 0);
        context.getInput().pressKey(InputConstants.KEY_5);
        want(list, "minecraft:iron_ingot", SHIFT);
        scrollTo(list, "minecraft:netherite_sword");
        context.getInput().setCursorPos(2, 2);
        shot("market-window");
        int[] at = context.computeOnClient(client -> screen(client).testPlace("post", 0));
        context.getInput().setCursorPos(at[0] * 2, at[1] * 2);
        shot("market-window-post-tip");
        String given = context.computeOnClient(client -> name(client.player.containerMenu.getSlot(0).getItem()) + " " + name(client.player.containerMenu.getSlot(1).getItem()));
        clickAt("post", 0, LEFT, 0);
        waitScreen(screen -> screen instanceof PyundleMenuScreen, "the menu opens after posting");
        MenuData.Offer offer = mine().getFirst();
        check(offer.give().size() == 2 && offer.want().stream().map(w -> w.id() + " " + w.n()).toList()
            .equals(List.of("pyundlekit:adamantite_fragment 5", "minecraft:iron_ingot 64")), "posted " + given + " for " + offer.want());
        check(offer.want().getFirst().name().equals("아다만타이트 조각"), "our item has its name: " + offer.want().getFirst().name());
        shot("market-mine");

        // change it: marks, no way to move the copies, keeping and adding
        openWindow(offer.id());
        check(wants().equals(List.of("pyundlekit:adamantite_fragment 5", "minecraft:iron_ingot 64")), "the wanted items are filled in");
        String kept = state().subList(0, 2).toString();
        for (ContainerInput input : List.of(ContainerInput.PICKUP, ContainerInput.QUICK_MOVE, ContainerInput.SWAP, ContainerInput.THROW, ContainerInput.PICKUP_ALL)) {
            context.runOnClient(client -> client.gameMode.handleContainerInput(client.player.containerMenu.containerId, 0, 0, input, client.player));
            context.waitTicks(6);
            check(state().subList(0, 2).toString().equals(kept) && state().getLast().equals("-"), "a copy cannot be moved by " + input);
        }
        clickAt("slot", 0, LEFT, 0);
        clickAt("slot", slotOf("minecraft:emerald"), LEFT, SHIFT);
        over(0);
        shot("market-edit");
        hover("want", 0);
        shot("market-want-tip");
        hover("list", 20);
        shot("market-list-tip");
        context.getInput().setCursorPos(2, 2);
        String diamonds = total("minecraft:diamond");
        clickAt("post", 0, LEFT, 0);
        waitScreen(screen -> screen instanceof PyundleMenuScreen, "the menu opens after changing");
        offer = mine().getFirst();
        check(offer.give().stream().map(MenuData.ItemView::id).toList().equals(List.of("minecraft:oak_log", "minecraft:emerald")), "changed to " + offer.give());
        check(diamonds.equals("0") && total("minecraft:diamond").equals("12"), "the diamonds came back");

        // cancelling a change leaves the offer
        openWindow(offer.id());
        clickAt("slot", 0, LEFT, 0);
        clickAt("slot", slotOf("minecraft:redstone"), LEFT, SHIFT);
        clickAt("cancel", 0, LEFT, 0);
        waitScreen(screen -> screen instanceof PyundleMenuScreen, "the menu opens after cancelling");
        check(mine().getFirst().give().size() == 2 && total("minecraft:redstone").equals("64"), "nothing changed");

        // the database refuses: the items stay in the window
        openWindow(0);
        clickAt("slot", slotOf("minecraft:redstone"), LEFT, SHIFT);
        want(list, "minecraft:apple", 0);
        Process lock = lock();
        clickAt("post", 0, LEFT, 0);
        try {
            lock.waitFor();
        } catch (InterruptedException exception) {
            throw new AssertionError(exception);
        }
        context.waitTicks(20);
        boolean open = context.computeOnClient(client -> client.gui.screen() instanceof MarketPostScreen);
        check(open && state().getFirst().startsWith("redstonex64"), "a failed save leaves the items in the window (open " + open + ")");
        clickAt("post", 0, LEFT, 0);
        waitScreen(screen -> screen instanceof PyundleMenuScreen, "posted once the database is back");
        check(mine().stream().filter(o -> "open".equals(o.status())).count() == 2, "one more offer, not two");
        for (MenuData.Offer mine : mine()) {
            if ("open".equals(mine.status())) {
                market("delete", mine.id());
            }
        }
        context.waitTicks(10);
        check(total().equals(all), "every item is back after deleting the offers");

        // however the window closes, the items come back
        openWindow(0);
        clickAt("slot", slotOf("minecraft:redstone"), LEFT, SHIFT);
        clickAt("slot", slotOf("minecraft:coal"), LEFT, 0);
        context.getInput().pressKey(InputConstants.KEY_ESCAPE);
        waitScreen(screen -> screen instanceof PyundleMenuScreen, "Esc goes back to the menu");
        context.waitTicks(5);
        check(total().equals(all), "Esc: every item is back, also the one on the cursor");

        openWindow(0);
        clickAt("slot", slotOf("minecraft:redstone"), LEFT, SHIFT);
        leave();
        join();
        check(total().equals(all), "leaving the server: every item is back");

        openWindow(0);
        clickAt("slot", slotOf("minecraft:redstone"), LEFT, SHIFT);
        command("execute in minecraft:the_nether run tp @s 0.5 200 0.5");
        context.waitFor(client -> client.level != null && client.level.dimension() == net.minecraft.world.level.Level.NETHER && client.gui.screen() == null, 20 * 20);
        context.waitTicks(10);
        String nether = total();
        command("execute in minecraft:overworld run tp @s 40.5 -60 40.5 0 0");
        context.waitFor(client -> client.level != null && client.level.dimension() == net.minecraft.world.level.Level.OVERWORLD && client.gui.screen() == null, 20 * 20);
        check(nether.equals(all), "changing worlds: every item is back");

        command("clear @s");
        give(0, "diamond 12");
        context.waitTicks(5);
        openWindow(0);
        clickAt("slot", slotOf("minecraft:diamond"), LEFT, SHIFT);
        command("kill @s");
        context.waitFor(client -> client.player != null && client.player.isDeadOrDying(), 20 * 5);
        context.waitTicks(10);
        context.runOnClient(client -> client.player.respawn());
        context.waitFor(client -> client.player != null && !client.player.isDeadOrDying(), 20 * 10);
        context.setScreen(() -> null);
        context.waitTicks(20);
        context.runOnClient(client -> {
            JsonObject message = new JsonObject();
            message.addProperty("t", "inbox");
            PyundleKitClient.send(message);
        });
        context.waitTicks(20);
        check(total("minecraft:diamond").equals("12"), "dying: the items wait in the inbox, got " + total("minecraft:diamond"));

        // small windows
        openWindow(0);
        for (int[] size : new int[][] {{1280, 720, 3}, {1024, 768, 3}, {1920, 1080, 4}}) {
            context.getInput().resizeWindow(size[0], size[1]);
            context.runOnClient(client -> {
                client.options.guiScale().set(size[2]);
                client.resizeGui();
            });
            context.waitTicks(3);
            shot("market-size-" + size[0] + "-" + size[2]);
        }
        context.getInput().resizeWindow(1280, 720);
        context.runOnClient(client -> {
            client.options.guiScale().set(2);
            client.resizeGui();
        });
        context.runOnClient(client -> client.player.closeContainer());
    }

    // ---------------------------------------------------------------- what the server refuses or keeps

    private void rules() {
        String me = context.computeOnClient(client -> client.player.getUUID().toString());
        String other = "00000000-0000-3000-8000-000000000062";
        sql("DELETE FROM market_offers WHERE owner='" + other + "'");
        for (MenuData.Offer offer : mine()) {
            if ("open".equals(offer.status())) {
                market("delete", offer.id());
            }
        }
        command("clear @s");
        give(0, "dirt 64");
        give(1, "dirt 64");
        give(2, "netherite_scrap 4");
        command("pyundle ore give adamantite_fragment 14");
        context.waitTicks(10);
        check(names().equals("{네더라이트 파편=4, 아다만타이트 조각=14, 흙=128}"), "the start: " + names());

        // two requests at once, too many, and things that do not exist
        openWindow(0);
        clickAt("slot", 9 + 27, LEFT, SHIFT);
        submit("[{\"id\":\"pyundlekit:nope\",\"n\":5},{\"id\":\"minecraft:nope\",\"n\":5},{\"id\":\"minecraft:apple\",\"n\":-3}]");
        check(context.computeOnClient(client -> client.gui.screen() instanceof MarketPostScreen) && state().getFirst().startsWith("dirtx64"), "unknown wanted items are refused");
        context.runOnClient(client -> {
            for (int i = 0; i < 3; i++) {
                PyundleKitClient.send(message("[{\"id\":\"pyundlekit:adamantite_fragment\",\"n\":5},{\"id\":\"minecraft:apple\",\"n\":500}]"));
            }
        });
        context.waitTicks(10);
        List<MenuData.Offer> open = mine().stream().filter(offer -> "open".equals(offer.status())).toList();
        check(open.size() == 1 && names().contains("흙=64"), "three requests at once post one offer");
        check(open.getFirst().want().get(1).n() == 64, "500 becomes 64");
        long id = open.getFirst().id();

        // someone else's offer: our item and its vanilla base are different things
        sql("UPDATE market_offers SET owner='" + other + "', want='[{\"id\":\"minecraft:netherite_scrap\",\"n\":5}]' WHERE id=" + id);
        market("buy", id);
        check(names().equals("{네더라이트 파편=4, 아다만타이트 조각=14, 흙=64}"), "14 of our fragments do not pay for vanilla scrap");
        sql("UPDATE market_offers SET want='[{\"id\":\"pyundlekit:adamantite_fragment\",\"n\":15}]' WHERE id=" + id);
        market("buy", id);
        check(names().equals("{네더라이트 파편=4, 아다만타이트 조각=14, 흙=64}"), "14 fragments and 4 scrap do not pay for 15 fragments");
        sql("UPDATE market_offers SET want='[{\"id\":\"pyundlekit:adamantite_fragment\",\"n\":5}]' WHERE id=" + id);
        market("buy", id);
        check(names().equals("{네더라이트 파편=4, 아다만타이트 조각=9, 흙=128}"), "bought with 5 fragments: " + names());
        sql("DELETE FROM market_offers WHERE owner='" + other + "'");
        sql("DELETE FROM inbox WHERE player='" + other + "'");

        // an offer from before 0.10 with 200 wanted, and one that ends while it is being changed
        openWindow(0);
        clickAt("slot", 9 + 27, LEFT, SHIFT);
        submit("[{\"id\":\"minecraft:apple\",\"n\":1}]");
        id = mine().getFirst().id();
        sql("UPDATE market_offers SET want='[{\"id\":\"minecraft:dirt\",\"n\":200}]' WHERE id=" + id);
        openWindow(id);
        clickAt("slot", slotOf("minecraft:netherite_scrap"), LEFT, SHIFT);
        clickAt("post", 0, LEFT, 0);
        waitScreen(screen -> screen instanceof PyundleMenuScreen, "changed");
        check(mine().getFirst().want().getFirst().n() == 200 && mine().getFirst().give().size() == 2, "200 stays while it is not touched");
        openWindow(id);
        clickAt("want", 0, LEFT, 0);
        clickAt("plus", 0, LEFT, 0);
        check(wants().equals(List.of("minecraft:dirt 1")), "200 + 1 is 1");
        clickAt("slot", slotOf("minecraft:dirt"), LEFT, SHIFT);
        String before = names();
        sql("UPDATE market_offers SET status='done', buyer='" + other + "' WHERE id=" + id);
        clickAt("post", 0, LEFT, 0);
        waitScreen(screen -> screen instanceof PyundleMenuScreen, "the window closes when the offer is gone");
        context.waitTicks(5);
        check(before.contains("아다만타이트 조각=9") && !before.contains("흙") && names().equals("{아다만타이트 조각=9, 흙=64}"), "only the added items come back: " + before + " -> " + names());

        // ten offers at most
        sql("INSERT INTO market_offers (owner,give,give_view,want,status,created_at) SELECT owner,give,give_view,want,'open',62 FROM market_offers, "
            + "(VALUES (1),(2),(3),(4),(5),(6),(7),(8),(9),(10)) WHERE id=" + id);
        context.setScreen(() -> null);
        market("open", 0);
        context.waitTicks(10);
        check(context.computeOnClient(client -> client.gui.screen() == null), "no window with ten open offers");
        sql("DELETE FROM market_offers WHERE owner='" + me + "' AND created_at=62");
        openWindow(0);
        context.runOnClient(client -> client.player.closeContainer());
    }

    // ---------------------------------------------------------------- kinds and durability (#75)

    private static final String SWORD = "{\"id\":\"minecraft:diamond_sword\",\"n\":1,\"dur\":%d}";
    private static final String SELLER = "00000000-0000-3000-8000-000000000075";

    private static String kind(String item, String kind) {
        return "{\"id\":\"minecraft:" + item + "\",\"n\":1,\"kind\":\"" + kind + "\"}";
    }

    private static String potion(String item, String kind) {
        return item + "[potion_contents={potion:\"minecraft:" + kind + "\"}] 1";
    }

    private void kinds() {
        sql("DELETE FROM market_offers WHERE owner='" + SELLER + "'");
        sql("DELETE FROM inbox WHERE player='" + SELLER + "'");
        for (MenuData.Offer offer : mine()) {
            if ("open".equals(offer.status())) {
                market("delete", offer.id());
            }
        }
        command("clear @s");
        String[] start = ("diamond_sword[damage=624] 1,diamond_pickaxe[damage=187] 1,torch 43,bread 16,oak_log 64,cobblestone 64,water_bucket 1,,,iron_ingot 20,coal 37,,"
            + "emerald 8,redstone 64,lapis_lazuli 26,wheat 48,carrot 31,leather 9,,cobblestone 64,cobblestone 51,sand 64,glass 24,string 17,gunpowder 11,bone 28,,"
            + "ender_pearl 5,book 12," + potion("potion", "strong_swiftness") + ",arrow 64,diamond 12," + potion("potion", "water")
            + ",enchanted_book[stored_enchantments={efficiency:3}] 1,oak_log 32,").split(",");
        for (int i = 0; i < start.length; i++) {
            if (!start[i].isEmpty()) {
                give(i, start[i]);
            }
        }
        context.waitTicks(10);

        // the list and the search
        openWindow(0);
        List<String> list = list();
        for (String item : List.of("potion", "splash_potion", "lingering_potion", "tipped_arrow", "enchanted_book")) {
            long count = ids(list).stream().filter(id -> id.startsWith("minecraft:" + item + "/")).count();
            check(count == (item.equals("enchanted_book") ? 128 : 45) && !ids(list).contains("minecraft:" + item), count + " kinds of " + item);
        }
        check(list.stream().noneMatch(line -> line.contains("/luck ")), "no potion of luck");
        check(list.contains("minecraft:potion/strong_swiftness 신속의 물약") && list.contains("minecraft:tipped_arrow/long_poison 독 화살"), "the names of the game");
        clickAt("search", 0, LEFT, 0);
        type("신속");
        check(list().size() == 15, "신속: 12 potions and arrows, 3 books: " + list());
        hover("list", 2);
        shot("kinds-search");
        search("날카로움 5");
        check(ids(list()).equals(List.of("minecraft:enchanted_book/sharpness:5")), "날카로움 5: " + list());
        search("날카로움");
        check(ids(list()).size() == 5, "날카로움: " + list());
        search("속도 증가 ii");
        check(ids(list()).stream().allMatch(id -> id.contains("strong_swiftness")) && list().size() == 4, "by the effect: " + list());
        search("");

        // choosing: the button goes through the four steps both ways and is there for gear only
        want(list, "minecraft:diamond_sword", 0);
        List<String> steps = new ArrayList<>();
        for (int i = 0; i < 4; i++) {
            steps.add(wants().getFirst().substring("minecraft:diamond_sword 1".length()));
            clickAt("wear", 0, LEFT, 0);
        }
        check(steps.equals(List.of("", " 75%", " 50%", " 0%")) && wants().equals(List.of("minecraft:diamond_sword 1")), "100, 75, 50, any and new again: " + steps);
        clickAt("wear", 0, RIGHT, 0);
        check(wants().equals(List.of("minecraft:diamond_sword 1 0%")), "a right click goes back");
        hover("wear", 0);
        shot("kinds-any");
        hover("want", 0);
        shot("kinds-any-tip");
        clickAt("wear", 0, RIGHT, 0);
        clickAt("wear", 0, RIGHT, 0);
        want(list, "minecraft:potion/strong_swiftness", 0);
        context.getInput().pressKey(InputConstants.KEY_3);
        clickAt("wear", 0, LEFT, 0);
        check(wants().equals(List.of("minecraft:diamond_sword 1 75%", "minecraft:potion/strong_swiftness 3")), "a potion has no durability to choose: " + wants());
        want(list, "minecraft:enchanted_book/sharpness:5", 0);
        want(list, "minecraft:diamond_sword", 0);
        check(wants().equals(List.of("minecraft:diamond_sword 2 75%", "minecraft:potion/strong_swiftness 3", "minecraft:enchanted_book/sharpness:5 1")),
            "the same item again counts up: " + wants());
        clickAt("minus", 0, LEFT, 0);

        // the picture of the mock, at its size
        clickAt("slot", slotOf("minecraft:diamond"), LEFT, SHIFT);
        clickAt("slot", 9 + 25, LEFT, SHIFT);
        clickAt("want", 0, LEFT, 0);
        int potion = ids(list).indexOf("minecraft:potion/water");
        context.runOnClient(client -> screen(client).testScrollTo(potion / 9 - 3));
        context.getInput().setCursorPos(2, 2);
        shot("kinds-window");
        int book = ids(list).indexOf("minecraft:enchanted_book/sharpness:5");
        int row = context.computeOnClient(client -> screen(client).testScrollTo(book / 9 - 4));
        hover("list", book - row * 9);
        shot("kinds-books");
        context.runOnClient(client -> screen(client).testScrollTo(potion / 9 - 3));
        hover("want", 0);
        shot("kinds-want-tip");
        for (int[] size : new int[][] {{1280, 720, 3}, {1024, 768, 3}, {1920, 1080, 4}, {854, 480, 2}, {640, 480, 2}}) {
            scale(size[0], size[1], size[2]);
            shot("kinds-size-" + size[0] + "-" + size[2]);
        }
        scale(1280, 720, 2);
        clickAt("post", 0, LEFT, 0);
        waitScreen(screen -> screen instanceof PyundleMenuScreen, "posted");
        MenuData.Offer offer = mine().getFirst();
        check(offer.want().stream().map(w -> w.id() + "/" + w.kind() + " " + w.n() + " " + w.dur()).toList().equals(List.of("minecraft:diamond_sword/ 1 75",
            "minecraft:potion/strong_swiftness 3 -1", "minecraft:enchanted_book/sharpness:5 1 -1")), "posted " + offer.want());
        long id = offer.id();
        String logged = select("SELECT b_items FROM trades WHERE kind='market' ORDER BY id DESC LIMIT 1");
        check(logged.contains("\"dur\":75") && logged.contains("\"kind\":\"strong_swiftness\"") && logged.contains("\"kind\":\"sharpness:5\""), "the trade record: " + logged);

        // changing it
        openWindow(id);
        check(wants().equals(List.of("minecraft:diamond_sword 1 75%", "minecraft:potion/strong_swiftness 3", "minecraft:enchanted_book/sharpness:5 1")), "filled in: " + wants());
        clickAt("want", 0, LEFT, 0);
        clickAt("wear", 0, LEFT, 0);
        clickAt("want", 1, RIGHT, 0);
        clickAt("post", 0, LEFT, 0);
        waitScreen(screen -> screen instanceof PyundleMenuScreen, "changed");
        offer = mine().getFirst();
        check(offer.want().stream().map(w -> w.id() + "/" + w.kind() + " " + w.n() + " " + w.dur()).toList().equals(List.of("minecraft:diamond_sword/ 1 50",
            "minecraft:enchanted_book/sharpness:5 1 -1")), "changed to " + offer.want());

        // what the server makes of odd requests
        openWindow(id);
        submit("[" + kind("potion", "luck") + "," + kind("potion", "nope") + "," + kind("enchanted_book", "sharpness:6") + "," + kind("enchanted_book", "sharpness:0") + ","
            + kind("enchanted_book", "sharpness") + "," + kind("enchanted_book", ":::") + "]");
        check(context.computeOnClient(client -> client.gui.screen() instanceof MarketPostScreen), "kinds that do not exist are refused");
        submit("[{\"id\":\"minecraft:potion\",\"n\":1},{\"id\":\"minecraft:apple\",\"n\":1}]");
        check(context.computeOnClient(client -> client.gui.screen() instanceof MarketPostScreen), "a potion without a kind is refused");
        submit("[" + SWORD.formatted(75) + "," + SWORD.formatted(75) + "," + SWORD.formatted(100) + "," + SWORD.formatted(33) + ",{\"id\":\"minecraft:apple\",\"n\":1,\"dur\":50},"
            + kind("potion", "poison") + "," + kind("potion", "poison") + "," + kind("potion", "long_poison") + "]");
        offer = mine().getFirst();
        check(offer.want().stream().map(w -> w.id() + "/" + w.kind() + " " + w.n() + " " + w.dur()).toList().equals(List.of("minecraft:diamond_sword/ 2 75",
            "minecraft:diamond_sword/ 2 100", "minecraft:apple/ 1 -1", "minecraft:potion/poison 2 -1", "minecraft:potion/long_poison 1 -1")), "equal wants become one: " + offer.want());

        // paying: the button of the mod and the server have to agree each time
        sql("UPDATE market_offers SET owner='" + SELLER + "' WHERE id=" + id);
        // 1561: 390 worn off is 75 %, 391 is 74 %; 780 is 50 %, 781 is 49 %
        pays(id, SWORD.formatted(100), true, "diamond_sword 1");
        pays(id, SWORD.formatted(100), false, "diamond_sword[damage=1] 1");
        pays(id, SWORD.formatted(75), true, "diamond_sword[damage=390] 1");
        pays(id, SWORD.formatted(75), false, "diamond_sword[damage=391] 1");
        pays(id, SWORD.formatted(50), true, "diamond_sword[damage=780] 1");
        pays(id, SWORD.formatted(50), false, "diamond_sword[damage=781] 1");
        pays(id, SWORD.formatted(0), true, "diamond_sword[damage=1560] 1");
        pays(id, SWORD.formatted(0), false, "diamond_sword[enchantments={sharpness:1}] 1");
        pays(id, SWORD.formatted(0), false, "iron_sword 1", "stick 64");
        pays(id, "{\"id\":\"minecraft:diamond_sword\",\"n\":1}", false, "diamond_sword[damage=1] 1");
        pays(id, "{\"id\":\"minecraft:diamond_sword\",\"n\":1}", true, "diamond_sword 1");
        pays(id, SWORD.formatted(100) + "," + SWORD.formatted(0), false, "diamond_sword 1", "stick 1");
        pays(id, SWORD.formatted(0) + "," + SWORD.formatted(100), true, "diamond_sword 1", "diamond_sword[damage=1000] 1");
        pays(id, SWORD.formatted(0) + "," + SWORD.formatted(100), false, "diamond_sword[damage=1000] 1", "diamond_sword[damage=1] 1");
        pays(id, kind("potion", "strong_swiftness"), false, potion("potion", "water"), potion("potion", "swiftness"), potion("potion", "long_swiftness"),
            potion("splash_potion", "strong_swiftness"), "potion 1", "potion[potion_contents={potion:\"minecraft:strong_swiftness\",custom_color:255}] 1", "glass_bottle 1");
        pays(id, kind("potion", "strong_swiftness"), true, potion("potion", "water"), potion("potion", "strong_swiftness"));
        pays(id, kind("tipped_arrow", "poison"), false, potion("tipped_arrow", "long_poison"), "arrow 64");
        pays(id, kind("tipped_arrow", "poison"), true, potion("tipped_arrow", "poison"));
        pays(id, kind("enchanted_book", "sharpness:5"), false, "enchanted_book[stored_enchantments={sharpness:4}] 1",
            "enchanted_book[stored_enchantments={sharpness:5,unbreaking:3}] 1", "enchanted_book 1", "book 1");
        pays(id, kind("enchanted_book", "sharpness:5"), true, "enchanted_book[stored_enchantments={sharpness:5}] 1");
        pays(id, "{\"id\":\"minecraft:shulker_box\",\"n\":1}", false, "shulker_box[container=[{slot:0,item:{id:\"minecraft:dirt\"}}]] 1");
        pays(id, "{\"id\":\"minecraft:shulker_box\",\"n\":1}", true, "shulker_box 1");

        // the most worn one that is good enough goes, a named one last
        pays(id, SWORD.formatted(75), true, "diamond_sword 1", "diamond_sword[damage=300] 1", "diamond_sword[damage=391] 1", "diamond_sword[damage=1500] 1");
        check(swords().equals(List.of(0, 391, 1500)), "the sword with 80 % went: " + swords());
        pays(id, SWORD.formatted(0), true, "diamond_sword[damage=100] 1", "diamond_sword[damage=1500,custom_name=\"mine\"] 1", "diamond_sword[damage=700] 1");
        check(swords().equals(List.of(100, 1500)), "the named one stays: " + swords());
        String paid = select("SELECT view FROM inbox WHERE player='" + SELLER + "' ORDER BY id DESC LIMIT 1");
        check(paid.contains("\"left\":55"), "the seller gets the worn one: " + paid);

        // gear of ours
        String astrite = "{\"id\":\"pyundlekit:astrite_sword\",\"n\":1,\"dur\":%d}";
        for (int[] at : new int[][] {{75, 80, 1}, {75, 60, 0}, {100, 100, 1}, {100, 99, 0}, {0, 10, 1}}) {
            offerOf(id, astrite.formatted(at[0]));
            command("clear @s");
            command("pyundle ore give astrite_sword 1");
            context.waitTicks(4);
            command("item modify entity @s hotbar.0 {type:\"minecraft:set_damage\",damage:" + at[1] / 100.0 + "}");
            context.waitTicks(4);
            check(buy(id) == (at[2] == 1), "astrite sword of " + at[1] + " % for " + at[0] + ": " + (at[2] == 1));
        }

        // an offer from before: blocked, and its items are safe with the owner
        offerOf(id, "{\"id\":\"minecraft:potion\",\"n\":1}");
        command("clear @s");
        give(0, potion("potion", "water"));
        give(1, potion("potion", "healing"));
        context.waitTicks(5);
        check(!buy(id) && total("minecraft:potion").equals("2"), "nobody can take a potion offer that names no kind");
        String deposit = select("SELECT give FROM market_offers WHERE id=" + id);
        sql("UPDATE market_offers SET owner='" + context.computeOnClient(client -> client.player.getUUID().toString()) + "' WHERE id=" + id);
        check("open".equals(mine().getFirst().status()) && mine().getFirst().want().getFirst().kind().isEmpty(), "the owner still has it");
        shot("kinds-old-mine");
        openWindow(id);
        clickAt("post", 0, LEFT, 0);
        context.waitTicks(6);
        check(context.computeOnClient(client -> client.gui.screen() instanceof MarketPostScreen), "it cannot be saved like that");
        hover("want", 0);
        shot("kinds-old-tip");
        clickAt("want", 0, RIGHT, 0);
        want(list, "minecraft:potion/healing", 0);
        clickAt("post", 0, LEFT, 0);
        waitScreen(screen -> screen instanceof PyundleMenuScreen, "saved with a kind");
        check(mine().getFirst().want().getFirst().kind().equals("healing") && deposit.equals(select("SELECT give FROM market_offers WHERE id=" + id)), "the items in it stayed");
        sql("UPDATE market_offers SET want='[{\"id\":\"minecraft:enchanted_book\",\"n\":1}]' WHERE id=" + id);
        command("clear @s");
        market("delete", id);
        context.waitTicks(6);
        check(total().equals("{minecraft:diamond=12, minecraft:oak_log=32}"), "deleting an old offer gives everything back: " + total());
        marketPicture();
    }

    /** The market tab of the mock, with one more offer that gives enchanted and worn things. */
    private void marketPicture() {
        String[][] offers = {
            {"enchanted_book[stored_enchantments={sharpness:5,unbreaking:3}] 1;" + potion("splash_potion", "strong_healing") + ";diamond_sword[enchantments={looting:3},damage=600] 1",
                "{\"id\":\"pyundlekit:pistol\",\"n\":1,\"dur\":50}"},
            {"bread 16", "{\"id\":\"minecraft:diamond_shovel\",\"n\":1,\"dur\":75}," + kind("tipped_arrow", "long_poison").replace("\"n\":1", "\"n\":16")},
            {"diamond_chestplate 1", kind("enchanted_book", "mending:1") + ",{\"id\":\"minecraft:elytra\",\"n\":1,\"dur\":0}"},
            {"gold_ingot 32", kind("potion", "strong_swiftness")},
            {"emerald 12", "{\"id\":\"minecraft:diamond_pickaxe\",\"n\":1,\"dur\":100},{\"id\":\"minecraft:iron_ingot\",\"n\":20}"},
            {"diamond 8", SWORD.formatted(50)}};
        for (String[] offer : offers) {
            command("clear @s");
            String[] items = offer[0].split(";");
            for (int i = 0; i < items.length; i++) {
                give(i, items[i]);
            }
            context.waitTicks(4);
            openWindow(0);
            for (int i = 0; i < items.length; i++) {
                clickAt("slot", 9 + 27 + i, LEFT, SHIFT);
            }
            submit("[" + offer[1] + "]");
        }
        sql("UPDATE market_offers SET owner='" + SELLER + "' WHERE status='open'");
        String[] bag = {"diamond_sword[damage=624] 1", "diamond_pickaxe[damage=187] 1", "iron_ingot 20", potion("potion", "strong_swiftness"),
            "diamond_shovel 1", potion("tipped_arrow", "long_poison").replace(" 1", " 16")};
        command("clear @s");
        for (int i = 0; i < bag.length; i++) {
            give(i, bag[i]);
        }
        context.waitTicks(5);
        context.setScreen(() -> null);
        context.runOnClient(client -> PyundleKitClient.requestMenu("trade:market"));
        waitScreen(screen -> screen instanceof PyundleMenuScreen, "the market");
        context.waitTicks(3);
        List<Boolean> lit = context.computeOnClient(client -> {
            var menu = (PyundleMenuScreen) client.gui.screen();
            return menu.data().market().offers().stream().map(offer -> menu.testCanBuy(offer.id())).toList();
        });
        check(lit.equals(List.of(true, false, true, false, true, false)), "which offers can be taken: " + lit);
        context.getInput().setCursorPos(2, 2);
        shot("kinds-market");
        int[][] places = {{540, 268}, {540, 424}, {478, 528}, {516, 528}, {554, 528}};
        for (int i = 0; i < places.length; i++) {
            context.getInput().setCursorPos(places[i][0], places[i][1]);
            shot("kinds-market-tip" + i);
        }
        context.runOnClient(client -> ((PyundleMenuScreen) client.gui.screen()).testFocusSearch());
        type("날카로움 5");
        shot("kinds-market-search");
        sql("DELETE FROM market_offers WHERE owner='" + SELLER + "'");
        sql("DELETE FROM inbox WHERE player='" + SELLER + "'");
        command("clear @s");
    }

    private void search(String text) {
        clickAt("search", 0, LEFT, 0);
        context.getInput().pressKey(InputConstants.KEY_END);
        for (int i = 0; i < 12; i++) {
            context.getInput().pressKey(InputConstants.KEY_BACKSPACE);
        }
        type(text);
    }

    private void scale(int width, int height, int scale) {
        context.getInput().resizeWindow(width, height);
        context.runOnClient(client -> {
            client.options.guiScale().set(scale);
            client.resizeGui();
        });
        context.waitTicks(3);
    }

    /** Makes it an open offer of the seller again that wants this. */
    private void offerOf(long id, String want) {
        sql("UPDATE market_offers SET status='open', buyer=NULL, done_at=NULL, owner='" + SELLER + "', want='[" + want + "]' WHERE id=" + id);
    }

    /** With just these items: whether the offer can be taken, which the button in the menu has to know as well. */
    private void pays(long id, String want, boolean expected, String... items) {
        offerOf(id, want);
        command("clear @s");
        for (int i = 0; i < items.length; i++) {
            give(i + 3, items[i]);
        }
        context.waitTicks(5);
        check(buy(id) == expected, String.join(", ", items) + (expected ? " pays for " : " does not pay for ") + want);
    }

    private boolean buy(long id) {
        context.setScreen(() -> null);
        context.runOnClient(client -> PyundleKitClient.requestMenu("trade:market"));
        waitScreen(screen -> screen instanceof PyundleMenuScreen, "the market");
        context.waitTicks(3);
        boolean lit = context.computeOnClient(client -> ((PyundleMenuScreen) client.gui.screen()).testCanBuy(id));
        market("buy", id);
        context.waitTicks(4);
        boolean bought = select("SELECT status FROM market_offers WHERE id=" + id).equals("done");
        check(lit == bought, "the button says the same as the server: " + lit);
        return bought;
    }

    /** What is worn off each sword, in the order of the slots. */
    private List<Integer> swords() {
        return context.computeOnClient(client -> {
            List<Integer> swords = new ArrayList<>();
            for (int i = 0; i < 36; i++) {
                ItemStack stack = client.player.getInventory().getItem(i);
                if (BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath().equals("diamond_sword")) {
                    swords.add(stack.getDamageValue());
                }
            }
            return swords;
        });
    }

    /** With -Dpyundlekit.test.bot=true: the test bot posts its first stack by itself. */
    private void bot() {
        command("clear @s");
        give(0, "cobblestone 5");
        context.waitTicks(420);
        waitScreen(screen -> screen instanceof PyundleMenuScreen, "the bot posted");
        MenuData.Offer offer = mine().getFirst();
        check("open".equals(offer.status()) && offer.give().getFirst().id().equals("minecraft:cobblestone")
            && offer.want().getFirst().id().equals("minecraft:dirt"), "the test bot posted " + offer.give() + " for " + offer.want());
        market("delete", offer.id());
    }

    /** Stops the server with items in the window and on the cursor; the caller looks at the player's file. */
    private void stop() {
        command("clear @s");
        give(0, "diamond 12");
        give(1, "emerald 7");
        context.waitTicks(5);
        openWindow(0);
        clickAt("slot", slotOf("minecraft:diamond"), LEFT, SHIFT);
        clickAt("slot", slotOf("minecraft:emerald"), LEFT, 0);
        check(total().equals("{}"), "nothing left in the inventory");
        command("stop");
        context.waitFor(client -> client.level == null, 20 * 60);
        System.out.println("[MarketWindowLiveTest] ok: the server stopped with 12 diamonds in the window and 7 emeralds on the cursor");
        context.setScreen(TitleScreen::new);
    }

    private static JsonObject message(String want) {
        JsonObject message = new JsonObject();
        message.addProperty("t", "market");
        message.addProperty("a", "submit");
        message.add("want", com.google.gson.JsonParser.parseString(want));
        return message;
    }

    private void submit(String want) {
        context.runOnClient(client -> PyundleKitClient.send(message(want)));
        context.waitTicks(10);
    }

    /** What the player carries, by shown name: tells our items from their vanilla base. */
    private String names() {
        context.waitTicks(4);
        return context.computeOnClient(client -> {
            TreeMap<String, Integer> counts = new TreeMap<>();
            for (int i = 0; i < 36; i++) {
                ItemStack stack = client.player.getInventory().getItem(i);
                if (!stack.isEmpty()) {
                    counts.merge(stack.getHoverName().getString(), stack.getCount(), Integer::sum);
                }
            }
            return counts.toString();
        });
    }

    /** Changes the local test server's database behind its back. */
    private static void sql(String statement) {
        try {
            Process process = new ProcessBuilder("python", "-c", "import sqlite3,sys; c=sqlite3.connect(sys.argv[1]); c.execute(sys.argv[2]); c.commit()",
                System.getenv("PYUNDLE_MARKET_DB"), statement.replace("\"", "\\\"")).redirectErrorStream(true).start();
            String output = new String(process.getInputStream().readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
            check(process.waitFor() == 0, "sql " + statement + " " + output);
        } catch (java.io.IOException | InterruptedException exception) {
            throw new AssertionError(exception);
        }
    }

    /** The first value of the first row, or "". */
    private static String select(String statement) {
        try {
            Process process = new ProcessBuilder("python", "-X", "utf8", "-c", "import sqlite3,sys; r=sqlite3.connect(sys.argv[1]).execute(sys.argv[2]).fetchone(); print(r[0] if r else '',end='')",
                System.getenv("PYUNDLE_MARKET_DB"), statement.replace("\"", "\\\"")).redirectErrorStream(true).start();
            String output = new String(process.getInputStream().readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
            check(process.waitFor() == 0, "select " + statement);
            return output;
        } catch (java.io.IOException | InterruptedException exception) {
            throw new AssertionError(exception);
        }
    }

    /** Holds the server's social database for a while, so a save fails. */
    private static Process lock() {
        String database = System.getenv("PYUNDLE_MARKET_DB");
        try {
            Process process = new ProcessBuilder("python", "-c", "import sqlite3,sys,time; c=sqlite3.connect(sys.argv[1],isolation_level=None); "
                + "c.execute('BEGIN IMMEDIATE'); print('locked',flush=True); time.sleep(6); c.execute('ROLLBACK')", database).redirectErrorStream(true).start();
            String line = process.inputReader().readLine();
            check("locked".equals(line), "the database is locked: " + line);
            return process;
        } catch (java.io.IOException exception) {
            throw new AssertionError(exception);
        }
    }

    private static List<String> ids(List<String> list) {
        return list.stream().map(line -> line.substring(0, line.indexOf(' '))).toList();
    }

    private static MarketPostScreen screen(Minecraft client) {
        return (MarketPostScreen) client.gui.screen();
    }

    private List<String> list() {
        return context.computeOnClient(client -> screen(client).testList());
    }

    private List<String> wants() {
        return context.computeOnClient(client -> screen(client).testWants());
    }

    private void type(String text) {
        context.getInput().typeChars(text);
        context.waitTicks(2);
    }

    /** Scrolls the list to the item and clicks it. */
    private void want(List<String> list, String id, int mods) {
        int index = scrollTo(list, id);
        clickAt("list", index, LEFT, mods);
    }

    private int scrollTo(List<String> list, String id) {
        int index = ids(list).indexOf(id);
        int row = context.computeOnClient(client -> screen(client).testScrollTo(index / 9 - 4));
        context.waitTicks(1);
        return index - row * 9;
    }

    private int slotOf(String id) {
        return context.computeOnClient(client -> {
            var menu = client.player.containerMenu;
            for (int i = 9; i < menu.slots.size(); i++) {
                if (!menu.getSlot(i).getItem().isEmpty() && BuiltInRegistries.ITEM.getKey(menu.getSlot(i).getItem().getItem()).toString().equals(id)) {
                    return i;
                }
            }
            throw new AssertionError("no " + id);
        });
    }

    /** Every item the player carries, by kind. */
    private String total() {
        return context.computeOnClient(client -> {
            TreeMap<String, Integer> counts = new TreeMap<>();
            for (int i = 0; i < 41; i++) {
                ItemStack stack = client.player.getInventory().getItem(i);
                if (!stack.isEmpty()) {
                    counts.merge(BuiltInRegistries.ITEM.getKey(stack.getItem()).toString(), stack.getCount(), Integer::sum);
                }
            }
            return counts.toString();
        });
    }

    private String total(String id) {
        java.util.regex.Matcher matcher = java.util.regex.Pattern.compile(java.util.regex.Pattern.quote(id) + "=(\\d+)").matcher(total());
        return matcher.find() ? matcher.group(1) : "0";
    }

    /** My offers, newest first, from a freshly asked menu. */
    private List<MenuData.Offer> mine() {
        context.setScreen(() -> null);
        context.runOnClient(client -> PyundleKitClient.requestMenu("trade:mine"));
        waitScreen(screen -> screen instanceof PyundleMenuScreen, "the menu");
        context.waitTicks(3);
        return context.computeOnClient(client -> ((PyundleMenuScreen) client.gui.screen()).data().market().mine());
    }

    private void market(String action, long id) {
        context.runOnClient(client -> {
            JsonObject message = new JsonObject();
            message.addProperty("t", "market");
            message.addProperty("a", action);
            if (id != 0) {
                message.addProperty("id", id);
            }
            PyundleKitClient.send(message);
        });
        context.waitTicks(4);
    }

    private void openWindow(long offer) {
        market("open", offer);
        waitScreen(screen -> screen instanceof MarketPostScreen, "the window opens");
        context.waitTicks(4);
    }

    // ---------------------------------------------------------------- input

    private int[] place(int slot) {
        return context.computeOnClient(client -> {
            var screen = (AbstractContainerScreen<?>) client.gui.screen();
            if (screen instanceof MarketPostScreen market) {
                return market.testPlace("slot", slot);
            }
            Slot at = screen.getMenu().getSlot(slot < 9 ? slot : slot + 18);
            // a chest of three rows: 176 × 168
            return new int[] {(screen.width - 176) / 2 + at.x + 8, (screen.height - 168) / 2 + at.y + 8};
        });
    }

    /** The mouse over a slot, long enough for a frame to notice. */
    private void over(int slot) {
        int[] at = place(slot);
        context.getInput().setCursorPos(at[0] * 2, at[1] * 2);
        context.waitTicks(1);
    }

    private void hover(String what, int index) {
        int[] at = context.computeOnClient(client -> screen(client).testPlace(what, index));
        context.getInput().setCursorPos(at[0] * 2, at[1] * 2);
        context.waitTicks(1);
    }

    private void clickAt(String what, int index, int button, int mods) {
        int[] at = context.computeOnClient(client -> screen(client).testPlace(what, index));
        context.getInput().setCursorPos(at[0] * 2, at[1] * 2);
        context.waitTicks(1);
        mouse(button, mods, false, at);
        context.waitTicks(3);
    }

    /** Presses at the first place, drags over the others and lets go at the last. */
    private void mouse(int button, int mods, boolean second, int[]... path) {
        context.runOnClient(client -> {
            var screen = client.gui.screen();
            screen.mouseClicked(event(button, mods, path[0]), second);
            for (int i = 1; i < path.length; i++) {
                screen.mouseDragged(event(button, mods, path[i]), path[i][0] - path[i - 1][0], path[i][1] - path[i - 1][1]);
            }
            if (client.gui.screen() == screen) {
                screen.mouseReleased(event(button, mods, path[path.length - 1]));
            }
        });
    }

    private static MouseButtonEvent event(int button, int mods, int[] at) {
        return new MouseButtonEvent(at[0] + 0.5, at[1] + 0.5, new MouseButtonInfo(button, mods));
    }

    private void command(String command) {
        context.runOnClient(client -> client.getConnection().sendCommand(command));
        context.waitTicks(1);
    }

    private void shot(String name) {
        context.runOnClient(client -> {
            client.gui.toastManager().clear();
            client.gui.hud.getChat().clearMessages(false);
        });
        context.waitTicks(2);
        context.takeScreenshot(name);
    }

    private void waitScreen(Predicate<net.minecraft.client.gui.screens.Screen> test, String what) {
        try {
            context.waitFor(client -> test.test(client.gui.screen()), 20 * 10);
        } catch (AssertionError error) {
            throw new AssertionError(what + "; now " + context.computeOnClient(client -> String.valueOf(client.gui.screen())), error);
        }
    }

    private void join() {
        context.runOnClient(client -> ConnectScreen.startConnecting(new TitleScreen(), client, ServerAddress.parseString(address),
            new ServerData("pyundle-test", address, ServerData.Type.OTHER), false, null));
        context.waitFor(client -> client.player != null && client.level != null, 20 * 60);
        context.waitTicks(40);
        context.setScreen(() -> null);
    }

    private void leave() {
        context.runOnClient(Minecraft::disconnectWithProgressScreen);
        context.waitFor(client -> client.level == null, 20 * 20);
    }

    private static void check(boolean ok, String what) {
        if (!ok) {
            throw new AssertionError(what);
        }
        System.out.println("[MarketWindowLiveTest] ok: " + what);
    }
}
