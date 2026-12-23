package dev.shyunku.pyundlekit.client;

import com.mojang.logging.LogUtils;
import java.io.IOException;
import java.io.InputStream;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.locale.Language;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;

/**
 * Simple Voice Chat's screens and key names in Korean whatever the game's language is (#76). Its own Korean is used,
 * and lines it has not translated come from assets/pyundlekit/voicechat/ko_kr.json. Without the mod nothing happens.
 */
public final class VoiceKorean {
    private static final Identifier THEIRS = Identifier.fromNamespaceAndPath("voicechat", "lang/ko_kr.json");
    private static final Identifier OURS = Identifier.fromNamespaceAndPath("pyundlekit", "voicechat/ko_kr.json");

    private VoiceKorean() {
    }

    /** lines: every text of the language being loaded. */
    public static void apply(ResourceManager resources, Map<String, String> lines) {
        if (!resources.getNamespaces().contains(THEIRS.getNamespace())) {
            return;
        }
        try {
            Map<String, String> korean = new HashMap<>();
            read(resources, OURS, korean);
            read(resources, THEIRS, korean);
            lines.putAll(korean);
        } catch (IOException | RuntimeException exception) {
            LogUtils.getLogger().warn("Voice chat stays in the game's language", exception);
        }
    }

    private static void read(ResourceManager resources, Identifier file, Map<String, String> into) throws IOException {
        for (Resource resource : resources.getResourceStack(file)) {
            try (InputStream stream = resource.open()) {
                Language.loadFromJson(stream, into::put);
            }
        }
    }
}
