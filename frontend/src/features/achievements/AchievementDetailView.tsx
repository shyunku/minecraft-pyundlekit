import { BadgeCheck } from "lucide-react";
import { BackLink } from "../../components/navigation/BackLink";
import { Card, CardContent, CardHeader, CardTitle } from "../../components/ui/card";
import type { AchievementDetailData } from "../../types";
import { formatDateTime, formatPercentage } from "./formatters";

export function AchievementDetailView({
  data,
  loading,
  onBack,
  onOpenMemberDetail
}: {
  data: AchievementDetailData | null;
  loading: boolean;
  onBack: () => void;
  onOpenMemberDetail: (memberId: string) => void;
}) {
  return (
    <div className="space-y-4">
      <BackLink onClick={onBack} />

      <div className="grid gap-4 lg:grid-cols-[minmax(0,2fr)_minmax(0,1fr)]">
        <Card>
          <CardHeader>
            <CardTitle>{data?.name ?? "업적"}</CardTitle>
          </CardHeader>
          <CardContent>
            <p className="text-sm text-muted-foreground">
              {data?.description ?? "업적 정보를 불러오는 중입니다."}
            </p>
          </CardContent>
        </Card>

        <Card>
          <CardHeader>
            <CardTitle>클리어 현황</CardTitle>
          </CardHeader>
          <CardContent className="space-y-2">
            <div className="flex items-center justify-between gap-4 text-sm">
              <span className="text-muted-foreground">클리어 수</span>
              <span className="font-semibold text-emerald-600">
                {data?.clearCount ?? 0}/{data?.totalRegisteredMembers ?? 0}
              </span>
            </div>
            <div className="flex items-center justify-between gap-4 text-sm">
              <span className="text-muted-foreground">클리어율</span>
              <span className="font-semibold text-muted-foreground">
                {formatPercentage(data?.clearRate ?? 0)}
              </span>
            </div>
          </CardContent>
        </Card>
      </div>

      <Card>
        <CardHeader>
          <CardTitle>달성한 유저</CardTitle>
        </CardHeader>
        <CardContent className="space-y-3">
          {loading && !data ? (
            <div className="rounded-2xl border border-dashed border-border bg-muted/40 p-5 text-sm text-muted-foreground">
              업적 상세를 불러오는 중입니다.
            </div>
          ) : null}

          {data?.clearers.length === 0 && !loading ? (
            <div className="rounded-2xl border border-dashed border-border bg-muted/40 p-5 text-sm text-muted-foreground">
              아직 달성한 유저가 없습니다.
            </div>
          ) : null}

          {data?.clearers.map((clearer) => (
            <button
              key={`${clearer.playerName}-${clearer.unlockedAt}`}
              type="button"
              className={`flex w-full items-center justify-between gap-4 rounded-2xl border border-border/70 px-4 py-3 text-left ${
                clearer.memberId ? "transition hover:border-border" : ""
              }`}
              onClick={() => {
                if (clearer.memberId !== null) {
                  onOpenMemberDetail(clearer.memberId);
                }
              }}
              disabled={clearer.memberId === null}
            >
              <div className="flex min-w-0 items-center gap-2">
                {clearer.isFirst ? (
                  <BadgeCheck className="h-4 w-4 shrink-0 text-emerald-500" />
                ) : null}
                <span
                  className={`truncate text-sm ${
                    clearer.isFirst
                      ? "font-semibold text-emerald-600"
                      : "font-medium text-foreground"
                  }`}
                >
                  {clearer.playerName}
                </span>
              </div>
              <span className="shrink-0 text-xs text-muted-foreground">
                {formatDateTime(clearer.unlockedAt)}
              </span>
            </button>
          ))}
        </CardContent>
      </Card>
    </div>
  );
}
