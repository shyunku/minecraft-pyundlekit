package dev.shyunku.pyundlekit.achievement;

import java.time.Instant;
import java.time.LocalDate;

public record PlayerAchievementProfile(
    String playerKey,
    String playerName,
    Instant firstJoinedAt,
    Instant lastJoinedAt,
    Instant lastQuitAt,
    LocalDate lastSeenDate,
    int consecutiveDays,
    Instant lastDeathAt,
    String lastDeathWorld,
    Integer lastDeathX,
    Integer lastDeathY,
    Integer lastDeathZ
) {
}
