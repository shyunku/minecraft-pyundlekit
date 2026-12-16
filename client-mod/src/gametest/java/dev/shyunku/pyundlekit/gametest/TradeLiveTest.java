package dev.shyunku.pyundlekit.gametest;

import com.google.gson.JsonObject;
import dev.shyunku.pyundlekit.client.PyundleKitClient;
import dev.shyunku.pyundlekit.client.SocialHud;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.ItemStack;

/**
 * Direct trade window clicks against the local test server, with the TestBot "Minsu" on the other side.
 * Runs only when PYUNDLE_TRADE_LIVE (host:port) is set; the dev user must be op.
 * Every vanilla click type is tried on my 3x3, my inventory and the partner's 3x3, and after each one
 * nothing may appear, vanish or move into the partner's side. Failures are collected and thrown at the end.
 */
public final class TradeLiveTest implements FabricClientGameTest {
    private static final String BOT = "Minsu";
    private static final int[] MINE = {9, 10, 11, 18, 19, 20, 27, 28, 29};
    private static final int[] THEIRS = {15, 16, 17, 24, 25, 26, 33, 34, 35};
    private static final int CONFIRM = 45;
    private static final int CENTER = 22;
    private static final int THEIR_STATUS = 43;
    private static final int MY_DIAMONDS = 20;
    private static final int MY_IRON = 10;
    private static final int BOT_IRON = 20;

    private final List<String> failures = new ArrayList<>();

    @Override
    public void runTest(ClientGameTestContext context) {
        String address = System.getenv("PYUNDLE_TRADE_LIVE");
        if (address == null || address.isBlank()) {
            return;
        }
        context.runOnClient(client -> client.options.getSoundSourceOptionInstance(net.minecraft.sounds.SoundSource.MASTER).set(0.0));
        context.runOnClient(client -> ConnectScreen.startConnecting(new TitleScreen(), client, ServerAddress.parseString(address),
            new ServerData("pyundle-test", address, ServerData.Type.OTHER), false, null));
        context.waitFor(client -> client.player != null && client.level != null, 20 * 60);
        context.waitTicks(40);
        context.setScreen(() -> null);
        cmd(context, "gamemode survival");
        cmd(context, "clear");
        cmd(context, "clear " + BOT);
        cmd(context, "give @s minecraft:diamond " + MY_DIAMONDS);
        cmd(context, "give @s minecraft:iron_ingot " + MY_IRON);
        cmd(context, "give " + BOT + " minecraft:iron_ingot " + BOT_IRON);
        cmd(context, "tp @s 0 -60 0 0 0");
        cmd(context, "tp " + BOT + " 0 -60 4 180 0");
        context.waitFor(client -> !botId(client).isEmpty() && SocialHud.people().stream().anyMatch(p -> p.uuid().equals(botId(client))), 20 * 20);
        context.waitTicks(60);

        // ---- trade 1: every click type, then cancel by closing with an item on the cursor
        if (open(context)) {
            // shift-click from my inventory goes into my 3x3 only
            click(context, find(context, "diamond"), 0, ContainerInput.QUICK_MOVE);
            check(context, "shift-click up");
            expect(context, "shift-click up lands in my 3x3", menu -> amount(menu, MINE[0]) == MY_DIAMONDS);
            // right-click takes half, left-click places it
            click(context, MINE[0], 1, ContainerInput.PICKUP);
            click(context, MINE[1], 0, ContainerInput.PICKUP);
            check(context, "right-click split + place");
            expect(context, "split stacks", menu -> amount(menu, MINE[0]) == 10 && amount(menu, MINE[1]) == 10);
            // double-click collect next to the partner's iron: must only take my own iron
            int iron = find(context, "iron_ingot");
            click(context, iron, 0, ContainerInput.PICKUP);
            click(context, iron, 0, ContainerInput.PICKUP_ALL);
            check(context, "double-click collect beside partner items");
            expect(context, "collect left partner iron alone", menu -> menu.getCarried().getCount() <= MY_IRON);
            putCursorBack(context);
            // double-click collect of my own diamonds from both 3x3 slots
            click(context, MINE[0], 0, ContainerInput.PICKUP);
            click(context, MINE[0], 0, ContainerInput.PICKUP_ALL);
            check(context, "double-click collect in my 3x3");
            click(context, MINE[0], 0, ContainerInput.PICKUP);
            check(context, "place collected stack");
            // drag across the partner's 3x3 is refused as a whole
            click(context, find(context, "iron_ingot"), 0, ContainerInput.PICKUP);
            drag(context, 0, MINE[2], THEIRS[1]);
            check(context, "left drag across partner slot");
            expect(context, "partner slot untouched by drag", menu -> menu.getSlot(THEIRS[1]).getItem().isEmpty());
            // a right drag inside my 3x3 places one each
            drag(context, 1, MINE[2], MINE[3]);
            check(context, "right drag in my 3x3");
            putCursorBack(context);
            // number key on the partner's 3x3 is refused; on mine it swaps
            click(context, THEIRS[0], 0, ContainerInput.SWAP);
            check(context, "number key on partner slot");
            click(context, MINE[0], 1, ContainerInput.SWAP);
            check(context, "number key on my slot");
            click(context, MINE[0], 1, ContainerInput.SWAP);
            check(context, "number key back");
            // offhand swap on my slot and back
            click(context, MINE[1], 40, ContainerInput.SWAP);
            check(context, "offhand swap");
            click(context, MINE[1], 40, ContainerInput.SWAP);
            check(context, "offhand swap back");
            // Q / Ctrl+Q on my 3x3 can't drop items out of the trade
            click(context, MINE[0], 0, ContainerInput.THROW);
            click(context, MINE[0], 1, ContainerInput.THROW);
            check(context, "drop from my 3x3");
            // taking from the partner's 3x3 is refused
            click(context, THEIRS[0], 0, ContainerInput.PICKUP);
            click(context, THEIRS[0], 0, ContainerInput.QUICK_MOVE);
            check(context, "click partner slot");
            // both confirm, then a change during the countdown stops it: no swap
            click(context, CONFIRM, 0, ContainerInput.PICKUP);
            context.runOnClient(client -> client.player.connection.sendChat("!확정"));
            context.waitTicks(30);
            expect(context, "countdown started", menu -> name(menu.getSlot(CENTER).getItem()).equals("clock"));
            click(context, MINE[0], 0, ContainerInput.PICKUP);
            context.waitTicks(80);
            expect(context, "a change mid-countdown stops the swap",
                menu -> !name(menu.getSlot(CENTER).getItem()).equals("clock") && !name(menu.getSlot(THEIR_STATUS).getItem()).equals("lime_dye"));
            check(context, "change mid-countdown");
            // close with an item on the cursor: the trade is cancelled and everything comes back
            context.runOnClient(client -> client.player.closeContainer());
            context.waitTicks(30);
            context.runOnClient(client -> {
                int diamonds = inventory(client, "diamond");
                int ironCount = inventory(client, "iron_ingot");
                if (diamonds != MY_DIAMONDS || ironCount != MY_IRON) {
                    failures.add("close with cursor item: have " + diamonds + " diamonds, " + ironCount + " iron");
                }
            });
        } else {
            failures.add("trade 1 did not open");
        }

        // ---- the request card: the bot asks me, M on the card opens the trade window
        context.waitTicks(60);
        context.runOnClient(client -> dev.shyunku.pyundlekit.client.Toasts.clear());
        context.runOnClient(client -> client.player.connection.sendChat("!거래"));
        boolean carded = false;
        for (int i = 0; i < 20 * 10 && !carded; i++) {
            boolean[] ok = {false};
            context.runOnClient(client -> ok[0] = dev.shyunku.pyundlekit.client.Toasts.queued().stream()
                .anyMatch(t -> t.title().endsWith("님이 거래를 요청함") && t.keyLabel().equals("수락")));
            carded = ok[0];
            context.waitTicks(1);
        }
        if (!carded) {
            failures.add("no trade request card with [M] 수락");
        } else {
            context.getInput().pressKey(options -> PyundleKitClient.openMenuKey());
            boolean[] opened = {false};
            for (int i = 0; i < 20 * 5 && !opened[0]; i++) {
                context.runOnClient(client -> opened[0] = client.gui.screen() instanceof AbstractContainerScreen<?> s
                    && s.getTitle().getString().endsWith("와 거래"));
                context.waitTicks(1);
            }
            if (!opened[0]) {
                failures.add("M on the request card did not open the trade window");
            } else {
                context.runOnClient(client -> client.player.closeContainer());
            }
        }

        // ---- trade 2: a plain swap still works
        context.waitTicks(60);
        if (open(context)) {
            click(context, find(context, "diamond"), 0, ContainerInput.QUICK_MOVE);
            context.waitTicks(10);
            click(context, CONFIRM, 0, ContainerInput.PICKUP);
            context.runOnClient(client -> client.player.connection.sendChat("!확정"));
            context.waitTicks(120);
            context.runOnClient(client -> {
                int diamonds = inventory(client, "diamond");
                int ironCount = inventory(client, "iron_ingot");
                if (diamonds != 0 || ironCount != MY_IRON + BOT_IRON) {
                    failures.add("swap: have " + diamonds + " diamonds, " + ironCount + " iron");
                }
            });
        } else {
            failures.add("trade 2 did not open");
        }
        // ---- trade 3: my inventory changes while the window is open (/give, picking up an item)
        context.waitTicks(60);
        if (open(context)) {
            cmd(context, "give @s minecraft:gold_ingot 5");
            context.waitTicks(10);
            synced(context, "after /give");
            expectCount(context, "gold_ingot", 5, "a /give shows in my inventory rows at once");
            cmd(context, "summon minecraft:item ~ ~ ~ {Item:{id:\"minecraft:emerald\",count:3},PickupDelay:0s}");
            context.waitTicks(30);
            synced(context, "after picking up");
            expectCount(context, "emerald", 3, "a picked-up item shows in my inventory rows at once");
            context.runOnClient(client -> client.player.closeContainer());
            context.waitTicks(20);
            context.runOnClient(client -> {
                int gold = inventory(client, "gold_ingot");
                int emerald = inventory(client, "emerald");
                int iron = inventory(client, "iron_ingot");
                System.out.println("[TradeLiveTest] after trade 3: gold " + gold + ", emerald " + emerald + ", iron " + iron);
                if (gold != 5 || emerald != 3 || iron != MY_IRON + BOT_IRON) {
                    failures.add("trade 3: after closing have " + gold + " gold, " + emerald + " emerald, " + iron + " iron");
                }
            });
        } else {
            failures.add("trade 3 did not open");
        }

        context.setScreen(() -> null);
        context.runOnClient(Minecraft::disconnectWithProgressScreen);
        context.waitFor(client -> client.level == null, 20 * 20);
        context.setScreen(TitleScreen::new);
        if (!failures.isEmpty()) {
            throw new AssertionError("trade window checks failed:\n" + String.join("\n", failures));
        }
    }

    private boolean open(ClientGameTestContext context) {
        context.runOnClient(client -> {
            JsonObject message = new JsonObject();
            message.addProperty("t", "trade");
            message.addProperty("a", "request");
            message.addProperty("target", botId(client));
            PyundleKitClient.send(message);
        });
        for (int i = 0; i < 20 * 10; i++) {
            boolean[] ok = {false};
            context.runOnClient(client -> ok[0] = client.gui.screen() instanceof AbstractContainerScreen<?> s
                && s.getTitle().getString().endsWith("와 거래") && !s.getMenu().getSlot(THEIRS[0]).getItem().isEmpty());
            if (ok[0]) {
                context.waitTicks(10);
                return true;
            }
            context.waitTicks(1);
        }
        return false;
    }

    /** The window's inventory rows match my real inventory slot for slot (54..80 = 9..35, 81..89 = hotbar). */
    private void synced(ClientGameTestContext context, String step) {
        context.runOnClient(client -> {
            AbstractContainerMenu menu = menu(client);
            if (menu == null) {
                failures.add(step + ": trade window closed");
                return;
            }
            for (int i = 0; i < 36; i++) {
                int slot = i < 27 ? 54 + i : 81 + (i - 27);
                int inv = i < 27 ? 9 + i : i - 27;
                ItemStack shown = menu.getSlot(slot).getItem();
                ItemStack real = client.player.getInventory().getItem(inv);
                if (!ItemStack.matches(shown, real)) {
                    failures.add(step + ": window slot " + slot + " shows " + shown + " but inventory slot " + inv + " has " + real);
                }
            }
        });
    }

    private void expectCount(ClientGameTestContext context, String item, int want, String what) {
        context.runOnClient(client -> {
            AbstractContainerMenu menu = menu(client);
            int shown = 0;
            if (menu != null) {
                for (int slot = 54; slot < menu.slots.size(); slot++) {
                    shown += count(menu.getSlot(slot).getItem(), item);
                }
            }
            System.out.println("[TradeLiveTest] " + what + ": " + shown + " " + item);
            if (shown != want) {
                failures.add(what + ": window shows " + shown + " " + item + ", want " + want);
            }
        });
    }

    private static AbstractContainerMenu menu(Minecraft client) {
        return client.gui.screen() instanceof AbstractContainerScreen<?> s ? s.getMenu() : null;
    }

    private static void click(ClientGameTestContext context, int slot, int button, ContainerInput input) {
        if (slot < 0) {
            return;
        }
        context.runOnClient(client -> {
            AbstractContainerMenu menu = menu(client);
            if (menu != null) {
                client.gameMode.handleContainerInput(menu.containerId, slot, button, input, client.player);
            }
        });
        context.waitTicks(6);
    }

    /** A vanilla drag: start, one add per slot, end. type 0 = left (split evenly), 1 = right (one each). */
    private static void drag(ClientGameTestContext context, int type, int... slots) {
        click(context, -999, AbstractContainerMenu.getQuickcraftMask(0, type), ContainerInput.QUICK_CRAFT);
        for (int slot : slots) {
            click(context, slot, AbstractContainerMenu.getQuickcraftMask(1, type), ContainerInput.QUICK_CRAFT);
        }
        click(context, -999, AbstractContainerMenu.getQuickcraftMask(2, type), ContainerInput.QUICK_CRAFT);
    }

    /** Puts whatever is on the cursor into the first empty slot of my inventory. */
    private static void putCursorBack(ClientGameTestContext context) {
        context.waitTicks(6);
        context.runOnClient(client -> {
            AbstractContainerMenu menu = menu(client);
            if (menu == null || menu.getCarried().isEmpty()) {
                return;
            }
            for (int slot = 54; slot < 54 + 27; slot++) {
                if (menu.getSlot(slot).getItem().isEmpty()) {
                    client.gameMode.handleContainerInput(menu.containerId, slot, 0, ContainerInput.PICKUP, client.player);
                    return;
                }
            }
        });
        context.waitTicks(6);
    }

    private static int find(ClientGameTestContext context, String item) {
        int[] found = {-1};
        context.runOnClient(client -> {
            AbstractContainerMenu menu = menu(client);
            if (menu == null) {
                return;
            }
            for (int slot = 54; slot < menu.slots.size(); slot++) {
                if (name(menu.getSlot(slot).getItem()).equals(item)) {
                    found[0] = slot;
                    return;
                }
            }
        });
        return found[0];
    }

    /** After a click settles: my diamonds and iron are all still mine, and the bot's iron is untouched. */
    private void check(ClientGameTestContext context, String step) {
        context.waitTicks(10);
        context.runOnClient(client -> {
            AbstractContainerMenu menu = menu(client);
            if (menu == null) {
                failures.add(step + ": trade window closed");
                return;
            }
            int diamonds = mine(client, menu, "diamond");
            int iron = mine(client, menu, "iron_ingot");
            int theirs = 0;
            for (int slot : THEIRS) {
                theirs += amount(menu, slot);
            }
            if (diamonds != MY_DIAMONDS || iron != MY_IRON || theirs != BOT_IRON) {
                failures.add(step + ": mine " + diamonds + " diamonds / " + iron + " iron, partner " + theirs + " iron");
            }
        });
    }

    private void expect(ClientGameTestContext context, String what, java.util.function.Predicate<AbstractContainerMenu> test) {
        context.waitTicks(4);
        context.runOnClient(client -> {
            AbstractContainerMenu menu = menu(client);
            if (menu == null || !test.test(menu)) {
                failures.add("expected: " + what);
            }
        });
    }

    /** My 3x3, my inventory rows, the cursor and the offhand. */
    private static int mine(Minecraft client, AbstractContainerMenu menu, String item) {
        int total = 0;
        for (int slot : MINE) {
            total += count(menu.getSlot(slot).getItem(), item);
        }
        for (int slot = 54; slot < menu.slots.size(); slot++) {
            total += count(menu.getSlot(slot).getItem(), item);
        }
        total += count(menu.getCarried(), item);
        total += count(client.player.getOffhandItem(), item);
        return total;
    }

    private static int inventory(Minecraft client, String item) {
        int total = 0;
        for (int slot = 0; slot < client.player.getInventory().getContainerSize(); slot++) {
            total += count(client.player.getInventory().getItem(slot), item);
        }
        return total;
    }

    private static int amount(AbstractContainerMenu menu, int slot) {
        return menu.getSlot(slot).getItem().getCount();
    }

    private static int count(ItemStack stack, String item) {
        return name(stack).equals(item) ? stack.getCount() : 0;
    }

    private static String name(ItemStack stack) {
        return stack.isEmpty() ? "" : BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath();
    }

    private static void cmd(ClientGameTestContext context, String command) {
        context.runOnClient(client -> client.getConnection().sendCommand(command));
        context.waitTicks(4);
    }

    /** The bot by its account name; its display name may be anything (e.g. Korean). */
    private static String botId(Minecraft client) {
        var info = client.getConnection() == null ? null : client.getConnection().getPlayerInfoIgnoreCase(BOT);
        return info == null ? "" : info.getProfile().id().toString();
    }
}
