package dev.shyunku.pyundlekit.achievement;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import dev.shyunku.pyundlekit.PyundleKitPlugin;
import java.sql.SQLException;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.entity.Player;

/** Which title each online player wears. Owned titles are the unlocked achievements that give one. */
public final class TitleService {
    private final PyundleKitPlugin plugin;
    private final AchievementRepository repository;
    private final Map<UUID, TitleDefs.Title> worn = new ConcurrentHashMap<>();

    public TitleService(PyundleKitPlugin plugin, AchievementRepository repository) {
        this.plugin = plugin;
        this.repository = repository;
    }

    /** Loads the worn title; one that is gone or no longer owned comes off, and the player is told. */
    public void join(Player player) {
        String key = plugin.getPlayerKey(player);
        try {
            String id = repository.getEquippedTitle(key);
            if (id == null) {
                worn.remove(player.getUniqueId());
                return;
            }
            TitleDefs.Title title = TitleDefs.of(id);
            if (title != null && repository.hasUnlocked(key, id)) {
                worn.put(player.getUniqueId(), title);
                return;
            }
            repository.setEquippedTitle(key, null);
            worn.remove(player.getUniqueId());
            player.sendMessage(Component.text("달고 있던 칭호가 없어져서 뗐습니다.", NamedTextColor.YELLOW));
        } catch (SQLException exception) {
            warn(exception);
        }
    }

    public void quit(Player player) {
        worn.remove(player.getUniqueId());
    }

    /** The title an online player wears, or null. */
    public TitleDefs.Title worn(Player player) {
        return worn.get(player.getUniqueId());
    }

    /** Menu message {"t":"title","id":"..."}; an empty id takes the title off. Only owned titles can be worn. */
    public void handle(Player player, JsonObject payload) {
        String id = payload.has("id") && payload.get("id").isJsonPrimitive() ? payload.get("id").getAsString() : "";
        TitleDefs.Title title = TitleDefs.of(id);
        String key = plugin.getPlayerKey(player);
        try {
            if (!id.isEmpty() && (title == null || !repository.hasUnlocked(key, id))) {
                return;
            }
            wear(player, key, title);
        } catch (SQLException exception) {
            warn(exception);
        }
    }

    /** Admin: puts any title on a player who joined before, or takes it off (null). False if there is no such record. */
    public boolean force(String key, Player online, TitleDefs.Title title) throws SQLException {
        if (repository.loadProfile(key) == null) {
            return false;
        }
        if (online != null) {
            wear(online, key, title);
        } else {
            repository.setEquippedTitle(key, title == null ? null : title.id());
        }
        return true;
    }

    private void wear(Player player, String key, TitleDefs.Title title) throws SQLException {
        if (title == worn(player)) {
            return;
        }
        repository.setEquippedTitle(key, title == null ? null : title.id());
        if (title == null) {
            worn.remove(player.getUniqueId());
        } else {
            worn.put(player.getUniqueId(), title);
        }
    }

    /** {worn, total, list:[{id, n, c, a}]}: owned titles only, so the client never learns the others. a: the achievement. */
    public JsonObject buildSnapshot(Player player, java.util.Set<String> unlocked) {
        JsonArray list = new JsonArray();
        for (TitleDefs.Title title : TitleDefs.all()) {
            AchievementDef from = AchievementDefs.DEFS.get(title.id());
            if (from == null || !unlocked.contains(title.id())) {
                continue;
            }
            JsonObject item = new JsonObject();
            item.addProperty("id", title.id());
            item.addProperty("n", title.name());
            item.addProperty("c", title.color());
            item.addProperty("a", from.name());
            list.add(item);
        }
        TitleDefs.Title on = worn(player);
        JsonObject titles = new JsonObject();
        titles.addProperty("worn", on == null ? "" : on.id());
        titles.addProperty("total", TitleDefs.all().size());
        titles.add("list", list);
        return titles;
    }

    private void warn(SQLException exception) {
        plugin.getLogger().warning("Title: " + exception.getMessage());
    }
}
