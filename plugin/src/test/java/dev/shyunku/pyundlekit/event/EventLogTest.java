package dev.shyunku.pyundlekit.event;

import static org.junit.jupiter.api.Assertions.assertEquals;

import dev.shyunku.pyundlekit.social.SocialRepository;
import java.nio.file.Path;
import java.sql.DriverManager;
import java.util.ArrayList;
import java.util.List;
import java.util.logging.Logger;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class EventLogTest {
    @TempDir
    Path dir;

    private List<String> rows(Path file) throws Exception {
        List<String> list = new ArrayList<>();
        try (var c = DriverManager.getConnection("jdbc:sqlite:" + file);
             var r = c.createStatement().executeQuery("SELECT kind, result, people, ref, ended_at - started_at AS took FROM event_log ORDER BY id")) {
            while (r.next()) {
                list.add(r.getString(1) + " " + r.getString(2) + " " + r.getString(3) + " " + r.getString(4) + " " + (r.getObject(5) == null ? "open" : r.getLong(5) / 1000));
            }
        }
        return list;
    }

    @Test
    void endsOnlyTheEventThatRuns() throws Exception {
        Path file = dir.resolve("social.sqlite3");
        try (SocialRepository repository = new SocialRepository(file)) {
            EventLog log = new EventLog(repository, Logger.getAnonymousLogger());
            log.bloodStarted();
            log.meteorLanded(1);
            log.meteorLanded(2);
            log.boss("그레이브키퍼", 581, "killed", List.of("Gildong", "Chunhyang"));
            log.meteorMined(2);
            log.bloodEnded(true);
            log.bloodStarted();
            log.bloodEnded(false);
        }
        assertEquals(List.of("blood dawn [] null 0", "meteor null [] 1 open", "meteor mined [] 2 0",
            "boss killed [\"Gildong\",\"Chunhyang\"] null 581", "blood stopped [] null 0"), rows(file));
    }

    @Test
    void doesNothingWithoutADatabase() {
        new EventLog(null, Logger.getAnonymousLogger()).bloodStarted();
    }
}
