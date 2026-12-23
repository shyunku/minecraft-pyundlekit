import { Card, CardTitle } from "../../components/ui/card";
import { Empty, Row } from "../../components/ui/parts";
import type { MemberStatisticsItem, MemberStatisticsOverview } from "../../types";
import { formatDuration, formatNumber } from "./formatters";

function formatDistance(value: number) {
  return value >= 1000 ? `${(value / 1000).toLocaleString("ko-KR", { maximumFractionDigits: 1 })}km` : `${formatNumber(value)}m`;
}

function formatValue({ format, value }: MemberStatisticsItem) {
  if (typeof value !== "number") {
    return value ? "예" : "아니요";
  }
  switch (format) {
    case "score":
      return `${formatNumber(value)}점`;
    case "distance":
      return formatDistance(value);
    case "duration":
      return formatDuration(value);
    default:
      return formatNumber(value);
  }
}

export function MemberStatisticsView({ data }: { data: MemberStatisticsOverview | null }) {
  if (!data) {
    return <Empty>통계를 불러오는 중…</Empty>;
  }
  const { summary } = data;
  const totals = [
    ["총점", `${formatNumber(summary.totalScore)}점`],
    ["업적 점수", `${formatNumber(summary.achievementScore)}점`],
    ["활동 점수", `${formatNumber(summary.activityScore)}점`],
    ["달성한 업적", `${summary.unlockedAchievements}개`]
  ];
  return (
    <>
      <Card className="mb-3 grid grid-cols-2 overflow-hidden md:grid-cols-4">
        {totals.map(([label, value]) => (
          <div key={label} className="p-3.5">
            <p className="text-xs text-muted-foreground">{label}</p>
            <p className="text-lg font-bold">{value}</p>
          </div>
        ))}
      </Card>
      <div className="grid items-start gap-3 md:grid-cols-2">
        {data.categories.map((category) => (
          <Card key={category.id} className="px-4 pb-1 pt-3">
            <CardTitle>{category.title}</CardTitle>
            {category.items.map((item) => (
              <Row key={item.key} label={item.label}>
                {formatValue(item)}
              </Row>
            ))}
          </Card>
        ))}
      </div>
    </>
  );
}
