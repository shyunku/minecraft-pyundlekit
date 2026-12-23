package dev.shyunku.pyundlekit.achievement;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.nio.file.Path;
import java.time.Instant;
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
}
