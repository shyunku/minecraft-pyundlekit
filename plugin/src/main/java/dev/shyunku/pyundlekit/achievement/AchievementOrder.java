package dev.shyunku.pyundlekit.achievement;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Order of the achievement list in the menu (#103). */
public final class AchievementOrder {
    private AchievementOrder() {
    }

    /**
     * Unlocked ones first, latest first. Then the locked ones: each series together from its lowest step, series in the
     * order they are written. Locked hidden ones come last, since a place inside a series would give them away.
     */
    public static List<AchievementDef> sort(Collection<AchievementDef> definitions, Map<String, UnlockedAchievementEntry> unlocked) {
        List<AchievementDef> done = new ArrayList<>();
        Map<String, List<AchievementDef>> series = new LinkedHashMap<>();
        List<AchievementDef> hidden = new ArrayList<>();
        for (AchievementDef definition : definitions) {
            if (unlocked.containsKey(definition.id())) {
                done.add(definition);
            } else if (definition.hidden()) {
                hidden.add(definition);
            } else {
                series.computeIfAbsent(AchievementIcons.baseKey(definition), key -> new ArrayList<>()).add(definition);
            }
        }
        done.sort(Comparator.comparing((AchievementDef definition) -> {
            Instant at = unlocked.get(definition.id()).unlockedAt();
            return at == null ? Instant.EPOCH : at;
        }).reversed());

        List<AchievementDef> result = new ArrayList<>(done);
        for (List<AchievementDef> steps : series.values()) {
            steps.sort(Comparator.comparingLong(AchievementDef::threshold));
            result.addAll(steps);
        }
        result.addAll(hidden);
        return result;
    }
}
