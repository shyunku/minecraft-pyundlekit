package dev.shyunku.pyundlekit.achievement;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** The menu shows the achievements in one fixed order (#103). */
class AchievementOrderTest {
    private static final List<AchievementDef> DEFS = List.of(
        def("a_2", "a", 20, false), def("secret", "a", 5, true), def("b_1", "b:x", 1, false),
        def("a_1", "a", 10, false), def("c", "c", 1, false), def("b_2", "b:y", 2, false));

    @Test
    void lockedOnesAreGroupedByStepAndHiddenOnesComeLast() {
        assertEquals(List.of("a_1", "a_2", "b_1", "b_2", "c", "secret"), ids(AchievementOrder.sort(DEFS, Map.of())));
    }

    @Test
    void unlockedOnesComeFirstLatestFirst() {
        Map<String, UnlockedAchievementEntry> unlocked = Map.of("a_1", at("a_1", 100), "secret", at("secret", 300), "c", at("c", 200));
        assertEquals(List.of("secret", "c", "a_1", "a_2", "b_1", "b_2"), ids(AchievementOrder.sort(DEFS, unlocked)));
    }

    @Test
    void realListKeepsTheWrittenOrderAndLosesNothing() {
        List<String> written = new ArrayList<>(AchievementDefs.DEFS.keySet());
        // The last one written is the last one listed, so the map no longer shuffles.
        assertEquals(AchievementDefs.ALL_ACHIEVEMENTS_ID, written.getLast());
        List<String> sorted = ids(AchievementOrder.sort(AchievementDefs.DEFS.values(), Map.of()));
        assertEquals(written.size(), sorted.size());
        assertEquals(new HashSet<>(written), new HashSet<>(sorted));
        int firstHidden = (int) AchievementDefs.DEFS.values().stream().filter(d -> !d.hidden()).count();
        assertTrue(sorted.subList(firstHidden, sorted.size()).stream().allMatch(id -> AchievementDefs.DEFS.get(id).hidden()));
    }

    private static AchievementDef def(String id, String stat, long threshold, boolean hidden) {
        return new AchievementDef(id, id, stat, threshold, 1, hidden);
    }

    private static UnlockedAchievementEntry at(String id, long second) {
        return new UnlockedAchievementEntry(id, id, 1, null, false, Instant.ofEpochSecond(second), 1);
    }

    private static List<String> ids(List<AchievementDef> definitions) {
        return definitions.stream().map(AchievementDef::id).toList();
    }
}
