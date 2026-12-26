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
    Server server,
    Social social,
    Market market,
    Titles titles
) {
    /** A title I own. from: the achievement that gave it. color: 0xRRGGBB. */
    public record Title(String id, String name, int color, String from) {
    }

    /** worn: id of the title I wear or empty. list: owned ones only; total counts the rest too. */
    public record Titles(String worn, int total, List<Title> list) {
        static final Titles EMPTY = new Titles("", 0, List.of());

        public Title current() {
            return list.stream().filter(title -> title.id().equals(worn)).findFirst().orElse(null);
        }
    }

    /** rank and score: achievement points, shown only inside the menu. */
    public record Me(String name, String profile, String uuid, int rank, long score, int unlocked, int total,
                     long playtimeMinutes, String world, List<Recent> recent) {
    }

    public record Recent(String name, int points) {
    }

    /** state: 2 unlocked, 1 locked but discovered by someone, 0 hidden. */
    /** icon: "minecraft:<item>", "pyundlekit:<our item>" or "pyundle:<texture>"; empty for hidden ones. */
    /** order: 1-based unlock order on the server; at: unlock time (epoch ms); firstBy: first unlocker. */
    /** hidden: secret achievement (no icon, no progress). prog/goal: progress of counted achievements (goal 0 = none). */
    /** desc: how it is earned, sent only for unlocked ones. */
    public record Achievement(int state, String name, int points, boolean first, String icon, int order, long at, String firstBy, int tier,
                              boolean hidden, long prog, long goal, String desc) {
    }

    /**
     * An item as the server describes it: id like "minecraft:diamond", count, custom name, enchanted. kind and enchs: see
     * ItemKinds. dur: the least durability a want takes, -1 if it does not wear; left: the durability of a stack, both in percent.
     */
    public record ItemView(String id, int n, String name, boolean ench, String source, long at, String kind, int dur, int left, List<String> enchs) {
        /** A want from before 0.14 that does not say which potion, arrow or book it means. */
        boolean unclear() {
            return kind.isEmpty() && ItemKinds.kinded(id);
        }

        /** The least durability this want takes. */
        int least() {
            return dur < 0 ? 100 : dur;
        }
    }

    /** rel: friend, met. req: in (they asked me), out (I asked), denied (they said no today), or empty. */
    public record Person(String uuid, String name, int rep, long met, boolean online, String world, long lastSeen,
                         long voteAt, boolean hide, String req) {
    }

    /** shown: kept on screen by its owner (1.1). */
    public record Waypoint(long id, String name, int x, int y, int z, String from, boolean shown) {
    }

    /** Where I died, while what I dropped is left. left: ticks until the first of it is gone; here: in the world I am in. */
    public record Death(long id, int x, int y, int z, int items, int left, boolean shown, String world, boolean here) {
    }

    public record Social(int rep, int dislikesLeft, List<Person> friends, List<Person> met, List<Waypoint> waypoints, List<Death> deaths,
                         int waypointMax, List<Waypoint> received, long nav, List<ItemView> inbox, Party party) {
        static final Social EMPTY = new Social(0, 0, List.of(), List.of(), List.of(), List.of(), 50, List.of(), 0L, List.of(), Party.EMPTY);
    }

    /**
     * One row of the party tab. Members: leader. Invites: size (their party), left (seconds). Friends to invite:
     * busy (in another party), invited (seconds left on my invite, 0 if none).
     */
    public record PartyRow(String uuid, String name, boolean online, boolean leader, int size, int left, boolean busy, int invited) {
    }

    /** role: none, leader, member. */
    public record Party(int max, String role, List<PartyRow> members, List<PartyRow> invites, List<PartyRow> friends) {
        public static final Party EMPTY = new Party(10, "none", List.of(), List.of(), List.of());
    }

    /** status: open, done. who: "나", a friend's name or "익명". */
    public record Offer(long id, String status, long at, String who, boolean mine, boolean friend, String buyer,
                        List<ItemView> give, List<ItemView> want) {
    }

    public record Market(List<Offer> offers, List<Offer> mine) {
        static final Market EMPTY = new Market(List.of(), List.of());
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
                integer(item, "tier"), item.has("hidden") && item.get("hidden").getAsBoolean(),
                lng(item, "prog"), lng(item, "goal"), str(item, "desc")));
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
            new Server(integer(server, "x"), integer(server, "y"), integer(server, "z"), str(server, "world"), str(server, "difficulty")),
            root.has("social") ? parseSocial(root.getAsJsonObject("social")) : Social.EMPTY,
            root.has("market") ? parseMarket(root.getAsJsonObject("market")) : Market.EMPTY,
            root.has("titles") ? parseTitles(root.getAsJsonObject("titles")) : Titles.EMPTY
        );
    }

    private static Titles parseTitles(JsonObject titles) {
        List<Title> list = new ArrayList<>();
        for (JsonElement element : array(titles, "list")) {
            JsonObject item = element.getAsJsonObject();
            list.add(new Title(str(item, "id"), str(item, "n"), integer(item, "c"), str(item, "a")));
        }
        return new Titles(str(titles, "worn"), integer(titles, "total"), list);
    }

    private static Social parseSocial(JsonObject social) {
        List<Waypoint> waypoints = new ArrayList<>();
        for (JsonElement element : array(social, "waypoints")) {
            waypoints.add(waypoint(element.getAsJsonObject()));
        }
        List<Death> deaths = new ArrayList<>();
        for (JsonElement element : array(social, "deaths")) {
            JsonObject item = element.getAsJsonObject();
            deaths.add(new Death(lng(item, "id"), floor(item, "x"), floor(item, "y"), floor(item, "z"), integer(item, "c"), integer(item, "left"),
                item.get("on").getAsBoolean(), str(item, "world"), item.get("here").getAsBoolean()));
        }
        List<Waypoint> received = new ArrayList<>();
        for (JsonElement element : array(social, "received")) {
            received.add(waypoint(element.getAsJsonObject()));
        }
        return new Social(integer(social, "rep"), social.has("dislikesLeft") ? integer(social, "dislikesLeft") : 3, people(social, "friends"), people(social, "met"),
            waypoints, deaths, social.has("waypointMax") ? integer(social, "waypointMax") : 50, received, lng(social, "nav"), items(social, "inbox"),
            social.has("party") ? parseParty(social.getAsJsonObject("party")) : Party.EMPTY);
    }

    private static Party parseParty(JsonObject party) {
        return new Party(party.has("max") ? integer(party, "max") : 10, party.has("role") ? str(party, "role") : "none",
            partyRows(party, "members"), partyRows(party, "invites"), partyRows(party, "friends"));
    }

    private static List<PartyRow> partyRows(JsonObject object, String key) {
        List<PartyRow> list = new ArrayList<>();
        for (JsonElement element : array(object, key)) {
            JsonObject item = element.getAsJsonObject();
            list.add(new PartyRow(str(item, "u"), str(item, "n"), item.has("online") && item.get("online").getAsBoolean(),
                item.has("leader") && item.get("leader").getAsBoolean(), integer(item, "size"), integer(item, "left"),
                item.has("busy") && item.get("busy").getAsBoolean(), integer(item, "invited")));
        }
        return list;
    }

    private static List<Person> people(JsonObject object, String key) {
        List<Person> list = new ArrayList<>();
        for (JsonElement element : array(object, key)) {
            JsonObject item = element.getAsJsonObject();
            list.add(new Person(str(item, "u"), str(item, "n"), integer(item, "rep"), lng(item, "met"),
                item.has("online") && item.get("online").getAsBoolean(), str(item, "world"), lng(item, "lastSeen"),
                lng(item, "voteAt"), item.has("hide") && item.get("hide").getAsBoolean(), str(item, "req")));
        }
        return list;
    }

    private static Waypoint waypoint(JsonObject item) {
        return new Waypoint(lng(item, "id"), str(item, "n"), integer(item, "x"), integer(item, "y"), integer(item, "z"), str(item, "from"),
            item.has("on") && item.get("on").getAsBoolean());
    }

    private static int floor(JsonObject item, String key) {
        return (int) Math.floor(item.get(key).getAsDouble());
    }

    static List<ItemView> items(JsonObject object, String key) {
        List<ItemView> list = new ArrayList<>();
        for (JsonElement element : array(object, key)) {
            JsonObject item = element.getAsJsonObject();
            list.add(new ItemView(str(item, "id"), Math.max(1, integer(item, "n")), str(item, "name"),
                item.has("ench") && item.get("ench").getAsBoolean(), str(item, "source"), lng(item, "at"), str(item, "kind"),
                item.has("dur") ? integer(item, "dur") : -1, item.has("left") ? integer(item, "left") : 100,
                array(item, "enchs").asList().stream().map(JsonElement::getAsString).toList()));
        }
        return list;
    }

    private static Market parseMarket(JsonObject market) {
        return new Market(offers(market, "offers"), offers(market, "mine"));
    }

    private static List<Offer> offers(JsonObject object, String key) {
        List<Offer> list = new ArrayList<>();
        for (JsonElement element : array(object, key)) {
            JsonObject item = element.getAsJsonObject();
            list.add(new Offer(lng(item, "id"), str(item, "status"), lng(item, "at"), str(item, "who"),
                item.has("mine") && item.get("mine").getAsBoolean(), item.has("friend") && item.get("friend").getAsBoolean(),
                str(item, "buyer"), items(item, "give"), items(item, "want")));
        }
        return list;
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
