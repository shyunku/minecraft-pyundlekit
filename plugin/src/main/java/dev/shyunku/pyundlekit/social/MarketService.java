package dev.shyunku.pyundlekit.social;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.shyunku.pyundlekit.PyundleKitPlugin;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;

/**
 * The market: an offer holds the items it gives (taken from the poster and kept by the server)
 * and lists the items it wants. Anyone who carries everything wanted can take it at once, even
 * while the poster is offline; the poster's proceeds go to their inbox.
 */
public final class MarketService {
    public static final int MAX_STACKS = 9;
    public static final int MAX_OPEN_PER_PLAYER = 10;

    private final PyundleKitPlugin plugin;
    private final SocialService social;

    public MarketService(PyundleKitPlugin plugin, SocialService social) {
        this.plugin = plugin;
        this.social = social;
    }

    private SocialRepository repo() {
        return social.repository();
    }

    public void handle(Player player, JsonObject payload) {
        try {
            switch (SocialService.string(payload, "a")) {
                case "post" -> post(player, payload);
                case "edit" -> edit(player, payload);
                case "delete" -> delete(player, payload.get("id").getAsLong());
                case "buy" -> buy(player, payload.get("id").getAsLong());
                default -> {
                }
            }
        } catch (SQLException | RuntimeException exception) {
            plugin.getLogger().warning("Market action failed for " + player.getName() + ": " + exception);
            player.sendActionBar(Component.text("자유시장 처리 중 문제가 생겼어요", NamedTextColor.RED));
        }
    }

    // ---------------------------------------------------------------- post / edit / delete

    /**
     * give: [{slot, id, n}] inventory slots the client showed; each must still hold that item and count.
     * want: [{id, n}].
     */
    private void post(Player player, JsonObject payload) throws SQLException {
        String me = SocialService.key(player);
        long open = repo().offers("owner = ? AND status = 'open'", me).size();
        if (open >= MAX_OPEN_PER_PLAYER) {
            player.sendActionBar(Component.text("올려 둔 제안은 " + MAX_OPEN_PER_PLAYER + "개까지예요", NamedTextColor.RED));
            return;
        }
        List<ItemCodec.Want> wants = ItemCodec.parseWant(array(payload, "want"));
        List<Integer> slots = checkSlots(player, array(payload, "give"));
        if (slots == null) {
            return;
        }
        if (slots.isEmpty() || wants.isEmpty()) {
            player.sendActionBar(Component.text("내놓는 물건과 원하는 물건을 하나 이상 넣어 주세요", NamedTextColor.RED));
            return;
        }
        if (wants.size() > MAX_STACKS) {
            return;
        }
        List<ItemStack> give = takeSlots(player, slots);
        long id = repo().addOffer(me, encode(give), ItemCodec.views(give).toString(), ItemCodec.wantJson(wants).toString(), System.currentTimeMillis());
        repo().logTrade("market", System.currentTimeMillis(), me, plugin.getTrackedPlayerName(player), ItemCodec.views(give).toString(),
            null, null, ItemCodec.wantJson(wants).toString(), "pending", null, "자유시장", id);
        player.sendActionBar(Component.text("제안을 올렸어요", NamedTextColor.GREEN));
    }

    /** keep: indexes of the offer's current give stacks to keep; add: inventory slots to add. */
    private void edit(Player player, JsonObject payload) throws SQLException {
        String me = SocialService.key(player);
        SocialRepository.Offer offer = repo().offer(payload.get("id").getAsLong());
        if (offer == null || !offer.owner().equals(me) || !"open".equals(offer.status())) {
            player.sendActionBar(Component.text("이미 끝난 제안이에요", NamedTextColor.RED));
            return;
        }
        List<ItemStack> current = decode(offer.give());
        List<ItemCodec.Want> wants = ItemCodec.parseWant(array(payload, "want"));
        List<Integer> slots = checkSlots(player, array(payload, "add"));
        if (slots == null || wants.isEmpty() || wants.size() > MAX_STACKS) {
            return;
        }
        List<ItemStack> kept = new ArrayList<>();
        List<ItemStack> removed = new ArrayList<>();
        Set<Integer> keep = new java.util.HashSet<>();
        for (JsonElement element : array(payload, "keep")) {
            keep.add(element.getAsInt());
        }
        for (int i = 0; i < current.size(); i++) {
            (keep.contains(i) ? kept : removed).add(current.get(i));
        }
        if (kept.size() + slots.size() == 0 || kept.size() + slots.size() > MAX_STACKS) {
            player.sendActionBar(Component.text("내놓는 물건은 1~" + MAX_STACKS + "칸이에요", NamedTextColor.RED));
            return;
        }
        kept.addAll(takeSlots(player, slots));
        repo().updateOffer(offer.id(), encode(kept), ItemCodec.views(kept).toString(), ItemCodec.wantJson(wants).toString());
        repo().updateMarketLogItems(offer.id(), ItemCodec.views(kept).toString(), ItemCodec.wantJson(wants).toString());
        social.give(me, removed, "market:edit");
        player.sendActionBar(Component.text("제안을 고쳤어요", NamedTextColor.GREEN));
    }

    private void delete(Player player, long id) throws SQLException {
        String me = SocialService.key(player);
        SocialRepository.Offer offer = repo().offer(id);
        if (offer == null || !offer.owner().equals(me)) {
            return;
        }
        if (!repo().closeOffer(id, "deleted", null, System.currentTimeMillis())) {
            player.sendActionBar(Component.text("이미 끝난 제안이에요", NamedTextColor.RED));
            return;
        }
        int boxed = social.give(me, decode(offer.give()), "market:return");
        repo().finishMarketLog(id, null, null, offer.want(), "failed", "삭제");
        player.sendActionBar(Component.text(boxed > 0 ? "제안을 지웠어요. 맡긴 물건 일부는 받을 물건함으로 갔어요" : "제안을 지웠어요. 맡긴 물건은 인벤토리로 돌아왔어요", NamedTextColor.GREEN));
    }

    // ---------------------------------------------------------------- buy

    private void buy(Player player, long id) throws SQLException {
        String me = SocialService.key(player);
        SocialRepository.Offer offer = repo().offer(id);
        if (offer == null || !"open".equals(offer.status())) {
            player.sendActionBar(Component.text("이미 끝난 제안이에요", NamedTextColor.RED));
            return;
        }
        if (offer.owner().equals(me)) {
            return;
        }
        List<ItemCodec.Want> wants = ItemCodec.parseWant(JsonParser.parseString(offer.want()).getAsJsonArray());
        if (!ItemCodec.has(player, wants)) {
            player.sendActionBar(Component.text("원하는 물건이 인벤토리에 다 있어야 거래할 수 있어요", NamedTextColor.RED));
            return;
        }
        if (!repo().closeOffer(id, "done", me, System.currentTimeMillis())) {
            player.sendActionBar(Component.text("이미 끝난 제안이에요", NamedTextColor.RED));
            return;
        }
        List<ItemStack> paid = ItemCodec.take(player, wants);
        List<ItemStack> got = decode(offer.give());
        int boxed = social.give(me, got, "market:" + id);
        String owner = offer.owner();
        // The poster's proceeds always go through the inbox, which fills their inventory when there is room.
        long now = System.currentTimeMillis();
        for (ItemStack stack : paid) {
            repo().addInbox(owner, ItemCodec.encode(stack), ItemCodec.view(stack).toString(), "market:" + id, now);
        }
        String buyerName = plugin.getTrackedPlayerName(player);
        repo().finishMarketLog(id, me, buyerName, ItemCodec.views(paid).toString(), "done", null);

        player.sendMessage(Component.text()
            .append(Component.text("[거래] ", NamedTextColor.AQUA))
            .append(Component.text("자유시장에서 거래했어요. " + (boxed > 0
                ? "인벤토리가 꽉 차서 " + boxed + "개 묶음은 받을 물건함으로 갔어요" : "받은 물건은 인벤토리로"), NamedTextColor.GREEN))
            .build());
        if (plugin.getAchievementService() != null) {
            plugin.getAchievementService().addStat(player, "market_bought", 1L);
        }

        boolean friends = repo().areFriends(owner, me);
        String who = friends ? buyerName : "익명";
        String giveText = offerTitle(got);
        String text = who + "님이 내 제안 \"" + giveText + "\"로 거래했습니다. 받은 물건은 받을 물건함을 거쳐 인벤토리로 들어가요.";
        Player seller = null;
        try {
            seller = Bukkit.getPlayer(java.util.UUID.fromString(owner));
        } catch (IllegalArgumentException ignored) {
            // not a UUID key
        }
        if (seller != null) {
            Player online = seller;
            if (plugin.getMenuChannel() != null) {
                plugin.getMenuChannel().toast(online, "minecraft:emerald", who + "님이 내 제안으로 거래함", giveText, "trade:inbox");
            }
            online.sendMessage(Component.text()
                .append(Component.text("[거래] ", NamedTextColor.AQUA))
                .append(Component.text(text + " ", NamedTextColor.WHITE))
                .append(SocialService.button("[보기]", NamedTextColor.GREEN, audience -> {
                    if (plugin.getMenuChannel() != null) {
                        plugin.getMenuChannel().sendMenu(online, "trade");
                    }
                }))
                .build());
            social.deliverInbox(online, false);
            if (plugin.getAchievementService() != null) {
                plugin.getAchievementService().addStat(online, "market_sold", 1L);
            }
        } else {
            repo().addNotice(owner, "[거래] " + text, now);
            repo().addNotice(owner, "__market_sold__", now);
        }
    }

    /** "diamond ×5" style title of what an offer gives (first stack plus count of the rest). */
    private static String offerTitle(List<ItemStack> give) {
        if (give.isEmpty()) {
            return "";
        }
        ItemStack first = give.get(0);
        String title = Component.translatable(first.translationKey()).toString();
        String plain = net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer.plainText()
            .serialize(net.kyori.adventure.translation.GlobalTranslator.render(Component.translatable(first.translationKey()), java.util.Locale.KOREAN));
        return (plain.isBlank() || plain.equals(first.translationKey()) ? first.getType().getKey().getKey() : plain)
            + " ×" + first.getAmount() + (give.size() > 1 ? " 외 " + (give.size() - 1) : "");
    }

    // ---------------------------------------------------------------- snapshot

    /** market: open offers of others (owner shown only to friends); mine: my offers incl. finished ones. */
    public JsonObject buildSnapshot(Player player) throws SQLException {
        String me = SocialService.key(player);
        Set<String> friends = repo().friends(me);
        JsonArray market = new JsonArray();
        for (SocialRepository.Offer offer : repo().offers("status = 'open'")) {
            JsonObject row = offerJson(offer);
            boolean mine = offer.owner().equals(me);
            row.addProperty("who", mine ? "나" : friends.contains(offer.owner()) ? social.nameOf(offer.owner()) : "익명");
            row.addProperty("mine", mine);
            row.addProperty("friend", friends.contains(offer.owner()));
            market.add(row);
        }
        JsonArray mine = new JsonArray();
        for (SocialRepository.Offer offer : repo().offers("owner = ? AND status != 'deleted'", me)) {
            JsonObject row = offerJson(offer);
            row.addProperty("who", "나");
            row.addProperty("mine", true);
            if ("done".equals(offer.status()) && offer.buyer() != null) {
                row.addProperty("buyer", friends.contains(offer.buyer()) ? social.nameOf(offer.buyer()) : "익명");
            }
            mine.add(row);
        }
        JsonObject result = new JsonObject();
        result.add("offers", market);
        result.add("mine", mine);
        return result;
    }

    private static JsonObject offerJson(SocialRepository.Offer offer) {
        JsonObject row = new JsonObject();
        row.addProperty("id", offer.id());
        row.addProperty("status", offer.status());
        row.addProperty("at", offer.status().equals("done") ? offer.doneAt() : offer.createdAt());
        row.add("give", JsonParser.parseString(offer.giveView()));
        row.add("want", JsonParser.parseString(offer.want()));
        return row;
    }

    // ---------------------------------------------------------------- helpers

    /** Validates [{slot, id, n}] against the inventory; null (and a message) if anything changed. */
    private List<Integer> checkSlots(Player player, JsonArray give) {
        List<Integer> slots = new ArrayList<>();
        PlayerInventory inventory = player.getInventory();
        for (JsonElement element : give) {
            JsonObject item = element.getAsJsonObject();
            int slot = item.get("slot").getAsInt();
            if (slot < 0 || slot >= 36 || slots.contains(slot)) {
                return null;
            }
            ItemStack stack = inventory.getItem(slot);
            Material expected = Material.matchMaterial(SocialService.string(item, "id"));
            if (stack == null || stack.getType() != expected || stack.getAmount() != item.get("n").getAsInt()
                || plugin.isMenuItemPublic(stack)) {
                player.sendActionBar(Component.text("인벤토리가 바뀌었어요. 다시 골라 주세요", NamedTextColor.RED));
                return null;
            }
            slots.add(slot);
        }
        if (slots.size() > MAX_STACKS) {
            return null;
        }
        return slots;
    }

    private static List<ItemStack> takeSlots(Player player, List<Integer> slots) {
        List<ItemStack> taken = new ArrayList<>();
        for (int slot : slots) {
            ItemStack stack = player.getInventory().getItem(slot);
            if (stack != null) {
                taken.add(stack.clone());
                player.getInventory().setItem(slot, null);
            }
        }
        return taken;
    }

    private static String encode(List<ItemStack> stacks) {
        JsonArray array = new JsonArray();
        stacks.forEach(stack -> array.add(ItemCodec.encode(stack)));
        return array.toString();
    }

    private static List<ItemStack> decode(String text) {
        List<ItemStack> stacks = new ArrayList<>();
        for (JsonElement element : JsonParser.parseString(text).getAsJsonArray()) {
            stacks.add(ItemCodec.decode(element.getAsString()));
        }
        return stacks;
    }

    private static JsonArray array(JsonObject payload, String key) {
        return payload.has(key) && payload.get(key).isJsonArray() ? payload.getAsJsonArray(key) : new JsonArray();
    }
}
