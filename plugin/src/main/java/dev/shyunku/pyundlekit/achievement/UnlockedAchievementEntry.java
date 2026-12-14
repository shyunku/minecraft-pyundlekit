package dev.shyunku.pyundlekit.achievement;

import java.time.Instant;

public record UnlockedAchievementEntry(
    String achievementId,
    String achievementName,
    int awardedPoints,
    String firstPlayerName,
    boolean selfFirstUnlock,
    Instant unlockedAt
) {
}
