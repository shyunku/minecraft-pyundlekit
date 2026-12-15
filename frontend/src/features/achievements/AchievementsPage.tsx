import { useMemo, useState } from "react";
import { PlayerAvatar } from "../../components/ui/avatar";
import { Card } from "../../components/ui/card";
import { Input } from "../../components/ui/input";
import type { AchievementOverview, RankingItem } from "../../types";
import { PageTitle } from "../layout/AppShell";
import { resolveApiBaseUrl } from "../../api";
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
      <div className="grid gap-3">
        <Card className="p-4">
          <div className="mb-2 flex items-center gap-2.5 text-sm font-semibold text-muted-foreground">
            <span>점수 랭킹</span>
            <span className="ml-auto w-20 text-right">달성 개수</span>
            <span className="w-20 text-right">업적 점수</span>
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
              <b className="truncate">{memberLabel(entry)}</b>
              <span className="ml-auto w-20 text-right text-sm text-muted-foreground">{entry.unlockedAchievements}개</span>
              <b className="w-20 text-right">{entry.score.toLocaleString("ko-KR")}</b>
            </button>
          ))}
        </Card>
        <Card className="p-4">
          <div className="mb-3 flex items-center justify-between gap-2">
            <span className="text-sm font-semibold text-muted-foreground">업적별 달성</span>
            <Input value={query} onChange={(event) => setQuery(event.target.value)} placeholder="업적 검색" className="h-8 w-44" />
          </div>
          {items.length === 0 ? <p className="py-6 text-center text-sm text-muted-foreground">맞는 업적이 없습니다.</p> : null}
          <div className="grid grid-cols-1 gap-2.5 sm:grid-cols-2 lg:grid-cols-3 2xl:grid-cols-4">
            {items.map((item) => (
              <button
                key={item.id}
                type="button"
                onClick={() => onOpenAchievement(item.id)}
                className="flex min-w-0 flex-col gap-2 rounded-xl border border-border bg-card p-3 text-left transition hover:border-primary/50 hover:bg-accent/40"
                title={item.description}
              >
                <span className="flex items-center gap-2.5">
                  <AchievementIcon url={item.icon} />
                  <b className="min-w-0 flex-1 truncate text-sm">{item.name}</b>
                  <span className="shrink-0 text-xs font-semibold text-muted-foreground">{item.points}점</span>
                </span>
                <span className="h-1.5 overflow-hidden rounded bg-border">
                  <span className="block h-full bg-primary" style={{ width: `${item.clearRate}%` }} />
                </span>
                <span className="flex items-center justify-between gap-2 text-xs text-muted-foreground">
                  <span className="shrink-0">
                    {item.clearCount}/{item.totalRegisteredMembers} 달성
                  </span>
                  <span className="min-w-0 truncate text-right">
                    {item.clearers.length === 0
                      ? "아직 없음"
                      : item.clearers.slice(0, 3).map((clearer, index) => (
                          <span key={`${clearer.memberId}-${index}`} className={index === 0 ? "font-semibold text-amber-600" : ""}>
                            {index > 0 ? ", " : ""}
                            {clearer.playerName}
                          </span>
                        ))}
                    {item.clearers.length > 3 ? ` 외 ${item.clearers.length - 3}명` : ""}
                  </span>
                </span>
              </button>
            ))}
          </div>
        </Card>
      </div>
    </div>
  );
}

// Item textures are 16px pixel art; animated ones are vertical strips, so only the top frame shows.
function AchievementIcon({ url }: { url: string | null }) {
  if (!url) {
    return <span className="h-7 w-7 shrink-0 rounded-md bg-muted" />;
  }
  return (
    <span className="flex h-8 w-8 shrink-0 items-center justify-center rounded-lg bg-muted/70">
      <span
        aria-hidden
        className="h-6 w-6"
        style={{
          backgroundImage: `url(${resolveApiBaseUrl()}${url})`,
          backgroundSize: "100% auto",
          backgroundPosition: "top",
          backgroundRepeat: "no-repeat",
          imageRendering: "pixelated"
        }}
      />
    </span>
  );
}
