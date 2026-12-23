package dev.shyunku.pyundlekit.social;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

import java.nio.file.Path;
import java.sql.DriverManager;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** What is kept for the menu is dropped by every change. */
class SocialRepositoryTest {
    @TempDir
    Path folder;

    private interface Change {
        void run() throws Exception;
    }

    private static void changes(SocialRepository repository, Change change) throws Exception {
        long before = repository.offersVersion();
        assertEquals(before, repository.offersVersion());
        change.run();
        assertNotEquals(before, repository.offersVersion());
    }

    @Test
    void offersVersionFollowsEveryChange() throws Exception {
        Path file = folder.resolve("social.sqlite3");
        try (SocialRepository repository = new SocialRepository(file)) {
            changes(repository, () -> repository.addOffer("a", "[]", "[]", "[]", 1));
            changes(repository, () -> repository.updateOffer(1, "[]", "[]", "[1]"));
            changes(repository, () -> repository.closeOffer(1, "done", "b", 2));
            changes(repository, () -> {
                try (var other = DriverManager.getConnection("jdbc:sqlite:" + file); var statement = other.createStatement()) {
                    statement.execute("UPDATE market_offers SET status = 'open'");
                }
            });
        }
    }

    @Test
    void reputationFollowsVotes() throws Exception {
        try (SocialRepository repository = new SocialRepository(folder.resolve("social.sqlite3"))) {
            repository.addVote("a", "b", 1, "2026-12-23", 1);
            assertEquals(Map.of("b", 1), repository.allReputation());
            repository.addVote("c", "b", 1, "2026-12-23", 2);
            repository.addVote("a", "c", -1, "2026-12-22", 3);
            assertEquals(Map.of("b", 2, "c", -1), repository.allReputation());
            assertEquals(Set.of("b"), repository.votedOn("a", "2026-12-23"));
        }
    }
}
