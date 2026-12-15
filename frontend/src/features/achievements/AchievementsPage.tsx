import { useMemo, useState } from "react";
import { PlayerAvatar } from "../../components/ui/avatar";
import { Card } from "../../components/ui/card";
import { Input } from "../../components/ui/input";
import type { AchievementListItem, AchievementOverview, RankingItem } from "../../types";
import { AchievementModal } from "./AchievementModal";
import { PageTitle } from "../layout/AppShell";
import { resolveApiBaseUrl } from "../../api";
import { memberLabel } from "../members/formatters";

export function AchievementsPage({
  ranking,
  overview,
  onOpenMember
}: {
  ranking: RankingItem[] | null;
  overview: AchievementOverview | null;
  onOpenMember: (uuid: string) => void;
}) {
  const [query, setQuery] = useState("");
  const [open, setOpen] = useState<AchievementListItem | null>(null);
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
          <div className="grid grid-cols-[repeat(auto-fill,minmax(8.5rem,1fr))] gap-2.5">
            {items.map((item) => (
              <button
                key={item.id}
                type="button"
                onClick={() => setOpen(item)}
                className="flex aspect-[5/6] min-w-0 flex-col items-center justify-center gap-2 rounded-2xl border border-border bg-card p-3 text-center transition hover:border-primary/50 hover:bg-accent/40"
                title={item.description}
              >
                <AchievementIcon url={item.icon} tier={item.tier} size="lg" />
                <b className="line-clamp-2 w-full break-keep text-sm leading-snug">{item.name}</b>
                <span className={`text-xs ${item.clearCount > 0 ? "font-semibold text-emerald-600" : "text-muted-foreground"}`}>
                  {item.clearCount > 0 ? `${item.clearCount}명 달성` : "아직 없음"}
                </span>
              </button>
            ))}
          </div>
        </Card>
      </div>
      {open ? (
        <AchievementModal
          item={open}
          onClose={() => setOpen(null)}
          onOpenMember={(uuid) => {
            setOpen(null);
            onOpenMember(uuid);
          }}
        />
      ) : null}
    </div>
  );
}

// Item textures are 16px pixel art; animated ones are vertical strips, so only the top frame shows.
const NUMERALS = ["I", "II", "III", "IV", "V", "VI", "VII", "VIII", "IX", "X"];

// Achievements of one stat share an item and show their tier like the in-game menu does.
export function AchievementIcon({ url, tier = 0, size = "sm" }: { url: string | null; tier?: number; size?: "sm" | "lg" }) {
  const box = size === "lg" ? "h-16 w-16 rounded-2xl" : "h-8 w-8 rounded-lg";
  const art = size === "lg" ? "h-12 w-12" : "h-6 w-6";
  if (!url) {
    return <span className={`${box} shrink-0 bg-muted`} />;
  }
  return (
    <span className={`relative flex ${box} shrink-0 items-center justify-center bg-muted/70`}>
      <span
        aria-hidden
        className={art}
        style={{
          backgroundImage: `url(${resolveApiBaseUrl()}${url})`,
          backgroundSize: "100% auto",
          backgroundPosition: "top",
          backgroundRepeat: "no-repeat",
          imageRendering: "pixelated"
        }}
      />
      {tier > 0 ? (
        <span
          className={`absolute font-bold leading-none text-white ${size === "lg" ? "bottom-1.5 right-2 text-sm" : "bottom-0.5 right-1 text-[10px]"}`}
          style={{ textShadow: "1px 1px 0 #3f3f3f, -1px 0 0 #3f3f3f, 0 -1px 0 #3f3f3f, 1px 0 0 #3f3f3f" }}
        >
          {NUMERALS[tier - 1] ?? tier}
        </span>
      ) : null}
    </span>
  );
}
