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
 * A party of two or more, everywhere (#67, party HUD mock round 1, confirmed 2026-12-23). On the left edge a small panel
 * with each member's name and health bar, like the arena's without the lives (inside an arena the arena's own panel is
 * drawn): the player first in green, those in another world dimmed with where they are. The names of the party are a
 * light red over their heads, on the far markers and on the compass strip. The server sends {"t":"partyHud","party":[{u,
 * n, hp, maxHp, w}]} twice a second, the player first, and an empty list when it is over.
 */
public final class PartyHud {
    private static final Identifier ID = Identifier.fromNamespaceAndPath("pyundlekit", "party_hud");
    private static final FontDescription HUD = new FontDescription.Resource(Identifier.fromNamespaceAndPath("pyundlekit", "hud"));
    /** The party's names. */
    static final int NAME_RED = 0xFF7373;
    /** The player's own name in the panels. */
    static final int OWN_GREEN = 0xFF7EE08F;
    private static final int TEXT = 0xFFE9ECEF;
    private static final int DIM = 0xFF878F97;
    private static final int BAR = 0xFFFF5A5A;
    private static final int BAR_DIM = 0x99FF5A5A;
    private static final int BAR_W = 44;
    private static final int ROW_H = 10;
    private static final int PAD_X = 4;

    /** world: where a member in another world is, or empty. */
    private record Member(String uuid, String name, double hp, double maxHp, String world) {
    }

    private static final List<Member> party = new ArrayList<>();
    private static long lastAt;

    private PartyHud() {
    }

    public static void register() {
        HudElementRegistry.attachElementAfter(VanillaHudElements.BOSS_BAR, ID, PartyHud::extract);
    }

    public static void handle(JsonObject m) {
        party.clear();
        for (JsonElement e : m.getAsJsonArray("party")) {
            JsonObject o = e.getAsJsonObject();
            party.add(new Member(o.get("u").getAsString(), o.get("n").getAsString(), o.get("hp").getAsDouble(),
                Math.max(1, o.get("maxHp").getAsDouble()), o.has("w") ? o.get("w").getAsString() : ""));
        }
        lastAt = System.currentTimeMillis();
    }

    private static boolean active() {
        return party.size() > 1 && System.currentTimeMillis() - lastAt < 3000;
    }

    /** In the player's party, or in the same arena run. */
    static boolean has(String uuid) {
        return active() && party.stream().anyMatch(m -> m.uuid().equals(uuid)) || ArenaHud.has(uuid);
    }

    /** The colour of a name over a head: the party's red, or -1 for the usual one. */
    public static int headColor(String uuid) {
        return has(uuid) ? NAME_RED : -1;
    }

    /** The colour of a name on the far markers and the compass strip. */
    static int nameColor(String uuid, int usual) {
        return has(uuid) ? NAME_RED : usual;
    }

    private static Component styled(String text) {
        return Component.literal(text).withStyle(style -> style.withFont(HUD));
    }

    private static void extract(GuiGraphicsExtractor g, DeltaTracker delta) {
        Minecraft client = Minecraft.getInstance();
        if (!active() || client.player == null || ArenaHud.inArena()) {
            return;
        }
        Font font = client.font;
        String me = client.player.getUUID().toString();
        int nameW = 24;
        int worldW = 0;
        for (Member m : party) {
            nameW = Math.max(nameW, font.width(styled(m.name())));
            worldW = Math.max(worldW, m.world().isEmpty() ? 0 : font.width(styled(m.world())));
        }
        int barX = PAD_X + nameW + 5;
        int w = barX + BAR_W + (worldW > 0 ? 4 + worldW : 0) + PAD_X;
        int h = party.size() * ROW_H + 4;
        int top = (g.guiHeight() - h) / 2;
        g.fill(0, top, w, top + h, 0xB3121416);
        int y = top + 2;
        for (Member m : party) {
            boolean away = !m.world().isEmpty();
            g.text(font, styled(m.name()), PAD_X, y + 1, m.uuid().equals(me) ? OWN_GREEN : away ? DIM : TEXT, false);
            g.fill(barX, y + 3, barX + BAR_W, y + 6, 0x80000000);
            g.fill(barX, y + 3, barX + (int) Math.round(BAR_W * Math.min(1, m.hp() / m.maxHp())), y + 6, away ? BAR_DIM : BAR);
            if (away) {
                g.text(font, styled(m.world()), barX + BAR_W + 4, y + 1, DIM, false);
            }
            y += ROW_H;
        }
    }
}
