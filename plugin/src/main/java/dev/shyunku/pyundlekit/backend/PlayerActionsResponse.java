package dev.shyunku.pyundlekit.backend;

import java.util.List;

public record PlayerActionsResponse(
    List<PlayerActionResponse> items
) {
}
