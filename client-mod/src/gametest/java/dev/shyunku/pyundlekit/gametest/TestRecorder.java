package dev.shyunku.pyundlekit.gametest;

import java.util.ArrayList;
import java.util.List;

/** What TestRecorderMixin saw since the last clear. Filled and read on the client thread. */
public final class TestRecorder {
    public record Heard(String sound, long millis) {
    }

    private static final List<Heard> SOUNDS = new ArrayList<>();
    private static final List<String> CHAT = new ArrayList<>();

    private TestRecorder() {
    }

    public static void sound(String id) {
        SOUNDS.add(new Heard(id, System.currentTimeMillis()));
    }

    public static void chat(String line) {
        CHAT.add(line);
    }

    public static List<Heard> sounds() {
        return List.copyOf(SOUNDS);
    }

    public static List<String> chat() {
        return List.copyOf(CHAT);
    }

    public static void clear() {
        SOUNDS.clear();
        CHAT.clear();
    }
}
