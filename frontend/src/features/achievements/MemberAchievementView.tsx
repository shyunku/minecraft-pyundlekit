import { Card } from "../../components/ui/card";
import { Bar, Empty, Tag } from "../../components/ui/parts";
import type { MemberAchievementOverview } from "../../types";
import { formatDate } from "../members/formatters";

export function MemberAchievementView({
  data,
  onOpenDetail
}: {
  data: MemberAchievementOverview | null;
  onOpenDetail: (achievementId: string) => void;
}) {
  if (!data) {
    return <Empty>업적을 불러오는 중…</Empty>;
  }
  const { unlockedAchievements, totalAchievements, completionRate } = data.summary;
  return (
    <>
      <Card className="mb-3 p-4">
        <div className="flex items-baseline gap-2">
          <span className="text-sm text-muted-foreground">달성</span>
          <b className="text-xl">{unlockedAchievements}</b>
          <span className="text-sm text-muted-foreground">
            / {totalAchievements} ({Math.round(completionRate)}%)
          </span>
        </div>
        <Bar percent={completionRate} />
      </Card>
      <Card>
        {data.items.length === 0 ? <Empty>아직 달성한 업적이 없습니다.</Empty> : null}
        {data.items.map((item) => (
          <button
            key={item.achievementId}
            type="button"
            onClick={() => onOpenDetail(item.achievementId)}
            className="flex w-full items-center gap-3 border-b border-border px-4 py-2.5 text-left last:border-b-0 hover:bg-accent/60"
          >
            <span className="min-w-0 flex-1 truncate text-sm font-semibold">{item.achievementName}</span>
            {item.isFirst ? <Tag tone="warn">서버 최초</Tag> : null}
            <span className="shrink-0 text-xs text-muted-foreground">{formatDate(item.unlockedAt)}</span>
          </button>
        ))}
      </Card>
    </>
  );
}
