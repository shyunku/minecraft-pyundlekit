package dev.shyunku.pyundlekit.client;

import com.google.gson.JsonObject;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.toasts.Toast;
import net.minecraft.client.gui.components.toasts.ToastManager;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/**
 * My own achievement unlock, shown at the top right like a vanilla advancement toast (same manager, so it
 * slides in and stacks the same way). No points or rank here: those are only shown inside the menu.
 */
public final class AchievementToast implements Toast {
    private static final Identifier BACKGROUND = Identifier.withDefaultNamespace("toast/advancement");
    private static final long DISPLAY_MS = 5000L;

    private final String icon;
    private final String name;
    private final String order;
    private Visibility visibility = Visibility.SHOW;

    private AchievementToast(String icon, String name, String order) {
        this.icon = icon;
        this.name = name;
        this.order = order;
    }

    /** Server message {"t":"achievement", icon, name, order, first}. Falls back to a chat line when turned off. */
    public static void handle(JsonObject message) {
        Minecraft client = Minecraft.getInstance();
        String icon = message.has("icon") ? message.get("icon").getAsString() : "";
        String name = message.has("name") ? message.get("name").getAsString() : "";
        boolean first = message.has("first") && message.get("first").getAsBoolean();
        int n = message.has("order") ? message.get("order").getAsInt() : 0;
        String order = first ? "최초 달성" : n > 0 ? "서버 " + n + "번째" : "";
        if (!ClientSettings.get().achievementToast) {
            if (client.player != null) {
                client.player.sendSystemMessage(Component.literal("[")
                    .append(Component.literal(name).withStyle(net.minecraft.ChatFormatting.GREEN))
                    .append("] 업적을 서버에서 ")
                    .append(first ? Component.literal("최초").withStyle(net.minecraft.ChatFormatting.GOLD, net.minecraft.ChatFormatting.BOLD)
                        : Component.literal(n + "번째"))
                    .append("로 달성했습니다!"));
            }
            return;
        }
        client.gui.toastManager().addToast(new AchievementToast(icon, name, order));
        shown++;
    }

    private static int shown;

    /** Tests: cards added since the game started. */
    public static int testShown() {
        return shown;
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
        g.blitSprite(RenderPipelines.GUI_TEXTURED, BACKGROUND, 0, 0, width(), height());
        drawIcon(g, icon, 8, 8);
        g.text(font, "업적 달성!", 30, 7, 0xFFFFFF00, false);
        if (!order.isEmpty()) {
            g.text(font, order, width() - 7 - font.width(order), 7, order.startsWith("최초") ? 0xFFFFCF4D : 0xFFA0A0A0, false);
        }
        g.text(font, fit(font, name, width() - 30 - 6), 30, 18, 0xFFFFFFFF, false);
    }

    /** Same icons as the achievements tab: our own textures ("pyundle:...") or an item id. */
    private static void drawIcon(GuiGraphicsExtractor g, String icon, int x, int y) {
        if (icon.startsWith("pyundle:")) {
            Identifier texture = Identifier.fromNamespaceAndPath("pyundlekit",
                "textures/gui/achievement/" + icon.substring("pyundle:".length()) + ".png");
            g.blit(texture, x, y, x + 16, y + 16, 0F, 1F, 0F, 1F);
            return;
        }
        Identifier id = Identifier.tryParse(icon);
        Item item = id == null ? null : BuiltInRegistries.ITEM.getOptional(id).orElse(null);
        if (item != null) {
            g.item(new ItemStack(item), x, y);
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
