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
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;

/**
 * 0.4.0 HUD: the compass strip at the top (friends and the guided waypoint on it), name markers over
 * friends within 1000 blocks, and the Shift aim menu next to the player the crosshair is on.
 * The server pushes who is around ("people") every half second.
 */
public final class SocialHud {
    private static final Identifier ID = Identifier.fromNamespaceAndPath("pyundlekit", "social");
    private static final int MARKER_RANGE = 1000;
    private static final int[] COLORS = {0xFF7EE08F, 0xFF6CC4FF, 0xFFFFCF4D, 0xFFFF9BD2, 0xFFB79CFF, 0xFFFFA05A, 0xFF5AE0D0, 0xFFE0E05A};
    private static final int NAV_COLOR = 0xFFFF8A8A;

    /** One other player as the server describes them. Position only for friends who show it to me. */
    public record Person(String uuid, String name, String rel, int rep, String req, boolean hide, boolean hasPos, double x, double y, double z) {
        boolean friend() {
            return "friend".equals(rel);
        }
    }

    public record Nav(long id, String name, double x, double y, double z) {
    }

    private static List<Person> people = List.of();
    private static List<Person> drawn = List.of();
    /** Last two pushed positions per player, to glide between pushes: uuid -> {x0,y0,z0,x1,y1,z1,t1}. */
    private static final java.util.Map<String, double[]> track = new java.util.HashMap<>();
    private static final double PUSH_MILLIS = 500;
    private static Nav nav;
    private static int myRep;

    // aim menu
    private static int combatTicks;
    private static String aimSelected;
    private static String aimDone;
    private static int aimDoneTicks;
    private static Person aimPerson;
    private static String lockUuid;

    /** The aim menu row under the crosshair, or null (tests). */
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
                g.pose().translate(0, 22);
            }
            original.extractRenderState(g, delta);
            if (shift) {
                g.pose().popMatrix();
            }
        });
    }

    public static List<Person> people() {
        return people;
    }

    public static void clear() {
        people = List.of();
        nav = null;
    }

    public static void handle(JsonObject message) {
        List<Person> list = new ArrayList<>();
        if (message.has("list")) {
            for (JsonElement element : message.getAsJsonArray("list")) {
                JsonObject item = element.getAsJsonObject();
                boolean pos = item.has("x");
                list.add(new Person(str(item, "u"), str(item, "n"), str(item, "rel"), item.has("rep") ? item.get("rep").getAsInt() : 0,
                    str(item, "req"), item.has("hide") && item.get("hide").getAsBoolean(), pos,
                    pos ? item.get("x").getAsDouble() + 0.5 : 0, pos ? item.get("y").getAsDouble() : 0, pos ? item.get("z").getAsDouble() + 0.5 : 0));
            }
        }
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
            nav = new Nav(n.get("id").getAsLong(), str(n, "n"), n.get("x").getAsInt() + 0.5, n.get("y").getAsInt(), n.get("z").getAsInt() + 0.5);
        } else {
            nav = null;
        }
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

    static int colorOf(String uuid) {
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

    /** Name + distance over friends within 1000 blocks, and a flag over the guided waypoint. */
    private static void markers(GuiGraphicsExtractor g, Minecraft client, Vec3 eye) {
        Font font = client.font;
        for (Person person : drawn) {
            if (!person.friend() || !person.hasPos() || !ClientSettings.get().friendMarkers) {
                continue;
            }
            Vec3 at = new Vec3(person.x(), person.y() + 2.3, person.z());
            double d = at.distanceTo(eye);
            if (d > MARKER_RANGE || d < 6) {
                continue;
            }
            int[] p = toScreen(client, g, at);
            if (p == null) {
                continue;
            }
            String label = person.name() + " " + distance(d) + "m";
            int lw = font.width(label);
            int color = colorOf(person.uuid());
            g.fill(p[0] - lw / 2 - 3, p[1] - 14, p[0] + lw / 2 + 3, p[1] - 3, 0x70000000);
            g.text(font, person.name(), p[0] - lw / 2, p[1] - 12, 0xFFFFFFFF, false);
            g.text(font, distance(d) + "m", p[0] - lw / 2 + font.width(person.name() + " "), p[1] - 12, color, false);
            g.fill(p[0] - 2, p[1] - 1, p[0] + 3, p[1] + 4, 0xFF000000);
            g.fill(p[0] - 1, p[1], p[0] + 2, p[1] + 3, color);
        }
        if (nav != null && ClientSettings.get().navFlag) {
            Vec3 at = new Vec3(nav.x(), nav.y() + 1.5, nav.z());
            int[] p = toScreen(client, g, at);
            if (p != null) {
                double d = at.distanceTo(eye);
                String label = nav.name() + " " + distance(d) + "m";
                int lw = font.width(label);
                g.fill(p[0] - lw / 2 - 3, p[1] - 14, p[0] + lw / 2 + 3, p[1] - 3, 0x70000000);
                g.text(font, label, p[0] - lw / 2, p[1] - 12, NAV_COLOR, false);
                flag(g, p[0] - 1, p[1] - 1, NAV_COLOR);
            }
        }
    }

    private static void flag(GuiGraphicsExtractor g, int x, int y, int color) {
        g.fill(x, y, x + 1, y + 8, 0xFFFFFFFF);
        g.fill(x + 1, y, x + 5, y + 3, color);
    }

    // ----- compass strip

    private static final int BH = 15;
    private static final double SPAN = 60;

    private static void strip(GuiGraphicsExtractor g, Minecraft client, Vec3 eye) {
        int sw = g.guiWidth();
        int w = Math.max(120, Math.round(sw * 0.3F));
        int left = (sw - w) / 2;
        int top = 2;
        double k = (w / 2.0) / SPAN;
        int center = sw / 2;
        // background, fading out at both ends
        for (int x = 0; x < w; x++) {
            double r = Math.abs((x - w / 2.0) / (w / 2.0));
            int alpha = (int) (0x4A * (r < 0.6 ? 1 : Math.max(0, 1 - (r - 0.6) / 0.4)));
            g.fill(left + x, top, left + x + 1, top + BH, alpha << 24);
        }
        double head = heading(client);
        for (int a = 0; a < 360; a += 15) {
            double rel = wrap(a - head);
            if (Math.abs(rel) > SPAN) {
                continue;
            }
            double end = Math.abs(rel) / SPAN;
            double op = (end < 0.45 ? 1 : Math.max(0, 1 - (end - 0.45) / 0.55)) * Math.max(0, Math.min(1, (Math.abs(rel) - 13) / 9));
            if (op <= 0.02) {
                continue;
            }
            int x = (int) Math.round(center + rel * k);
            String dir = switch (a) {
                case 0 -> "N";
                case 45 -> "NE";
                case 90 -> "E";
                case 135 -> "SE";
                case 180 -> "S";
                case 225 -> "SW";
                case 270 -> "W";
                case 315 -> "NW";
                default -> null;
            };
            int alpha = (int) Math.round(op * 255) << 24;
            g.fill(x, top, x + 1, top + (dir != null ? 4 : 3), alpha | 0xFFFFFF);
            String label = dir != null ? dir : String.valueOf(a);
            int color = a == 0 ? 0xFFD84D : dir != null ? 0xFFFFFF : 0xCFCFCF;
            PixelFont.draw(g, label, x - PixelFont.width(label) / 2, top + BH - 3 - PixelFont.HEIGHT, alpha | color);
        }
        // current heading in white, with a small marker above
        String hd = String.valueOf((int) Math.round(head) % 360);
        PixelFont.draw(g, hd, center - PixelFont.width(hd) / 2, top + BH - 3 - PixelFont.HEIGHT, 0xFFFFFFFF);
        for (int i = 0; i < 4; i++) {
            g.fill(center - 3 + i, top - 2 + i, center + 4 - i, top - 1 + i, 0xFFFFFFFF);
        }

        // friends (and the guided waypoint) on the strip
        Font font = client.font;
        List<Person> inside = new ArrayList<>();
        List<double[]> outside = new ArrayList<>();
        List<Person> outsidePeople = new ArrayList<>();
        for (Person person : drawn) {
            if (!person.friend() || !person.hasPos()) {
                continue;
            }
            double rel = wrap(bearing(person.x() - eye.x, person.z() - eye.z) - head);
            double d = Math.hypot(person.x() - eye.x, person.z() - eye.z);
            if (Math.abs(rel) <= SPAN) {
                inside.add(person);
            } else {
                outside.add(new double[] {rel, d});
                outsidePeople.add(person);
            }
        }
        inside.sort(Comparator.comparingDouble(p -> -Math.hypot(p.x() - eye.x, p.z() - eye.z)));
        int below = top + BH + 2;
        int labelY = below;
        for (Person person : inside) {
            double rel = wrap(bearing(person.x() - eye.x, person.z() - eye.z) - head);
            int x = (int) Math.round(center + rel * k);
            downArrow(g, x, top, colorOf(person.uuid()));
            if (Math.abs(rel) <= 15) {
                double d = Math.hypot(person.x() - eye.x, person.z() - eye.z);
                String name = person.name();
                String dist = distance(d);
                int lw = font.width(name) + 3 + PixelFont.width(dist);
                int lx = x - lw / 2;
                g.text(font, name, lx, labelY, colorOf(person.uuid()), true);
                PixelFont.draw(g, dist, lx + font.width(name) + 3, labelY + 1, colorOf(person.uuid()));
                labelY += 10;
            }
        }
        for (int side = -1; side <= 1; side += 2) {
            int count = 0;
            double nearest = Double.MAX_VALUE;
            int color = 0;
            for (int i = 0; i < outside.size(); i++) {
                double[] o = outside.get(i);
                if (Math.signum(o[0]) != side) {
                    continue;
                }
                count++;
                if (o[1] < nearest) {
                    nearest = o[1];
                    color = colorOf(outsidePeople.get(i).uuid());
                }
            }
            if (count == 0) {
                continue;
            }
            int ex = side > 0 ? left + w + 2 : left - 7;
            sideArrow(g, ex, top + 4, side > 0, color);
            String n = String.valueOf(count);
            g.text(font, n, side > 0 ? ex + 7 : ex - 2 - font.width(n), top + 4, 0xFFFFFFFF, true);
        }
        if (nav != null && ClientSettings.get().navFlag) {
            double rel = wrap(bearing(nav.x() - eye.x, nav.z() - eye.z) - head);
            int x = (int) Math.round(center + Math.max(-SPAN, Math.min(SPAN, rel)) * k);
            flag(g, x - 1, top + 3, NAV_COLOR);
            if (Math.abs(rel) <= 15) {
                String dist = distance(Math.hypot(nav.x() - eye.x, nav.z() - eye.z));
                int lw = font.width(nav.name()) + 3 + PixelFont.width(dist);
                g.text(font, nav.name(), x - lw / 2, labelY, NAV_COLOR, true);
                PixelFont.draw(g, dist, x - lw / 2 + font.width(nav.name()) + 3, labelY + 1, NAV_COLOR);
            }
        }
    }

    /** 7x5 arrow pointing down, its top on the strip's top edge. */
    private static void downArrow(GuiGraphicsExtractor g, int x, int top, int color) {
        for (int row = 0; row < 4; row++) {
            g.fill(x - 3 + row - 1, top + row, x + 4 - row + 1, top + row + 1, 0x88000000);
        }
        for (int row = 0; row < 4; row++) {
            g.fill(x - 3 + row, top + row, x + 4 - row, top + row + 1, color);
        }
    }

    /** 4x7 arrow pointing out of the strip. */
    private static void sideArrow(GuiGraphicsExtractor g, int x, int y, boolean right, int color) {
        for (int col = 0; col < 4; col++) {
            int c = right ? col : 3 - col;
            g.fill(x + c, y + col, x + c + 1, y + 7 - col, color);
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
        Font font = client.font;
        String header = person.name() + " · 평판 " + (person.rep() > 0 ? "+" : "") + person.rep();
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
