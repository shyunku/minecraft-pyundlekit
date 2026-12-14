import { Medal, Trophy } from "lucide-react";
import { BackLink } from "../../components/navigation/BackLink";
import { Card, CardContent, CardHeader, CardTitle } from "../../components/ui/card";
import type { AchievementOverview } from "../../types";
import { formatPercentage, formatShortPercentage } from "./formatters";

function ProgressBar({
  value
}: {
  value: number;
}) {
  return (
    <div className="h-2.5 w-full overflow-hidden rounded-full bg-muted">
      <div
        className="h-full rounded-full bg-emerald-500 transition-[width]"
        style={{ width: `${Math.max(0, Math.min(100, value))}%` }}
      />
    </div>
  );
}

export function AchievementOverviewView({
  data,
  loading,
  onBack,
  onOpenDetail
}: {
  data: AchievementOverview | null;
  loading: boolean;
  onBack: () => void;
  onOpenDetail: (achievementId: string) => void;
}) {
  return (
    <div className="space-y-4">
      <BackLink onClick={onBack} />

      <div className="px-1 pt-2">
        <div className="flex items-center gap-3">
          <div className="rounded-2xl bg-emerald-500/10 p-3 text-emerald-600">
            <Trophy className="h-5 w-5" />
          </div>
          <div>
            <h1 className="text-3xl font-semibold tracking-tight text-foreground">업적 관리</h1>
            <p className="text-sm text-muted-foreground">등록 멤버 기준 업적 현황</p>
          </div>
        </div>
      </div>

      <Card>
        <CardHeader>
          <CardTitle>요약</CardTitle>
        </CardHeader>
        <CardContent className="space-y-4">
          <div className="flex items-center justify-between gap-4">
            <div className="space-y-1">
              <p className="text-sm text-muted-foreground">업적 현황</p>
              <p className="text-2xl font-semibold tracking-tight">
                <span className="text-emerald-600">{data?.summary.unlockedAchievements ?? 0}</span>
                <span className="mx-1 text-muted-foreground">/</span>
                <span>{data?.summary.totalAchievements ?? 0}</span>
                <span className="ml-2 text-base text-muted-foreground">
                  ({formatPercentage(data?.summary.completionRate ?? 0)})
                </span>
              </p>
            </div>
            <div className="rounded-2xl bg-emerald-500/10 p-3 text-emerald-600">
              <Medal className="h-5 w-5" />
            </div>
          </div>
          <ProgressBar value={data?.summary.completionRate ?? 0} />
        </CardContent>
      </Card>

      <Card>
        <CardHeader>
          <CardTitle>업적 목록</CardTitle>
        </CardHeader>
        <CardContent className="space-y-3">
          {loading && !data ? (
            <div className="rounded-2xl border border-dashed border-border bg-muted/40 p-5 text-sm text-muted-foreground">
              업적 목록을 불러오는 중입니다.
            </div>
          ) : null}

          {data?.items.map((item) => (
            <button
              key={item.id}
              type="button"
              className="w-full rounded-2xl border border-border/70 px-4 py-3 text-left transition hover:border-border"
              style={{ opacity: item.clearCount === 0 ? 0.4 : 1 }}
              onClick={() => onOpenDetail(item.id)}
            >
              <div className="space-y-2">
                <div className="flex min-w-0 items-center gap-2">
                  <p className="min-w-0 truncate text-sm font-semibold text-foreground">
                    {item.name}
                  </p>
                  <span className="shrink-0 text-sm font-semibold text-emerald-600">
                    ({item.clearCount}명)
                  </span>
                </div>
                <div className="flex items-center">
                  <div className="min-w-0 flex-1">
                    <ProgressBar value={item.clearRate} />
                  </div>
                  <span
                    className="ml-[10px] shrink-0 text-right text-sm font-medium text-muted-foreground"
                    style={{ width: "50px" }}
                  >
                    {formatShortPercentage(item.clearRate)}
                  </span>
                </div>
              </div>
            </button>
          ))}
        </CardContent>
      </Card>
    </div>
  );
}
