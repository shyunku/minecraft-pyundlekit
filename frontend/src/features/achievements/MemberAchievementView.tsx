import { Medal } from "lucide-react";
import { BackLink } from "../../components/navigation/BackLink";
import { Button } from "../../components/ui/button";
import { Card, CardContent, CardHeader, CardTitle } from "../../components/ui/card";
import type { MemberAchievementOverview } from "../../types";
import { formatPercentage } from "./formatters";
import { formatDate } from "../members/formatters";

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

export function MemberAchievementView({
  data,
  loading,
  onBack,
  onOpenDetail,
  onReset,
  embedded = false
}: {
  data: MemberAchievementOverview | null;
  loading: boolean;
  onBack: () => void;
  onOpenDetail: (achievementId: string) => void;
  onReset?: () => void;
  embedded?: boolean;
}) {
  return (
    <div className="space-y-4">
      {embedded ? null : <BackLink onClick={onBack} />}

      {embedded ? null : (
      <div className="px-1 pt-2">
        <div className="flex items-center gap-3">
          <div className="rounded-2xl bg-emerald-500/10 p-3 text-emerald-600">
            <Medal className="h-5 w-5" />
          </div>
          <div>
            <h1 className="text-3xl font-semibold tracking-tight text-foreground">
              {data?.memberName ?? "플레이어"} 업적
            </h1>
            <p className="text-sm text-muted-foreground">달성한 업적 목록</p>
          </div>
        </div>
      </div>
      )}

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
        <CardHeader className="flex flex-row items-center justify-between space-y-0">
          <CardTitle>업적 목록</CardTitle>
          {onReset ? (
            <Button
              type="button"
              variant="destructive"
              size="sm"
              onClick={onReset}
              disabled={loading || !data}
            >
              업적 초기화
            </Button>
          ) : null}
        </CardHeader>
        <CardContent className="space-y-3">
          {loading && !data ? (
            <div className="rounded-2xl border border-dashed border-border bg-muted/40 p-5 text-sm text-muted-foreground">
              업적 목록을 불러오는 중입니다.
            </div>
          ) : null}

          {data?.items.map((item) => (
            <button
              key={`${item.achievementId}-${item.unlockedAt}`}
              type="button"
              className="flex w-full items-center justify-between gap-4 rounded-2xl border border-border/70 px-4 py-3 text-left transition hover:border-border"
              onClick={() => onOpenDetail(item.achievementId)}
            >
              <div className="min-w-0">
                <p className="truncate text-sm font-semibold text-foreground">
                  {item.achievementName}
                  {item.isFirst ? (
                    <span className="ml-2 text-cyan-600">(최초)</span>
                  ) : null}
                </p>
              </div>
              <p className="shrink-0 text-sm text-muted-foreground">
                {formatDate(item.unlockedAt)}
              </p>
            </button>
          ))}

          {!loading && (data?.items.length ?? 0) === 0 ? (
            <div className="rounded-2xl border border-dashed border-border bg-muted/40 p-5 text-sm text-muted-foreground">
              아직 달성한 업적이 없습니다.
            </div>
          ) : null}
        </CardContent>
      </Card>
    </div>
  );
}
