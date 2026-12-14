import type { ReactNode } from "react";
import { Drumstick, Heart } from "lucide-react";
import { BackLink } from "../../components/navigation/BackLink";
import { Button } from "../../components/ui/button";
import { Card, CardContent } from "../../components/ui/card";
import type { MemberDetail } from "../../types";
import { formatCoordinateTriplet, formatDate, formatDetailCoordinates } from "./formatters";

function DetailStrip({
  label,
  value,
  valueClassName,
  action,
  compact = false
}: {
  label: string;
  value: string;
  valueClassName?: string;
  action?: ReactNode;
  compact?: boolean;
}) {
  return (
    <div
      className={`flex items-center justify-between gap-4 rounded-2xl border border-border/70 bg-card px-4 ${
        compact ? "py-2" : "py-3"
      }`}
    >
      <p className="text-sm font-medium text-muted-foreground">{label}</p>
      {action ? (
        action
      ) : (
        <p className={`text-right text-sm font-semibold text-foreground ${valueClassName ?? ""}`}>
          {value}
        </p>
      )}
    </div>
  );
}

function AdminSwitch({
  checked,
  disabled,
  onChange
}: {
  checked: boolean;
  disabled?: boolean;
  onChange: (value: boolean) => void;
}) {
  return (
    <button
      type="button"
      role="switch"
      aria-checked={checked}
      disabled={disabled}
      onClick={() => onChange(!checked)}
      className={`relative inline-flex h-6 w-11 items-center rounded-full border transition ${
        checked
          ? "border-emerald-500 bg-emerald-500/90"
          : "border-border bg-muted"
      } ${disabled ? "cursor-not-allowed opacity-50" : ""}`}
    >
      <span
        className={`inline-block h-4 w-4 rounded-full bg-white shadow-sm transition ${
          checked ? "translate-x-6" : "translate-x-1"
        }`}
      />
    </button>
  );
}

function MeterIcon({
  fill,
  kind
}: {
  fill: 0 | 0.5 | 1;
  kind: "heart" | "food";
}) {
  const Icon = kind === "heart" ? Heart : Drumstick;
  const colorClassName = kind === "heart" ? "text-rose-500" : "text-amber-500";
  const clipWidth = fill === 1 ? "100%" : fill === 0.5 ? "50%" : "0%";

  return (
    <span className="relative inline-flex h-4 w-4 items-center justify-center">
      <Icon className="absolute h-4 w-4 text-muted-foreground/30" strokeWidth={2.2} />
      {fill > 0 ? (
        <span
          className="absolute inset-0 overflow-hidden"
          style={{ width: clipWidth }}
        >
          <Icon className={`h-4 w-4 fill-current ${colorClassName}`} strokeWidth={2.2} />
        </span>
      ) : null}
    </span>
  );
}

function StatMeter({
  kind,
  value
}: {
  kind: "heart" | "food";
  value: number | null;
}) {
  const bounded = Math.max(0, Math.min(20, value ?? 0));
  const displayUnits = kind === "heart" ? Math.ceil(bounded) : Math.round(bounded);
  const icons = Array.from({ length: 10 }, (_, index) => {
    const remaining = displayUnits - index * 2;
    if (remaining >= 2) {
      return 1;
    }

    if (remaining >= 1) {
      return 0.5;
    }

    return 0;
  }) as Array<0 | 0.5 | 1>;

  return (
    <div className="flex items-center justify-end gap-0.5">
      {icons.map((fill, index) => (
        <MeterIcon key={`${kind}-${index}`} kind={kind} fill={fill} />
      ))}
    </div>
  );
}

export function MemberDetailView({
  detail,
  loading,
  onBack,
  onOpenStatistics,
  onOpenAchievements,
  onToggleAdmin,
  updatingAdmin
}: {
  detail: MemberDetail | null;
  loading: boolean;
  onBack: () => void;
  onOpenStatistics: () => void;
  onOpenAchievements: () => void;
  onToggleAdmin: () => void;
  updatingAdmin: boolean;
}) {
  const isOnline = detail?.isOnline ?? false;
  const titleClassName = isOnline ? "text-emerald-600" : "text-muted-foreground";
  const dotClassName = isOnline ? "bg-emerald-500" : "bg-muted-foreground/40";

  return (
    <div className="space-y-4">
      <div className="flex min-h-10 items-center justify-between gap-4">
        <BackLink onClick={onBack} />
        {detail ? (
          <div className="flex h-10 items-center gap-3 text-sm font-medium text-muted-foreground">
            <span>관리자</span>
            <AdminSwitch
              checked={detail.isAdmin}
              disabled={updatingAdmin}
              onChange={() => onToggleAdmin()}
            />
          </div>
        ) : null}
      </div>

      <div className="px-1 pt-2">
        <div className="flex min-h-14 items-stretch justify-between gap-4">
          <div className="flex min-w-0 items-center gap-3">
            <span className={`ml-[5px] inline-block h-3 w-3 rounded-full ${dotClassName}`} />
            <h1 className={`truncate text-3xl font-semibold tracking-tight ${titleClassName}`}>
              {detail?.playerName ?? "플레이어"}
            </h1>
          </div>

          {detail ? (
            <div className="flex min-w-[168px] shrink-0 flex-col items-end justify-center rounded-2xl border border-border/70 bg-card px-3 py-2">
              <StatMeter kind="heart" value={detail.health} />
              <StatMeter kind="food" value={detail.foodLevel} />
            </div>
          ) : null}
        </div>
      </div>

      <Card>
        <CardContent className="space-y-3 p-4">
          {loading && !detail ? (
            <div className="rounded-2xl border border-dashed border-border bg-muted/40 p-4 text-sm text-muted-foreground">
              플레이어 정보를 불러오는 중입니다.
            </div>
          ) : null}

          {detail ? (
            <>
              <DetailStrip
                label="온라인 상태"
                value={detail.isOnline ? "온라인" : "오프라인"}
                valueClassName={detail.isOnline ? "text-emerald-600" : "text-muted-foreground"}
              />
              <DetailStrip label="XUID" value={detail.xuid ?? "-"} />
              <DetailStrip label="생성일" value={formatDate(detail.createdAt)} />
              <DetailStrip label="등록일" value={formatDate(detail.registeredAt)} />
              <DetailStrip label="마지막 접속" value={formatDate(detail.lastJoinedAt)} />
              <DetailStrip
                label="생성 좌표"
                value={formatCoordinateTriplet(detail.initialSpawnLocation)}
              />
              <DetailStrip
                label="현재 좌표"
                value={formatDetailCoordinates(detail)}
                valueClassName={detail.isOnline ? "text-amber-600" : "text-muted-foreground"}
              />
              <DetailStrip label="점수" value={`${detail.score.toLocaleString("ko-KR")}점`} />
              <DetailStrip
                label="통계"
                value=""
                compact
                action={
                  <Button
                    variant="outline"
                    size="sm"
                    className="h-7 min-h-0 rounded-md px-2.5 py-0 text-xs leading-none"
                    onClick={onOpenStatistics}
                  >
                    조회
                  </Button>
                }
              />
              <DetailStrip
                label="업적 현황"
                value=""
                compact
                action={
                  <Button
                    variant="outline"
                    size="sm"
                    className="h-7 min-h-0 rounded-md px-2.5 py-0 text-xs leading-none"
                    onClick={onOpenAchievements}
                  >
                    조회
                  </Button>
                }
              />
            </>
          ) : null}
        </CardContent>
      </Card>
    </div>
  );
}
