import { X } from "lucide-react";
import { useEffect, useState } from "react";
import { fetchAchievementDetail } from "../../api";
import type { AchievementDetailData, AchievementListItem } from "../../types";
import { AchievementIcon } from "./AchievementsPage";
import { formatDateTime, formatPercentage } from "./formatters";

// Achievement details in a popup over the grid: who cleared it, in what order and when.
export function AchievementModal({
  item,
  onClose,
  onOpenMember
}: {
  item: AchievementListItem;
  onClose: () => void;
  onOpenMember: (uuid: string) => void;
}) {
  const [detail, setDetail] = useState<AchievementDetailData | null>(null);
  const [failed, setFailed] = useState(false);

  useEffect(() => {
    let alive = true;
    setDetail(null);
    setFailed(false);
    fetchAchievementDetail(item.id).then(
      (data) => alive && setDetail(data),
      () => alive && setFailed(true)
    );
    return () => {
      alive = false;
    };
  }, [item.id]);

  useEffect(() => {
    const onKey = (event: KeyboardEvent) => event.key === "Escape" && onClose();
    window.addEventListener("keydown", onKey);
    return () => window.removeEventListener("keydown", onKey);
  }, [onClose]);

  return (
    <div
      className="fixed inset-0 z-40 flex items-center justify-center bg-black/40 p-3 sm:p-6"
      onMouseDown={(event) => event.target === event.currentTarget && onClose()}
    >
      <div
        role="dialog"
        aria-modal="true"
        className="flex max-h-full w-full max-w-lg flex-col overflow-hidden rounded-2xl border border-border bg-background shadow-2xl"
      >
        <div className="flex items-start gap-4 border-b border-border bg-card p-5">
          <AchievementIcon url={item.icon} tier={item.tier} size="lg" />
          <div className="min-w-0 flex-1">
            <b className="block text-lg leading-snug">{item.name}</b>
            <p className="mt-1 text-sm text-muted-foreground">{item.description}</p>
            <div className="mt-2 flex flex-wrap gap-x-4 gap-y-1 text-sm">
              <span>
                <span className="text-muted-foreground">점수 </span>
                <b>{item.points.toLocaleString("ko-KR")}</b>
              </span>
              <span>
                <span className="text-muted-foreground">달성 </span>
                <b>
                  {item.clearCount}/{item.totalRegisteredMembers}명
                </b>
                <span className="text-muted-foreground"> ({formatPercentage(item.clearRate)})</span>
              </span>
            </div>
          </div>
          <button
            type="button"
            onClick={onClose}
            aria-label="닫기"
            className="inline-flex h-9 w-9 shrink-0 items-center justify-center rounded-lg border border-border hover:bg-accent"
          >
            <X className="h-4 w-4" />
          </button>
        </div>
        <div className="min-h-0 flex-1 overflow-auto p-5">
          <div className="mb-2 text-sm font-semibold text-muted-foreground">달성한 사람</div>
          {failed ? <p className="py-6 text-center text-sm text-muted-foreground">불러오지 못했습니다.</p> : null}
          {!failed && !detail ? <p className="py-6 text-center text-sm text-muted-foreground">불러오는 중…</p> : null}
          {detail?.clearers.length === 0 ? <p className="py-6 text-center text-sm text-muted-foreground">아직 아무도 달성하지 않았습니다.</p> : null}
          {detail?.clearers.map((clearer, index) => (
            <button
              key={`${clearer.playerName}-${clearer.unlockedAt}`}
              type="button"
              disabled={clearer.memberId === null}
              onClick={() => clearer.memberId && onOpenMember(clearer.memberId)}
              className="flex w-full items-center gap-3 border-t border-border py-2.5 text-left first:border-t-0 enabled:hover:bg-accent/50"
            >
              <b className={`w-8 text-sm ${index === 0 ? "text-amber-600" : "text-muted-foreground"}`}>{index + 1}등</b>
              <span className={`min-w-0 flex-1 truncate text-sm ${index === 0 ? "font-semibold text-amber-600" : "font-medium"}`}>
                {clearer.playerName}
              </span>
              <span className="shrink-0 text-xs text-muted-foreground">{formatDateTime(clearer.unlockedAt)}</span>
            </button>
          ))}
        </div>
      </div>
    </div>
  );
}
