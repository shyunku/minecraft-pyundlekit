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
    private static final List<String> TABS = List.of(
        "home", "achievements", "stats", "online", "coords", "intro", "admin", "voice", "settings"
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
                context.setScreen(() -> new PyundleMenuScreen(data, tab));
                context.waitTicks(3);
                context.takeScreenshot("pyundle-menu-" + tab);
            }

            // Every tab must fit at common window sizes and GUI scales (0 = auto).
            List<String> problems = new ArrayList<>();
            int[][] sizes = {{854, 480}, {1280, 720}, {1920, 1080}};
            for (int[] size : sizes) {
                context.getInput().resizeWindow(size[0], size[1]);
                for (int scale : new int[] {2, 3, 4, 0}) {
                    context.runOnClient(client -> {
                        client.options.guiScale().set(scale);
                        client.resizeGui();
                    });
                    for (String tab : TABS) {
                        context.setScreen(() -> new PyundleMenuScreen(data, tab));
                        context.waitTicks(2);
                        String label = size[0] + "x" + size[1] + "-gui" + scale + "-" + tab;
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

    private static MenuData syntheticData(String selfUuid) {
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
            achievements.add(new MenuData.Achievement(state, names[index], points[index], first, icon, order, at, first ? "" : "돌쇠", tier));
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
            new MenuData.OnlinePlayer("돌쇠", "Dolsoe_", "00000000-0000-0000-0000-000000000001", 1, 24310, "네더", 14, 20),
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
                new MenuData.RankEntry(1, "돌쇠", "00000000-0000-0000-0000-000000000001", 24310, 21),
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
            new MenuData.Server(1234, 72, -2210, "오버월드", "HARD")
        );
    }
}
