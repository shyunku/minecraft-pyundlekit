package dev.shyunku.pyundlekit.gametest;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.brigadier.suggestion.Suggestion;
import com.mojang.brigadier.suggestion.Suggestions;
import dev.shyunku.pyundlekit.client.Guns;
import dev.shyunku.pyundlekit.client.ItemIdTooltip;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ServerboundPlayerCommandPacket;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Changes of 2026-12-20/21 that had only been built: the menu star is gone and the join notice names the key (#56), every
 * item id of ours works in /pyundle give and shows in the advanced tooltip (#57), old pistols get today's numbers in
 * their tooltip and the pistol fires in elytra flight with its own spread (#35).
 * Runs only when PYUNDLE_RECENT_CHECK (host:port) is set. Prints "[RecentCheck] PASS/FAIL ..." lines.
 */
public final class RecentCheck implements FabricClientGameTest {
    private static final InputConstants.Key LEFT = InputConstants.getKey("key.mouse.left");
    private static final InputConstants.Key RIGHT = InputConstants.getKey("key.mouse.right");
    private static final InputConstants.Key R = InputConstants.getKey("key.keyboard.r");
    private static final String STAR = "minecraft:nether_star[minecraft:custom_data={PublicBukkitValues:{\"pyundlekit:menu_item\":1b}}]";
    private static final BlockPos CHEST = new BlockPos(132, -60, 112);
    private final List<String> chat = new CopyOnWriteArrayList<>();
    private int fails;

    @Override
    public void runTest(ClientGameTestContext context) {
        String address = System.getenv("PYUNDLE_RECENT_CHECK");
        if (address == null || address.isBlank()) {
            return;
        }
        context.getInput().resizeWindow(1280, 720);
        context.runOnClient(client -> {
            client.options.guiScale().set(2);
            // right monitor, out of the way
            org.lwjgl.sdl.SDLVideo.SDL_SetWindowPosition(client.getWindow().handle(), 2560 + 200, 120);
        });
        ClientReceiveMessageEvents.GAME.register((message, overlay) -> {
            if (!overlay) {
                chat.add(message.getString());
            }
        });
        join(context, address);
        cmd(context, "gamemode survival");
        cmd(context, "difficulty peaceful");
        cmd(context, "fill 125 -61 105 140 -61 120 minecraft:grass_block");
        cmd(context, "fill 125 -60 105 140 -50 120 air");
        cmd(context, "tp @s 132.5 -60 110.5 0 30");

        star(context, address);
        ids(context);
        oldPistol(context);
        glide(context);

        System.out.println("[RecentCheck] done, fails " + fails);
        leave(context);
        context.setScreen(TitleScreen::new);
    }

    /** #56: no star is handed out, a star still carried is taken away, a normal nether star stays. */
    private void star(ClientGameTestContext context, String address) {
        cmd(context, "clear @s");
        cmd(context, "give @s " + STAR);
        cmd(context, "give @s minecraft:nether_star 1");
        context.waitTicks(5);
        System.out.println("[RecentCheck] stars before rejoin: menu " + stars(context, true) + ", normal " + stars(context, false));
        leave(context);
        chat.clear();
        join(context, address);
        context.waitTicks(20);
        check("rejoin: menu star taken away (" + stars(context, true) + "), normal star kept (" + stars(context, false) + ")",
            stars(context, true) == 0 && stars(context, false) == 1);
        String notice = chat.stream().filter(s -> s.contains("키로 편들 메뉴를 열 수 있습니다")).findFirst().orElse("none");
        check("join notice names the key: " + notice, notice.contains("Tab"));

        cmd(context, "clear @s");
        leave(context);
        join(context, address);
        context.waitTicks(20);
        check("empty inventory stays empty after joining", context.computeOnClient(client -> client.player.getInventory().isEmpty()));

        cmd(context, "setblock 132 -60 112 minecraft:chest");
        cmd(context, "item replace block 132 -60 112 container.0 with " + STAR);
        cmd(context, "item replace block 132 -60 112 container.1 with minecraft:nether_star 1");
        openChest(context);
        closeAndWait(context);
        openChest(context);
        int[] left = context.computeOnClient(client -> new int[] {
            client.player.containerMenu.getSlot(0).getItem().getCount(), client.player.containerMenu.getSlot(1).getItem().getCount()});
        closeAndWait(context);
        check("chest: menu star removed (" + left[0] + "), normal star kept (" + left[1] + ")", left[0] == 0 && left[1] == 1);
    }

    /** #57: every id offered by tab completion gives an item that carries that id and shows it in the F3+H tooltip. */
    private void ids(ClientGameTestContext context) {
        CompletableFuture<Suggestions> offered = context.computeOnClient(client -> {
            var connection = client.getConnection();
            var dispatcher = connection.getCommands();
            return dispatcher.getCompletionSuggestions(dispatcher.parse("pyundle give ", connection.getSuggestionsProvider()));
        });
        context.waitFor(client -> offered.isDone(), 200);
        List<String> ids = offered.join().getList().stream().map(Suggestion::getText).toList();
        check("tab completion offers the ids (" + ids.size() + ")", ids.size() > 40 && ids.contains("pistol") && ids.contains("beef_stew"));
        List<String> bad = new ArrayList<>();
        for (String id : ids) {
            cmd(context, "clear @s");
            cmd(context, "pyundle give " + id + " 1");
            String problem = context.computeOnClient(client -> {
                for (int i = 0; i < 36; i++) {
                    ItemStack s = client.player.getInventory().getItem(i);
                    if (!s.isEmpty()) {
                        String own = id.replaceFirst("^pyundlekit:", "");
                        List<String> advanced = lines(client, s, TooltipFlag.Default.ADVANCED);
                        List<String> normal = lines(client, s, TooltipFlag.Default.NORMAL);
                        if (!own.equals(ItemIdTooltip.id(s))) {
                            return "carries " + ItemIdTooltip.id(s);
                        }
                        if (!advanced.contains("pyundlekit:" + own) || advanced.stream().noneMatch(l -> l.startsWith("바탕 minecraft:"))) {
                            return "advanced tooltip " + advanced;
                        }
                        return normal.contains("pyundlekit:" + own) ? "id shown in the normal tooltip" : "";
                    }
                }
                return "nothing given";
            });
            if (!problem.isEmpty()) {
                bad.add(id + ": " + problem);
            }
        }
        check("every id is given and shown (" + (ids.size() - bad.size()) + "/" + ids.size() + ") " + bad, bad.isEmpty());
    }

    /** #35: a pistol with the old "5 damage" lines gets the current ones when a container is opened. */
    private void oldPistol(ClientGameTestContext context) {
        cmd(context, "clear @s");
        cmd(context, "pyundle give pistol 1");
        cmd(context, "item modify entity @s hotbar.0 {\"type\":\"minecraft:set_lore\",\"mode\":\"replace_all\",\"lore\":[\"5 피해 (한 발)\"]}");
        context.waitTicks(5);
        String before = pistolTip(context);
        openChest(context);
        closeAndWait(context);
        String after = pistolTip(context);
        check("old pistol tooltip is rewritten: " + before + " -> " + after, before.contains("5 피해") && !after.contains("5 피해")
            && after.contains("7 피해") && after.contains("장전 2초"));
    }

    /** #35: the pistol fires in elytra flight, with a fixed spread of 20 that aiming does not narrow. */
    private void glide(ClientGameTestContext context) {
        cmd(context, "effect give @s minecraft:resistance 120 4 true");
        cmd(context, "item replace entity @s armor.chest with minecraft:elytra");
        cmd(context, "pyundle give bullet 16");
        context.runOnClient(client -> client.player.getInventory().setSelectedSlot(0));
        context.waitTicks(10); // the server has to know the slot before R
        context.runOnClient(client -> KeyMapping.click(R));
        context.waitTicks(50);
        int loaded = loaded(context);
        cmd(context, "tp @s 132.5 60 110.5 0 0");
        context.waitTicks(6);
        context.runOnClient(client -> {
            client.player.tryToStartFallFlying();
            client.getConnection().send(new ServerboundPlayerCommandPacket(client.player, ServerboundPlayerCommandPacket.Action.START_FALL_FLYING));
        });
        context.waitTicks(10);
        boolean flying = context.computeOnClient(client -> client.player.isFallFlying());
        String hip = spread(context);
        context.takeScreenshot("recent-glide");
        context.runOnClient(client -> KeyMapping.click(LEFT));
        context.waitTicks(8);
        int after = loaded(context);
        context.waitTicks(12);
        context.runOnClient(client -> {
            KeyMapping.click(RIGHT);
            KeyMapping.set(RIGHT, true);
        });
        context.waitTicks(15);
        boolean still = context.computeOnClient(client -> client.player.isFallFlying());
        String aimed = spread(context);
        context.runOnClient(client -> KeyMapping.set(RIGHT, false));
        check("in elytra flight (" + flying + ", " + still + ") one shot is fired (" + loaded + " -> " + after + ")",
            flying && still && loaded == 8 && after == 7);
        check("glide spread 20, aiming too: " + hip + " | " + aimed, hip.contains("spread=20.00") && aimed.contains("aiming=true")
            && aimed.contains("spread=20.00"));
        cmd(context, "tp @s 132.5 -60 110.5 0 0");
        cmd(context, "clear @s");
        cmd(context, "setblock 132 -60 112 air");
    }

    private String spread(ClientGameTestContext context) {
        chat.clear();
        cmd(context, "pyundle gun info");
        context.waitTicks(4);
        return chat.stream().filter(s -> s.contains("spread=")).findFirst().orElse("none");
    }

    private static String pistolTip(ClientGameTestContext context) {
        return context.computeOnClient(client -> String.join(" | ", lines(client, client.player.getInventory().getItem(0), TooltipFlag.Default.NORMAL)));
    }

    private static List<String> lines(Minecraft client, ItemStack stack, TooltipFlag flag) {
        return stack.getTooltipLines(Item.TooltipContext.of(client.level), client.player, flag).stream().map(Component::getString).toList();
    }

    private static int loaded(ClientGameTestContext context) {
        return context.computeOnClient(client -> {
            ItemStack s = client.player.getMainHandItem();
            var data = Guns.isPistol(s) ? s.get(DataComponents.CUSTOM_DATA) : null;
            return data == null ? -1 : data.copyTag().getCompound("PublicBukkitValues").flatMap(t -> t.getInt("pyundlekit:loaded")).orElse(-1);
        });
    }

    private static int stars(ClientGameTestContext context, boolean menu) {
        return context.computeOnClient(client -> {
            int n = 0;
            for (int i = 0; i < client.player.getInventory().getContainerSize(); i++) {
                ItemStack s = client.player.getInventory().getItem(i);
                if (s.is(Items.NETHER_STAR) && (s.get(DataComponents.CUSTOM_DATA) != null) == menu) {
                    n += s.getCount();
                }
            }
            return n;
        });
    }

    private static void openChest(ClientGameTestContext context) {
        context.runOnClient(client -> client.gameMode.useItemOn(client.player, InteractionHand.MAIN_HAND,
            new BlockHitResult(Vec3.atCenterOf(CHEST), Direction.NORTH, CHEST, false)));
        context.waitFor(client -> client.player.containerMenu != client.player.inventoryMenu, 100);
        context.waitTicks(10);
    }

    private static void closeAndWait(ClientGameTestContext context) {
        context.runOnClient(client -> client.player.closeContainer());
        context.waitTicks(8);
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
        System.out.println("[RecentCheck] " + (ok ? "PASS " : "FAIL ") + what);
    }

    private static void cmd(ClientGameTestContext context, String command) {
        context.runOnClient(client -> client.getConnection().sendCommand(command));
        context.waitTicks(4);
    }
}
