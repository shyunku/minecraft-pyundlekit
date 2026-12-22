package dev.shyunku.pyundlekit.achievement;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.LocalDate;
import java.util.HashSet;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class TitleDefsTest {
    /** A worn title is public, so it must not be the name of any achievement; and every title comes from a real one. */
    @Test
    void titlesAreUniqueAndNeverAnAchievementName() {
        Set<String> achievements = new HashSet<>();
        AchievementDefs.DEFS.values().forEach(def -> achievements.add(def.name().replace(" ", "")));
        Set<String> names = new HashSet<>();
        Set<Integer> colors = new HashSet<>();
        for (TitleDefs.Title title : TitleDefs.all()) {
            assertNotNull(AchievementDefs.DEFS.get(title.id()), title.id());
            assertFalse(achievements.contains(title.name().replace(" ", "")), title.name());
            assertTrue(names.add(title.name().replace(" ", "")), title.name());
            assertTrue(colors.add(title.color()), title.name());
        }
        assertEquals(30, names.size());
    }

    @Test
    void wornTitleIsStored(@TempDir Path dir) throws Exception {
        Path file = dir.resolve("a.sqlite3");
        try (AchievementRepository repository = new AchievementRepository(file)) {
            repository.createProfile("p", "P", Instant.now(), LocalDate.now());
            assertNull(repository.getEquippedTitle("p"));
            repository.setEquippedTitle("p", "wood_6");
        }
        // opened again: the column is added once and the value is kept
        try (AchievementRepository repository = new AchievementRepository(file)) {
            assertEquals("wood_6", repository.getEquippedTitle("p"));
            repository.setEquippedTitle("p", null);
            assertNull(repository.getEquippedTitle("p"));
            assertNull(repository.getEquippedTitle("nobody"));
        }
        assertTrue(Files.exists(file));
    }
}
