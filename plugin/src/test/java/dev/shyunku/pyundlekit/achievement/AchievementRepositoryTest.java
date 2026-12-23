package dev.shyunku.pyundlekit.achievement;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.nio.file.Path;
import java.sql.DriverManager;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Grouped writes: seen at once by the plugin, by other readers after flush(), and kept by close(). */
class AchievementRepositoryTest {
    @TempDir
    Path folder;

    @Test
    void writesAreStoredByFlushAndClose() throws Exception {
        Path file = folder.resolve("achievements.sqlite3");
        try (AchievementRepository plugin = new AchievementRepository(file)) {
            plugin.addStat("a", "block_break", 2, Instant.now());
            assertEquals(2, plugin.getStat("a", "block_break"));
            plugin.flush();
            try (AchievementRepository reader = new AchievementRepository(file)) {
                assertEquals(2, reader.getStat("a", "block_break"));
            }
            plugin.addStat("a", "block_break", 3, Instant.now());
        }
        try (AchievementRepository again = new AchievementRepository(file)) {
            assertEquals(5, again.getStat("a", "block_break"));
        }
    }

    /** The menu's lists are kept between reads: an unlock, a new name or another program's write has to show at once. */
    @Test
    void keptListsFollowEveryChange() throws Exception {
        Path file = folder.resolve("achievements.sqlite3");
        List<AchievementDef> defs = AchievementDefs.DEFS.values().stream().filter(d -> !d.id().equals(AchievementDefs.ALL_ACHIEVEMENTS_ID)).limit(2).toList();
        Instant now = Instant.parse("2026-12-23T03:00:00Z");
        try (AchievementRepository plugin = new AchievementRepository(file)) {
            assertEquals(List.of(), plugin.getAllLeaderboardEntries());
            plugin.createProfile("a", "Gildong", now, LocalDate.of(2026, 12, 23));
            plugin.createProfile("b", "Chunhyang", now, LocalDate.of(2026, 12, 23));
            assertEquals(2, plugin.getAllLeaderboardEntries().size());
            assertEquals(List.of(), plugin.getUnlockedAchievements("a"));
            assertEquals(List.of(), plugin.getVisibleLockedAchievements("b"));

            plugin.unlockAchievement("a", "Gildong", defs.get(0), 1, now);
            assertEquals(1, plugin.getUnlockedAchievements("a").size());
            assertEquals(1, plugin.getVisibleLockedAchievements("b").size());
            assertEquals("a", plugin.getAllLeaderboardEntries().getFirst().playerKey());
            assertEquals(1, plugin.getAllLeaderboardEntries().getFirst().unlocked());
            plugin.unlockAchievement("b", "Chunhyang", defs.get(0), 1, now);
            assertEquals(0, plugin.getVisibleLockedAchievements("b").size());
            assertEquals(2, plugin.getUnlockedAchievements("b").getFirst().order());

            plugin.updateQuitState("a", "Gildong2", now);
            assertEquals("Gildong2", plugin.getAllLeaderboardEntries().getFirst().playerName());
            plugin.flush();
            try (var other = DriverManager.getConnection("jdbc:sqlite:" + file); var statement = other.createStatement()) {
                statement.execute("DELETE FROM achievement_unlocks WHERE player_key = 'a'");
            }
            plugin.flush();
            assertEquals(0, plugin.getUnlockedAchievements("a").size());
            assertEquals("b", plugin.getAllLeaderboardEntries().getFirst().playerKey());

            plugin.addStat("a", "mob_kill", 4, now);
            plugin.addStat("a", "playtime", 60, now);
            assertEquals(Map.of("mob_kill", 4L, "playtime", 60L), plugin.getStats("a"));
        }
    }
}
