package dev.shyunku.pyundlekit.achievement;

import java.time.Instant;

public record UnlockedAchievementEntry(
    String achievementId,
    String achievementName,
    int awardedPoints,
    String firstPlayerName,
    boolean selfFirstUnlock,
    Instant unlockedAt,
    /** 1-based order of this unlock on the server, by insertion order. */
    int order
) {
}
