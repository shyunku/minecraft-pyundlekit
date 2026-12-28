package dev.shyunku.pyundlekit.menu;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;

/** How each achievement is earned, read from the last column of docs/achievement.md (bundled in the jar). */
final class AchievementConditions {
    /** Columns of the achievement tables: id, stat, threshold, points, condition. */
    private static final int COLUMNS = 5;
    private static final Map<String, String> CONDITIONS = load();

    private AchievementConditions() {
    }

    static String of(String id) {
        return CONDITIONS.getOrDefault(id, "");
    }

    private static Map<String, String> load() {
        Map<String, String> map = new HashMap<>();
        try (InputStream in = AchievementConditions.class.getResourceAsStream("/achievement.md")) {
            if (in == null) {
                return map;
            }
            BufferedReader reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
            String line;
            while ((line = reader.readLine()) != null) {
                // table rows: | `id` | stat | threshold | points | condition |
                if (!line.startsWith("| `")) {
                    continue;
                }
                String[] cells = line.split("\\|");
                // the title table further down has three columns and would put its color here (#105)
                if (cells.length != COLUMNS + 1) {
                    continue;
                }
                String id = cells[1].trim().replace("`", "");
                String condition = cells[cells.length - 1].trim();
                if (!id.isEmpty() && !condition.isEmpty()) {
                    map.put(id, condition.replace("`", "").replaceFirst("^\\(숨김\\) ", ""));
                }
            }
        } catch (IOException ignored) {
            // no conditions: the tooltip just leaves the line out
        }
        return map;
    }
}
