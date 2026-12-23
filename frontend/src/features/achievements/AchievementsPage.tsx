import { useMemo, useState } from "react";
import { PlayerAvatar } from "../../components/ui/avatar";
import { Card, CardTitle } from "../../components/ui/card";
import { SearchInput } from "../../components/ui/input";
import { Empty, PageTitle, Segment } from "../../components/ui/parts";
import { cn } from "../../lib/utils";
import type { AchievementDetailData, AchievementListItem, AchievementOverview, RankingItem } from "../../types";
import { formatNumber, memberLabel } from "../members/formatters";
import { AchievementIcon } from "./AchievementIcon";
import { AchievementModal } from "./AchievementModal";

const FILTER = { all: "전체", done: "달성됨", none: "아직 없음" } as const;
const SORT = { base: "기본 순서", many: "많이 달성", points: "점수 높은" } as const;
const TOP = 5;

const ORDER: Record<keyof typeof SORT, (left: AchievementListItem, right: AchievementListItem) => number> = {
  base: (left, right) => left.order - right.order,
  many: (left, right) => right.clearCount - left.clearCount || left.order - right.order,
  points: (left, right) => right.points - left.points || left.order - right.order
};

export function AchievementsPage({
  ranking,
  overview,
  openId,
  detail,
  onOpen,
  onClose,
  onOpenMember
}: {
  ranking: RankingItem[] | null;
  overview: AchievementOverview | null;
  /** The achievement named by the address, shown in a popup. */
  openId: string | null;
  detail: AchievementDetailData | null;
  onOpen: (achievementId: string) => void;
  onClose: () => void;
  onOpenMember: (uuid: string) => void;
}) {
  return (
    <div>
      <PageTitle
        note={overview ? `달성된 업적 ${overview.summary.unlockedAchievements} / ${overview.summary.totalAchievements}` : undefined}
      >
        업적
      </PageTitle>
      <Ranking ranking={ranking} onOpenMember={onOpenMember} />
      <AchievementGrid items={overview?.items ?? null} onOpen={onOpen} />
      {openId ? (
        <AchievementModal
          item={overview?.items.find((item) => item.id === openId) ?? null}
          detail={detail?.id === openId ? detail : null}
          onClose={onClose}
          onOpenMember={onOpenMember}
        />
      ) : null}
    </div>
  );
}

function Ranking({ ranking, onOpenMember }: { ranking: RankingItem[] | null; onOpenMember: (uuid: string) => void }) {
  const [showAll, setShowAll] = useState(false);
  const shown = showAll ? ranking : ranking?.slice(0, TOP);
  return (
    <Card className="mb-3 p-4">
      <CardTitle>점수 순위</CardTitle>
      <table className="mt-1 w-full text-sm">
        <thead className="text-xs text-muted-foreground">
          <tr className="border-b border-border [&>th]:whitespace-nowrap [&>th]:py-2 [&>th]:font-semibold">
            <th className="pr-4 text-left">순위</th>
            <th className="text-left">멤버</th>
            <th className="text-right">달성</th>
            <th className="min-w-16 pl-4 text-right">점수</th>
          </tr>
        </thead>
        <tbody>
          {shown?.map((entry) => (
            <tr
              key={entry.uuid}
              tabIndex={0}
              onClick={() => onOpenMember(entry.uuid)}
              onKeyDown={(event) => event.key === "Enter" && onOpenMember(entry.uuid)}
              className="cursor-pointer border-b border-border last:border-b-0 hover:bg-accent/60"
            >
              <td className={cn("py-2 font-bold", entry.rank === 1 && "text-warn")}>{entry.rank}</td>
              <td className="w-full max-w-0 py-2">
                <span className="flex items-center gap-2.5">
                  <PlayerAvatar uuid={entry.uuid} label={memberLabel(entry)} size={24} />
                  <b className="truncate">{memberLabel(entry)}</b>
                </span>
              </td>
              <td className="whitespace-nowrap py-2 pl-3 text-right text-muted-foreground">{entry.unlockedAchievements}개</td>
              <td className="py-2 text-right font-bold tabular-nums">{formatNumber(entry.score)}</td>
            </tr>
          ))}
        </tbody>
      </table>
      {ranking === null ? <Empty>불러오는 중…</Empty> : ranking.length === 0 ? <Empty>아직 없습니다.</Empty> : null}
      {ranking && ranking.length > TOP ? (
        <button type="button" onClick={() => setShowAll(!showAll)} className="mt-2 text-sm font-semibold text-primary hover:underline">
          {showAll ? `${TOP}명만 보기` : `${ranking.length}명 모두 보기`}
        </button>
      ) : null}
    </Card>
  );
}

function AchievementGrid({ items, onOpen }: { items: AchievementListItem[] | null; onOpen: (achievementId: string) => void }) {
  const [query, setQuery] = useState("");
  const [filter, setFilter] = useState<keyof typeof FILTER>("all");
  const [sort, setSort] = useState<keyof typeof SORT>("base");
  const shown = useMemo(() => {
    const text = query.trim().toLowerCase();
    return (items ?? [])
      .filter((item) => `${item.name} ${item.description}`.toLowerCase().includes(text))
      .filter((item) => filter === "all" || (filter === "done") === item.clearCount > 0)
      .sort(ORDER[sort]);
  }, [items, query, filter, sort]);

  return (
    <Card className="p-4">
      <CardTitle>업적별 달성</CardTitle>
      <div className="mb-3 mt-2 flex flex-wrap items-center gap-2">
        <SearchInput value={query} onChange={setQuery} placeholder="업적 검색" />
        <Segment label="업적 골라 보기" options={FILTER} value={filter} onChange={setFilter} />
        <Segment label="업적 순서" options={SORT} value={sort} onChange={setSort} />
      </div>
      {items === null ? <Empty>불러오는 중…</Empty> : shown.length === 0 ? <Empty>맞는 업적이 없습니다.</Empty> : null}
      <div className="grid grid-cols-[repeat(auto-fill,minmax(8.5rem,1fr))] gap-2.5">
        {shown.map((item) => (
          <button
            key={item.id}
            type="button"
            onClick={() => onOpen(item.id)}
            title={item.description}
            className="flex min-w-0 flex-col items-center gap-2 rounded-xl border border-border p-3 text-center hover:border-primary/50 hover:bg-accent/40"
          >
            <AchievementIcon url={item.icon} tier={item.tier} />
            <b className="line-clamp-2 min-h-10 w-full break-keep text-sm leading-5">{item.name}</b>
            <span className={cn("text-xs", item.clearCount > 0 ? "font-semibold text-ok" : "text-muted-foreground")}>
              {item.clearCount > 0 ? `${item.clearCount}명 달성` : "아직 없음"} · {item.points}점
            </span>
          </button>
        ))}
      </div>
    </Card>
  );
}
