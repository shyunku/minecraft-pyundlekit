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
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.util.FormattedCharSequence;

/**
 * The Pyundle menu: dark translucent panel with tabs on the left
 * (layout confirmed in docs/designs/previous/pc-0.2.0-client-menu-mock.html).
 */
public final class PyundleMenuScreen extends Screen {
    /** Oxanium for Latin and digits, Noto Sans KR for Hangul (see MenuFont). */
    private final net.minecraft.client.gui.Font ui = MenuFont.menu();
    private static final int PANEL_RGB = 0x101216;
    private static final net.minecraft.network.chat.FontDescription SMALL_DIGITS =
        new net.minecraft.network.chat.FontDescription.Resource(Identifier.fromNamespaceAndPath("pyundlekit", "small"));
    private static final int LOCKED_TEXT = 0xFF7D858D;
    private static final int POINTS_TEXT = 0xFFAEB6BE;
    private static final int PROGRESS_TEXT = 0xFF98A0A8;
    private static final int BORDER = 0x26FFFFFF;
    private static final int CARD_BG = 0x14FFFFFF;
    private static final int CARD_BORDER = 0x14FFFFFF;
    private static final int TAB_ON = 0x2EFFFFFF;
    private static final int TAB_HOVER = 0x14FFFFFF;
    private static final int TEXT = 0xFFE9ECEF;
    private static final int MUTED = 0xFFAEB6BE;
    private static final int DIM = 0xFF878F97;
    private static final int ACCENT = 0xFF6CC4FF;
    private static final int GOLD = 0xFFFFCF4D;
    private static final int GREEN = 0xFF7EE08F;
    private static final int BAR_BG = 0x26FFFFFF;
    private static final int HEADER_H = 18;
    private static final int MARGIN = 6;
    private static final int ICON = 12;

    /** Tab icons are vanilla items drawn at 12px (docs/designs/previous/pc-0.2.0-menu-tab-icons-mock.html). */
    private record Tab(String id, String label, ItemStack icon) {
    }

    // 0.4.0 order (confirmed): home, friends, coords, trade, achievements, stats, intro, settings, admin.
    // Voice settings moved into a settings sub tab.
    // The online tab is gone: the header shows how many are on and the friends tab holds the rest.
    // Stats is a sub page of achievements; the server intro, rules and update notes sit on home.
    private static final List<Tab> TABS = List.of(
        new Tab("home", "홈", new ItemStack(Items.CAMPFIRE)),
        new Tab("friends", "친구", new ItemStack(Items.PLAYER_HEAD)),
        new Tab("party", "파티", new ItemStack(Items.TOTEM_OF_UNDYING)),
        new Tab("coords", "좌표", new ItemStack(Items.COMPASS)),
        new Tab("trade", "거래", new ItemStack(Items.EMERALD)),
        new Tab("achievements", "칭호 및 업적", new ItemStack(Items.KNOWLEDGE_BOOK)),
        new Tab("settings", "설정", new ItemStack(Items.COMPARATOR)),
        new Tab("admin", "관리자", new ItemStack(Items.COMMAND_BLOCK))
    );

    /** Settings-tab widgets scroll with the content: widget -> y at scroll 0. */
    private final java.util.Map<net.minecraft.client.gui.components.AbstractWidget, Integer> scrollingWidgets = new java.util.LinkedHashMap<>();
    private final List<Object[]> settingsLabels = new ArrayList<>();
    private int settingsBottom;
    private String voiceStatus;
    private int voiceStatusY;

    private MenuData data;
    private String tab = "home";
    // Test switch pyundlekit.test.achievementFilter: 0 all, 1 unlocked, 2 locked.
    private int achievementFilter = Integer.getInteger("pyundlekit.test.achievementFilter", 0);
    // Ranking sub-page inside the achievements tab (test switch: pyundlekit.test.rankingPage).
    private boolean rankingPage = Boolean.getBoolean("pyundlekit.test.rankingPage");
    private static final String RANKING_BUTTON = "랭킹 ▸";
    private static final String STATS_BUTTON = "내 통계 ▸";
    // Stats sub-page inside the achievements tab.
    private boolean statsPage;
    // Titles sub-page inside the achievements tab (0.9): pick one of my titles.
    private boolean titlesPage;
    private static final net.minecraft.network.chat.FontDescription SMALL_TEXT =
        new net.minecraft.network.chat.FontDescription.Resource(Identifier.fromNamespaceAndPath("pyundlekit", "hud"));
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

    /** Tab, view within it and scroll of a menu that a hit closed; the next M reopens it there. */
    private static String reopenTab;
    private static double reopenScroll;
    private double pendingScroll = -1;

    public PyundleMenuScreen(MenuData data, String tab) {
        super(Component.literal("편들 메뉴"));
        this.data = data;
        boolean reopened = tab != null && tab.equals(reopenTab);
        if ("voice".equals(tab)) {
            settingsSub = "voice";
        } else if (tab != null && tab.startsWith("settings:")) {
            settingsSub = tab.substring("settings:".length());
            tab = "settings";
        }
        if (tab != null && tab.startsWith("trade:")) {
            tradeView = tab.substring("trade:".length());
            tab = "trade";
        }
        rankingPage |= "ranking".equals(tab);
        statsPage = "stats".equals(tab);
        titlesPage = "titles".equals(tab);
        tab = mergedTab(tab);
        if (tab != null && isTabVisible(tab)) {
            this.tab = tab;
            if (reopened) {
                pendingScroll = reopenScroll;
            }
        }
        reopenTab = null;
    }

    /** Getting hit closes the menu (no hiding in it during a fight); M brings back the same view and scroll. */
    public void closeByHit() {
        reopenTab = view();
        reopenScroll = scroll;
        onClose();
    }

    /** The tab with the view open in it, as the constructor takes it: trade:mine, settings:hud, ranking. */
    private String view() {
        return switch (tab) {
            case "trade" -> "trade:" + tradeView;
            case "settings" -> "settings:" + settingsSub;
            case "achievements" -> titlesPage ? "titles" : statsPage ? "stats" : rankingPage ? "ranking" : tab;
            default -> tab;
        };
    }

    /** Test hook: scroll the content (clamped on the next frame). */
    public void testScroll(double value) {
        pendingScroll = value;
    }

    public MenuData data() {
        return data;
    }

    /** Tests: focus the free market search box as if it was clicked. */
    public void testFocusSearch() {
        if (searchBox != null) {
            setFocused(searchBox);
        }
    }

    /** Tests: the search box text and whether it still has focus. */
    public String testSearchState() {
        return searchBox == null ? "none" : searchBox.getValue() + (getFocused() == searchBox ? "|focused" : "|unfocused");
    }

    /** Tests: the visible tab, with the view open in it (e.g. trade:market). */
    public String testTab() {
        return view();
    }

    /** Tests: open a dialog (buy:<id>, send:<id>, ...) as if its button was pressed. */
    public void testOpenDialog(String which) {
        openDialog(which);
    }

    /** Tests: whether the player can pay for an offer, as its button shows. */
    public boolean testCanBuy(long id) {
        MenuData.Offer offer = findOffer(id);
        return offer != null && offer.want().stream().allMatch(want -> !want.unclear() && enough(want, offer.want()));
    }

    /** Tests: the trade tab view (market, mine, inbox). */
    public void testTradeView(String view) {
        tradeView = view;
        rebuildWidgets();
    }

    /** The tab the next M should open, or null for the usual home. */
    public static String reopenTab() {
        return reopenTab;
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

    /** New data for the same tab: keeps scroll, an open dialog, typed text and the focused text box. */
    public void refresh(MenuData data) {
        this.data = data;
        double keep = scroll;
        String name = nameBox == null ? null : nameBox.getValue();
        if (noticeBox != null) {
            noticeDraft = noticeBox.getValue();
        }
        var focused = getFocused();
        String focus = focused == null ? null
            : focused == nameBox ? "name"
            : focused == placeBoxes[0] ? "x"
            : focused == placeBoxes[1] ? "y"
            : focused == placeBoxes[2] ? "z"
            : focused == searchBox ? "search"
            : focused == noticeBox ? "notice" : null;
        rebuildWidgets();
        scroll = keep;
        if (name != null && nameBox != null) {
            nameBox.setValue(name);
        }
        EditBox again = focus == null ? null : switch (focus) {
            case "name" -> nameBox;
            case "x" -> placeBoxes[0];
            case "y" -> placeBoxes[1];
            case "z" -> placeBoxes[2];
            case "search" -> searchBox;
            default -> noticeBox;
        };
        if (again != null) {
            setFocused(again);
        }
    }

    /** Tells the server whether the menu is on screen, so it can push changes while it is (0.4.1). */
    @Override
    public void added() {
        super.added();
        menuState(true);
    }

    @Override
    public void removed() {
        super.removed();
        menuState(false);
    }

    private static void menuState(boolean open) {
        JsonObject message = new JsonObject();
        message.addProperty("t", "menuState");
        message.addProperty("open", open);
        PyundleKitClient.send(message);
    }

    public void update(MenuData data, String tab) {
        this.data = data;
        if ("voice".equals(tab)) {
            settingsSub = "voice";
        } else if (tab != null && tab.startsWith("settings:")) {
            settingsSub = tab.substring("settings:".length());
            tab = "settings";
        }
        if (tab != null && tab.startsWith("trade:")) {
            tradeView = tab.substring("trade:".length());
            tab = "trade";
        }
        boolean stats = "stats".equals(tab);
        boolean titles = "titles".equals(tab);
        tab = mergedTab(tab);
        if (tab != null && isTabVisible(tab)) {
            switchTab(tab);
            statsPage = stats;
            titlesPage = titles;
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
            case "coords" -> initWaypoints(cx, cy, cw);
            case "trade" -> initTrade(cx, cy, cw);
            case "admin" -> {
                if (!data.admin()) {
                    break;
                }
                noticeBox = new EditBox(ui, cx, cy + 26, cw - 60, 18, Component.literal("공지"));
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
            case "settings" -> {
                if ("voice".equals(settingsSub)) {
                    initVoice(cx, cy + SUB_H, cw);
                } else {
                    initSettings(cx, cy + SUB_H, cw);
                }
            }
            default -> {
            }
        }
    }

    private void initSettings(int cx, int cy, int cw) {
        ClientSettings settings = ClientSettings.get();
        boolean narrow = cw < 260;
        int rowH = narrow ? 34 : 22;
        int y = cy + 14;

        if ("hud".equals(settingsSub)) {
            settingsLabels.add(new Object[] {"끄면 나한테만 안 보임", cx, y + 4, MUTED});
            y += 14;
            settingRow(cx, y, cw, narrow, "나침반 띠 (화면 위 가운데)", List.of(toggle(settings.compassStrip, value -> settings.compassStrip = value, false)));
            y += rowH;
            settingRow(cx, y, cw, narrow, "화면 속 친구 이름·거리 (1,000칸 안)", List.of(toggle(settings.friendMarkers, value -> settings.friendMarkers = value, false)));
            y += rowH;
            settingRow(cx, y, cw, narrow, "길 안내 깃발", List.of(toggle(settings.navFlag, value -> settings.navFlag = value, false)));
            y += rowH;
            settingRow(cx, y, cw, narrow, "조준 메뉴 (Shift를 누른 채 바라보기)", List.of(toggle(settings.aimMenu, value -> settings.aimMenu = value, false)));
            y += rowH;
            settingRow(cx, y, cw, narrow, "핑 (내 핑과 친구 핑)", List.of(toggle(settings.pingShow, value -> settings.pingShow = value, false)));
            y += rowH;
            settingsLabels.add(new Object[] {"끌 수 없음: 갈증 표시, 맞으면 메뉴 닫힘", cx, y + 4, DIM});
            settingsBottom = y + 18;
            return;
        }
        if ("alerts".equals(settingsSub)) {
            settingRow(cx, y, cw, narrow, "업적 달성 알림 (오른쪽 위)", List.of(toggle(settings.achievementToast, value -> settings.achievementToast = value, false)));
            y += rowH;
            settingRow(cx, y, cw, narrow, "다른 사람 최초 달성 알림 (채팅)", List.of(toggle(settings.achievementAlerts, value -> settings.achievementAlerts = value, true)));
            y += rowH;
            settingRow(cx, y, cw, narrow, "좌표 받을 때 알림", List.of(toggle(settings.shareAlerts, value -> settings.shareAlerts = value, true)));
            y += rowH;
            settingRow(cx, y, cw, narrow, "접속·퇴장 알림", List.of(toggle(settings.joinQuitAlerts, value -> settings.joinQuitAlerts = value, true)));
            y += rowH;
            settingRow(cx, y, cw, narrow, "길 안내 도착 알림", List.of(toggle(settings.navArriveAlerts, value -> settings.navArriveAlerts = value, true)));
            y += rowH;
            var pingVolume = new net.minecraft.client.gui.components.AbstractSliderButton(0, 0, Math.min(100, cw), 18,
                Component.literal(volumeLabel(settings.pingVolume)), settings.pingVolume / 100D) {
                @Override
                protected void updateMessage() {
                    setMessage(Component.literal(volumeLabel(ClientSettings.get().pingVolume)));
                }

                @Override
                protected void applyValue() {
                    ClientSettings.get().pingVolume = (int) Math.round(value * 100);
                    ClientSettings.get().save();
                }
            };
            settingRow(cx, y, cw, narrow, "핑 소리 크기", List.of(pingVolume));
            y += rowH;
            settingsBottom = y + 4;
            return;
        }

        var key = PyundleKitClient.openMenuKey();
        settingRow(cx, y, cw, narrow, "메뉴 열기 키", List.of(Button.builder(
            key == null ? Component.literal("M") : key.getTranslatedKeyMessage(),
            button -> minecraft.setScreenAndShow(new net.minecraft.client.gui.screens.options.controls.KeyBindsScreen(this, minecraft.options)))
            .bounds(0, 0, 60, 18).build()));
        y += rowH;
        List<net.minecraft.client.gui.components.AbstractWidget> pingKeys = new ArrayList<>();
        for (String[] pingKey : new String[][] {{"alt", "Alt+좌클릭"}, {"wheel", "휠 클릭"}}) {
            boolean current = pingKey[0].equals(settings.pingKey);
            pingKeys.add(Button.builder(Component.literal(current ? "✔" + pingKey[1] : pingKey[1]), button -> {
                settings.pingKey = pingKey[0];
                settings.save();
                rebuildWidgets();
            }).bounds(0, 0, 64, 18).build());
        }
        settingRow(cx, y, cw, narrow, "핑 찍는 키", pingKeys);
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

        settingsBottom = y + 4;
    }

    private static String volumeLabel(int volume) {
        return volume == 0 ? "끔" : volume + "%";
    }

    private void initVoice(int cx, int cy, int cw) {
        boolean narrow = cw < 260;
        int rowH = narrow ? 34 : 22;
        int y = cy + 14;

        if (!isVoiceAvailable()) {
            // the tab stays so players know where voice settings live; without the mod only the status shows
            voiceStatus = "음성 채팅 연결 안 됨";
            voiceStatusY = y + 5;
            settingsLabels.add(new Object[] {"상태", cx, y + 5, TEXT});
            settingsLabels.add(new Object[] {"음성 채팅 모드(Simple Voice Chat)를 설치하면 여기서 마이크·소리를 설정할 수 있음", cx, y + rowH + 5, MUTED});
            settingsBottom = y + rowH * 2 + 4;
            return;
        }
        Boolean connected = VoiceChatBridge.connected();
        voiceStatus = connected == null ? null : connected ? "연결됨" : "연결 안 됨";
        voiceStatusY = y + 5;
        if (voiceStatus != null) {
            settingsLabels.add(new Object[] {"상태", cx, y + 5, TEXT});
            y += rowH;
        }

        if (Boolean.TRUE.equals(VoiceChatBridge.onboarding())) {
            // SVC keeps voice chat off until its first-run setup is done; the toggles below would do nothing.
            settingRow(cx, y, cw, narrow, "처음 한 번 마이크·스피커 설정이 필요함", List.of(Button.builder(Component.literal("처음 설정"), button -> {
                Screen screen = VoiceChatBridge.onboardingScreen(this);
                if (screen != null) {
                    minecraft.setScreenAndShow(screen);
                }
            }).bounds(0, 0, 60, 18).build()));
            settingsBottom = y + rowH + 4;
            return;
        }

        Boolean mic = VoiceChatBridge.micOn();
        if (mic != null) {
            settingRow(cx, y, cw, narrow, "마이크", List.of(voiceToggle(mic, VoiceChatBridge::setMicOn)));
            y += rowH;
        }
        var muteKey = PyundleKitClient.voiceMuteKey(minecraft);
        if (muteKey != null) {
            settingRow(cx, y, cw, narrow, "마이크 끄기 키", List.of(Button.builder(muteKey.getTranslatedKeyMessage(),
                button -> minecraft.setScreenAndShow(new net.minecraft.client.gui.screens.options.controls.KeyBindsScreen(this, minecraft.options)))
                .bounds(0, 0, 60, 18).build()));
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
        settingRow(cx, y, cw, narrow, "사람별 볼륨, 그룹 대화방", List.of(Button.builder(Component.literal("음성 채팅 화면"), button -> {
            Screen screen = VoiceChatBridge.mainScreen();
            if (screen != null) {
                minecraft.setScreenAndShow(screen);
            }
        }).bounds(0, 0, 70, 18).build()));
        y += rowH;
        settingsBottom = y + 4;
    }

    private Button voiceToggle(boolean on, java.util.function.Predicate<Boolean> setter) {
        return Button.builder(Component.literal(on ? "켬" : "끔"), button -> {
            setter.test(!on);
            rebuildWidgets();
        }).bounds(0, 0, 40, 18).build();
    }

    private int drawVoice(GuiGraphicsExtractor g, int x, int y, int w, String heading) {
        int bottom = drawSettingRows(g, heading, null, x, y, w);
        if (voiceStatus != null) {
            int dy = y - contentY();
            boolean on = "연결됨".equals(voiceStatus);
            int tx = x + w - ui.width(voiceStatus);
            g.text(ui, voiceStatus, tx, voiceStatusY + dy, on ? GREEN : MUTED, false);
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

    private static final int SUB_H = 16;
    private String settingsSub = "general";

    private boolean isVoiceAvailable() {
        return VoiceChatBridge.available() || Boolean.getBoolean("pyundlekit.test.voiceTab");
    }

    /** Settings with sub tabs: general, screen (HUD), alerts and voice (when voice chat is installed). */
    private int drawSettings(GuiGraphicsExtractor g, int x, int y, int w, int mouseX, int mouseY) {
        List<String[]> subs = new ArrayList<>(List.of(new String[] {"general", "일반"}, new String[] {"hud", "화면 표시"},
            new String[] {"alerts", "알림"}));
        subs.add(new String[] {"voice", "음성"});
        int sx = x;
        int sy = y + 13;
        for (String[] sub : subs) {
            int sw = ui.width(sub[1]) + 12;
            boolean on = sub[0].equals(settingsSub);
            boolean hover = inside(mouseX, mouseY, sx, sy, sw, 13) && dialog == null;
            g.text(ui, sub[1], sx + 6, sy + 2, on ? TEXT : hover ? 0xFFC9CFD6 : MUTED, false);
            if (on) {
                g.fill(sx, sy + 12, sx + sw, sy + 13, ACCENT);
            }
            hits.add(new Hit(sx, sy, sw, 13, event -> {
                settingsSub = sub[0];
                scroll = 0;
                rebuildWidgets();
            }));
            sx += sw + 2;
        }
        g.fill(x, sy + 13, x + w, sy + 14, 0x1AFFFFFF);
        if ("voice".equals(settingsSub)) {
            return drawVoice(g, x, y, w, "설정");
        }
        return drawSettingRows(g, "설정", "이 컴퓨터에만 저장됨", x, y, w);
    }

    private int drawSettingRows(GuiGraphicsExtractor g, String heading, String note, int x, int y, int w) {
        title(g, heading, x, y);
        if (note != null) {
            g.text(ui, note, x + ui.width(heading) + 8, y, DIM, false);
        }
        int dy = y - contentY();
        for (Object[] label : settingsLabels) {
            int lx = (int) label[1];
            int maxW = w - (lx - x);
            String text = (String) label[0];
            g.text(ui, fit(text, label[3].equals(MUTED) ? maxW : Math.max(40, w - 150)), lx, (int) label[2] + dy, (int) label[3], false);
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
        // header text: the menu font puts Oxanium digits and Noto Hangul on one baseline with the same
        // visual middle, so all three pieces share one y, centred on the 18 px bar by glyph height
        int hy = py + 6;
        g.text(ui, "편들 메뉴", px + 8, hy, TEXT, false);
        if (pw >= 200) {
            int vx = px + 8 + ui.width("편들 메뉴") + 6;
            String version = shortVersion();
            g.text(ui, version, vx, hy, DIM, false);
            String count = String.valueOf(data.online().size());
            int countX = vx + ui.width(version) + 6;
            g.text(ui, count, countX, hy, GREEN, false);
            g.text(ui, "명 접속 중", countX + ui.width(count), hy, GREEN, false);
        }
        boolean closeHover = inside(mouseX, mouseY, px + pw - 16, py + 3, 12, 12);
        g.fill(px + pw - 16, py + 3, px + pw - 4, py + 15, closeHover ? 0x40FFFFFF : 0x1AFFFFFF);
        g.centeredText(ui, "✕", px + pw - 10, py + 5, TEXT);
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
            g.fakeItem(item.icon(), 0, 0);
            g.pose().popMatrix();
            g.text(ui, fit(item.label(), tabW - 22), px + 9 + ICON + 2, ty + textDy, on ? 0xFFFFFFFF : 0xFFC9CFD6, false);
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
        hits.clear();
        dialogHits.clear();
        int bottom = switch (tab) {
            case "achievements" -> titlesPage ? drawTitles(g, cx, top, cw, mouseX, mouseY, cy, ch)
                : statsPage ? drawStatsPage(g, cx, top, cw) : rankingPage ? drawRanking(g, cx, top, cw)
                : drawAchievements(g, cx, top, cw, mouseX, mouseY, cy, ch);
            case "coords" -> drawWaypoints(g, cx, top, cw, mouseX, mouseY);
            case "trade" -> drawTrade(g, cx, top, cw, mouseX, mouseY);
            case "friends" -> drawFriends(g, cx, top, cw, mouseX, mouseY);
            case "party" -> drawParty(g, cx, top, cw, mouseX, mouseY);
            case "admin" -> drawAdmin(g, cx, top, cw);
            case "settings" -> drawSettings(g, cx, top, cw, mouseX, mouseY);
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
        drawDialog(g, mouseX, mouseY);
        contentHeight = bottom - top;
        if (pendingScroll >= 0) {
            scroll = pendingScroll;
            pendingScroll = -1;
        }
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
        g.text(ui, me.name(), x + 44, y + 7, TEXT, false);
        if (!me.profile().equals(me.name())) {
            g.text(ui, me.profile(), x + 48 + ui.width(me.name()), y + 7, DIM, false);
        }
        g.text(ui, me.world() + " · 플레이 " + playtime(me.playtimeMinutes()), x + 44, y + 18, MUTED, false);
        String unlocked = "업적 " + me.unlocked() + " / " + me.total();
        int unlockedX = x + w - 8 - ui.width(unlocked);
        bar(g, x + 44, y + 30, Math.max(20, unlockedX - 6 - (x + 44)), 3, me.total() == 0 ? 0 : (double) me.unlocked() / me.total(), ACCENT);
        g.text(ui, unlocked, unlockedX, y + 27, MUTED, false);
        String rank = me.rank() > 0 ? me.rank() + "위" : "-";
        MenuData.Title title = data.titles().current();
        if (title != null) {
            int titleX = x + 44 + ui.width(me.name()) + (me.profile().equals(me.name()) ? 7 : 4 + ui.width(me.profile()) + 7);
            int room = x + w - 8 - ui.width(rank) - 6 - titleX;
            if (room >= 24) {
                g.text(ui, fit(title.name(), room), titleX, y + 7, 0xFF000000 | title.color(), false);
            }
        }
        g.text(ui, rank, x + w - 8 - ui.width(rank), y + 7, GOLD, false);
        String score = number(me.score()) + "점";
        g.text(ui, score, x + w - 8 - ui.width(score), y + 18, TEXT, false);
        y += cardH + 6;

        y = drawRecentAlerts(g, x, y, w);
        // server intro, rules and update notes (the former intro tab)
        y = sectionGap(g, x, y, w);
        return drawIntroPage(g, x, y, w);
    }

    /** Notifications that ran out on screen; opening one takes it off the list. */
    private int drawRecentAlerts(GuiGraphicsExtractor g, int x, int y, int w) {
        List<Toasts.Toast> list = Toasts.recent();
        g.text(ui, "최근 알림", x, y, MUTED, false);
        g.text(ui, "· 열면 사라짐", x + ui.width("최근 알림") + 4, y, DIM, false);
        y += 12;
        if (list.isEmpty()) {
            g.text(ui, "남은 알림 없음", x, y, DIM, false);
            return y + 12;
        }
        long now = System.currentTimeMillis();
        for (Toasts.Toast toast : list) {
            int rowH = 18;
            card(g, x, y, w, rowH);
            ItemStack icon = Toasts.stack(toast.icon());
            if (!icon.isEmpty()) {
                g.item(icon, x + 2, y + 1);
            }
            String go = toast.keyLabel();
            int goW = ui.width(go) + 10;
            String ago = ago(now - toast.at());
            int agoX = x + w - 6 - goW - 6 - ui.width(ago);
            g.text(ui, fit(toast.title(), agoX - x - 26), x + 22, y + 5, TEXT, false);
            g.text(ui, ago, agoX, y + 5, DIM, false);
            int gx = x + w - 4 - goW;
            g.fill(gx, y + 3, gx + goW, y + rowH - 3, 0x26FFFFFF);
            g.text(ui, go, gx + 5, y + 5, TEXT, false);
            int rowY = y;
            hits.add(new Hit(x, rowY, w, rowH, event -> {
                Toasts.dropRecent(toast);
                toast.use();
            }));
            y += rowH + 3;
        }
        return y;
    }

    private int drawAchievements(GuiGraphicsExtractor g, int x, int y, int w, int mouseX, int mouseY, int clipTop, int clipH) {
        MenuData.Me me = data.me();
        g.text(ui, "업적", x, y, TEXT, false);
        g.text(ui, me.unlocked() + " / " + me.total(), x + ui.width("업적") + 6, y, MUTED, false);
        int rankX = x + w - smallButtonWidth(RANKING_BUTTON);
        smallButton(g, RANKING_BUTTON, rankX, y - 2, mouseX, mouseY);
        int statsX = rankX - 4 - smallButtonWidth(STATS_BUTTON);
        smallButton(g, STATS_BUTTON, statsX, y - 2, mouseX, mouseY);
        titleButton(g, x, y, w, x + ui.width("업적") + 6 + ui.width(me.unlocked() + " / " + me.total()) + 6, statsX - 4, mouseX, mouseY);
        y += 13;

        String[] filters = {"전체", "달성", "미달성"};
        int chipX = x;
        for (int i = 0; i < filters.length; i++) {
            int chipW = ui.width(filters[i]) + 10;
            g.fill(chipX, y, chipX + chipW, y + 12, i == achievementFilter ? 0x47FFFFFF : 0x1AFFFFFF);
            g.text(ui, filters[i], chipX + 5, y + 2, TEXT, false);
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
            if (!unlocked && achievement.hidden()) {
                // hidden and not yet done: a plain gray square, nothing about it shows
                g.fill(tx + 5, ty + 5, tx + 21, ty + 21, 0x595F676F);
            } else {
                icon(g, achievement, tx + 5, ty + 5, unlocked);
            }
            int textX = tx + 25;
            // names stay hidden until I have it myself
            String name = unlocked ? achievement.name() : "???";
            g.text(ui, fit(name, tileW - 29), textX, ty + 4, unlocked ? TEXT : LOCKED_TEXT, false);
            if (unlocked) {
                String status = achievement.first() || achievement.order() == 1 ? "최초 달성"
                    : achievement.order() > 0 ? achievement.order() + "등" : "달성";
                g.text(ui, status, textX, ty + 15, achievement.first() ? GOLD : GREEN, false);
            } else if (achievement.goal() > 0) {
                // counted ones: the count on line 2 and a very thin bar along the tile's bottom edge
                // small Oxanium digits, so the count reads as a hint next to the name
                Component prog = Component.literal(compact(Math.min(achievement.prog(), achievement.goal())) + "/" + compact(achievement.goal()))
                    .withStyle(style -> style.withFont(SMALL_DIGITS));
                g.text(ui, prog, textX, ty + 16, PROGRESS_TEXT, false);
                double ratio = Math.min(1, achievement.prog() / (double) achievement.goal());
                g.pose().pushMatrix();
                g.pose().scale(0.5F, 0.5F);
                int bx = tx * 2;
                int bw = tileW * 2;
                int by = (ty + tileH) * 2 - 3;
                g.fill(bx, by, bx + bw, by + 3, 0x14FFFFFF);
                g.fill(bx, by, bx + (int) Math.round(bw * ratio), by + 3, 0x996CC4FF);
                g.pose().popMatrix();
            }
            String points = number(achievement.points()) + "점";
            g.text(ui, points, tx + tileW - 4 - ui.width(points), ty + 15, unlocked ? POINTS_TEXT : LOCKED_TEXT, false);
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
            boolean done = hovered.state() == 2;
            lines.add(Component.literal(done ? hovered.name() : hovered.hidden() ? "숨겨진 업적" : "???").getVisualOrderText());
            if (done) {
                if (!hovered.desc().isEmpty()) {
                    lines.add(Component.literal(hovered.desc()).withColor(TEXT).getVisualOrderText());
                }
                lines.add(Component.literal(number(hovered.points()) + "점 획득" + (hovered.first() ? " (서버 최초 달성, 2배)" : ""))
                    .getVisualOrderText());
                String when = hovered.at() > 0 ? " · " + DATE.format(java.time.Instant.ofEpochMilli(hovered.at())) : "";
                String order = hovered.first() || hovered.order() == 1 ? "서버 최초 달성" : "서버 " + hovered.order() + "번째 달성";
                lines.add(Component.literal(order + when).withColor(GOLD).getVisualOrderText());
                if (!hovered.first() && !hovered.firstBy().isEmpty()) {
                    lines.add(Component.literal("최초 달성: " + hovered.firstBy()).withColor(MUTED).getVisualOrderText());
                }
            } else {
                String detail = hovered.hidden() ? "비공개 · " + number(hovered.points()) + "점"
                    : hovered.state() == 0 ? "달성 시 서버 최초(2배) · " + number(hovered.points()) + "점"
                    : number(hovered.points()) + "점";
                lines.add(Component.literal(detail).withColor(MUTED).getVisualOrderText());
            }
            g.setTooltipForNextFrame(lines, tipX, tipY);
        }
        int rows = (shown.size() + cols - 1) / cols;
        return y + rows * (tileH + gap);
    }

    /**
     * "칭호: (mine) ▸" left of the stats button. Too little room there: without my title, then on the filter row.
     */
    private void titleButton(GuiGraphicsExtractor g, int x, int y, int w, int left, int right, int mouseX, int mouseY) {
        MenuData.Title mine = data.titles().current();
        String head = mine == null ? "칭호" : "칭호: ";
        String name = mine == null ? "" : mine.name();
        int bw = smallButtonWidth(head + name + " ▸");
        if (mine != null && right - left < bw) {
            head = "칭호";
            name = "";
            bw = smallButtonWidth(head + " ▸");
        }
        int bx = right - bw;
        int by = y - 2;
        if (bx < left) {
            bx = x + w - bw;
            by = y + 13;
        }
        g.fill(bx, by, bx + bw, by + 12, inside(mouseX, mouseY, bx, by, bw, 12) ? 0x47FFFFFF : 0x24FFFFFF);
        g.text(ui, head, bx + 5, by + 2, TEXT, false);
        if (!name.isEmpty()) {
            g.text(ui, name, bx + 5 + ui.width(head), by + 2, 0xFF000000 | mine.color(), false);
        }
        g.text(ui, "▸", bx + bw - 5 - ui.width("▸"), by + 2, TEXT, false);
        hits.add(new Hit(bx, by, bw, 12, event -> {
            titlesPage = true;
            scroll = 0;
        }));
    }

    /** Titles page: mine in their colours, one click wears it; the rest are "???" without a hint. */
    private int drawTitles(GuiGraphicsExtractor g, int x, int y, int w, int mouseX, int mouseY, int clipTop, int clipH) {
        MenuData.Titles titles = data.titles();
        MenuData.Title mine = titles.current();
        smallButton(g, BACK_BUTTON, x, y - 2, mouseX, mouseY);
        int titleX = x + smallButtonWidth(BACK_BUTTON) + 6;
        g.text(ui, "칭호", titleX, y, TEXT, false);
        if (mine == null) {
            g.text(ui, "칭호 없음", x + w - ui.width("칭호 없음"), y, DIM, false);
        } else {
            int nameX = x + w - ui.width(mine.name());
            g.text(ui, mine.name(), nameX, y, 0xFF000000 | mine.color(), false);
            if (nameX - 5 - ui.width("지금") > titleX + ui.width("칭호") + 6) {
                g.text(ui, "지금", nameX - 5 - ui.width("지금"), y, MUTED, false);
            }
        }
        y += 15;

        int cols = Math.max(2, w / 100);
        int gap = 4;
        int tileW = (w - gap * (cols - 1)) / cols;
        int tileH = 20;
        Component using = Component.literal("사용 중").withStyle(style -> style.withFont(SMALL_TEXT));
        int cells = 1 + Math.max(titles.total(), titles.list().size());
        MenuData.Title hovered = null;
        for (int i = 0; i < cells; i++) {
            int tx = x + (i % cols) * (tileW + gap);
            int ty = y + (i / cols) * (tileH + gap);
            if (ty + tileH < clipTop || ty > clipTop + clipH) {
                continue;
            }
            MenuData.Title title = i > 0 && i <= titles.list().size() ? titles.list().get(i - 1) : null;
            boolean locked = i > titles.list().size();
            boolean on = !locked && title == mine;
            boolean hover = !locked && inside(mouseX, mouseY, tx, ty, tileW, tileH) && mouseY >= clipTop && mouseY < clipTop + clipH;
            int color = title == null ? MUTED : 0xFF000000 | title.color();
            g.fill(tx, ty, tx + tileW, ty + tileH, locked ? 0x0DFFFFFF : hover ? 0x38FFFFFF : 0x1FFFFFFF);
            g.fill(tx, ty, tx + 2, ty + tileH, locked ? 0x33FFFFFF : color);
            int room = tileW - 12;
            if (on) {
                g.outline(tx, ty, tileW, tileH, 0xCCFFCF4D);
                room -= ui.width(using) + 6;
                g.text(ui, using, tx + tileW - 6 - ui.width(using), ty + 6, GOLD, false);
            }
            g.text(ui, locked ? "???" : fit(title == null ? "칭호 없음" : title.name(), room), tx + 8, ty + 6, locked ? LOCKED_TEXT : color, false);
            if (!locked) {
                hits.add(new Hit(tx, ty, tileW, tileH, event -> wearTitle(title == null ? "" : title.id())));
            }
            if (hover) {
                hovered = title;
            }
        }
        if (hovered != null) {
            g.setTooltipForNextFrame(ui, Component.literal("\"" + hovered.from() + "\" 업적 달성"), mouseX, mouseY);
        }
        return y + (cells + cols - 1) / cols * (tileH + gap);
    }

    /** The server checks that I own it and answers with a fresh menu. */
    private static void wearTitle(String id) {
        JsonObject message = new JsonObject();
        message.addProperty("t", "title");
        message.addProperty("id", id);
        PyundleKitClient.send(message);
    }

    /** Ranking page: every member by points, then unlocked count; my row is highlighted. */
    private int drawRanking(GuiGraphicsExtractor g, int x, int y, int w) {
        smallButton(g, BACK_BUTTON, x, y - 2, -1, -1);
        int titleX = x + smallButtonWidth(BACK_BUTTON) + 6;
        g.text(ui, "업적 랭킹", titleX, y, TEXT, false);
        g.text(ui, "멤버 " + data.ranking().size() + "명", titleX + ui.width("업적 랭킹") + 6, y, MUTED, false);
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
            g.text(ui, rank, x + 28 - ui.width(rank), y + 4, rankColor, false);
            face(g, entry.uuid(), x + 33, y + 3, 10);
            String score = number(entry.score()) + "점";
            String count = "업적 " + entry.unlocked() + "개";
            int scoreX = x + w - 6 - ui.width(score);
            int countX = scoreX - 10 - ui.width(count);
            g.text(ui, fit(entry.name(), countX - (x + 48) - 4), x + 48, y + 4, mine ? GOLD : TEXT, false);
            g.text(ui, count, countX, y + 4, MUTED, false);
            g.text(ui, score, scoreX, y + 4, TEXT, false);
            y += rowH;
        }
        if (data.ranking().isEmpty()) {
            g.text(ui, "아직 랭킹이 없습니다.", x, y, MUTED, false);
            y += 12;
        }
        return y;
    }

    private int smallButtonWidth(String label) {
        return ui.width(label) + 10;
    }

    private void smallButton(GuiGraphicsExtractor g, String label, int x, int y, int mouseX, int mouseY) {
        int bw = smallButtonWidth(label);
        boolean hover = inside(mouseX, mouseY, x, y, bw, 12);
        g.fill(x, y, x + bw, y + 12, hover ? 0x47FFFFFF : 0x24FFFFFF);
        g.text(ui, label, x + 5, y + 2, TEXT, false);
    }

    /** Stats sub page of the achievements tab, with the same back button as the ranking page. */
    private int drawStatsPage(GuiGraphicsExtractor g, int x, int y, int w) {
        smallButton(g, BACK_BUTTON, x, y - 2, -1, -1);
        g.text(ui, "내 통계", x + smallButtonWidth(BACK_BUTTON) + 6, y, TEXT, false);
        return drawStats(g, x, y + 15, w);
    }

    private int drawStats(GuiGraphicsExtractor g, int x, int y, int w) {
        int cols = w >= 300 ? 4 : w >= 200 ? 3 : 2;
        int gap = 4;
        int cardW = (w - gap * (cols - 1)) / cols;
        int cardH = 26;
        List<MenuData.Card> cards = data.statCards();
        for (int i = 0; i < cards.size(); i++) {
            int cx = x + (i % cols) * (cardW + gap);
            int cy = y + (i / cols) * (cardH + gap);
            card(g, cx, cy, cardW, cardH);
            g.text(ui, cards.get(i).label(), cx + 5, cy + 4, MUTED, false);
            g.text(ui, fit(cards.get(i).value(), cardW - 10), cx + 5, cy + 15, TEXT, false);
        }
        y += ((cards.size() + cols - 1) / cols) * (cardH + gap) + 2;

        int chartH = 70;
        card(g, x, y, w, chartH);
        g.text(ui, "최근 7일 플레이 시간", x + 6, y + 5, MUTED, false);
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
            g.centeredText(ui, day.day(), bx, baseY + 3, MUTED);
            if (day.minutes() > 0) {
                g.centeredText(ui, hours(day.minutes()), bx, baseY - bh - 10, TEXT);
            }
        }
        return y + chartH;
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
                lines.addAll(ui.split(Component.literal("· " + line), w - 12));
            }
            int h = 18 + lines.size() * 11;
            card(g, x, y, w, h);
            g.text(ui, update.version(), x + 6, y + 5, ACCENT, false);
            int ly = y + 17;
            for (FormattedCharSequence line : lines) {
                g.text(ui, line, x + 6, ly, TEXT, false);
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
            wrapped.addAll(ui.split(Component.literal(prefix + lines.get(i)), w - 12));
        }
        int h = 10 + wrapped.size() * 12;
        card(g, x, y, w, h);
        int ly = y + 6;
        for (FormattedCharSequence line : wrapped) {
            g.text(ui, line, x + 6, ly, TEXT, false);
            ly += 12;
        }
        return y + h;
    }

    private int drawAdmin(GuiGraphicsExtractor g, int x, int y, int w) {
        if (!data.admin()) {
            return title(g, "관리자 전용입니다.", x, y);
        }
        y = title(g, "관리자", x, y);
        g.text(ui, "공지 보내기", x, y + 2, MUTED, false);
        g.text(ui, "난이도", x, y + 48, MUTED, false);
        g.text(ui, "내보내기", x, y + 94, MUTED, false);
        if (others().isEmpty()) {
            g.text(ui, "지금 접속한 다른 사람이 없습니다.", x, y + 108, DIM, false);
        }
        return y + 140;
    }

    // ---------------------------------------------------------------- 0.4.0 friends, coordinates, trade
    // Layout follows the confirmed join + trade mock (private Artifact "합류 + 거래 최종 시안").

    private record Hit(int x, int y, int w, int h, java.util.function.Consumer<MouseButtonEvent> action) {
    }

    private static final int RED = 0xFFFF8A8A;
    private static final int ROW_H = 22;
    /** Clickable areas drawn this frame: content (scrolls), dialog (on top), mouse wheel in dialogs. */
    private final List<Hit> hits = new ArrayList<>();
    private final List<Hit> dialogHits = new ArrayList<>();
    /** Open dialog: buy:<id>, send:<waypoint id>, unfriend:<uuid>, delete:<id>, wpdel:<id>. */
    private String dialog;
    private String tradeView = "market";
    private EditBox searchBox;
    private String searchDraft = "";
    private EditBox nameBox;

    private void initWaypoints(int cx, int cy, int cw) {
        for (int i = 0; i < 3; i++) {
            int n = i;
            EditBox box = new EditBox(ui, cx + PLACE_X[i] + 9, cy + 30, PLACE_W[i], 16, Component.literal("XYZ".substring(i, i + 1)));
            box.setMaxLength(12);
            box.setTextShadow(false);
            box.setValue(placeDraft[i]);
            box.setResponder(value -> placeDraft[n] = value);
            box.visible = dialog == null;
            placeBoxes[i] = box;
            addRenderableWidget(box);
            scrollingWidgets.put(box, cy + 30);
        }
        boolean wide = saveCardHeight(cw) == 38;
        int left = wide ? NAME_X : PLACE_X[0];
        int nameY = wide ? cy + 30 : cy + 50;
        nameBox = new ComposingBox(ui, cx + left, nameY, cw - left - buttonWidth("저장") - 10, 16, Component.literal("이름"));
        nameBox.setMaxLength(24);
        nameBox.setTextShadow(false);
        nameBox.setHint(Component.literal("이름 (비우면 새 좌표 N)"));
        nameBox.visible = dialog == null;
        addRenderableWidget(nameBox);
        scrollingWidgets.put(nameBox, nameY);
    }

    private void initTrade(int cx, int cy, int cw) {
        searchBox = null;
        if ("market".equals(tradeView)) {
            searchBox = new ComposingBox(ui, cx, cy + 32, Math.max(60, cw - 76), 16, Component.literal("검색"));
            searchBox.setHint(Component.literal("물건 이름 검색"));
            searchBox.setValue(searchDraft);
            searchBox.setResponder(value -> searchDraft = value);
            searchBox.visible = dialog == null;
            addRenderableWidget(searchBox);
            scrollingWidgets.put(searchBox, cy + 32);
        }
    }

    // ----- shared bits

    /** A flat button; returns its width. Disabled buttons are drawn dim and do nothing. */
    private int button(GuiGraphicsExtractor g, String label, int x, int y, int mouseX, int mouseY, boolean enabled, int color,
                       boolean inDialog, Runnable action) {
        int bw = ui.width(label) + 10;
        boolean hover = enabled && inside(mouseX, mouseY, x, y, bw, 14) && (inDialog || dialog == null);
        g.fill(x, y, x + bw, y + 14, !enabled ? 0x12FFFFFF : hover ? 0x47FFFFFF : 0x26FFFFFF);
        if (color != 0 && enabled) {
            g.outline(x, y, bw, 14, color);
        }
        g.text(ui, label, x + 5, y + 3, enabled ? (color == 0 ? TEXT : color) : DIM, false);
        if (enabled) {
            (inDialog ? dialogHits : hits).add(new Hit(x, y, bw, 14, event -> action.run()));
        }
        return bw;
    }

    private int buttonWidth(String label) {
        return ui.width(label) + 10;
    }

    /** Right-aligned row of buttons ending at right; returns the left edge. */
    private int buttonsRight(GuiGraphicsExtractor g, int right, int y, int mouseX, int mouseY, Object... specs) {
        int total = 0;
        for (int i = 0; i < specs.length; i += 4) {
            total += buttonWidth((String) specs[i]) + 3;
        }
        int x = right - total + 3;
        int left = x;
        for (int i = 0; i < specs.length; i += 4) {
            x += button(g, (String) specs[i], x, y, mouseX, mouseY, (Boolean) specs[i + 1], (Integer) specs[i + 2], false, (Runnable) specs[i + 3]) + 3;
        }
        return left;
    }

    private static void sendAction(String type, String action, String key, Object value, String refresh) {
        JsonObject message = new JsonObject();
        message.addProperty("t", type);
        if (action != null) {
            message.addProperty("a", action);
        }
        if (key != null) {
            if (value instanceof Number number) {
                message.addProperty(key, number);
            } else if (value instanceof Boolean bool) {
                message.addProperty(key, bool);
            } else if (value != null) {
                message.addProperty(key, value.toString());
            }
        }
        if (refresh != null) {
            message.addProperty("refresh", refresh);
        }
        PyundleKitClient.send(message);
    }

    /** "평판 +3" box sized for "평판 -999"; beyond that 999+. */
    private int repBox(GuiGraphicsExtractor g, int rep, int x, int y) {
        int bw = ui.width("평판 -999") + 8;
        String value = rep > 999 ? "999+" : rep < -999 ? "-999+" : (rep > 0 ? "+" : "") + rep;
        g.fill(x, y, x + bw, y + 14, rep > 0 ? 0x267EE08F : rep < 0 ? 0x26FF8A8A : 0x1AFFFFFF);
        g.text(ui, "평판", x + 4, y + 3, MUTED, false);
        g.text(ui, value, x + bw - 4 - ui.width(value), y + 3, rep > 0 ? GREEN : rep < 0 ? RED : TEXT, false);
        return bw;
    }

    private static final String[] THUMB = {
        "...##...", "...##...", "..###...", "##.#####", "##.#####", "##.####.", "##.####."
    };

    private void thumb(GuiGraphicsExtractor g, int x, int y, boolean up, int color) {
        for (int row = 0; row < THUMB.length; row++) {
            String line = THUMB[up ? row : THUMB.length - 1 - row];
            for (int col = 0; col < line.length(); col++) {
                if (line.charAt(col) == '#') {
                    g.fill(x + col, y + row, x + col + 1, y + row + 1, color);
                }
            }
        }
    }

    /** 👍 and 👎 buttons: one vote per person a day, and at most three 👎 a day. */
    private int voteButtons(GuiGraphicsExtractor g, MenuData.Person person, int x, int y, int mouseX, int mouseY) {
        for (int i = 0; i < 2; i++) {
            boolean up = i == 0;
            boolean can = person.voteAt() == 0 && (up || data.social().dislikesLeft() > 0);
            int bx = x + i * 15;
            boolean hover = inside(mouseX, mouseY, bx, y, 14, 14) && dialog == null;
            g.fill(bx, y, bx + 14, y + 14, !can ? 0x12FFFFFF : hover ? 0x47FFFFFF : 0x26FFFFFF);
            thumb(g, bx + 3, y + 3, up, !can ? DIM : up ? GREEN : RED);
            if (can) {
                hits.add(new Hit(bx, y, 14, 14, event -> sendVote(person.uuid(), up)));
            } else if (hover) {
                String why = person.voteAt() > 0 ? "같은 사람은 하루에 한 번 · 내일 다시"
                    : "싫어요는 하루 3번까지 · 내일 다시";
                g.setTooltipForNextFrame(ui, Component.literal(why), mouseX, mouseY);
            }
        }
        return 29;
    }

    private void sendVote(String uuid, boolean up) {
        JsonObject message = new JsonObject();
        message.addProperty("t", "vote");
        message.addProperty("target", uuid);
        message.addProperty("v", up ? 1 : -1);
        message.addProperty("refresh", "friends");
        PyundleKitClient.send(message);
    }

    private void friendAction(String action, String uuid) {
        sendAction("friend", action, "target", uuid, "friends");
    }

    private static final java.time.format.DateTimeFormatter DAY =
        java.time.format.DateTimeFormatter.ofPattern("MM.dd").withZone(java.time.ZoneId.of("Asia/Seoul"));

    /** Coordinates as numbers only, Y in gray. Returns the end x. */
    private int coords(GuiGraphicsExtractor g, int x, int y, int bx, int by, int bz, int color) {
        String sx = number(bx);
        String sy = String.valueOf(by);
        String sz = number(bz);
        g.text(ui, sx, x, y, color, false);
        x += ui.width(sx) + 5;
        g.text(ui, sy, x, y, DIM, false);
        x += ui.width(sy) + 5;
        g.text(ui, sz, x, y, color, false);
        return x + ui.width(sz);
    }

    // ----- party tab (#36 arena mock round 2: one list, members, then received invites, then friends to invite)

    private void partyAction(String action, String uuid) {
        sendAction("party", action, "target", uuid, "party");
    }

    private int drawParty(GuiGraphicsExtractor g, int x, int y, int w, int mouseX, int mouseY) {
        MenuData.Party party = data.social().party();
        String me = minecraft.player == null ? "" : minecraft.player.getUUID().toString();
        boolean none = "none".equals(party.role());
        boolean leader = "leader".equals(party.role());
        g.text(ui, "파티", x, y, TEXT, false);
        int hx = x + ui.width("파티") + 6;
        if (none) {
            g.text(ui, "없음", hx, y, MUTED, false);
            rightText(g, "친구를 초대하면 내가 파티장이 됩니다", x + w, y, DIM);
        } else {
            String count = party.members().size() + "명";
            g.text(ui, count, hx, y, MUTED, false);
            g.text(ui, "· " + party.max() + "명까지", hx + ui.width(count) + 4, y, DIM, false);
            buttonsRight(g, x + w, y - 3, mouseX, mouseY, "나가기", true, RED, (Runnable) () -> partyAction("leave", me));
        }
        y += 14;

        for (MenuData.PartyRow row : party.members()) {
            boolean self = row.uuid().equals(me);
            int left = x + w - 4;
            if (leader && !self) {
                left = buttonsRight(g, x + w - 4, y + 3, mouseX, mouseY,
                    "파티장 넘기기", row.online(), 0, (Runnable) () -> partyAction("promote", row.uuid()),
                    "내보내기", true, 0, (Runnable) () -> partyAction("kick", row.uuid()));
            }
            partyRow(g, x, y, w, left, row, self ? row.name() + " (나)" : row.name(), row.leader(),
                row.online() ? "접속 중" : "접속 안 함");
            y += ROW_H;
        }
        if (!party.invites().isEmpty()) {
            y += 2;
            g.text(ui, "받은 초대", x, y, GOLD, false);
            y += 12;
            for (MenuData.PartyRow row : party.invites()) {
                int left = buttonsRight(g, x + w - 4, y + 3, mouseX, mouseY,
                    "수락", true, GREEN, (Runnable) () -> partyAction("accept", row.uuid()),
                    "거절", true, RED, (Runnable) () -> partyAction("decline", row.uuid()));
                left = rightText(g, row.left() + "초", left - 4, y + 6, MUTED);
                partyRow(g, x, y, w, left, row, row.name(), false, "님의 파티 · " + Math.max(1, row.size()) + "명");
                y += ROW_H;
            }
        }
        if ("member".equals(party.role())) {
            y += 2;
            g.text(ui, "파티장만 초대·내보내기를 할 수 있습니다.", x, y, DIM, false);
            y += 14;
        } else {
            y += 4;
            g.text(ui, "초대할 친구", x, y, TEXT, false);
            g.text(ui, party.friends().size() + "명", x + ui.width("초대할 친구") + 6, y, MUTED, false);
            y += 14;
            if (party.friends().isEmpty()) {
                g.text(ui, "초대할 친구가 없습니다. 친구 탭에서 친구를 먼저 맺어 보세요.", x, y, DIM, false);
                y += 14;
            }
            for (MenuData.PartyRow row : party.friends()) {
                int left;
                if (row.invited() > 0) {
                    left = rightText(g, "초대함 · " + row.invited() + "초", x + w - 6, y + 6, MUTED);
                } else if (row.busy()) {
                    left = buttonsRight(g, x + w - 4, y + 3, mouseX, mouseY, "다른 파티", false, 0, (Runnable) () -> { });
                } else if (!row.online()) {
                    left = buttonsRight(g, x + w - 4, y + 3, mouseX, mouseY, "접속 안 함", false, 0, (Runnable) () -> { });
                } else {
                    left = buttonsRight(g, x + w - 4, y + 3, mouseX, mouseY,
                        "초대", true, GREEN, (Runnable) () -> partyAction("invite", row.uuid()));
                }
                partyRow(g, x, y, w, left, row, row.name(), false, row.online() ? "친구 · 접속 중" : "친구 · 접속 안 함");
                y += ROW_H;
            }
        }
        y += 6;
        for (FormattedCharSequence line : ui.split(Component.literal(
            "파티장이 보스 인장을 우클릭하면 파티원 모두가 준비를 누른 뒤 5초 뒤 함께 아레나로 갑니다. 파티장이 게임을 나가면 다음 사람이 파티장이 됩니다."), w)) {
            g.text(ui, line, x, y, DIM, false);
            y += 11;
        }
        return y;
    }

    /** A party tab row: dot, face, name, the leader mark and a gray status up to left. */
    private void partyRow(GuiGraphicsExtractor g, int x, int y, int w, int left, MenuData.PartyRow row, String name,
                          boolean crown, String status) {
        card(g, x, y, w, ROW_H - 2);
        int ty = y + 6;
        g.fill(x + 4, y + 8, x + 8, y + 12, row.online() ? GREEN : DIM);
        face(g, row.uuid(), x + 11, y + 5, 10);
        int nx = x + 24;
        String shown = fit(name, Math.max(30, Math.min(110, left - nx - 60)));
        g.text(ui, shown, nx, ty, row.online() || crown ? TEXT : DIM, false);
        nx += ui.width(shown) + 5;
        if (crown) {
            g.text(ui, "파티장", nx, ty, GOLD, false);
            nx += ui.width("파티장") + 6;
        }
        if (left - nx > 20) {
            g.text(ui, fit(status, left - nx - 4), nx, ty, DIM, false);
        }
    }

    // ----- friends tab

    private int drawFriends(GuiGraphicsExtractor g, int x, int y, int w, int mouseX, int mouseY) {
        MenuData.Social social = data.social();
        g.text(ui, "친구", x, y, TEXT, false);
        g.text(ui, social.friends().size() + "명", x + ui.width("친구") + 6, y, MUTED, false);
        String votes = "오늘 남은 싫어요 " + social.dislikesLeft();
        g.text(ui, votes, x + w - ui.width(votes), y, MUTED, false);
        y += 14;
        if (social.friends().isEmpty()) {
            g.text(ui, "아직 친구가 없습니다. 만난 사람에게 친구 추가 요청을 보내 보세요.", x, y, DIM, false);
            y += 14;
        }
        for (MenuData.Person person : social.friends()) {
            y = personRow(g, person, true, x, y, w, mouseX, mouseY);
        }
        y += 6;
        g.text(ui, "만난 사람", x, y, MUTED, false);
        g.text(ui, social.met().size() + "명", x + ui.width("만난 사람") + 6, y, DIM, false);
        y += 13;
        if (social.met().isEmpty()) {
            g.text(ui, "10칸 안에서 다른 사람을 만나면 여기에 생깁니다.", x, y, DIM, false);
            y += 14;
        }
        for (MenuData.Person person : social.met()) {
            y = personRow(g, person, false, x, y, w, mouseX, mouseY);
        }
        y += 4;
        for (FormattedCharSequence line : ui.split(Component.literal(
            "친구를 끊어도 만난 사람으로 남고 서로 위치 표시·좌표 보내기가 바로 멈춥니다. 평판은 서버가 막지 않고 보여 주기만 합니다."), w)) {
            g.text(ui, line, x, y, DIM, false);
            y += 11;
        }
        return y;
    }

    private int personRow(GuiGraphicsExtractor g, MenuData.Person person, boolean friend, int x, int y, int w, int mouseX, int mouseY) {
        card(g, x, y, w, ROW_H - 2);
        int ty = y + 6;
        g.fill(x + 4, y + 8, x + 8, y + 12, person.online() ? GREEN : DIM);
        face(g, person.uuid(), x + 11, y + 5, 10);
        int nameW = Math.min(64, Math.max(30, w / 6));
        g.text(ui, fit(person.name(), nameW), x + 24, ty, TEXT, false);
        int cx = x + 24 + nameW + 4;
        cx += repBox(g, person.rep(), cx, y + 3) + 3;
        cx += voteButtons(g, person, cx, y + 3, mouseX, mouseY) + 4;

        int left;
        if (friend) {
            left = buttonsRight(g, x + w - 4, y + 3, mouseX, mouseY,
                person.hide() ? "위치 숨김" : "위치 보임", true, person.hide() ? DIM : 0,
                (Runnable) () -> sendAction("hide", null, "target", person.uuid(), null, !person.hide()),
                "끊기", true, 0, (Runnable) () -> openDialog("unfriend:" + person.uuid()));
        } else {
            left = switch (person.req()) {
                case "in" -> buttonsRight(g, x + w - 4, y + 3, mouseX, mouseY,
                    "수락", true, GREEN, (Runnable) () -> friendAction("accept", person.uuid()),
                    "거절", true, RED, (Runnable) () -> friendAction("deny", person.uuid()));
                case "out" -> rightText(g, "요청 보냄 · 대기", x + w - 6, ty, MUTED);
                case "denied" -> rightText(g, "거절됨 · 내일 다시 요청 가능", x + w - 6, ty, DIM);
                default -> buttonsRight(g, x + w - 4, y + 3, mouseX, mouseY,
                    "친구 추가 요청", true, 0, (Runnable) () -> friendAction("request", person.uuid()));
            };
            if ("in".equals(person.req())) {
                left = rightText(g, "요청 받음", left - 4, ty, GOLD);
            }
        }
        String status;
        if (friend) {
            status = person.online() ? "접속 중 · " + person.world()
                : person.lastSeen() > 0 ? ago(System.currentTimeMillis() - person.lastSeen()) + " 접속" : "접속 안 함";
        } else {
            status = person.met() > 0 ? DAY.format(java.time.Instant.ofEpochMilli(person.met())) + " 처음 만남" : "";
        }
        if (left - cx > 20) {
            g.text(ui, fit(status, left - cx - 4), cx, ty, DIM, false);
        }
        return y + ROW_H;
    }

    private int rightText(GuiGraphicsExtractor g, String text, int right, int y, int color) {
        int x = right - ui.width(text);
        g.text(ui, text, x, y, color, false);
        return x;
    }

    private void sendAction(String type, String action, String key, Object value, String refresh, boolean flag) {
        JsonObject message = new JsonObject();
        message.addProperty("t", type);
        if (action != null) {
            message.addProperty("a", action);
        }
        message.addProperty(key, value.toString());
        message.addProperty("hide", flag);
        message.addProperty("refresh", "friends");
        PyundleKitClient.send(message);
    }

    // ----- coordinates tab

    private int drawWaypoints(GuiGraphicsExtractor g, int x, int y, int w, int mouseX, int mouseY) {
        MenuData.Social social = data.social();
        g.text(ui, "좌표 저장", x, y, TEXT, false);
        g.text(ui, social.waypoints().size() + " / " + social.waypointMax() + " · 서버에 저장", x + ui.width("좌표 저장") + 6, y, MUTED, false);
        y += 14;

        // the place to save: where I stand, or typed over it
        followPlayer();
        int cardH = saveCardHeight(w);
        card(g, x, y, w, cardH);
        String wrong = placeError();
        g.text(ui, "저장할 위치", x + 6, y + 4, MUTED, false);
        g.text(ui, wrong != null ? wrong : placeAt == null ? "오버월드 좌표를 적어 주세요" : placeTyped() ? "직접 적은 위치" : "지금 내 위치",
            x + 6 + ui.width("저장할 위치") + 6, y + 4, wrong != null ? RED : DIM, false);
        for (int i = 0; i < 3; i++) {
            g.text(ui, "XYZ".substring(i, i + 1), x + PLACE_X[i], y + 20, MUTED, false);
            if (placeBoxes[i] != null && placeBoxes[i].visible && !placeDraft[i].isBlank() && placeWrong(i)) {
                g.outline(placeBoxes[i].getX() - 1, placeBoxes[i].getY() - 1, placeBoxes[i].getWidth() + 2, placeBoxes[i].getHeight() + 2, RED);
            }
        }
        if (placeAt != null && placeTyped()) {
            button(g, "내 위치로", x + PLACE_X[2] + 58, y + 17, mouseX, mouseY, true, 0, false, () -> fillPlace(placeAt));
        }
        button(g, "저장", x + w - 6 - buttonWidth("저장"), y + cardH - 21, mouseX, mouseY, canSavePlace(), 0, false, this::savePlace);
        y += cardH + 6;

        int widest = 0;
        for (MenuData.Waypoint point : social.waypoints()) {
            widest = Math.max(widest, coordsWidth(point.x(), point.y(), point.z()));
        }
        for (MenuData.Death death : social.deaths()) {
            widest = Math.max(widest, coordsWidth(death.x(), death.y(), death.z()));
        }
        if (!social.deaths().isEmpty()) {
            g.text(ui, "사망 지점", x, y, MUTED, false);
            y += 12;
            for (MenuData.Death death : social.deaths()) {
                int left = death.left();
                int items = death.items();
                // what the server says twice a second is newer than the menu
                for (SocialHud.Death live : SocialHud.deaths()) {
                    if (live.id() == death.id()) {
                        left = live.left();
                        items = live.items();
                    }
                }
                y = placeRow(g, x, y, w, widest, mouseX, mouseY, -death.id(), "아이템 " + items + "개 · " + SocialHud.clock(left), SocialHud.DEATH_COLOR,
                    death.x(), death.y(), death.z(), death.here() ? "" : death.world(), death.shown(), SocialHud.DEATH_COLOR);
            }
            y += 3;
        }

        g.text(ui, "저장한 좌표", x, y, MUTED, false);
        y += 12;
        if (social.waypoints().isEmpty()) {
            g.text(ui, "아직 저장한 좌표가 없습니다.", x, y, DIM, false);
            y += 14;
        }
        for (MenuData.Waypoint point : social.waypoints()) {
            y = placeRow(g, x, y, w, widest, mouseX, mouseY, point.id(), point.name(), TEXT, point.x(), point.y(), point.z(), "", point.shown(), SocialHud.SHOWN_COLOR);
        }
        boolean full = social.waypoints().size() >= social.waypointMax();

        if (!social.received().isEmpty()) {
            y += 4;
            g.text(ui, "받은 좌표", x, y, MUTED, false);
            y += 12;
            for (MenuData.Waypoint point : social.received()) {
                card(g, x, y, w, ROW_H - 2);
                int left = buttonsRight(g, x + w - 4, y + 3, mouseX, mouseY,
                    "받기", !full, GREEN, (Runnable) () -> sendAction("wp", "accept", "id", point.id(), "coords"),
                    "버리기", true, 0, (Runnable) () -> sendAction("wp", "discard", "id", point.id(), "coords"));
                String label = point.from() + " · " + point.name();
                int nameW = Math.max(40, Math.min(150, left - x - 140));
                g.text(ui, fit(label, nameW), x + 6, y + 6, TEXT, false);
                coords(g, x + 10 + nameW, y + 6, point.x(), point.y(), point.z(), MUTED);
                y += ROW_H;
            }
        }
        y += 4;
        g.text(ui, fit("친구에게만 보낼 수 있음. 네더·엔드 좌표는 저장·보내기 안 됨.", w), x, y, DIM, false);
        return y + 12;
    }

    /** One coordinate with its switches; a place of death has its number below zero and nothing to send or delete. */
    private int placeRow(GuiGraphicsExtractor g, int x, int y, int w, int widest, int mouseX, int mouseY, long id, String name, int nameColor,
                         int bx, int by, int bz, String world, boolean shown, int shownColor) {
        boolean guiding = data.social().nav() == id;
        int icons = 2 * ICON_W + 3;
        int right = x + w - 4 - icons - 7;
        int guideX = right - switchWidth("안내");
        int showX = guideX - 7 - switchWidth("표시");
        // too narrow for the name (all of it for a place of death: the time left is at its end) and the numbers side by side:
        // the numbers go under the name
        boolean tight = showX - x - 14 - widest < (id < 0 ? ui.width(name) : 44);
        int rowH = tight ? ROW_H + 10 : ROW_H;
        card(g, x, y, w, rowH - 2);
        if (guiding) {
            g.outline(x, y, w, rowH - 2, RED);
        }
        int nameW = tight ? showX - x - 12 : Math.min(110, showX - x - 14 - widest);
        g.text(ui, fit(name, nameW), x + 6, y + 6, nameColor, false);
        int end = coords(g, tight ? x + 6 : x + 10 + nameW, tight ? y + 17 : y + 6, bx, by, bz, MUTED);
        if (!world.isEmpty() && end + 6 + ui.width(world) < (tight ? x + w : showX)) {
            g.text(ui, world, end + 6, tight ? y + 17 : y + 6, DIM, false);
        }
        // the guide shows the place anyway: its switch rests meanwhile and keeps its setting
        toggleSwitch(g, "표시", showX, y + 2, shown, !guiding, shownColor, mouseX, mouseY, () -> showPlace(id, !shown));
        toggleSwitch(g, "안내", guideX, y + 2, guiding, true, RED, mouseX, mouseY, () -> sendAction("wp", "nav", "id", guiding ? 0L : id, "coords"));
        if (id > 0) {
            boolean friends = !data.social().friends().isEmpty();
            iconButton(g, SEND_ICON, 15, friends ? "친구에게 보내기" : "보낼 친구가 없음", x + w - 4 - icons, y + 2, mouseX, mouseY, friends, () -> openDialog("send:" + id));
            iconButton(g, DELETE_ICON, 18, "지우기", x + w - 4 - ICON_W, y + 2, mouseX, mouseY, true, () -> openDialog("wpdel:" + id));
        }
        return y + rowH;
    }

    private static final int ICON_W = 18;
    private static final net.minecraft.resources.Identifier SEND_ICON = net.minecraft.resources.Identifier.withDefaultNamespace("friends/send_request");
    private static final net.minecraft.resources.Identifier DELETE_ICON = net.minecraft.resources.Identifier.withDefaultNamespace("friends/reject");

    private void iconButton(GuiGraphicsExtractor g, net.minecraft.resources.Identifier icon, int size, String tip, int x, int y, int mouseX, int mouseY,
                            boolean enabled, Runnable action) {
        boolean hover = inside(mouseX, mouseY, x, y, ICON_W, 16) && dialog == null;
        g.fill(x, y, x + ICON_W, y + 16, !enabled ? 0x12FFFFFF : hover ? 0x47FFFFFF : 0x26FFFFFF);
        g.blitSprite(net.minecraft.client.renderer.RenderPipelines.GUI_TEXTURED, icon, x + (ICON_W - size) / 2, y + (16 - size) / 2, size, size, enabled ? 0xFFFFFFFF : 0x60FFFFFF);
        if (hover) {
            g.setTooltipForNextFrame(ui, Component.literal(tip), mouseX, mouseY);
        }
        if (enabled) {
            hits.add(new Hit(x, y, ICON_W, 16, event -> action.run()));
        }
    }

    private int switchWidth(String label) {
        return ui.width(label) + 4 + 18;
    }

    /** A word and a switch that is on to the right. */
    private void toggleSwitch(GuiGraphicsExtractor g, String label, int x, int y, boolean on, boolean enabled, int color, int mouseX, int mouseY, Runnable action) {
        int w = switchWidth(label);
        boolean hover = enabled && inside(mouseX, mouseY, x, y, w, 16) && dialog == null;
        g.text(ui, label, x, y + 4, !enabled ? 0xFF6B7279 : on ? color : hover ? TEXT : MUTED, false);
        int sx = x + w - 18;
        g.fill(sx, y + 4, sx + 18, y + 13, 0xFF11141A);
        g.outline(sx, y + 4, 18, 9, !enabled ? 0xFF3D444C : on ? color : hover ? 0xFF8D959D : 0xFF59616A);
        int knob = sx + (on ? 10 : 2);
        g.fill(knob, y + 6, knob + 6, y + 11, !enabled ? 0xFF4D555D : on ? color : 0xFF8D959D);
        if (enabled) {
            hits.add(new Hit(x, y, w, 16, event -> action.run()));
        }
    }

    private void showPlace(long id, boolean on) {
        JsonObject message = new JsonObject();
        message.addProperty("t", "wp");
        message.addProperty("a", "show");
        message.addProperty("id", id);
        message.addProperty("on", on);
        message.addProperty("refresh", "coords");
        PyundleKitClient.send(message);
    }

    // ----- the place to save

    /** Height of the overworld, and how far out a block can be: the same as the server takes. */
    private static final int LOWEST = -64;
    private static final int HIGHEST = 319;
    private static final int FURTHEST = 29_999_983;
    /** Where the letters X, Y and Z stand on the card; each box is 9 further. */
    private static final int[] PLACE_X = {6, 63, 108};
    private static final int[] PLACE_W = {43, 31, 43};
    private static final int NAME_X = 214;

    private final EditBox[] placeBoxes = new EditBox[3];
    private final String[] placeDraft = {"", "", ""};
    /** The block the boxes were filled from last; null in the nether and the end, where they start empty. */
    private net.minecraft.core.BlockPos placeAt;

    /** On a narrow menu the name goes under the numbers. */
    private int saveCardHeight(int w) {
        return w - NAME_X - buttonWidth("저장") - 10 >= 70 ? 38 : 58;
    }

    /** Whenever the player gets to another block the boxes show that one, also after something was typed (owner 2026-12-26). */
    private void followPlayer() {
        boolean overworld = minecraft.level != null && minecraft.level.dimension() == net.minecraft.world.level.Level.OVERWORLD;
        if (minecraft.player == null || !overworld) {
            placeAt = null;
            return;
        }
        var now = minecraft.player.blockPosition();
        if (!now.equals(placeAt)) {
            placeAt = now;
            fillPlace(now);
        }
    }

    private void fillPlace(net.minecraft.core.BlockPos at) {
        String[] values = at == null ? new String[] {"", "", ""}
            : new String[] {String.valueOf(at.getX()), String.valueOf(at.getY()), String.valueOf(at.getZ())};
        for (int i = 0; i < 3; i++) {
            placeDraft[i] = values[i];
            if (placeBoxes[i] != null) {
                placeBoxes[i].setValue(values[i]);
            }
        }
    }

    private boolean placeTyped() {
        return !(placeDraft[0] + " " + placeDraft[1] + " " + placeDraft[2]).equals(placeAt.getX() + " " + placeAt.getY() + " " + placeAt.getZ());
    }

    private Integer placeNumber(int i) {
        try {
            return Integer.valueOf(placeDraft[i].trim());
        } catch (NumberFormatException exception) {
            return null;
        }
    }

    private boolean placeWrong(int i) {
        Integer n = placeNumber(i);
        return n == null || (i == 1 ? n < LOWEST || n > HIGHEST : Math.abs((long) n) > FURTHEST);
    }

    /** What is wrong with the numbers, or null; three empty boxes are only not filled in yet. */
    private String placeError() {
        if (placeAt == null && (placeDraft[0] + placeDraft[1] + placeDraft[2]).isBlank()) {
            return null;
        }
        for (int i = 0; i < 3; i++) {
            if (placeNumber(i) == null) {
                return "숫자로 적어 주세요";
            }
        }
        return placeWrong(1) ? "Y는 -64부터 319까지입니다" : placeWrong(0) || placeWrong(2) ? "월드 밖입니다" : null;
    }

    private boolean canSavePlace() {
        return !placeWrong(0) && !placeWrong(1) && !placeWrong(2) && data.social().waypoints().size() < data.social().waypointMax();
    }

    private void savePlace() {
        if (!canSavePlace()) {
            return;
        }
        JsonObject message = new JsonObject();
        message.addProperty("t", "wp");
        message.addProperty("a", "save");
        message.addProperty("name", nameBox == null ? "" : nameBox.getValue());
        for (int i = 0; i < 3; i++) {
            message.addProperty("xyz".substring(i, i + 1), String.valueOf(placeNumber(i)));
        }
        message.addProperty("refresh", "coords");
        PyundleKitClient.send(message);
        if (nameBox != null) {
            // without the focus for a moment, so a syllable still being written does not come into the empty box
            var focused = getFocused();
            setFocused(null);
            nameBox.setValue("");
            setFocused(focused);
        }
        fillPlace(placeAt);
    }

    private int coordsWidth(int bx, int by, int bz) {
        return ui.width(number(bx)) + ui.width(String.valueOf(by)) + ui.width(number(bz)) + 10;
    }

    // ----- trade tab

    private int drawTrade(GuiGraphicsExtractor g, int x, int y, int w, int mouseX, int mouseY) {
        MenuData.Market market = data.market();
        MenuData.Social social = data.social();
        g.text(ui, "거래", x, y, TEXT, false);
        y += 13;
        long mineOpen = market.mine().stream().filter(o -> "open".equals(o.status())).count();
        String[][] chips = {{"market", "자유시장"}, {"mine", "내 제안 " + mineOpen}, {"inbox", "받을 물건함 " + social.inbox().size()}};
        int chipX = x;
        for (String[] chip : chips) {
            int chipW = ui.width(chip[1]) + 10;
            boolean on = chip[0].equals(tradeView);
            g.fill(chipX, y, chipX + chipW, y + 12, on ? 0x47FFFFFF : 0x1AFFFFFF);
            g.text(ui, chip[1], chipX + 5, y + 2, TEXT, false);
            hits.add(new Hit(chipX, y, chipW, 12, event -> {
                tradeView = chip[0];
                scroll = 0;
                rebuildWidgets();
            }));
            chipX += chipW + 4;
        }
        y += 19;
        switch (tradeView) {
            case "inbox" -> {
                return drawInbox(g, x, y, w, mouseX, mouseY);
            }
            case "mine" -> {
                button(g, "제안 올리기", x + w - buttonWidth("제안 올리기"), y - 19, mouseX, mouseY, true, 0, false, this::openPost);
                if (market.mine().isEmpty()) {
                    g.text(ui, "올린 제안이 없습니다.", x, y, DIM, false);
                    return y + 14;
                }
                for (MenuData.Offer offer : market.mine()) {
                    y = offerRow(g, offer, x, y, w, mouseX, mouseY);
                }
                return y;
            }
            default -> {
                button(g, "제안 올리기", x + w - 70, y, mouseX, mouseY, true, 0, false, this::openPost);
                y += 20;
                String query = ComposingBox.query(searchDraft);
                int shown = 0;
                for (MenuData.Offer offer : market.offers()) {
                    if (!query.isEmpty() && !matches(offer, query)) {
                        continue;
                    }
                    y = offerRow(g, offer, x, y, w, mouseX, mouseY);
                    shown++;
                }
                if (shown == 0) {
                    g.text(ui, query.isEmpty() ? "아직 올라온 제안이 없습니다." : "찾는 물건이 없습니다.", x, y, DIM, false);
                    y += 14;
                }
                return y;
            }
        }
    }

    private boolean matches(MenuData.Offer offer, String query) {
        if (offer.who().toLowerCase(Locale.ROOT).contains(query)) {
            return true;
        }
        for (MenuData.ItemView item : offer.give()) {
            if (matches(item, query)) {
                return true;
            }
        }
        for (MenuData.ItemView item : offer.want()) {
            if (matches(item, query)) {
                return true;
            }
        }
        return false;
    }

    private boolean matches(MenuData.ItemView item, String query) {
        return itemName(item).toLowerCase(Locale.ROOT).contains(query)
            || (!item.kind().isEmpty() || !item.enchs().isEmpty()) && ItemKinds.words(stackOf(item)).contains(query);
    }

    private int offerRow(GuiGraphicsExtractor g, MenuData.Offer offer, int x, int y, int w, int mouseX, int mouseY) {
        int h = 26;
        card(g, x, y, w, h - 2);
        boolean done = "done".equals(offer.status());
        g.text(ui, fit(offer.who(), 46), x + 5, y + 4, offer.mine() ? ACCENT : offer.friend() ? GREEN : TEXT, false);
        g.text(ui, ago(System.currentTimeMillis() - offer.at()), x + 5, y + 14, DIM, false);
        int ix = x + 54;
        for (MenuData.ItemView item : offer.give()) {
            itemSlot(g, item, ix, y + 3, 0, mouseX, mouseY);
            ix += 19;
        }
        g.text(ui, "⇄", ix + 2, y + 8, MUTED, false);
        ix += 14;
        boolean have = true;
        for (MenuData.ItemView item : offer.want()) {
            boolean enough = done || !item.unclear() && (offer.mine() || enough(item, offer.want()));
            have &= enough;
            itemSlot(g, item, ix, y + 3, enough ? 0 : 0x66FF5050, mouseX, mouseY);
            if (enough && !done && !offer.mine()) {
                g.text(ui, "✓", ix + 12, y + 1, GREEN, true);
            }
            ix += 19;
        }
        int right = x + w - 4;
        if (done) {
            String text = "체결 · " + (offer.buyer().isEmpty() ? "익명" : offer.buyer()) + "와 거래함";
            rightText(g, fit(text, Math.max(20, right - ix - 6)), right - 2, y + 9, GREEN);
        } else if (offer.mine()) {
            buttonsRight(g, right, y + 5, mouseX, mouseY,
                "수정", true, 0, (Runnable) () -> openEdit(offer),
                "삭제", true, 0, (Runnable) () -> openDialog("delete:" + offer.id()));
        } else {
            boolean can = have;
            buttonsRight(g, right, y + 5, mouseX, mouseY, "거래하기", can, can ? GREEN : 0, (Runnable) () -> openDialog("buy:" + offer.id()));
        }
        return y + h;
    }

    private int drawInbox(GuiGraphicsExtractor g, int x, int y, int w, int mouseX, int mouseY) {
        List<MenuData.ItemView> inbox = data.social().inbox();
        g.text(ui, fit("거래로 받았는데 인벤토리가 꽉 찼던 물건. 빈칸이 생기면 자동으로 들어갑니다.", w), x, y, MUTED, false);
        y += 14;
        int cols = 9;
        for (int i = 0; i < Math.max(18, inbox.size()); i++) {
            int sx = x + (i % cols) * 19;
            int sy = y + (i / cols) * 19;
            g.fill(sx, sy, sx + 18, sy + 18, 0x1AFFFFFF);
            if (i < inbox.size()) {
                itemSlot(g, inbox.get(i), sx + 1, sy + 1, 0, mouseX, mouseY);
            }
        }
        y += ((Math.max(18, inbox.size()) + cols - 1) / cols) * 19 + 6;
        button(g, "지금 받기", x, y, mouseX, mouseY, !inbox.isEmpty(), GREEN, false, () -> sendAction("inbox", "claim", null, null, "trade"));
        return y + 20;
    }

    // ----- items

    private static ItemStack stackOf(MenuData.ItemView view) {
        ItemStack stack = ItemIds.stack(view.id(), view.kind());
        if (stack.isEmpty()) {
            return stack;
        }
        if (!view.enchs().isEmpty()) {
            ItemKinds.enchant(stack, view.enchs());
        }
        ItemKinds.drawWorn(stack, Math.min(view.least(), view.left()));
        stack.setCount(Math.max(1, Math.min(99, view.n())));
        if (view.ench()) {
            stack.set(net.minecraft.core.component.DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true);
        }
        return stack;
    }

    private String itemName(MenuData.ItemView view) {
        if (!view.name().isEmpty()) {
            return view.name();
        }
        ItemStack stack = stackOf(view);
        return stack.isEmpty() ? view.id() : stack.getHoverName().getString();
    }

    /** 16px item with its count; red background when tint is set; tooltip with name and count. */
    private void itemSlot(GuiGraphicsExtractor g, MenuData.ItemView view, int x, int y, int tint, int mouseX, int mouseY) {
        if (tint != 0) {
            g.fill(x - 1, y - 1, x + 17, y + 17, tint);
        }
        ItemStack stack = stackOf(view);
        if (!stack.isEmpty()) {
            g.item(stack, x, y);
            g.itemDecorations(ui, stack, x, y, view.n() > 1 ? String.valueOf(view.n()) : null);
        }
        if (inside(mouseX, mouseY, x, y, 16, 16)) {
            List<Component> lines = new ArrayList<>();
            lines.add(Component.literal(itemName(view) + " ×" + view.n()));
            if (!view.kind().isEmpty() || !view.enchs().isEmpty()) {
                lines.addAll(ItemKinds.lines(stack));
            }
            if (view.dur() >= 0 || view.left() < 100) {
                lines.add(Component.literal(view.dur() >= 0 ? ItemKinds.limit(view.dur()) : "내구도 " + view.left() + "%").withStyle(net.minecraft.ChatFormatting.GRAY));
            }
            if (tint != 0 && view.unclear()) {
                lines.add(Component.literal("어떤 종류인지 적혀 있지 않아 거래할 수 없음").withStyle(net.minecraft.ChatFormatting.RED));
            }
            g.setComponentTooltipForNextFrame(ui, lines, mouseX, mouseY);
        }
    }

    /** Whether the player can pay for this want besides the stricter ones of the same item; the rule of the server (MarketWants.plan). */
    private boolean enough(MenuData.ItemView want, List<MenuData.ItemView> wants) {
        int needed = 0;
        for (MenuData.ItemView other : wants) {
            if (other.id().equals(want.id()) && other.kind().equals(want.kind()) && other.least() >= want.least()) {
                needed += other.n();
            }
        }
        return carried(want) >= needed;
    }

    /** How many of a wanted item the player can pay with from the 36 main slots; like the server, no filled boxes or bundles and no enchanted gear. */
    private int carried(MenuData.ItemView want) {
        if (minecraft.player == null) {
            return 0;
        }
        int count = 0;
        var inventory = minecraft.player.getInventory();
        for (int slot = 0; slot < 36; slot++) {
            ItemStack stack = inventory.getItem(slot);
            if (!stack.isEmpty() && ItemIds.of(stack).equals(want.id()) && ItemKinds.of(stack).equals(want.kind())
                && ItemKinds.left(stack) >= want.least() && !stack.isEnchanted() && !ItemIds.filled(stack)) {
                count += stack.getCount();
            }
        }
        return count;
    }

    // ----- dialogs

    private int[] dialogBox(int w, int h) {
        int dw = Math.min(w, pw - 16);
        int dh = Math.min(h, ph - 24);
        return new int[] {px + (pw - dw) / 2, py + (ph - dh) / 2 + 6, dw, dh};
    }

    /** The server opens the window for it (MarketPostScreen). */
    private void openPost() {
        sendAction("market", "open", null, null, null);
    }

    private void openEdit(MenuData.Offer offer) {
        sendAction("market", "open", "id", offer.id(), null);
    }

    private void openDialog(String which) {
        dialog = which;
        rebuildWidgets();
    }

    private void closeDialog() {
        dialog = null;
        rebuildWidgets();
    }

    private void drawDialog(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        if (dialog == null) {
            return;
        }
        g.fill(px, py + HEADER_H + 1, px + pw, py + ph, 0xA0000000);
        String kind = dialog.substring(0, dialog.indexOf(':') < 0 ? dialog.length() : dialog.indexOf(':'));
        String arg = dialog.indexOf(':') < 0 ? "" : dialog.substring(dialog.indexOf(':') + 1);
        switch (kind) {
            case "buy" -> {
                MenuData.Offer offer = findOffer(Long.parseLong(arg));
                if (offer == null) {
                    dialog = null;
                    return;
                }
                int[] box = confirmBox(g, offer.who() + "님의 제안으로 거래할까요?",
                    "내 물건이 빠지고 받은 물건은 인벤토리로 들어옵니다. 빈칸이 없으면 받을 물건함으로 갑니다.");
                int ix = box[0] + 10;
                for (MenuData.ItemView item : offer.want()) {
                    itemSlot(g, item, ix, box[1] + 44, 0, mouseX, mouseY);
                    ix += 19;
                }
                g.text(ui, "→", ix + 2, box[1] + 49, MUTED, false);
                ix += 14;
                for (MenuData.ItemView item : offer.give()) {
                    itemSlot(g, item, ix, box[1] + 44, 0, mouseX, mouseY);
                    ix += 19;
                }
                confirmButtons(g, box, mouseX, mouseY, "거래", GREEN, () -> sendAction("market", "buy", "id", offer.id(), "trade"));
            }
            case "delete" -> {
                int[] box = confirmBox(g, "제안을 지울까요?", "맡겨 둔 물건은 인벤토리로 돌아옵니다(빈칸이 없으면 받을 물건함).");
                confirmButtons(g, box, mouseX, mouseY, "지우기", RED, () -> sendAction("market", "delete", "id", Long.parseLong(arg), "trade"));
            }
            case "wpdel" -> {
                int[] box = confirmBox(g, "좌표를 지울까요?", "지운 좌표는 되돌릴 수 없습니다.");
                confirmButtons(g, box, mouseX, mouseY, "지우기", RED, () -> sendAction("wp", "delete", "id", Long.parseLong(arg), "coords"));
            }
            case "unfriend" -> {
                MenuData.Person person = data.social().friends().stream().filter(p -> p.uuid().equals(arg)).findFirst().orElse(null);
                int[] box = confirmBox(g, (person == null ? "" : person.name() + "님과 ") + "친구를 끊을까요?",
                    "만난 사람으로 남고, 서로 위치 표시와 좌표 보내기가 바로 멈춥니다.");
                confirmButtons(g, box, mouseX, mouseY, "친구 끊기", RED, () -> friendAction("remove", arg));
            }
            case "send" -> drawSendDialog(g, Long.parseLong(arg), mouseX, mouseY);
            default -> dialog = null;
        }
    }

    private int[] confirmBox(GuiGraphicsExtractor g, String title, String body) {
        int[] box = dialogBox(260, 92);
        g.fill(box[0], box[1], box[0] + box[2], box[1] + box[3], 0xF0181B20);
        g.outline(box[0], box[1], box[2], box[3], BORDER);
        g.text(ui, fit(title, box[2] - 20), box[0] + 10, box[1] + 8, TEXT, false);
        int ly = box[1] + 21;
        for (FormattedCharSequence line : ui.split(Component.literal(body), box[2] - 20)) {
            g.text(ui, line, box[0] + 10, ly, MUTED, false);
            ly += 10;
        }
        return box;
    }

    private void confirmButtons(GuiGraphicsExtractor g, int[] box, int mouseX, int mouseY, String label, int color, Runnable action) {
        int by = box[1] + box[3] - 20;
        int cancelW = buttonWidth("취소");
        button(g, "취소", box[0] + box[2] - 10 - cancelW, by, mouseX, mouseY, true, 0, true, this::closeDialog);
        button(g, label, box[0] + box[2] - 14 - cancelW - buttonWidth(label), by, mouseX, mouseY, true, color, true, () -> {
            action.run();
            closeDialog();
        });
    }

    private void drawSendDialog(GuiGraphicsExtractor g, long waypointId, int mouseX, int mouseY) {
        MenuData.Waypoint point = data.social().waypoints().stream().filter(w -> w.id() == waypointId).findFirst().orElse(null);
        List<MenuData.Person> friends = data.social().friends();
        int[] box = dialogBox(240, 40 + Math.min(8, friends.size()) * 18 + 24);
        g.fill(box[0], box[1], box[0] + box[2], box[1] + box[3], 0xF0181B20);
        g.outline(box[0], box[1], box[2], box[3], BORDER);
        g.text(ui, fit("\"" + (point == null ? "" : point.name()) + "\" 좌표를 누구에게 보낼까요?", box[2] - 20), box[0] + 10, box[1] + 8, TEXT, false);
        int y = box[1] + 24;
        for (MenuData.Person friend : friends.subList(0, Math.min(8, friends.size()))) {
            g.fill(box[0] + 10, y + 7, box[0] + 14, y + 11, friend.online() ? GREEN : DIM);
            g.text(ui, fit(friend.name(), box[2] - 90), box[0] + 20, y + 4, TEXT, false);
            button(g, "보내기", box[0] + box[2] - 10 - buttonWidth("보내기"), y + 1, mouseX, mouseY, true, GREEN, true, () -> {
                JsonObject message = new JsonObject();
                message.addProperty("t", "wp");
                message.addProperty("a", "send");
                message.addProperty("id", waypointId);
                message.addProperty("target", friend.uuid());
                PyundleKitClient.send(message);
                closeDialog();
            });
            y += 18;
        }
        button(g, "닫기", box[0] + box[2] - 10 - buttonWidth("닫기"), box[1] + box[3] - 20, mouseX, mouseY, true, 0, true, this::closeDialog);
    }

    private MenuData.Offer findOffer(long id) {
        for (MenuData.Offer offer : data.market().offers()) {
            if (offer.id() == id) {
                return offer;
            }
        }
        for (MenuData.Offer offer : data.market().mine()) {
            if (offer.id() == id) {
                return offer;
            }
        }
        return null;
    }

    private static String shortVersion() {
        String version = net.fabricmc.loader.api.FabricLoader.getInstance().getModContainer("pyundlekit")
            .map(container -> container.getMetadata().getVersion().getFriendlyString()).orElse("?");
        String[] parts = version.split("\\.");
        return (parts.length == 3 && parts[2].equals("0") ? parts[0] + "." + parts[1] : version) + "v";
    }

    // ---------------------------------------------------------------- input

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (super.mouseClicked(event, doubleClick)) {
            return true;
        }
        double mx = event.x();
        double my = event.y();
        if (dialog != null) {
            for (Hit hit : List.copyOf(dialogHits)) {
                if (inside(mx, my, hit.x(), hit.y(), hit.w(), hit.h())) {
                    hit.action().accept(event);
                    return true;
                }
            }
            return true;
        }
        if (my >= contentY() - 2 && my < contentY() + contentHeight()) {
            for (Hit hit : List.copyOf(hits)) {
                if (inside(mx, my, hit.x(), hit.y(), hit.w(), hit.h())) {
                    hit.action().accept(event);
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

        if ("achievements".equals(tab) && (rankingPage || statsPage || titlesPage)) {
            if (inside(mx, my, contentX(), contentY() - (int) scroll - 2, smallButtonWidth(BACK_BUTTON), 12)) {
                rankingPage = false;
                statsPage = false;
                titlesPage = false;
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
            int statsX = buttonX - 4 - smallButtonWidth(STATS_BUTTON);
            if (inside(mx, my, statsX, contentY() - (int) scroll - 2, smallButtonWidth(STATS_BUTTON), 12)) {
                statsPage = true;
                scroll = 0;
                return true;
            }
            int chipX = contentX();
            int chipY = contentY() - (int) scroll + 13;
            String[] filters = {"전체", "달성", "미달성"};
            for (int i = 0; i < filters.length; i++) {
                int chipW = ui.width(filters[i]) + 10;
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
        if (dialog != null) {
            return true;
        }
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
        // The menu key closes the menu; in a text box only Tab does (a letter key types there).
        if (PyundleKitClient.isOpenMenuKey(event)
            && (!(getFocused() instanceof EditBox) || event.key() == com.mojang.blaze3d.platform.InputConstants.KEY_TAB)) {
            onClose();
            return true;
        }
        if ("coords".equals(tab) && dialog == null && event.isConfirmation()
            && (getFocused() == nameBox || java.util.Arrays.asList(placeBoxes).contains(getFocused()))) {
            savePlace();
            return true;
        }
        // Esc on the ranking page goes back to the achievements list first.
        if ("achievements".equals(tab) && (rankingPage || statsPage || titlesPage) && event.key() == com.mojang.blaze3d.platform.InputConstants.KEY_ESCAPE) {
            rankingPage = false;
            statsPage = false;
            titlesPage = false;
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
        dialog = null;
        rankingPage = Boolean.getBoolean("pyundlekit.test.rankingPage");
        statsPage = false;
        titlesPage = false;
        rebuildWidgets();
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
        if ("online".equals(id)) {
            return "friends";
        }
        if ("voice".equals(id)) {
            return "settings";
        }
        if ("ranking".equals(id) || "stats".equals(id) || "titles".equals(id)) {
            return "achievements";
        }
        return "rules".equals(id) || "updates".equals(id) || "intro".equals(id) ? "home" : id;
    }

    private boolean isTabVisible(String id) {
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
        if ("admin".equals(tab)) {
            scroll = 0;
            return;
        }
        double max = Math.max(0, contentHeight - contentHeight());
        scroll = Math.max(0, Math.min(scroll, max));
    }

    private int title(GuiGraphicsExtractor g, String text, int x, int y) {
        g.text(ui, text, x, y, TEXT, false);
        return y + 14;
    }

    private void card(GuiGraphicsExtractor g, int x, int y, int w, int h) {
        g.fill(x, y, x + w, y + h, CARD_BG);
        g.outline(x, y, w, h, CARD_BORDER);
    }

    private int infoCard(GuiGraphicsExtractor g, int x, int y, int w, String heading, List<String> lines) {
        List<FormattedCharSequence> wrapped = new ArrayList<>();
        for (String line : lines) {
            wrapped.addAll(ui.split(Component.literal(line), w - 12));
        }
        int h = 20 + wrapped.size() * 11;
        card(g, x, y, w, h);
        g.text(ui, heading, x + 6, y + 5, TEXT, false);
        int ly = y + 17;
        for (FormattedCharSequence line : wrapped) {
            g.text(ui, line, x + 6, ly, MUTED, false);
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
        icon(g, achievement, x, y, true);
    }

    /** Locked achievements show a dark silhouette of the icon and a gray tier numeral. */
    private void icon(GuiGraphicsExtractor g, MenuData.Achievement achievement, int x, int y, boolean unlocked) {
        String icon = achievement.icon();
        if (icon.startsWith("pyundle:")) {
            Identifier texture = Identifier.fromNamespaceAndPath("pyundlekit",
                "textures/gui/achievement/" + icon.substring("pyundle:".length()) + ".png");
            if (unlocked) {
                g.blit(texture, x, y, x + 16, y + 16, 0F, 1F, 0F, 1F);
            } else {
                g.blit(net.minecraft.client.renderer.RenderPipelines.GUI_TEXTURED, texture, x, y, 0F, 0F, 16, 16, 16, 16, 16, 16, 0xFF000000);
            }
            tierNumeral(g, achievement.tier(), x, y, unlocked);
            return;
        }
        ItemStack stack = AchievementIcon.stack(icon);
        if (!stack.isEmpty()) {
            if (unlocked) {
                g.item(stack, x, y);
            } else {
                Silhouette.item(g, stack, x, y);
            }
            tierNumeral(g, achievement.tier(), x, y, unlocked);
            return;
        }
        g.fill(x + 2, y + 2, x + 14, y + 14, 0x22FFFFFF);
        g.centeredText(ui, "?", x + 8, y + 4, DIM);
    }

    private static final String[] NUMERALS = {"I", "II", "III", "IV", "V", "VI", "VII", "VIII", "IX", "X"};

    /** Tier of an achievement within its stat, drawn where an item's stack count goes. */
    private void tierNumeral(GuiGraphicsExtractor g, int tier, int x, int y) {
        tierNumeral(g, tier, x, y, true);
    }

    private void tierNumeral(GuiGraphicsExtractor g, int tier, int x, int y, boolean unlocked) {
        if (tier <= 0) {
            return;
        }
        String text = tier <= NUMERALS.length ? NUMERALS[tier - 1] : Integer.toString(tier);
        int width = 0;
        for (int i = 0; i < text.length(); i++) {
            width += ui.width(text.substring(i, i + 1)) + (i > 0 ? 1 : 0);
        }
        int cx = x + 17 - width;
        for (int i = 0; i < text.length(); i++) {
            String ch = text.substring(i, i + 1);
            g.text(ui, ch, cx, y + 9, unlocked ? 0xFFFFFFFF : 0xFF9AA3AB, unlocked);
            cx += ui.width(ch) + 1;
        }
    }

    /** 2300 -> 2.3k, 15000 -> 15k. */
    private static String compact(long value) {
        if (value < 1000) {
            return Long.toString(value);
        }
        // floored, so a count never reads as more than it is: 2370 -> 2.3k
        if (value < 10_000 && value % 1000 >= 100) {
            return (value / 1000) + "." + (value % 1000 / 100) + "k";
        }
        return (value / 1000) + "k";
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
        if (ui.width(text) <= width) {
            return text;
        }
        return ui.plainSubstrByWidth(text, Math.max(0, width - ui.width("…"))) + "…";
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
        if (minutes < 1) {
            return "방금";
        }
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
