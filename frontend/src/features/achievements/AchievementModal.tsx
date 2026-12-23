import { PlayerAvatar } from "../../components/ui/avatar";
import { Empty } from "../../components/ui/parts";
import { Popup, PopupClose } from "../../components/ui/popup";
import { cn } from "../../lib/utils";
import type { AchievementDetailData, AchievementListItem } from "../../types";
import { formatDate, formatNumber } from "../members/formatters";
import { AchievementIcon } from "./AchievementIcon";

// Achievement details in a popup over the grid: who cleared it, in what order and when.
export function AchievementModal({
  item,
  detail,
  onClose,
  onOpenMember
}: {
  item: AchievementListItem | null;
  detail: AchievementDetailData | null;
  onClose: () => void;
  onOpenMember: (uuid: string) => void;
}) {
  const name = item?.name ?? detail?.name ?? "불러오는 중…";
  return (
    <Popup
      title={name}
      onClose={onClose}
      className="md:h-[560px] md:max-w-lg"
      header={
        <div className="flex items-start gap-3 border-b border-border bg-card p-4">
          <AchievementIcon url={item?.icon ?? null} tier={item?.tier ?? 0} />
          <div className="min-w-0 flex-1">
            <b className="block text-lg leading-snug">{name}</b>
            {item ? (
              <>
                <p className="text-sm text-muted-foreground">{item.description}</p>
                <p className="mt-1 text-sm">
                  <span className="text-muted-foreground">점수</span> <b>{formatNumber(item.points)}</b>
                  <span className="ml-3 text-muted-foreground">달성</span>{" "}
                  <b>
                    {item.clearCount} / {item.totalRegisteredMembers}명
                  </b>
                </p>
              </>
            ) : null}
          </div>
          <PopupClose />
        </div>
      }
    >
      <h2 className="mb-1 text-sm font-bold">달성한 사람</h2>
      {detail === null ? <Empty>불러오는 중…</Empty> : null}
      {detail?.clearers.length === 0 ? <Empty>아직 아무도 달성하지 않았습니다.</Empty> : null}
      {detail?.clearers.map((clearer, index) => (
        <button
          key={`${clearer.playerName}-${clearer.unlockedAt}`}
          type="button"
          disabled={clearer.memberId === null}
          onClick={() => clearer.memberId && onOpenMember(clearer.memberId)}
          className="flex w-full items-center gap-3 rounded-lg border-b border-border px-1 py-2.5 text-left last:border-b-0 enabled:hover:bg-accent/60"
        >
          <b className={cn("w-8 text-sm", index === 0 ? "text-warn" : "text-muted-foreground")}>{index + 1}등</b>
          <PlayerAvatar uuid={clearer.memberId ?? "00"} label={clearer.playerName} size={24} />
          <span className="min-w-0 flex-1 truncate text-sm font-semibold">{clearer.playerName}</span>
          <span className="shrink-0 text-xs text-muted-foreground">{formatDate(clearer.unlockedAt)}</span>
        </button>
      ))}
    </Popup>
  );
}
