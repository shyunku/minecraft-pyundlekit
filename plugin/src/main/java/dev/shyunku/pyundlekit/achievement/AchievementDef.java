package dev.shyunku.pyundlekit.achievement;

/**
 * hidden: the tile stays "???" until the player unlocks it, even after someone else found it.
 */
public record AchievementDef(
    String id,
    String name,
    String statKey,
    long threshold,
    int points,
    boolean hidden
) {
}
