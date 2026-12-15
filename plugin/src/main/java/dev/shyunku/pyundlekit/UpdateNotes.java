package dev.shyunku.pyundlekit;

import java.util.List;

public final class UpdateNotes {
    private static final List<VersionNote> NOTES = List.of(
        new VersionNote(
            "0.3v",
            List.of(
                "§f갈증이 추가되었습니다. 움직이면 줄고, 가만히 있으면 줄지 않습니다.",
                "§f물병(+6, 가끔 배탈), 끓인 물(물병을 화로에 구움, +10), 수박·꿀병·우유·수프·열매·물약으로 채웁니다.",
                "§f맨손으로 물을 우클릭하거나, 비를 맞으며 하늘을 보면 조금씩 마십니다.",
                "§f빵·쿠키 같은 퍽퍽한 음식과 고기를 먹으면 목이 마르고, 사과·당근은 조금 채워 줍니다.",
                "§f갈증이 낮으면 체력이 자연 회복되지 않고, 0이 되면 4초마다 피해를 입습니다.",
                "§f물병은 한 칸에 16개까지 쌓입니다.",
                "§f모든 업적 아이콘이 서로 다르게 바뀌고, 단계 업적에는 I·II·III 숫자가 붙습니다."
            )
        ),
        new VersionNote(
            "0.2v",
            List.of(
                "§f편들 메뉴가 전용 모드 화면으로 바뀌었습니다. (M 키 또는 네더스타 우클릭)",
                "§f점수는 업적 점수만 집계하며, 편들 메뉴 안에서만 보입니다.",
                "§f업적을 달성하면 서버에서 몇 번째로 달성했는지 알려 줍니다.",
                "§f업적 155개가 새로 추가되고, 일부 업적은 정리되었습니다.",
                "§f직접 설치한 블록은 채굴·벌목 업적에 세지 않습니다."
            )
        ),
        new VersionNote(
            "0.1v",
            List.of(
                "§f편들 서버 키트가 적용되었습니다.",
                "§f업적, 리더보드, 개인 랜덤 스폰이 추가되었습니다."
            )
        )
    );

    private UpdateNotes() {
    }

    public static List<VersionNote> getNotes() {
        return NOTES;
    }

    public record VersionNote(String version, List<String> lines) {
    }
}
