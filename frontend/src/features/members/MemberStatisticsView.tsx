import { BarChart3 } from "lucide-react";
import { BackLink } from "../../components/navigation/BackLink";
import { Card, CardContent, CardHeader, CardTitle } from "../../components/ui/card";
import type { MemberStatisticsCategory, MemberStatisticsItem, MemberStatisticsOverview } from "../../types";
import { formatPercentage } from "../achievements/formatters";

function formatDuration(value: number) {
  if (!Number.isFinite(value) || value <= 0) {
    return "0분";
  }

  const totalSeconds = Math.floor(value);
  const days = Math.floor(totalSeconds / 86400);
  const hours = Math.floor((totalSeconds % 86400) / 3600);
  const minutes = Math.floor((totalSeconds % 3600) / 60);

  if (days > 0) {
    return `${days}일 ${hours}시간`;
  }

  if (hours > 0) {
    return `${hours}시간 ${minutes}분`;
  }

  return `${minutes}분`;
}

function formatDistance(value: number) {
  if (!Number.isFinite(value) || value <= 0) {
    return "0m";
  }

  if (value >= 1000) {
    return `${(value / 1000).toLocaleString("ko-KR", {
      minimumFractionDigits: 0,
      maximumFractionDigits: 1
    })}km`;
  }

  return `${value.toLocaleString("ko-KR")}m`;
}

function formatStatisticValue(item: MemberStatisticsItem) {
  if (item.format === "boolean") {
    return item.value ? "예" : "아니오";
  }

  if (typeof item.value !== "number") {
    return String(item.value);
  }

  switch (item.format) {
    case "score":
      return `${item.value.toLocaleString("ko-KR")}점`;
    case "distance":
      return formatDistance(item.value);
    case "duration":
      return formatDuration(item.value);
    case "count":
    case "plain":
    default:
      return item.value.toLocaleString("ko-KR");
  }
}

function StatisticCategoryCard({
  category
}: {
  category: MemberStatisticsCategory;
}) {
  return (
    <Card>
      <CardHeader className="pb-3">
        <CardTitle>{category.title}</CardTitle>
      </CardHeader>
      <CardContent className="space-y-3">
        {category.items.map((item) => (
          <div
            key={item.key}
            className="flex items-center justify-between gap-4 rounded-2xl border border-border/70 bg-card px-4 py-3"
          >
            <p className="text-sm font-medium text-muted-foreground">{item.label}</p>
            <p className="text-right text-sm font-semibold text-foreground">
              {formatStatisticValue(item)}
            </p>
          </div>
        ))}
      </CardContent>
    </Card>
  );
}

export function MemberStatisticsView({
  data,
  loading,
  onBack,
  embedded = false
}: {
  data: MemberStatisticsOverview | null;
  loading: boolean;
  onBack: () => void;
  embedded?: boolean;
}) {
  return (
    <div className="space-y-4">
      {embedded ? null : <BackLink onClick={onBack} />}

      {embedded ? null : (
      <div className="px-1 pt-2">
        <div className="flex items-center gap-3">
          <div className="rounded-2xl bg-amber-500/10 p-3 text-amber-600">
            <BarChart3 className="h-5 w-5" />
          </div>
          <div>
            <h1 className="text-3xl font-semibold tracking-tight text-foreground">
              {data?.memberName ?? "플레이어"} 통계
            </h1>
            <p className="text-sm text-muted-foreground">관리자용 상세 통계</p>
          </div>
        </div>
      </div>
      )}

      <div className={`grid gap-4 ${embedded ? "grid-cols-2" : "md:grid-cols-2 xl:grid-cols-4"}`}>
        <Card>
          <CardContent className="space-y-1 p-4">
            <p className="text-sm text-muted-foreground">총점</p>
            <p className="text-2xl font-semibold tracking-tight text-foreground">
              {(data?.summary.totalScore ?? 0).toLocaleString("ko-KR")}점
            </p>
          </CardContent>
        </Card>
        <Card>
          <CardContent className="space-y-1 p-4">
            <p className="text-sm text-muted-foreground">업적 점수</p>
            <p className="text-2xl font-semibold tracking-tight text-emerald-600">
              {(data?.summary.achievementScore ?? 0).toLocaleString("ko-KR")}점
            </p>
          </CardContent>
        </Card>
        <Card>
          <CardContent className="space-y-1 p-4">
            <p className="text-sm text-muted-foreground">활동 점수</p>
            <p className="text-2xl font-semibold tracking-tight text-amber-600">
              {(data?.summary.activityScore ?? 0).toLocaleString("ko-KR")}점
            </p>
          </CardContent>
        </Card>
        <Card>
          <CardContent className="space-y-1 p-4">
            <p className="text-sm text-muted-foreground">업적 현황</p>
            <p className="text-2xl font-semibold tracking-tight text-foreground">
              <span className="text-emerald-600">{data?.summary.unlockedAchievements ?? 0}</span>
              <span className="mx-1 text-muted-foreground">/</span>
              <span>{data?.summary.totalAchievements ?? 0}</span>
            </p>
            <p className="text-sm text-muted-foreground">
              {formatPercentage(data?.summary.completionRate ?? 0)}
            </p>
          </CardContent>
        </Card>
      </div>

      {loading && !data ? (
        <Card>
          <CardContent className="rounded-2xl border border-dashed border-border bg-muted/40 p-5 text-sm text-muted-foreground">
            통계를 불러오는 중입니다.
          </CardContent>
        </Card>
      ) : null}

      <div className={`grid gap-4 ${embedded ? "" : "xl:grid-cols-2"}`}>
        {data?.categories.map((category) => (
          <StatisticCategoryCard key={category.id} category={category} />
        ))}
      </div>
    </div>
  );
}
