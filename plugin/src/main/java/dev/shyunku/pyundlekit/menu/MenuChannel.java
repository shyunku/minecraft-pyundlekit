package dev.shyunku.pyundlekit.menu;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import dev.shyunku.pyundlekit.AppConstants;
import dev.shyunku.pyundlekit.OfflineMembers;
import dev.shyunku.pyundlekit.PyundleKitPlugin;
import dev.shyunku.pyundlekit.UpdateNotes;
import dev.shyunku.pyundlekit.achievement.AchievementDef;
import dev.shyunku.pyundlekit.achievement.AchievementDefs;
import dev.shyunku.pyundlekit.achievement.AchievementIcons;
import dev.shyunku.pyundlekit.achievement.AchievementOrder;
import dev.shyunku.pyundlekit.achievement.AchievementRepository;
import dev.shyunku.pyundlekit.achievement.LeaderboardEntry;
import dev.shyunku.pyundlekit.achievement.PlayerAchievementProfile;
import dev.shyunku.pyundlekit.achievement.UnlockedAchievementEntry;
import dev.shyunku.pyundlekit.achievement.VisibleAchievementEntry;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Difficulty;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.entity.Player;
import org.bukkit.plugin.messaging.PluginMessageListener;

/**
 * Talks to the Pyundle client mod over the "pyundle:main" plugin channel.
 * Every message is a JSON object, framed like Minecraft's string codec
 * (VarInt byte length followed by UTF-8 bytes).
 */
public final class MenuChannel implements PluginMessageListener {
    public static final String CHANNEL = "pyundle:main";
    private static final int MAX_INCOMING_BYTES = 32 * 1024;
    private static final DateTimeFormatter DATE_FORMAT = DateTimeFormatter.ofPattern("yyyy.MM.dd");

    private final PyundleKitPlugin plugin;
    private final AchievementRepository repository;
    private final ZoneId zoneId;
    private final Gson gson = new Gson();
    private final Map<UUID, String> modVersions = new ConcurrentHashMap<>();
    /** Per-player client settings from the menu's settings tab (missing key = on). */
    private final Map<UUID, Map<String, Boolean>> prefs = new ConcurrentHashMap<>();

    /** Client version that reports its menu open/closed and takes live refreshes. */
    private static final String LIVE_MENU_VERSION = "0.4.1";
    /** Coalesces live refreshes: at most one per player in this window. */
    private static final long LIVE_REFRESH_TICKS = 8L;
    /** Players with a live-capable client whose menu is on screen right now. */
    private final java.util.Set<UUID> menuOpen = ConcurrentHashMap.newKeySet();
    private final java.util.Set<UUID> menuDirty = ConcurrentHashMap.newKeySet();
    private final java.util.concurrent.atomic.AtomicBoolean refreshScheduled = new java.util.concurrent.atomic.AtomicBoolean();

    public MenuChannel(PyundleKitPlugin plugin, AchievementRepository repository, ZoneId zoneId) {
        this.plugin = plugin;
        this.repository = repository;
        this.zoneId = zoneId;
    }

    /** Open menus are refreshed this often anyway, for what changes without an event (play time, stats). */
    static final long PERIODIC_REFRESH_TICKS = 20L * 20;

    public void register() {
        Bukkit.getMessenger().registerIncomingPluginChannel(plugin, CHANNEL, this);
        Bukkit.getMessenger().registerOutgoingPluginChannel(plugin, CHANNEL);
        Bukkit.getScheduler().runTaskTimer(plugin, this::menuChangedForAll, PERIODIC_REFRESH_TICKS, PERIODIC_REFRESH_TICKS);
    }

    public boolean hasMod(Player player) {
        return modVersions.containsKey(player.getUniqueId());
    }

    public void forget(Player player) {
        modVersions.remove(player.getUniqueId());
        menuOpen.remove(player.getUniqueId());
        menuDirty.remove(player.getUniqueId());
        prefs.remove(player.getUniqueId());
    }

    private boolean liveMenu(Player player) {
        String version = modVersions.get(player.getUniqueId());
        return version != null && compareVersions(version, LIVE_MENU_VERSION) >= 0;
    }

    /**
     * Something this player's open menu shows has changed (friends, offers, inbox, alerts...): refresh it
     * shortly, keeping its tab, scroll and typed text. Clients before 0.4.1 refresh on reopen only.
     */
    public void menuChanged(Player player) {
        if (player != null && menuOpen.contains(player.getUniqueId())) {
            menuDirty.add(player.getUniqueId());
            scheduleLiveRefresh();
        }
    }

    /** Something every open menu may show has changed (online list, free market, reputation). */
    public void menuChangedForAll() {
        if (!menuOpen.isEmpty()) {
            menuDirty.addAll(menuOpen);
            scheduleLiveRefresh();
        }
    }

    private void scheduleLiveRefresh() {
        if (!refreshScheduled.compareAndSet(false, true)) {
            return;
        }
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            refreshScheduled.set(false);
            // one player a tick: a menu takes a few milliseconds to make
            java.util.Iterator<UUID> due = List.copyOf(menuDirty).iterator();
            Bukkit.getScheduler().runTaskTimer(plugin, task -> {
                while (due.hasNext()) {
                    UUID id = due.next();
                    Player player = Bukkit.getPlayer(id);
                    if (menuDirty.remove(id) && player != null && player.isOnline() && menuOpen.contains(id)) {
                        sendMenu(player, null, true);
                        return;
                    }
                }
                task.cancel();
            }, 0L, 1L);
        }, LIVE_REFRESH_TICKS);
    }

    /** Whether the player's client settings allow this (netherStar, achievement, share, joinQuit). */
    public boolean wants(Player player, String key) {
        Map<String, Boolean> values = prefs.get(player.getUniqueId());
        return values == null || values.getOrDefault(key, true);
    }

    /** Whether the client shows my own unlocks itself (0.4.1+ says so in its prefs); older clients get chat. */
    public boolean showsAchievementToast(Player player) {
        Map<String, Boolean> values = prefs.get(player.getUniqueId());
        return values != null && Boolean.TRUE.equals(values.get("achievementToast"));
    }

    private void handlePrefs(Player player, JsonObject payload) {
        Map<String, Boolean> values = new HashMap<>();
        for (String key : List.of("netherStar", "achievement", "achievementToast", "share", "joinQuit", "navArrive")) {
            if (payload.has(key) && payload.get(key).isJsonPrimitive()) {
                values.put(key, payload.get(key).getAsBoolean());
            }
        }
        prefs.put(player.getUniqueId(), values);
    }

    /** Kicks the player if the client mod has not said hello within the grace period. */
    public void scheduleModCheck(Player player) {
        if (!plugin.getConfig().getBoolean("clientMod.required", true)) {
            return;
        }

        long graceTicks = 20L * Math.max(3, plugin.getConfig().getInt("clientMod.graceSeconds", 10));
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (!player.isOnline() || hasMod(player)) {
                return;
            }

            String message = plugin.getConfig().getString(
                "clientMod.kickMessage",
                "편들 서버는 전용 모드팩이 필요합니다.\n디스코드 공지의 모드팩을 설치하고 다시 접속해 주세요."
            );
            player.kick(Component.text(message, NamedTextColor.YELLOW));
        }, graceTicks);
    }

    /** Old mods lack features the server relies on (e.g. the thirst HUD), so they are turned away. */
    private void kickIfOutdated(Player player, String version) {
        if (!plugin.getConfig().getBoolean("clientMod.required", true)) {
            return;
        }
        String minVersion = plugin.getConfig().getString("clientMod.minVersion", "0.4.0");
        if (minVersion == null || minVersion.isBlank() || compareVersions(version, minVersion) >= 0) {
            return;
        }
        String message = plugin.getConfig().getString(
            "clientMod.outdatedMessage",
            "편들 모드가 예전 버전이라 접속할 수 없습니다. (필요한 버전: {min} 이상)\n예전에 받은 설치기를 다시 실행하면 자동으로 업데이트됩니다.\n설치기가 없다면 위키(mc-pyundle.shyunku.com)에서 '다운로드'로 새로 받으세요."
        ).replace("{version}", version).replace("{min}", shortVersion(minVersion));
        plugin.getLogger().info(player.getName() + " kicked: client mod " + version + " is older than " + minVersion);
        // The hello arrives while the join is still settling; kicking right away drops the
        // connection before the client can show the reason, so wait a moment.
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (player.isOnline()) {
                // 0.6+ mods start the kit the player installed with when this arrives before the kick.
                // Sent here, not with the hello: by now the client has registered the channel. The client
                // drops packets still queued when the connection closes, so the kick waits a little more.
                JsonObject update = new JsonObject();
                update.addProperty("t", "update");
                update.addProperty("min", minVersion);
                send(player, update);
                Bukkit.getScheduler().runTaskLater(plugin, () -> {
                    if (player.isOnline()) {
                        player.kick(Component.text(message, NamedTextColor.YELLOW));
                    }
                }, 10L);
            }
        }, 20L);
    }

    /** 0.6.0 shows as 0.6: releases only count up the second number. */
    static String shortVersion(String version) {
        return version.trim().replaceFirst("^(\\d+\\.\\d+)\\.0$", "$1");
    }

    /** Compares dotted numeric versions; anything unparsable counts as oldest. */
    static int compareVersions(String a, String b) {
        int[] left = versionParts(a);
        int[] right = versionParts(b);
        for (int i = 0; i < Math.max(left.length, right.length); i++) {
            int l = i < left.length ? left[i] : 0;
            int r = i < right.length ? right[i] : 0;
            if (l != r) {
                return Integer.compare(l, r);
            }
        }
        return 0;
    }

    private static int[] versionParts(String version) {
        if (version == null) {
            return new int[] {-1};
        }
        String core = version.trim().split("[-+ ]", 2)[0];
        String[] pieces = core.split("\\.");
        int[] parts = new int[pieces.length];
        for (int i = 0; i < pieces.length; i++) {
            try {
                parts[i] = Integer.parseInt(pieces[i]);
            } catch (NumberFormatException exception) {
                return new int[] {-1};
            }
        }
        return parts;
    }

    @Override
    public void onPluginMessageReceived(String channel, Player player, byte[] message) {
        if (!CHANNEL.equals(channel) || message.length > MAX_INCOMING_BYTES) {
            return;
        }

        JsonObject payload;
        try {
            payload = gson.fromJson(decode(message), JsonObject.class);
        } catch (RuntimeException exception) {
            plugin.getLogger().warning("Bad menu payload from " + player.getName() + ": " + exception.getMessage());
            return;
        }
        if (payload == null || !payload.has("t")) {
            return;
        }

        switch (payload.get("t").getAsString()) {
            case "hello" -> {
                String version = payload.has("v") ? payload.get("v").getAsString() : "?";
                modVersions.put(player.getUniqueId(), version);
                plugin.getLogger().info(player.getName() + " joined with client mod " + version);
                kickIfOutdated(player, version);
            }
            case "open" -> sendMenu(player, payload.has("tab") ? payload.get("tab").getAsString() : null);
            case "menuState" -> {
                if (payload.has("open") && payload.get("open").getAsBoolean() && liveMenu(player)) {
                    menuOpen.add(player.getUniqueId());
                } else {
                    menuOpen.remove(player.getUniqueId());
                    menuDirty.remove(player.getUniqueId());
                }
            }
            case "share" -> handleShare(player, payload);
            case "admin" -> handleAdmin(player, payload);
            case "friend", "vote", "hide", "wp", "trade", "market", "inbox" -> handleSocial(player, payload);
            case "prefs" -> handlePrefs(player, payload);
            case "title" -> {
                if (plugin.getTitleService() != null && plugin.isRegisteredPlayer(player)) {
                    plugin.getTitleService().handle(player, payload);
                    sendMenu(player, null, true);
                }
            }
            case "arena" -> {
                if (plugin.getBossService() != null) {
                    plugin.getBossService().answerEntry(player, payload);
                }
            }
            case "arenaLeave" -> {
                if (plugin.getBossService() != null) {
                    plugin.getBossService().leaveArena(player, payload.has("confirm") && payload.get("confirm").getAsBoolean());
                }
            }
            case "party" -> {
                if (plugin.getPartyService() != null && plugin.isRegisteredPlayer(player)) {
                    plugin.getPartyService().handleMenu(player, payload);
                    menuChangedForAll();
                    sendMenu(player, "party", true);
                    menuDirty.remove(player.getUniqueId());
                }
            }
            case "ping" -> {
                // no menu refresh: pings are frequent and change nothing in the menu
                if (plugin.getSocialService() != null && plugin.isRegisteredPlayer(player)) {
                    plugin.getSocialService().handlePing(player, payload);
                }
            }
            case "gun" -> {
                if (plugin.getGunService() != null) {
                    plugin.getGunService().handle(player, payload);
                }
            }
            case "drink" -> {
                if (plugin.getThirstService() != null) {
                    plugin.getThirstService().tryHandDrink(player);
                }
            }
            default -> {
            }
        }
    }

    /** Opens (or refreshes) the menu on the client with a fresh snapshot. */
    public void sendMenu(Player player, String tab) {
        sendMenu(player, tab, false);
    }

    /** quiet: only refresh a menu that is still open, keeping its tab and scroll. */
    public void sendMenu(Player player, String tab, boolean quiet) {
        if (!hasMod(player)) {
            player.sendMessage(Component.text("편들 메뉴는 전용 모드가 있어야 열립니다.", NamedTextColor.GRAY));
            return;
        }

        try {
            JsonObject snapshot = buildSnapshot(player);
            snapshot.addProperty("t", "menu");
            if (tab != null) {
                snapshot.addProperty("tab", tab);
            }
            if (quiet) {
                snapshot.addProperty("quiet", true);
            }
            send(player, snapshot);
        } catch (SQLException exception) {
            plugin.getLogger().warning("Failed to build menu for " + player.getName() + ": " + exception.getMessage());
            player.sendMessage(Component.text("메뉴를 불러오지 못했습니다.", NamedTextColor.RED));
        }
    }

    /** Sends the thirst value for the HUD (-1 hides it). Returns false when the player has no mod. */
    /** relief: seconds left of the starter half drain ("갈증 완화"), counted down by the client while in survival. */
    public boolean sendThirst(Player player, int thirst, int relief) {
        if (!hasMod(player)) {
            return false;
        }
        JsonObject payload = new JsonObject();
        payload.addProperty("t", "thirst");
        payload.addProperty("v", thirst);
        payload.addProperty("r", Math.max(0, relief));
        send(player, payload);
        return true;
    }

    /** 0.4.0 social actions; the menu is refreshed afterwards when the request asks for it. */
    private void handleSocial(Player player, JsonObject payload) {
        var social = plugin.getSocialService();
        if (social == null || !plugin.isRegisteredPlayer(player)) {
            return;
        }
        switch (payload.get("t").getAsString()) {
            case "friend" -> social.handleFriend(player, payload);
            case "vote" -> social.handleVote(player, payload);
            case "hide" -> social.handleHide(player, payload);
            case "wp" -> social.handleWaypoint(player, payload);
            case "trade" -> plugin.getTradeService().handle(player, payload);
            case "market" -> plugin.getMarketService().handle(player, payload);
            case "inbox" -> social.deliverInbox(player, true);
            default -> {
            }
        }
        // the actor gets the result right away; other open menus (offers, friends, reputation) follow
        menuChangedForAll();
        if (payload.has("refresh")) {
            sendMenu(player, payload.get("refresh").getAsString(), true);
            menuDirty.remove(player.getUniqueId());
        }
    }

    /** Sends a payload as is (used for the live people push). */
    /**
     * A notification card for 0.4.0 clients (bottom right, 8 s, M opens the tab). The chat line is
     * sent separately by the caller, so players without the mod still see it.
     */
    public void toast(Player player, String icon, String title, String body, String tab) {
        toast(player, icon, title, body, tab, null, null);
    }

    /** A card whose M does {@code act} (sent back by the client as is) and whose keycap reads {@code key}. */
    public void toast(Player player, String icon, String title, String body, String tab, String key, JsonObject act) {
        if (player == null || !hasMod(player)) {
            return;
        }
        JsonObject payload = new JsonObject();
        payload.addProperty("t", "toast");
        payload.addProperty("icon", icon);
        payload.addProperty("a", title);
        payload.addProperty("b", body);
        payload.addProperty("tab", tab);
        if (key != null) {
            payload.addProperty("key", key);
        }
        if (act != null) {
            payload.add("act", act);
        }
        send(player, payload);
        menuChanged(player);
    }

    public void sendRaw(Player player, JsonObject payload) {
        send(player, payload);
    }

    private void send(Player player, JsonObject payload) {
        if (!plugin.isEnabled()) {
            return; // the server stops: Bukkit refuses messages, and an error here would skip the rest of the shutdown
        }
        player.sendPluginMessage(plugin, CHANNEL, encode(gson.toJson(payload)));
    }

    private JsonObject buildSnapshot(Player player) throws SQLException {
        String playerKey = plugin.getPlayerKey(player);
        Map<String, Long> stats = repository.getStats(playerKey);
        // Points and ranking are shown only inside the menu, never on the game screen.
        List<LeaderboardEntry> ranking = repository.getAllLeaderboardEntries();
        Map<String, LeaderboardEntry> board = new HashMap<>();
        for (LeaderboardEntry entry : ranking) {
            board.put(entry.playerKey(), entry);
        }

        JsonObject root = new JsonObject();
        root.addProperty("version", AppConstants.VERSION);
        root.addProperty("admin", plugin.isAdminPlayer(player));
        root.add("me", buildMe(player, playerKey, board.get(playerKey), stats));
        root.addProperty("notice", plugin.getConfig().getString("menu.notice", ""));
        Map<String, UnlockedAchievementEntry> unlocked = new HashMap<>();
        for (UnlockedAchievementEntry entry : repository.getUnlockedAchievements(playerKey)) {
            unlocked.put(entry.achievementId(), entry);
        }
        root.add("achievements", buildAchievements(playerKey, unlocked, stats));
        if (plugin.getTitleService() != null) {
            root.add("titles", plugin.getTitleService().buildSnapshot(player, unlocked.keySet()));
        }
        root.add("stats", buildStats(player, playerKey, stats));
        root.add("online", buildOnline(board));
        root.add("ranking", buildRanking(ranking));
        if (plugin.getSocialService() != null) {
            root.add("social", plugin.getSocialService().buildSnapshot(player));
            root.add("market", plugin.getMarketService().buildSnapshot(player));
            if (plugin.getPartyService() != null) {
                // inside social: the mod reads social.party (#64)
                root.getAsJsonObject("social").add("party", plugin.getPartyService().buildSnapshot(player,
                    plugin.getSocialService().repository().friends(player.getUniqueId().toString())));
            }
        }
        root.add("updates", buildUpdates());
        root.add("rules", stringArray(plugin.getConfig().getStringList("menu.rules")));
        root.add("intro", stringArray(plugin.getConfig().getStringList("menu.intro")));
        root.add("server", buildServer(player));
        return root;
    }

    private JsonObject buildMe(Player player, String playerKey, LeaderboardEntry entry, Map<String, Long> stats) throws SQLException {
        JsonObject me = new JsonObject();
        me.addProperty("name", plugin.getTrackedPlayerName(player));
        me.addProperty("profile", player.getName());
        me.addProperty("uuid", player.getUniqueId().toString());
        me.addProperty("rank", entry == null ? 0 : entry.rank());
        me.addProperty("score", entry == null ? 0 : entry.score());
        me.addProperty("unlocked", repository.getUnlockedCount(playerKey));
        me.addProperty("total", AchievementDefs.getUnlockableCount());
        me.addProperty("playtimeMinutes", stats.getOrDefault("playtime", 0L) / 60L);
        me.addProperty("world", worldLabel(player.getWorld()));

        JsonArray recent = new JsonArray();
        for (UnlockedAchievementEntry unlocked : repository.getUnlockedAchievements(playerKey).stream().limit(3).toList()) {
            JsonObject item = new JsonObject();
            item.addProperty("name", unlocked.achievementName());
            item.addProperty("points", unlocked.awardedPoints());
            recent.add(item);
        }
        me.add("recent", recent);
        return me;
    }

    /**
     * Every achievement as a tile. Unlocked ones show their name, points, unlock order and date;
     * locked ones that someone on the server already found show their name;
     * the rest stay hidden ("???"), as on the original server.
     */
    private JsonArray buildAchievements(String playerKey, Map<String, UnlockedAchievementEntry> unlocked, Map<String, Long> stats) throws SQLException {
        Set<String> discovered = new HashSet<>();
        for (VisibleAchievementEntry entry : repository.getVisibleLockedAchievements(playerKey)) {
            discovered.add(entry.achievementId());
        }

        JsonArray array = new JsonArray();
        for (AchievementDef definition : AchievementOrder.sort(AchievementDefs.DEFS.values(), unlocked)) {
            if (AchievementDefs.ALL_ACHIEVEMENTS_ID.equals(definition.id())) {
                continue;
            }

            JsonObject item = new JsonObject();
            item.addProperty("icon", AchievementIcons.iconFor(definition));
            int tier = AchievementIcons.tierFor(definition);
            if (tier > 0) {
                item.addProperty("tier", tier);
            }
            UnlockedAchievementEntry entry = unlocked.get(definition.id());
            if (entry != null) {
                item.addProperty("state", 2);
                item.addProperty("name", definition.name());
                String desc = AchievementConditions.of(definition.id());
                if (!desc.isEmpty()) {
                    item.addProperty("desc", desc);
                }
                item.addProperty("points", entry.awardedPoints());
                item.addProperty("first", entry.selfFirstUnlock());
                item.addProperty("order", entry.order());
                item.addProperty("at", entry.unlockedAt() == null ? 0L : entry.unlockedAt().toEpochMilli());
                if (entry.firstPlayerName() != null) {
                    item.addProperty("firstBy", entry.firstPlayerName());
                }
            } else {
                // Locked: no name until I unlock it. state 1 = someone already did (no first bonus left).
                item.addProperty("state", discovered.contains(definition.id()) ? 1 : 0);
                item.addProperty("points", definition.points());
                if (definition.hidden()) {
                    // Hidden achievements show no icon, tier or progress so the tile gives nothing away.
                    item.addProperty("hidden", true);
                    item.remove("icon");
                    item.remove("tier");
                } else if (definition.threshold() > 1L) {
                    item.addProperty("prog", Math.min(definition.threshold(), stats.getOrDefault(definition.statKey(), 0L)));
                    item.addProperty("goal", definition.threshold());
                }
            }
            array.add(item);
        }
        return array;
    }

    private JsonObject buildStats(Player player, String playerKey, Map<String, Long> values) throws SQLException {
        PlayerAchievementProfile profile = repository.loadProfile(playerKey);
        long dragon = values.getOrDefault("dragon_kill", 0L);
        long wither = values.getOrDefault("wither_kill", 0L);
        long warden = values.getOrDefault("warden_kill", 0L);

        JsonArray cards = new JsonArray();
        addCard(cards, "플레이 시간", formatPlaytime(values.getOrDefault("playtime", 0L)));
        addCard(cards, "참가일", profile == null || profile.firstJoinedAt() == null ? "-" : DATE_FORMAT.format(profile.firstJoinedAt().atZone(zoneId)));
        addCard(cards, "연속 접속", (profile == null ? 0 : profile.consecutiveDays()) + "일");
        addCard(cards, "죽은 횟수", number(values.getOrDefault("death_count", 0L)) + "회");
        addCard(cards, "처치한 몹", number(values.getOrDefault("mob_kill", 0L)) + "마리");
        addCard(cards, "보스 처치", number(dragon + wither + warden) + "마리");
        addCard(cards, "캔 블록", number(values.getOrDefault("block_break", 0L)) + "개");
        addCard(cards, "캔 다이아", number(values.getOrDefault("diamond_mine", 0L)) + "개");
        addCard(cards, "이동 거리", formatDistance(values.getOrDefault("travel_distance", 0L)));
        addCard(cards, "요리", number(values.getOrDefault("cook_count", 0L)) + "회");
        addCard(cards, "주민 거래", number(values.getOrDefault("trade_count", 0L)) + "회");
        addCard(cards, "현재 바이옴", biomeLabel(player.getLocation()));

        JsonArray week = new JsonArray();
        LocalDate today = LocalDate.now(zoneId);
        for (int offset = 6; offset >= 0; offset--) {
            LocalDate day = today.minusDays(offset);
            JsonObject point = new JsonObject();
            point.addProperty("day", day.getDayOfWeek().getDisplayName(java.time.format.TextStyle.SHORT, Locale.KOREAN));
            point.addProperty("minutes", values.getOrDefault("playtime_day:" + day, 0L) / 60L);
            week.add(point);
        }

        JsonObject stats = new JsonObject();
        stats.add("cards", cards);
        stats.add("week", week);
        return stats;
    }

    private JsonObject buildOnline(Map<String, LeaderboardEntry> board) {
        JsonArray players = new JsonArray();
        Set<UUID> onlineIds = new HashSet<>();
        for (Player online : Bukkit.getOnlinePlayers()) {
            onlineIds.add(online.getUniqueId());
            LeaderboardEntry entry = board.get(plugin.getPlayerKey(online));
            JsonObject item = new JsonObject();
            item.addProperty("name", plugin.getTrackedPlayerName(online));
            item.addProperty("profile", online.getName());
            item.addProperty("uuid", online.getUniqueId().toString());
            item.addProperty("rank", entry == null ? 0 : entry.rank());
            item.addProperty("score", entry == null ? 0 : entry.score());
            item.addProperty("world", worldLabel(online.getWorld()));
            item.addProperty("health", Math.round(online.getHealth()));
            var maxHealth = online.getAttribute(Attribute.MAX_HEALTH);
            item.addProperty("maxHealth", maxHealth == null ? 20 : Math.round(maxHealth.getValue()));
            players.add(item);
        }

        JsonArray offline = new JsonArray();
        Bukkit.getWhitelistedPlayers().stream()
            .filter(member -> !onlineIds.contains(member.getUniqueId()))
            .forEach(member -> {
                JsonObject item = new JsonObject();
                String displayName = plugin.getMemberDirectory().getDisplayName(member.getUniqueId());
                item.addProperty("name", displayName != null ? displayName : String.valueOf(member.getName()));
                item.addProperty("profile", String.valueOf(member.getName()));
                item.addProperty("lastSeen", OfflineMembers.lastSeen(member.getUniqueId()));
                offline.add(item);
            });

        JsonObject online = new JsonObject();
        online.add("players", players);
        online.add("offline", offline);
        online.addProperty("members", Math.max(Bukkit.getWhitelistedPlayers().size(), players.size()));
        return online;
    }

    /** Achievement ranking for the menu's ranking page: every member, ties share a rank. */
    private JsonArray buildRanking(List<LeaderboardEntry> ranking) {
        JsonArray array = new JsonArray();
        for (LeaderboardEntry entry : ranking) {
            JsonObject item = new JsonObject();
            String displayName = null;
            try {
                displayName = plugin.getMemberDirectory().getDisplayName(UUID.fromString(entry.playerKey()));
            } catch (IllegalArgumentException ignored) {
                // Non-UUID keys keep the stored name.
            }
            item.addProperty("rank", entry.rank());
            item.addProperty("name", displayName != null ? displayName : entry.playerName());
            item.addProperty("uuid", entry.playerKey());
            item.addProperty("score", entry.score());
            item.addProperty("unlocked", entry.unlocked());
            array.add(item);
        }
        return array;
    }

    private JsonArray buildUpdates() {
        JsonArray array = new JsonArray();
        for (UpdateNotes.VersionNote note : UpdateNotes.getNotes()) {
            JsonObject item = new JsonObject();
            item.addProperty("version", note.version());
            item.add("lines", stringArray(note.lines().stream().map(MenuChannel::stripLegacyColors).toList()));
            array.add(item);
        }
        return array;
    }

    private JsonObject buildServer(Player player) {
        Location location = player.getLocation();
        JsonObject server = new JsonObject();
        server.addProperty("x", location.getBlockX());
        server.addProperty("y", location.getBlockY());
        server.addProperty("z", location.getBlockZ());
        server.addProperty("world", worldLabel(player.getWorld()));
        server.addProperty("difficulty", player.getWorld().getDifficulty().name());
        return server;
    }

    private void handleShare(Player player, JsonObject payload) {
        Location location = player.getLocation();
        Component text = Component.empty()
            .append(Component.text(plugin.getTrackedPlayerName(player), NamedTextColor.AQUA))
            .append(Component.text("님의 위치: ", NamedTextColor.WHITE))
            .append(Component.text(
                "X " + location.getBlockX() + " · Y " + location.getBlockY() + " · Z " + location.getBlockZ()
                    + " (" + worldLabel(player.getWorld()) + ")",
                NamedTextColor.GOLD
            ));

        String target = payload.has("target") ? payload.get("target").getAsString() : null;
        if (target == null || target.isBlank()) {
            Bukkit.getOnlinePlayers().stream()
                .filter(online -> online.equals(player) || wants(online, "share"))
                .forEach(online -> online.sendMessage(text));
            return;
        }

        Player targetPlayer = Bukkit.getPlayerExact(target);
        if (targetPlayer == null) {
            player.sendMessage(Component.text("접속 중이 아닌 플레이어입니다: " + target, NamedTextColor.RED));
            return;
        }
        targetPlayer.sendMessage(text);
        player.sendMessage(Component.text(plugin.getTrackedPlayerName(targetPlayer) + "님에게 위치를 보냈습니다.", NamedTextColor.GRAY));
    }

    private void handleAdmin(Player player, JsonObject payload) {
        if (!plugin.isAdminPlayer(player) || !payload.has("a")) {
            return;
        }

        switch (payload.get("a").getAsString()) {
            case "notice" -> {
                String message = payload.has("message") ? payload.get("message").getAsString().trim() : "";
                if (!message.isEmpty() && plugin.getServerSettingsService() != null) {
                    plugin.getServerSettingsService().broadcastSystemNotice(message);
                }
            }
            case "difficulty" -> {
                String value = payload.has("value") ? payload.get("value").getAsString().toUpperCase(Locale.ROOT) : "";
                try {
                    Difficulty difficulty = Difficulty.valueOf(value);
                    for (World world : Bukkit.getWorlds()) {
                        world.setDifficulty(difficulty);
                    }
                    String label = switch (difficulty) {
                        case PEACEFUL -> "평화";
                        case EASY -> "쉬움";
                        case NORMAL -> "보통";
                        case HARD -> "어려움";
                    };
                    player.sendMessage(Component.text("난이도를 " + label + "(으)로 바꿨습니다.", NamedTextColor.GREEN));
                } catch (IllegalArgumentException ignored) {
                    return;
                }
            }
            case "kick" -> {
                String target = payload.has("target") ? payload.get("target").getAsString() : "";
                Player targetPlayer = Bukkit.getPlayerExact(target);
                if (targetPlayer != null && !targetPlayer.equals(player)) {
                    targetPlayer.kick(Component.text("관리자에 의해 퇴장되었습니다."));
                }
            }
            default -> {
                return;
            }
        }
        sendMenu(player, "admin");
    }

    private static void addCard(JsonArray cards, String label, String value) {
        JsonObject card = new JsonObject();
        card.addProperty("label", label);
        card.addProperty("value", value);
        cards.add(card);
    }

    private static JsonArray stringArray(List<String> values) {
        JsonArray array = new JsonArray();
        values.forEach(array::add);
        return array;
    }

    private static String worldLabel(World world) {
        if (world == null) {
            return "-";
        }
        return switch (world.getEnvironment()) {
            case NETHER -> "네더";
            case THE_END -> "엔드";
            default -> "오버월드";
        };
    }

    private static String biomeLabel(Location location) {
        String key = location.getBlock().getBiome().getKey().getKey();
        return key.replace('_', ' ');
    }

    private static String formatPlaytime(long seconds) {
        long hours = seconds / 3600L;
        long minutes = (seconds % 3600L) / 60L;
        return hours > 0 ? hours + "시간 " + minutes + "분" : minutes + "분";
    }

    private static String formatDistance(long blocks) {
        return blocks >= 1000 ? String.format(Locale.ROOT, "%.1fkm", blocks / 1000D) : blocks + "m";
    }

    private static String number(long value) {
        return String.format(Locale.ROOT, "%,d", value);
    }

    private static String stripLegacyColors(String text) {
        return text.replaceAll("§.", "");
    }

    static String decode(byte[] bytes) {
        int length = 0;
        int shift = 0;
        int index = 0;
        while (true) {
            byte current = bytes[index++];
            length |= (current & 0x7F) << shift;
            if ((current & 0x80) == 0) {
                break;
            }
            shift += 7;
            if (shift > 28) {
                throw new IllegalArgumentException("VarInt too long");
            }
        }
        return new String(bytes, index, length, StandardCharsets.UTF_8);
    }

    static byte[] encode(String text) {
        byte[] body = text.getBytes(StandardCharsets.UTF_8);
        ByteArrayOutputStream out = new ByteArrayOutputStream(body.length + 5);
        int value = body.length;
        while ((value & ~0x7F) != 0) {
            out.write((value & 0x7F) | 0x80);
            value >>>= 7;
        }
        out.write(value);
        out.write(body, 0, body.length);
        return out.toByteArray();
    }
}
