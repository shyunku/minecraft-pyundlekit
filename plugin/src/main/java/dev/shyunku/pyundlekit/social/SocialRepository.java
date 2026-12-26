package dev.shyunku.pyundlekit.social;

import java.io.Closeable;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Friends, meetings, reputation votes, saved coordinates, market offers, the item inbox and the
 * trade log. Kept in its own SQLite file (social.sqlite3); the admin backend reads it read-only.
 * Player keys are lower-case UUID strings. Times are epoch milliseconds.
 */
public final class SocialRepository implements Closeable {
    private final Connection connection;
    /** SQLite's number for writes by other programs (the admin page never does, a person with a tool may). */
    private long outsideWrites = -1L;
    private long offersVersion;
    /** Everyone's reputation, kept until a vote changes it: it is read about twice a second. */
    private Map<String, Integer> reputation;

    public SocialRepository(Path databasePath) throws SQLException {
        connection = DriverManager.getConnection("jdbc:sqlite:" + databasePath.toAbsolutePath());
        connection.setAutoCommit(true);
        try (Statement statement = connection.createStatement()) {
            statement.execute("PRAGMA journal_mode=WAL");
            statement.execute("""
                CREATE TABLE IF NOT EXISTS meetings (
                    player TEXT NOT NULL, other TEXT NOT NULL, first_at INTEGER NOT NULL,
                    PRIMARY KEY (player, other))""");
            statement.execute("""
                CREATE TABLE IF NOT EXISTS friends (
                    player TEXT NOT NULL, other TEXT NOT NULL, since INTEGER NOT NULL,
                    PRIMARY KEY (player, other))""");
            // status: pending, denied. A row per direction (from -> to).
            statement.execute("""
                CREATE TABLE IF NOT EXISTS friend_requests (
                    from_key TEXT NOT NULL, to_key TEXT NOT NULL, status TEXT NOT NULL, at INTEGER NOT NULL,
                    PRIMARY KEY (from_key, to_key))""");
            // player hides their own location from other
            statement.execute("""
                CREATE TABLE IF NOT EXISTS location_hidden (
                    player TEXT NOT NULL, other TEXT NOT NULL, PRIMARY KEY (player, other))""");
            statement.execute("""
                CREATE TABLE IF NOT EXISTS votes (
                    id INTEGER PRIMARY KEY AUTOINCREMENT, voter TEXT NOT NULL, target TEXT NOT NULL,
                    value INTEGER NOT NULL, day TEXT NOT NULL, at INTEGER NOT NULL)""");
            statement.execute("CREATE INDEX IF NOT EXISTS votes_target ON votes(target)");
            statement.execute("CREATE INDEX IF NOT EXISTS votes_voter ON votes(voter)");
            statement.execute("""
                CREATE TABLE IF NOT EXISTS waypoints (
                    id INTEGER PRIMARY KEY AUTOINCREMENT, player TEXT NOT NULL, name TEXT NOT NULL,
                    x INTEGER NOT NULL, y INTEGER NOT NULL, z INTEGER NOT NULL, created_at INTEGER NOT NULL)""");
            // 1.1: a coordinate its owner keeps on screen (flag and compass strip), apart from the guide
            addColumn(statement, "waypoints", "shown", "INTEGER NOT NULL DEFAULT 1");
            // 1.1: where a player died, while anything they dropped there is left. stacks: JSON array of
            // {u item entity, n amount, left ticks until it is gone, cx, cz the chunk it was last in}
            statement.execute("""
                CREATE TABLE IF NOT EXISTS death_places (
                    id INTEGER PRIMARY KEY AUTOINCREMENT, player TEXT NOT NULL, world TEXT NOT NULL,
                    x REAL NOT NULL, y REAL NOT NULL, z REAL NOT NULL, shown INTEGER NOT NULL DEFAULT 1,
                    at INTEGER NOT NULL, stacks TEXT NOT NULL)""");
            statement.execute("""
                CREATE TABLE IF NOT EXISTS received_waypoints (
                    id INTEGER PRIMARY KEY AUTOINCREMENT, player TEXT NOT NULL, from_key TEXT NOT NULL,
                    name TEXT NOT NULL, x INTEGER NOT NULL, y INTEGER NOT NULL, z INTEGER NOT NULL, at INTEGER NOT NULL)""");
            statement.execute("""
                CREATE TABLE IF NOT EXISTS navigation (player TEXT PRIMARY KEY, waypoint_id INTEGER NOT NULL)""");
            // give: escrowed stacks (base64 item bytes, JSON array); want: [{id, n}] JSON
            // status: open, done, deleted
            statement.execute("""
                CREATE TABLE IF NOT EXISTS market_offers (
                    id INTEGER PRIMARY KEY AUTOINCREMENT, owner TEXT NOT NULL, give TEXT NOT NULL, give_view TEXT NOT NULL,
                    want TEXT NOT NULL, status TEXT NOT NULL, created_at INTEGER NOT NULL, buyer TEXT, done_at INTEGER)""");
            statement.execute("""
                CREATE TABLE IF NOT EXISTS inbox (
                    id INTEGER PRIMARY KEY AUTOINCREMENT, player TEXT NOT NULL, item TEXT NOT NULL, view TEXT NOT NULL,
                    source TEXT NOT NULL, at INTEGER NOT NULL)""");
            // Admin log. kind: direct, market. result: pending, done, failed.
            statement.execute("""
                CREATE TABLE IF NOT EXISTS trades (
                    id INTEGER PRIMARY KEY AUTOINCREMENT, kind TEXT NOT NULL, at INTEGER NOT NULL,
                    a_key TEXT NOT NULL, a_name TEXT NOT NULL, a_items TEXT NOT NULL,
                    b_key TEXT, b_name TEXT, b_items TEXT NOT NULL,
                    result TEXT NOT NULL, reason TEXT, location TEXT, ref INTEGER)""");
            // Messages for players who were offline (market sales etc.).
            statement.execute("""
                CREATE TABLE IF NOT EXISTS pending_notices (
                    id INTEGER PRIMARY KEY AUTOINCREMENT, player TEXT NOT NULL, text TEXT NOT NULL, at INTEGER NOT NULL)""");
            // Past events for the admin page (#52). kind: boss, blood, meteor. result is null while it lasts, then
            // boss: killed, failed, closed; blood: dawn, stopped; meteor: mined. people: names, JSON array. ref: the meteor's number.
            statement.execute("""
                CREATE TABLE IF NOT EXISTS event_log (
                    id INTEGER PRIMARY KEY AUTOINCREMENT, kind TEXT NOT NULL, name TEXT NOT NULL, started_at INTEGER NOT NULL,
                    ended_at INTEGER, result TEXT, people TEXT NOT NULL, ref INTEGER)""");
        }
    }

    /** Adds a column to a table made by an older version; does nothing when it is there. */
    private static void addColumn(Statement statement, String table, String column, String type) throws SQLException {
        try (ResultSet rs = statement.executeQuery("PRAGMA table_info(" + table + ")")) {
            while (rs.next()) {
                if (column.equals(rs.getString("name"))) {
                    return;
                }
            }
        }
        statement.execute("ALTER TABLE " + table + " ADD COLUMN " + column + " " + type);
    }

    @Override
    public synchronized void close() {
        try {
            connection.close();
        } catch (SQLException ignored) {
            // closing anyway
        }
    }

    // ---------------------------------------------------------------- meetings and friends

    /** Records the first meeting of both players; true if it is new. */
    public synchronized boolean recordMeeting(String a, String b, long now) throws SQLException {
        int changed = 0;
        for (String[] pair : new String[][] {{a, b}, {b, a}}) {
            try (PreparedStatement statement = connection.prepareStatement(
                "INSERT OR IGNORE INTO meetings(player, other, first_at) VALUES (?, ?, ?)")) {
                statement.setString(1, pair[0]);
                statement.setString(2, pair[1]);
                statement.setLong(3, now);
                changed += statement.executeUpdate();
            }
        }
        return changed > 0;
    }

    /** other -> first meeting time, for everyone the player met. */
    public synchronized Map<String, Long> meetings(String player) throws SQLException {
        Map<String, Long> result = new HashMap<>();
        try (PreparedStatement statement = connection.prepareStatement("SELECT other, first_at FROM meetings WHERE player = ?")) {
            statement.setString(1, player);
            try (ResultSet rs = statement.executeQuery()) {
                while (rs.next()) {
                    result.put(rs.getString(1), rs.getLong(2));
                }
            }
        }
        return result;
    }

    public synchronized boolean hasMet(String a, String b) throws SQLException {
        return exists("SELECT 1 FROM meetings WHERE player = ? AND other = ?", a, b);
    }

    public synchronized Set<String> friends(String player) throws SQLException {
        return keys("SELECT other FROM friends WHERE player = ?", player);
    }

    public synchronized boolean areFriends(String a, String b) throws SQLException {
        return exists("SELECT 1 FROM friends WHERE player = ? AND other = ?", a, b);
    }

    public synchronized void addFriends(String a, String b, long now) throws SQLException {
        for (String[] pair : new String[][] {{a, b}, {b, a}}) {
            update("INSERT OR IGNORE INTO friends(player, other, since) VALUES (?, ?, " + now + ")", pair[0], pair[1]);
            update("DELETE FROM friend_requests WHERE from_key = ? AND to_key = ?", pair[0], pair[1]);
        }
    }

    public synchronized void removeFriends(String a, String b) throws SQLException {
        for (String[] pair : new String[][] {{a, b}, {b, a}}) {
            update("DELETE FROM friends WHERE player = ? AND other = ?", pair[0], pair[1]);
            update("DELETE FROM location_hidden WHERE player = ? AND other = ?", pair[0], pair[1]);
        }
    }

    public record Request(String from, String to, String status, long at) {
    }

    public synchronized Request request(String from, String to) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(
            "SELECT status, at FROM friend_requests WHERE from_key = ? AND to_key = ?")) {
            statement.setString(1, from);
            statement.setString(2, to);
            try (ResultSet rs = statement.executeQuery()) {
                return rs.next() ? new Request(from, to, rs.getString(1), rs.getLong(2)) : null;
            }
        }
    }

    /** Every request the player sent or received. */
    public synchronized List<Request> requests(String player) throws SQLException {
        List<Request> result = new ArrayList<>();
        try (PreparedStatement statement = connection.prepareStatement(
            "SELECT from_key, to_key, status, at FROM friend_requests WHERE from_key = ? OR to_key = ?")) {
            statement.setString(1, player);
            statement.setString(2, player);
            try (ResultSet rs = statement.executeQuery()) {
                while (rs.next()) {
                    result.add(new Request(rs.getString(1), rs.getString(2), rs.getString(3), rs.getLong(4)));
                }
            }
        }
        return result;
    }

    public synchronized void putRequest(String from, String to, String status, long at) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(
            "INSERT OR REPLACE INTO friend_requests(from_key, to_key, status, at) VALUES (?, ?, ?, ?)")) {
            statement.setString(1, from);
            statement.setString(2, to);
            statement.setString(3, status);
            statement.setLong(4, at);
            statement.executeUpdate();
        }
    }

    public synchronized Set<String> hiddenFrom(String player) throws SQLException {
        return keys("SELECT other FROM location_hidden WHERE player = ?", player);
    }

    /** Players who hide their location from this player. */
    public synchronized Set<String> hidingFrom(String player) throws SQLException {
        return keys("SELECT player FROM location_hidden WHERE other = ?", player);
    }

    public synchronized void setHidden(String player, String other, boolean hidden) throws SQLException {
        update(hidden ? "INSERT OR IGNORE INTO location_hidden(player, other) VALUES (?, ?)"
            : "DELETE FROM location_hidden WHERE player = ? AND other = ?", player, other);
    }

    // ---------------------------------------------------------------- reputation

    public record Vote(String voter, String target, int value, String day, long at) {
    }

    public synchronized int reputation(String player) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement("SELECT COALESCE(SUM(value), 0) FROM votes WHERE target = ?")) {
            statement.setString(1, player);
            try (ResultSet rs = statement.executeQuery()) {
                return rs.next() ? rs.getInt(1) : 0;
            }
        }
    }

    public synchronized Map<String, Integer> allReputation() throws SQLException {
        noticeOutsideWrites();
        if (reputation != null) {
            return reputation;
        }
        Map<String, Integer> result = new HashMap<>();
        try (Statement statement = connection.createStatement();
             ResultSet rs = statement.executeQuery("SELECT target, SUM(value) FROM votes GROUP BY target")) {
            while (rs.next()) {
                result.put(rs.getString(1), rs.getInt(2));
            }
        }
        reputation = java.util.Collections.unmodifiableMap(result);
        return reputation;
    }

    public synchronized int votesReceived(String player, int value) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement("SELECT COUNT(*) FROM votes WHERE target = ? AND value = ?")) {
            statement.setString(1, player);
            statement.setInt(2, value);
            try (ResultSet rs = statement.executeQuery()) {
                return rs.next() ? rs.getInt(1) : 0;
            }
        }
    }

    /** Whom the voter voted on that day. */
    public synchronized Set<String> votedOn(String voter, String day) throws SQLException {
        return keys("SELECT DISTINCT target FROM votes WHERE voter = ? AND day = ?", voter, day);
    }

    public synchronized boolean votedOn(String voter, String target, String day) throws SQLException {
        return exists("SELECT 1 FROM votes WHERE voter = ? AND target = ? AND day = ?", voter, target, day);
    }

    /** How many votes of this value (1 or -1) the voter cast on that day. */
    public synchronized int votesOn(String voter, String day, int value) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(
            "SELECT COUNT(*) FROM votes WHERE voter = ? AND day = ? AND value = ?")) {
            statement.setString(1, voter);
            statement.setString(2, day);
            statement.setInt(3, value);
            try (ResultSet rs = statement.executeQuery()) {
                return rs.next() ? rs.getInt(1) : 0;
            }
        }
    }

    /** The voter's latest vote time for this target, or 0. */
    public synchronized long lastVote(String voter, String target) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement("SELECT MAX(at) FROM votes WHERE voter = ? AND target = ?")) {
            statement.setString(1, voter);
            statement.setString(2, target);
            try (ResultSet rs = statement.executeQuery()) {
                return rs.next() ? rs.getLong(1) : 0L;
            }
        }
    }

    public synchronized void addVote(String voter, String target, int value, String day, long at) throws SQLException {
        reputation = null;
        try (PreparedStatement statement = connection.prepareStatement(
            "INSERT INTO votes(voter, target, value, day, at) VALUES (?, ?, ?, ?, ?)")) {
            statement.setString(1, voter);
            statement.setString(2, target);
            statement.setInt(3, value);
            statement.setString(4, day);
            statement.setLong(5, at);
            statement.executeUpdate();
        }
    }

    public synchronized int votesCast(String voter) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement("SELECT COUNT(*) FROM votes WHERE voter = ?")) {
            statement.setString(1, voter);
            try (ResultSet rs = statement.executeQuery()) {
                return rs.next() ? rs.getInt(1) : 0;
            }
        }
    }

    // ---------------------------------------------------------------- coordinates

    public record Waypoint(long id, String player, String name, int x, int y, int z, long at, String from) {
    }

    public synchronized List<Waypoint> waypoints(String player) throws SQLException {
        return waypointRows("SELECT id, player, name, x, y, z, created_at, NULL FROM waypoints WHERE player = ? ORDER BY id DESC", player);
    }

    public synchronized List<Waypoint> receivedWaypoints(String player) throws SQLException {
        return waypointRows("SELECT id, player, name, x, y, z, at, from_key FROM received_waypoints WHERE player = ? ORDER BY id DESC", player);
    }

    /** The ids of the coordinates this player keeps on screen. */
    public synchronized Set<Long> shownWaypoints(String player) throws SQLException {
        Set<Long> result = new HashSet<>();
        try (PreparedStatement statement = connection.prepareStatement("SELECT id FROM waypoints WHERE player = ? AND shown = 1")) {
            statement.setString(1, player);
            try (ResultSet rs = statement.executeQuery()) {
                while (rs.next()) {
                    result.add(rs.getLong(1));
                }
            }
        }
        return result;
    }

    public synchronized void showWaypoint(String player, long id, boolean shown) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement("UPDATE waypoints SET shown = ? WHERE player = ? AND id = ?")) {
            statement.setInt(1, shown ? 1 : 0);
            statement.setString(2, player);
            statement.setLong(3, id);
            statement.executeUpdate();
        }
    }

    // ---------------------------------------------------------------- places of death

    public record DeathPlace(long id, String player, String world, double x, double y, double z, boolean shown, long at, String stacks) {
    }

    public synchronized List<DeathPlace> deathPlaces() throws SQLException {
        List<DeathPlace> result = new ArrayList<>();
        try (Statement statement = connection.createStatement();
             ResultSet rs = statement.executeQuery("SELECT id, player, world, x, y, z, shown, at, stacks FROM death_places ORDER BY id")) {
            while (rs.next()) {
                result.add(new DeathPlace(rs.getLong(1), rs.getString(2), rs.getString(3), rs.getDouble(4), rs.getDouble(5), rs.getDouble(6),
                    rs.getInt(7) != 0, rs.getLong(8), rs.getString(9)));
            }
        }
        return result;
    }

    public synchronized long addDeathPlace(String player, String world, double x, double y, double z, long at, String stacks) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(
            "INSERT INTO death_places(player, world, x, y, z, at, stacks) VALUES (?, ?, ?, ?, ?, ?, ?)", Statement.RETURN_GENERATED_KEYS)) {
            statement.setString(1, player);
            statement.setString(2, world);
            statement.setDouble(3, x);
            statement.setDouble(4, y);
            statement.setDouble(5, z);
            statement.setLong(6, at);
            statement.setString(7, stacks);
            statement.executeUpdate();
            try (ResultSet keys = statement.getGeneratedKeys()) {
                return keys.next() ? keys.getLong(1) : 0L;
            }
        }
    }

    public synchronized void updateDeathPlace(long id, double x, double y, double z, boolean shown, String stacks) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement("UPDATE death_places SET x = ?, y = ?, z = ?, shown = ?, stacks = ? WHERE id = ?")) {
            statement.setDouble(1, x);
            statement.setDouble(2, y);
            statement.setDouble(3, z);
            statement.setInt(4, shown ? 1 : 0);
            statement.setString(5, stacks);
            statement.setLong(6, id);
            statement.executeUpdate();
        }
    }

    public synchronized void deleteDeathPlace(long id) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement("DELETE FROM death_places WHERE id = ?")) {
            statement.setLong(1, id);
            statement.executeUpdate();
        }
    }

    public synchronized long addWaypoint(String player, String name, int x, int y, int z, long at) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(
            "INSERT INTO waypoints(player, name, x, y, z, created_at, shown) VALUES (?, ?, ?, ?, ?, ?, 1)", Statement.RETURN_GENERATED_KEYS)) {
            statement.setString(1, player);
            statement.setString(2, name);
            statement.setInt(3, x);
            statement.setInt(4, y);
            statement.setInt(5, z);
            statement.setLong(6, at);
            statement.executeUpdate();
            try (ResultSet keys = statement.getGeneratedKeys()) {
                return keys.next() ? keys.getLong(1) : -1L;
            }
        }
    }

    public synchronized void deleteWaypoint(String player, long id) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement("DELETE FROM waypoints WHERE player = ? AND id = ?")) {
            statement.setString(1, player);
            statement.setLong(2, id);
            statement.executeUpdate();
        }
    }

    public synchronized void addReceivedWaypoint(String player, String from, String name, int x, int y, int z, long at) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(
            "INSERT INTO received_waypoints(player, from_key, name, x, y, z, at) VALUES (?, ?, ?, ?, ?, ?, ?)")) {
            statement.setString(1, player);
            statement.setString(2, from);
            statement.setString(3, name);
            statement.setInt(4, x);
            statement.setInt(5, y);
            statement.setInt(6, z);
            statement.setLong(7, at);
            statement.executeUpdate();
        }
    }

    public synchronized void deleteReceivedWaypoint(String player, long id) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement("DELETE FROM received_waypoints WHERE player = ? AND id = ?")) {
            statement.setString(1, player);
            statement.setLong(2, id);
            statement.executeUpdate();
        }
    }

    public synchronized Long navigation(String player) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement("SELECT waypoint_id FROM navigation WHERE player = ?")) {
            statement.setString(1, player);
            try (ResultSet rs = statement.executeQuery()) {
                return rs.next() ? rs.getLong(1) : null;
            }
        }
    }

    public synchronized void setNavigation(String player, Long waypointId) throws SQLException {
        if (waypointId == null) {
            update("DELETE FROM navigation WHERE player = ?", player);
            return;
        }
        try (PreparedStatement statement = connection.prepareStatement("INSERT OR REPLACE INTO navigation(player, waypoint_id) VALUES (?, ?)")) {
            statement.setString(1, player);
            statement.setLong(2, waypointId);
            statement.executeUpdate();
        }
    }

    // ---------------------------------------------------------------- market

    public record Offer(long id, String owner, String give, String giveView, String want, String status,
                        long createdAt, String buyer, long doneAt) {
    }

    /** Another number after each change to any offer, so what was made from the offers can be kept until then. */
    public synchronized long offersVersion() throws SQLException {
        noticeOutsideWrites();
        return offersVersion;
    }

    private void noticeOutsideWrites() throws SQLException {
        try (Statement statement = connection.createStatement(); ResultSet rs = statement.executeQuery("PRAGMA data_version")) {
            long now = rs.next() ? rs.getLong(1) : 0L;
            if (now != outsideWrites) {
                outsideWrites = now;
                offersVersion++;
                reputation = null;
            }
        }
    }

    public synchronized List<Offer> offers(String where, String... args) throws SQLException {
        List<Offer> result = new ArrayList<>();
        try (PreparedStatement statement = connection.prepareStatement(
            "SELECT id, owner, give, give_view, want, status, created_at, buyer, COALESCE(done_at, 0) FROM market_offers WHERE "
                + where + " ORDER BY id DESC LIMIT 200")) {
            for (int i = 0; i < args.length; i++) {
                statement.setString(i + 1, args[i]);
            }
            try (ResultSet rs = statement.executeQuery()) {
                while (rs.next()) {
                    result.add(new Offer(rs.getLong(1), rs.getString(2), rs.getString(3), rs.getString(4), rs.getString(5),
                        rs.getString(6), rs.getLong(7), rs.getString(8), rs.getLong(9)));
                }
            }
        }
        return result;
    }

    public synchronized Offer offer(long id) throws SQLException {
        List<Offer> found = offers("id = ?", Long.toString(id));
        return found.isEmpty() ? null : found.get(0);
    }

    public synchronized long addOffer(String owner, String give, String giveView, String want, long at) throws SQLException {
        offersVersion++;
        try (PreparedStatement statement = connection.prepareStatement(
            "INSERT INTO market_offers(owner, give, give_view, want, status, created_at) VALUES (?, ?, ?, ?, 'open', ?)",
            Statement.RETURN_GENERATED_KEYS)) {
            statement.setString(1, owner);
            statement.setString(2, give);
            statement.setString(3, giveView);
            statement.setString(4, want);
            statement.setLong(5, at);
            statement.executeUpdate();
            try (ResultSet keys = statement.getGeneratedKeys()) {
                return keys.next() ? keys.getLong(1) : -1L;
            }
        }
    }

    /** Rewrites an open offer; false if it was no longer open. */
    public synchronized boolean updateOffer(long id, String give, String giveView, String want) throws SQLException {
        offersVersion++;
        try (PreparedStatement statement = connection.prepareStatement(
            "UPDATE market_offers SET give = ?, give_view = ?, want = ? WHERE id = ? AND status = 'open'")) {
            statement.setString(1, give);
            statement.setString(2, giveView);
            statement.setString(3, want);
            statement.setLong(4, id);
            return statement.executeUpdate() > 0;
        }
    }

    /** Moves an open offer to a final status; false if it was no longer open. */
    public synchronized boolean closeOffer(long id, String status, String buyer, long at) throws SQLException {
        offersVersion++;
        try (PreparedStatement statement = connection.prepareStatement(
            "UPDATE market_offers SET status = ?, buyer = ?, done_at = ? WHERE id = ? AND status = 'open'")) {
            statement.setString(1, status);
            statement.setString(2, buyer);
            statement.setLong(3, at);
            statement.setLong(4, id);
            return statement.executeUpdate() == 1;
        }
    }

    // ---------------------------------------------------------------- inbox

    public record InboxItem(long id, String item, String view, String source, long at) {
    }

    public synchronized List<InboxItem> inbox(String player) throws SQLException {
        List<InboxItem> result = new ArrayList<>();
        try (PreparedStatement statement = connection.prepareStatement(
            "SELECT id, item, view, source, at FROM inbox WHERE player = ? ORDER BY id")) {
            statement.setString(1, player);
            try (ResultSet rs = statement.executeQuery()) {
                while (rs.next()) {
                    result.add(new InboxItem(rs.getLong(1), rs.getString(2), rs.getString(3), rs.getString(4), rs.getLong(5)));
                }
            }
        }
        return result;
    }

    public synchronized void addInbox(String player, String item, String view, String source, long at) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(
            "INSERT INTO inbox(player, item, view, source, at) VALUES (?, ?, ?, ?, ?)")) {
            statement.setString(1, player);
            statement.setString(2, item);
            statement.setString(3, view);
            statement.setString(4, source);
            statement.setLong(5, at);
            statement.executeUpdate();
        }
    }

    public synchronized void deleteInbox(long id) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement("DELETE FROM inbox WHERE id = ?")) {
            statement.setLong(1, id);
            statement.executeUpdate();
        }
    }

    public synchronized Set<String> playersWithInbox() throws SQLException {
        Set<String> result = new HashSet<>();
        try (Statement statement = connection.createStatement();
             ResultSet rs = statement.executeQuery("SELECT DISTINCT player FROM inbox")) {
            while (rs.next()) {
                result.add(rs.getString(1));
            }
        }
        return result;
    }

    // ---------------------------------------------------------------- trade log and notices

    public synchronized long logTrade(String kind, long at, String aKey, String aName, String aItems, String bKey, String bName,
                                      String bItems, String result, String reason, String location, Long ref) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement("""
            INSERT INTO trades(kind, at, a_key, a_name, a_items, b_key, b_name, b_items, result, reason, location, ref)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)""", Statement.RETURN_GENERATED_KEYS)) {
            statement.setString(1, kind);
            statement.setLong(2, at);
            statement.setString(3, aKey);
            statement.setString(4, aName);
            statement.setString(5, aItems);
            statement.setString(6, bKey);
            statement.setString(7, bName);
            statement.setString(8, bItems);
            statement.setString(9, result);
            statement.setString(10, reason);
            statement.setString(11, location);
            if (ref == null) {
                statement.setNull(12, java.sql.Types.INTEGER);
            } else {
                statement.setLong(12, ref);
            }
            statement.executeUpdate();
            try (ResultSet keys = statement.getGeneratedKeys()) {
                return keys.next() ? keys.getLong(1) : -1L;
            }
        }
    }

    /** Updates the market log row that belongs to an offer (posted -> done or removed). */
    public synchronized void finishMarketLog(long offerId, String bKey, String bName, String bItems, String result, String reason)
        throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(
            "UPDATE trades SET b_key = ?, b_name = ?, b_items = ?, result = ?, reason = ? WHERE kind = 'market' AND ref = ?")) {
            statement.setString(1, bKey);
            statement.setString(2, bName);
            statement.setString(3, bItems);
            statement.setString(4, result);
            statement.setString(5, reason);
            statement.setLong(6, offerId);
            statement.executeUpdate();
        }
    }

    public synchronized void updateMarketLogItems(long offerId, String aItems, String bItems) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(
            "UPDATE trades SET a_items = ?, b_items = ? WHERE kind = 'market' AND ref = ?")) {
            statement.setString(1, aItems);
            statement.setString(2, bItems);
            statement.setLong(3, offerId);
            statement.executeUpdate();
        }
    }

    // ---------------------------------------------------------------- past events

    /** endedAt and result are null for an event that has just begun; {@link #finishEvent} fills them in. */
    public synchronized void logEvent(String kind, String name, long startedAt, Long endedAt, String result, String people, Long ref)
        throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(
            "INSERT INTO event_log(kind, name, started_at, ended_at, result, people, ref) VALUES (?, ?, ?, ?, ?, ?, ?)")) {
            statement.setString(1, kind);
            statement.setString(2, name);
            statement.setLong(3, startedAt);
            statement.setObject(4, endedAt);
            statement.setString(5, result);
            statement.setString(6, people);
            statement.setObject(7, ref);
            statement.executeUpdate();
        }
    }

    /** Ends the running event of this kind; ref null means the kind has no numbers (blood moon). */
    public synchronized void finishEvent(String kind, Long ref, long endedAt, String result) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(
            "UPDATE event_log SET ended_at = ?, result = ? WHERE kind = ? AND ref IS ? AND result IS NULL")) {
            statement.setLong(1, endedAt);
            statement.setString(2, result);
            statement.setString(3, kind);
            statement.setObject(4, ref);
            statement.executeUpdate();
        }
    }

    public synchronized void addNotice(String player, String text, long at) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement("INSERT INTO pending_notices(player, text, at) VALUES (?, ?, ?)")) {
            statement.setString(1, player);
            statement.setString(2, text);
            statement.setLong(3, at);
            statement.executeUpdate();
        }
    }

    public synchronized List<String> takeNotices(String player) throws SQLException {
        List<String> result = new ArrayList<>();
        try (PreparedStatement statement = connection.prepareStatement("SELECT text FROM pending_notices WHERE player = ? ORDER BY id")) {
            statement.setString(1, player);
            try (ResultSet rs = statement.executeQuery()) {
                while (rs.next()) {
                    result.add(rs.getString(1));
                }
            }
        }
        update("DELETE FROM pending_notices WHERE player = ?", player);
        return result;
    }

    // ---------------------------------------------------------------- helpers

    private List<Waypoint> waypointRows(String sql, String player) throws SQLException {
        List<Waypoint> result = new ArrayList<>();
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, player);
            try (ResultSet rs = statement.executeQuery()) {
                while (rs.next()) {
                    result.add(new Waypoint(rs.getLong(1), rs.getString(2), rs.getString(3), rs.getInt(4), rs.getInt(5),
                        rs.getInt(6), rs.getLong(7), rs.getString(8)));
                }
            }
        }
        return result;
    }

    private boolean exists(String sql, String... args) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            for (int i = 0; i < args.length; i++) {
                statement.setString(i + 1, args[i]);
            }
            try (ResultSet rs = statement.executeQuery()) {
                return rs.next();
            }
        }
    }

    private Set<String> keys(String sql, String... args) throws SQLException {
        Set<String> result = new HashSet<>();
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            for (int i = 0; i < args.length; i++) {
                statement.setString(i + 1, args[i]);
            }
            try (ResultSet rs = statement.executeQuery()) {
                while (rs.next()) {
                    result.add(rs.getString(1));
                }
            }
        }
        return result;
    }

    private void update(String sql, String... args) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            for (int i = 0; i < args.length; i++) {
                statement.setString(i + 1, args[i]);
            }
            statement.executeUpdate();
        }
    }
}
