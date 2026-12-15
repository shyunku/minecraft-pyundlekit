package dev.shyunku.pyundlekit.achievement;

import dev.shyunku.pyundlekit.PyundleKitPlugin;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.bukkit.Bukkit;

/**
 * Voice chat achievements (잘 들려?, 수다쟁이, 비명횡사, 묵언수행, 회의 중).
 * They need the Simple Voice Chat plugin; without it this does nothing and they stay locked.
 * This class does not touch the voice chat API, so it loads on servers without the plugin;
 * the API is used only by VoiceChatBridge, which is loaded by name when the plugin is there.
 */
public final class VoiceChatAchievements {
    private static final Map<UUID, Long> LAST_SPOKE = new ConcurrentHashMap<>();

    private VoiceChatAchievements() {
    }

    public static void tryRegister(PyundleKitPlugin plugin, AchievementService service) {
        if (!Bukkit.getPluginManager().isPluginEnabled("voicechat")) {
            plugin.getLogger().info("Simple Voice Chat not found: voice achievements are off.");
            return;
        }
        try {
            Class.forName("dev.shyunku.pyundlekit.achievement.VoiceChatBridge")
                .getMethod("register", PyundleKitPlugin.class, AchievementService.class)
                .invoke(null, plugin, service);
            plugin.getLogger().info("Simple Voice Chat found: voice achievements are on.");
        } catch (ReflectiveOperationException | LinkageError exception) {
            plugin.getLogger().warning("Could not hook into Simple Voice Chat: " + exception);
        }
    }

    /** Called from the voice thread for every microphone packet. */
    static void spoke(UUID player) {
        LAST_SPOKE.put(player, System.currentTimeMillis());
    }

    public static boolean spokeWithin(UUID player, long millis) {
        Long at = LAST_SPOKE.get(player);
        return at != null && System.currentTimeMillis() - at <= millis;
    }

    static void forget(UUID player) {
        LAST_SPOKE.remove(player);
    }
}
