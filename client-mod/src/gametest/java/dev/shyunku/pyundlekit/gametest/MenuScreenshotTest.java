package dev.shyunku.pyundlekit.gametest;

import dev.shyunku.pyundlekit.client.MenuData;
import dev.shyunku.pyundlekit.client.PyundleMenuScreen;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;

/** Opens every menu tab with synthetic data and saves a screenshot of each. */
public final class MenuScreenshotTest implements FabricClientGameTest {
    /** An awkward name for the layout checks; the wiki pictures use a plain one. */
    static String longName = "똠햏돌쇠";

    private static final List<String> TABS = List.of(
        "home", "friends", "coords", "trade", "trade:mine", "trade:inbox", "achievements", "stats", "titles",
        "settings", "settings:hud", "settings:alerts", "settings:voice", "admin"
    );

    private static final String[] ICONS = {
        "minecraft:grass_block", "minecraft:oak_log", "minecraft:cobblestone", "minecraft:raw_iron", "minecraft:diamond",
        "minecraft:netherrack", "minecraft:end_portal_frame", "minecraft:dragon_head", "minecraft:wither_skeleton_skull",
        "minecraft:echo_shard", "minecraft:furnace", "minecraft:wheat", "minecraft:fishing_rod", "pyundle:eye",
        "pyundle:chat", "minecraft:iron_pickaxe", "pyundle:calendar", "pyundle:door", "pyundle:swirl", "minecraft:clock",
        "pyundle:trophy", "minecraft:phantom_membrane", "pyundle:calendar", "minecraft:sunflower"
    };

    @Override
    public void runTest(ClientGameTestContext context) {
        // The voice tab is shown even without Simple Voice Chat in the test client.
        System.setProperty("pyundlekit.test.voiceTab", "true");
        // Test clients run silent.
        context.runOnClient(client -> client.options.getSoundSourceOptionInstance(net.minecraft.sounds.SoundSource.MASTER).set(0.0));
        context.getInput().resizeWindow(1280, 720);
        try (TestSingleplayerContext world = context.worldBuilder().create()) {
            world.getConnection().waitForChunksRender();
            String selfUuid = context.computeOnClient(client -> client.player.getUUID().toString());
            MenuData data = syntheticData(selfUuid);

            for (String tab : TABS) {
                String id = tab.startsWith("trade:") ? "trade" : tab;
                context.setScreen(() -> new PyundleMenuScreen(data, id));
                if (tab.startsWith("trade:")) {
                    context.runOnClient(client -> ((PyundleMenuScreen) client.gui.screen()).testTradeView(tab.substring(6)));
                }
                context.waitTicks(3);
                context.takeScreenshot("pyundle-menu-" + tab.replace(':', '-'));
            }
            // direct trade window, drawn from the same 54-slot chest the server sends
            for (int stage = 0; stage < 3; stage++) {
                int st = stage;
                context.setScreen(() -> tradeScreen(st));
                context.waitTicks(3);
                context.takeScreenshot("pyundle-trade-" + new String[] {"picking", "changed", "countdown"}[st]);
            }
            // compass strip at the mock's default view: heading 340, one friend ahead-left, one off to the right
            context.setScreen(() -> null);
            context.runOnClient(client -> {
                // the mock is drawn at GUI scale 2
                client.options.guiScale().set(2);
                client.resizeGui();
                client.player.setYRot(160);
                client.player.setXRot(0);
                double px = client.player.getX();
                double pz = client.player.getZ();
                com.google.gson.JsonArray list = new com.google.gson.JsonArray();
                list.add(friend("00000000-0000-0000-0000-000000000001", "가나다라마바사Abc", px, pz, 306, 200));
                list.add(friend("00000000-0000-0000-0000-000000000002", "똠햏돌쇠", px, pz, 78, 2400));
                com.google.gson.JsonObject m = new com.google.gson.JsonObject();
                m.add("list", list);
                dev.shyunku.pyundlekit.client.SocialHud.handle(m);
            });
            context.waitTicks(5);
            context.takeScreenshot("pyundle-strip");
            // friends in view: the on-screen marker (name, distance, dot) near and far
            context.runOnClient(client -> {
                double px = client.player.getX();
                double pz = client.player.getZ();
                com.google.gson.JsonArray list = new com.google.gson.JsonArray();
                list.add(friend("00000000-0000-0000-0000-000000000003", "몽룡", px, pz, 328, 40));
                list.add(friend("00000000-0000-0000-0000-000000000004", "김민수", px, pz, 352, 800));
                com.google.gson.JsonObject m = new com.google.gson.JsonObject();
                m.add("list", list);
                dev.shyunku.pyundlekit.client.SocialHud.handle(m);
            });
            context.waitTicks(5);
            context.takeScreenshot("pyundle-markers");
            // heading within 10 degrees of a direction: the axis replaces the number
            context.runOnClient(client -> client.player.setYRot(-133));
            context.waitTicks(3);
            context.takeScreenshot("pyundle-strip-axis");
            context.runOnClient(client -> {
                client.options.guiScale().set(0);
                client.resizeGui();
            });
            context.runOnClient(client -> dev.shyunku.pyundlekit.client.SocialHud.handle(new com.google.gson.JsonObject()));
            // notification cards: three queued, then the front one runs out into the home list
            context.setScreen(() -> null);
            context.runOnClient(client -> {
                dev.shyunku.pyundlekit.client.Toasts.clear();
                toast("minecraft:compass", "가나다라마바사Abc님이 좌표를 보냄", "\"용암 호수\" 1234 12 -2210", "coords");
                toast("minecraft:player_head", "민수님이 친구 추가 요청", "친구 탭에서 수락·거절", "friends");
                toast("minecraft:emerald", "익명님이 내 제안으로 거래함", "다이아몬드 ×5", "trade");
            });
            context.waitTicks(5);
            context.takeScreenshot("pyundle-toast-stack");
            context.runOnClient(client -> dev.shyunku.pyundlekit.client.Toasts.testAge(8500));
            context.waitTicks(5);
            context.takeScreenshot("pyundle-toast-next");
            context.runOnClient(client -> {
                dev.shyunku.pyundlekit.client.Toasts.testAge(8500);
                dev.shyunku.pyundlekit.client.Toasts.showing();
            });
            context.setScreen(() -> new PyundleMenuScreen(data, "home"));
            context.waitTicks(3);
            context.takeScreenshot("pyundle-menu-home-recent");
            // the long home page, further down
            for (int at : new int[] {180, 9999}) {
                context.setScreen(() -> new PyundleMenuScreen(data, "home"));
                context.runOnClient(client -> ((PyundleMenuScreen) client.gui.screen()).testScroll(at));
                context.waitTicks(3);
                context.takeScreenshot("pyundle-menu-home-" + (at > 1000 ? "end" : "mid"));
            }
            // dialogs over the trade tab
            for (String which : List.of("buy:11")) {
                context.setScreen(() -> new PyundleMenuScreen(data, "trade"));
                context.runOnClient(client -> ((PyundleMenuScreen) client.gui.screen()).testOpenDialog(which));
                context.waitTicks(3);
                context.takeScreenshot("pyundle-menu-dialog-" + which.replace(':', '-'));
            }

            // Every tab must fit at common window sizes and GUI scales (0 = auto).
            List<String> problems = new ArrayList<>();
            int[][] sizes = {{854, 480}, {1280, 720}, {1920, 1080}};
            for (int[] size : sizes) {
                context.getInput().resizeWindow(size[0], size[1]);
                for (int scale : new int[] {1, 2, 3, 4, 0}) {
                    context.runOnClient(client -> {
                        client.options.guiScale().set(scale);
                        client.resizeGui();
                    });
                    for (String tab : TABS) {
                        if (tab.startsWith("trade:")) {
                            continue;
                        }
                        context.setScreen(() -> new PyundleMenuScreen(data, tab));
                        context.waitTicks(2);
                        String label = size[0] + "x" + size[1] + "-gui" + scale + "-" + tab.replace(':', '-');
                        List<String> found = context.computeOnClient(client ->
                            ((PyundleMenuScreen) client.gui.screen()).layoutProblems());
                        found.forEach(problem -> problems.add(label + ": " + problem));
                        if (tab.equals("home") || tab.equals("achievements") || tab.equals("admin")) {
                            context.takeScreenshot("layout-" + label);
                        }
                    }
                }
            }
            context.runOnClient(client -> {
                client.options.guiScale().set(0);
                client.resizeGui();
            });
            context.getInput().resizeWindow(1280, 720);
            if (!problems.isEmpty()) {
                throw new AssertionError("Menu layout problems:\n" + String.join("\n", problems));
            }
            context.setScreen(() -> null);
        }
    }

    static MenuData syntheticData(String selfUuid) {
        String[] names = {
            "첫 걸음", "나무 캐기", "돌 시대", "철 장인", "다이아몬드!", "네더 입성", "엔드 도착", "드래곤 처치",
            "위더 처치", "워든 처치", "요리사", "농부", "낚시꾼", "탐험가", "건축가", "광부",
            "상병", "병장", "당직근무", "휴가 복귀", "전역이다!", "밤샘", "주말 출석", "연속 7일"
        };
        int[] points = {10, 20, 30, 80, 200, 300, 500, 3000, 2000, 2500, 50, 40, 60, 150, 120, 100,
            400, 800, 90, 70, 5000, 60, 30, 200};
        List<MenuData.Achievement> achievements = new ArrayList<>();
        for (int i = 0; i < 60; i++) {
            int index = i % names.length;
            int state = i < 14 ? 2 : i < 22 ? 1 : 0;
            String icon = state == 0 ? "" : ICONS[index];
            boolean first = i == 2 || i == 7;
            int order = state == 2 ? (first ? 1 : 2 + i % 9) : 0;
            long at = state == 2 ? System.currentTimeMillis() - i * 86400_000L : 0L;
            int tier = state == 0 ? 0 : index % 4 == 1 ? 1 + i % 7 : 0;
            boolean hidden = i % 11 == 10;
            long goal = !hidden && state != 2 && index % 3 == 0 ? (index + 1) * 500L : 0L;
            achievements.add(new MenuData.Achievement(state, names[index], points[index], first, hidden && state != 2 ? "" : ICONS[index],
                order, at, first ? "" : longName, hidden ? 0 : index % 4 == 1 ? 1 + i % 7 : 0, hidden, goal * (i % 5) / 5 + (i % 5 == 3 ? 370 : 0), goal,
                state == 2 ? "블록을 1,000개 파괴하면 달성." : ""));
        }

        List<MenuData.Card> cards = List.of(
            new MenuData.Card("플레이 시간", "42시간 15분"),
            new MenuData.Card("참가일", "2026.12.08"),
            new MenuData.Card("연속 접속", "6일"),
            new MenuData.Card("죽은 횟수", "17회"),
            new MenuData.Card("처치한 몹", "1,284마리"),
            new MenuData.Card("보스 처치", "1마리"),
            new MenuData.Card("캔 블록", "23,410개"),
            new MenuData.Card("캔 다이아", "58개"),
            new MenuData.Card("이동 거리", "184.2km"),
            new MenuData.Card("요리", "312회"),
            new MenuData.Card("주민 거래", "96회"),
            new MenuData.Card("현재 바이옴", "plains")
        );
        List<MenuData.DayPlay> week = List.of(
            new MenuData.DayPlay("월", 95), new MenuData.DayPlay("화", 40), new MenuData.DayPlay("수", 0),
            new MenuData.DayPlay("목", 180), new MenuData.DayPlay("금", 260), new MenuData.DayPlay("토", 410),
            new MenuData.DayPlay("일", 125)
        );

        List<MenuData.OnlinePlayer> online = List.of(
            new MenuData.OnlinePlayer("테스터", "Player0", selfUuid, 2, 18420, "오버월드", 20, 20),
            new MenuData.OnlinePlayer(longName, "Dolsoe_", "00000000-0000-0000-0000-000000000001", 1, 24310, "네더", 14, 20),
            new MenuData.OnlinePlayer("마당쇠", "Madang", "00000000-0000-0000-0000-000000000002", 4, 9120, "오버월드", 20, 20),
            new MenuData.OnlinePlayer("길동", "Gildong", "00000000-0000-0000-0000-000000000003", 3, 12050, "엔드", 8, 20)
        );
        long now = System.currentTimeMillis();
        List<MenuData.OfflinePlayer> offline = List.of(
            new MenuData.OfflinePlayer("춘향", "Chunhyang", now - 3 * 3600_000L),
            new MenuData.OfflinePlayer("몽룡", "Mongryong", now - 2 * 86400_000L)
        );

        return new MenuData(
            true,
            "0.2",
            new MenuData.Me("테스터", "Player0", selfUuid, 2, 18420, 14, 285, 2535, "오버월드",
                List.of(new MenuData.Recent("다이아몬드!", 200), new MenuData.Recent("철 장인", 80), new MenuData.Recent("돌 시대", 60))),
            "이번 주 토요일 밤 10시에 엔드 원정 갑니다. 같이 갈 사람은 디스코드에 말해 주세요.",
            achievements,
            cards,
            week,
            online,
            offline,
            7,
            List.of(
                new MenuData.RankEntry(1, longName, "00000000-0000-0000-0000-000000000001", 24310, 21),
                new MenuData.RankEntry(2, "테스터", selfUuid, 18420, 14),
                new MenuData.RankEntry(3, "길동", "00000000-0000-0000-0000-000000000003", 12050, 11),
                new MenuData.RankEntry(4, "마당쇠", "00000000-0000-0000-0000-000000000002", 9120, 6)
            ),
            List.of(
                new MenuData.Update("0.2", List.of("편들 메뉴가 전용 모드 화면으로 바뀌었습니다.", "M 키나 네더스타 우클릭으로 메뉴를 열 수 있습니다.")),
                new MenuData.Update("0.1", List.of("편들 서버 키트가 적용되었습니다.", "업적, 리더보드, 개인 랜덤 스폰이 추가되었습니다."))
            ),
            List.of("남의 건물과 상자를 건드리지 않습니다.", "렉을 일으킬 만한 대형 장치는 만들기 전에 관리자에게 말합니다.", "버그를 악용하지 않고, 발견하면 제보합니다."),
            List.of("편들 서버는 HARD 난이도 야생 서버입니다.", "사람마다 다른 곳에서 시작하고, 업적으로 점수를 모읍니다.", "가까이 있는 사람과 음성 대화를 할 수 있습니다 (Simple Voice Chat)."),
            new MenuData.Server(1234, 72, -2210, "오버월드", "HARD"),
            social(now),
            market(now),
            new MenuData.Titles("block_break_6", 30, List.of(
                new MenuData.Title("block_break_6", "산을 옮긴 사람", 0xC9A06B, "(업적 이름 1)"),
                new MenuData.Title("trade_count_6", "큰 손", 0x5FD08A, "(업적 이름 2)"),
                new MenuData.Title("mob_kill_7", "밤을 걷는 자", 0xA99BFF, "(업적 이름 3)"),
                new MenuData.Title("bow_2", "천리안", 0x9BE37A, "(업적 이름 4)"),
                new MenuData.Title("elytra_10k", "구름 위 산책", 0xA9C8FF, "(업적 이름 5)")))
        );
    }

    /** A trade chest like TradeService renders it: 0 picking, 1 changed after a confirm, 2 both confirmed. */
    private static net.minecraft.client.gui.screens.Screen tradeScreen(int stage) {
        var client = net.minecraft.client.Minecraft.getInstance();
        var box = new net.minecraft.world.SimpleContainer(54);
        java.util.function.BiFunction<String, Integer, net.minecraft.world.item.ItemStack> it = (id, n) ->
            new net.minecraft.world.item.ItemStack(net.minecraft.core.registries.BuiltInRegistries.ITEM.getValue(net.minecraft.resources.Identifier.parse(id)), n);
        for (int i = 0; i < 54; i++) {
            box.setItem(i, it.apply("minecraft:gray_stained_glass_pane", 1));
        }
        int[] mine = {9, 10, 11, 18, 19, 20, 27, 28, 29};
        int[] theirs = {15, 16, 17, 24, 25, 26, 33, 34, 35};
        for (int i = 0; i < 9; i++) {
            box.setItem(mine[i], net.minecraft.world.item.ItemStack.EMPTY);
            box.setItem(theirs[i], net.minecraft.world.item.ItemStack.EMPTY);
        }
        box.setItem(9, it.apply("minecraft:diamond", 5));
        box.setItem(10, it.apply("minecraft:oak_log", 32));
        box.setItem(15, it.apply("minecraft:iron_ingot", 20));
        box.setItem(16, it.apply("minecraft:bread", 16));
        var center = stage == 2 ? it.apply("minecraft:clock", 2) : it.apply("minecraft:paper", 1);
        if (stage == 1) {
            center.set(net.minecraft.core.component.DataComponents.LORE, new net.minecraft.world.item.component.ItemLore(
                List.of(net.minecraft.network.chat.Component.literal("바뀌어서 확정 풀림"))));
        }
        box.setItem(22, center);
        box.setItem(37, it.apply(stage == 2 ? "minecraft:lime_dye" : "minecraft:gray_dye", 1));
        box.setItem(43, it.apply(stage >= 2 ? "minecraft:lime_dye" : "minecraft:gray_dye", 1));
        for (int slot : new int[] {45, 46, 47}) {
            box.setItem(slot, it.apply(stage == 2 ? "minecraft:lime_concrete" : "minecraft:lime_stained_glass_pane", 1));
        }
        for (int slot : new int[] {51, 52, 53}) {
            box.setItem(slot, it.apply("minecraft:red_stained_glass_pane", 1));
        }
        var menu = net.minecraft.world.inventory.ChestMenu.sixRows(0, client.player.getInventory(), box);
        return new dev.shyunku.pyundlekit.client.TradeScreen(menu, client.player.getInventory(),
            net.minecraft.network.chat.Component.literal("김민수와 거래"));
    }

    /** A friend at the strip's bearing b (0 = north, 90 = east) and distance d from (px, pz). */
    private static com.google.gson.JsonObject friend(String uuid, String name, double px, double pz, double b, double d) {
        double yaw = Math.toRadians(b - 180);
        com.google.gson.JsonObject o = new com.google.gson.JsonObject();
        o.addProperty("u", uuid);
        o.addProperty("n", name);
        o.addProperty("rel", "friend");
        o.addProperty("x", (int) Math.floor(px - Math.sin(yaw) * d - 0.5));
        o.addProperty("y", 64);
        o.addProperty("z", (int) Math.floor(pz + Math.cos(yaw) * d - 0.5));
        return o;
    }

    static void toast(String icon, String title, String body, String tab) {
        com.google.gson.JsonObject message = new com.google.gson.JsonObject();
        message.addProperty("t", "toast");
        message.addProperty("icon", icon);
        message.addProperty("a", title);
        message.addProperty("b", body);
        message.addProperty("tab", tab);
        dev.shyunku.pyundlekit.client.Toasts.handle(message);
    }

    private static MenuData.ItemView item(String id, int n) {
        return new MenuData.ItemView("minecraft:" + id, n, "", false, "", 0L, "", -1, 100, List.of());
    }

    private static MenuData.Social social(long now) {
        List<MenuData.Person> friends = List.of(
            new MenuData.Person("00000000-0000-0000-0000-000000000001", longName, 12, now - 5 * 86400_000L, true, "오버월드", 0, 0, false, ""),
            new MenuData.Person("00000000-0000-0000-0000-000000000003", "길동", 1234, now - 3 * 86400_000L, true, "네더", 0, now + 4 * 86400_000L, true, ""),
            new MenuData.Person("00000000-0000-0000-0000-000000000004", "춘향", -3, now - 86400_000L, false, "", now - 3 * 3600_000L, 0, false, "")
        );
        List<MenuData.Person> met = List.of(
            new MenuData.Person("00000000-0000-0000-0000-000000000002", "마당쇠", 4, now - 3600_000L, true, "오버월드", 0, 0, false, "in"),
            new MenuData.Person("00000000-0000-0000-0000-000000000005", "몽룡", 0, now - 7200_000L, false, "", now - 86400_000L, 0, false, "out"),
            new MenuData.Person("00000000-0000-0000-0000-000000000006", "방자", -999, now - 2 * 86400_000L, false, "", now - 2 * 86400_000L, 0, false, "denied"),
            new MenuData.Person("00000000-0000-0000-0000-000000000007", "향단", 7, now - 4 * 86400_000L, true, "오버월드", 0, 0, false, "")
        );
        List<MenuData.Waypoint> waypoints = List.of(
            new MenuData.Waypoint(1, "집", 120, 64, -340, "", true),
            new MenuData.Waypoint(2, "용암 호수", 1234, 12, -2210, "", false),
            new MenuData.Waypoint(3, "마을", -880, 70, 455, "", false),
            new MenuData.Waypoint(4, "새 좌표 4", 15, 102, 3021, "", false)
        );
        List<MenuData.Waypoint> received = List.of(new MenuData.Waypoint(9, "다이아 광맥", -51, -58, 712, "길동", false));
        List<MenuData.ItemView> inbox = List.of(item("iron_ingot", 32), item("diamond", 5), item("oak_log", 64), item("bread", 12));
        return new MenuData.Social(14, 3, friends, met, waypoints,
            List.of(new MenuData.Death(1, -146, 10, 902, 38, 5780, true, "오버월드", true), new MenuData.Death(2, 31, 40, -88, 3, 4000, false, "네더", false)), 50, received, 2, inbox, MenuData.Party.EMPTY);
    }

    private static MenuData.Market market(long now) {
        List<MenuData.Offer> offers = List.of(
            new MenuData.Offer(11, "open", now - 600_000L, longName, false, true, "", List.of(item("diamond", 3)), List.of(item("iron_ingot", 20))),
            new MenuData.Offer(12, "open", now - 3600_000L, "익명", false, false, "", List.of(item("oak_log", 64), item("oak_log", 64)), List.of(item("emerald", 4))),
            new MenuData.Offer(13, "open", now - 7200_000L, "나", true, false, "", List.of(item("bread", 16)), List.of(item("coal", 8), item("torch", 16)))
        );
        List<MenuData.Offer> mine = List.of(
            offers.get(2),
            new MenuData.Offer(14, "done", now - 86400_000L, "나", true, false, "길동", List.of(item("cobblestone", 64)), List.of(item("iron_ingot", 2)))
        );
        return new MenuData.Market(offers, mine);
    }
}
