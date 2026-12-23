package dev.shyunku.pyundlekit.event;

import com.google.gson.JsonArray;
import dev.shyunku.pyundlekit.social.SocialRepository;
import java.sql.SQLException;
import java.util.List;
import java.util.logging.Logger;

/** Past boss fights, blood moons and meteors for the admin page (#52). Does nothing when the social database is off. */
public final class EventLog {
    private final SocialRepository repository;
    private final Logger log;

    public EventLog(SocialRepository repository, Logger log) {
        this.repository = repository;
        this.log = log;
    }

    private interface Write {
        void run() throws SQLException;
    }

    private void write(Write write) {
        if (repository == null) {
            return;
        }
        try {
            write.run();
        } catch (SQLException exception) {
            log.warning("event log: " + exception.getMessage());
        }
    }

    /** result: killed, failed or closed. */
    public void boss(String name, int seconds, String result, List<String> players) {
        long now = System.currentTimeMillis();
        JsonArray people = new JsonArray();
        players.forEach(people::add);
        write(() -> repository.logEvent("boss", name, now - seconds * 1000L, now, result, people.toString(), null));
    }

    void bloodStarted() {
        write(() -> repository.logEvent("blood", "블러드문", System.currentTimeMillis(), null, null, "[]", null));
    }

    void bloodEnded(boolean dawn) {
        write(() -> repository.finishEvent("blood", null, System.currentTimeMillis(), dawn ? "dawn" : "stopped"));
    }

    void meteorLanded(long id) {
        write(() -> repository.logEvent("meteor", "운석", System.currentTimeMillis(), null, null, "[]", id));
    }

    void meteorMined(long id) {
        write(() -> repository.finishEvent("meteor", id, System.currentTimeMillis(), "mined"));
    }
}
