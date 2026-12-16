package dev.shyunku.pyundlekit.client;

import com.google.gson.JsonObject;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.ItemStack;

/**
 * Test only: lets a second local client play the other side without anyone at its keyboard.
 * -Dpyundlekit.test.bot=true accepts friend requests, asks friends nearby to trade, puts one
 * stack into the trade window, sends a trade request to whoever says "!거래" in chat, and pings where it
 * looks when someone says "!핑". It confirms only when someone types "!확정" in chat, so a person can
 * test a one-sided confirm; -Dpyundlekit.test.bot.autoconfirm=true makes it confirm by itself a
 * second after the other side does (for the automated two-player test).
 */
public final class TestBot {
    private static final boolean ON = Boolean.getBoolean("pyundlekit.test.bot");
    private static int ticks;
    private static boolean placed;
    private static boolean posted;
    private static String tradeFrom;
    private static final boolean AUTO_CONFIRM = Boolean.getBoolean("pyundlekit.test.bot.autoconfirm");
    private static boolean confirmAsked;

    /** Chat lines like "[거래] 영희님이 거래를 요청했습니다." make the bot ask back, which accepts. */
    public static void register() {
        if (!ON) {
            return;
        }
        net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents.GAME.register((message, overlay) -> {
            String text = message.getString();
            int at = text.indexOf("님이 거래를 요청했습니다");
            if (!overlay && text.startsWith("[거래] ") && at > 0) {
                tradeFrom = text.substring("[거래] ".length(), at);
            }
        });
        net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents.CHAT.register((message, signed, sender, params, time) -> {
            if (message.getString().contains("!확정")) {
                confirmAsked = true;
            }
            // "!핑" in chat: the bot pings where it looks (the ping live test turns it with /tp ... facing)
            if (message.getString().contains("!핑") && Minecraft.getInstance().player != null) {
                Pings.fire(Minecraft.getInstance());
            }
            // "!거래" in chat: the bot sends that player a trade request (to test the request card)
            if (message.getString().contains("!거래") && sender != null && Minecraft.getInstance().player != null
                && !sender.id().equals(Minecraft.getInstance().player.getUUID())) {
                JsonObject request = new JsonObject();
                request.addProperty("t", "trade");
                request.addProperty("a", "request");
                request.addProperty("target", sender.id().toString());
                PyundleKitClient.send(request);
            }
            // "!좋아요" in chat: the bot gives that player a like (to test live menu refreshes)
            if (message.getString().contains("!좋아요") && sender != null && Minecraft.getInstance().player != null
                && !sender.id().equals(Minecraft.getInstance().player.getUUID())) {
                JsonObject vote = new JsonObject();
                vote.addProperty("t", "vote");
                vote.addProperty("target", sender.id().toString());
                vote.addProperty("v", 1);
                PyundleKitClient.send(vote);
            }
            // "!시장" in chat: the bot posts its dirt as a free market offer (to test live menu refreshes)
            if (message.getString().contains("!시장") && Minecraft.getInstance().player != null) {
                var inventory = Minecraft.getInstance().player.getInventory();
                for (int slot = 0; slot < 36; slot++) {
                    var stack = inventory.getItem(slot);
                    if (stack.is(net.minecraft.world.item.Items.DIRT)) {
                        JsonObject post = new JsonObject();
                        post.addProperty("t", "market");
                        post.addProperty("a", "post");
                        com.google.gson.JsonArray give = new com.google.gson.JsonArray();
                        JsonObject item = new JsonObject();
                        item.addProperty("slot", slot);
                        item.addProperty("id", "minecraft:dirt");
                        item.addProperty("n", stack.getCount());
                        give.add(item);
                        post.add("give", give);
                        com.google.gson.JsonArray want = new com.google.gson.JsonArray();
                        JsonObject wanted = new JsonObject();
                        wanted.addProperty("id", "minecraft:apple");
                        wanted.addProperty("n", 1);
                        want.add(wanted);
                        post.add("want", want);
                        PyundleKitClient.send(post);
                        break;
                    }
                }
            }
        });
    }

    private TestBot() {
    }

    public static void tick(Minecraft client) {
        if (!ON || client.player == null || ++ticks % 20 != 0) {
            return;
        }
        // a killed bot stays on the death screen and can't be teleported; come back at once
        if (client.player.isDeadOrDying()) {
            client.player.respawn();
            client.gui.setScreen(null);
            return;
        }
        if (client.gui.screen() instanceof AbstractContainerScreen<?> screen && screen.getTitle().getString().endsWith("와 거래")) {
            var menu = screen.getMenu();
            if (!placed) {
                for (int slot = 54; slot < menu.slots.size(); slot++) {
                    if (!menu.getSlot(slot).getItem().isEmpty()) {
                        client.gameMode.handleContainerInput(menu.containerId, slot, 0, ContainerInput.QUICK_MOVE, client.player);
                        placed = true;
                        break;
                    }
                }
            }
            ItemStack mine = menu.getSlot(37).getItem();
            ItemStack theirs = menu.getSlot(43).getItem();
            if (!isLime(mine) && (confirmAsked || AUTO_CONFIRM && isLime(theirs))) {
                click(client, menu.containerId, 45);
            }
            confirmAsked = false;
            return;
        }
        placed = false;
        confirmAsked = false;
        if (!posted && ticks > 400) {
            // put the first stack on the market for one dirt, so the market has someone else's offer
            for (int slot = 0; slot < 36; slot++) {
                ItemStack stack = client.player.getInventory().getItem(slot);
                if (!stack.isEmpty()) {
                    com.google.gson.JsonArray give = new com.google.gson.JsonArray();
                    JsonObject item = new JsonObject();
                    item.addProperty("slot", slot);
                    item.addProperty("id", net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(stack.getItem()).toString());
                    item.addProperty("n", stack.getCount());
                    give.add(item);
                    com.google.gson.JsonArray want = new com.google.gson.JsonArray();
                    JsonObject dirt = new JsonObject();
                    dirt.addProperty("id", "minecraft:dirt");
                    dirt.addProperty("n", 1);
                    want.add(dirt);
                    JsonObject message = new JsonObject();
                    message.addProperty("t", "market");
                    message.addProperty("a", "post");
                    message.add("give", give);
                    message.add("want", want);
                    PyundleKitClient.send(message);
                    posted = true;
                    break;
                }
            }
        }
        for (SocialHud.Person person : SocialHud.people()) {
            if ("in".equals(person.req())) {
                JsonObject message = new JsonObject();
                message.addProperty("t", "friend");
                message.addProperty("a", "accept");
                message.addProperty("target", person.uuid());
                PyundleKitClient.send(message);
            }
            if (person.name().equals(tradeFrom)) {
                tradeFrom = null;
                JsonObject message = new JsonObject();
                message.addProperty("t", "trade");
                message.addProperty("a", "request");
                message.addProperty("target", person.uuid());
                PyundleKitClient.send(message);
            }
        }
    }

    private static boolean isLime(ItemStack stack) {
        return !stack.isEmpty() && net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath().equals("lime_dye");
    }

    private static void click(Minecraft client, int containerId, int slot) {
        client.gameMode.handleContainerInput(containerId, slot, 0, ContainerInput.PICKUP, client.player);
    }
}
