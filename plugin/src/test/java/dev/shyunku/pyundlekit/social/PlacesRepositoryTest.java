package dev.shyunku.pyundlekit.social;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.sql.DriverManager;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Coordinates kept on screen and places of death. */
class PlacesRepositoryTest {
    @TempDir
    Path folder;

    @Test
    void aCoordinateIsShownUntilItsOwnerHidesIt() throws Exception {
        try (SocialRepository repository = new SocialRepository(folder.resolve("social.sqlite3"))) {
            long home = repository.addWaypoint("a", "home", 1, 2, 3, 1);
            assertEquals(Set.of(home), repository.shownWaypoints("a"));
            repository.showWaypoint("b", home, false);
            assertEquals(Set.of(home), repository.shownWaypoints("a"));
            repository.showWaypoint("a", home, false);
            assertEquals(Set.of(), repository.shownWaypoints("a"));
            repository.showWaypoint("a", home, true);
            assertEquals(Set.of(home), repository.shownWaypoints("a"));
        }
    }

    @Test
    void coordinatesOfAnOlderVersionStayAndAreShownUntilHidden() throws Exception {
        Path file = folder.resolve("social.sqlite3");
        try (var old = DriverManager.getConnection("jdbc:sqlite:" + file); var statement = old.createStatement()) {
            statement.execute("CREATE TABLE waypoints (id INTEGER PRIMARY KEY AUTOINCREMENT, player TEXT NOT NULL, name TEXT NOT NULL,"
                + " x INTEGER NOT NULL, y INTEGER NOT NULL, z INTEGER NOT NULL, created_at INTEGER NOT NULL)");
            statement.execute("INSERT INTO waypoints(player, name, x, y, z, created_at) VALUES ('a', 'home', 1, 2, 3, 4)");
        }
        for (int start = 0; start < 2; start++) {
            try (SocialRepository repository = new SocialRepository(file)) {
                assertEquals("home", repository.waypoints("a").getFirst().name());
                assertEquals(start == 0 ? Set.of(1L) : Set.of(), repository.shownWaypoints("a"));
                repository.showWaypoint("a", 1, false);
            }
        }
    }

    @Test
    void aPlaceOfDeathIsKeptOverARestart() throws Exception {
        Path file = folder.resolve("social.sqlite3");
        long id;
        try (SocialRepository repository = new SocialRepository(file)) {
            id = repository.addDeathPlace("a", "minecraft:overworld", 1.5, 64, -2.5, 10, "[]");
            assertTrue(repository.deathPlaces().getFirst().shown());
            repository.updateDeathPlace(id, 4, 60, 5, false, "[1]");
        }
        try (SocialRepository repository = new SocialRepository(file)) {
            SocialRepository.DeathPlace place = repository.deathPlaces().getFirst();
            assertEquals(new SocialRepository.DeathPlace(id, "a", "minecraft:overworld", 4, 60, 5, false, 10, "[1]"), place);
            assertFalse(place.shown());
            repository.deleteDeathPlace(id);
            assertEquals(0, repository.deathPlaces().size());
        }
    }
}
