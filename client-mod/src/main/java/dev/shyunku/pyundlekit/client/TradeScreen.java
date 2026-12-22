package dev.shyunku.pyundlekit.client;

import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.ContainerScreen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/**
 * The direct trade window for mod users. The server still runs the trade as a 54-slot chest (so
 * players without the mod get a working chest view); this screen draws the same chest menu in the
 * agreed layout: my 3x3 on the left, theirs on the right, status and a confirm / cancel button
 * under each, the countdown in the middle and the player inventory below, in the vanilla style.
 * The chest's filler slots are neither drawn nor clickable; the button areas are the chest's
 * confirm / cancel slots. My 3x3 and the inventory below take every vanilla click (the server
 * checks them); the partner's 3x3 is look-only.
 */
public final class TradeScreen extends AbstractContainerScreen<ChestMenu> {
    /** Oxanium for Latin and digits, Noto Sans KR for Hangul, like the menu. */
    private final net.minecraft.client.gui.Font ui = MenuFont.menu();

    // chest slot numbers, as the plugin's TradeService lays them out
    private static final int[] MINE = {9, 10, 11, 18, 19, 20, 27, 28, 29};
    private static final int[] THEIRS = {15, 16, 17, 24, 25, 26, 33, 34, 35};
    private static final int CENTER = 22;
    private static final int MY_STATUS = 37;
    private static final int THEIR_STATUS = 43;
    private static final Set<Integer> CONFIRM = Set.of(45, 46, 47);
    private static final Set<Integer> CANCEL = Set.of(51, 52, 53);
    private static final Set<Integer> THEIRS_SET = Set.of(15, 16, 17, 24, 25, 26, 33, 34, 35);
    private static final Set<Integer> ITEM_SLOTS = Set.of(9, 10, 11, 18, 19, 20, 27, 28, 29, 15, 16, 17, 24, 25, 26, 33, 34, 35);

    static final int PANEL = 0xFFC6C6C6;
    static final int LABEL = 0xFF404040;
    private static final int OK = 0xFF2F7D3A;
    static final int WAIT = 0xFF6A6A6A;

    private final String other;

    public TradeScreen(ChestMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title, 176, 222);
        String text = title.getString();
        this.other = text.endsWith("와 거래") ? text.substring(0, text.length() - "와 거래".length()) : text;
        this.inventoryLabelY = 222 - 94;
    }

    public static boolean isTrade(ContainerScreen screen) {
        return screen.getMenu().getRowCount() == 6 && screen.getTitle().getString().endsWith("와 거래");
    }

    /** Swap the plain chest view of a trade for this screen, keeping the same open menu. */
    public static void swapIn(Minecraft client) {
        if (client.gui.screen() instanceof ContainerScreen screen && isTrade(screen) && client.player != null) {
            client.gui.setScreen(new TradeScreen(screen.getMenu(), client.player.getInventory(), screen.getTitle()));
        }
    }

    private boolean functional(Slot slot) {
        return slot.index >= 54 || ITEM_SLOTS.contains(slot.index);
    }

    private ItemStack chest(int slot) {
        return menu.getSlot(slot).getItem();
    }

    private boolean confirmed(int statusSlot) {
        ItemStack stack = chest(statusSlot);
        return !stack.isEmpty() && BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath().equals("lime_dye");
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float partial) {
        super.extractBackground(g, mouseX, mouseY, partial);
        int x = leftPos;
        int y = topPos;
        panel(g, x, y, imageWidth, imageHeight);
        for (Slot slot : menu.slots) {
            if (functional(slot)) {
                slotFrame(g, x + slot.x - 1, y + slot.y - 1);
            }
        }
    }

    /** vanilla-like panel: light top-left edge, dark bottom-right edge, black outline */
    static void panel(GuiGraphicsExtractor g, int x, int y, int w, int h) {
        g.fill(x - 1, y - 1, x + w + 1, y + h + 1, 0xFF000000);
        g.fill(x, y, x + w, y + h, PANEL);
        g.fill(x, y, x + w - 1, y + 1, 0xFFFFFFFF);
        g.fill(x, y, x + 1, y + h - 1, 0xFFFFFFFF);
        g.fill(x + 1, y + h - 1, x + w, y + h, 0xFF555555);
        g.fill(x + w - 1, y + 1, x + w, y + h, 0xFF555555);
    }

    static void slotFrame(GuiGraphicsExtractor g, int x, int y) {
        inset(g, x, y, 18, 18, 0xFF8B8B8B);
    }

    /** A sunken field, like a slot. */
    static void inset(GuiGraphicsExtractor g, int x, int y, int w, int h, int color) {
        g.fill(x, y, x + w, y + h, color);
        g.fill(x, y, x + w - 1, y + 1, 0xFF373737);
        g.fill(x, y, x + 1, y + h - 1, 0xFF373737);
        g.fill(x + 1, y + h - 1, x + w, y + h, 0xFFFFFFFF);
        g.fill(x + w - 1, y + 1, x + w, y + h, 0xFFFFFFFF);
    }

    @Override
    protected void extractLabels(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        g.text(ui, title, titleLabelX, titleLabelY, LABEL, false);
        g.text(ui, "나", 8, 25, LABEL, false);
        g.text(ui, other, imageWidth - 8 - ui.width(other), 25, LABEL, false);
        g.text(ui, playerInventoryTitle, inventoryLabelX, inventoryLabelY, LABEL, false);
    }

    @Override
    protected void extractSlot(GuiGraphicsExtractor g, Slot slot, int mouseX, int mouseY) {
        if (functional(slot)) {
            super.extractSlot(g, slot, mouseX, mouseY);
        }
    }

    @Override
    protected void slotClicked(Slot slot, int slotId, int button, ContainerInput input) {
        if (slot != null && !functional(slot) && !CONFIRM.contains(slot.index) && !CANCEL.contains(slot.index)) {
            return;
        }
        // the partner's 3x3 is look-only; the server refuses it too
        if (slot != null && THEIRS_SET.contains(slot.index)) {
            return;
        }
        super.slotClicked(slot, slotId, button, input);
    }

    @Override
    protected void extractTooltip(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        // everything that is not a slot goes on top, over any hover highlight of the hidden chest slots
        if (hoveredSlot != null && !functional(hoveredSlot)) {
            int hx = leftPos + hoveredSlot.x;
            int hy = topPos + hoveredSlot.y;
            g.fill(hx - 1, hy - 1, hx + 17, hy + 17, PANEL);
        }
        drawStatus(g, mouseX, mouseY);
        if (hoveredSlot != null && !functional(hoveredSlot)) {
            extractCarriedItem(g, mouseX, mouseY);
            return;
        }
        super.extractTooltip(g, mouseX, mouseY);
    }

    private void drawStatus(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        int x = leftPos;
        int y = topPos;
        boolean mine = confirmed(MY_STATUS);
        boolean theirs = confirmed(THEIR_STATUS);
        String myText = mine ? "확정 ✓" : "고르는 중";
        String theirText = theirs ? "확정 ✓" : "고르는 중";
        g.text(ui, myText, x + 8, y + 93, mine ? OK : WAIT, false);
        g.text(ui, theirText, x + imageWidth - 8 - ui.width(theirText), y + 93, theirs ? OK : WAIT, false);
        button(g, mine ? "확정함" : "확정", x + 7, y + 107, mine, mouseX, mouseY);
        button(g, "취소", x + 115, y + 107, false, mouseX, mouseY);

        // middle: the swap mark, or the countdown once both confirmed
        int cx = x + 88;
        ItemStack center = chest(CENTER);
        String id = center.isEmpty() ? "" : BuiltInRegistries.ITEM.getKey(center.getItem()).getPath();
        if (id.equals("clock")) {
            String count = Integer.toString(center.getCount());
            g.pose().pushMatrix();
            g.pose().translate(cx, y + 50);
            g.pose().scale(2F, 2F);
            g.text(ui, count, -ui.width(count) / 2, 0, OK, false);
            g.pose().popMatrix();
            g.text(ui, "초 뒤 교환", cx - ui.width("초 뒤 교환") / 2, y + 70, LABEL, false);
        } else {
            g.pose().pushMatrix();
            g.pose().translate(cx, y + 52);
            g.pose().scale(1.5F, 1.5F);
            g.text(ui, "⇄", -ui.width("⇄") / 2, 0, LABEL, false);
            g.pose().popMatrix();
            if (changedMark(center)) {
                g.text(ui, "바뀌어서", cx - ui.width("바뀌어서") / 2, y + 68, 0xFFB33333, false);
                g.text(ui, "확정 풀림", cx - ui.width("확정 풀림") / 2, y + 78, 0xFFB33333, false);
            }
        }
    }

    private static boolean changedMark(ItemStack center) {
        var lore = center.get(net.minecraft.core.component.DataComponents.LORE);
        return lore != null && lore.lines().stream().anyMatch(line -> line.getString().contains("확정 풀림"));
    }

    private void button(GuiGraphicsExtractor g, String label, int bx, int by, boolean off, int mouseX, int mouseY) {
        button(g, ui, label, bx, by, 54, 18, off, mouseX, mouseY);
    }

    static void button(GuiGraphicsExtractor g, net.minecraft.client.gui.Font ui, String label, int bx, int by, int w, int h, boolean off,
                       int mouseX, int mouseY) {
        boolean hover = !off && mouseX >= bx && mouseX < bx + w && mouseY >= by && mouseY < by + h;
        g.fill(bx - 1, by - 1, bx + w + 1, by + h + 1, hover ? 0xFFFFFFFF : 0xFF000000);
        if (off) {
            g.fill(bx, by, bx + w, by + h, 0xFF3A3A3A);
        } else {
            g.fill(bx, by, bx + w, by + h, hover ? 0xFF7D8BB5 : 0xFF6F6F6F);
            g.fill(bx, by, bx + w, by + 1, hover ? 0xFFBCC6FF : 0xFFAAAAAA);
            g.fill(bx, by, bx + 1, by + h, hover ? 0xFFBCC6FF : 0xFFAAAAAA);
            g.fill(bx, by + h - 1, bx + w, by + h, hover ? 0xFF4E5A86 : 0xFF555555);
            g.fill(bx + w - 1, by, bx + w, by + h, hover ? 0xFF4E5A86 : 0xFF555555);
        }
        g.text(ui, label, bx + (w - ui.width(label)) / 2, by + (h - 8) / 2, off ? 0xFFA0A0A0 : 0xFFFFFFFF, !off);
    }
}
