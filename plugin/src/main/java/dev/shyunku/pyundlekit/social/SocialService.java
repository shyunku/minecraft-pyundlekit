package dev.shyunku.pyundlekit.social;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import dev.shyunku.pyundlekit.OfflineMembers;
import dev.shyunku.pyundlekit.PyundleKitPlugin;
import dev.shyunku.pyundlekit.achievement.AchievementService;
import dev.shyunku.pyundlekit.achievement.TitleDefs;
import dev.shyunku.pyundlekit.ore.OreItems;
import java.sql.SQLException;
import java.time.Duration;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;
import net.kyori.adventure.audience.Audience;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickCallback;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.GameRule;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.OfflinePlayer;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;

/**
 * 0.4.0 join features: meeting people, friends, reputation votes, location sharing between friends,
 * saved coordinates and the item inbox. Direct trades live in {@link TradeService}, the market in
 * {@link MarketService}.
 */
public final class SocialService implements Listener {
    public static final int MEET_RANGE = 10;
    public static final int MAX_WAYPOINTS = 50;
    /** Dislikes a player can give per day; likes are unlimited, but each person gets one vote a day. */
    public static final int DAILY_DISLIKES = 3;
    private static final int NAME_MAX = 24;
    /** On a player: the items they have in an open trade or market window. */
    private static final NamespacedKey IN_WINDOW = new NamespacedKey(OreItems.NS, "in_window");

    private final PyundleKitPlugin plugin;
    private final SocialRepository repository;
    private final ZoneId zoneId;
    /** "a|b" pairs already known to have met (both orders), so the meeting check skips the database. */
    private final Set<String> metCache = new HashSet<>();
    /** Inbox rows whose item could not be read, so the log says it once. */
    private final Set<Long> unreadable = new HashSet<>();
    private final DeathPlaces deaths;
    private int ticks;

    public SocialService(PyundleKitPlugin plugin, SocialRepository repository, ZoneId zoneId) {
        this.plugin = plugin;
        this.repository = repository;
        this.deaths = new DeathPlaces(plugin, repository);
        this.zoneId = zoneId;
    }

    public SocialRepository repository() {
        return repository;
    }

    public DeathPlaces deaths() {
        return deaths;
    }

    public void shutdown() {
        deaths.stop();
    }

    public void start() {
        // The vanilla locator bar shows everyone; ours shows friends only.
        // Night skips once this share of the players in the world sleeps (config sleepingPercentage, -1 = leave it).
        int sleeping = plugin.getConfig().getInt("sleepingPercentage", 50);
        for (World world : Bukkit.getWorlds()) {
            world.setGameRule(GameRule.LOCATOR_BAR, false);
            if (sleeping >= 0) {
                world.setGameRule(GameRule.PLAYERS_SLEEPING_PERCENTAGE, sleeping);
            }
        }
        try {
            deaths.start();
        } catch (SQLException exception) {
            warn("death places", exception);
        }
        Bukkit.getPluginManager().registerEvents(deaths, plugin);
        Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 20L, 10L);
    }

    private void tick() {
        ticks++;
        deaths.tick();
        pushPeople();
        if (ticks % 2 == 0) {
            checkMeetings();
        }
        if (ticks % 4 == 0) {
            for (Player player : Bukkit.getOnlinePlayers()) {
                deliverInbox(player, false);
            }
        }
    }

    // ---------------------------------------------------------------- keys and names

    private void toast(Player player, String icon, String title, String body, String tab) {
        if (plugin.getMenuChannel() != null) {
            plugin.getMenuChannel().toast(player, icon, title, body, tab);
        }
    }

    public static String key(Player player) {
        return player.getUniqueId().toString();
    }

    public String nameOf(String key) {
        try {
            UUID id = UUID.fromString(key);
            Player online = Bukkit.getPlayer(id);
            if (online != null) {
                return plugin.getTrackedPlayerName(online);
            }
            String display = plugin.getMemberDirectory().getDisplayName(id);
            if (display != null) {
                return display;
            }
            String name = OfflineMembers.name(id);
            return name == null ? "?" : name;
        } catch (IllegalArgumentException exception) {
            return "?";
        }
    }

    private static Player online(String key) {
        try {
            return Bukkit.getPlayer(UUID.fromString(key));
        } catch (IllegalArgumentException exception) {
            return null;
        }
    }

    private boolean isMember(String key) {
        try {
            UUID id = UUID.fromString(key);
            return Bukkit.getPlayer(id) != null || Bukkit.getOfflinePlayer(id).isWhitelisted();
        } catch (IllegalArgumentException exception) {
            return false;
        }
    }

    public String today() {
        return LocalDate.now(zoneId).toString();
    }

    // ---------------------------------------------------------------- meetings

    private void checkMeetings() {
        List<Player> players = new ArrayList<>();
        for (Player player : Bukkit.getOnlinePlayers()) {
            if (player.getGameMode() != GameMode.SPECTATOR && plugin.isRegisteredPlayer(player)) {
                players.add(player);
            }
        }
        long now = System.currentTimeMillis();
        for (int i = 0; i < players.size(); i++) {
            for (int j = i + 1; j < players.size(); j++) {
                Player a = players.get(i);
                Player b = players.get(j);
                if (!a.getWorld().equals(b.getWorld()) || a.getLocation().distanceSquared(b.getLocation()) > MEET_RANGE * MEET_RANGE) {
                    continue;
                }
                String ka = key(a);
                String kb = key(b);
                if (metCache.contains(ka + "|" + kb)) {
                    continue;
                }
                try {
                    boolean fresh = repository.recordMeeting(ka, kb, now);
                    metCache.add(ka + "|" + kb);
                    metCache.add(kb + "|" + ka);
                    if (fresh && !repository.areFriends(ka, kb)) {
                        a.sendMessage(meetLine(b));
                        b.sendMessage(meetLine(a));
                        toast(a, "minecraft:player_head", plugin.getTrackedPlayerName(b) + "님을 처음 만남", "친구 탭에서 친구 추가 요청", "friends");
                        toast(b, "minecraft:player_head", plugin.getTrackedPlayerName(a) + "님을 처음 만남", "친구 탭에서 친구 추가 요청", "friends");
                    }
                } catch (SQLException exception) {
                    warn("record meeting", exception);
                }
            }
        }
    }

    private Component meetLine(Player other) {
        return Component.text()
            .append(Component.text(plugin.getTrackedPlayerName(other), NamedTextColor.GOLD))
            .append(Component.text("님이 가까이 있습니다. Shift를 누른 채 바라보면 친구 추가 요청을 보낼 수 있어요.", NamedTextColor.GRAY))
            .build();
    }

    /** Makes sure two players count as met when one acts on the other up close. */
    private boolean ensureMet(String a, String b) throws SQLException {
        if (repository.hasMet(a, b)) {
            return true;
        }
        Player pa = online(a);
        Player pb = online(b);
        if (pa != null && pb != null && pa.getWorld().equals(pb.getWorld()) && pa.getLocation().distanceSquared(pb.getLocation()) <= 16 * 16) {
            repository.recordMeeting(a, b, System.currentTimeMillis());
            return true;
        }
        return false;
    }

    // ---------------------------------------------------------------- friends

    public void handleFriend(Player player, JsonObject payload) {
        String action = string(payload, "a");
        String target = string(payload, "target");
        String me = key(player);
        if (target.isEmpty() || target.equals(me) || !isMember(target)) {
            return;
        }
        try {
            switch (action) {
                case "request" -> requestFriend(player, me, target);
                case "accept" -> acceptFriend(player, me, target);
                case "deny" -> {
                    SocialRepository.Request request = repository.request(target, me);
                    if (request != null && "pending".equals(request.status())) {
                        repository.putRequest(target, me, "denied", System.currentTimeMillis());
                        player.sendActionBar(Component.text(nameOf(target) + "님의 친구 추가 요청을 거절했어요", NamedTextColor.GRAY));
                    }
                }
                case "remove" -> {
                    if (repository.areFriends(me, target)) {
                        repository.removeFriends(me, target);
                        player.sendActionBar(Component.text(nameOf(target) + "님과 친구를 끊었어요. 만난 사람으로 남아요", NamedTextColor.GRAY));
                    }
                }
                default -> {
                }
            }
        } catch (SQLException exception) {
            warn("friend " + action, exception);
        }
    }

    private void requestFriend(Player player, String me, String target) throws SQLException {
        if (repository.areFriends(me, target)) {
            return;
        }
        if (!ensureMet(me, target)) {
            player.sendActionBar(Component.text("만난 적 있는 사람에게만 요청할 수 있어요", NamedTextColor.RED));
            return;
        }
        SocialRepository.Request incoming = repository.request(target, me);
        if (incoming != null && "pending".equals(incoming.status())) {
            acceptFriend(player, me, target);
            return;
        }
        SocialRepository.Request mine = repository.request(me, target);
        if (mine != null && "pending".equals(mine.status())) {
            player.sendActionBar(Component.text("이미 요청을 보냈어요", NamedTextColor.GRAY));
            return;
        }
        if (mine != null && "denied".equals(mine.status()) && dayOf(mine.at()).equals(today())) {
            player.sendActionBar(Component.text("거절당한 요청은 내일 다시 보낼 수 있어요", NamedTextColor.RED));
            return;
        }
        repository.putRequest(me, target, "pending", System.currentTimeMillis());
        player.sendActionBar(Component.text(nameOf(target) + "님에게 친구 추가 요청을 보냈어요", NamedTextColor.GREEN));
        String myName = plugin.getTrackedPlayerName(player);
        Player other = online(target);
        if (other != null) {
            other.sendMessage(Component.text()
                .append(Component.text(myName, NamedTextColor.GOLD))
                .append(Component.text("님이 친구 추가 요청을 보냈습니다. ", NamedTextColor.WHITE))
                .append(button("[수락]", NamedTextColor.GREEN, audience -> handleFriend(other, action("accept", me))))
                .append(Component.text(" "))
                .append(button("[거절]", NamedTextColor.RED, audience -> handleFriend(other, action("deny", me))))
                .build());
            toast(other, "minecraft:player_head", myName + "님이 친구 추가 요청", "친구 탭에서 수락·거절", "friends");
        } else {
            repository.addNotice(target, myName + "님이 친구 추가 요청을 보냈습니다. 편들 메뉴 > 친구에서 수락할 수 있어요.", System.currentTimeMillis());
        }
    }

    private void acceptFriend(Player player, String me, String from) throws SQLException {
        SocialRepository.Request request = repository.request(from, me);
        if (request == null || !"pending".equals(request.status()) || repository.areFriends(me, from)) {
            return;
        }
        repository.addFriends(me, from, System.currentTimeMillis());
        player.sendMessage(Component.text()
            .append(Component.text(nameOf(from), NamedTextColor.GOLD))
            .append(Component.text("님과 친구가 됐습니다. 이제 서로 위치가 보여요.", NamedTextColor.GREEN)).build());
        Player other = online(from);
        String myName = plugin.getTrackedPlayerName(player);
        if (other != null) {
            other.sendMessage(Component.text()
                .append(Component.text(myName, NamedTextColor.GOLD))
                .append(Component.text("님이 친구 추가 요청을 수락했습니다. 이제 서로 위치가 보여요.", NamedTextColor.GREEN)).build());
            toast(other, "minecraft:player_head", myName + "님과 친구가 됨", "이제 서로 위치가 보여요", "friends");
        } else {
            repository.addNotice(from, myName + "님이 친구 추가 요청을 수락했습니다.", System.currentTimeMillis());
        }
        syncAchievements(player);
        if (other != null) {
            syncAchievements(other);
        }
    }

    public void handleHide(Player player, JsonObject payload) {
        String target = string(payload, "target");
        try {
            if (repository.areFriends(key(player), target)) {
                boolean hide = payload.has("hide") && payload.get("hide").getAsBoolean();
                repository.setHidden(key(player), target, hide);
                player.sendActionBar(Component.text(nameOf(target) + (hide ? "님에게 내 위치를 숨겼어요" : "님에게 내 위치를 다시 보여줘요"), NamedTextColor.GRAY));
            }
        } catch (SQLException exception) {
            warn("hide", exception);
        }
    }

    // ---------------------------------------------------------------- reputation

    /**
     * Kept for 0.4.0 clients, which grey out both buttons at 0: likes have no daily total any more, so this
     * stays 1 and the per-person limit comes through voteAt.
     */
    public int votesLeft(String voter) {
        return 1;
    }

    /** Dislikes the voter can still give today (0 to 3). */
    public int dislikesLeft(String voter) throws SQLException {
        return Math.max(0, DAILY_DISLIKES - repository.votesOn(voter, today(), -1));
    }

    /** Epoch ms when the voter may vote on target again (next midnight after a vote today); 0 if now. */
    private long nextVoteAt(String voter, String target) throws SQLException {
        if (!repository.votedOn(voter, target, today())) {
            return 0L;
        }
        return LocalDate.now(zoneId).plusDays(1).atStartOfDay(zoneId).toInstant().toEpochMilli();
    }

    public void handleVote(Player player, JsonObject payload) {
        String me = key(player);
        String target = string(payload, "target");
        int value = payload.has("v") && payload.get("v").getAsInt() < 0 ? -1 : 1;
        if (target.isEmpty() || target.equals(me)) {
            return;
        }
        try {
            if (!repository.hasMet(me, target)) {
                player.sendActionBar(Component.text("만난 적 있는 사람에게만 평가할 수 있어요", NamedTextColor.RED));
                return;
            }
            if (nextVoteAt(me, target) > 0) {
                player.sendActionBar(Component.text("같은 사람에게는 하루에 한 번만 누를 수 있어요. 내일 다시", NamedTextColor.RED));
                return;
            }
            if (value < 0 && dislikesLeft(me) == 0) {
                player.sendActionBar(Component.text("싫어요는 하루에 " + DAILY_DISLIKES + "번까지예요. 내일 다시", NamedTextColor.RED));
                return;
            }
            repository.addVote(me, target, value, today(), System.currentTimeMillis());
            player.sendActionBar(Component.text(nameOf(target) + "님에게 " + (value > 0 ? "좋아요" : "싫어요") + "를 눌렀어요", NamedTextColor.GRAY));
            syncAchievements(player);
            Player other = online(target);
            if (other != null) {
                syncAchievements(other);
            }
        } catch (SQLException exception) {
            warn("vote", exception);
        }
    }

    /** Brings reputation, friend and vote achievements up to date (also on join, for things that happened offline). */
    public void syncAchievements(Player player) {
        AchievementService achievements = plugin.getAchievementService();
        if (achievements == null || !achievements.isTracked(player)) {
            return;
        }
        try {
            String me = key(player);
            int rep = repository.reputation(me);
            achievements.raiseStat(player, "rep_up_got", repository.votesReceived(me, 1));
            achievements.raiseStat(player, "rep_down_got", repository.votesReceived(me, -1));
            achievements.raiseStat(player, "rep_high", Math.max(0, rep));
            achievements.raiseStat(player, "rep_low", Math.max(0, -rep));
            achievements.raiseStat(player, "vote_cast", repository.votesCast(me));
            achievements.raiseStat(player, "friend_count", repository.friends(me).size());
        } catch (SQLException exception) {
            warn("sync achievements", exception);
        }
    }

    // ---------------------------------------------------------------- pings

    /** How far a ping can be from the pinger's eyes (the client casts 128 blocks; a little slack for movement). */
    public static final double PING_RANGE = 136;
    /**
     * At least this long between two pings of one player: only a guard against double clicks. A little
     * shorter than the client's 100 ms so network jitter never drops a ping the pinger already sees.
     */
    public static final long PING_GAP_MILLIS = 80;
    /**
     * At most this many pings per player in {@link #PING_WINDOW_MILLIS}. The client keeps 8 per 30 s; the
     * server window is a second shorter for the same reason as the gap.
     */
    public static final int PING_WINDOW_MAX = 8;
    public static final long PING_WINDOW_MILLIS = 29_000;
    /** Recent ping times per player, newest last. */
    private final Map<UUID, java.util.ArrayDeque<Long>> pingTimes = new HashMap<>();

    /**
     * A location ping (#33): the spot the pinger's crosshair hit and the face's normal. Sent on to the
     * pinger's friends in the same world, except friends the pinger hides their location from. With "e"
     * (an entity's UUID) it is an entity ping: the entity must be in the pinger's world and in range, and
     * the relayed spot becomes the top of the entity, for viewers that don't have it loaded.
     */
    public void handlePing(Player player, JsonObject payload) {
        double x = number(payload, "x");
        double y = number(payload, "y");
        double z = number(payload, "z");
        double nx = number(payload, "nx");
        double ny = number(payload, "ny");
        double nz = number(payload, "nz");
        if (!Double.isFinite(x + y + z + nx + ny + nz) || player.getGameMode() == GameMode.SPECTATOR) {
            return;
        }
        Location eye = player.getEyeLocation();
        if (eye.toVector().distance(new org.bukkit.util.Vector(x, y, z)) > PING_RANGE) {
            return;
        }
        if (!allowPing(player.getUniqueId(), System.currentTimeMillis())) {
            return;
        }
        // the normal is one of the six axes; anything else falls back to "up"
        int[] normal = axis(nx, ny, nz);
        String entity = null;
        if (payload.has("e")) {
            org.bukkit.entity.Entity target;
            try {
                target = org.bukkit.Bukkit.getEntity(UUID.fromString(payload.get("e").getAsString()));
            } catch (RuntimeException exception) {
                return;
            }
            if (target == null || !target.getWorld().equals(player.getWorld()) || target.equals(player)
                || eye.toVector().distance(target.getLocation().toVector()) > PING_RANGE) {
                return;
            }
            entity = target.getUniqueId().toString();
            org.bukkit.util.BoundingBox box = target.getBoundingBox();
            x = box.getCenterX();
            y = box.getMaxY();
            z = box.getCenterZ();
            normal = new int[] {0, 1, 0};
        }
        String me = key(player);
        JsonObject out = new JsonObject();
        out.addProperty("t", "ping");
        out.addProperty("u", me);
        out.addProperty("n", plugin.getTrackedPlayerName(player));
        out.addProperty("x", x);
        out.addProperty("y", y);
        out.addProperty("z", z);
        out.addProperty("nx", normal[0]);
        out.addProperty("ny", normal[1]);
        out.addProperty("nz", normal[2]);
        if (entity != null) {
            out.addProperty("e", entity);
        }
        try {
            Set<String> friends = repository.friends(me);
            Set<String> iHide = repository.hiddenFrom(me);
            for (String friend : friends) {
                Player other = online(friend);
                if (other == null || iHide.contains(friend) || !other.getWorld().equals(player.getWorld())) {
                    continue;
                }
                if (plugin.getMenuChannel() != null && plugin.getMenuChannel().hasMod(other)) {
                    plugin.getMenuChannel().sendRaw(other, out);
                }
            }
        } catch (SQLException exception) {
            warn("ping", exception);
        }
    }

    /** Rate limit: a double-click guard and eight per (about) thirty seconds. Records the ping when allowed. */
    boolean allowPing(UUID player, long now) {
        java.util.ArrayDeque<Long> times = pingTimes.computeIfAbsent(player, key -> new java.util.ArrayDeque<>());
        while (!times.isEmpty() && now - times.peekFirst() >= PING_WINDOW_MILLIS) {
            times.pollFirst();
        }
        if (!times.isEmpty() && now - times.peekLast() < PING_GAP_MILLIS) {
            return false;
        }
        if (times.size() >= PING_WINDOW_MAX) {
            return false;
        }
        times.addLast(now);
        return true;
    }

    private static int[] axis(double nx, double ny, double nz) {
        double ax = Math.abs(nx);
        double ay = Math.abs(ny);
        double az = Math.abs(nz);
        if (ax < 0.5 && ay < 0.5 && az < 0.5) {
            return new int[] {0, 1, 0};
        }
        if (ax >= ay && ax >= az) {
            return new int[] {nx > 0 ? 1 : -1, 0, 0};
        }
        if (ay >= az) {
            return new int[] {0, ny > 0 ? 1 : -1, 0};
        }
        return new int[] {0, 0, nz > 0 ? 1 : -1};
    }

    private static double number(JsonObject payload, String key) {
        try {
            return payload.has(key) ? payload.get(key).getAsDouble() : Double.NaN;
        } catch (RuntimeException exception) {
            return Double.NaN;
        }
    }

    // ---------------------------------------------------------------- coordinates

    public void handleWaypoint(Player player, JsonObject payload) {
        String me = key(player);
        long id = payload.has("id") ? payload.get("id").getAsLong() : 0L;
        try {
            switch (string(payload, "a")) {
                case "save" -> {
                    // typed numbers are a place in the overworld wherever the player is
                    int[] typed = null;
                    if (payload.has("x")) {
                        typed = typedPlace(payload);
                        if (typed == null) {
                            player.sendActionBar(Component.text("좌표를 다시 확인해 주세요", NamedTextColor.RED));
                            return;
                        }
                    } else if (player.getWorld().getEnvironment() != World.Environment.NORMAL) {
                        player.sendActionBar(Component.text("네더·엔드 좌표는 저장할 수 없어요", NamedTextColor.RED));
                        return;
                    }
                    List<SocialRepository.Waypoint> saved = repository.waypoints(me);
                    if (saved.size() >= MAX_WAYPOINTS) {
                        player.sendActionBar(Component.text("좌표는 " + MAX_WAYPOINTS + "개까지 저장할 수 있어요", NamedTextColor.RED));
                        return;
                    }
                    String name = cleanName(string(payload, "name"));
                    if (name.isEmpty()) {
                        name = "새 좌표 " + (saved.size() + 1);
                    }
                    Location at = player.getLocation();
                    int[] place = typed != null ? typed : new int[] {at.getBlockX(), at.getBlockY(), at.getBlockZ()};
                    repository.addWaypoint(me, name, place[0], place[1], place[2], System.currentTimeMillis());
                    player.sendActionBar(Component.text("'" + name + "'로 저장했어요 (" + (saved.size() + 1) + "/" + MAX_WAYPOINTS + ")", NamedTextColor.GREEN));
                }
                case "delete" -> {
                    repository.deleteWaypoint(me, id);
                    Long nav = repository.navigation(me);
                    if (nav != null && nav == id) {
                        repository.setNavigation(me, null);
                    }
                }
                case "nav" -> {
                    arriveHits.remove(me);
                    // a place of death has its number below zero
                    boolean known = id > 0 ? findWaypoint(me, id) != null : id < 0 && deaths.find(me, -id) != null;
                    repository.setNavigation(me, known ? id : null);
                }
                case "show" -> {
                    boolean on = payload.has("on") && payload.get("on").getAsBoolean();
                    if (id < 0) {
                        deaths.show(me, -id, on);
                    } else {
                        repository.showWaypoint(me, id, on);
                    }
                }
                case "send" -> sendWaypoint(player, me, id, string(payload, "target"));
                case "accept" -> acceptWaypoint(player, me, id);
                case "discard" -> repository.deleteReceivedWaypoint(me, id);
                default -> {
                }
            }
        } catch (SQLException exception) {
            warn("waypoint", exception);
        }
    }

    /** Height the overworld is built between, and how far out a block can be. */
    private static final int LOWEST = -64;
    private static final int HIGHEST = 319;
    private static final int FURTHEST = 29_999_983;

    /** The typed x, y, z, or null when they are not whole numbers inside the world. */
    static int[] typedPlace(JsonObject payload) {
        int[] at = new int[3];
        for (int i = 0; i < 3; i++) {
            try {
                at[i] = Integer.parseInt(string(payload, "xyz".substring(i, i + 1)).trim());
            } catch (NumberFormatException exception) {
                return null;
            }
        }
        return Math.abs((long) at[0]) <= FURTHEST && Math.abs((long) at[2]) <= FURTHEST && at[1] >= LOWEST && at[1] <= HIGHEST ? at : null;
    }

    private SocialRepository.Waypoint findWaypoint(String me, long id) throws SQLException {
        return repository.waypoints(me).stream().filter(w -> w.id() == id).findFirst().orElse(null);
    }

    private void sendWaypoint(Player player, String me, long id, String target) throws SQLException {
        SocialRepository.Waypoint point = findWaypoint(me, id);
        if (point == null || !repository.areFriends(me, target)) {
            player.sendActionBar(Component.text("친구에게만 보낼 수 있어요", NamedTextColor.RED));
            return;
        }
        repository.addReceivedWaypoint(target, me, point.name(), point.x(), point.y(), point.z(), System.currentTimeMillis());
        player.sendActionBar(Component.text(nameOf(target) + "님에게 '" + point.name() + "' 좌표를 보냈어요", NamedTextColor.GREEN));
        Player other = online(target);
        if (other != null && plugin.getMenuChannel() != null && plugin.getMenuChannel().wants(other, "share")) {
            long receivedId = repository.receivedWaypoints(target).stream().mapToLong(SocialRepository.Waypoint::id).max().orElse(0L);
            toast(other, "minecraft:compass", plugin.getTrackedPlayerName(player) + "님이 좌표를 보냄",
                "\"" + point.name() + "\" " + point.x() + " " + point.y() + " " + point.z(), "coords");
            other.sendMessage(Component.text()
                .append(Component.text(plugin.getTrackedPlayerName(player), NamedTextColor.GOLD))
                .append(Component.text("님이 \"" + point.name() + "\" 좌표를 보냈습니다: ", NamedTextColor.WHITE))
                .append(Component.text(point.x() + " ", NamedTextColor.WHITE))
                .append(Component.text(point.y() + " ", NamedTextColor.GRAY))
                .append(Component.text(point.z() + " ", NamedTextColor.WHITE))
                .append(button("[받기]", NamedTextColor.GREEN, audience -> {
                    try {
                        acceptWaypoint(other, target, receivedId);
                    } catch (SQLException exception) {
                        warn("accept waypoint", exception);
                    }
                }))
                .build());
        }
    }

    private void acceptWaypoint(Player player, String me, long id) throws SQLException {
        SocialRepository.Waypoint point = repository.receivedWaypoints(me).stream().filter(w -> w.id() == id).findFirst().orElse(null);
        if (point == null) {
            return;
        }
        int count = repository.waypoints(me).size();
        if (count >= MAX_WAYPOINTS) {
            player.sendActionBar(Component.text("좌표는 " + MAX_WAYPOINTS + "개까지 저장할 수 있어요. 하나 지우고 다시 받아 주세요", NamedTextColor.RED));
            return;
        }
        repository.addWaypoint(me, point.name(), point.x(), point.y(), point.z(), System.currentTimeMillis());
        repository.deleteReceivedWaypoint(me, id);
        player.sendActionBar(Component.text("'" + point.name() + "' 좌표를 저장했어요 (" + (count + 1) + "/" + MAX_WAYPOINTS + ")", NamedTextColor.GREEN));
    }

    static String cleanName(String raw) {
        String name = raw.replaceAll("[\\p{Cntrl}§]", "").trim();
        return name.length() > NAME_MAX ? name.substring(0, NAME_MAX).trim() : name;
    }

    // ---------------------------------------------------------------- inbox

    /** Puts inbox items into the player's inventory while there is room. */
    public void deliverInbox(Player player, boolean tellIfFull) {
        if (!player.isOnline() || player.isDead()) {
            return;
        }
        try {
            List<SocialRepository.InboxItem> items = repository.inbox(key(player));
            if (items.isEmpty()) {
                return;
            }
            int moved = 0;
            for (SocialRepository.InboxItem item : items) {
                ItemStack stack;
                try {
                    stack = ItemCodec.decode(item.item());
                } catch (RuntimeException exception) {
                    // it stays in the inbox; the others still come
                    if (unreadable.add(item.id())) {
                        plugin.getLogger().warning("Inbox item " + item.id() + " of " + player.getName() + " can't be read: " + exception.getMessage());
                    }
                    continue;
                }
                if (!fits(player, stack)) {
                    continue;
                }
                repository.deleteInbox(item.id());
                player.getInventory().addItem(stack);
                moved++;
            }
            if (moved > 0) {
                save(player);
                if (plugin.getMenuChannel() != null) {
                    plugin.getMenuChannel().menuChanged(player);
                }
                player.sendActionBar(Component.text("받을 물건함에서 " + moved + "개 묶음이 인벤토리에 들어왔어요", NamedTextColor.GREEN));
            } else if (tellIfFull) {
                player.sendActionBar(Component.text("빈칸이 없어요. 인벤토리를 비우면 자동으로 들어가요", NamedTextColor.RED));
            }
        } catch (SQLException | RuntimeException exception) {
            plugin.getLogger().warning("Inbox delivery failed for " + player.getName() + ": " + exception.getMessage());
        }
    }

    /** True if the whole stack fits in the 36 main slots. */
    public static boolean fits(Player player, ItemStack stack) {
        int room = 0;
        for (int slot = 0; slot < 36; slot++) {
            ItemStack current = player.getInventory().getItem(slot);
            if (current == null || current.getType().isAir()) {
                room += stack.getMaxStackSize();
            } else if (current.isSimilar(stack)) {
                room += Math.max(0, current.getMaxStackSize() - current.getAmount());
            }
            if (room >= stack.getAmount()) {
                return true;
            }
        }
        return false;
    }

    /** Gives stacks to the player; what does not fit goes to their inbox. Returns how many went to the inbox. */
    public int give(String playerKey, List<ItemStack> stacks, String source) {
        Player player = online(playerKey);
        int boxed = 0;
        long now = System.currentTimeMillis();
        for (ItemStack stack : stacks) {
            // not into a dying player's inventory: it is emptied right after the death event
            if (player != null && !player.isDead() && fits(player, stack)) {
                player.getInventory().addItem(stack);
                continue;
            }
            try {
                repository.addInbox(playerKey, ItemCodec.encode(stack), ItemCodec.view(stack).toString(), source, now);
                boxed++;
            } catch (SQLException exception) {
                // Never lose items: drop them at the player's feet if the database refuses.
                warn("inbox add", exception);
                if (player != null) {
                    player.getWorld().dropItemNaturally(player.getLocation(), stack);
                }
            }
        }
        if (boxed > 0 && player != null && plugin.getMenuChannel() != null) {
            plugin.getMenuChannel().menuChanged(player);
        }
        return boxed;
    }

    /**
     * Writes the player's file at once, after items moved between the inventory and the database. The database
     * keeps its side right away, so without this a server crash before the next autosave would double or lose them.
     */
    public static void save(Player player) {
        if (player.isOnline()) {
            player.saveData();
        }
    }

    /**
     * Keeps a note on the player of the items they have in an open trade or market window. It goes into the
     * player's file together with the inventory, so an autosave while the window is open loses nothing when the
     * server then crashes: {@link #returnFromWindow} gives the items back at the next login. An empty list
     * removes the note; do that in the same tick as the items leave the window.
     */
    static void inWindow(Player player, List<ItemStack> items) {
        if (items.isEmpty()) {
            player.getPersistentDataContainer().remove(IN_WINDOW);
        } else {
            player.getPersistentDataContainer().set(IN_WINDOW, PersistentDataType.LIST.strings(), items.stream().map(ItemCodec::encode).toList());
        }
    }

    /** The server crashed while the player had items in a window. */
    private void returnFromWindow(Player player) {
        List<String> noted = player.getPersistentDataContainer().get(IN_WINDOW, PersistentDataType.LIST.strings());
        if (noted == null) {
            return;
        }
        List<ItemStack> items;
        try {
            items = noted.stream().map(ItemCodec::decode).toList();
        } catch (RuntimeException exception) {
            plugin.getLogger().warning("Items from a window could not be read for " + player.getName() + ": " + exception.getMessage());
            return;
        }
        inWindow(player, List.of());
        give(key(player), items, "window:crash");
        save(player);
        player.sendMessage(Component.text()
            .append(Component.text("[거래] ", NamedTextColor.AQUA))
            .append(Component.text("서버가 갑자기 꺼져서, 거래창에 올려 둔 물건 " + items.size() + "개 묶음을 돌려받았습니다.", NamedTextColor.WHITE))
            .build());
    }

    // ---------------------------------------------------------------- live data for the client

    /** Who is around (relation and reputation) and where friends are, about twice a second. */
    private void pushPeople() {
        if (plugin.getMenuChannel() == null) {
            return;
        }
        Map<String, Integer> reputation;
        try {
            reputation = repository.allReputation();
        } catch (SQLException exception) {
            warn("reputation", exception);
            return;
        }
        List<Player> players = new ArrayList<>(Bukkit.getOnlinePlayers());
        for (Player viewer : players) {
            if (!plugin.getMenuChannel().hasMod(viewer)) {
                continue;
            }
            try {
                plugin.getMenuChannel().sendRaw(viewer, peoplePayload(viewer, players, reputation));
            } catch (SQLException exception) {
                warn("people", exception);
            }
        }
    }

    private JsonObject peoplePayload(Player viewer, List<Player> players, Map<String, Integer> reputation) throws SQLException {
        String me = key(viewer);
        Set<String> friends = repository.friends(me);
        Set<String> hidingFromMe = repository.hidingFrom(me);
        Set<String> iHide = repository.hiddenFrom(me);
        Map<String, Long> met = repository.meetings(me);
        Map<String, String> requests = requestStates(me);

        JsonArray list = new JsonArray();
        for (Player other : players) {
            if (other.equals(viewer) || other.getGameMode() == GameMode.SPECTATOR) {
                continue;
            }
            String ko = key(other);
            JsonObject item = new JsonObject();
            item.addProperty("u", ko);
            item.addProperty("n", plugin.getTrackedPlayerName(other));
            TitleDefs.Title title = plugin.getTitleService() == null ? null : plugin.getTitleService().worn(other);
            if (title != null) {
                item.addProperty("title", title.name());
                item.addProperty("titleColor", title.color());
            }
            boolean friend = friends.contains(ko);
            item.addProperty("rel", friend ? "friend" : met.containsKey(ko) ? "met" : "none");
            item.addProperty("rep", reputation.getOrDefault(ko, 0));
            item.addProperty("req", requests.getOrDefault(ko, ""));
            if (friend) {
                item.addProperty("hide", iHide.contains(ko));
            }
            if (friend && !hidingFromMe.contains(ko) && other.getWorld().equals(viewer.getWorld())) {
                Location at = other.getLocation();
                item.addProperty("x", at.getX());
                item.addProperty("y", at.getY());
                item.addProperty("z", at.getZ());
            }
            list.add(item);
        }

        JsonObject payload = new JsonObject();
        payload.addProperty("t", "people");
        payload.addProperty("rep", reputation.getOrDefault(me, 0));
        payload.add("list", list);
        JsonObject nav = navigationFor(viewer, me);
        if (nav != null) {
            payload.add("nav", nav);
            if (plugin.inBossFight(viewer)) {
                payload.addProperty("boss", true);
            }
        }
        if (viewer.getWorld().getEnvironment() == World.Environment.NORMAL) {
            Set<Long> shown = repository.shownWaypoints(me);
            if (!shown.isEmpty()) {
                JsonArray marks = new JsonArray();
                for (SocialRepository.Waypoint point : repository.waypoints(me)) {
                    if (shown.contains(point.id())) {
                        marks.add(waypointJson(point));
                    }
                }
                payload.add("show", marks);
            }
        }
        JsonArray dead = new JsonArray();
        for (DeathPlaces.Place place : deaths.of(me)) {
            if (viewer.getWorld().equals(place.world())) {
                dead.add(deathJson(place));
            }
        }
        if (!dead.isEmpty()) {
            payload.add("dead", dead);
        }
        return payload;
    }

    private static final double ARRIVE_RADIUS = 5;
    private static final double ARRIVE_HEIGHT = 8;
    /** This close across it is the same spot, whatever is between. */
    private static final double ARRIVE_BESIDE = 1.5;
    /** Consecutive checks a player has been at their guide target. */
    private final Map<String, Integer> arriveHits = new HashMap<>();

    /** Ends the guide like a car navigation: a toast and one chat line, or just the action bar if the alert is off. */
    private void arrived(Player player, String where) {
        // the switch in an open menu goes off with it
        if (plugin.getMenuChannel() != null) {
            plugin.getMenuChannel().menuChanged(player);
        }
        if (plugin.getMenuChannel() != null && plugin.getMenuChannel().wants(player, "navArrive")) {
            toast(player, "minecraft:compass", "도착: " + where, "길 안내를 껐어요", "coords");
            player.sendMessage(Component.text(where + "에 도착하여 길 안내를 종료합니다.", NamedTextColor.GREEN));
        } else {
            player.sendActionBar(Component.text(where + "에 도착하여 길 안내를 종료합니다.", NamedTextColor.GREEN));
        }
    }

    /** The active guide target in the overworld; clears it when the player arrives. */
    private JsonObject navigationFor(Player viewer, String me) throws SQLException {
        Long navId = repository.navigation(me);
        if (navId == null) {
            return null;
        }
        if (navId < 0) {
            return deathNavigation(viewer, me, -navId);
        }
        SocialRepository.Waypoint point = findWaypoint(me, navId);
        if (point == null) {
            repository.setNavigation(me, null);
            return null;
        }
        if (viewer.getWorld().getEnvironment() != World.Environment.NORMAL) {
            return null;
        }
        if (reached(me, viewer, point.x() + 0.5, point.y(), point.z() + 0.5)) {
            repository.setNavigation(me, null);
            arrived(viewer, point.name() == null || point.name().isBlank() ? point.x() + " " + point.y() + " " + point.z() : point.name());
            return null;
        }
        JsonObject nav = new JsonObject();
        nav.addProperty("id", point.id());
        nav.addProperty("n", point.name());
        nav.addProperty("x", point.x() + 0.5);
        nav.addProperty("y", point.y());
        nav.addProperty("z", point.z() + 0.5);
        return nav;
    }

    /**
     * Within 5 blocks across and 8 up or down and no wall or floor between, on two checks in a row so a flicker doesn't
     * count.
     */
    private boolean reached(String me, Player player, double x, double y, double z) {
        Location at = player.getLocation();
        if (Math.hypot(at.getX() - x, at.getZ() - z) > ARRIVE_RADIUS || Math.abs(at.getY() - y) > ARRIVE_HEIGHT || walled(player, x, y, z)) {
            arriveHits.remove(me);
            return false;
        }
        if (arriveHits.merge(me, 1, Integer::sum) < 2) {
            return false;
        }
        arriveHits.remove(me);
        return true;
    }

    /** Whether something is between the player and a place that is still to be walked to. A buried place has only its distance. */
    private static boolean walled(Player player, double x, double y, double z) {
        World world = player.getWorld();
        Location eye = player.getEyeLocation();
        if (Math.hypot(eye.getX() - x, eye.getZ() - z) <= ARRIVE_BESIDE && Math.abs(player.getLocation().getY() - y) <= 2) {
            return false;
        }
        if (!new Location(world, x, y, z).getBlock().isPassable()) {
            return false;
        }
        for (double up : new double[] {0.5, 1.5}) {
            org.bukkit.util.Vector way = new org.bukkit.util.Vector(x, y + up, z).subtract(eye.toVector());
            double far = way.length();
            if (far < 0.1 || world.rayTraceBlocks(eye, way, far, org.bukkit.FluidCollisionMode.NEVER, true) == null) {
                return false;
            }
        }
        return true;
    }

    /** The guide to a place of death: in the world it is in, until its last item is gone or the player is there. */
    private JsonObject deathNavigation(Player viewer, String me, long id) throws SQLException {
        DeathPlaces.Place place = deaths.find(me, id);
        if (place == null) {
            repository.setNavigation(me, null);
            return null;
        }
        if (!viewer.getWorld().equals(place.world()) || viewer.isDead()) {
            return null;
        }
        if (reached(me, viewer, place.x(), place.y(), place.z())) {
            repository.setNavigation(me, null);
            arrived(viewer, DEATH_NAME);
            return null;
        }
        JsonObject nav = new JsonObject();
        nav.addProperty("id", -id);
        nav.addProperty("n", DEATH_NAME);
        nav.addProperty("x", place.x());
        nav.addProperty("y", place.y());
        nav.addProperty("z", place.z());
        return nav;
    }

    private static final String DEATH_NAME = "사망 지점";

    /** id: the place's own number; c: items left; left: ticks until the first of them is gone. */
    private static JsonObject deathJson(DeathPlaces.Place place) {
        JsonObject item = new JsonObject();
        item.addProperty("id", place.id());
        item.addProperty("x", place.x());
        item.addProperty("y", place.y());
        item.addProperty("z", place.z());
        item.addProperty("c", place.items());
        item.addProperty("left", place.left());
        item.addProperty("on", place.shown());
        return item;
    }

    /** other -> "in" (they asked me), "out" (I asked, waiting), "denied" (they said no today; can ask tomorrow). */
    private Map<String, String> requestStates(String me) throws SQLException {
        Map<String, String> states = new HashMap<>();
        String today = today();
        for (SocialRepository.Request request : repository.requests(me)) {
            if (request.from().equals(me)) {
                if ("pending".equals(request.status())) {
                    states.put(request.to(), "out");
                } else if ("denied".equals(request.status()) && dayOf(request.at()).equals(today)) {
                    states.put(request.to(), "denied");
                }
            } else if ("pending".equals(request.status())) {
                states.put(request.from(), "in");
            }
        }
        return states;
    }

    /** The social part of the menu snapshot: friends, people met, coordinates, inbox. */
    public JsonObject buildSnapshot(Player player) throws SQLException {
        String me = key(player);
        Map<String, Integer> reputation = repository.allReputation();
        Set<String> friends = repository.friends(me);
        Set<String> iHide = repository.hiddenFrom(me);
        Map<String, Long> met = repository.meetings(me);
        Map<String, String> requests = requestStates(me);
        Set<String> votedToday = repository.votedOn(me, today());
        long tomorrow = LocalDate.now(zoneId).plusDays(1).atStartOfDay(zoneId).toInstant().toEpochMilli();

        JsonObject social = new JsonObject();
        social.addProperty("rep", reputation.getOrDefault(me, 0));
        social.addProperty("votesLeft", votesLeft(me));
        social.addProperty("dislikesLeft", dislikesLeft(me));

        JsonArray friendRows = new JsonArray();
        JsonArray metRows = new JsonArray();
        List<Map.Entry<String, Long>> people = new ArrayList<>(met.entrySet());
        for (String friend : friends) {
            if (!met.containsKey(friend)) {
                people.add(Map.entry(friend, 0L));
            }
        }
        // friend requests waiting for my answer first (the request card's M lands here), then latest met
        people.sort((a, b) -> {
            boolean ai = "in".equals(requests.get(a.getKey()));
            boolean bi = "in".equals(requests.get(b.getKey()));
            return ai != bi ? (ai ? -1 : 1) : Long.compare(b.getValue(), a.getValue());
        });
        for (Map.Entry<String, Long> entry : people) {
            String other = entry.getKey();
            if (!isMember(other)) {
                continue;
            }
            JsonObject row = new JsonObject();
            row.addProperty("u", other);
            row.addProperty("n", nameOf(other));
            row.addProperty("rep", reputation.getOrDefault(other, 0));
            row.addProperty("met", entry.getValue());
            Player online = online(other);
            row.addProperty("online", online != null);
            if (online != null) {
                row.addProperty("world", worldLabel(online.getWorld()));
            } else {
                try {
                    row.addProperty("lastSeen", OfflineMembers.lastSeen(UUID.fromString(other)));
                } catch (IllegalArgumentException ignored) {
                    // not a UUID key
                }
            }
            if (votedToday.contains(other)) {
                row.addProperty("voteAt", tomorrow);
            }
            if (friends.contains(other)) {
                row.addProperty("hide", iHide.contains(other));
                friendRows.add(row);
            } else {
                row.addProperty("req", requests.getOrDefault(other, ""));
                metRows.add(row);
            }
        }
        social.add("friends", friendRows);
        social.add("met", metRows);

        JsonArray dead = new JsonArray();
        for (DeathPlaces.Place place : deaths.of(me)) {
            JsonObject item = deathJson(place);
            item.addProperty("world", worldLabel(place.world()));
            item.addProperty("here", player.getWorld().equals(place.world()));
            dead.add(item);
        }
        social.add("deaths", dead);

        JsonArray waypoints = new JsonArray();
        Set<Long> shown = repository.shownWaypoints(me);
        for (SocialRepository.Waypoint point : repository.waypoints(me)) {
            JsonObject item = waypointJson(point);
            item.addProperty("on", shown.contains(point.id()));
            waypoints.add(item);
        }
        social.add("waypoints", waypoints);
        social.addProperty("waypointMax", MAX_WAYPOINTS);
        JsonArray received = new JsonArray();
        for (SocialRepository.Waypoint point : repository.receivedWaypoints(me)) {
            JsonObject item = waypointJson(point);
            item.addProperty("from", nameOf(point.from()));
            received.add(item);
        }
        social.add("received", received);
        Long nav = repository.navigation(me);
        if (nav != null) {
            social.addProperty("nav", nav);
        }

        JsonArray inbox = new JsonArray();
        for (SocialRepository.InboxItem item : repository.inbox(me)) {
            JsonObject row = com.google.gson.JsonParser.parseString(item.view()).getAsJsonObject();
            row.addProperty("source", item.source());
            row.addProperty("at", item.at());
            inbox.add(row);
        }
        social.add("inbox", inbox);
        return social;
    }

    private static JsonObject waypointJson(SocialRepository.Waypoint point) {
        JsonObject item = new JsonObject();
        item.addProperty("id", point.id());
        item.addProperty("n", point.name());
        item.addProperty("x", point.x());
        item.addProperty("y", point.y());
        item.addProperty("z", point.z());
        return item;
    }

    // ---------------------------------------------------------------- join

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        returnFromWindow(player);
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (!player.isOnline()) {
                return;
            }
            try {
                for (String text : repository.takeNotices(key(player))) {
                    if ("__market_sold__".equals(text)) {
                        // A sale that happened while offline counts now.
                        if (plugin.getAchievementService() != null) {
                            plugin.getAchievementService().addStat(player, "market_sold", 1L);
                        }
                        continue;
                    }
                    player.sendMessage(Component.text(text, NamedTextColor.AQUA));
                }
            } catch (SQLException exception) {
                warn("notices", exception);
            }
            syncAchievements(player);
            deliverInbox(player, false);
        }, 60L);
    }

    // ---------------------------------------------------------------- helpers

    /** A clickable chat button that runs once, within ten minutes. */
    public static Component button(String label, NamedTextColor color, Consumer<Audience> action) {
        return Component.text(label, color).clickEvent(ClickEvent.callback(action::accept,
            ClickCallback.Options.builder().uses(1).lifetime(Duration.ofMinutes(10)).build()));
    }

    private static JsonObject action(String action, String target) {
        JsonObject payload = new JsonObject();
        payload.addProperty("a", action);
        payload.addProperty("target", target);
        return payload;
    }

    private String dayOf(long epochMillis) {
        return java.time.Instant.ofEpochMilli(epochMillis).atZone(zoneId).toLocalDate().toString();
    }

    static String string(JsonObject payload, String key) {
        return payload.has(key) && payload.get(key).isJsonPrimitive() ? payload.get(key).getAsString() : "";
    }

    public static String worldLabel(World world) {
        if (world == null) {
            return "-";
        }
        return switch (world.getEnvironment()) {
            case NETHER -> "네더";
            case THE_END -> "엔드";
            default -> "오버월드";
        };
    }

    private void warn(String what, Exception exception) {
        plugin.getLogger().warning("Social " + what + " failed: " + exception.getMessage());
    }
}
