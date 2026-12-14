package dev.shyunku.pyundlekit.backend;

public record PlayerActionResponse(
    long id,
    String actionType,
    String playerName,
    String uuid,
    String reason,
    String createdAt,
    Boolean adminEnabled
) {
}
