package dev.shyunku.pyundlekit.server;

import java.util.Map;

public record ServerStateSnapshot(
    String difficulty,
    Map<String, Boolean> booleanGamerules,
    Map<String, Integer> integerGamerules
) {
}
