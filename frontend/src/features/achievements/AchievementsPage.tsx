import { useMemo, useState } from "react";
import { PlayerAvatar } from "../../components/ui/avatar";
import { Card } from "../../components/ui/card";
import { Input } from "../../components/ui/input";
import type { AchievementOverview, RankingItem } from "../../types";
import { PageTitle } from "../layout/AppShell";
import { memberLabel } from "../members/formatters";

export function AchievementsPage({
  ranking,
  overview,
  onOpenMember,
  onOpenAchievement
}: {
  ranking: RankingItem[] | null;
  overview: AchievementOverview | null;
  onOpenMember: (uuid: string) => void;
  onOpenAchievement: (id: string) => void;
}) {
  const [query, setQuery] = useState("");
  const items = useMemo(() => {
    const needle = query.trim().toLowerCase();
    const list = overview?.items ?? [];
    return needle ? list.filter((item) => item.name.toLowerCase().includes(needle) || item.description.toLowerCase().includes(needle)) : list;
  }, [overview, query]);

  return (
    <div>
      <PageTitle
        note={overview ? `달성된 업적 ${overview.summary.unlockedAchievements} / ${overview.summary.totalAchievements}` : undefined}
      >
        업적
      </PageTitle>
      <div className="grid gap-3 lg:grid-cols-[1fr_1.3fr]">
        <Card className="self-start p-4">
          <div className="mb-2 flex justify-between text-sm font-semibold text-muted-foreground">
            <span>점수 랭킹</span>
            <span className="font-normal">관리자 페이지에서만 보임</span>
          </div>
          {ranking?.length === 0 ? <p className="py-6 text-center text-sm text-muted-foreground">아직 없습니다.</p> : null}
          {ranking?.map((entry) => (
            <button
              key={entry.uuid}
              type="button"
              onClick={() => onOpenMember(entry.uuid)}
              className="flex w-full items-center gap-2.5 border-t border-border py-2 text-left first:border-t-0 hover:bg-accent/50"
            >
              <b className={`w-6 ${entry.rank === 1 ? "text-amber-600" : ""}`}>{entry.rank}</b>
              <PlayerAvatar uuid={entry.uuid} label={memberLabel(entry)} />
              <b>{memberLabel(entry)}</b>
              <span className="ml-auto text-sm text-muted-foreground">{entry.unlockedAchievements}개</span>
              <b className="w-20 text-right">{entry.score.toLocaleString("ko-KR")}</b>
            </button>
          ))}
        </Card>
        <Card className="p-4">
          <div className="mb-2 flex items-center justify-between gap-2">
            <span className="text-sm font-semibold text-muted-foreground">업적별 달성</span>
            <Input value={query} onChange={(event) => setQuery(event.target.value)} placeholder="업적 검색" className="h-8 w-44" />
          </div>
          <div className="max-h-[calc(100vh-13rem)] overflow-auto pr-1">
            {items.map((item) => (
              <button
                key={item.id}
                type="button"
                onClick={() => onOpenAchievement(item.id)}
                className="flex w-full items-center gap-3 border-t border-border py-2 text-left first:border-t-0 hover:bg-accent/50"
                title={item.description}
              >
                <b className="w-36 truncate text-sm">{item.name}</b>
                <span className="h-1.5 flex-1 overflow-hidden rounded bg-border">
                  <span className="block h-full bg-primary" style={{ width: `${item.clearRate}%` }} />
                </span>
                <span className="w-12 text-right text-sm text-muted-foreground">
                  {item.clearCount}/{item.totalRegisteredMembers}
                </span>
                <span className="w-12 text-right text-xs text-muted-foreground">{item.points}점</span>
              </button>
            ))}
          </div>
        </Card>
      </div>
    </div>
  );
}
