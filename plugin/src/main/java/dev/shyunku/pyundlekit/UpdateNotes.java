package dev.shyunku.pyundlekit;

import java.util.List;

public final class UpdateNotes {
    private static final List<VersionNote> NOTES = List.of(
        new VersionNote(
            "0.2v",
            List.of(
                "§f편들 메뉴가 전용 모드 화면으로 바뀌었습니다. (M 키 또는 네더스타 우클릭)",
                "§f업적을 달성하면 서버에서 몇 번째로 달성했는지 알려 줍니다. 순위는 달성한 업적 개수로 매깁니다."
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
