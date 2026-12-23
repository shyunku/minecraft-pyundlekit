package dev.shyunku.pyundlekit.achievement;

import java.io.Closeable;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public final class AchievementRepository implements Closeable {
    private static final String BLOCK_BREAK_SCORE_REBALANCE_V2_STAT = "migration:block_break_score_v2";
    private static final String BLOCK_BREAK_SCORE_REBALANCE_V3_STAT = "migration:block_break_score_v3";
    private final Connection connection;
    // What every menu shows, kept until an unlock or a name changes it. Reading it took most of the time a menu costs.
    private final Map<String, List<UnlockedAchievementEntry>> unlockedOf = new HashMap<>();
    private final Map<String, List<VisibleAchievementEntry>> visibleOf = new HashMap<>();
    private List<LeaderboardEntry> ranking;
    /** SQLite's number for writes by other programs. */
    private long outsideWrites = -1L;

    public AchievementRepository(Path databasePath) throws SQLException {
        this.connection = DriverManager.getConnection("jdbc:sqlite:" + databasePath.toAbsolutePath());
        this.connection.setAutoCommit(true);
        initializeSchema();
        // Every write on its own waits for the disk (about 5 ms), and the counters write on the main thread for each
        // block broken: writes are grouped and flush() stores them once a second.
        this.connection.setAutoCommit(false);
    }

    /** Stores the writes made since the last call. After a failure they stay pending for the next call. */
    public synchronized void flush() throws SQLException {
        if (!connection.isClosed()) {
            connection.commit();
        }
    }

    private void unlocksChanged() {
        unlockedOf.clear();
        visibleOf.clear();
        ranking = null;
    }

    private void noticeOutsideWrites() throws SQLException {
        try (Statement statement = connection.createStatement(); ResultSet resultSet = statement.executeQuery("PRAGMA data_version")) {
            long now = resultSet.next() ? resultSet.getLong(1) : 0L;
            if (now != outsideWrites) {
                outsideWrites = now;
                unlocksChanged();
            }
        }
    }

    public synchronized PlayerAchievementProfile loadProfile(String playerKey) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement("""
            SELECT
                player_name,
                first_joined_at,
                last_joined_at,
                last_quit_at,
                last_seen_date,
                consecutive_days,
                last_death_at,
                last_death_world,
                last_death_x,
                last_death_y,
                last_death_z
            FROM player_profiles
            WHERE player_key = ?
            """)) {
            statement.setString(1, playerKey);

            try (ResultSet resultSet = statement.executeQuery()) {
                if (!resultSet.next()) {
                    return null;
                }

                return new PlayerAchievementProfile(
                    playerKey,
                    resultSet.getString("player_name"),
                    parseInstant(resultSet.getString("first_joined_at")),
                    parseInstant(resultSet.getString("last_joined_at")),
                    parseInstant(resultSet.getString("last_quit_at")),
                    parseLocalDate(resultSet.getString("last_seen_date")),
                    resultSet.getInt("consecutive_days"),
                    parseInstant(resultSet.getString("last_death_at")),
                    resultSet.getString("last_death_world"),
                    getNullableInt(resultSet, "last_death_x"),
                    getNullableInt(resultSet, "last_death_y"),
                    getNullableInt(resultSet, "last_death_z")
                );
            }
        }
    }

    public synchronized void createProfile(String playerKey, String playerName, Instant now, LocalDate today) throws SQLException {
        ranking = null;
        try (PreparedStatement statement = connection.prepareStatement("""
            INSERT INTO player_profiles (
                player_key, player_name, first_joined_at, last_joined_at, last_quit_at, last_seen_date, consecutive_days, last_death_at
            ) VALUES (?, ?, ?, ?, NULL, ?, ?, NULL)
            """)) {
            statement.setString(1, playerKey);
            statement.setString(2, playerName);
            statement.setString(3, now.toString());
            statement.setString(4, now.toString());
            statement.setString(5, today.toString());
            statement.setInt(6, 1);
            statement.executeUpdate();
        }
    }

    public synchronized void updateJoinState(
        String playerKey,
        String playerName,
        Instant joinedAt,
        LocalDate seenDate,
        int consecutiveDays
    ) throws SQLException {
        ranking = null;
        try (PreparedStatement statement = connection.prepareStatement("""
            UPDATE player_profiles
            SET player_name = ?, last_joined_at = ?, last_seen_date = ?, consecutive_days = ?
            WHERE player_key = ?
            """)) {
            statement.setString(1, playerName);
            statement.setString(2, joinedAt.toString());
            statement.setString(3, seenDate.toString());
            statement.setInt(4, consecutiveDays);
            statement.setString(5, playerKey);
            statement.executeUpdate();
        }
    }

    public synchronized void updateQuitState(String playerKey, String playerName, Instant quitAt) throws SQLException {
        ranking = null;
        try (PreparedStatement statement = connection.prepareStatement("""
            UPDATE player_profiles
            SET player_name = ?, last_quit_at = ?
            WHERE player_key = ?
            """)) {
            statement.setString(1, playerName);
            statement.setString(2, quitAt.toString());
            statement.setString(3, playerKey);
            statement.executeUpdate();
        }
    }

    public synchronized void updateDeathState(
        String playerKey,
        String playerName,
        Instant deathAt,
        String deathWorld,
        int deathX,
        int deathY,
        int deathZ
    ) throws SQLException {
        ranking = null;
        try (PreparedStatement statement = connection.prepareStatement("""
            UPDATE player_profiles
            SET player_name = ?, last_death_at = ?, last_death_world = ?, last_death_x = ?, last_death_y = ?, last_death_z = ?
            WHERE player_key = ?
            """)) {
            statement.setString(1, playerName);
            statement.setString(2, deathAt.toString());
            statement.setString(3, deathWorld);
            statement.setInt(4, deathX);
            statement.setInt(5, deathY);
            statement.setInt(6, deathZ);
            statement.setString(7, playerKey);
            statement.executeUpdate();
        }
    }

    public synchronized long getStat(String playerKey, String statKey) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement("""
            SELECT stat_value
            FROM player_stats
            WHERE player_key = ? AND stat_key = ?
            """)) {
            statement.setString(1, playerKey);
            statement.setString(2, statKey);

            try (ResultSet resultSet = statement.executeQuery()) {
                if (!resultSet.next()) {
                    return 0L;
                }
                return resultSet.getLong("stat_value");
            }
        }
    }

    /** All of a player's stats in one read. */
    public synchronized Map<String, Long> getStats(String playerKey) throws SQLException {
        Map<String, Long> stats = new HashMap<>();
        try (PreparedStatement statement = connection.prepareStatement("SELECT stat_key, stat_value FROM player_stats WHERE player_key = ?")) {
            statement.setString(1, playerKey);
            try (ResultSet resultSet = statement.executeQuery()) {
                while (resultSet.next()) {
                    stats.put(resultSet.getString(1), resultSet.getLong(2));
                }
            }
        }
        return stats;
    }

    public synchronized boolean hasStat(String playerKey, String statKey) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement("""
            SELECT 1
            FROM player_stats
            WHERE player_key = ? AND stat_key = ?
            LIMIT 1
            """)) {
            statement.setString(1, playerKey);
            statement.setString(2, statKey);

            try (ResultSet resultSet = statement.executeQuery()) {
                return resultSet.next();
            }
        }
    }

    public synchronized long addStat(String playerKey, String statKey, long delta, Instant now) throws SQLException {
        long nextValue = getStat(playerKey, statKey) + delta;
        upsertStat(playerKey, statKey, nextValue, now);
        return nextValue;
    }

    public synchronized long setStatMax(String playerKey, String statKey, long candidate, Instant now) throws SQLException {
        boolean exists = hasStat(playerKey, statKey);
        long current = exists ? getStat(playerKey, statKey) : candidate;
        long nextValue = exists ? Math.max(current, candidate) : candidate;
        if (!exists || nextValue != current) {
            upsertStat(playerKey, statKey, nextValue, now);
        }
        return nextValue;
    }

    public synchronized long setStatMin(String playerKey, String statKey, long candidate, Instant now) throws SQLException {
        boolean exists = hasStat(playerKey, statKey);
        long current = exists ? getStat(playerKey, statKey) : candidate;
        long nextValue = exists ? Math.min(current, candidate) : candidate;
        if (!exists || nextValue != current) {
            upsertStat(playerKey, statKey, nextValue, now);
        }
        return nextValue;
    }

    public synchronized int countStatsByPrefix(String playerKey, String prefix) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement("""
            SELECT COUNT(*)
            FROM player_stats
            WHERE player_key = ? AND stat_key LIKE ?
            """)) {
            statement.setString(1, playerKey);
            statement.setString(2, prefix + "%");

            try (ResultSet resultSet = statement.executeQuery()) {
                return resultSet.next() ? resultSet.getInt(1) : 0;
            }
        }
    }

    public synchronized boolean hasUnlocked(String playerKey, String achievementId) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement("""
            SELECT 1
            FROM achievement_unlocks
            WHERE player_key = ? AND achievement_id = ?
            LIMIT 1
            """)) {
            statement.setString(1, playerKey);
            statement.setString(2, achievementId);

            try (ResultSet resultSet = statement.executeQuery()) {
                return resultSet.next();
            }
        }
    }

    public synchronized AchievementUnlockResult unlockAchievement(
        String playerKey,
        String playerName,
        AchievementDef definition,
        long statValue,
        Instant now
    ) throws SQLException {
        if (hasUnlocked(playerKey, definition.id())) {
            return null;
        }
        unlocksChanged();

        boolean firstUnlock = !hasAnyUnlock(definition.id());
        int awardedPoints = definition.points() * (firstUnlock ? 2 : 1);

        try (PreparedStatement statement = connection.prepareStatement("""
            INSERT INTO achievement_unlocks (
                player_key, achievement_id, player_name, stat_value, awarded_points, first_unlock, unlocked_at
            ) VALUES (?, ?, ?, ?, ?, ?, ?)
            """)) {
            statement.setString(1, playerKey);
            statement.setString(2, definition.id());
            statement.setString(3, playerName);
            statement.setLong(4, statValue);
            statement.setInt(5, awardedPoints);
            statement.setInt(6, firstUnlock ? 1 : 0);
            statement.setString(7, now.toString());
            statement.executeUpdate();
        }

        // Methods here are synchronized on one connection, so no other unlock can slip in between.
        int order;
        try (PreparedStatement statement = connection.prepareStatement(
            "SELECT COUNT(*) FROM achievement_unlocks WHERE achievement_id = ?")) {
            statement.setString(1, definition.id());
            try (ResultSet resultSet = statement.executeQuery()) {
                order = resultSet.next() ? resultSet.getInt(1) : 1;
            }
        }

        return new AchievementUnlockResult(definition, statValue, awardedPoints, firstUnlock, order);
    }

    public synchronized int getUnlockedCount(String playerKey) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement("""
            SELECT COUNT(*)
            FROM achievement_unlocks
            WHERE player_key = ? AND achievement_id <> ?
            """)) {
            statement.setString(1, playerKey);
            statement.setString(2, AchievementDefs.ALL_ACHIEVEMENTS_ID);

            try (ResultSet resultSet = statement.executeQuery()) {
                return resultSet.next() ? resultSet.getInt(1) : 0;
            }
        }
    }

    /** Unlocks that count towards 명예의 전당: event-only achievements are left out (#46). */
    public synchronized int getUnlockedCountForAll(String playerKey) throws SQLException {
        List<String> skipped = new ArrayList<>(AchievementDefs.EVENT_ONLY_IDS);
        skipped.add(AchievementDefs.ALL_ACHIEVEMENTS_ID);
        try (PreparedStatement statement = connection.prepareStatement(
            "SELECT COUNT(*) FROM achievement_unlocks WHERE player_key = ? AND achievement_id NOT IN ("
                + String.join(", ", java.util.Collections.nCopies(skipped.size(), "?")) + ")")) {
            statement.setString(1, playerKey);
            for (int i = 0; i < skipped.size(); i++) {
                statement.setString(i + 2, skipped.get(i));
            }
            try (ResultSet resultSet = statement.executeQuery()) {
                return resultSet.next() ? resultSet.getInt(1) : 0;
            }
        }
    }

    public synchronized int applyBlockBreakScoreRebalance(Instant now) throws SQLException {
        List<String> playerKeys = new ArrayList<>();

        try (PreparedStatement statement = connection.prepareStatement("""
            SELECT player_key
            FROM player_profiles
            """);
             ResultSet resultSet = statement.executeQuery()) {
            while (resultSet.next()) {
                playerKeys.add(resultSet.getString("player_key"));
            }
        }

        int adjustedPlayers = 0;
        for (String playerKey : playerKeys) {
            if (hasStat(playerKey, BLOCK_BREAK_SCORE_REBALANCE_V3_STAT)) {
                continue;
            }

            long blockBreak = getStat(playerKey, "block_break");
            long currentScore = getStat(playerKey, "score");
            long targetBlockBreakScoreV2 = blockBreak / 10L;
            long targetBlockBreakScoreV3 = blockBreak / 2L;
            long nextScore;

            if (hasStat(playerKey, BLOCK_BREAK_SCORE_REBALANCE_V2_STAT)) {
                long refund = Math.max(0L, targetBlockBreakScoreV3 - targetBlockBreakScoreV2);
                nextScore = currentScore + refund;
            } else {
                long deduction = Math.max(0L, blockBreak - targetBlockBreakScoreV3);
                nextScore = Math.max(0L, currentScore - deduction);
            }

            upsertStat(playerKey, "score", nextScore, now);
            upsertStat(playerKey, BLOCK_BREAK_SCORE_REBALANCE_V3_STAT, 1L, now);
            adjustedPlayers++;
        }

        return adjustedPlayers;
    }

    public synchronized long getAchievementPoints(String playerKey) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement("""
            SELECT COALESCE(SUM(awarded_points), 0) AS points
            FROM achievement_unlocks
            WHERE player_key = ?
            """)) {
            statement.setString(1, playerKey);
            try (ResultSet resultSet = statement.executeQuery()) {
                return resultSet.next() ? resultSet.getLong("points") : 0L;
            }
        }
    }

    // The leaderboard ranks by achievement points, then by unlocked count. Activity
    // points still accumulate in the "score" stat but are no longer shown or ranked.
    public synchronized List<LeaderboardEntry> getTopLeaderboardEntries(int limit) throws SQLException {
        List<LeaderboardEntry> entries = new ArrayList<>();

        try (PreparedStatement statement = connection.prepareStatement("""
            WITH ranked AS (
                SELECT
                    player_profiles.player_key,
                    player_profiles.player_name,
                    COALESCE(player_score.stat_value, 0) AS score,
                    COALESCE(player_score.unlock_count, 0) AS unlock_count,
                    -- Points first, then unlocked count; full ties share a rank.
                    RANK() OVER (
                        ORDER BY COALESCE(player_score.stat_value, 0) DESC, COALESCE(player_score.unlock_count, 0) DESC
                    ) AS ranking
                FROM player_profiles
                LEFT JOIN (
                    SELECT player_key, SUM(awarded_points) AS stat_value,
                        SUM(CASE WHEN achievement_id <> 'all_achievements' THEN 1 ELSE 0 END) AS unlock_count
                    FROM achievement_unlocks
                    GROUP BY player_key
                ) AS player_score
                    ON player_score.player_key = player_profiles.player_key
            )
            SELECT ranking, player_key, player_name, score, unlock_count
            FROM ranked
            ORDER BY ranking, player_name
            LIMIT ?
            """)) {
            statement.setInt(1, limit);

            try (ResultSet resultSet = statement.executeQuery()) {
                while (resultSet.next()) {
                    entries.add(new LeaderboardEntry(
                        resultSet.getInt("ranking"),
                        resultSet.getString("player_key"),
                        resultSet.getString("player_name"),
                        resultSet.getLong("score"),
                        resultSet.getInt("unlock_count")
                    ));
                }
            }
        }

        return entries;
    }

    public synchronized List<LeaderboardEntry> getAllLeaderboardEntries() throws SQLException {
        noticeOutsideWrites();
        if (ranking != null) {
            return ranking;
        }
        List<LeaderboardEntry> entries = new ArrayList<>();

        try (PreparedStatement statement = connection.prepareStatement("""
            WITH ranked AS (
                SELECT
                    player_profiles.player_key,
                    player_profiles.player_name,
                    COALESCE(player_score.stat_value, 0) AS score,
                    COALESCE(player_score.unlock_count, 0) AS unlock_count,
                    -- Points first, then unlocked count; full ties share a rank.
                    RANK() OVER (
                        ORDER BY COALESCE(player_score.stat_value, 0) DESC, COALESCE(player_score.unlock_count, 0) DESC
                    ) AS ranking
                FROM player_profiles
                LEFT JOIN (
                    SELECT player_key, SUM(awarded_points) AS stat_value,
                        SUM(CASE WHEN achievement_id <> 'all_achievements' THEN 1 ELSE 0 END) AS unlock_count
                    FROM achievement_unlocks
                    GROUP BY player_key
                ) AS player_score
                    ON player_score.player_key = player_profiles.player_key
            )
            SELECT ranking, player_key, player_name, score, unlock_count
            FROM ranked
            ORDER BY ranking, player_name
            """)) {
            try (ResultSet resultSet = statement.executeQuery()) {
                while (resultSet.next()) {
                    entries.add(new LeaderboardEntry(
                        resultSet.getInt("ranking"),
                        resultSet.getString("player_key"),
                        resultSet.getString("player_name"),
                        resultSet.getLong("score"),
                        resultSet.getInt("unlock_count")
                    ));
                }
            }
        }

        ranking = List.copyOf(entries);
        return ranking;
    }

    public synchronized LeaderboardEntry getLeaderboardEntry(String playerKey) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement("""
            WITH ranked AS (
                SELECT
                    player_profiles.player_key,
                    player_profiles.player_name,
                    COALESCE(player_score.stat_value, 0) AS score,
                    COALESCE(player_score.unlock_count, 0) AS unlock_count,
                    -- Points first, then unlocked count; full ties share a rank.
                    RANK() OVER (
                        ORDER BY COALESCE(player_score.stat_value, 0) DESC, COALESCE(player_score.unlock_count, 0) DESC
                    ) AS ranking
                FROM player_profiles
                LEFT JOIN (
                    SELECT player_key, SUM(awarded_points) AS stat_value,
                        SUM(CASE WHEN achievement_id <> 'all_achievements' THEN 1 ELSE 0 END) AS unlock_count
                    FROM achievement_unlocks
                    GROUP BY player_key
                ) AS player_score
                    ON player_score.player_key = player_profiles.player_key
            )
            SELECT ranking, player_key, player_name, score, unlock_count
            FROM ranked
            WHERE player_key = ?
            LIMIT 1
            """)) {
            statement.setString(1, playerKey);

            try (ResultSet resultSet = statement.executeQuery()) {
                if (!resultSet.next()) {
                    return null;
                }

                return new LeaderboardEntry(
                    resultSet.getInt("ranking"),
                    resultSet.getString("player_key"),
                    resultSet.getString("player_name"),
                    resultSet.getLong("score"),
                        resultSet.getInt("unlock_count")
                );
            }
        }
    }

    public synchronized List<UnlockedAchievementEntry> getUnlockedAchievements(String playerKey) throws SQLException {
        noticeOutsideWrites();
        List<UnlockedAchievementEntry> known = unlockedOf.get(playerKey);
        if (known != null) {
            return known;
        }
        List<UnlockedAchievementEntry> entries = new ArrayList<>();

        try (PreparedStatement statement = connection.prepareStatement("""
            SELECT
                current_unlock.achievement_id,
                current_unlock.awarded_points,
                current_unlock.first_unlock,
                current_unlock.unlocked_at,
                first_unlock.player_name AS first_player_name,
                (
                    SELECT COUNT(*)
                    FROM achievement_unlocks AS earlier
                    WHERE earlier.achievement_id = current_unlock.achievement_id
                      AND earlier.rowid <= current_unlock.rowid
                ) AS unlock_order
            FROM achievement_unlocks AS current_unlock
            LEFT JOIN achievement_unlocks AS first_unlock
                ON first_unlock.achievement_id = current_unlock.achievement_id
                AND first_unlock.first_unlock = 1
            WHERE current_unlock.player_key = ?
              AND current_unlock.achievement_id <> ?
            ORDER BY current_unlock.unlocked_at DESC, current_unlock.achievement_id ASC
            """)) {
            statement.setString(1, playerKey);
            statement.setString(2, AchievementDefs.ALL_ACHIEVEMENTS_ID);

            try (ResultSet resultSet = statement.executeQuery()) {
                while (resultSet.next()) {
                    String achievementId = resultSet.getString("achievement_id");
                    AchievementDef definition = AchievementDefs.DEFS.get(achievementId);
                    if (definition == null) {
                        continue;
                    }

                    entries.add(new UnlockedAchievementEntry(
                        achievementId,
                        definition.name(),
                        resultSet.getInt("awarded_points"),
                        resultSet.getString("first_player_name"),
                        resultSet.getInt("first_unlock") == 1,
                        parseInstant(resultSet.getString("unlocked_at")),
                        resultSet.getInt("unlock_order")
                    ));
                }
            }
        }

        unlockedOf.put(playerKey, List.copyOf(entries));
        return unlockedOf.get(playerKey);
    }

    public synchronized List<VisibleAchievementEntry> getVisibleLockedAchievements(String playerKey) throws SQLException {
        noticeOutsideWrites();
        List<VisibleAchievementEntry> known = visibleOf.get(playerKey);
        if (known != null) {
            return known;
        }
        List<VisibleAchievementEntry> entries = new ArrayList<>();

        try (PreparedStatement statement = connection.prepareStatement("""
            SELECT
                first_unlock.achievement_id,
                first_unlock.unlocked_at
            FROM achievement_unlocks AS first_unlock
            WHERE first_unlock.first_unlock = 1
              AND first_unlock.achievement_id <> ?
              AND NOT EXISTS (
                  SELECT 1
                  FROM achievement_unlocks AS current_unlock
                  WHERE current_unlock.player_key = ?
                    AND current_unlock.achievement_id = first_unlock.achievement_id
              )
            ORDER BY first_unlock.unlocked_at ASC, first_unlock.achievement_id ASC
            """)) {
            statement.setString(1, AchievementDefs.ALL_ACHIEVEMENTS_ID);
            statement.setString(2, playerKey);

            try (ResultSet resultSet = statement.executeQuery()) {
                while (resultSet.next()) {
                    String achievementId = resultSet.getString("achievement_id");
                    AchievementDef definition = AchievementDefs.DEFS.get(achievementId);
                    if (definition == null) {
                        continue;
                    }

                    entries.add(new VisibleAchievementEntry(
                        achievementId,
                        definition.name(),
                        parseInstant(resultSet.getString("unlocked_at"))
                    ));
                }
            }
        }

        visibleOf.put(playerKey, List.copyOf(entries));
        return visibleOf.get(playerKey);
    }

    private boolean hasAnyUnlock(String achievementId) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement("""
            SELECT 1
            FROM achievement_unlocks
            WHERE achievement_id = ?
            LIMIT 1
            """)) {
            statement.setString(1, achievementId);
            try (ResultSet resultSet = statement.executeQuery()) {
                return resultSet.next();
            }
        }
    }

    private void upsertStat(String playerKey, String statKey, long statValue, Instant now) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement("""
            INSERT INTO player_stats (player_key, stat_key, stat_value, updated_at)
            VALUES (?, ?, ?, ?)
            ON CONFLICT(player_key, stat_key)
            DO UPDATE SET stat_value = excluded.stat_value, updated_at = excluded.updated_at
            """)) {
            statement.setString(1, playerKey);
            statement.setString(2, statKey);
            statement.setLong(3, statValue);
            statement.setString(4, now.toString());
            statement.executeUpdate();
        }
    }

    /** The achievement id of the worn title, or null. */
    public synchronized String getEquippedTitle(String playerKey) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement("SELECT equipped_title FROM player_profiles WHERE player_key = ?")) {
            statement.setString(1, playerKey);
            try (ResultSet resultSet = statement.executeQuery()) {
                return resultSet.next() ? resultSet.getString(1) : null;
            }
        }
    }

    public synchronized void setEquippedTitle(String playerKey, String titleId) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement("UPDATE player_profiles SET equipped_title = ? WHERE player_key = ?")) {
            statement.setString(1, titleId);
            statement.setString(2, playerKey);
            statement.executeUpdate();
        }
    }

    /**
     * Moves unlocks of achievements that no longer exist into achievement_unlocks_retired,
     * so they leave the list, the scores and the ranking but the records are kept.
     */
    public synchronized int retireRemovedAchievements(java.util.Collection<String> knownIds) throws SQLException {
        unlocksChanged();
        try (Statement statement = connection.createStatement()) {
            statement.execute("""
                CREATE TABLE IF NOT EXISTS achievement_unlocks_retired (
                    player_key TEXT NOT NULL,
                    achievement_id TEXT NOT NULL,
                    player_name TEXT NOT NULL,
                    stat_value INTEGER NOT NULL,
                    awarded_points INTEGER NOT NULL,
                    first_unlock INTEGER NOT NULL DEFAULT 0,
                    unlocked_at TEXT NOT NULL,
                    retired_at TEXT NOT NULL,
                    PRIMARY KEY (player_key, achievement_id)
                )
                """);
        }

        List<String> removedIds = new ArrayList<>();
        try (PreparedStatement statement = connection.prepareStatement("SELECT DISTINCT achievement_id FROM achievement_unlocks");
             ResultSet resultSet = statement.executeQuery()) {
            while (resultSet.next()) {
                String achievementId = resultSet.getString(1);
                if (!knownIds.contains(achievementId)) {
                    removedIds.add(achievementId);
                }
            }
        }

        int moved = 0;
        String retiredAt = Instant.now().toString();
        for (String achievementId : removedIds) {
            try (PreparedStatement copy = connection.prepareStatement("""
                INSERT OR REPLACE INTO achievement_unlocks_retired
                    (player_key, achievement_id, player_name, stat_value, awarded_points, first_unlock, unlocked_at, retired_at)
                SELECT player_key, achievement_id, player_name, stat_value, awarded_points, first_unlock, unlocked_at, ?
                FROM achievement_unlocks WHERE achievement_id = ?
                """);
                 PreparedStatement delete = connection.prepareStatement("DELETE FROM achievement_unlocks WHERE achievement_id = ?")) {
                copy.setString(1, retiredAt);
                copy.setString(2, achievementId);
                copy.executeUpdate();
                delete.setString(1, achievementId);
                moved += delete.executeUpdate();
            }
        }
        return moved;
    }

    private void initializeSchema() throws SQLException {
        try (Statement statement = connection.createStatement()) {
            statement.execute("""
                CREATE TABLE IF NOT EXISTS player_profiles (
                    player_key TEXT PRIMARY KEY,
                    player_name TEXT NOT NULL,
                    first_joined_at TEXT NOT NULL,
                    last_joined_at TEXT NOT NULL,
                    last_quit_at TEXT,
                    last_seen_date TEXT,
                    consecutive_days INTEGER NOT NULL DEFAULT 0,
                    last_death_at TEXT,
                    last_death_world TEXT,
                    last_death_x INTEGER,
                    last_death_y INTEGER,
                    last_death_z INTEGER
                )
                """);
            ensureColumn(statement, "player_profiles", "last_death_world", "TEXT");
            ensureColumn(statement, "player_profiles", "last_death_x", "INTEGER");
            ensureColumn(statement, "player_profiles", "last_death_y", "INTEGER");
            ensureColumn(statement, "player_profiles", "last_death_z", "INTEGER");
            ensureColumn(statement, "player_profiles", "equipped_title", "TEXT");

            statement.execute("""
                CREATE TABLE IF NOT EXISTS player_stats (
                    player_key TEXT NOT NULL,
                    stat_key TEXT NOT NULL,
                    stat_value INTEGER NOT NULL DEFAULT 0,
                    updated_at TEXT NOT NULL,
                    PRIMARY KEY (player_key, stat_key)
                )
                """);

            statement.execute("""
                CREATE TABLE IF NOT EXISTS achievement_unlocks (
                    player_key TEXT NOT NULL,
                    achievement_id TEXT NOT NULL,
                    player_name TEXT NOT NULL,
                    stat_value INTEGER NOT NULL,
                    awarded_points INTEGER NOT NULL,
                    first_unlock INTEGER NOT NULL DEFAULT 0,
                    unlocked_at TEXT NOT NULL,
                    PRIMARY KEY (player_key, achievement_id)
                )
                """);

            statement.execute("""
                CREATE INDEX IF NOT EXISTS idx_achievement_unlocks_achievement_id
                ON achievement_unlocks (achievement_id)
                """);
        }
    }

    private Instant parseInstant(String value) {
        return value == null || value.isBlank() ? null : Instant.parse(value);
    }

    private LocalDate parseLocalDate(String value) {
        return value == null || value.isBlank() ? null : LocalDate.parse(value);
    }

    private Integer getNullableInt(ResultSet resultSet, String columnLabel) throws SQLException {
        Object value = resultSet.getObject(columnLabel);
        return value instanceof Number number ? number.intValue() : null;
    }

    private void ensureColumn(Statement statement, String table, String column, String definition) throws SQLException {
        try {
            statement.execute("ALTER TABLE " + table + " ADD COLUMN " + column + " " + definition);
        } catch (SQLException exception) {
            String message = exception.getMessage();
            if (message == null || !message.toLowerCase().contains("duplicate column")) {
                throw exception;
            }
        }
    }

    @Override
    public synchronized void close() {
        try {
            flush();
        } catch (SQLException ignored) {
        }
        try {
            connection.close();
        } catch (SQLException ignored) {
        }
    }
}
