package dev.shyunku.pyundlekit.achievement;

public record AchievementDef(
    String id,
    String name,
    String statKey,
    long threshold,
    int points
) {
}
