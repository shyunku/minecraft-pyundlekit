package dev.shyunku.pyundlekit.achievement;

public record AchievementUnlockResult(
    AchievementDef definition,
    long statValue,
    int awardedPoints,
    boolean firstUnlock,
    /** 1-based order of this unlock on the server (1 = first). */
    int order
) {
}
