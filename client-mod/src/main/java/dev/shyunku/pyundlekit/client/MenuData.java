package dev.shyunku.pyundlekit.client;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.List;

/** The menu snapshot the server sends; see MenuChannel on the plugin side. */
public record MenuData(
    boolean admin,
    String version,
    Me me,
    String notice,
    List<Achievement> achievements,
    List<Card> statCards,
    List<DayPlay> week,
    List<OnlinePlayer> online,
    List<OfflinePlayer> offline,
    int members,
    List<RankEntry> ranking,
    List<Update> updates,
    List<String> rules,
    List<String> intro,
    Server server
) {
    /** rank and score: achievement points, shown only inside the menu. */
    public record Me(String name, String profile, String uuid, int rank, long score, int unlocked, int total,
                     long playtimeMinutes, String world, List<Recent> recent) {
    }

    public record Recent(String name, int points) {
    }

    /** state: 2 unlocked, 1 locked but discovered by someone, 0 hidden. */
    /** icon: "minecraft:<item>" or "pyundle:<texture>"; empty for hidden ones. */
    /** order: 1-based unlock order on the server; at: unlock time (epoch ms); firstBy: first unlocker. */
    public record Achievement(int state, String name, int points, boolean first, String icon, int order, long at, String firstBy, int tier) {
    }

    public record Card(String label, String value) {
    }

    public record DayPlay(String day, long minutes) {
    }

    public record OnlinePlayer(String name, String profile, String uuid, int rank, long score, String world,
                               int health, int maxHealth) {
    }

    /** One member on the achievement ranking page; equal points and count share a rank. */
    public record RankEntry(int rank, String name, String uuid, long score, int unlocked) {
    }

    public record OfflinePlayer(String name, String profile, long lastSeen) {
    }

    public record Update(String version, List<String> lines) {
    }

    public record Server(int x, int y, int z, String world, String difficulty) {
    }

    public static MenuData parse(JsonObject root) {
        JsonObject me = root.getAsJsonObject("me");
        List<Recent> recent = new ArrayList<>();
        for (JsonElement element : array(me, "recent")) {
            JsonObject item = element.getAsJsonObject();
            recent.add(new Recent(str(item, "name"), integer(item, "points")));
        }

        List<Achievement> achievements = new ArrayList<>();
        for (JsonElement element : array(root, "achievements")) {
            JsonObject item = element.getAsJsonObject();
            achievements.add(new Achievement(integer(item, "state"), str(item, "name"), integer(item, "points"),
                item.has("first") && item.get("first").getAsBoolean(), str(item, "icon"),
                integer(item, "order"), item.has("at") ? item.get("at").getAsLong() : 0L, str(item, "firstBy"),
                integer(item, "tier")));
        }

        JsonObject stats = root.getAsJsonObject("stats");
        List<Card> cards = new ArrayList<>();
        for (JsonElement element : array(stats, "cards")) {
            JsonObject item = element.getAsJsonObject();
            cards.add(new Card(str(item, "label"), str(item, "value")));
        }
        List<DayPlay> week = new ArrayList<>();
        for (JsonElement element : array(stats, "week")) {
            JsonObject item = element.getAsJsonObject();
            week.add(new DayPlay(str(item, "day"), item.get("minutes").getAsLong()));
        }

        JsonObject onlineRoot = root.getAsJsonObject("online");
        List<OnlinePlayer> online = new ArrayList<>();
        for (JsonElement element : array(onlineRoot, "players")) {
            JsonObject item = element.getAsJsonObject();
            online.add(new OnlinePlayer(str(item, "name"), str(item, "profile"), str(item, "uuid"),
                integer(item, "rank"), lng(item, "score"), str(item, "world"),
                integer(item, "health"), integer(item, "maxHealth")));
        }
        List<OfflinePlayer> offline = new ArrayList<>();
        for (JsonElement element : array(onlineRoot, "offline")) {
            JsonObject item = element.getAsJsonObject();
            offline.add(new OfflinePlayer(str(item, "name"), str(item, "profile"), item.get("lastSeen").getAsLong()));
        }

        List<RankEntry> ranking = new ArrayList<>();
        for (JsonElement element : array(root, "ranking")) {
            JsonObject item = element.getAsJsonObject();
            ranking.add(new RankEntry(integer(item, "rank"), str(item, "name"), str(item, "uuid"),
                lng(item, "score"), integer(item, "unlocked")));
        }

        List<Update> updates = new ArrayList<>();
        for (JsonElement element : array(root, "updates")) {
            JsonObject item = element.getAsJsonObject();
            updates.add(new Update(str(item, "version"), strings(item, "lines")));
        }

        JsonObject server = root.getAsJsonObject("server");
        return new MenuData(
            root.has("admin") && root.get("admin").getAsBoolean(),
            str(root, "version"),
            new Me(str(me, "name"), str(me, "profile"), str(me, "uuid"), integer(me, "rank"), lng(me, "score"),
                integer(me, "unlocked"), integer(me, "total"), me.get("playtimeMinutes").getAsLong(), str(me, "world"), recent),
            str(root, "notice"),
            achievements,
            cards,
            week,
            online,
            offline,
            integer(onlineRoot, "members"),
            ranking,
            updates,
            strings(root, "rules"),
            strings(root, "intro"),
            new Server(integer(server, "x"), integer(server, "y"), integer(server, "z"), str(server, "world"), str(server, "difficulty"))
        );
    }

    private static JsonArray array(JsonObject object, String key) {
        return object != null && object.has(key) ? object.getAsJsonArray(key) : new JsonArray();
    }

    private static List<String> strings(JsonObject object, String key) {
        List<String> values = new ArrayList<>();
        for (JsonElement element : array(object, key)) {
            values.add(element.getAsString());
        }
        return values;
    }

    private static String str(JsonObject object, String key) {
        return object != null && object.has(key) && !object.get(key).isJsonNull() ? object.get(key).getAsString() : "";
    }

    private static long lng(JsonObject object, String key) {
        return object != null && object.has(key) ? object.get(key).getAsLong() : 0L;
    }

    private static int integer(JsonObject object, String key) {
        return object != null && object.has(key) ? object.get(key).getAsInt() : 0;
    }
}
