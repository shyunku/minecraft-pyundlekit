package dev.shyunku.pyundlekit.client;

import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.PlayerFaceExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.util.FormattedCharSequence;

/**
 * The Pyundle menu: dark translucent panel with tabs on the left
 * (layout confirmed in docs/designs/pc-0.2.0-client-menu-mock.html).
 */
public final class PyundleMenuScreen extends Screen {
    private static final int PANEL_RGB = 0x101216;
    private static final int BORDER = 0x26FFFFFF;
    private static final int CARD_BG = 0x14FFFFFF;
    private static final int CARD_BORDER = 0x14FFFFFF;
    private static final int TAB_ON = 0x2EFFFFFF;
    private static final int TAB_HOVER = 0x14FFFFFF;
    private static final int TEXT = 0xFFE9ECEF;
    private static final int MUTED = 0xFF9AA3AB;
    private static final int DIM = 0xFF5F676F;
    private static final int ACCENT = 0xFF6CC4FF;
    private static final int GOLD = 0xFFFFCF4D;
    private static final int GREEN = 0xFF7EE08F;
    private static final int BAR_BG = 0x26FFFFFF;
    private static final int HEADER_H = 18;
    private static final int MARGIN = 6;
    private static final int ICON = 12;

    /** Tab icons are vanilla items drawn at 12px (docs/designs/pc-0.2.0-menu-tab-icons-mock.html). */
    private record Tab(String id, String label, ItemStack icon) {
    }

    private static final List<Tab> TABS = List.of(
        new Tab("home", "홈", new ItemStack(Items.CAMPFIRE)),
        new Tab("achievements", "업적", new ItemStack(Items.KNOWLEDGE_BOOK)),
        new Tab("stats", "통계", new ItemStack(Items.BOOK)),
        new Tab("online", "현재 접속자", new ItemStack(Items.PLAYER_HEAD)),
        new Tab("coords", "좌표 공유", new ItemStack(Items.COMPASS)),
        // server intro, rules and update notes share one page
        new Tab("intro", "서버 소개", new ItemStack(Items.WRITABLE_BOOK)),
        new Tab("admin", "관리자", new ItemStack(Items.COMMAND_BLOCK)),
        // shown only when Simple Voice Chat is installed (docs/designs/pc-0.2.0-voice-settings-mock.html)
        new Tab("voice", "음성", new ItemStack(Items.NOTE_BLOCK)),
        new Tab("settings", "설정", new ItemStack(Items.COMPARATOR))
    );

    /** Settings-tab widgets scroll with the content: widget -> y at scroll 0. */
    private final java.util.Map<net.minecraft.client.gui.components.AbstractWidget, Integer> scrollingWidgets = new java.util.LinkedHashMap<>();
    private final List<Object[]> settingsLabels = new ArrayList<>();
    private int settingsBottom;
    private String voiceStatus;
    // TEMPORARY icon picker for the voice tab: the owner compares candidates in game.
    // Remove it (and keep the chosen icon in TABS) once the icon is decided (task #25).
    private static final List<ItemStack> VOICE_ICON_CANDIDATES = List.of(
        new ItemStack(Items.NOTE_BLOCK), new ItemStack(Items.GOAT_HORN), new ItemStack(Items.BELL),
        new ItemStack(Items.JUKEBOX), new ItemStack(Items.SCULK_SENSOR), new ItemStack(Items.ECHO_SHARD),
        new ItemStack(Items.AMETHYST_SHARD), new ItemStack(Items.MUSIC_DISC_CAT));
    private static int voiceIconIndex;
    private int voiceIconPickerY = -1;
    private int voiceStatusY;

    private MenuData data;
    private String tab = "home";
    // Test switch pyundlekit.test.achievementFilter: 0 all, 1 unlocked, 2 locked.
    private int achievementFilter = Integer.getInteger("pyundlekit.test.achievementFilter", 0);
    // Ranking sub-page inside the achievements tab (test switch: pyundlekit.test.rankingPage).
    private boolean rankingPage = Boolean.getBoolean("pyundlekit.test.rankingPage");
    private static final String RANKING_BUTTON = "랭킹 ▸";
    private static final String BACK_BUTTON = "◂ 업적";
    private double scroll;
    private int contentHeight;
    private EditBox noticeBox;
    private String noticeDraft = "";

    // layout, recomputed in init() from the current scaled GUI size
    private int tabW = 78;
    private int tabH = 14;
    private double tabScroll;
    private int initWidth = -1;
    private int initHeight = -1;
    private int px;
    private int py;
    private int pw;
    private int ph;

    public PyundleMenuScreen(MenuData data, String tab) {
        super(Component.literal("편들 메뉴"));
        this.data = data;
        tab = mergedTab(tab);
        if (tab != null && isTabVisible(tab)) {
            this.tab = tab;
        }
    }

    /** For tests: anything drawn or placed outside the screen or the panel. */
    public List<String> layoutProblems() {
        List<String> problems = new ArrayList<>();
        if (px < 0 || py < 0 || px + pw > width || py + ph > height) {
            problems.add("panel " + px + "," + py + " " + pw + "x" + ph + " outside " + width + "x" + height);
        }
        for (var child : children()) {
            if (child instanceof net.minecraft.client.gui.components.AbstractWidget widget
                && (widget.getX() < px || widget.getY() < py
                    || widget.getX() + widget.getWidth() > px + pw || widget.getY() + widget.getHeight() > py + ph)) {
                problems.add("widget '" + widget.getMessage().getString() + "' outside panel");
            }
        }
        return problems;
    }

    public void update(MenuData data, String tab) {
        this.data = data;
        tab = mergedTab(tab);
        if (tab != null && isTabVisible(tab)) {
            switchTab(tab);
        } else {
            rebuildWidgets();
        }
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    protected void init() {
        // Always fit inside the scaled screen, whatever the window size, GUI scale or menu size setting.
        int[] max = switch (ClientSettings.get().menuSize) {
            case "small" -> new int[] {380, 220};
            case "large" -> new int[] {600, 340};
            default -> new int[] {470, 270};
        };
        pw = Math.max(120, Math.min(width - MARGIN * 2, max[0]));
        ph = Math.max(80, Math.min(height - MARGIN * 2, max[1]));
        px = (width - pw) / 2;
        py = (height - ph) / 2;
        tabW = pw >= 380 ? 78 : 60;
        tabH = tabListHeight(14) <= ph - HEADER_H - 8 ? 14 : 12;
        initWidth = width;
        initHeight = height;
        noticeBox = null;
        scrollingWidgets.clear();
        settingsLabels.clear();

        int cx = contentX();
        int cy = contentY();
        int cw = contentWidth();
        switch (tab) {
            case "coords" -> {
                int y = cy + 46;
                addRenderableWidget(Button.builder(Component.literal("모두에게 공유"), button -> share(null))
                    .bounds(cx, y, 90, 18).build());
                int x = cx;
                y = cy + 86;
                for (MenuData.OnlinePlayer player : others()) {
                    int buttonW = Math.min(110, cw);
                    if (x + buttonW > cx + cw) {
                        x = cx;
                        y += 22;
                    }
                    addRenderableWidget(Button.builder(Component.literal(fit(player.name(), buttonW - 30) + "에게만"), button -> share(player.profile()))
                        .bounds(x, y, buttonW, 18).build());
                    x += buttonW + 4;
                }
            }
            case "admin" -> {
                if (!data.admin()) {
                    break;
                }
                noticeBox = new EditBox(font, cx, cy + 26, cw - 60, 18, Component.literal("공지"));
                noticeBox.setMaxLength(200);
                noticeBox.setHint(Component.literal("모두에게 보낼 공지"));
                noticeBox.setValue(noticeDraft);
                addRenderableWidget(noticeBox);
                addRenderableWidget(Button.builder(Component.literal("보내기"), button -> sendNotice())
                    .bounds(cx + cw - 54, cy + 26, 54, 18).build());

                int x = cx;
                int diffW = Math.min(60, (cw - 12) / 4);
                for (String difficulty : List.of("PEACEFUL", "EASY", "NORMAL", "HARD")) {
                    String label = difficultyLabel(difficulty) + (difficulty.equals(data.server().difficulty()) ? " ✔" : "");
                    addRenderableWidget(Button.builder(Component.literal(label), button -> admin("difficulty", "value", difficulty))
                        .bounds(x, cy + 72, diffW, 18).build());
                    x += diffW + 4;
                }

                x = cx;
                int y = cy + 118;
                for (MenuData.OnlinePlayer player : others()) {
                    int buttonW = Math.min(110, cw);
                    if (x + buttonW > cx + cw) {
                        x = cx;
                        y += 22;
                    }
                    addRenderableWidget(Button.builder(Component.literal(fit(player.name(), buttonW - 50) + " 내보내기"), button -> admin("kick", "target", player.profile()))
                        .bounds(x, y, buttonW, 18).build());
                    x += buttonW + 4;
                }
            }
            case "settings" -> initSettings(cx, cy, cw);
            case "voice" -> initVoice(cx, cy, cw);
            default -> {
            }
        }
    }

    private void initSettings(int cx, int cy, int cw) {
        ClientSettings settings = ClientSettings.get();
        boolean narrow = cw < 260;
        int rowH = narrow ? 34 : 22;
        int y = cy + 14;

        var key = PyundleKitClient.openMenuKey();
        settingRow(cx, y, cw, narrow, "메뉴 열기 키", List.of(Button.builder(
            key == null ? Component.literal("M") : key.getTranslatedKeyMessage(),
            button -> minecraft.setScreenAndShow(new net.minecraft.client.gui.screens.options.controls.KeyBindsScreen(this, minecraft.options)))
            .bounds(0, 0, 60, 18).build()));
        y += rowH;
        settingRow(cx, y, cw, narrow, "네더의 별 우클릭으로 메뉴 열기", List.of(toggle(settings.netherStar, value -> settings.netherStar = value, true)));
        y += rowH;

        List<net.minecraft.client.gui.components.AbstractWidget> sizes = new ArrayList<>();
        int sizeW = Math.max(24, Math.min(36, (cw - 12) / 4));
        for (String[] size : new String[][] {{"auto", "자동"}, {"small", "작게"}, {"normal", "보통"}, {"large", "크게"}}) {
            boolean current = size[0].equals(settings.menuSize);
            sizes.add(Button.builder(Component.literal(current ? "✔" + size[1] : size[1]), button -> {
                settings.menuSize = size[0];
                settings.save();
                rebuildWidgets();
            }).bounds(0, 0, sizeW, 18).build());
        }
        settingRow(cx, y, cw, narrow, "메뉴 크기", sizes);
        y += rowH;

        var slider = new net.minecraft.client.gui.components.AbstractSliderButton(0, 0, Math.min(100, cw), 18,
            Component.literal(settings.opacity + "%"), (settings.opacity - 30) / 70D) {
            @Override
            protected void updateMessage() {
                setMessage(Component.literal(ClientSettings.get().opacity + "%"));
            }

            @Override
            protected void applyValue() {
                ClientSettings.get().opacity = (int) Math.round(30 + value * 70);
                ClientSettings.get().save();
            }
        };
        settingRow(cx, y, cw, narrow, "메뉴 배경 투명도", List.of(slider));
        y += rowH;

        settingsLabels.add(new Object[] {"알림", cx, y + 4, MUTED});
        y += 14;
        settingRow(cx, y, cw, narrow, "업적 달성 알림", List.of(toggle(settings.achievementAlerts, value -> settings.achievementAlerts = value, true)));
        y += rowH;
        settingRow(cx, y, cw, narrow, "좌표 공유 받을 때 알림", List.of(toggle(settings.shareAlerts, value -> settings.shareAlerts = value, true)));
        y += rowH;
        settingRow(cx, y, cw, narrow, "접속·퇴장 알림", List.of(toggle(settings.joinQuitAlerts, value -> settings.joinQuitAlerts = value, true)));
        y += rowH;
        settingsBottom = y + 4;
    }

    private void initVoice(int cx, int cy, int cw) {
        voiceIconPickerY = -1;
        boolean narrow = cw < 260;
        int rowH = narrow ? 34 : 22;
        int y = cy + 14;

        Boolean connected = VoiceChatBridge.connected();
        voiceStatus = connected == null ? null : connected ? "연결됨" : "연결 안 됨";
        voiceStatusY = y + 5;
        if (voiceStatus != null) {
            settingsLabels.add(new Object[] {"상태", cx, y + 5, TEXT});
            y += rowH;
        }

        Boolean mic = VoiceChatBridge.micOn();
        if (mic != null) {
            settingRow(cx, y, cw, narrow, "마이크", List.of(voiceToggle(mic, VoiceChatBridge::setMicOn)));
            y += rowH;
        }
        Boolean sound = VoiceChatBridge.soundOn();
        if (sound != null) {
            settingRow(cx, y, cw, narrow, "다른 사람 목소리", List.of(voiceToggle(sound, VoiceChatBridge::setSoundOn)));
            y += rowH;
        }

        Boolean ptt = VoiceChatBridge.pushToTalk();
        if (ptt != null) {
            List<net.minecraft.client.gui.components.AbstractWidget> modes = new ArrayList<>();
            for (boolean option : new boolean[] {true, false}) {
                String label = option ? "누르고 말하기" : "말하면 자동";
                modes.add(Button.builder(Component.literal(option == ptt ? "✔" + label : label), button -> {
                    VoiceChatBridge.setPushToTalk(option);
                    rebuildWidgets();
                }).bounds(0, 0, Math.min(70, (cw - 4) / 2), 18).build());
            }
            settingRow(cx, y, cw, narrow, "말하기 방식", modes);
            y += rowH;
        }
        var pttKey = VoiceChatBridge.pushToTalkKey();
        if (pttKey != null && !Boolean.FALSE.equals(ptt)) {
            settingRow(cx, y, cw, narrow, "말하기 키", List.of(Button.builder(pttKey.getTranslatedKeyMessage(),
                button -> minecraft.setScreenAndShow(new net.minecraft.client.gui.screens.options.controls.KeyBindsScreen(this, minecraft.options)))
                .bounds(0, 0, 60, 18).build()));
            y += rowH;
        }

        Double volume = VoiceChatBridge.volume();
        if (volume != null) {
            // SVC allows 0..300%; the slider covers the same range
            var slider = new net.minecraft.client.gui.components.AbstractSliderButton(0, 0, Math.min(100, cw), 18,
                Component.literal(Math.round(volume * 100) + "%"), volume / 3D) {
                @Override
                protected void updateMessage() {
                    setMessage(Component.literal(Math.round(value * 300) + "%"));
                }

                @Override
                protected void applyValue() {
                    VoiceChatBridge.setVolume(Math.round(value * 300) / 100D);
                }
            };
            settingRow(cx, y, cw, narrow, "다른 사람 목소리 크기", List.of(slider));
            y += rowH;
        }

        settingsLabels.add(new Object[] {"나머지", cx, y + 4, MUTED});
        y += 14;
        settingRow(cx, y, cw, narrow, "장치, 마이크 테스트, 감도, 잡음 제거", List.of(Button.builder(Component.literal("상세 설정"), button -> {
            Screen screen = VoiceChatBridge.settingsScreen(this);
            if (screen != null) {
                minecraft.setScreenAndShow(screen);
            }
        }).bounds(0, 0, 60, 18).build()));
        y += rowH;
        settingRow(cx, y, cw, narrow, "사람별 볼륨, 그룹 대화방", List.of(Button.builder(Component.literal("보이스챗 화면"), button -> {
            Screen screen = VoiceChatBridge.mainScreen();
            if (screen != null) {
                minecraft.setScreenAndShow(screen);
            }
        }).bounds(0, 0, 70, 18).build()));
        y += rowH;

        settingsLabels.add(new Object[] {"탭 아이콘 고르기 (임시, 고르면 왼쪽 탭에 바로 적용)", cx, y + 4, MUTED});
        y += 14;
        voiceIconPickerY = y;
        y += 22;
        settingsBottom = y + 4;
    }

    private Button voiceToggle(boolean on, java.util.function.Predicate<Boolean> setter) {
        return Button.builder(Component.literal(on ? "켬" : "끔"), button -> {
            setter.test(!on);
            rebuildWidgets();
        }).bounds(0, 0, 40, 18).build();
    }

    private int drawVoice(GuiGraphicsExtractor g, int x, int y, int w) {
        int bottom = drawSettingRows(g, "음성", null, x, y, w);
        if (voiceIconPickerY >= 0) {
            int iy = voiceIconPickerY + (y - contentY());
            for (int i = 0; i < VOICE_ICON_CANDIDATES.size(); i++) {
                int ix = x + i * 22;
                g.fill(ix, iy, ix + 20, iy + 20, i == voiceIconIndex ? 0x66FFFFFF : CARD_BG);
                g.fakeItem(VOICE_ICON_CANDIDATES.get(i), ix + 2, iy + 2);
            }
        }
        if (voiceStatus != null) {
            int dy = y - contentY();
            boolean on = "연결됨".equals(voiceStatus);
            int tx = x + w - font.width(voiceStatus);
            g.text(font, voiceStatus, tx, voiceStatusY + dy, on ? GREEN : MUTED, false);
            g.fill(tx - 7, voiceStatusY + dy + 2, tx - 3, voiceStatusY + dy + 6, on ? GREEN : DIM);
        }
        return bottom;
    }

    /** One settings row: label on the left, controls on the right (or under the label when narrow). */
    private void settingRow(int cx, int y, int cw, boolean narrow, String label,
                            List<? extends net.minecraft.client.gui.components.AbstractWidget> controls) {
        int controlsW = controls.stream().mapToInt(w -> w.getWidth() + 4).sum() - 4;
        int x = cx + cw - controlsW;
        int controlY = narrow ? y + 13 : y;
        settingsLabels.add(new Object[] {label, cx, y + 5, TEXT});
        for (var widget : controls) {
            widget.setX(x);
            widget.setY(controlY);
            scrollingWidgets.put(widget, controlY);
            addRenderableWidget(widget);
            x += widget.getWidth() + 4;
        }
    }

    private Button toggle(boolean on, java.util.function.Consumer<Boolean> setter, boolean tellServer) {
        return Button.builder(Component.literal(on ? "켬" : "끔"), button -> {
            setter.accept(!on);
            ClientSettings.get().save();
            if (tellServer) {
                ClientSettings.get().sendToServer();
            }
            rebuildWidgets();
        }).bounds(0, 0, 40, 18).build();
    }

    private int drawSettings(GuiGraphicsExtractor g, int x, int y, int w) {
        return drawSettingRows(g, "설정", "이 컴퓨터에만 저장됨", x, y, w);
    }

    private int drawSettingRows(GuiGraphicsExtractor g, String heading, String note, int x, int y, int w) {
        title(g, heading, x, y);
        if (note != null) {
            g.text(font, note, x + font.width(heading) + 8, y, DIM, false);
        }
        int dy = y - contentY();
        for (Object[] label : settingsLabels) {
            int lx = (int) label[1];
            int maxW = w - (lx - x);
            String text = (String) label[0];
            g.text(font, fit(text, label[3].equals(MUTED) ? maxW : Math.max(40, w - 150)), lx, (int) label[2] + dy, (int) label[3], false);
        }
        return settingsBottom + dy;
    }

    // ---------------------------------------------------------------- render

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
        if (width != initWidth || height != initHeight) {
            rebuildWidgets();
        }

        // panel and header
        int alpha = (int) Math.round(255 * ClientSettings.get().opacity / 100D);
        g.fill(px, py, px + pw, py + ph, (alpha << 24) | PANEL_RGB);
        g.outline(px, py, pw, ph, BORDER);
        g.text(font, "편들 메뉴", px + 8, py + 5, TEXT, false);
        if (pw >= 200) {
            g.text(font, "Pyundle " + data.version(), px + 8 + font.width("편들 메뉴") + 6, py + 5, DIM, false);
        }
        boolean closeHover = inside(mouseX, mouseY, px + pw - 16, py + 3, 12, 12);
        g.fill(px + pw - 16, py + 3, px + pw - 4, py + 15, closeHover ? 0x40FFFFFF : 0x1AFFFFFF);
        g.centeredText(font, "✕", px + pw - 10, py + 5, TEXT);
        g.horizontalLine(px, px + pw - 1, py + HEADER_H, CARD_BORDER);

        // tabs (scroll when the panel is too short for all of them)
        int tabTop = py + HEADER_H + 4;
        int tabBottom = py + ph - 4;
        clampTabScroll();
        g.enableScissor(px, tabTop, px + tabW + 8, tabBottom);
        int ty = tabTop - (int) tabScroll;
        int textDy = (tabH - 8) / 2;
        for (Tab item : visibleTabs()) {
            boolean on = item.id().equals(tab);
            boolean hover = inside(mouseX, mouseY, px + 4, ty, tabW, tabH) && mouseY >= tabTop && mouseY < tabBottom;
            if (on || hover) {
                g.fill(px + 4, ty, px + 4 + tabW, ty + tabH, on ? TAB_ON : TAB_HOVER);
            }
            int iconY = ty + (tabH - ICON) / 2;
            g.pose().pushMatrix();
            g.pose().translate(px + 7, iconY);
            g.pose().scale(ICON / 16F, ICON / 16F);
            g.fakeItem("voice".equals(item.id()) ? VOICE_ICON_CANDIDATES.get(voiceIconIndex) : item.icon(), 0, 0);
            g.pose().popMatrix();
            g.text(font, fit(item.label(), tabW - 22), px + 9 + ICON + 2, ty + textDy, on ? 0xFFFFFFFF : 0xFFC9CFD6, false);
            ty += tabH + 2;
        }
        g.disableScissor();

        // content (scrollable)
        int cx = contentX();
        int cy = contentY();
        int cw = contentWidth();
        int ch = contentHeight();
        g.enableScissor(cx - 2, cy - 2, cx + cw + 2, cy + ch);
        int top = cy - (int) scroll;
        int bottom = switch (tab) {
            case "achievements" -> rankingPage ? drawRanking(g, cx, top, cw) : drawAchievements(g, cx, top, cw, mouseX, mouseY, cy, ch);
            case "stats" -> drawStats(g, cx, top, cw);
            case "online" -> drawOnline(g, cx, top, cw);
            case "coords" -> drawCoords(g, cx, top, cw);
            case "intro" -> drawIntroPage(g, cx, top, cw);
            case "admin" -> drawAdmin(g, cx, top, cw);
            case "settings" -> drawSettings(g, cx, top, cw);
            case "voice" -> drawVoice(g, cx, top, cw);
            default -> drawHome(g, cx, top, cw);
        };
        g.disableScissor();
        // widgets (buttons, text box) go on top of the panel; settings widgets scroll and clip with the content
        for (var entry : scrollingWidgets.entrySet()) {
            int wy = entry.getValue() - (int) scroll;
            entry.getKey().setY(wy);
            entry.getKey().visible = wy >= cy - 2 && wy + entry.getKey().getHeight() <= cy + ch;
        }
        super.extractRenderState(g, mouseX, mouseY, partialTick);
        contentHeight = bottom - top;
        clampScroll();

        if (contentHeight > ch) {
            int trackH = ch;
            int thumbH = Math.max(12, trackH * ch / contentHeight);
            int thumbY = cy + (int) ((trackH - thumbH) * (scroll / (contentHeight - ch)));
            g.fill(px + pw - 4, thumbY, px + pw - 2, thumbY + thumbH, 0x40FFFFFF);
        }
    }

    private int drawHome(GuiGraphicsExtractor g, int x, int y, int w) {
        MenuData.Me me = data.me();
        y = title(g, "홈", x, y);

        int cardH = 44;
        card(g, x, y, w, cardH);
        face(g, me.uuid(), x + 6, y + 6, 32);
        g.text(font, me.name(), x + 44, y + 7, TEXT, false);
        if (!me.profile().equals(me.name())) {
            g.text(font, me.profile(), x + 48 + font.width(me.name()), y + 7, DIM, false);
        }
        g.text(font, me.world() + " · 플레이 " + playtime(me.playtimeMinutes()), x + 44, y + 18, MUTED, false);
        int barW = Math.max(20, w - 44 - 70);
        bar(g, x + 44, y + 30, barW, 3, me.total() == 0 ? 0 : (double) me.unlocked() / me.total(), ACCENT);
        g.text(font, "업적 " + me.unlocked() + " / " + me.total(), x + 44 + barW + 4, y + 27, MUTED, false);
        String rank = me.rank() > 0 ? me.rank() + "위" : "-";
        g.text(font, rank, x + w - 8 - font.width(rank), y + 7, GOLD, false);
        String score = number(me.score()) + "점";
        g.text(font, score, x + w - 8 - font.width(score), y + 18, TEXT, false);
        y += cardH + 6;

        List<String> recent = new ArrayList<>();
        for (MenuData.Recent item : me.recent()) {
            recent.add(item.name() + " (+" + number(item.points()) + ")");
        }
        List<String> notice = data.notice().isBlank() ? List.of("공지가 없습니다.") : List.of(data.notice());
        List<String> recentLines = recent.isEmpty() ? List.of("아직 없습니다.") : recent;
        if (w < 260) {
            // narrow: stack the two cards
            y += infoCard(g, x, y, w, "공지", notice) + 6;
            return y + infoCard(g, x, y, w, "최근 달성", recentLines);
        }
        int half = (w - 6) / 2;
        int leftH = infoCard(g, x, y, half, "공지", notice);
        int rightH = infoCard(g, x + half + 6, y, half, "최근 달성", recentLines);
        return y + Math.max(leftH, rightH);
    }

    private int drawAchievements(GuiGraphicsExtractor g, int x, int y, int w, int mouseX, int mouseY, int clipTop, int clipH) {
        MenuData.Me me = data.me();
        g.text(font, "업적", x, y, TEXT, false);
        g.text(font, me.unlocked() + " / " + me.total(), x + font.width("업적") + 6, y, MUTED, false);
        smallButton(g, RANKING_BUTTON, x + w - smallButtonWidth(RANKING_BUTTON), y - 2, mouseX, mouseY);
        y += 13;

        String[] filters = {"전체", "달성", "미달성"};
        int chipX = x;
        for (int i = 0; i < filters.length; i++) {
            int chipW = font.width(filters[i]) + 10;
            g.fill(chipX, y, chipX + chipW, y + 12, i == achievementFilter ? 0x47FFFFFF : 0x1AFFFFFF);
            g.text(font, filters[i], chipX + 5, y + 2, TEXT, false);
            chipX += chipW + 4;
        }
        y += 17;

        List<MenuData.Achievement> shown = new ArrayList<>();
        for (MenuData.Achievement achievement : data.achievements()) {
            boolean unlocked = achievement.state() == 2;
            if (achievementFilter == 1 && !unlocked || achievementFilter == 2 && unlocked) {
                continue;
            }
            shown.add(achievement);
        }

        int cols = Math.max(2, w / 100);
        int gap = 4;
        int tileW = (w - gap * (cols - 1)) / cols;
        int tileH = 26;
        MenuData.Achievement hovered = null;
        for (int i = 0; i < shown.size(); i++) {
            MenuData.Achievement achievement = shown.get(i);
            int tx = x + (i % cols) * (tileW + gap);
            int ty = y + (i / cols) * (tileH + gap);
            if (ty + tileH < clipTop || ty > clipTop + clipH) {
                continue;
            }
            boolean unlocked = achievement.state() == 2;
            g.fill(tx, ty, tx + tileW, ty + tileH, unlocked ? 0x1FFFFFFF : 0x0DFFFFFF);
            g.fill(tx, ty, tx + 2, ty + tileH, unlocked ? tierColor(achievement.points()) : 0x33FFFFFF);
            icon(g, achievement, tx + 5, ty + 5);
            if (!unlocked) {
                // dim locked icons
                g.fill(tx + 5, ty + 5, tx + 21, ty + 21, 0xB0181A1E);
            }
            int textX = tx + 25;
            String name = achievement.state() == 0 ? "???" : achievement.name();
            g.text(font, fit(name, tileW - 29), textX, ty + 4, unlocked ? TEXT : achievement.state() == 1 ? MUTED : DIM, false);
            String status = !unlocked ? "" : achievement.first() || achievement.order() == 1 ? "최초 달성"
                : achievement.order() > 0 ? achievement.order() + "등" : "달성";
            g.text(font, status, textX, ty + 15, achievement.first() ? GOLD : GREEN, false);
            String points = number(achievement.points()) + "점";
            g.text(font, points, tx + tileW - 4 - font.width(points), ty + 15, unlocked ? MUTED : DIM, false);
            if (inside(mouseX, mouseY, tx, ty, tileW, tileH) && mouseY >= clipTop && mouseY < clipTop + clipH) {
                hovered = achievement;
            }
        }
        int tipX = mouseX;
        int tipY = mouseY;
        if (Boolean.getBoolean("pyundlekit.test.hoverAchievement")) {
            // Test switch: show the detail tooltip of the first unlocked, non-first achievement.
            hovered = shown.stream().filter(a -> a.state() == 2 && !a.first()).findFirst().orElse(null);
            tipX = x + tileW / 2;
            tipY = y + tileH;
        }
        if (hovered != null) {
            List<FormattedCharSequence> lines = new ArrayList<>();
            lines.add(Component.literal(hovered.state() == 0 ? "숨겨진 업적" : hovered.name()).getVisualOrderText());
            if (hovered.state() == 2) {
                lines.add(Component.literal(number(hovered.points()) + "점 획득" + (hovered.first() ? " (서버 최초 달성, 2배)" : ""))
                    .getVisualOrderText());
                String when = hovered.at() > 0 ? " · " + DATE.format(java.time.Instant.ofEpochMilli(hovered.at())) : "";
                String order = hovered.first() || hovered.order() == 1 ? "서버 최초 달성" : "서버 " + hovered.order() + "번째 달성";
                lines.add(Component.literal(order + when).withColor(GOLD).getVisualOrderText());
                if (!hovered.first() && !hovered.firstBy().isEmpty()) {
                    lines.add(Component.literal("최초 달성: " + hovered.firstBy()).withColor(MUTED).getVisualOrderText());
                }
            } else {
                lines.add(Component.literal((hovered.state() == 1 ? "다른 사람이 먼저 달성함 · " : "아직 아무도 달성하지 못함 · ")
                    + number(hovered.points()) + "점")
                    .withColor(MUTED).getVisualOrderText());
            }
            g.setTooltipForNextFrame(lines, tipX, tipY);
        }
        int rows = (shown.size() + cols - 1) / cols;
        return y + rows * (tileH + gap);
    }

    /** Ranking page: every member by points, then unlocked count; my row is highlighted. */
    private int drawRanking(GuiGraphicsExtractor g, int x, int y, int w) {
        smallButton(g, BACK_BUTTON, x, y - 2, -1, -1);
        int titleX = x + smallButtonWidth(BACK_BUTTON) + 6;
        g.text(font, "업적 랭킹", titleX, y, TEXT, false);
        g.text(font, "멤버 " + data.ranking().size() + "명", titleX + font.width("업적 랭킹") + 6, y, MUTED, false);
        y += 15;
        int rowH = 18;
        String myUuid = data.me().uuid();
        for (MenuData.RankEntry entry : data.ranking()) {
            boolean mine = entry.uuid().equals(myUuid);
            g.fill(x, y, x + w, y + rowH - 2, mine ? 0x33FFCF4D : CARD_BG);
            if (mine) {
                g.outline(x, y, w, rowH - 2, 0x80FFCF4D);
            }
            String rank = entry.rank() + "위";
            int rankColor = entry.rank() == 1 ? GOLD : entry.rank() == 2 ? 0xFFD8DDE3 : entry.rank() == 3 ? 0xFFD39A5C : MUTED;
            g.text(font, rank, x + 28 - font.width(rank), y + 4, rankColor, false);
            face(g, entry.uuid(), x + 33, y + 3, 10);
            String score = number(entry.score()) + "점";
            String count = "업적 " + entry.unlocked() + "개";
            int scoreX = x + w - 6 - font.width(score);
            int countX = scoreX - 10 - font.width(count);
            g.text(font, fit(entry.name(), countX - (x + 48) - 4), x + 48, y + 4, mine ? GOLD : TEXT, false);
            g.text(font, count, countX, y + 4, MUTED, false);
            g.text(font, score, scoreX, y + 4, TEXT, false);
            y += rowH;
        }
        if (data.ranking().isEmpty()) {
            g.text(font, "아직 랭킹이 없습니다.", x, y, MUTED, false);
            y += 12;
        }
        return y;
    }

    private int smallButtonWidth(String label) {
        return font.width(label) + 10;
    }

    private void smallButton(GuiGraphicsExtractor g, String label, int x, int y, int mouseX, int mouseY) {
        int bw = smallButtonWidth(label);
        boolean hover = inside(mouseX, mouseY, x, y, bw, 12);
        g.fill(x, y, x + bw, y + 12, hover ? 0x47FFFFFF : 0x24FFFFFF);
        g.text(font, label, x + 5, y + 2, TEXT, false);
    }

    private int drawStats(GuiGraphicsExtractor g, int x, int y, int w) {
        y = title(g, "통계", x, y);
        int cols = w >= 300 ? 4 : w >= 200 ? 3 : 2;
        int gap = 4;
        int cardW = (w - gap * (cols - 1)) / cols;
        int cardH = 26;
        List<MenuData.Card> cards = data.statCards();
        for (int i = 0; i < cards.size(); i++) {
            int cx = x + (i % cols) * (cardW + gap);
            int cy = y + (i / cols) * (cardH + gap);
            card(g, cx, cy, cardW, cardH);
            g.text(font, cards.get(i).label(), cx + 5, cy + 4, MUTED, false);
            g.text(font, fit(cards.get(i).value(), cardW - 10), cx + 5, cy + 15, TEXT, false);
        }
        y += ((cards.size() + cols - 1) / cols) * (cardH + gap) + 2;

        int chartH = 70;
        card(g, x, y, w, chartH);
        g.text(font, "최근 7일 플레이 시간", x + 6, y + 5, MUTED, false);
        long max = 60;
        for (MenuData.DayPlay day : data.week()) {
            max = Math.max(max, day.minutes());
        }
        int slot = (w - 12) / Math.max(1, data.week().size());
        int baseY = y + chartH - 14;
        int barMax = chartH - 34;
        for (int i = 0; i < data.week().size(); i++) {
            MenuData.DayPlay day = data.week().get(i);
            int bx = x + 6 + i * slot + slot / 2;
            int bh = (int) Math.round(barMax * (double) day.minutes() / max);
            g.fill(bx - 7, baseY - bh, bx + 7, baseY, 0xCC7EE08F);
            g.centeredText(font, day.day(), bx, baseY + 3, MUTED);
            if (day.minutes() > 0) {
                g.centeredText(font, hours(day.minutes()), bx, baseY - bh - 10, TEXT);
            }
        }
        return y + chartH;
    }

    private int drawOnline(GuiGraphicsExtractor g, int x, int y, int w) {
        g.text(font, "현재 접속자", x, y, TEXT, false);
        g.text(font, data.online().size() + " / " + data.members() + "명", x + font.width("현재 접속자") + 6, y, MUTED, false);
        y += 14;
        int perRow = w >= 280 ? 2 : 1;
        int half = perRow == 2 ? (w - 6) / 2 : w;
        int cardH = 30;
        List<MenuData.OnlinePlayer> players = data.online();
        for (int i = 0; i < players.size(); i++) {
            MenuData.OnlinePlayer player = players.get(i);
            int cx = x + (i % perRow) * (half + 6);
            int cy = y + (i / perRow) * (cardH + 4);
            card(g, cx, cy, half, cardH);
            face(g, player.uuid(), cx + 5, cy + 5, 20);
            g.text(font, fit(player.name(), half - 110), cx + 30, cy + 5, TEXT, false);
            g.text(font, player.world() + " · ❤ " + player.health() + "/" + player.maxHealth(), cx + 30, cy + 17, MUTED, false);
            String score = number(player.score()) + "점";
            int scoreX = cx + half - 6 - font.width(score);
            g.text(font, score, scoreX, cy + 5, TEXT, false);
            String rank = player.rank() > 0 ? player.rank() + "위" : "-";
            g.text(font, rank, scoreX - 4 - font.width(rank), cy + 5, GOLD, false);
        }
        y += ((players.size() + perRow - 1) / perRow) * (cardH + 4) + 4;

        if (!data.offline().isEmpty()) {
            g.text(font, "오프라인", x, y, MUTED, false);
            y += 12;
            long now = System.currentTimeMillis();
            for (MenuData.OfflinePlayer player : data.offline()) {
                String seen = player.lastSeen() <= 0 ? "접속 기록 없음" : "마지막 접속 " + ago(now - player.lastSeen());
                g.text(font, player.name(), x + 4, y, DIM, false);
                g.text(font, seen, x + 4 + font.width(player.name()) + 6, y, DIM, false);
                y += 11;
            }
        }
        return y;
    }

    private int drawCoords(GuiGraphicsExtractor g, int x, int y, int w) {
        y = title(g, "좌표 공유", x, y);
        MenuData.Server server = data.server();
        card(g, x, y, w, 26);
        g.text(font, "지금 내 위치", x + 6, y + 4, MUTED, false);
        g.text(font, "X " + number(server.x()) + " · Y " + server.y() + " · Z " + number(server.z()) + "  (" + server.world() + ")", x + 6, y + 15, TEXT, false);
        g.text(font, "한 사람에게만 보내기", x, y + 60, MUTED, false);
        if (others().isEmpty()) {
            g.text(font, "지금 접속한 다른 사람이 없습니다.", x, y + 74, DIM, false);
        }
        return y + 80;
    }

    /** Server intro, rules and update notes in one scrolling page, in that order. */
    private int drawIntroPage(GuiGraphicsExtractor g, int x, int y, int w) {
        y = drawTextPage(g, x, y, w, "서버 소개", data.intro(), false);
        y = sectionGap(g, x, y, w);
        y = drawTextPage(g, x, y, w, "이용 수칙", data.rules(), true);
        y = sectionGap(g, x, y, w);
        return drawUpdates(g, x, y, w);
    }

    private int sectionGap(GuiGraphicsExtractor g, int x, int y, int w) {
        g.horizontalLine(x, x + w - 1, y + 8, BORDER);
        return y + 16;
    }

    private int drawUpdates(GuiGraphicsExtractor g, int x, int y, int w) {
        y = title(g, "업데이트 내역", x, y);
        for (MenuData.Update update : data.updates()) {
            List<FormattedCharSequence> lines = new ArrayList<>();
            for (String line : update.lines()) {
                lines.addAll(font.split(Component.literal("· " + line), w - 12));
            }
            int h = 18 + lines.size() * 11;
            card(g, x, y, w, h);
            g.text(font, update.version(), x + 6, y + 5, ACCENT, false);
            int ly = y + 17;
            for (FormattedCharSequence line : lines) {
                g.text(font, line, x + 6, ly, TEXT, false);
                ly += 11;
            }
            y += h + 4;
        }
        return y;
    }

    private int drawTextPage(GuiGraphicsExtractor g, int x, int y, int w, String heading, List<String> lines, boolean numbered) {
        y = title(g, heading, x, y);
        List<FormattedCharSequence> wrapped = new ArrayList<>();
        for (int i = 0; i < lines.size(); i++) {
            String prefix = numbered ? (i + 1) + ". " : "";
            wrapped.addAll(font.split(Component.literal(prefix + lines.get(i)), w - 12));
        }
        int h = 10 + wrapped.size() * 12;
        card(g, x, y, w, h);
        int ly = y + 6;
        for (FormattedCharSequence line : wrapped) {
            g.text(font, line, x + 6, ly, TEXT, false);
            ly += 12;
        }
        return y + h;
    }

    private int drawAdmin(GuiGraphicsExtractor g, int x, int y, int w) {
        if (!data.admin()) {
            return title(g, "관리자 전용입니다.", x, y);
        }
        y = title(g, "관리자", x, y);
        g.text(font, "공지 보내기", x, y + 2, MUTED, false);
        g.text(font, "난이도", x, y + 48, MUTED, false);
        g.text(font, "내보내기", x, y + 94, MUTED, false);
        if (others().isEmpty()) {
            g.text(font, "지금 접속한 다른 사람이 없습니다.", x, y + 108, DIM, false);
        }
        return y + 140;
    }

    // ---------------------------------------------------------------- input

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (super.mouseClicked(event, doubleClick)) {
            return true;
        }
        double mx = event.x();
        double my = event.y();
        if ("voice".equals(tab) && voiceIconPickerY >= 0) {
            int iy = voiceIconPickerY - (int) scroll;
            for (int i = 0; i < VOICE_ICON_CANDIDATES.size(); i++) {
                if (iy >= contentY() && inside(mx, my, contentX() + i * 22, iy, 20, 20)) {
                    voiceIconIndex = i;
                    return true;
                }
            }
        }
        if (inside(mx, my, px + pw - 16, py + 3, 12, 12)) {
            onClose();
            return true;
        }

        int tabTop = py + HEADER_H + 4;
        int ty = tabTop - (int) tabScroll;
        for (Tab item : visibleTabs()) {
            if (my >= tabTop && my < py + ph - 4 && inside(mx, my, px + 4, ty, tabW, tabH)) {
                if (!item.id().equals(tab)) {
                    switchTab(item.id());
                    PyundleKitClient.requestMenu(item.id());
                }
                return true;
            }
            ty += tabH + 2;
        }

        if ("achievements".equals(tab) && rankingPage) {
            if (inside(mx, my, contentX(), contentY() - (int) scroll - 2, smallButtonWidth(BACK_BUTTON), 12)) {
                rankingPage = false;
                scroll = 0;
                return true;
            }
            return false;
        }
        if ("achievements".equals(tab)) {
            int buttonX = contentX() + contentWidth() - smallButtonWidth(RANKING_BUTTON);
            if (inside(mx, my, buttonX, contentY() - (int) scroll - 2, smallButtonWidth(RANKING_BUTTON), 12)) {
                rankingPage = true;
                scroll = 0;
                return true;
            }
            int chipX = contentX();
            int chipY = contentY() - (int) scroll + 13;
            String[] filters = {"전체", "달성", "미달성"};
            for (int i = 0; i < filters.length; i++) {
                int chipW = font.width(filters[i]) + 10;
                if (inside(mx, my, chipX, chipY, chipW, 12)) {
                    achievementFilter = i;
                    scroll = 0;
                    return true;
                }
                chipX += chipW + 4;
            }
        }
        return false;
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (mouseX < px + tabW + 8) {
            tabScroll -= scrollY * 16;
            clampTabScroll();
            return true;
        }
        scroll -= scrollY * 20;
        clampScroll();
        return true;
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (!(getFocused() instanceof EditBox) && PyundleKitClient.isOpenMenuKey(event)) {
            onClose();
            return true;
        }
        // Esc on the ranking page goes back to the achievements list first.
        if ("achievements".equals(tab) && rankingPage && event.key() == com.mojang.blaze3d.platform.InputConstants.KEY_ESCAPE) {
            rankingPage = false;
            scroll = 0;
            return true;
        }
        return super.keyPressed(event);
    }

    // ---------------------------------------------------------------- actions

    private void switchTab(String id) {
        if (noticeBox != null) {
            noticeDraft = noticeBox.getValue();
        }
        tab = id;
        scroll = 0;
        rankingPage = Boolean.getBoolean("pyundlekit.test.rankingPage");
        rebuildWidgets();
    }

    private void share(String target) {
        JsonObject message = new JsonObject();
        message.addProperty("t", "share");
        if (target != null) {
            message.addProperty("target", target);
        }
        PyundleKitClient.send(message);
        onClose();
    }

    private void sendNotice() {
        if (noticeBox == null || noticeBox.getValue().isBlank()) {
            return;
        }
        admin("notice", "message", noticeBox.getValue());
        noticeDraft = "";
    }

    private void admin(String action, String key, String value) {
        JsonObject message = new JsonObject();
        message.addProperty("t", "admin");
        message.addProperty("a", action);
        message.addProperty(key, value);
        PyundleKitClient.send(message);
    }

    // ---------------------------------------------------------------- helpers

    private List<Tab> visibleTabs() {
        return TABS.stream().filter(item -> isTabVisible(item.id())).toList();
    }

    private static String mergedTab(String id) {
        return "rules".equals(id) || "updates".equals(id) ? "intro" : id;
    }

    private boolean isTabVisible(String id) {
        if ("voice".equals(id)) {
            return VoiceChatBridge.available();
        }
        return !"admin".equals(id) || data.admin();
    }

    private List<MenuData.OnlinePlayer> others() {
        return data.online().stream().filter(player -> !player.uuid().equals(data.me().uuid())).toList();
    }

    private int contentX() {
        return px + tabW + 12;
    }

    private int contentY() {
        return py + HEADER_H + 6;
    }

    private int contentWidth() {
        return pw - tabW - 20;
    }

    private int contentHeight() {
        return ph - HEADER_H - 10;
    }

    private int tabListHeight(int rowHeight) {
        return visibleTabs().size() * (rowHeight + 2);
    }

    private void clampTabScroll() {
        double max = Math.max(0, tabListHeight(tabH) - (ph - HEADER_H - 8));
        tabScroll = Math.max(0, Math.min(tabScroll, max));
    }

    private void clampScroll() {
        if ("coords".equals(tab) || "admin".equals(tab)) {
            scroll = 0;
            return;
        }
        double max = Math.max(0, contentHeight - contentHeight());
        scroll = Math.max(0, Math.min(scroll, max));
    }

    private int title(GuiGraphicsExtractor g, String text, int x, int y) {
        g.text(font, text, x, y, TEXT, false);
        return y + 14;
    }

    private void card(GuiGraphicsExtractor g, int x, int y, int w, int h) {
        g.fill(x, y, x + w, y + h, CARD_BG);
        g.outline(x, y, w, h, CARD_BORDER);
    }

    private int infoCard(GuiGraphicsExtractor g, int x, int y, int w, String heading, List<String> lines) {
        List<FormattedCharSequence> wrapped = new ArrayList<>();
        for (String line : lines) {
            wrapped.addAll(font.split(Component.literal(line), w - 12));
        }
        int h = 20 + wrapped.size() * 11;
        card(g, x, y, w, h);
        g.text(font, heading, x + 6, y + 5, TEXT, false);
        int ly = y + 17;
        for (FormattedCharSequence line : wrapped) {
            g.text(font, line, x + 6, ly, MUTED, false);
            ly += 11;
        }
        return h;
    }

    private void bar(GuiGraphicsExtractor g, int x, int y, int w, int h, double ratio, int color) {
        g.fill(x, y, x + w, y + h, BAR_BG);
        g.fill(x, y, x + (int) Math.round(w * Math.max(0, Math.min(1, ratio))), y + h, color);
    }

    private void face(GuiGraphicsExtractor g, String uuid, int x, int y, int size) {
        try {
            PlayerInfo info = Minecraft.getInstance().getConnection() == null ? null
                : Minecraft.getInstance().getConnection().getPlayerInfo(UUID.fromString(uuid));
            if (info != null) {
                PlayerFaceExtractor.extractRenderState(g, info.getSkin(), x, y, size);
                return;
            }
        } catch (IllegalArgumentException ignored) {
            // fall through to the placeholder
        }
        g.fill(x, y, x + size, y + size, 0x33FFFFFF);
    }

    private void icon(GuiGraphicsExtractor g, MenuData.Achievement achievement, int x, int y) {
        String icon = achievement.icon();
        if (icon.startsWith("pyundle:")) {
            Identifier texture = Identifier.fromNamespaceAndPath("pyundlekit",
                "textures/gui/achievement/" + icon.substring("pyundle:".length()) + ".png");
            g.blit(texture, x, y, x + 16, y + 16, 0F, 1F, 0F, 1F);
            return;
        }
        if (!icon.isEmpty()) {
            Identifier id = Identifier.tryParse(icon);
            Item item = id == null ? null : BuiltInRegistries.ITEM.getOptional(id).orElse(null);
            if (item != null) {
                g.item(new ItemStack(item), x, y);
                return;
            }
        }
        g.fill(x + 2, y + 2, x + 14, y + 14, 0x22FFFFFF);
        g.centeredText(font, "?", x + 8, y + 4, DIM);
    }

    private static int tierColor(int points) {
        if (points >= 3000) {
            return GOLD;
        }
        if (points >= 1000) {
            return 0xFFC08CFF;
        }
        if (points >= 300) {
            return ACCENT;
        }
        if (points >= 100) {
            return GREEN;
        }
        return MUTED;
    }

    private static final java.time.format.DateTimeFormatter DATE =
        java.time.format.DateTimeFormatter.ofPattern("yy.MM.dd HH:mm").withZone(java.time.ZoneId.of("Asia/Seoul"));

    private String fit(String text, int width) {
        if (font.width(text) <= width) {
            return text;
        }
        return font.plainSubstrByWidth(text, Math.max(0, width - font.width("…"))) + "…";
    }

    private static boolean inside(double mx, double my, int x, int y, int w, int h) {
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }

    private static String number(long value) {
        return String.format(Locale.ROOT, "%,d", value);
    }

    private static String playtime(long minutes) {
        return minutes >= 60 ? (minutes / 60) + "시간 " + (minutes % 60) + "분" : minutes + "분";
    }

    private static String hours(long minutes) {
        return minutes >= 60 ? String.format(Locale.ROOT, "%.1fh", minutes / 60D) : minutes + "m";
    }

    private static String ago(long millis) {
        long minutes = millis / 60000L;
        if (minutes < 60) {
            return minutes + "분 전";
        }
        if (minutes < 60 * 24) {
            return (minutes / 60) + "시간 전";
        }
        return (minutes / (60 * 24)) + "일 전";
    }

    private static String difficultyLabel(String difficulty) {
        return switch (difficulty) {
            case "PEACEFUL" -> "평화";
            case "EASY" -> "쉬움";
            case "NORMAL" -> "보통";
            default -> "어려움";
        };
    }
}
