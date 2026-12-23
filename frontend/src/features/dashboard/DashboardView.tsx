import type { ReactNode } from "react";
import { PlayerAvatar } from "../../components/ui/avatar";
import { Card, CardTitle } from "../../components/ui/card";
import { Bar, Empty, Tag, type Tone } from "../../components/ui/parts";
import type { DashboardData, ServerStatus } from "../../types";
import { formatBytes, formatCoordinates, formatDate, formatDuration, formatRelativeTime, worldName } from "../members/formatters";
import { buildHashRoute } from "../navigation/routes";
import { LogBox } from "../server/LogBox";

function Stat({ label, value, sub, children }: { label: string; value: ReactNode; sub?: ReactNode; children?: ReactNode }) {
  return (
    <Card className="p-4">
      <p className="mb-1.5 text-[13px] font-semibold text-muted-foreground">{label}</p>
      <p className="flex flex-wrap items-baseline gap-x-1.5 text-2xl font-extrabold leading-8">
        {value}
        {sub ? <span className="text-sm font-semibold text-muted-foreground">{sub}</span> : null}
      </p>
      {children}
    </Card>
  );
}

function Small({ children }: { children: ReactNode }) {
  return <p className="mt-1 text-xs text-muted-foreground">{children}</p>;
}

function tpsState(tps: number): [string, Tone] {
  return tps >= 19 ? ["정상", "ok"] : tps >= 15 ? ["조금 느림", "warn"] : ["느림", "bad"];
}

/** "3.4" and "GB", so that the unit can be small. */
function split(bytes: number | null | undefined) {
  const [value, unit] = formatBytes(bytes).split(" ");
  return { value, unit };
}

function Stats({ data }: { data: DashboardData | null }) {
  const status: ServerStatus | undefined = data?.status;
  const inNether = data?.online.filter((player) => worldName(player.world) === "네더").length ?? 0;
  const tps = status?.tps ?? null;
  const memory = split(status?.minecraftMemoryBytes);
  const memoryMax = status?.minecraftMaxMemoryBytes ?? null;
  const memoryPercent = memoryMax && status?.minecraftMemoryBytes ? (status.minecraftMemoryBytes / memoryMax) * 100 : null;
  const disk = status?.disk ?? null;
  const diskPercent = disk ? (1 - disk.freeBytes / disk.totalBytes) * 100 : null;
  const free = split(disk?.freeBytes);
  const backup = data?.latestBackup ?? null;
  const started = status?.startedAt ?? null;
  return (
    <div className="grid grid-cols-2 gap-3 md:grid-cols-3 xl:grid-cols-6">
      <Stat label="접속자" value={data ? data.onlineCount : "-"} sub={data ? `/ ${data.memberCount}명` : null}>
        <Small>{inNether > 0 ? `${inNether}명이 네더에 있음` : "네더에는 아무도 없음"}</Small>
      </Stat>
      <Stat label="TPS" value={tps === null ? "-" : tps.toFixed(1)} sub={tps === null ? null : <Tag tone={tpsState(tps)[1]}>{tpsState(tps)[0]}</Tag>}>
        <Small>20이 가장 좋음</Small>
      </Stat>
      <Stat
        label="마크 메모리"
        value={memory.value}
        sub={memory.unit ? (memoryMax ? `${memory.unit} / ${formatBytes(memoryMax)}` : memory.unit) : null}
      >
        {memoryPercent === null ? null : <Bar percent={memoryPercent} />}
      </Stat>
      <Stat label="최근 백업" value={formatRelativeTime(backup?.createdAt ?? null) ?? "-"}>
        {backup ? (
          <Small>
            {formatDate(backup.createdAt)} · {formatBytes(backup.sizeBytes)}
          </Small>
        ) : null}
      </Stat>
      <Stat label="디스크 남은 용량" value={free.value} sub={disk ? `${free.unit} / ${formatBytes(disk.totalBytes)}` : null}>
        {diskPercent === null ? null : <Bar percent={diskPercent} warn={diskPercent >= 80} />}
      </Stat>
      <Stat label="서버 켜진 시간" value={started ? formatDuration((Date.now() - new Date(started).getTime()) / 1000) : "-"}>
        {started ? <Small>{formatDate(started)}부터</Small> : null}
      </Stat>
    </div>
  );
}

export function DashboardView({ data, onOpenMember }: { data: DashboardData | null; onOpenMember: (uuid: string) => void }) {
  return (
    <div className="flex min-h-full flex-col gap-3 lg:h-full">
      <h1 className="mb-1 text-xl font-bold">대시보드</h1>
      <Stats data={data} />
      <div className="grid min-w-0 gap-3 lg:min-h-[260px] lg:flex-1 lg:grid-cols-[1fr_1.4fr]">
        <Card className="flex min-h-0 min-w-0 flex-col p-4">
          <CardTitle>
            지금 접속자 <span className="font-normal text-muted-foreground">{data ? `${data.online.length}명` : ""}</span>
          </CardTitle>
          <div className="mt-1 min-h-0 flex-1 overflow-auto">
            {data?.online.length === 0 ? <Empty>접속한 사람이 없습니다.</Empty> : null}
            {data?.online.map((player) => {
              const label = player.displayName ?? player.name;
              return (
                <button
                  key={player.uuid}
                  type="button"
                  onClick={() => onOpenMember(player.uuid)}
                  className="flex w-full items-center gap-2.5 rounded-lg border-t border-border px-1 py-2 text-left first:border-t-0 hover:bg-accent/60"
                >
                  <PlayerAvatar uuid={player.uuid} label={label} />
                  <span className="min-w-0 truncate text-sm font-bold">{label}</span>
                  <span className="ml-auto shrink-0 text-right text-xs text-muted-foreground">
                    {worldName(player.world)}
                    <br />
                    {player.x === null ? "" : formatCoordinates({ x: player.x, y: player.y ?? 0, z: player.z ?? 0 })}
                  </span>
                </button>
              );
            })}
          </div>
        </Card>
        <Card className="flex min-h-0 min-w-0 flex-col p-4">
          <CardTitle
            right={
              <a href={buildHashRoute({ section: "manage" })} className="text-xs font-semibold text-primary hover:underline">
                관리 탭에서 전체 보기
              </a>
            }
          >
            최근 로그
          </CardTitle>
          <LogBox lines={data?.logs.items ?? []} empty={data ? "표시할 로그가 없습니다." : "불러오는 중…"} className="mt-2 h-52 lg:h-auto lg:flex-1" />
        </Card>
      </div>
    </div>
  );
}
