package dev.shyunku.pyundlekit.client;

import dev.shyunku.pyundlekit.client.mixin.SlotPosAccessor;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.ContainerScreen;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.item.component.CustomModelData;

/**
 * The cooking pot window (#44). The server runs the pot as a 27-slot chest titled "조리 냄비"; this
 * screen draws that menu in the agreed layout out of the vanilla furnace GUI pieces (so resource
 * packs carry over): the bowl/bottle slot a little apart on the left, three ingredient slots, arrow
 * and the large result slot in one row; the flame and the water slot under the middle ingredient with
 * a water bar beside it, and a small arrow to the take-only slot for used-up buckets and bottles.
 * Empty input slots show a faint hint. The chest slot numbers match the plugin's CookingPots.
 */
public final class PotScreen extends AbstractContainerScreen<ChestMenu> {
    public static final String TITLE = "조리 냄비";
    private static final Identifier BG = Identifier.withDefaultNamespace("textures/gui/container/furnace.png");
    private static final Identifier LIT = Identifier.withDefaultNamespace("container/furnace/lit_progress");
    private static final Identifier BURN = Identifier.withDefaultNamespace("container/furnace/burn_progress");

    // chest slot -> item corner in this screen
    private static final Map<Integer, int[]> POS = Map.of(
        1, new int[] {45, 17}, 2, new int[] {63, 17}, 3, new int[] {81, 17},
        16, new int[] {135, 17}, 20, new int[] {63, 53}, 23, new int[] {21, 17}, 24, new int[] {99, 53});
    private static final int WATER = 20;
    private static final int CONTAINER = 23;
    private static final int EMPTIES = 24;
    private static final int PROGRESS = 13;
    private static final int RESULT = 16;
    private static final int FLAME_X = 64;
    private static final int FLAME_Y = 36;
    private static final int ARROW_X = 102;
    private static final int ARROW_Y = 17;
    // made per screen: the class loads at mod start, before items exist
    private final ItemStack hintBucket = new ItemStack(Items.WATER_BUCKET);
    private final ItemStack hintBottle = PotionContents.createItemStack(Items.POTION, Potions.WATER);
    private final ItemStack hintBowl = new ItemStack(Items.BOWL);
    private final ItemStack hintEmpty = new ItemStack(Items.BUCKET);
    private final ItemStack hintEmptyBottle = new ItemStack(Items.GLASS_BOTTLE);

    public PotScreen(ChestMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title, 176, 166);
        this.inventoryLabelY = 166 - 94;
        for (Slot slot : menu.slots) {
            SlotPosAccessor s = (SlotPosAccessor) slot;
            if (slot.index < 27) {
                int[] p = POS.get(slot.index);
                s.pyundlekit$setX(p == null ? -10000 : p[0]);
                s.pyundlekit$setY(p == null ? -10000 : p[1]);
            } else {
                int i = slot.index - 27;
                s.pyundlekit$setX(8 + (i % 9) * 18);
                s.pyundlekit$setY(i < 27 ? 84 + (i / 9) * 18 : 142);
            }
        }
    }

    public static boolean isPot(ContainerScreen screen) {
        return screen.getMenu().getRowCount() == 3 && screen.getTitle().getString().equals(TITLE);
    }

    public static void swapIn(Minecraft client) {
        if (client.gui.screen() instanceof ContainerScreen screen && isPot(screen) && client.player != null) {
            client.gui.setScreen(new PotScreen(screen.getMenu(), client.player.getInventory(), screen.getTitle()));
        }
    }

    private void bg(GuiGraphicsExtractor g, int u, int v, int w, int h, int x, int y) {
        g.blit(RenderPipelines.GUI_TEXTURED, BG, leftPos + x, topPos + y, u, v, w, h, 256, 256);
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float partial) {
        super.extractBackground(g, mouseX, mouseY, partial);
        // the furnace panel, then its middle (slots, flame, arrow) covered with plain panel taken from its left side
        bg(g, 0, 0, 176, 166, 0, 0);
        for (int x = 7; x < 169; x += 40) {
            for (int y = 14; y < 78; y += 32) {
                bg(g, 8, 16, Math.min(40, 169 - x), Math.min(32, 78 - y), x, y);
            }
        }
        for (Map.Entry<Integer, int[]> e : POS.entrySet()) {
            int[] p = e.getValue();
            if (e.getKey() == RESULT) {
                bg(g, 111, 30, 26, 26, p[0] - 5, p[1] - 5);
            } else {
                bg(g, 55, 16, 18, 18, p[0] - 1, p[1] - 1);
            }
        }
        bg(g, 56, 36, 14, 14, FLAME_X - 1, FLAME_Y - 1);
        bg(g, 79, 34, 24, 17, ARROW_X, ARROW_Y);
        // water slot -> empties slot: a small plain arrow
        g.blit(RenderPipelines.GUI_TEXTURED, BG, leftPos + 83, topPos + 57, 79, 34, 12, 9, 24, 17, 256, 256);
        // faint hints in empty slots (water bucket and water bottle take turns, like the smithing table)
        boolean first = (System.currentTimeMillis() / 1500) % 2 == 0;
        hint(g, WATER, first ? hintBucket : hintBottle);
        hint(g, CONTAINER, hintBowl);
        hint(g, EMPTIES, first ? hintEmpty : hintEmptyBottle);
        g.nextStratum();
        for (int slot : new int[] {WATER, CONTAINER, EMPTIES}) {
            if (menu.getSlot(slot).getItem().isEmpty()) {
                int[] p = POS.get(slot);
                g.fill(leftPos + p[0], topPos + p[1], leftPos + p[0] + 16, topPos + p[1] + 16, 0xB08B8B8B);
            }
        }

        float progress = 0;
        float water = 0;
        float waterMax = 12;
        boolean hot = false;
        CustomModelData data = menu.getSlot(PROGRESS).getItem().get(DataComponents.CUSTOM_MODEL_DATA);
        if (data != null && data.floats().size() >= 3) {
            progress = data.floats().get(0);
            water = data.floats().get(1);
            waterMax = Math.max(1, data.floats().get(2));
            hot = !data.flags().isEmpty() && data.flags().get(0);
        }
        if (hot) {
            g.blitSprite(RenderPipelines.GUI_TEXTURED, LIT, 14, 14, 0, 0, leftPos + FLAME_X - 1, topPos + FLAME_Y - 1, 14, 14);
        }
        int w = (int) Math.ceil(progress * 24);
        if (w > 0) {
            g.blitSprite(RenderPipelines.GUI_TEXTURED, BURN, 24, 16, 0, 0, leftPos + ARROW_X, topPos + ARROW_Y, w, 16);
        }
        // water bar: a sunken 4x16 well left of the water slot
        int bx = leftPos + 55;
        int by = topPos + 53;
        g.fill(bx - 1, by - 1, bx + 5, by + 17, 0xFF373737);
        g.fill(bx, by, bx + 5, by + 17, 0xFFFFFFFF);
        g.fill(bx, by, bx + 4, by + 16, 0xFF8B8B8B);
        int h = Math.round(16 * Math.min(1, water / waterMax));
        if (h > 0) {
            g.fill(bx, by + 16 - h, bx + 4, by + 16, 0xFF3F76E4);
            g.fill(bx, by + 16 - h, bx + 1, by + 16, 0xFF6B9CFF);
        }
    }

    private void hint(GuiGraphicsExtractor g, int slot, ItemStack icon) {
        if (menu.getSlot(slot).getItem().isEmpty()) {
            int[] p = POS.get(slot);
            g.fakeItem(icon, leftPos + p[0], topPos + p[1]);
        }
    }

    @Override
    protected void extractTooltip(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        super.extractTooltip(g, mouseX, mouseY);
        if (hoveredSlot == null && menu.getCarried().isEmpty()) {
            int rx = mouseX - leftPos;
            int ry = mouseY - topPos;
            ItemStack info = null;
            if (rx >= 54 && rx < 60 && ry >= 52 && ry < 70) {
                info = menu.getSlot(19).getItem();
            } else if (rx >= ARROW_X && rx < ARROW_X + 24 && ry >= ARROW_Y && ry < ARROW_Y + 16) {
                info = menu.getSlot(PROGRESS).getItem();
            } else if (rx >= FLAME_X - 1 && rx < FLAME_X + 13 && ry >= FLAME_Y - 1 && ry < FLAME_Y + 13) {
                info = menu.getSlot(11).getItem();
            }
            if (info != null && !info.isEmpty()) {
                g.setTooltipForNextFrame(font, info, mouseX, mouseY);
            }
        }
    }
}
