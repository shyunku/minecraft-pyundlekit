package dev.shyunku.pyundlekit.client;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.blaze3d.platform.InputConstants;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.DispenserScreen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.DispenserMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;

/**
 * Posting or changing a market offer (#62). The server opens a real 3×3 container for what the player
 * gives, and this screen draws that menu in the look of the trade window, so the 3×3 and the inventory
 * take every vanilla click, drag and key exactly as a chest does. The wanted items and the item list on
 * the right live on the client only; "올리기" sends them.
 *
 * <p>Potions, tipped arrows and enchanted books have an entry for each kind, and gear that wears a button beside
 * the count for the durability to take (#75).
 *
 * <p>When changing an offer, the stacks it already holds come as copies with an index on them. Clicking
 * one marks it to be taken back, which happens once "수정하기" is pressed.
 */
public final class MarketPostScreen extends AbstractContainerScreen<DispenserMenu> {
    private static final String TITLE_NEW = "제안 올리기";
    private static final String TITLE_EDIT = "제안 수정하기";
    private static final Identifier HIGHLIGHT_BACK = Identifier.withDefaultNamespace("container/slot_highlight_back");
    private static final Identifier HIGHLIGHT_FRONT = Identifier.withDefaultNamespace("container/slot_highlight_front");

    private static final int GAP = 4;
    private static final int ROWS = 10;
    private static final int KINDS = 9;
    /** 64 + 1 is 1 and 1 - 1 is 64. */
    private static final int MAX_COUNT = 64;
    // places in the main panel
    private static final int GIVE_X = 7;
    private static final int WANT_X = 115;
    private static final int GRID_Y = 35;
    private static final int COUNT_Y = 92;
    private static final int BUTTON_Y = 107;
    private static final int WEAR_X = 58;
    private static final int WEAR_W = 53;
    // places in the list panel
    private static final int LIST_Y = 34;
    private static final int SEARCH_Y = 18;

    private static final int FIELD = 0xFFE8E8E8;
    private static final int FIELD_TEXT = 0xFF202020;
    private static final int HINT = 0xFF808080;

    /** Nobody can have these in survival, so nobody could take the offer. */
    private static final Set<String> UNOBTAINABLE = Set.of(
        "command_block", "chain_command_block", "repeating_command_block", "command_block_minecart", "jigsaw", "structure_block",
        "structure_void", "barrier", "debug_stick", "test_instance_block", "test_block", "light", "suspicious_sand", "suspicious_gravel",
        "chorus_plant", "bedrock", "budding_amethyst", "spawner", "reinforced_deepslate", "end_portal_frame", "player_head",
        "knowledge_book", "frogspawn", "trial_spawner", "vault", "petrified_oak_slab");

    /** The least durability to take, in percent, in the order the button goes through them. */
    private static final List<Integer> WEAR = List.of(100, 75, 50, 0);

    /** kind: see ItemKinds, or empty. lines: effects or enchantments. words: what the search finds besides the name. */
    private record Entry(String id, String kind, String name, ItemStack stack, boolean wears, List<Component> lines, String words) {
        private static Entry of(String id, String name, boolean wears) {
            return new Entry(id, "", name, ItemIds.stack(id), wears, List.of(), id.substring(id.indexOf(':') + 1));
        }

        private static Entry of(String id, String kind) {
            ItemStack stack = ItemIds.stack(id, kind);
            return new Entry(id, kind, stack.getHoverName().getString(), stack, false, ItemKinds.lines(stack),
                id.substring(id.indexOf(':') + 1) + " " + kind + " " + ItemKinds.words(stack));
        }

        private boolean is(String id, String kind) {
            return this.id.equals(id) && this.kind.equals(kind);
        }

        /** A potion, arrow or book of an offer from before 0.14 that does not name its kind. */
        private boolean unclear() {
            return kind.isEmpty() && ItemKinds.kinded(id);
        }
    }

    private static final class Want {
        private final Entry entry;
        /** 0 only while the number is being typed. */
        private int count;
        private int wear;
        /** With the bar of the least durability. */
        private ItemStack drawn;

        private Want(Entry entry, int count, int wear) {
            this.entry = entry;
            this.count = count;
            wear(wear);
        }

        private void wear(int wear) {
            this.wear = wear;
            this.drawn = entry.stack().copy();
            ItemKinds.drawWorn(drawn, wear);
        }
    }

    /** The server's message for the window that opens next. */
    private static JsonObject setup;

    private final Font ui = MenuFont.menu();
    private final Font searchFont = MenuFont.search();
    private final boolean editing;
    private final List<Entry> entries;
    private List<Entry> shown;
    private final List<Want> wants = new ArrayList<>();
    /** Which of the offer's stacks to take back. */
    private final Set<Integer> out = new TreeSet<>();
    private EditBox search;
    private int columns = 9;
    private int scroll;
    private int selected;
    /** Keys go to the number field. */
    private boolean counting;
    /** The next digit replaces the number. */
    private boolean replace;
    /** A press on something of this screen's own; vanilla does not get its drag and release. */
    private boolean ownPress;
    private int ownButton;
    private boolean draggingBar;

    static void handle(JsonObject message) {
        setup = message;
    }

    /** Swap the plain 3×3 view for this screen, keeping the same open menu. */
    public static void swapIn(Minecraft client) {
        if (setup == null || client.player == null || client.level == null || !(client.gui.screen() instanceof DispenserScreen screen)) {
            return;
        }
        String title = screen.getTitle().getString();
        if (title.equals(TITLE_NEW) || title.equals(TITLE_EDIT)) {
            JsonObject message = setup;
            setup = null;
            client.gui.setScreen(new MarketPostScreen(screen.getMenu(), client.player.getInventory(), screen.getTitle(), message));
        }
    }

    private MarketPostScreen(DispenserMenu menu, Inventory inventory, Component title, JsonObject message) {
        super(menu, inventory, title, 176, 222);
        this.inventoryLabelY = 222 - 94;
        this.editing = title.getString().equals(TITLE_EDIT);
        this.entries = entries(Minecraft.getInstance(), message.getAsJsonArray("items"));
        this.shown = entries;
        for (Slot slot : menu.slots) {
            var place = (dev.shyunku.pyundlekit.client.mixin.SlotPosAccessor) slot;
            if (slot.index < 9) {
                place.pyundlekit$setX(GIVE_X + 1 + slot.index % 3 * 18);
                place.pyundlekit$setY(GRID_Y + 1 + slot.index / 3 * 18);
            } else {
                int i = slot.index - 9;
                place.pyundlekit$setX(8 + i % 9 * 18);
                place.pyundlekit$setY(i < 27 ? 140 + i / 9 * 18 : 198);
            }
        }
        for (JsonElement element : message.getAsJsonArray("want")) {
            JsonObject want = element.getAsJsonObject();
            String id = want.get("id").getAsString();
            String kind = want.has("kind") ? want.get("kind").getAsString() : "";
            Entry entry = entries.stream().filter(e -> e.is(id, kind)).findFirst().orElseGet(() -> !kind.isEmpty() ? Entry.of(id, kind)
                : Entry.of(id, want.has("name") ? want.get("name").getAsString() : ItemIds.stack(id).getHoverName().getString(), want.has("dur")));
            wants.add(new Want(entry, want.get("n").getAsInt(), want.has("dur") ? want.get("dur").getAsInt() : 100));
        }
    }

    // ---------------------------------------------------------------- the item list

    /** Every obtainable item in the order of the creative tabs, ours after the vanilla item they belong to. */
    private static List<Entry> entries(Minecraft client, JsonArray ours) {
        Map<String, List<Entry>> after = new HashMap<>();
        for (JsonElement element : ours) {
            JsonObject item = element.getAsJsonObject();
            String id = "pyundlekit:" + item.get("id").getAsString();
            after.computeIfAbsent(item.get("a").getAsString(), key -> new ArrayList<>())
                .add(Entry.of(id, item.get("n").getAsString(), item.has("wears")));
        }
        var level = client.level;
        if (CreativeModeTabs.tryRebuildTabContents(level.enabledFeatures(), false, level.registryAccess()) && client.getConnection() != null) {
            // the creative screen only refreshes its search when it rebuilds the tabs itself
            List<ItemStack> all = List.copyOf(CreativeModeTabs.searchTab().getDisplayItems());
            client.getConnection().searchTrees().updateCreativeTooltips(level.registryAccess(), all);
            client.getConnection().searchTrees().updateCreativeTags(all);
        }
        Set<Item> items = new LinkedHashSet<>();
        for (CreativeModeTab tab : CreativeModeTabs.allTabs()) {
            if (tab.getType() == CreativeModeTab.Type.CATEGORY) {
                tab.getDisplayItems().forEach(stack -> items.add(stack.getItem()));
            }
        }
        List<Entry> entries = new ArrayList<>();
        for (Item item : items) {
            Identifier id = BuiltInRegistries.ITEM.getKey(item);
            if (!id.getNamespace().equals("minecraft")) {
                continue;
            }
            if (ItemKinds.kinded(id.toString())) {
                ItemKinds.all(id.toString()).forEach(kind -> entries.add(Entry.of(id.toString(), kind)));
            } else if (obtainable(id.getPath())) {
                ItemStack stack = ItemIds.stack(id.toString());
                entries.add(Entry.of(id.toString(), stack.getHoverName().getString(), stack.isDamageableItem()));
            }
            List<Entry> own = after.remove(id.getPath());
            if (own != null) {
                entries.addAll(own);
            }
        }
        after.values().forEach(entries::addAll);
        return entries;
    }

    private static boolean obtainable(String id) {
        return !UNOBTAINABLE.contains(id) && !id.endsWith("_spawn_egg") && !id.startsWith("infested_");
    }

    /** Vanilla swords end in 검, ours in 칼; a search for either finds both. */
    private static String otherSword(String name) {
        return name.endsWith("검") ? name.substring(0, name.length() - 1) + "칼" : name.endsWith("칼") ? name.substring(0, name.length() - 1) + "검" : name;
    }

    private void filter(String typed) {
        String query = ComposingBox.query(typed);
        shown = query.isEmpty() ? entries : entries.stream().filter(entry -> entry.name().toLowerCase(Locale.ROOT).contains(query)
            || otherSword(entry.name()).contains(query) || entry.words().contains(query)).toList();
        scroll = 0;
    }

    private int maxScroll() {
        return Math.max(0, (shown.size() + columns - 1) / columns - ROWS);
    }

    // ---------------------------------------------------------------- layout

    private int listX() {
        return leftPos + imageWidth + GAP;
    }

    private int listWidth() {
        return columns * 18 + 26;
    }

    @Override
    protected void init() {
        super.init();
        // fewer columns when the window is too narrow for nine
        columns = Math.clamp((width - imageWidth - GAP - 8 - 26) / 18, 4, 9);
        leftPos = Math.max(2, (width - imageWidth - GAP - listWidth()) / 2);
        scroll = Math.min(scroll, maxScroll());
        String typed = search == null ? "" : search.getValue();
        boolean focused = search != null && getFocused() == search;
        search = new ComposingBox(searchFont, listX() + 11, topPos + SEARCH_Y + 2, listWidth() - 13 - 8, 9, Component.literal("물건 이름 검색"));
        search.setBordered(false);
        search.setTextShadow(false);
        search.setTextColor(FIELD_TEXT);
        search.setMaxLength(40);
        search.setValue(typed);
        search.setResponder(this::filter);
        addRenderableWidget(search);
        if (focused) {
            setFocused(search);
        }
    }

    private static boolean inside(double mx, double my, int x, int y, int w, int h) {
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }

    private boolean inList(double mx, double my) {
        return inside(mx, my, listX() - 1, topPos - 1, listWidth() + 2, imageHeight + 2);
    }

    /** The cell of a 3×3 (or of the list) under the mouse, or -1. */
    private static int cell(double mx, double my, int x, int y, int columns, int rows) {
        return inside(mx, my, x, y, columns * 18, rows * 18) ? (int) (my - y) / 18 * columns + (int) (mx - x) / 18 : -1;
    }

    private int wantAt(double mx, double my) {
        return cell(mx, my, leftPos + WANT_X, topPos + GRID_Y, 3, 3);
    }

    private Entry entryAt(double mx, double my) {
        int cell = shown.isEmpty() ? -1 : cell(mx, my, listX() + 7, topPos + LIST_Y, columns, ROWS);
        int index = scroll * columns + cell;
        return cell < 0 || index >= shown.size() ? null : shown.get(index);
    }

    // ---------------------------------------------------------------- what is given and wanted

    /** The index of an offer's own stack that this slot shows, or -1 for the player's items. */
    private static int kept(ItemStack stack) {
        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        return data == null ? -1 : data.copyTag().getCompound("PublicBukkitValues").flatMap(tag -> tag.getInt("pyundlekit:market_kept")).orElse(-1);
    }

    private boolean ready() {
        if (wants.isEmpty() || wants.stream().anyMatch(want -> want.entry.unclear())) {
            return false;
        }
        for (int slot = 0; slot < 9; slot++) {
            ItemStack stack = menu.getSlot(slot).getItem();
            if (!stack.isEmpty() && !out.contains(kept(stack))) {
                return true;
            }
        }
        return false;
    }

    private Want selectedWant() {
        return selected >= 0 && selected < wants.size() ? wants.get(selected) : null;
    }

    private void select(int index, boolean typing) {
        leaveCount();
        selected = index;
        counting = typing;
        replace = true;
    }

    private void leaveCount() {
        counting = false;
        for (Want want : wants) {
            want.count = Math.max(1, want.count);
        }
    }

    private void addWant(Entry entry, int count) {
        int index = 0;
        while (index < wants.size() && !wants.get(index).entry.is(entry.id(), entry.kind())) {
            index++;
        }
        if (index == wants.size()) {
            if (index == KINDS) {
                return;
            }
            wants.add(new Want(entry, 0, 100));
        }
        Want want = wants.get(index);
        want.count = Math.max(want.count, Math.min(MAX_COUNT, want.count + count));
        setFocused(null);
        select(index, true);
    }

    private void removeWant(int index) {
        wants.remove(index);
        select(Math.min(selected, wants.size() - 1), false);
    }

    private void turn(int index, int by) {
        Want want = wants.get(index);
        // an offer from before 0.10 can want more than 64
        want.count = Math.floorMod(Math.min(want.count, MAX_COUNT) - 1 + by, MAX_COUNT) + 1;
        selected = index;
        replace = true;
    }

    private void turnWear(Want want, int by) {
        want.wear(WEAR.get(Math.floorMod(WEAR.indexOf(want.wear) + by, WEAR.size())));
    }

    private void type(int digit) {
        Want want = selectedWant();
        int count = Math.min(MAX_COUNT, (replace ? 0 : want.count * 10) + digit);
        if (count > 0) {
            want.count = count;
            replace = false;
        }
    }

    private void submit() {
        leaveCount();
        JsonArray want = new JsonArray();
        for (Want entry : wants) {
            JsonObject item = new JsonObject();
            item.addProperty("id", entry.entry.id());
            item.addProperty("n", entry.count);
            if (!entry.entry.kind().isEmpty()) {
                item.addProperty("kind", entry.entry.kind());
            }
            if (entry.entry.wears()) {
                item.addProperty("dur", entry.wear);
            }
            want.add(item);
        }
        JsonArray taken = new JsonArray();
        out.forEach(taken::add);
        JsonObject message = new JsonObject();
        message.addProperty("t", "market");
        message.addProperty("a", "submit");
        message.add("want", want);
        message.add("out", taken);
        PyundleKitClient.send(message);
    }

    /** Esc, the inventory key and 취소: the server gives the items back, and the menu it came from opens again. */
    @Override
    public void onClose() {
        super.onClose();
        PyundleKitClient.requestMenu("trade:mine");
    }

    // ---------------------------------------------------------------- drawing

    @Override
    public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float partial) {
        super.extractBackground(g, mouseX, mouseY, partial);
        TradeScreen.panel(g, leftPos, topPos, imageWidth, imageHeight);
        for (Slot slot : menu.slots) {
            TradeScreen.slotFrame(g, leftPos + slot.x - 1, topPos + slot.y - 1);
        }
        drawWants(g, mouseX, mouseY);
        TradeScreen.button(g, ui, editing ? "수정하기" : "올리기", leftPos + 7, topPos + BUTTON_Y, 54, 18, !ready(), mouseX, mouseY);
        TradeScreen.button(g, ui, "취소", leftPos + 115, topPos + BUTTON_Y, 54, 18, false, mouseX, mouseY);

        int x = listX();
        TradeScreen.panel(g, x, topPos, listWidth(), imageHeight);
        g.text(ui, "물건 목록", x + 8, topPos + 6, TradeScreen.LABEL, false);
        TradeScreen.inset(g, x + 7, topPos + SEARCH_Y, listWidth() - 13, 12, FIELD);
        if (getFocused() == search) {
            g.outline(x + 7, topPos + SEARCH_Y, listWidth() - 13, 12, 0xFFFFFFFF);
        } else if (search.getValue().isEmpty()) {
            // the box would draw its own hint with a shadow
            g.text(searchFont, "물건 이름 검색", x + 11, topPos + SEARCH_Y + 2, HINT, false);
        }
        drawList(g, x + 7, topPos + LIST_Y, mouseX, mouseY);
    }

    private void drawWants(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        int x = leftPos + WANT_X;
        int y = topPos + COUNT_Y;
        int hover = wantAt(mouseX, mouseY);
        for (int i = 0; i < KINDS; i++) {
            int sx = x + i % 3 * 18;
            int sy = topPos + GRID_Y + i / 3 * 18;
            TradeScreen.slotFrame(g, sx, sy);
            Want want = i < wants.size() ? wants.get(i) : null;
            cell(g, want == null ? ItemStack.EMPTY : want.drawn, want == null ? 0 : want.count, sx, sy, i == hover);
            if (want != null && i == selected) {
                g.outline(sx, sy, 18, 18, 0xFFFFFFFF);
            }
        }
        Want want = selectedWant();
        TradeScreen.button(g, ui, "-", x, y, 11, 11, want == null, mouseX, mouseY);
        TradeScreen.button(g, ui, "+", x + 43, y, 11, 11, want == null, mouseX, mouseY);
        TradeScreen.inset(g, x + 13, y - 1, 28, 13, FIELD);
        if (want == null) {
            return;
        }
        if (want.entry.wears()) {
            // short, there is no more room beside the count
            TradeScreen.button(g, ui, "내구도 " + (want.wear == 0 ? "무관" : want.wear + (want.wear == 100 ? "%" : "%+")), leftPos + WEAR_X, y, WEAR_W, 11, false, mouseX, mouseY);
        }
        if (counting) {
            g.outline(x + 13, y - 1, 28, 13, 0xFFFFFFFF);
        }
        String text = want.count == 0 ? "" : Integer.toString(want.count);
        int w = ui.width(text);
        int tx = x + 27 - w / 2;
        if (counting && replace) {
            g.fill(tx - 1, y + 1, tx + w + 1, y + 10, 0xFF9DB8F2);
        }
        g.text(ui, text, tx, y + 1, FIELD_TEXT, false);
        if (counting && !replace && System.currentTimeMillis() % 1000 < 500) {
            g.fill(tx + w, y + 2, tx + w + 1, y + 9, FIELD_TEXT);
        }
    }

    private void cell(GuiGraphicsExtractor g, ItemStack stack, int count, int x, int y, boolean hover) {
        if (hover) {
            g.blitSprite(RenderPipelines.GUI_TEXTURED, HIGHLIGHT_BACK, x - 3, y - 3, 24, 24);
        }
        if (!stack.isEmpty()) {
            g.fakeItem(stack, x + 1, y + 1);
            g.itemDecorations(font, stack, x + 1, y + 1, count > 1 ? Integer.toString(count) : null);
        }
        if (hover) {
            g.blitSprite(RenderPipelines.GUI_TEXTURED, HIGHLIGHT_FRONT, x - 3, y - 3, 24, 24);
        }
    }

    private void drawList(GuiGraphicsExtractor g, int x, int y, int mouseX, int mouseY) {
        int h = ROWS * 18;
        if (shown.isEmpty()) {
            String none = "찾는 물건이 없습니다";
            g.text(ui, none, x + (listWidth() - 13 - ui.width(none)) / 2, y + h / 2 - 4, TradeScreen.WAIT, false);
            return;
        }
        int hover = cell(mouseX, mouseY, x, y, columns, ROWS);
        for (int i = 0; i < ROWS * columns; i++) {
            int sx = x + i % columns * 18;
            int sy = y + i / columns * 18;
            TradeScreen.slotFrame(g, sx, sy);
            int index = scroll * columns + i;
            cell(g, index < shown.size() ? shown.get(index).stack() : ItemStack.EMPTY, 1, sx, sy, i == hover);
        }
        int bx = barX();
        TradeScreen.inset(g, bx, y, 9, h, 0xFF8B8B8B);
        int by = y + 1 + (maxScroll() == 0 ? 0 : Math.round((h - 17) * scroll / (float) maxScroll()));
        g.fill(bx + 1, by, bx + 8, by + 15, TradeScreen.PANEL);
        g.fill(bx + 1, by, bx + 8, by + 1, 0xFFFFFFFF);
        g.fill(bx + 7, by, bx + 8, by + 15, 0xFF555555);
        g.fill(bx + 1, by + 14, bx + 8, by + 15, 0xFF555555);
    }

    private int barX() {
        return listX() + 7 + columns * 18 + 4;
    }

    @Override
    protected void extractLabels(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        g.text(ui, title, titleLabelX, titleLabelY, TradeScreen.LABEL, false);
        g.text(ui, "내놓는 물건", 8, 24, TradeScreen.LABEL, false);
        g.text(ui, "원하는 물건", imageWidth - 8 - ui.width("원하는 물건"), 24, TradeScreen.LABEL, false);
        g.text(ui, "인벤토리", inventoryLabelX, inventoryLabelY, TradeScreen.LABEL, false);
        g.pose().pushMatrix();
        g.pose().translate(88, 54);
        g.pose().scale(1.5F, 1.5F);
        g.text(ui, "⇄", -ui.width("⇄") / 2, 0, TradeScreen.LABEL, false);
        g.pose().popMatrix();
    }

    @Override
    protected void extractSlots(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        super.extractSlots(g, mouseX, mouseY);
        if (out.isEmpty()) {
            return;
        }
        g.nextStratum();
        for (int i = 0; i < 9; i++) {
            Slot slot = menu.getSlot(i);
            if (out.contains(kept(slot.getItem()))) {
                g.fill(slot.x, slot.y, slot.x + 16, slot.y + 16, 0xB08B8B8B);
                g.text(ui, "✕", slot.x + 8 - ui.width("✕") / 2, slot.y + 4, 0xFFDD3333, false);
            }
        }
    }

    @Override
    protected void extractTooltip(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        super.extractTooltip(g, mouseX, mouseY);
        if (hoveredSlot != null || !menu.getCarried().isEmpty()) {
            return;
        }
        int want = wantAt(mouseX, mouseY);
        Entry entry = entryAt(mouseX, mouseY);
        if (want >= 0 && want < wants.size()) {
            Want at = wants.get(want);
            List<Component> lines = lines(at.entry);
            if (at.entry.wears()) {
                lines.add(gray(ItemKinds.limit(at.wear)));
            }
            if (at.entry.unclear()) {
                lines.add(Component.literal("종류를 알 수 없음. 빼고 목록에서 다시 고르세요").withStyle(net.minecraft.ChatFormatting.RED));
            }
            lines.add(gray("누르면 개수, 우클릭하면 뺌"));
            tooltip(g, mouseX, mouseY, lines.toArray(Component[]::new));
        } else if (entry != null) {
            tooltip(g, mouseX, mouseY, lines(entry).toArray(Component[]::new));
        } else if (onWear(mouseX, mouseY)) {
            int least = selectedWant().wear;
            tooltip(g, mouseX, mouseY, Component.literal(least == 100 ? "새것만 받음" : least > 0 ? "내구도가 " + least + "% 이상이면 받음" : "내구도와 상관없이 받음"),
                gray("누르면 다음 단계, 우클릭하면 이전 단계"));
        } else if (inside(mouseX, mouseY, leftPos + 7, topPos + BUTTON_Y, 54, 18) && ready()) {
            tooltip(g, mouseX, mouseY, Component.literal("물건은 서버가 맡아 둡니다"), gray("제안을 지우면 돌려받습니다"));
        }
    }

    private static List<Component> lines(Entry entry) {
        List<Component> lines = new ArrayList<>();
        lines.add(Component.literal(entry.name()));
        lines.addAll(entry.lines());
        return lines;
    }

    /** On the durability button, which is there only for a selected item that wears. */
    private boolean onWear(double mx, double my) {
        Want want = selectedWant();
        return want != null && want.entry.wears() && inside(mx, my, leftPos + WEAR_X, topPos + COUNT_Y, WEAR_W, 11);
    }

    private void tooltip(GuiGraphicsExtractor g, int mouseX, int mouseY, Component... lines) {
        g.setComponentTooltipForNextFrame(ui, List.of(lines), mouseX, mouseY);
    }

    private static Component gray(String text) {
        return Component.literal(text).withStyle(net.minecraft.ChatFormatting.GRAY);
    }

    @Override
    protected List<Component> getTooltipFromContainerItem(ItemStack stack) {
        List<Component> lines = super.getTooltipFromContainerItem(stack);
        int kept = kept(stack);
        if (kept < 0) {
            return lines;
        }
        lines = new ArrayList<>(lines);
        lines.add(gray(out.contains(kept) ? "누르면 그대로 둠" : "올려 둔 물건. 누르면 뺌"));
        lines.add(gray("수정하기를 눌러야 돌아옴"));
        return lines;
    }

    // ---------------------------------------------------------------- mouse

    @Override
    protected void slotClicked(Slot slot, int slotId, int button, ContainerInput input) {
        int kept = slot == null ? -1 : kept(slot.getItem());
        if (kept < 0) {
            super.slotClicked(slot, slotId, button, input);
        } else if ((input == ContainerInput.PICKUP || input == ContainerInput.QUICK_MOVE) && menu.getCarried().isEmpty() && !out.remove(kept)) {
            out.add(kept);
        }
    }

    @Override
    protected boolean hasClickedOutside(double mx, double my, int left, int top) {
        return super.hasClickedOutside(mx, my, left, top) && !inList(mx, my);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        // while items are being spread, a second button belongs to vanilla, which cancels the spreading
        if (!isQuickCrafting && press(event, doubleClick)) {
            ownPress = true;
            ownButton = event.button();
            return true;
        }
        ownPress = false;
        leaveCount();
        setFocused(null);
        return super.mouseClicked(event, doubleClick);
    }

    /** A press on anything that is not a slot of the menu; false if there is nothing of ours. */
    private boolean press(MouseButtonEvent event, boolean doubleClick) {
        double mx = event.x();
        double my = event.y();
        boolean left = event.button() == InputConstants.MOUSE_BUTTON_LEFT;
        boolean free = menu.getCarried().isEmpty();
        int want = wantAt(mx, my);
        if (want >= 0) {
            setFocused(null);
            if (free && want < wants.size()) {
                if (left) {
                    select(want, true);
                } else if (event.button() == InputConstants.MOUSE_BUTTON_RIGHT) {
                    removeWant(want);
                }
            }
            return true;
        }
        if (onWear(mx, my) && (left || event.button() == InputConstants.MOUSE_BUTTON_RIGHT)) {
            leaveCount();
            setFocused(null);
            turnWear(selectedWant(), left ? 1 : -1);
            return true;
        }
        int x = leftPos + WANT_X;
        int y = topPos + COUNT_Y;
        if (selectedWant() != null && left) {
            if (inside(mx, my, x, y, 11, 11) || inside(mx, my, x + 43, y, 11, 11)) {
                turn(selected, mx < x + 11 ? -1 : 1);
                return true;
            }
            if (inside(mx, my, x + 13, y - 1, 28, 13)) {
                setFocused(null);
                select(selected, true);
                return true;
            }
        }
        if (left && inside(mx, my, leftPos + 7, topPos + BUTTON_Y, 54, 18)) {
            if (ready()) {
                submit();
            }
            return true;
        }
        if (left && inside(mx, my, leftPos + 115, topPos + BUTTON_Y, 54, 18)) {
            onClose();
            return true;
        }
        if (!inList(mx, my)) {
            return false;
        }
        if (inside(mx, my, listX() + 7, topPos + SEARCH_Y, listWidth() - 13, 12)) {
            leaveCount();
            setFocused(search);
            search.mouseClicked(event, doubleClick);
            return true;
        }
        setFocused(null);
        Entry entry = entryAt(mx, my);
        if (entry != null) {
            if (free && left) {
                addWant(entry, event.hasShiftDown() ? MAX_COUNT : 1);
            }
            return true;
        }
        leaveCount();
        if (left && !shown.isEmpty() && inside(mx, my, barX(), topPos + LIST_Y, 9, ROWS * 18)) {
            draggingBar = true;
            dragBar(my);
        }
        return true;
    }

    private void dragBar(double my) {
        double part = (my - topPos - LIST_Y - 8) / (ROWS * 18 - 16);
        scroll = (int) Math.round(Math.clamp(part, 0, 1) * maxScroll());
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
        if (!ownPress) {
            return super.mouseDragged(event, dx, dy);
        }
        if (draggingBar) {
            dragBar(event.y());
        } else if (getFocused() == search) {
            search.mouseDragged(event, dx, dy);
        }
        return true;
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        if (ownPress && event.button() == ownButton) {
            ownPress = false;
            draggingBar = false;
            return true;
        }
        return super.mouseReleased(event);
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double scrollX, double scrollY) {
        int want = wantAt(mx, my);
        if (want >= 0 && want < wants.size()) {
            turn(want, scrollY > 0 ? 1 : -1);
            return true;
        }
        if (super.mouseScrolled(mx, my, scrollX, scrollY)) {
            return true;
        }
        scroll = Math.clamp(scroll - (int) Math.signum(scrollY), 0, maxScroll());
        return true;
    }

    // ---------------------------------------------------------------- keys

    /** The digit of a number key, or -1. Both rows go 1 to 9 and then 0. */
    private static int digit(KeyEvent event) {
        int key = event.key();
        return key >= InputConstants.KEY_1 && key <= InputConstants.KEY_0 ? (key - InputConstants.KEY_1 + 1) % 10
            : key >= InputConstants.KEY_NUMPAD1 && key <= InputConstants.KEY_NUMPAD0 ? (key - InputConstants.KEY_NUMPAD1 + 1) % 10 : -1;
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (getFocused() == search && !event.isEscape()) {
            // letters and digits type here instead of closing the window or moving items
            if (event.isConfirmation()) {
                setFocused(null);
            } else {
                search.keyPressed(event);
            }
            return true;
        }
        Want want = counting ? selectedWant() : null;
        if (want != null) {
            int digit = digit(event);
            if (digit >= 0) {
                // the key itself: typed text only comes while a text box has the focus
                type(digit);
                return true;
            }
            if (event.key() == InputConstants.KEY_BACKSPACE) {
                want.count = replace ? 0 : want.count / 10;
                replace = false;
                return true;
            }
            if (event.isUp() || event.isDown()) {
                turn(selected, event.isUp() ? 1 : -1);
                return true;
            }
            if (event.isConfirmation()) {
                leaveCount();
                return true;
            }
        }
        return super.keyPressed(event);
    }

    @Override
    public boolean charTyped(CharacterEvent event) {
        return counting && selectedWant() != null || super.charTyped(event);
    }

    // ---------------------------------------------------------------- tests

    /** Tests: the list as "id name" or "id/kind name", in order, as the search leaves it. */
    public List<String> testList() {
        return shown.stream().map(entry -> testId(entry) + " " + entry.name()).toList();
    }

    /** Tests: the wanted items as "id count" or "id/kind count", with the durability when it is below 100. */
    public List<String> testWants() {
        return wants.stream().map(want -> testId(want.entry) + " " + want.count + (want.wear < 100 ? " " + want.wear + "%" : "")).toList();
    }

    private static String testId(Entry entry) {
        return entry.id() + (entry.kind().isEmpty() ? "" : "/" + entry.kind());
    }

    /** Tests: scrolls the list to a row, as far as it goes; returns the first row shown. */
    public int testScrollTo(int row) {
        scroll = Math.clamp(row, 0, maxScroll());
        return scroll;
    }

    /** Tests: where something is, in GUI units: list, want, search, count, minus, plus, wear, post, cancel, bar or slot, with its index. */
    public int[] testPlace(String what, int index) {
        return switch (what) {
            case "list" -> new int[] {listX() + 16 + index % columns * 18, topPos + LIST_Y + 9 + index / columns * 18};
            case "want" -> new int[] {leftPos + WANT_X + 9 + index % 3 * 18, topPos + GRID_Y + 9 + index / 3 * 18};
            case "search" -> new int[] {listX() + 40, topPos + SEARCH_Y + 6};
            case "minus" -> new int[] {leftPos + WANT_X + 5, topPos + COUNT_Y + 5};
            case "plus" -> new int[] {leftPos + WANT_X + 48, topPos + COUNT_Y + 5};
            case "wear" -> new int[] {leftPos + WEAR_X + 26, topPos + COUNT_Y + 5};
            case "count" -> new int[] {leftPos + WANT_X + 27, topPos + COUNT_Y + 5};
            case "post" -> new int[] {leftPos + 34, topPos + BUTTON_Y + 9};
            case "cancel" -> new int[] {leftPos + 142, topPos + BUTTON_Y + 9};
            case "bar" -> new int[] {barX() + 4, topPos + LIST_Y + index};
            default -> new int[] {leftPos + menu.getSlot(index).x + 8, topPos + menu.getSlot(index).y + 8};
        };
    }
}
