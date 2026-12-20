package dev.shyunku.pyundlekit.client;

import com.google.gson.JsonObject;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/**
 * Notification cards from the server, bottom right above the subtitles. One card shows at a time,
 * oldest first, for 8 seconds; the ones waiting peek out behind it and the front card says how many.
 * M handles the front card (opens its tab) and drops it; a card that just runs out goes to the
 * home tab's recent list.
 */
public final class Toasts {
    private static final Identifier ID = Identifier.fromNamespaceAndPath("pyundlekit", "toasts");
    private static final long SHOW_MILLIS = 12000;
    private static final int RECENT_MAX = 10;
    private static final int W = 160;
    private static final int H = 32;

    /**
     * One card. M either sends {@code act} to the server (e.g. accept a trade request) or opens {@code tab}
     * ("friends", "coords", "trade:inbox" ...). {@code key} is the label next to the keycap; empty means "&lt;tab&gt; 탭".
     */
    public record Toast(String icon, String title, String body, String tab, long at, String key, JsonObject act) {
        public String keyLabel() {
            return key.isBlank() ? tabName(tab) + " 탭" : key;
        }

        /** What M (or a click in the recent list) does. */
        public void use() {
            if (act != null) {
                PyundleKitClient.send(act.deepCopy());
            } else {
                PyundleKitClient.requestMenu(tab.isBlank() ? "home" : tab);
            }
        }
    }

    private static final Deque<Toast> queue = new ArrayDeque<>();
    private static final List<Toast> recent = new ArrayList<>();
    /** When the front card started showing. */
    private static long frontSince;

    private Toasts() {
    }

    public static void register() {
        HudElementRegistry.attachElementAfter(VanillaHudElements.SUBTITLES, ID, Toasts::extract);
    }

    public static void handle(JsonObject message) {
        JsonObject act = message.has("act") && message.get("act").isJsonObject() ? message.getAsJsonObject("act") : null;
        Toast toast = new Toast(str(message, "icon"), str(message, "a"), str(message, "b"), str(message, "tab"),
            System.currentTimeMillis(), str(message, "key"), act);
        if (queue.isEmpty()) {
            frontSince = System.currentTimeMillis();
        }
        queue.addLast(toast);
    }

    public static void clear() {
        queue.clear();
        recent.clear();
    }

    /** Newest first. */
    /** Toasts waiting or on screen, front first. */
    public static List<Toast> queued() {
        return List.copyOf(queue);
    }

    public static List<Toast> recent() {
        return List.copyOf(recent);
    }

    public static void dropRecent(Toast toast) {
        recent.remove(toast);
    }

    /** The card on screen, if any, taking it off the queue. Null when nothing shows. */
    public static Toast takeFront() {
        expire();
        Toast front = queue.pollFirst();
        if (front == null) {
            return null;
        }
        frontSince = System.currentTimeMillis();
        return front;
    }

    /** Test hook: pretend the front card has been up for longer. */
    public static void testAge(long millis) {
        frontSince -= millis;
    }

    public static boolean showing() {
        expire();
        return !queue.isEmpty();
    }

    private static void expire() {
        long now = System.currentTimeMillis();
        while (!queue.isEmpty() && now - frontSince >= SHOW_MILLIS) {
            recent.add(0, queue.pollFirst());
            while (recent.size() > RECENT_MAX) {
                recent.remove(recent.size() - 1);
            }
            // the next one gets its full time from now
            frontSince = now;
        }
    }

    private static void extract(GuiGraphicsExtractor g, DeltaTracker delta) {
        Minecraft client = Minecraft.getInstance();
        expire();
        if (queue.isEmpty() || client.player == null) {
            return;
        }
        Font font = MenuFont.menu();
        int sw = g.guiWidth();
        int sh = g.guiHeight();
        // vanilla subtitles take the bottom right corner when they are on
        int bottom = sh - 8 - (Boolean.TRUE.equals(client.options.showSubtitles().get()) ? 40 : 0);
        Toast front = queue.peekFirst();
        String key = keyName();
        String tabName = front.keyLabel();
        int keyW = font.width(key) + 6;
        int rightW = keyW + 3 + font.width(tabName);
        // grow to fit a long name instead of cutting the message, up to half the screen
        int need = 30 + Math.max(font.width(front.title()) + 6, font.width(front.body()) + 8 + rightW + 6);
        int w = Math.max(W, Math.min(need, sw / 2 - 8));
        int x = sw - w - 8;
        int y = bottom - H;
        if (queue.size() > 1) {
            g.fill(x + 3, y + 3, x + w + 3, y + H + 3, 0xF0101216);
            g.outline(x + 3, y + 3, w, H, 0xFF2A2E34);
        }
        g.fill(x, y, x + w, y + H, 0xF0181B20);
        g.outline(x, y, w, H, 0xFF5A6068);
        ItemStack icon = stack(front.icon());
        if (!icon.isEmpty()) {
            g.item(icon, x + 8, y + 8);
        }
        int textW = w - 30 - rightW - 8;
        g.text(font, fit(font, front.title(), textW + rightW + 2), x + 30, y + 7, 0xFFFFCF4D, false);
        g.text(font, fit(font, front.body(), textW), x + 30, y + 19, 0xFFE9ECEF, false);
        int kx = x + w - 6 - rightW;
        g.fill(kx, y + 17, kx + keyW, y + 28, 0xFF3B3F45);
        g.outline(kx, y + 17, keyW, 11, 0xFF9AA3AB);
        g.text(font, key, kx + 3, y + 19, 0xFFFFFFFF, false);
        g.text(font, tabName, kx + keyW + 3, y + 19, 0xFF7EE08F, false);
        if (queue.size() > 1) {
            String more = "+" + (queue.size() - 1);
            int mw = font.width(more) + 6;
            g.fill(x + w - mw, y - 10, x + w, y, 0xFF3B3B3B);
            g.outline(x + w - mw, y - 10, mw, 10, 0xFF000000);
            g.text(font, more, x + w - mw + 3, y - 9, 0xFFFFCF4D, false);
        }
    }

    private static String keyName() {
        KeyMapping key = PyundleKitClient.openMenuKey();
        String name = key == null ? "M" : key.getTranslatedKeyMessage().getString();
        return name.length() > 6 ? name.substring(0, 6) : name;
    }

    public static String tabName(String tab) {
        return switch (tab == null ? "" : tab) {
            case "trade:inbox" -> "받을 물건함";
            case "friends" -> "친구";
            case "party" -> "파티";
            case "coords" -> "좌표";
            case "trade" -> "거래";
            case "achievements" -> "업적";
            case "settings" -> "설정";
            default -> "홈";
        };
    }

    static ItemStack stack(String id) {
        Identifier key = id == null ? null : Identifier.tryParse(id);
        Item item = key == null ? null : BuiltInRegistries.ITEM.getOptional(key).orElse(null);
        return item == null ? ItemStack.EMPTY : new ItemStack(item);
    }

    private static String fit(Font font, String text, int width) {
        if (font.width(text) <= width) {
            return text;
        }
        while (!text.isEmpty() && font.width(text + "…") > width) {
            text = text.substring(0, text.length() - 1);
        }
        return text + "…";
    }

    private static String str(JsonObject object, String key) {
        return object.has(key) && !object.get(key).isJsonNull() ? object.get(key).getAsString() : "";
    }
}
