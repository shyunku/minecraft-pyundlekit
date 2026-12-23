package dev.shyunku.pyundlekit.social;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.shyunku.pyundlekit.PyundleKitPlugin;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

/**
 * The market: an offer holds the items it gives (taken from the poster and kept by the server)
 * and lists the items it wants. Anyone who carries everything wanted can take it at once, even
 * while the poster is offline; the poster's proceeds go to their inbox.
 */
public final class MarketService {
    public static final int MAX_STACKS = 9;
    public static final int MAX_OPEN_PER_PLAYER = 10;
    private static final int MAX_WANT = 64;

    private final PyundleKitPlugin plugin;
    private final SocialService social;
    private final MarketItems items;
    private final MarketWindow window;
    /** The offers as the menu shows them, the same for everyone, until an offer changes. */
    private long shownVersion = -1L;
    private List<Shown> shownOpen;
    private final Map<String, List<Shown>> shownMine = new HashMap<>();

    /** give, want: shared by every menu they are in, so never changed. */
    private record Shown(SocialRepository.Offer offer, JsonArray give, JsonArray want) {
    }

    public MarketService(PyundleKitPlugin plugin, SocialService social) {
        this.plugin = plugin;
        this.social = social;
        this.items = new MarketItems(plugin);
        this.window = new MarketWindow(plugin, social, items);
    }

    public MarketWindow window() {
        return window;
    }

    /** Offers posted before 0.10 name our items by their vanilla base; writes their pictures again. */
    public void start() {
        try {
            for (SocialRepository.Offer offer : repo().offers("status = 'open'")) {
                String view = ItemCodec.views(decode(offer.give())).toString();
                if (!view.equals(offer.giveView())) {
                    repo().updateOffer(offer.id(), offer.give(), view, offer.want());
                }
            }
        } catch (SQLException | RuntimeException exception) {
            plugin.getLogger().warning("Market offers could not be refreshed: " + exception);
        }
    }

    private SocialRepository repo() {
        return social.repository();
    }

    public void handle(Player player, JsonObject payload) {
        try {
            switch (SocialService.string(payload, "a")) {
                case "open" -> open(player, payload);
                case "submit" -> submit(player, payload);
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

    /** Opens the window for a new offer, or for the player's own open offer when id is given. */
    private void open(Player player, JsonObject payload) throws SQLException {
        String me = SocialService.key(player);
        if (player.isDead()) {
            return;
        }
        if (!payload.has("id")) {
            if (repo().offers("owner = ? AND status = 'open'", me).size() >= MAX_OPEN_PER_PLAYER) {
                player.sendActionBar(Component.text("올려 둔 제안은 " + MAX_OPEN_PER_PLAYER + "개까지예요", NamedTextColor.RED));
                return;
            }
            window.open(player, 0L, List.of(), new JsonArray());
            return;
        }
        SocialRepository.Offer offer = myOpenOffer(player, payload.get("id").getAsLong());
        if (offer != null) {
            window.open(player, offer.id(), decode(offer.give()), JsonParser.parseString(offer.want()).getAsJsonArray());
        }
    }

    private SocialRepository.Offer myOpenOffer(Player player, long id) throws SQLException {
        SocialRepository.Offer offer = repo().offer(id);
        if (offer == null || !offer.owner().equals(SocialService.key(player)) || !"open".equals(offer.status())) {
            player.sendActionBar(Component.text("이미 끝난 제안이에요", NamedTextColor.RED));
            return null;
        }
        return offer;
    }

    /**
     * Posts or changes the offer from the player's open window. want as {@link MarketWants#json} writes it; out: which of the offer's
     * current stacks to take back. The offer is stored first and the window emptied after, so a failed save
     * leaves every item in the window.
     */
    private void submit(Player player, JsonObject payload) throws SQLException {
        MarketWindow.Session session = window.session(player);
        if (session == null) {
            return;
        }
        String me = SocialService.key(player);
        SocialRepository.Offer offer = null;
        if (session.offerId() != 0L) {
            offer = myOpenOffer(player, session.offerId());
            if (offer == null) {
                closeToMine(player);
                return;
            }
        }
        List<ItemStack> give = new ArrayList<>();
        List<ItemStack> removed = new ArrayList<>();
        if (offer != null) {
            Set<Integer> out = new java.util.HashSet<>();
            array(payload, "out").forEach(element -> out.add(element.getAsInt()));
            List<ItemStack> current = decode(offer.give());
            for (int i = 0; i < current.size(); i++) {
                (out.contains(i) ? removed : give).add(current.get(i));
            }
        }
        List<ItemStack> added = session.added();
        if (added.stream().anyMatch(plugin::isMenuItemPublic)) {
            return;
        }
        give.addAll(added);
        List<MarketWants.Want> wants = wants(array(payload, "want"), offer);
        if (give.isEmpty() || wants.isEmpty()) {
            player.sendActionBar(Component.text("내놓는 물건과 원하는 물건을 하나 이상 넣어 주세요", NamedTextColor.RED));
            return;
        }
        if (give.size() > MAX_STACKS || wants.size() > MAX_STACKS) {
            return;
        }
        if (wants.stream().anyMatch(MarketWants.Want::unclear)) {
            player.sendActionBar(Component.text("물약, 화살, 인챈트 책은 어떤 종류인지 골라 주세요", NamedTextColor.RED));
            return;
        }
        String giveView = ItemCodec.views(give).toString();
        String want = MarketWants.json(wants, items::wears, items::name).toString();
        long now = System.currentTimeMillis();
        if (offer == null) {
            long id = repo().addOffer(me, encode(give), giveView, want, now);
            session.taken();
            log(() -> repo().logTrade("market", now, me, plugin.getTrackedPlayerName(player), giveView, null, null, want, "pending", null, "자유시장", id));
        } else {
            long id = offer.id();
            if (!repo().updateOffer(id, encode(give), giveView, want)) {
                return;
            }
            session.taken();
            social.give(me, removed, "market:edit");
            log(() -> repo().updateMarketLogItems(id, giveView, want));
        }
        closeToMine(player);
        SocialService.save(player);
        player.sendActionBar(Component.text(offer == null ? "제안을 올렸어요" : "제안을 수정했어요", NamedTextColor.GREEN));
    }

    private void closeToMine(Player player) {
        player.closeInventory();
        if (plugin.getMenuChannel() != null) {
            plugin.getMenuChannel().sendMenu(player, "trade:mine");
        }
    }

    /**
     * The wanted items the client sent: known ones, 1 to 64 of each. A larger count from before 0.10 stays
     * while it is left as it was.
     */
    private List<MarketWants.Want> wants(JsonArray sent, SocialRepository.Offer offer) {
        List<MarketWants.Want> before = offer == null ? List.of() : wanted(offer);
        List<MarketWants.Want> wants = new ArrayList<>();
        for (MarketWants.Want want : MarketWants.parse(sent)) {
            if (before.contains(want)) {
                wants.add(want);
            } else if (items.known(want)) {
                wants.add(new MarketWants.Want(want.id(), want.kind(), items.wears(want.id()) ? want.dur() : 100, Math.min(want.count(), MAX_WANT)));
            }
        }
        return wants;
    }

    private static List<MarketWants.Want> wanted(SocialRepository.Offer offer) {
        return MarketWants.parse(JsonParser.parseString(offer.want()).getAsJsonArray());
    }

    private interface Sql {
        void run() throws SQLException;
    }

    /** The trade log is a record only: when it fails the offer still stands. */
    private void log(Sql write) {
        try {
            write.run();
        } catch (SQLException exception) {
            plugin.getLogger().warning("Market log failed: " + exception.getMessage());
        }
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
        SocialService.save(player);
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
        List<MarketWants.Want> wants = wanted(offer);
        if (wants.stream().anyMatch(MarketWants.Want::unclear)) {
            player.sendActionBar(Component.text("종류가 적혀 있지 않은 옛 제안이라 거래할 수 없어요", NamedTextColor.RED));
            return;
        }
        if (!ItemCodec.has(player, wants)) {
            player.sendActionBar(Component.text("원하는 물건이 인벤토리에 다 있어야 해요 (종류와 내구도가 맞아야 하고, 인챈트된 장비는 안 돼요)", NamedTextColor.RED));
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
        SocialService.save(player);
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
        long version = repo().offersVersion();
        if (version != shownVersion) {
            shownOpen = null;
            shownMine.clear();
            shownVersion = version;
        }
        if (shownOpen == null) {
            shownOpen = shown(repo().offers("status = 'open'"));
        }
        List<Shown> myOffers = shownMine.get(me);
        if (myOffers == null) {
            myOffers = shown(repo().offers("owner = ? AND status != 'deleted'", me));
            shownMine.put(me, myOffers);
        }
        JsonArray market = new JsonArray();
        for (Shown shown : shownOpen) {
            SocialRepository.Offer offer = shown.offer();
            JsonObject row = offerJson(shown);
            boolean mine = offer.owner().equals(me);
            row.addProperty("who", mine ? "나" : friends.contains(offer.owner()) ? social.nameOf(offer.owner()) : "익명");
            row.addProperty("mine", mine);
            row.addProperty("friend", friends.contains(offer.owner()));
            market.add(row);
        }
        JsonArray mine = new JsonArray();
        for (Shown shown : myOffers) {
            SocialRepository.Offer offer = shown.offer();
            JsonObject row = offerJson(shown);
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

    private static List<Shown> shown(List<SocialRepository.Offer> offers) {
        return offers.stream().map(offer -> new Shown(offer, JsonParser.parseString(offer.giveView()).getAsJsonArray(),
            JsonParser.parseString(offer.want()).getAsJsonArray())).toList();
    }

    private static JsonObject offerJson(Shown shown) {
        SocialRepository.Offer offer = shown.offer();
        JsonObject row = new JsonObject();
        row.addProperty("id", offer.id());
        row.addProperty("status", offer.status());
        row.addProperty("at", offer.status().equals("done") ? offer.doneAt() : offer.createdAt());
        row.add("give", shown.give());
        row.add("want", shown.want());
        return row;
    }

    // ---------------------------------------------------------------- helpers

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
