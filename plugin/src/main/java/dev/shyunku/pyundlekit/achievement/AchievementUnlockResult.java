package dev.shyunku.pyundlekit.achievement;

public record AchievementUnlockResult(
    AchievementDef definition,
    long statValue,
    int awardedPoints,
    boolean firstUnlock
) {
}
