package dev.shyunku.pyundlekit.client;

import com.mojang.logging.LogUtils;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;

/**
 * Starts the game in Korean the very first time, for those who did not install with the kit (#76). Done once,
 * marked by the same file the kit writes. The game puts a language into options.txt whenever it saves, so a
 * file that has one belongs to somebody who already played: it stays as it is, English too.
 */
final class FirstLanguage {
    private FirstLanguage() {
    }

    /** Has to run before the game reads options.txt. */
    static void choose(Path gameFolder) {
        try {
            Path mark = gameFolder.resolve(".pyundle-lang");
            if (Files.exists(mark)) {
                return;
            }
            Path options = gameFolder.resolve("options.txt");
            String text = Files.exists(options) ? Files.readString(options) : "";
            if (text.lines().noneMatch(line -> line.startsWith("lang:"))) {
                String before = text.isEmpty() || text.endsWith("\n") ? "" : "\r\n";
                Files.writeString(options, before + "lang:ko_kr\r\n", StandardCharsets.UTF_8, StandardOpenOption.CREATE, StandardOpenOption.APPEND);
            }
            Files.writeString(mark, "ko_kr\r\n");
        } catch (IOException | RuntimeException exception) {
            LogUtils.getLogger().warn("The first language could not be set", exception);
        }
    }
}
