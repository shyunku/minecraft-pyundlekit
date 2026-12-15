import { PlayerAvatar } from "../../components/ui/avatar";
import { Card } from "../../components/ui/card";
import type { DashboardData } from "../../types";
import { PageTitle } from "../layout/AppShell";
import { formatBytes } from "../members/formatters";

function Stat({ label, value, sub }: { label: string; value: string; sub?: string }) {
  return (
    <Card className="p-4">
      <p className="mb-2 text-sm font-semibold text-muted-foreground">{label}</p>
      <p className="text-3xl font-extrabold">
        {value}
        {sub ? <span className="ml-1 text-sm font-semibold text-muted-foreground">{sub}</span> : null}
      </p>
    </Card>
  );
}

function formatClock(value: string) {
  return new Date(value).toLocaleTimeString("ko-KR", { hour: "2-digit", minute: "2-digit", hour12: false });
}

export function DashboardView({
  data,
  onOpenMember,
  onOpenLogs
}: {
  data: DashboardData | null;
  onOpenMember: (uuid: string) => void;
  onOpenLogs: () => void;
}) {
  const status = data?.status;
  const tps = status?.tps;
  return (
    <div className="flex min-h-full flex-col lg:h-full">
      <PageTitle>대시보드</PageTitle>
      <div className="grid grid-cols-2 gap-3 lg:grid-cols-4">
        <Stat label="접속자" value={data ? String(data.onlineCount) : "-"} sub={data ? `/ ${data.memberCount}` : undefined} />
        <Stat label="TPS" value={tps === null || tps === undefined ? "-" : tps.toFixed(1)} />
        <Stat
          label="마크 메모리"
          value={formatBytes(status?.minecraftMemoryBytes).replace(/ (GB|MB)$/, "")}
          sub={
            status?.minecraftMemoryBytes
              ? `${formatBytes(status.minecraftMemoryBytes).split(" ")[1]}${
                  status.minecraftMaxMemoryBytes ? ` / ${formatBytes(status.minecraftMaxMemoryBytes)}` : ""
                }`
              : undefined
          }
        />
        <Stat
          label="최근 백업"
          value={data?.latestBackup ? formatClock(data.latestBackup.createdAt) : "-"}
          sub={data?.latestBackup ? formatBytes(data.latestBackup.sizeBytes) : undefined}
        />
      </div>
      <div className="mt-3 grid gap-3 lg:min-h-0 lg:flex-1 lg:grid-cols-[1fr_1.4fr]">
        <Card className="flex min-h-0 min-w-0 flex-col p-4">
          <p className="mb-2 text-sm font-semibold text-muted-foreground">지금 접속자</p>
          <div className="min-h-0 flex-1 overflow-auto">
          {data && data.online.length === 0 ? (
            <p className="py-6 text-center text-sm text-muted-foreground">접속한 사람이 없습니다.</p>
          ) : null}
          {data?.online.map((player) => (
            <button
              key={player.uuid}
              type="button"
              onClick={() => onOpenMember(player.uuid)}
              className="flex w-full items-center gap-2.5 border-t border-border py-2 text-left first:border-t-0 hover:bg-accent/50"
            >
              <PlayerAvatar uuid={player.uuid} label={player.displayName ?? player.name} />
              <span className="truncate font-bold">{player.displayName ?? player.name}</span>
              <span className="ml-auto shrink-0 text-sm text-muted-foreground">
                {player.x === null ? "" : `${Math.round(player.x)}, ${Math.round(player.y ?? 0)}, ${Math.round(player.z ?? 0)}`}
              </span>
            </button>
          ))}
          </div>
        </Card>
        <Card className="flex min-h-0 min-w-0 flex-col p-4">
          <div className="mb-2 flex items-center justify-between">
            <p className="text-sm font-semibold text-muted-foreground">최근 로그</p>
            <button type="button" onClick={onOpenLogs} className="text-sm text-muted-foreground hover:text-foreground">
              관리 탭에서 전체 보기
            </button>
          </div>
          <div className="h-48 overflow-auto rounded-lg bg-log lg:h-auto lg:min-h-0 lg:flex-1 px-3 py-2 font-mono text-xs leading-5 text-slate-300">
            {data?.logs.items.map((line) => (
              <div key={line.index} className="whitespace-pre">
                {line.text}
              </div>
            ))}
          </div>
        </Card>
      </div>
    </div>
  );
}
