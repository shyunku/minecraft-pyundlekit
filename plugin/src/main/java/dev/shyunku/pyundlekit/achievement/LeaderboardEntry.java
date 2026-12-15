package dev.shyunku.pyundlekit.achievement;

public record LeaderboardEntry(
    int rank,
    String playerKey,
    String playerName,
    long score,
    int unlocked
) {
}
