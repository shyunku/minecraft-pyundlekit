package dev.shyunku.pyundlekit.member;

import java.io.File;
import java.io.IOException;
import java.util.UUID;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.java.JavaPlugin;

/**
 * Stores display names for whitelisted players, keyed by Java UUID.
 * Access control itself is the vanilla whitelist; this only holds the
 * name shown in chat, the tab list, name tags and the leaderboard.
 */
public final class MemberDirectory {
    private final JavaPlugin plugin;
    private final File file;
    private YamlConfiguration configuration;

    public MemberDirectory(JavaPlugin plugin) {
        this.plugin = plugin;
        plugin.getDataFolder().mkdirs();
        this.file = new File(plugin.getDataFolder(), "members.yml");
        reload();
    }

    public void reload() {
        this.configuration = YamlConfiguration.loadConfiguration(file);
    }

    public String getDisplayName(UUID playerId) {
        String value = configuration.getString(path(playerId) + ".displayName");
        return value == null || value.isBlank() ? null : value;
    }

    public void setDisplayName(UUID playerId, String profileName, String displayName) {
        configuration.set(path(playerId) + ".profileName", profileName);
        configuration.set(path(playerId) + ".displayName", displayName);
        save();
    }

    public void clearDisplayName(UUID playerId) {
        configuration.set(path(playerId) + ".displayName", null);
        save();
    }

    private String path(UUID playerId) {
        return "members." + playerId;
    }

    private void save() {
        try {
            configuration.save(file);
        } catch (IOException exception) {
            plugin.getLogger().warning("Failed to save members.yml: " + exception.getMessage());
        }
    }
}
