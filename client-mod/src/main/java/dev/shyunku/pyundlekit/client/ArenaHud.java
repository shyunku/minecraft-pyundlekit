package dev.shyunku.pyundlekit.client;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.ArrayList;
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

/**
 * The boss arena HUD (#36 HUD mock round 3, confirmed 2026-12-20): under the compass strip, "[name] [health%]" and
 * the time left over a 280 wide layered health bar and a thin white time bar; on the left edge, a small panel with
 * each party member's name, lives and a health bar. The bar has one layer per 100 health; what is left over goes to
 * the last layer (13,262 = 131 layers of 100 and a last one of 162). The last layer is always red and the ones above
 * it go on orange, yellow, green, blue, indigo, violet and round again. "x35" counts the layers left.
 * The server stops sending the vanilla boss bar to players with the mod inside an arena.
 */
public final class ArenaHud {
    private static final Identifier ID = Identifier.fromNamespaceAndPath("pyundlekit", "arena_hud");
    private static final FontDescription MENU = MenuFont.MENU;
    private static final FontDescription SMALL = new FontDescription.Resource(Identifier.fromNamespaceAndPath("pyundlekit", "small"));
    private static final FontDescription HUD = new FontDescription.Resource(Identifier.fromNamespaceAndPath("pyundlekit", "hud"));
    private static final int[] RAINBOW = {0xFF4444, 0xFF9A2E, 0xFFE14A, 0x5FE36A, 0x3FA9FF, 0x4B5CFF, 0xB04CFF};
    static final int BAR_W = 280;
    private static final int BAR_H = 8;

    private record Member(String uuid, String name, int lives, double hp, double maxHp, boolean off, int back) {
    }

    private static String name = "";
    private static double hp = -1;
    private static double max = 0;
    private static int left;
    private static int limit = 1;
    private static int maxLives = 3;
    private static final List<Member> party = new ArrayList<>();
    private static long lastAt;
    private static boolean done;

    private ArenaHud() {
    }

    /** Tests: the boss health the HUD shows (-1 before the boss). */
    public static double bossHealth() {
        return hp;
    }

    public static void register() {
        HudElementRegistry.attachElementAfter(VanillaHudElements.BOSS_BAR, ID, ArenaHud::extract);
    }

    public static void handle(JsonObject m) {
        if (m.has("off") && m.get("off").getAsBoolean()) {
            lastAt = 0;
            return;
        }
        done = m.has("done") && m.get("done").getAsBoolean();
        name = m.has("name") ? m.get("name").getAsString() : name;
        hp = m.has("hp") ? m.get("hp").getAsDouble() : -1;
        max = m.has("max") ? m.get("max").getAsDouble() : 0;
        left = m.has("left") ? m.get("left").getAsInt() : 0;
        limit = Math.max(1, m.has("limit") ? m.get("limit").getAsInt() : 1);
        maxLives = m.has("maxLives") ? m.get("maxLives").getAsInt() : 3;
        party.clear();
        if (m.has("party")) {
            for (JsonElement e : m.getAsJsonArray("party")) {
                JsonObject o = e.getAsJsonObject();
                party.add(new Member(o.get("u").getAsString(), o.get("n").getAsString(), o.get("lives").getAsInt(),
                    o.get("hp").getAsDouble(), Math.max(1, o.get("maxHp").getAsDouble()),
                    o.has("off") && o.get("off").getAsBoolean(), o.has("back") ? o.get("back").getAsInt() : -1));
            }
        }
        lastAt = System.currentTimeMillis();
    }

    /** Shown while updates come (every 5 ticks) and the player stands in the arena world. */
    private static boolean active(Minecraft client) {
        return lastAt > 0 && System.currentTimeMillis() - lastAt < 2000 && client.level != null
            && "pyundle_boss".equals(client.level.dimension().identifier().getPath());
    }

    /** In a boss arena with the HUD coming (the leave button shows). */
    static boolean inArena() {
        return active(Minecraft.getInstance());
    }

    /** The run is over (killed or failed): leaving needs no confirmation. */
    static boolean done() {
        return done;
    }

    static String bossName() {
        return name;
    }

    static int secondsLeft() {
        return left;
    }

    static int maxLives() {
        return maxLives;
    }

    /** This player's lives left, or -1 when not in the list. */
    static int myLives() {
        Minecraft client = Minecraft.getInstance();
        String me = client.player == null ? "" : client.player.getUUID().toString();
        for (Member m : party) {
            if (m.uuid().equals(me)) {
                return m.lives();
            }
        }
        return -1;
    }

    /** In this arena run together with others (their names are the party's red, #67). */
    static boolean has(String uuid) {
        return party.size() > 1 && inArena() && party.stream().anyMatch(m -> m.uuid().equals(uuid));
    }

    /** Members still in the run: online with a life left. */
    static int partyLeft() {
        int n = 0;
        for (Member m : party) {
            if (!m.off() && m.lives() > 0) {
                n++;
            }
        }
        return n;
    }

    private static Component styled(String text, FontDescription face) {
        return Component.literal(text).withStyle(style -> style.withFont(face));
    }

    /** Layer colour; layer 1 is the last (bottom) one. */
    static int layerColor(int layer) {
        return 0xFF000000 | RAINBOW[(layer - 1) % RAINBOW.length];
    }

    /**
     * For health h of max m: {layer now (1 = the last), layers in all, share of the layer now still full}.
     * The leftover under 100 is part of the last layer.
     */
    public static double[] layers(double h, double m) {
        int total = Math.max(1, (int) Math.floor(m / 100));
        double base = m - (total - 1) * 100;
        if (h <= base) {
            return new double[] {1, total, base <= 0 ? 0 : h / base};
        }
        int above = (int) Math.ceil((h - base) / 100);
        double inLayer = h - base - (above - 1) * 100;
        return new double[] {1 + above, total, inLayer / 100};
    }

    private static void extract(GuiGraphicsExtractor g, DeltaTracker delta) {
        Minecraft client = Minecraft.getInstance();
        if (!active(client)) {
            return;
        }
        Font font = client.font;
        if (!done) {
            drawBoss(g, font);
            drawParty(g, font);
        }
    }

    private static void drawBoss(GuiGraphicsExtractor g, Font font) {
        int x = (g.guiWidth() - BAR_W) / 2;
        int top = SocialHud.stripBottom() + 2;
        // text line: name and health on the left, time left on the right
        Component nm = styled(name, MENU);
        g.text(font, nm, x, top, 0xFFFFFFFF, true);
        if (hp >= 0 && max > 0) {
            int pct = (int) Math.ceil(hp / max * 100);
            g.text(font, styled(pct + "%", MENU), x + font.width(nm) + 4, top, 0xFFD5DAE0, true);
        }
        String time = String.format("%d:%02d", left / 60, left % 60);
        Component tm = styled(time, MENU);
        g.text(font, tm, x + BAR_W - font.width(tm), top, 0xFFFFFFFF, true);

        int by = top + 11;
        if (hp >= 0 && max > 0) {
            double[] l = layers(hp, max);
            int layer = (int) l[0];
            g.fill(x, by, x + BAR_W, by + BAR_H, layer > 1 ? layerColor(layer - 1) : 0xFF2A1414);
            int w = (int) Math.round(BAR_W * l[2]);
            int c = layerColor(layer);
            g.fill(x, by, x + w, by + BAR_H, c);
            // a little light on top and shade at the bottom of the bar, as in the mock
            g.fill(x, by, x + BAR_W, by + 1, 0x2EFFFFFF);
            g.fill(x, by + BAR_H - 2, x + BAR_W, by + BAR_H, 0x2E000000);
            if (layer > 1) {
                Component mul = styled("x" + layer, SMALL);
                int mw = font.width(mul);
                // the small face's glyphs sit about 1.5 below its box top: this centres them in the bar
                g.pose().pushMatrix();
                g.pose().translate(0F, -0.5F);
                outlined(g, font, mul, x + BAR_W - 3 - mw, by);
                g.pose().popMatrix();
            }
        } else {
            g.fill(x, by, x + BAR_W, by + BAR_H, 0x66000000);
        }
        // white time bar right under it
        int ty = by + BAR_H + 1;
        g.fill(x, ty, x + BAR_W, ty + 2, 0x2EFFFFFF);
        g.fill(x, ty, x + (int) Math.round(BAR_W * Math.min(1, left / (double) limit)), ty + 2, 0xFFFFFFFF);
    }

    private static void outlined(GuiGraphicsExtractor g, Font font, Component text, int x, int y) {
        int[][] around = {{-1, 0}, {1, 0}, {0, -1}, {0, 1}};
        for (int[] d : around) {
            g.text(font, text, x + d[0], y + d[1], 0xC0000000, false);
        }
        g.text(font, text, x, y, 0xFFFFFFFF, false);
    }

    private static void drawParty(GuiGraphicsExtractor g, Font font) {
        if (party.isEmpty()) {
            return;
        }
        int rowH = 10;
        int nameW = 0;
        for (Member m : party) {
            nameW = Math.max(nameW, font.width(styled(m.name(), HUD)));
        }
        nameW = Math.max(nameW, 24);
        String hearts = "♥".repeat(Math.max(1, maxLives));
        int heartsW = font.width(styled(hearts, HUD));
        int barW = 44;
        int padX = 4;
        int w = padX + nameW + 4 + heartsW + 5 + barW + padX;
        int h = party.size() * rowH + 4;
        int top = (g.guiHeight() - h) / 2;
        g.fill(0, top, w, top + h, 0xB3121416);
        int y = top + 2;
        // the player first and in green, as in the panel outside the arenas (#67)
        Minecraft client = Minecraft.getInstance();
        String me = client.player == null ? "" : client.player.getUUID().toString();
        List<Member> rows = new ArrayList<>(party);
        rows.sort(java.util.Comparator.comparing(m -> !m.uuid().equals(me)));
        for (Member m : rows) {
            boolean out = m.off() || m.lives() <= 0;
            int x = padX;
            g.text(font, styled(m.name(), HUD), x, y + 1, out ? 0xFF878F97 : m.uuid().equals(me) ? PartyHud.OWN_GREEN : 0xFFE9ECEF, false);
            x += nameW + 4;
            String full = "♥".repeat(Math.max(0, Math.min(maxLives, m.lives())));
            String lost = "♥".repeat(Math.max(0, maxLives - Math.max(0, m.lives())));
            g.text(font, styled(full, HUD), x, y + 1, 0xFFFF5A5A, false);
            g.text(font, styled(lost, HUD), x + font.width(styled(full, HUD)), y + 1, 0xFF4A4F55, false);
            x += heartsW + 5;
            int barY = y + 3;
            if (m.back() < 0) {
                g.fill(x, barY, x + barW, barY + 3, 0x80000000);
            }
            if (m.back() >= 0) {
                Component back = styled("부활 " + m.back() + "초", HUD);
                g.text(font, back, x, y + 1, 0xFF878F97, false);
            } else if (!out) {
                g.fill(x, barY, x + (int) Math.round(barW * Math.min(1, m.hp() / m.maxHp())), barY + 3, 0xFFFF5A5A);
            }
            y += rowH;
        }
    }
}
