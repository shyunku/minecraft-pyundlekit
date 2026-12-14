package dev.shyunku.pyundlekit.achievement;

import java.time.Instant;

public record VisibleAchievementEntry(
    String achievementId,
    String achievementName,
    Instant unlockedAt
) {
}
