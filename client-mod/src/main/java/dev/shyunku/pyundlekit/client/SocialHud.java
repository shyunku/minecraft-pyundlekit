package dev.shyunku.pyundlekit.client;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;

/**
 * 0.4.0 HUD: the compass strip at the top (friends, the guided waypoint, shown coordinates and the place of
 * death on it), name markers over friends within 1000 blocks, flags over coordinates, and the Shift aim menu
 * next to the player the crosshair is on.
 * The server pushes who is around ("people") every half second.
 */
public final class SocialHud {
    private static final Identifier ID = Identifier.fromNamespaceAndPath("pyundlekit", "social");
    private static final int MARKER_RANGE = 1000;
    private static final int[] COLORS = {0xFF7EE08F, 0xFF6CC4FF, 0xFFFFCF4D, 0xFFFF9BD2, 0xFFB79CFF, 0xFFFFA05A, 0xFF5AE0D0, 0xFFE0E05A};
    private static final int NAV_COLOR = 0xFFFF8A8A;
    /** Coordinates their owner keeps on screen (#95). */
    static final int SHOWN_COLOR = 0xFFA0F07C;
    static final int DEATH_COLOR = 0xFFFFD652;
    private static final String DEATH_NAME = "사망 지점";

    /** One other player as the server describes them. Position only for friends who show it to me. */
    public record Person(String uuid, String name, String rel, int rep, String req, boolean hide, boolean hasPos, double x, double y, double z) {
        public boolean friend() {
            return "friend".equals(rel);
        }
    }

    /** A guided or shown place. The guide to a place of death has that place's number below zero. */
    public record Nav(long id, String name, double x, double y, double z) {
    }

    /** A place where I died in this world (#93). left: ticks until the first item is gone. */
    public record Death(long id, double x, double y, double z, int items, int left, boolean on) {
    }

    private static List<Person> people = List.of();
    private static List<Person> drawn = List.of();
    /** uuid -> the title that player wears, in its colour and the bold title font. */
    private static java.util.Map<String, net.minecraft.network.chat.Component> titles = java.util.Map.of();
    private static final net.minecraft.network.chat.FontDescription TITLE_FONT = FontScale.fixed("title", 4);
    /** Last two pushed positions per player, to glide between pushes: uuid -> {x0,y0,z0,x1,y1,z1,t1}. */
    private static final java.util.Map<String, double[]> track = new java.util.HashMap<>();
    private static final double PUSH_MILLIS = 500;
    private static Nav nav;
    private static List<Nav> shown = List.of();
    private static List<Death> deaths = List.of();
    private static boolean bossFight;
    private static int myRep;

    // aim menu
    private static int combatTicks;
    private static String aimSelected;
    private static String aimDone;
    private static int aimDoneTicks;
    private static Person aimPerson;
    private static String lockUuid;

    /** The aim menu row under the crosshair, or null (tests). */
    private static String aimHeader = "";

    /** The header line of the aim menu last drawn (for tests). */
    public static String aimHeader() {
        return aimHeader;
    }

    public static String aimSelected() {
        return aimSelected;
    }

    private SocialHud() {
    }

    public static void register() {
        HudElementRegistry.attachElementAfter(VanillaHudElements.CROSSHAIR, ID, SocialHud::extract);
        // The strip stays at the very top; boss bars move down below it.
        HudElementRegistry.replaceElement(VanillaHudElements.BOSS_BAR, original -> (g, delta) -> {
            boolean shift = stripVisible();
            if (shift) {
                g.pose().pushMatrix();
                g.pose().translate(0, stripBottom());
            }
            original.extractRenderState(g, delta);
            if (shift) {
                g.pose().popMatrix();
            }
        });
    }

    /** The name the server gives a player (display name, or the account name if none is set); null if unknown. */
    public static String nameOf(String uuid) {
        for (Person person : people) {
            if (person.uuid().equals(uuid)) {
                return person.name();
            }
        }
        return null;
    }

    /** The title a player wears, ready for the name tag; null if none. */
    public static net.minecraft.network.chat.Component titleOf(String uuid) {
        return titles.get(uuid);
    }

    /** The guided waypoint, or null when no guide is on. */
    public static Nav nav() {
        return nav;
    }

    /** Coordinates kept on screen. */
    public static List<Nav> shown() {
        return shown;
    }

    public static List<Death> deaths() {
        return deaths;
    }

    /** Whether I am in a boss fight, as the server sees it: no path then. Told while a guide is on. */
    public static boolean bossFight() {
        return bossFight;
    }

    /** A guide to a place of death shows it anyway, whatever its switch says. */
    public static boolean seen(Death death) {
        return death.on() || nav != null && nav.id() == -death.id();
    }

    /** Minutes and seconds of game ticks. */
    static String clock(int ticks) {
        int seconds = Math.max(0, ticks) / 20;
        return seconds / 60 + ":" + (seconds % 60 < 10 ? "0" : "") + seconds % 60;
    }

    public static List<Person> people() {
        return people;
    }

    public static void clear() {
        people = List.of();
        titles = java.util.Map.of();
        nav = null;
        shown = List.of();
        deaths = List.of();
        bossFight = false;
    }

    public static void handle(JsonObject message) {
        List<Person> list = new ArrayList<>();
        java.util.Map<String, net.minecraft.network.chat.Component> worn = new java.util.HashMap<>();
        if (message.has("list")) {
            for (JsonElement element : message.getAsJsonArray("list")) {
                JsonObject item = element.getAsJsonObject();
                if (!str(item, "title").isEmpty()) {
                    int color = item.has("titleColor") ? item.get("titleColor").getAsInt() : 0xFFFFFF;
                    worn.put(str(item, "u"), net.minecraft.network.chat.Component.literal(str(item, "title"))
                        .withStyle(style -> style.withFont(TITLE_FONT).withColor(color)));
                }
                boolean pos = item.has("x");
                list.add(new Person(str(item, "u"), str(item, "n"), str(item, "rel"), item.has("rep") ? item.get("rep").getAsInt() : 0,
                    str(item, "req"), item.has("hide") && item.get("hide").getAsBoolean(), pos,
                    pos ? item.get("x").getAsDouble() + 0.5 : 0, pos ? item.get("y").getAsDouble() : 0, pos ? item.get("z").getAsDouble() + 0.5 : 0));
            }
        }
        titles = worn;
        long now = System.currentTimeMillis();
        for (Person person : list) {
            if (!person.hasPos()) {
                track.remove(person.uuid());
                continue;
            }
            double[] last = track.get(person.uuid());
            double[] cur = last == null ? new double[] {person.x(), person.y(), person.z()} : currentTrack(last, now);
            track.put(person.uuid(), new double[] {cur[0], cur[1], cur[2], person.x(), person.y(), person.z(), now});
        }
        people = list;
        myRep = message.has("rep") ? message.get("rep").getAsInt() : 0;
        if (message.has("nav")) {
            JsonObject n = message.getAsJsonObject("nav");
            nav = new Nav(n.get("id").getAsLong(), str(n, "n"), n.get("x").getAsDouble(), n.get("y").getAsDouble(), n.get("z").getAsDouble());
        } else {
            nav = null;
        }
        List<Nav> flags = new ArrayList<>();
        if (message.has("show")) {
            for (JsonElement element : message.getAsJsonArray("show")) {
                JsonObject n = element.getAsJsonObject();
                flags.add(new Nav(n.get("id").getAsLong(), str(n, "n"), n.get("x").getAsInt() + 0.5, n.get("y").getAsInt(), n.get("z").getAsInt() + 0.5));
            }
        }
        shown = flags;
        List<Death> places = new ArrayList<>();
        if (message.has("dead")) {
            for (JsonElement element : message.getAsJsonArray("dead")) {
                JsonObject d = element.getAsJsonObject();
                places.add(new Death(d.get("id").getAsLong(), d.get("x").getAsDouble(), d.get("y").getAsDouble(), d.get("z").getAsDouble(),
                    d.get("c").getAsInt(), d.get("left").getAsInt(), d.get("on").getAsBoolean()));
            }
        }
        deaths = places;
        bossFight = message.has("boss");
    }

    /** Where a tracked player is drawn now: glide from the previous push to the latest over one push interval. */
    private static double[] currentTrack(double[] t, long now) {
        if (t == null) {
            return null;
        }
        double k = Math.max(0, Math.min(1, (now - t[6]) / PUSH_MILLIS));
        return new double[] {t[0] + (t[3] - t[0]) * k, t[1] + (t[4] - t[1]) * k, t[2] + (t[5] - t[2]) * k};
    }

    /**
     * Positions to draw this frame. A player my client tracks (roughly 100 blocks) uses the entity,
     * interpolated each frame; anyone further glides between the server's pushes.
     */
    private static List<Person> live(Minecraft client, float partial) {
        List<Person> out = new ArrayList<>(people.size());
        long now = System.currentTimeMillis();
        for (Person person : people) {
            if (!person.hasPos()) {
                out.add(person);
                continue;
            }
            Player entity = null;
            for (Player other : client.level.players()) {
                if (other.getUUID().toString().equals(person.uuid())) {
                    entity = other;
                }
            }
            double[] at;
            if (entity != null) {
                Vec3 pos = entity.getPosition(partial);
                at = new double[] {pos.x, pos.y, pos.z};
            } else {
                double[] t = track.get(person.uuid());
                at = t == null ? new double[] {person.x(), person.y(), person.z()} : currentTrack(t, now);
            }
            out.add(new Person(person.uuid(), person.name(), person.rel(), person.rep(), person.req(), person.hide(), true, at[0], at[1], at[2]));
        }
        return out;
    }

    private static String str(JsonObject object, String key) {
        return object.has(key) && !object.get(key).isJsonNull() ? object.get(key).getAsString() : "";
    }

    public static int colorOf(String uuid) {
        return COLORS[Math.floorMod(uuid.hashCode(), COLORS.length)];
    }

    private static boolean stripVisible() {
        Minecraft client = Minecraft.getInstance();
        return client.player != null && ClientSettings.get().compassStrip;
    }

    // ------------------------------------------------------------------ tick (aim menu input)

    /** Runs at the start of the client tick, before vanilla reads the use key. */
    public static void tick(Minecraft client) {
        if (client.player == null) {
            return;
        }
        if (aimDoneTicks > 0 && --aimDoneTicks == 0) {
            aimDone = null;
        }
        // Blocked for one second after hitting or being hit.
        Player player = client.player;
        boolean fighting = player.hurtTime > 0 || player.tickCount - player.getLastHurtMobTimestamp() < 2;
        if (fighting) {
            combatTicks = 20;
        } else if (combatTicks > 0) {
            combatTicks--;
        }
        if (aimPerson != null && aimSelected != null && client.gui.screen() == null) {
            boolean used = false;
            while (client.options.keyUse.consumeClick()) {
                used = true;
            }
            if (used) {
                runAim(aimPerson, aimSelected);
                aimDone = aimSelected;
                aimDoneTicks = 30;
            }
        }
    }

    private static void runAim(Person person, String action) {
        JsonObject message = new JsonObject();
        switch (action) {
            case "friend" -> {
                message.addProperty("t", "friend");
                message.addProperty("a", "in".equals(person.req()) ? "accept" : "request");
                message.addProperty("target", person.uuid());
            }
            case "trade" -> {
                message.addProperty("t", "trade");
                message.addProperty("a", "request");
                message.addProperty("target", person.uuid());
            }
            case "hide" -> {
                message.addProperty("t", "hide");
                message.addProperty("target", person.uuid());
                message.addProperty("hide", !person.hide());
            }
            default -> {
                return;
            }
        }
        PyundleKitClient.send(message);
    }

    // ------------------------------------------------------------------ drawing

    private static void extract(GuiGraphicsExtractor g, DeltaTracker delta) {
        Minecraft client = Minecraft.getInstance();
        if (client.player == null) {
            return;
        }
        float partial = delta.getGameTimeDeltaPartialTick(true);
        Vec3 eye = client.player.getEyePosition(partial);
        drawn = live(client, partial);
        markers(g, client, eye);
        aimMenu(g, client, partial);
        if (stripVisible()) {
            strip(g, client, eye);
        }
        frameNo++;
    }

    /**
     * Frame number, counted at the end of each HUD pass. The level is extracted before the HUD in a frame,
     * so a name tag noted with the current number is one vanilla draws this very frame.
     */
    private static long frameNo;
    private static final java.util.Map<String, Long> nameTagFrame = new java.util.HashMap<>();

    /** Called when vanilla puts a name tag over a player this frame (it passed culling and the tag distance). */
    public static void noteNameTag(String uuid) {
        nameTagFrame.put(uuid, frameNo);
    }

    /** Tests (between frames): whether vanilla drew this player's name tag in the last frame. */
    public static boolean testVanillaNameTag(String uuid) {
        Long frame = nameTagFrame.get(uuid);
        return frame != null && frame >= frameNo - 1;
    }

    /** Whether vanilla draws this player's name tag this frame. */
    public static boolean vanillaNameTag(String uuid) {
        Long frame = nameTagFrame.get(uuid);
        return frame != null && frame == frameNo;
    }

    /** From here on a friend behind blocks gets the marker instead of vanilla's faint name tag (owner 2026-12-23). */
    private static final double BEHIND_BLOCKS_RANGE = 8;

    /** Whether the marker stands in for this player's name tag: a friend at least 8 blocks away who can't be seen. */
    public static boolean markedBehindBlocks(net.minecraft.world.entity.Entity entity) {
        String uuid = entity.getUUID().toString();
        Sight sight = sights.get(uuid);
        if (sight == null || sight.visible || !ClientSettings.get().friendMarkers) {
            return false;
        }
        for (Person person : drawn) {
            if (person.uuid().equals(uuid)) {
                return person.friend() && person.hasPos() && new Vec3(person.x(), person.y() + 2.3, person.z())
                    .distanceTo(Minecraft.getInstance().gameRenderer.mainCamera().position()) >= BEHIND_BLOCKS_RANGE;
            }
        }
        return false;
    }

    /** Bearing like the strip: 0 = north, 90 = east. */
    static double bearing(double dx, double dz) {
        double yaw = Math.toDegrees(Math.atan2(-dx, dz));
        return Math.floorMod((long) Math.round(yaw + 180) * 1000, 360_000) / 1000.0;
    }

    static double heading(Minecraft client) {
        return ((client.gameRenderer.mainCamera().yRot() + 180) % 360 + 360) % 360;
    }

    private static double wrap(double degrees) {
        double d = ((degrees % 360) + 540) % 360 - 180;
        return d;
    }

    private static String distance(double d) {
        if (d >= 1000) {
            return (Math.round(d / 100) / 10.0) + "k";
        }
        return String.valueOf((int) Math.round(d));
    }

    private static int[] toScreen(Minecraft client, GuiGraphicsExtractor g, Vec3 point) {
        Vec3 forward = new Vec3(client.gameRenderer.mainCamera().forwardVector());
        if (point.subtract(client.gameRenderer.mainCamera().position()).dot(forward) <= 0.1) {
            return null;
        }
        Vec3 ndc = client.gameRenderer.projectPointToScreen(point);
        if (Math.abs(ndc.x) > 1.2 || Math.abs(ndc.y) > 1.2) {
            return null;
        }
        int w = g.guiWidth();
        int h = g.guiHeight();
        return new int[] {(int) Math.round((ndc.x + 1) / 2 * w), (int) Math.round((1 - ndc.y) / 2 * h)};
    }

    /**
     * Name + distance over friends within 1000 blocks, and a flag over the guided waypoint. Three stages
     * per friend: far or out of sight, dot + name + distance; in sight but without vanilla's name tag yet,
     * name + distance only; once vanilla draws their name tag (same frame, same rule), nothing of ours.
     * Vanilla's tag is left out for a friend behind blocks from 8 blocks on, so the first stage shows there too.
     */
    /** The last drawn friend marker label's background {x, y, w, h} in GUI units (tests). */
    public static volatile double[] lastMarkerBox;
    /** Per friend, how visible the dot is (0 hidden, 1 shown); fades while they come into sight. */
    private static final java.util.Map<String, Double> markerFade = new java.util.HashMap<>();
    private static long markerFadeAt = System.nanoTime();
    /** Seconds the marker takes to fade out or back in. */
    private static final double MARKER_FADE_SECONDS = 0.25;

    private static void markers(GuiGraphicsExtractor g, Minecraft client, Vec3 eye) {
        Font font = client.font;
        long now = System.nanoTime();
        double step = Math.min(1, (now - markerFadeAt) / 1e9 / MARKER_FADE_SECONDS);
        markerFadeAt = now;
        for (Person person : drawn) {
            if (!person.friend() || !person.hasPos() || !ClientSettings.get().friendMarkers) {
                continue;
            }
            Vec3 at = new Vec3(person.x(), person.y() + 2.3, person.z());
            double d = at.distanceTo(eye);
            if (d > MARKER_RANGE || d < 6) {
                continue;
            }
            double fade = markerFade.getOrDefault(person.uuid(), 1.0);
            fade = inSight(client, person) ? Math.max(0, fade - step) : Math.min(1, fade + step);
            markerFade.put(person.uuid(), fade);
            // vanilla's own name tag is up: ours steps aside at once, with no overlap and no gap
            if (vanillaNameTag(person.uuid())) {
                continue;
            }
            int[] p = toScreen(client, g, at);
            if (p == null) {
                continue;
            }
            int a = alpha(1);
            // the same size on screen at any distance, in the small strip name face
            String dist = distance(d) + "m";
            int nameW = font.width(styled(person.name(), NAME));
            int distW = font.width(styled(dist, NAME));
            double lw = nameW + 2 + distW;
            double left = p[0] - lw / 2;
            int color = colorOf(person.uuid());
            // the box on whole screen pixels, name and distance on one baseline in its middle by their glyphs
            double boxTop = FontScale.snap(p[1] - 9.5);
            InkMetrics.box(g, left - 2, boxTop, lw + 4, 7, alpha(0x70 / 255.0));
            lastMarkerBox = new double[] {left - 2, boxTop, lw + 4, 7};
            double emTop = InkMetrics.drawY(person.name() + dist, 6, boxTop, 7) - ASCENT * 6 + TTF_BASELINE;
            textF(g, font, person.name(), NAME, left + nameW / 2.0, emTop, a | (PartyHud.nameColor(person.uuid(), 0xFFFFFF) & 0xFFFFFF));
            textF(g, font, dist, NAME, left + nameW + 2 + distW / 2.0, emTop, a | (color & 0xFFFFFF));
            // the dot only while they can't be seen
            if (fade > 0) {
                int dot = alpha(fade);
                fillF(g, p[0] - 1.5, p[1] - 1, 3, 3, dot);
                fillF(g, p[0] - 1, p[1] - 0.5, 2, 2, dot | (color & 0xFFFFFF));
            }
        }
        // the guide's words keep their place, then the places of death, then the nearest
        List<int[]> labels = new java.util.ArrayList<>();
        if (guideFlag()) {
            placeFlag(g, client, eye, nav, NAV_COLOR, labels);
        }
        for (Death death : deaths) {
            if (seen(death)) {
                deathMark(g, client, eye, death, labels);
            }
        }
        List<Nav> nearest = new java.util.ArrayList<>(shown);
        nearest.sort(java.util.Comparator.comparingDouble(place -> eye.distanceToSqr(place.x(), place.y(), place.z())));
        for (Nav place : nearest) {
            if (!guided(place)) {
                placeFlag(g, client, eye, place, SHOWN_COLOR, labels);
            }
        }
    }

    /** The guide's flag; a place of death has its pillar instead. */
    private static boolean guideFlag() {
        return nav != null && nav.id() > 0 && ClientSettings.get().navFlag;
    }

    /** A shown coordinate the guide leads to has the guide's flag only. */
    private static boolean guided(Nav place) {
        return guideFlag() && nav.id() == place.id();
    }

    /** Finds room for words of this width: over the ones drawn before if they would lie on them. Returns their top. */
    private static int room(List<int[]> labels, int left, int right, int top) {
        for (int i = 0; i < labels.size(); i++) {
            int[] other = labels.get(i);
            if (left < other[1] && right > other[0] && Math.abs(top - other[2]) < 12) {
                top = other[2] - 12;
                i = -1;
            }
        }
        labels.add(new int[] {left, right, top});
        return top;
    }

    /** A flag at the place with its name and distance over it. labels: {left, right, top} of the words drawn before. */
    private static void placeFlag(GuiGraphicsExtractor g, Minecraft client, Vec3 eye, Nav place, int color, List<int[]> labels) {
        Vec3 at = new Vec3(place.x(), place.y() + 1.5, place.z());
        int[] p = toScreen(client, g, at);
        if (p == null) {
            return;
        }
        String label = place.name() + " " + distance(at.distanceTo(eye)) + "m";
        int lw = client.font.width(label);
        int top = room(labels, p[0] - lw / 2 - 3, p[0] + lw / 2 + 3, p[1] - 14);
        g.fill(p[0] - lw / 2 - 3, top, p[0] + lw / 2 + 3, top + 11, 0x70000000);
        g.text(client.font, label, p[0] - lw / 2, top + 2, color, false);
        flag(g, p[0] - 1, p[1] - 1, color);
    }

    /**
     * A diamond where I died, with the distance and the time left over it. The pillar is drawn in the world (DeathPillar).
     * Dying twice at one place puts the older one's words higher up.
     */
    private static void deathMark(GuiGraphicsExtractor g, Minecraft client, Vec3 eye, Death death, List<int[]> labels) {
        Vec3 at = new Vec3(death.x(), death.y() + 0.3, death.z());
        int[] p = toScreen(client, g, at);
        if (p == null) {
            return;
        }
        diamond(g, p[0], p[1], 8.5F, 11.5F);
        String[] pieces = {DEATH_NAME + " ", distance(at.distanceTo(eye)) + "m ", clock(death.left())};
        int lw = 0;
        for (String piece : pieces) {
            lw += client.font.width(piece);
        }
        int x = p[0] - lw / 2;
        int top = room(labels, x - 3, x + lw + 3, p[1] - 18);
        g.fill(x - 3, top, x + lw + 3, top + 11, 0x70000000);
        for (int i = 0; i < pieces.length; i++) {
            g.text(client.font, pieces[i], x, top + 2, i == 1 ? 0xFFD5DADE : DEATH_COLOR, false);
            x += client.font.width(pieces[i]);
        }
    }

    /** A yellow square on its corner with a dark rim; half the sides in quarter pixels. */
    private static void diamond(GuiGraphicsExtractor g, double x, double y, float in, float out) {
        g.pose().pushMatrix();
        g.pose().translate((float) x, (float) y);
        g.pose().rotate((float) (Math.PI / 4));
        g.pose().scale(0.125F, 0.125F);
        int rim = Math.round(out * 2);
        int half = Math.round(in * 2);
        g.fill(-rim, -rim, rim, rim, 0xCC281C00);
        g.fill(-half, -half, half, half, DEATH_COLOR);
        g.pose().popMatrix();
    }

    /** True once the friend's player is loaded nearby and drawn, so the world shows them and the marker goes away. */
    /** Per friend: settled line-of-sight answer, the latest raw answer, how long it has held, when checked. */
    private static final class Sight {
        boolean visible;
        boolean raw;
        long rawSince;
        long checkedAt;
    }

    private static final java.util.Map<String, Sight> sights = new java.util.HashMap<>();
    /** Line of sight is checked this often per friend (about every 4 ticks), not every frame. */
    private static final long SIGHT_CHECK_NANOS = 200_000_000L;
    /** A new answer must hold this long before the marker follows it, so corners don't flicker. */
    private static final long SIGHT_SETTLE_NANOS = 300_000_000L;

    /**
     * Whether the friend can actually be seen: rendered (loaded nearby), not invisible or spectating, and
     * at least one of head, chest or feet reachable from my eyes through blocks' visual shapes. Glass,
     * panes, bars and fluids don't block the view; full blocks and leaves do.
     */
    private static boolean inSight(Minecraft client, Person person) {
        long now = System.nanoTime();
        Sight sight = sights.computeIfAbsent(person.uuid(), key -> new Sight());
        if (now - sight.checkedAt >= SIGHT_CHECK_NANOS) {
            sight.checkedAt = now;
            boolean raw = rawSight(client, person);
            if (raw != sight.raw) {
                sight.raw = raw;
                sight.rawSince = now;
            }
        }
        if (sight.visible != sight.raw && now - sight.rawSince >= SIGHT_SETTLE_NANOS) {
            sight.visible = sight.raw;
        }
        return sight.visible;
    }

    private static boolean rawSight(Minecraft client, Person person) {
        if (client.level == null || client.player == null) {
            return false;
        }
        for (net.minecraft.world.entity.player.Player other : client.level.players()) {
            if (!other.getUUID().toString().equals(person.uuid())) {
                continue;
            }
            if (other.isInvisible() || other.isSpectator()) {
                return false;
            }
            Vec3 from = client.player.getEyePosition();
            double[] heights = {other.getEyeHeight(), other.getBbHeight() * 0.55, 0.2};
            for (double height : heights) {
                Vec3 to = other.position().add(0, height, 0);
                var hit = client.level.clip(new net.minecraft.world.level.ClipContext(from, to,
                    net.minecraft.world.level.ClipContext.Block.VISUAL, net.minecraft.world.level.ClipContext.Fluid.NONE, client.player));
                if (hit.getType() == net.minecraft.world.phys.HitResult.Type.MISS) {
                    return true;
                }
            }
            return false;
        }
        return false;
    }

    /** Tests: whether the marker treats this friend as seen. */
    public static boolean testInSight(String uuid) {
        Sight sight = sights.get(uuid);
        return sight != null && sight.visible;
    }

    private static void flag(GuiGraphicsExtractor g, int x, int y, int color) {
        g.fill(x, y, x + 1, y + 8, 0xFFFFFFFF);
        g.fill(x + 1, y, x + 5, y + 3, color);
    }

    // ----- compass strip
    // Values from docs/design/compass-strip.json (mock px at 640x360 GUI units, the same as GUI units here).

    private static final double STRIP_WIDTH = 0.36;
    private static final int BH = 24;
    private static final int STRIP_TOP = 4;
    private static final double SPAN = 60;
    private static final double END_FADE = 28;
    private static final int BG_ALPHA = (int) Math.round(0.29 * 255);
    private static final double TICK_LEN = 2.5;
    private static final double TICK_LEN_DIR = 4.5;
    private static final double CENTER_IN = 3;
    private static final double CENTER_OUT = 27;
    private static final double ARROW = 7;
    private static final double NAME_VIEW = 45;
    private static final FontDescription TICK = face("strip_tick");
    private static final FontDescription DIR = face("strip_dir");
    private static final FontDescription HEAD = face("strip_head");
    private static final FontDescription NAME = face("strip_name");

    private static FontDescription face(String name) {
        return new FontDescription.Resource(Identifier.fromNamespaceAndPath("pyundlekit", name));
    }

    /** Height the strip and its name tags take at the top of the screen. */
    static int stripBottom() {
        return STRIP_TOP + BH + 2;
    }

    private record Tag(double x, String label, String dist, int color, double w, boolean nav, int nameColor) {
    }

    private static void strip(GuiGraphicsExtractor g, Minecraft client, Vec3 eye) {
        Font font = client.font;
        int sw = g.guiWidth();
        double w = Math.round(sw * STRIP_WIDTH);
        double center = sw / 2.0;
        double left = center - w / 2;
        double k = (w / 2) / SPAN;
        int top = STRIP_TOP;
        // background: clear at both ends, solid from END_FADE% to (100 - END_FADE)%
        for (int x = 0; x < (int) w; x++) {
            double p = (x + 0.5) / w * 100;
            double f = Math.min(1, Math.min(p, 100 - p) / END_FADE);
            int alpha = (int) Math.round(BG_ALPHA * f);
            g.fill((int) left + x, top, (int) left + x + 1, top + BH, alpha << 24);
        }
        double head = heading(client);

        // friends inside the view, and the name tags of those near the middle
        List<Person> inside = new ArrayList<>();
        List<Person> outside = new ArrayList<>();
        for (Person person : drawn) {
            if (!person.friend() || !person.hasPos()) {
                continue;
            }
            double rel = wrap(bearing(person.x() - eye.x, person.z() - eye.z) - head);
            (Math.abs(rel) <= SPAN ? inside : outside).add(person);
        }
        List<Tag> tags = new ArrayList<>();
        List<Person> near = new ArrayList<>(inside);
        near.sort(Comparator.comparingDouble(p -> dist(p, eye)));
        List<double[]> groupX = new ArrayList<>();
        List<int[]> groupMore = new ArrayList<>();
        List<Person> groupFirst = new ArrayList<>();
        for (Person person : near) {
            double rel = wrap(bearing(person.x() - eye.x, person.z() - eye.z) - head);
            if (Math.abs(rel) > NAME_VIEW) {
                continue;
            }
            double x = center + rel * k;
            int found = -1;
            for (int i = 0; i < groupX.size(); i++) {
                if (Math.abs(groupX.get(i)[0] - x) < 7) {
                    found = i;
                }
            }
            if (found >= 0) {
                groupMore.get(found)[0]++;
            } else {
                groupX.add(new double[] {x});
                groupMore.add(new int[] {0});
                groupFirst.add(person);
            }
        }
        for (int i = 0; i < groupX.size(); i++) {
            Person person = groupFirst.get(i);
            String label = person.name() + (groupMore.get(i)[0] > 0 ? " 외 " + groupMore.get(i)[0] : "");
            String dist = distance(dist(person, eye)) + "m";
            tags.add(new Tag(groupX.get(i)[0], label, dist, colorOf(person.uuid()), tagWidth(font, label, dist), false, PartyHud.nameColor(person.uuid(), colorOf(person.uuid()))));
        }
        boolean showNav = guideFlag();
        if (showNav) {
            double rel = wrap(bearing(nav.x() - eye.x, nav.z() - eye.z) - head);
            if (Math.abs(rel) <= NAME_VIEW) {
                String dist = distance(new Vec3(nav.x(), nav.y(), nav.z()).distanceTo(eye)) + "m";
                tags.add(new Tag(center + rel * k, nav.name(), dist, NAV_COLOR, tagWidth(font, nav.name(), dist), true, NAV_COLOR));
            }
        }
        // places of death, then shown coordinates, the nearest first: a name that would run into another is left out
        List<Nav> marks = new ArrayList<>();
        for (Death death : deaths) {
            if (seen(death)) {
                marks.add(new Nav(-death.id(), DEATH_NAME, death.x(), death.y(), death.z()));
            }
        }
        for (Nav place : shown) {
            if (!guided(place)) {
                marks.add(place);
            }
        }
        marks.sort(Comparator.comparing((Nav m) -> m.id() > 0).thenComparingDouble(m -> new Vec3(m.x(), m.y(), m.z()).distanceTo(eye)));
        for (Nav mark : marks) {
            double rel = wrap(bearing(mark.x() - eye.x, mark.z() - eye.z) - head);
            if (Math.abs(rel) > NAME_VIEW) {
                continue;
            }
            String dist = distance(new Vec3(mark.x(), mark.y(), mark.z()).distanceTo(eye)) + "m";
            int color = mark.id() > 0 ? SHOWN_COLOR : DEATH_COLOR;
            Tag tag = new Tag(center + rel * k, mark.name(), dist, color, tagWidth(font, mark.name(), dist), false, color);
            boolean room = true;
            for (Tag other : tags) {
                room &= Math.abs(tag.x() - other.x()) >= (tag.w() + other.w()) / 2 + 1.5;
            }
            if (room) {
                tags.add(tag);
            }
        }

        // ticks and their labels; labels fade near the heading number and behind name tags
        double first = Math.ceil((head - SPAN) / 15) * 15;
        for (double a = first; a <= head + SPAN + 1e-6; a += 15) {
            int ang = (int) Math.floorMod(Math.round(a), 360);
            double rel = a - head;
            double x = center + rel * k;
            double end = Math.max(0, Math.min(1, (SPAN - Math.abs(rel)) / SPAN * 50 / END_FADE));
            double mid = smooth((Math.abs(rel) - CENTER_IN) / (CENTER_OUT - CENTER_IN));
            boolean behind = false;
            for (Tag tag : tags) {
                behind |= Math.abs(x - tag.x()) <= tag.w() / 2 + 3;
            }
            double op = end * mid * (behind ? 0.2 : 1);
            String dir = axisOf(ang);
            double len = dir != null ? TICK_LEN_DIR : TICK_LEN;
            fillF(g, x - 0.5, top, 1, len, alpha(end) | 0xFFFFFF);
            if (op < 0.02) {
                continue;
            }
            if (dir != null) {
                axisLabel(g, font, dir, DIR, x, top + len + 2, alpha(op));
            } else {
                textF(g, font, String.valueOf(ang), TICK, x, top + len + 4, alpha(op * 0.7) | 0xFFFFFF);
            }
        }
        // heading number, with the marker above it
        for (int row = 0; row < 4; row++) {
            fillF(g, center - 3.5 + row, top - 4 + row, 7 - row * 2, 1, 0xFFFFFFFF);
        }
        int snapped = headingAxis(head);
        if (snapped >= 0) {
            axisLabel(g, font, axisOf(snapped), HEAD, center, top + 7, 0xFF000000);
        } else {
            textF(g, font, String.valueOf((int) Math.round(head) % 360), HEAD, center, top + 7, 0xFFFFFFFF);
        }

        // arrows for friends, the nearest drawn last
        inside.sort(Comparator.comparingDouble(p -> -dist(p, eye)));
        for (Person person : inside) {
            double rel = wrap(bearing(person.x() - eye.x, person.z() - eye.z) - head);
            downArrow(g, center + rel * k, top, colorOf(person.uuid()));
        }
        for (Nav mark : marks.reversed()) {
            double x = center + Math.max(-SPAN, Math.min(SPAN, wrap(bearing(mark.x() - eye.x, mark.z() - eye.z) - head))) * k;
            if (mark.id() > 0) {
                flag(g, (int) Math.round(x) - 1, top + 3, SHOWN_COLOR);
            } else {
                diamond(g, x, top + 7, 9, 11);
            }
        }
        int below = top + BH - 8;
        for (Tag tag : tags) {
            if (!tag.nav()) {
                nameTag(g, font, tag, below);
            }
        }
        for (int side = -1; side <= 1; side += 2) {
            Person nearest = null;
            for (Person person : outside) {
                double rel = wrap(bearing(person.x() - eye.x, person.z() - eye.z) - head);
                if (Math.signum(rel) == side && (nearest == null || dist(person, eye) < dist(nearest, eye))) {
                    nearest = person;
                }
            }
            if (nearest != null) {
                double ah = Math.ceil(ARROW / 2);
                double ex = side > 0 ? left + w + 2 : left - 2 - ah;
                sideArrow(g, ex, top + BH / 2.0 - ARROW / 2, side > 0, colorOf(nearest.uuid()));
            }
        }
        if (showNav) {
            double rel = wrap(bearing(nav.x() - eye.x, nav.z() - eye.z) - head);
            int x = (int) Math.round(center + Math.max(-SPAN, Math.min(SPAN, rel)) * k);
            flag(g, x - 1, top + 3, NAV_COLOR);
            for (Tag tag : tags) {
                if (tag.nav()) {
                    nameTag(g, font, tag, below);
                }
            }
        }
    }

    /** Straight-line (3D) distance, the same as the in-world marker. */
    private static double dist(Person person, Vec3 eye) {
        return Math.sqrt(Math.pow(person.x() - eye.x, 2) + Math.pow(person.y() - eye.y, 2) + Math.pow(person.z() - eye.z, 2));
    }

    private static double smooth(double v) {
        v = Math.max(0, Math.min(1, v));
        return v * v * (3 - 2 * v);
    }

    private static int alpha(double op) {
        return (int) Math.round(Math.max(0, Math.min(1, op)) * 255) << 24;
    }

    private static Component styled(String text, FontDescription face) {
        return Component.literal(text).withStyle(style -> style.withFont(face));
    }

    private static double tagWidth(Font font, String label, String dist) {
        return font.width(styled(label, NAME)) + font.width(styled("·" + dist, NAME)) + 2;
    }

    /** Name, a middle dot and the distance, 1 apart, centred on the tag's x. */
    private static void nameTag(GuiGraphicsExtractor g, Font font, Tag tag, double y) {
        double x = tag.x() - tag.w() / 2;
        for (String piece : new String[] {tag.label(), "·", tag.dist()}) {
            int pw = font.width(styled(piece, NAME));
            textF(g, font, piece, NAME, x + pw / 2.0, y, 0xFF000000 | (piece.equals(tag.label()) ? tag.nameColor() : tag.color()));
            x += pw + 1;
        }
    }

    /** Text centred on x with its em box top at y, at sub-pixel positions. */
    private static void textF(GuiGraphicsExtractor g, Font font, String text, FontDescription face, double x, double y, int color) {
        if ((color >>> 24) < 5) {
            return;
        }
        // the text shader drops fragments under 10% alpha; keep faint labels just above it
        if ((color >>> 24) < 28) {
            color = (color & 0xFFFFFF) | (28 << 24);
        }
        Component c = styled(text, face);
        g.pose().pushMatrix();
        double size = face == HEAD ? 9 : face == NAME ? 6 : 6.5;
        g.pose().translate((float) FontScale.snap(x - font.width(c) / 2.0), (float) FontScale.snap(y + ASCENT * size - TTF_BASELINE));
        g.text(font, c, 0, 0, color, false);
        g.pose().popMatrix();
    }

    private static final int AXIS_PLUS = 0x7EE08F;
    private static final int AXIS_MINUS = 0xFF8A8A;

    /** The eight directions as game axes (north is -Z, east is +X); null for other angles. */
    private static String axisOf(int ang) {
        return switch (ang) {
            case 0 -> "-Z";
            case 45 -> "+X-Z";
            case 90 -> "+X";
            case 135 -> "+X+Z";
            case 180 -> "+Z";
            case 225 -> "-X+Z";
            case 270 -> "-X";
            case 315 -> "-X-Z";
            default -> null;
        };
    }

    /** Within this many degrees of one of the eight directions the heading shows its axis. */
    private static final double HEAD_AXIS_RANGE = 10;
    /** Extra degrees before leaving an axis again, so the label does not flicker at the edge. */
    private static final double HEAD_AXIS_HYSTERESIS = 1;
    private static int headAxis = -1;

    /** The direction (0, 45, ... 315) the heading shows as an axis, or -1 to show the number. */
    private static int headingAxis(double head) {
        double h = ((head % 360) + 360) % 360;
        if (headAxis >= 0) {
            double d = Math.abs(((h - headAxis) % 360 + 540) % 360 - 180);
            if (d <= HEAD_AXIS_RANGE + HEAD_AXIS_HYSTERESIS) {
                return headAxis;
            }
        }
        int near = (int) (Math.round(h / 45) * 45 % 360);
        double d = Math.abs(((h - near) % 360 + 540) % 360 - 180);
        headAxis = d <= HEAD_AXIS_RANGE ? near : -1;
        return headAxis;
    }

    /** An axis label such as "+X-Z": each signed axis in its sign's color (+X green, -Z red). */
    private static void axisLabel(GuiGraphicsExtractor g, Font font, String text, FontDescription face, double x, double y, int alpha) {
        double total = font.width(styled(text, face));
        double left = x - total / 2;
        for (int i = 0; i + 1 < text.length(); i += 2) {
            String piece = text.substring(i, i + 2);
            int rgb = piece.charAt(0) == '+' ? AXIS_PLUS : AXIS_MINUS;
            double w = font.width(styled(piece, face));
            textF(g, font, piece, face, left + w / 2, y, alpha | rgb);
            left += w;
        }
    }

    /** Oxanium's ascent per em: the mock puts the baseline this far below the em box top. */
    private static final double ASCENT = 0.79;
    /** How far below the y it is drawn at the game puts a ttf face's baseline (measured). */
    private static final double TTF_BASELINE = 7.25;

    /** A rectangle at half-pixel precision. */
    private static void fillF(GuiGraphicsExtractor g, double x, double y, double w, double h, int color) {
        g.pose().pushMatrix();
        g.pose().scale(0.5F, 0.5F);
        int x0 = (int) Math.round(x * 2);
        int y0 = (int) Math.round(y * 2);
        g.fill(x0, y0, x0 + Math.max(1, (int) Math.round(w * 2)), y0 + Math.max(1, (int) Math.round(h * 2)), color);
        g.pose().popMatrix();
    }

    /** Triangle ARROW wide, pointing down, its top on the strip's top edge. */
    private static void downArrow(GuiGraphicsExtractor g, double x, int top, int color) {
        int rows = (int) Math.ceil(ARROW / 2) * 2;
        for (int r = 0; r < rows; r++) {
            double half = ARROW / 2 * (1 - (r + 0.5) / rows);
            fillF(g, x - half - 0.25, top + r / 2.0, half * 2 + 0.5, 0.5, 0x88000000);
            fillF(g, x - half, top + r / 2.0, half * 2, 0.5, color);
        }
    }

    /** Triangle ARROW tall, pointing out of the strip. */
    private static void sideArrow(GuiGraphicsExtractor g, double x, double y, boolean right, int color) {
        int cols = (int) Math.ceil(ARROW / 2) * 2;
        for (int c = 0; c < cols; c++) {
            double half = ARROW / 2 * (1 - (c + 0.5) / cols);
            double cx = right ? x + c / 2.0 : x + cols / 2.0 - (c + 1) / 2.0;
            fillF(g, cx, y + ARROW / 2 - half, 0.5, half * 2, color);
        }
    }

    // ----- aim menu

    private static void aimMenu(GuiGraphicsExtractor g, Minecraft client, float partial) {
        aimPerson = null;
        aimSelected = null;
        if (client.gui.screen() != null || !client.player.isShiftKeyDown() || combatTicks > 0 || !ClientSettings.get().aimMenu) {
            lockUuid = null;
            return;
        }
        // The menu opens on the player under the crosshair and stays while Shift is held,
        // so the crosshair can move onto its rows.
        Player target = null;
        if (client.hitResult instanceof EntityHitResult hit && hit.getEntity() instanceof Player aimed) {
            target = aimed;
            lockUuid = aimed.getUUID().toString();
        } else if (lockUuid != null) {
            for (Player other : client.level.players()) {
                if (other.getUUID().toString().equals(lockUuid) && other.distanceTo(client.player) < 16) {
                    target = other;
                }
            }
        }
        if (target == null) {
            lockUuid = null;
            return;
        }
        Person person = null;
        for (Person p : people) {
            if (p.uuid().equals(target.getUUID().toString())) {
                person = p;
            }
        }
        if (person == null) {
            return;
        }
        List<String[]> items = new ArrayList<>();
        if (person.friend()) {
            items.add(new String[] {"trade", "거래 요청"});
            items.add(new String[] {"hide", person.hide() ? "내 위치 보이기" : "내 위치 숨기기"});
        } else {
            String friendLabel = switch (person.req()) {
                case "in" -> "친구 요청 수락";
                case "out" -> "친구 요청 보냄";
                case "denied" -> "거절됨 · 내일 다시";
                default -> "친구 추가 요청";
            };
            items.add(new String[] {"in".equals(person.req()) || person.req().isEmpty() ? "friend" : "", friendLabel});
            items.add(new String[] {"trade", "거래 요청"});
        }
        // anchored to the right of the player, a bit below the head
        Vec3 base = target.getPosition(partial);
        Vec3 right = new Vec3(client.gameRenderer.mainCamera().forwardVector()).cross(new Vec3(0, 1, 0)).normalize();
        Vec3 anchor = base.add(right.scale(target.getBbWidth() / 2 + 0.25)).add(0, target.getBbHeight() * 0.62, 0);
        int[] p = toScreen(client, g, anchor);
        if (p == null) {
            return;
        }
        Font font = MenuFont.menu();
        String header = person.name() + " · 평판 " + (person.rep() > 0 ? "+" : "") + person.rep();
        aimHeader = header;
        int w = font.width(header) + 12;
        for (String[] item : items) {
            w = Math.max(w, font.width(item[1]) + 12 + font.width(" ◀ 우클릭"));
        }
        int rowH = 13;
        int x = p[0];
        int y = p[1];
        int h = 12 + items.size() * rowH;
        g.fill(x, y, x + w, y + h, 0x5E000000);
        g.text(font, header, x + 6, y + 2, 0xFFFFFFFF, false);
        int cx = g.guiWidth() / 2;
        int cy = g.guiHeight() / 2;
        for (int i = 0; i < items.size(); i++) {
            String[] item = items.get(i);
            int ry = y + 12 + i * rowH;
            boolean enabled = !item[0].isEmpty();
            boolean selected = enabled && cx >= x && cx < x + w && cy >= ry && cy < ry + rowH;
            boolean done = item[0].equals(aimDone);
            if (selected) {
                g.fill(x, ry, x + w, ry + rowH, 0x47FFFFFF);
                aimSelected = item[0];
                aimPerson = person;
            }
            int color = done ? 0xFF7EE08F : enabled ? 0xFFFFFFFF : 0xFF9AA3AB;
            g.text(font, done ? "✓ 보냄" : item[1], x + 6, ry + 3, color, false);
            if (selected && !done) {
                g.text(font, "◀ 우클릭", x + w - 6 - font.width("◀ 우클릭"), ry + 3, 0xFFBBBBBB, false);
            }
        }
    }
}
