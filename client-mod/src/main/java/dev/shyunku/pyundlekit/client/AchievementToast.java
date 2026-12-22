package dev.shyunku.pyundlekit.client;

import com.google.gson.JsonObject;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.toasts.Toast;
import net.minecraft.client.gui.components.toasts.ToastManager;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;

/**
 * My own achievement unlock, shown at the top right like a vanilla advancement toast (same manager, so it
 * slides in and stacks the same way). No points or rank here: those are only shown inside the menu.
 */
public final class AchievementToast implements Toast {
    private static final Identifier BACKGROUND = Identifier.withDefaultNamespace("toast/advancement");
    private static final long DISPLAY_MS = 5000L;
    /** Height of the vanilla card picture. */
    private static final int CARD_H = 32;

    private final String icon;
    private final String name;
    private final String order;
    /** The title this achievement gives, or empty: one more line on the card. */
    private final String title;
    private final int titleColor;
    private Visibility visibility = Visibility.SHOW;

    private AchievementToast(String icon, String name, String order, String title, int titleColor) {
        this.icon = icon;
        this.name = name;
        this.order = order;
        this.title = title;
        this.titleColor = titleColor;
    }

    /** Server message {"t":"achievement", icon, name, order, first, title?, titleColor?}. Falls back to a chat line when turned off. */
    public static void handle(JsonObject message) {
        Minecraft client = Minecraft.getInstance();
        String icon = message.has("icon") ? message.get("icon").getAsString() : "";
        String name = message.has("name") ? message.get("name").getAsString() : "";
        boolean first = message.has("first") && message.get("first").getAsBoolean();
        int n = message.has("order") ? message.get("order").getAsInt() : 0;
        String order = first ? "최초 달성" : n > 0 ? "서버 " + n + "번째" : "";
        String title = message.has("title") ? message.get("title").getAsString() : "";
        int titleColor = message.has("titleColor") ? message.get("titleColor").getAsInt() : 0xFFFFFF;
        if (!ClientSettings.get().achievementToast) {
            if (client.player != null) {
                client.player.sendSystemMessage(Component.literal("[")
                    .append(Component.literal(name).withStyle(net.minecraft.ChatFormatting.GREEN))
                    .append("] 업적을 서버에서 ")
                    .append(first ? Component.literal("최초").withStyle(net.minecraft.ChatFormatting.GOLD, net.minecraft.ChatFormatting.BOLD)
                        : Component.literal(n + "번째"))
                    .append("로 달성했습니다!"));
                if (!title.isEmpty()) {
                    client.player.sendSystemMessage(Component.literal("칭호 획득: ").withStyle(net.minecraft.ChatFormatting.GRAY)
                        .append(Component.literal(title).withColor(titleColor)));
                }
            }
            return;
        }
        client.gui.toastManager().addToast(new AchievementToast(icon, name, order, title, titleColor));
        shown++;
    }

    private static int shown;

    /** Tests: cards added since the game started. */
    public static int testShown() {
        return shown;
    }

    @Override
    public int height() {
        return title.isEmpty() ? CARD_H : CARD_H + 11;
    }

    @Override
    public Visibility getWantedVisibility() {
        return visibility;
    }

    @Override
    public void update(ToastManager manager, long time) {
        visibility = time >= DISPLAY_MS * manager.getNotificationDisplayTimeMultiplier() ? Visibility.HIDE : Visibility.SHOW;
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, Font vanilla, long time) {
        Font font = MenuFont.menu();
        if (title.isEmpty()) {
            g.blitSprite(RenderPipelines.GUI_TEXTURED, BACKGROUND, 0, 0, width(), height());
        } else {
            // the vanilla card, one plain row of it repeated to make room for the title line
            int cut = CARD_H - 6;
            g.blitSprite(RenderPipelines.GUI_TEXTURED, BACKGROUND, width(), CARD_H, 0, 0, 0, 0, width(), cut);
            for (int row = cut; row < height() - 6; row++) {
                g.blitSprite(RenderPipelines.GUI_TEXTURED, BACKGROUND, width(), CARD_H, 0, cut - 1, 0, row, width(), 1);
            }
            g.blitSprite(RenderPipelines.GUI_TEXTURED, BACKGROUND, width(), CARD_H, 0, cut, 0, height() - 6, width(), 6);
        }
        drawIcon(g, icon, 8, 8);
        g.text(font, "업적 달성!", 30, 7, 0xFFFFFF00, false);
        if (!order.isEmpty()) {
            g.text(font, order, width() - 7 - font.width(order), 7, order.startsWith("최초") ? 0xFFFFCF4D : 0xFFA0A0A0, false);
        }
        g.text(font, fit(font, name, width() - 30 - 6), 30, 18, 0xFFFFFFFF, false);
        if (!title.isEmpty()) {
            g.text(font, "칭호 획득:", 30, 29, 0xFFA0A0A0, false);
            int titleX = 30 + font.width("칭호 획득:") + 3;
            g.text(font, fit(font, title, width() - titleX - 6), titleX, 29, 0xFF000000 | titleColor, false);
        }
    }

    /** Same icons as the achievements tab: our own textures ("pyundle:...") or an item. */
    private static void drawIcon(GuiGraphicsExtractor g, String icon, int x, int y) {
        if (icon.startsWith("pyundle:")) {
            Identifier texture = Identifier.fromNamespaceAndPath("pyundlekit",
                "textures/gui/achievement/" + icon.substring("pyundle:".length()) + ".png");
            g.blit(texture, x, y, x + 16, y + 16, 0F, 1F, 0F, 1F);
            return;
        }
        ItemStack stack = AchievementIcon.stack(icon);
        if (!stack.isEmpty()) {
            g.item(stack, x, y);
        }
    }

    private static String fit(Font font, String text, int width) {
        if (font.width(text) <= width) {
            return text;
        }
        String cut = text;
        while (!cut.isEmpty() && font.width(cut + "…") > width) {
            cut = cut.substring(0, cut.length() - 1);
        }
        return cut + "…";
    }
}
