package dev.shyunku.pyundlekit.social;

import com.google.gson.JsonObject;
import dev.shyunku.pyundlekit.PyundleKitPlugin;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.SkullMeta;
import org.bukkit.scheduler.BukkitTask;

/**
 * Face-to-face trades: a request, then a shared 6-row window where each side puts up to 3×3 stacks.
 * When both confirm, the swap happens 3 seconds later. Any change unconfirms both; a hit, leaving,
 * going over 16 blocks or closing the window cancels and returns everything.
 * Each side's own 3×3 in its window works like a vanilla container (pick up, place, split, shift-click,
 * drag, double-click, number keys, offhand swap); everything else in the window is locked. After every
 * allowed change the window's 3×3 is copied into the session's arrays, which are what gets swapped or
 * returned, and both windows are redrawn from them. Each side's items are also noted on the player, so a
 * server crash does not lose them.
 */
public final class TradeService implements Listener {
    public static final int RANGE = 16;
    private static final long REQUEST_MILLIS = 30_000L;
    private static final int[] MINE = {9, 10, 11, 18, 19, 20, 27, 28, 29};
    private static final int[] THEIRS = {15, 16, 17, 24, 25, 26, 33, 34, 35};
    private static final int CENTER = 22;
    private static final int MY_STATUS = 37;
    private static final int THEIR_STATUS = 43;
    private static final int[] CONFIRM = {45, 46, 47};
    private static final int[] CANCEL = {51, 52, 53};

    private final PyundleKitPlugin plugin;
    private final SocialService social;
    /** requester -> (target, expiry) */
    private final Map<UUID, Map.Entry<UUID, Long>> requests = new HashMap<>();
    private final Map<UUID, Session> sessions = new HashMap<>();

    public TradeService(PyundleKitPlugin plugin, SocialService social) {
        this.plugin = plugin;
        this.social = social;
    }

    public void start() {
        Bukkit.getScheduler().runTaskTimer(plugin, this::checkRange, 20L, 20L);
    }

    public boolean isTrading(Player player) {
        return sessions.containsKey(player.getUniqueId());
    }

    // ---------------------------------------------------------------- requests

    public void handle(Player player, JsonObject payload) {
        if ("accept".equals(SocialService.string(payload, "a"))) {
            // M on the request card
            Player requester;
            try {
                requester = Bukkit.getPlayer(UUID.fromString(SocialService.string(payload, "from")));
            } catch (IllegalArgumentException exception) {
                return;
            }
            if (requester == null) {
                player.sendActionBar(Component.text("거래 요청이 끝났어요", NamedTextColor.GRAY));
                return;
            }
            accept(player, requester);
            return;
        }
        if (!"request".equals(SocialService.string(payload, "a"))) {
            return;
        }
        Player target;
        try {
            target = Bukkit.getPlayer(UUID.fromString(SocialService.string(payload, "target")));
        } catch (IllegalArgumentException exception) {
            return;
        }
        request(player, target);
    }

    private void request(Player player, Player target) {
        if (target == null || target.equals(player)) {
            return;
        }
        if (!near(player, target)) {
            player.sendActionBar(Component.text(RANGE + "칸 안에 있는 사람과만 거래할 수 있어요", NamedTextColor.RED));
            return;
        }
        if (isTrading(player) || isTrading(target)) {
            player.sendActionBar(Component.text("이미 거래 중이에요", NamedTextColor.RED));
            return;
        }
        Map.Entry<UUID, Long> theirs = requests.get(target.getUniqueId());
        if (theirs != null && theirs.getKey().equals(player.getUniqueId()) && theirs.getValue() > System.currentTimeMillis()) {
            // They already asked me: asking back accepts.
            accept(player, target);
            return;
        }
        requests.put(player.getUniqueId(), Map.entry(target.getUniqueId(), System.currentTimeMillis() + REQUEST_MILLIS));
        player.sendActionBar(Component.text(name(target) + "님에게 거래 요청을 보냈어요", NamedTextColor.GREEN));
        if (plugin.getMenuChannel() != null) {
            JsonObject act = new JsonObject();
            act.addProperty("t", "trade");
            act.addProperty("a", "accept");
            act.addProperty("from", player.getUniqueId().toString());
            plugin.getMenuChannel().toast(target, "minecraft:emerald", name(player) + "님이 거래를 요청함",
                "메뉴 키나 채팅 [수락]으로 거래 시작", "trade", "수락", act);
        }
        target.sendMessage(Component.text()
            .append(Component.text("[거래] ", NamedTextColor.AQUA))
            .append(Component.text(name(player), NamedTextColor.GOLD))
            .append(Component.text("님이 거래를 요청했습니다. ", NamedTextColor.WHITE))
            .append(SocialService.button("[수락]", NamedTextColor.GREEN, audience -> accept(target, player)))
            .append(Component.text(" "))
            .append(SocialService.button("[거절]", NamedTextColor.RED, audience -> {
                requests.remove(player.getUniqueId());
                if (player.isOnline()) {
                    player.sendActionBar(Component.text(name(target) + "님이 거래를 거절했어요", NamedTextColor.GRAY));
                }
            }))
            .build());
    }

    /** accepter takes the request that requester sent. */
    private void accept(Player accepter, Player requester) {
        Map.Entry<UUID, Long> request = requests.get(requester.getUniqueId());
        if (request == null || !request.getKey().equals(accepter.getUniqueId()) || request.getValue() < System.currentTimeMillis()) {
            accepter.sendActionBar(Component.text("거래 요청이 끝났어요", NamedTextColor.GRAY));
            return;
        }
        requests.remove(requester.getUniqueId());
        if (!requester.isOnline() || !near(accepter, requester)) {
            accepter.sendActionBar(Component.text(RANGE + "칸 안에 있어야 거래할 수 있어요", NamedTextColor.RED));
            return;
        }
        if (isTrading(accepter) || isTrading(requester)) {
            return;
        }
        Session session = new Session(requester, accepter);
        sessions.put(requester.getUniqueId(), session);
        sessions.put(accepter.getUniqueId(), session);
        session.open();
    }

    // ---------------------------------------------------------------- session

    private final class Session implements InventoryHolder {
        final Side a;
        final Side b;
        BukkitTask countdown;
        int count;
        boolean changed;
        boolean over;

        Session(Player pa, Player pb) {
            a = new Side(pa);
            b = new Side(pb);
        }

        Side side(Player player) {
            return a.player.equals(player) ? a : b;
        }

        Side other(Side side) {
            return side == a ? b : a;
        }

        @Override
        public Inventory getInventory() {
            return a.view;
        }

        void open() {
            for (Side side : new Side[] {a, b}) {
                side.view = Bukkit.createInventory(this, 54, Component.text(name(other(side).player) + "와 거래"));
            }
            render();
            a.player.openInventory(a.view);
            b.player.openInventory(b.view);
        }

        void render() {
            // take any change still sitting in a window first, so redrawing never undoes or repeats it
            if (!over && pull()) {
                if (a.confirmed || b.confirmed || countdown != null) {
                    changed = true;
                }
                a.confirmed = false;
                b.confirmed = false;
                stopCountdown();
            }
            for (Side side : new Side[] {a, b}) {
                Side other = other(side);
                Inventory view = side.view;
                ItemStack filler = label(Material.GRAY_STAINED_GLASS_PANE, " ", null);
                for (int slot = 0; slot < 54; slot++) {
                    view.setItem(slot, filler);
                }
                view.setItem(1, head(side.player, "나"));
                view.setItem(7, head(other.player, name(other.player)));
                for (int i = 0; i < 9; i++) {
                    view.setItem(MINE[i], side.items[i]);
                    view.setItem(THEIRS[i], other.items[i]);
                }
                if (countdown != null) {
                    ItemStack clock = label(Material.CLOCK, count + "초 뒤 교환", NamedTextColor.GREEN);
                    clock.setAmount(Math.max(1, count));
                    view.setItem(CENTER, clock);
                } else {
                    view.setItem(CENTER, label(Material.PAPER, "⇄", null,
                        changed ? List.of(Component.text("바뀌어서 확정 풀림", NamedTextColor.RED)) : List.of(
                            Component.text("내 물건을 집어서 왼쪽 3×3에 놓으면 올라감", NamedTextColor.GRAY),
                            Component.text("쉬프트 클릭·드래그도 됨", NamedTextColor.GRAY))));
                }
                view.setItem(MY_STATUS, status(side.confirmed));
                view.setItem(THEIR_STATUS, status(other.confirmed));
                ItemStack confirm = side.confirmed
                    ? label(Material.LIME_CONCRETE, "확정함", NamedTextColor.GREEN, List.of(Component.text("누르면 확정을 풀어요", NamedTextColor.GRAY)))
                    : label(Material.LIME_STAINED_GLASS_PANE, "확정", NamedTextColor.GREEN, null);
                for (int slot : CONFIRM) {
                    view.setItem(slot, confirm);
                }
                ItemStack cancel = label(Material.RED_STAINED_GLASS_PANE, "취소", NamedTextColor.RED, null);
                for (int slot : CANCEL) {
                    view.setItem(slot, cancel);
                }
            }
        }

        /** Copies each window's own 3×3 into the arrays; true if anything changed. */
        boolean pull() {
            boolean changed = false;
            for (Side side : new Side[] {a, b}) {
                if (side.view == null) {
                    continue;
                }
                boolean mine = false;
                for (int i = 0; i < 9; i++) {
                    ItemStack now = side.view.getItem(MINE[i]);
                    if (now != null && now.getType().isAir()) {
                        now = null;
                    }
                    if (!java.util.Objects.equals(now, side.items[i])) {
                        side.items[i] = now == null ? null : now.clone();
                        mine = true;
                    }
                }
                if (mine) {
                    SocialService.inWindow(side.player, side.list());
                    changed = true;
                }
            }
            return changed;
        }

        /** After a click or drag went through: take the new 3×3s, unconfirm on change, redraw both. */
        void sync() {
            if (over) {
                return;
            }
            if (pull()) {
                unconfirm();
            }
            render();
            for (Side side : new Side[] {a, b}) {
                if (side.player.isOnline()) {
                    side.player.updateInventory();
                }
            }
        }

        void unconfirm() {
            if (a.confirmed || b.confirmed || countdown != null) {
                changed = true;
            }
            a.confirmed = false;
            b.confirmed = false;
            stopCountdown();
        }

        void stopCountdown() {
            if (countdown != null) {
                countdown.cancel();
                countdown = null;
            }
        }

        void confirm(Side side) {
            side.confirmed = !side.confirmed;
            if (side.confirmed) {
                changed = false;
            }
            stopCountdown();
            if (a.confirmed && b.confirmed) {
                count = 3;
                countdown = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
                    count--;
                    if (count <= 0) {
                        stopCountdown();
                        finish();
                    } else {
                        render();
                    }
                }, 20L, 20L);
            }
            render();
        }

        void finish() {
            if (over) {
                return;
            }
            if (pull()) {
                // something moved in the last tick: no swap, both confirm again
                unconfirm();
                render();
                return;
            }
            if (!near(a.player, b.player)) {
                cancel("16칸 벗어남", null);
                return;
            }
            over = true;
            List<ItemStack> toB = a.list();
            List<ItemStack> toA = b.list();
            end();
            int boxedA = social.give(key(a.player), toA, "direct:" + name(b.player));
            int boxedB = social.give(key(b.player), toB, "direct:" + name(a.player));
            closeBoth();
            SocialService.save(a.player);
            SocialService.save(b.player);
            done(a.player, b.player, toA, boxedA);
            done(b.player, a.player, toB, boxedB);
            log("done", null, toB, toA);
            for (Side side : new Side[] {a, b}) {
                if (plugin.getAchievementService() != null) {
                    plugin.getAchievementService().addStat(side.player, "direct_trade", 1L);
                }
            }
        }

        void cancel(String reason, String shortReason) {
            if (over) {
                return;
            }
            pull();
            over = true;
            List<ItemStack> backA = a.list();
            List<ItemStack> backB = b.list();
            end();
            social.give(key(a.player), backA, "direct:return");
            social.give(key(b.player), backB, "direct:return");
            closeBoth();
            for (Side side : new Side[] {a, b}) {
                int back = side == a ? backA.size() : backB.size();
                if (back > 0) {
                    SocialService.save(side.player);
                }
                if (side.player.isOnline()) {
                    side.player.sendMessage(Component.text()
                        .append(Component.text("[거래] ", NamedTextColor.AQUA))
                        .append(Component.text(name(other(side).player) + "님과의 거래가 취소됐습니다: " + reason
                            + (back > 0 ? ". 올린 물건 " + back + "개 묶음을 돌려받았습니다." : "."), NamedTextColor.WHITE))
                        .build());
                }
            }
            if (!backA.isEmpty() || !backB.isEmpty()) {
                log("failed", shortReason == null ? reason : shortReason, backA, backB);
            }
        }

        void end() {
            stopCountdown();
            sessions.remove(a.player.getUniqueId());
            sessions.remove(b.player.getUniqueId());
            for (Side side : new Side[] {a, b}) {
                for (int i = 0; i < 9; i++) {
                    side.items[i] = null;
                    if (side.view != null) {
                        // the arrays were handed out; nothing may stay in the window to be taken again
                        side.view.setItem(MINE[i], null);
                    }
                }
                SocialService.inWindow(side.player, List.of());
            }
        }

        void closeBoth() {
            for (Side side : new Side[] {a, b}) {
                if (side.player.isOnline() && side.player.getOpenInventory().getTopInventory().getHolder() == this) {
                    side.player.closeInventory();
                }
            }
        }

        void log(String result, String reason, List<ItemStack> aItems, List<ItemStack> bItems) {
            Location at = a.player.getLocation();
            String where = SocialService.worldLabel(at.getWorld()) + " " + at.getBlockX() + ", " + at.getBlockY() + ", " + at.getBlockZ();
            try {
                social.repository().logTrade("direct", System.currentTimeMillis(), key(a.player), name(a.player),
                    ItemCodec.views(aItems).toString(), key(b.player), name(b.player), ItemCodec.views(bItems).toString(),
                    result, reason, where, null);
            } catch (SQLException exception) {
                plugin.getLogger().warning("Trade log failed: " + exception.getMessage());
            }
        }
    }

    private static final class Side {
        final Player player;
        final ItemStack[] items = new ItemStack[9];
        Inventory view;
        boolean confirmed;

        Side(Player player) {
            this.player = player;
        }

        List<ItemStack> list() {
            List<ItemStack> list = new ArrayList<>();
            for (ItemStack item : items) {
                if (item != null) {
                    list.add(item);
                }
            }
            return list;
        }
    }

    private void done(Player player, Player other, List<ItemStack> got, int boxed) {
        if (!player.isOnline()) {
            return;
        }
        String text = got.isEmpty() ? "거래 완료" : boxed > 0
            ? "거래 완료. 인벤토리가 꽉 차서 " + boxed + "개 묶음은 받을 물건함으로 갔어요. 빈칸이 생기면 자동으로 들어와요"
            : "거래 완료. 받은 물건이 인벤토리에 들어왔어요";
        player.sendMessage(Component.text()
            .append(Component.text("[거래] ", NamedTextColor.AQUA))
            .append(Component.text(name(other) + "님과 " + text, NamedTextColor.GREEN)).build());
    }

    // ---------------------------------------------------------------- events

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onClick(InventoryClickEvent event) {
        if (!(event.getView().getTopInventory().getHolder() instanceof Session session) || !(event.getWhoClicked() instanceof Player player)) {
            return;
        }
        if (session.over) {
            event.setCancelled(true);
            return;
        }
        Side side = session.side(player);
        int raw = event.getRawSlot();
        for (int slot : CONFIRM) {
            if (slot == raw) {
                event.setCancelled(true);
                session.confirm(side);
                return;
            }
        }
        for (int slot : CANCEL) {
            if (slot == raw) {
                event.setCancelled(true);
                session.cancel(name(player) + "님이 취소함", "취소");
                return;
            }
        }
        boolean mine = isMine(raw);
        boolean bottom = raw >= 54;
        boolean outside = raw < 0;
        if (event.isCancelled()) {
            // another guard (the menu item) already refused it
            return;
        }
        switch (event.getClick()) {
            case LEFT, RIGHT -> {
                if (!mine && !bottom && !outside) {
                    event.setCancelled(true);
                    return;
                }
            }
            case SHIFT_LEFT, SHIFT_RIGHT -> {
                if (bottom) {
                    // vanilla would also fill the partner's empty slots; put it into my 3×3 only
                    event.setCancelled(true);
                    moveUp(player, side, event.getSlot(), event.getClickedInventory());
                } else if (!mine) {
                    event.setCancelled(true);
                    return;
                }
            }
            case DOUBLE_CLICK -> {
                // vanilla would collect from the partner's 3×3 and the locked slots too
                event.setCancelled(true);
                if (mine || bottom) {
                    collect(player, side, event.getView());
                }
            }
            case NUMBER_KEY, SWAP_OFFHAND -> {
                if (!mine && !bottom) {
                    event.setCancelled(true);
                    return;
                }
            }
            case DROP, CONTROL_DROP -> {
                if (!bottom) {
                    // items in the trade can't leave it by dropping
                    event.setCancelled(true);
                    return;
                }
            }
            case WINDOW_BORDER_LEFT, WINDOW_BORDER_RIGHT -> {
                // throwing the cursor stack out is fine: it is already off the 3×3
            }
            default -> {
                event.setCancelled(true);
                return;
            }
        }
        Bukkit.getScheduler().runTask(plugin, session::sync);
    }

    private static boolean isMine(int raw) {
        for (int slot : MINE) {
            if (slot == raw) {
                return true;
            }
        }
        return false;
    }

    /** Shift-click from my inventory: merge into my 3×3, then fill its first empty slot. */
    private void moveUp(Player player, Side side, int slot, Inventory clicked) {
        if (clicked != player.getInventory()) {
            return;
        }
        ItemStack stack = clicked.getItem(slot);
        if (stack == null || stack.getType().isAir() || isMenuItem(stack)) {
            return;
        }
        ItemStack left = stack.clone();
        for (int raw : MINE) {
            ItemStack there = side.view.getItem(raw);
            if (there != null && there.isSimilar(left) && there.getAmount() < there.getMaxStackSize()) {
                int move = Math.min(left.getAmount(), there.getMaxStackSize() - there.getAmount());
                there.setAmount(there.getAmount() + move);
                side.view.setItem(raw, there);
                left.setAmount(left.getAmount() - move);
                if (left.getAmount() == 0) {
                    break;
                }
            }
        }
        if (left.getAmount() > 0) {
            for (int raw : MINE) {
                ItemStack there = side.view.getItem(raw);
                if (there == null || there.getType().isAir()) {
                    side.view.setItem(raw, left);
                    left = null;
                    break;
                }
            }
        }
        if (left != null && left.getAmount() > 0 && left.getAmount() == stack.getAmount()) {
            player.sendActionBar(Component.text("9칸이 다 찼어요", NamedTextColor.RED));
        }
        clicked.setItem(slot, left == null || left.getAmount() == 0 ? null : left);
    }

    /** Double-click: fill the cursor from my 3×3 and my inventory only. */
    private void collect(Player player, Side side, org.bukkit.inventory.InventoryView view) {
        ItemStack cursor = view.getCursor();
        if (cursor == null || cursor.getType().isAir() || isMenuItem(cursor)) {
            return;
        }
        int max = cursor.getMaxStackSize();
        ItemStack[] storage = player.getInventory().getStorageContents();
        for (int pass = 0; pass < 2 && cursor.getAmount() < max; pass++) {
            for (int raw : MINE) {
                cursor = take(cursor, max, side.view, raw, pass == 0);
            }
            for (int slot = 0; slot < storage.length; slot++) {
                if (!isMenuItem(player.getInventory().getItem(slot))) {
                    cursor = take(cursor, max, player.getInventory(), slot, pass == 0);
                }
            }
        }
        view.setCursor(cursor);
    }

    /** Vanilla takes partial stacks first, then full ones. */
    private static ItemStack take(ItemStack cursor, int max, Inventory from, int slot, boolean partialOnly) {
        ItemStack there = from.getItem(slot);
        if (cursor.getAmount() >= max || there == null || !there.isSimilar(cursor)
            || partialOnly && there.getAmount() >= there.getMaxStackSize()) {
            return cursor;
        }
        int move = Math.min(there.getAmount(), max - cursor.getAmount());
        cursor.setAmount(cursor.getAmount() + move);
        there.setAmount(there.getAmount() - move);
        from.setItem(slot, there.getAmount() == 0 ? null : there);
        return cursor;
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onDrag(InventoryDragEvent event) {
        if (!(event.getView().getTopInventory().getHolder() instanceof Session session)) {
            return;
        }
        if (session.over) {
            event.setCancelled(true);
            return;
        }
        for (int raw : event.getRawSlots()) {
            if (raw < 54 && !isMine(raw)) {
                event.setCancelled(true);
                return;
            }
        }
        if (!event.isCancelled()) {
            Bukkit.getScheduler().runTask(plugin, session::sync);
        }
    }

    @EventHandler
    public void onClose(InventoryCloseEvent event) {
        if (event.getInventory().getHolder() instanceof Session session && !session.over) {
            session.cancel(name((Player) event.getPlayer()) + "님이 거래창을 닫음", "창 닫음");
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onDamage(EntityDamageEvent event) {
        if (event.getEntity() instanceof Player player) {
            Session session = sessions.get(player.getUniqueId());
            if (session != null) {
                session.cancel(name(player) + "님이 공격받음", "공격받음");
                player.sendActionBar(Component.text("공격받아서 거래를 멈췄어요. 올린 물건은 각자에게 돌려줬어요", NamedTextColor.RED));
            }
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        requests.remove(event.getPlayer().getUniqueId());
        Session session = sessions.get(event.getPlayer().getUniqueId());
        if (session != null) {
            session.cancel(name(event.getPlayer()) + "님이 나감", "나감");
        }
    }

    @EventHandler
    public void onDeath(PlayerDeathEvent event) {
        Session session = sessions.get(event.getPlayer().getUniqueId());
        if (session != null) {
            session.cancel(name(event.getPlayer()) + "님이 죽음", "죽음");
        }
    }

    @EventHandler
    public void onWorld(PlayerChangedWorldEvent event) {
        Session session = sessions.get(event.getPlayer().getUniqueId());
        if (session != null) {
            session.cancel(RANGE + "칸 벗어남", RANGE + "칸 벗어남");
        }
    }

    private void checkRange() {
        for (Session session : new ArrayList<>(new java.util.HashSet<>(sessions.values()))) {
            if (!near(session.a.player, session.b.player)) {
                session.cancel(RANGE + "칸 벗어남", RANGE + "칸 벗어남");
            }
        }
        long now = System.currentTimeMillis();
        requests.values().removeIf(entry -> entry.getValue() < now);
    }

    /** Server stop: give everything back. */
    public void shutdown() {
        for (Session session : new ArrayList<>(new java.util.HashSet<>(sessions.values()))) {
            session.cancel("서버가 꺼짐", "서버 종료");
        }
    }

    // ---------------------------------------------------------------- helpers

    private static boolean near(Player a, Player b) {
        return a.isOnline() && b.isOnline() && a.getWorld().equals(b.getWorld())
            && a.getLocation().distanceSquared(b.getLocation()) <= RANGE * RANGE;
    }

    private String name(Player player) {
        return plugin.getTrackedPlayerName(player);
    }

    private static String key(Player player) {
        return SocialService.key(player);
    }

    private boolean isMenuItem(ItemStack stack) {
        return plugin.isMenuItemPublic(stack);
    }

    private static ItemStack status(boolean confirmed) {
        return confirmed ? label(Material.LIME_DYE, "확정 ✓", NamedTextColor.GREEN, null)
            : label(Material.GRAY_DYE, "고르는 중", NamedTextColor.GRAY, null);
    }

    private static ItemStack head(Player player, String title) {
        ItemStack head = new ItemStack(Material.PLAYER_HEAD);
        SkullMeta meta = (SkullMeta) head.getItemMeta();
        meta.setOwningPlayer(player);
        meta.displayName(Component.text(title, NamedTextColor.WHITE).decoration(TextDecoration.ITALIC, false));
        head.setItemMeta(meta);
        return head;
    }

    private static ItemStack label(Material material, String text, NamedTextColor color) {
        return label(material, text, color, null);
    }

    private static ItemStack label(Material material, String text, NamedTextColor color, List<Component> lore) {
        ItemStack item = new ItemStack(material);
        ItemMeta meta = item.getItemMeta();
        meta.displayName(Component.text(text, color == null ? NamedTextColor.WHITE : color).decoration(TextDecoration.ITALIC, false));
        if (lore != null) {
            meta.lore(lore.stream().map(line -> line.decoration(TextDecoration.ITALIC, false)).toList());
        }
        meta.setHideTooltip(" ".equals(text));
        item.setItemMeta(meta);
        return item;
    }
}
