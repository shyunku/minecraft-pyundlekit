package dev.shyunku.pyundlekit;

import java.util.List;

public final class UpdateNotes {
    private static final List<VersionNote> NOTES = List.of(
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
