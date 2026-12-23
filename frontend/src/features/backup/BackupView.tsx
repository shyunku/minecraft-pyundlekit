import { Archive, LoaderCircle, Lock, Trash2 } from "lucide-react";
import type { ReactNode } from "react";
import { Button } from "../../components/ui/button";
import { Card } from "../../components/ui/card";
import { useAsk } from "../../components/ui/confirm";
import { Empty, PageTitle, Tag } from "../../components/ui/parts";
import type { BackupItem, BackupList, ServerStatus } from "../../types";
import { formatBytes, formatDate, formatRelativeTime } from "../members/formatters";

const KIND_LABEL = { hourly: "매시간", daily: "하루 1개", manual: "수동" } as const;

export function BackupView({
  data,
  disk,
  starting,
  onStart,
  onDelete
}: {
  data: BackupList | null;
  disk: ServerStatus["disk"];
  starting: boolean;
  onStart: () => void;
  onDelete: (item: BackupItem, includeRemote: boolean) => Promise<boolean>;
}) {
  const ask = useAsk();
  const running = Boolean(data?.running || starting);
  const items = data?.items ?? [];
  const latest = items[0] ?? null;

  function remove(item: BackupItem) {
    ask({
      title: "이 백업을 삭제할까요?",
      about: { icon: Archive },
      name: `${formatDate(item.createdAt)} · ${KIND_LABEL[item.kind]} · ${formatBytes(item.sizeBytes)}`,
      detail: item.file,
      text: "서버 백업은 되돌릴 수 없습니다. 구글 드라이브 사본은 휴지통으로 가서 30일 안에는 되살릴 수 있습니다.",
      yes: "삭제",
      danger: true,
      option: {
        label: "구글 드라이브 사본도 같이 지우기",
        textWhenOff: "서버 백업만 지웁니다. 되돌릴 수 없습니다. 구글 드라이브 사본은 그대로 남습니다."
      },
      onYes: (includeRemote) => onDelete(item, includeRemote)
    });
  }

  const kind = (item: BackupItem) => <Tag tone={item.kind === "manual" ? "primary" : "mute"}>{KIND_LABEL[item.kind]}</Tag>;
  const action = (item: BackupItem) =>
    item.kind === "manual" ? (
      <span
        className="inline-flex items-center gap-1 whitespace-nowrap text-xs text-muted-foreground"
        title="손으로 만든 백업은 실수로 지우지 않게 막아 뒀습니다. 서버에서 직접 지웁니다."
      >
        <Lock className="h-3.5 w-3.5" />
        여기서 못 지움
      </span>
    ) : (
      <Button variant="dangerOutline" size="sm" disabled={running} onClick={() => remove(item)}>
        <Trash2 className="h-4 w-4" />
        삭제
      </Button>
    );

  return (
    <div className="max-w-5xl">
      <PageTitle
        right={
          <Button disabled={!data?.available || running} onClick={onStart}>
            {running ? <LoaderCircle className="h-4 w-4 animate-spin" /> : <Archive className="h-4 w-4" />}
            {running ? "백업 중…" : "지금 백업"}
          </Button>
        }
      >
        백업
      </PageTitle>
      <Card className="mb-3 grid grid-cols-2 divide-border sm:flex sm:divide-x">
        <Summary label="최근 백업" value={formatRelativeTime(latest?.createdAt ?? null) ?? "-"} sub={latest ? formatDate(latest.createdAt) : ""} />
        <Summary
          label="백업 수"
          value={data ? `${items.length}개` : "-"}
          sub={items.length > 0 ? `합계 ${formatBytes(items.reduce((sum, item) => sum + item.sizeBytes, 0))}` : ""}
        />
        <Summary label="디스크 남은 용량" value={formatBytes(disk?.freeBytes)} sub={disk ? `/ ${formatBytes(disk.totalBytes)}` : ""} />
      </Card>
      <Card>
        {data === null ? (
          <Empty>불러오는 중…</Empty>
        ) : !data.available ? (
          <Empty>백업 목록을 읽을 수 없습니다(서버 설정 필요).</Empty>
        ) : items.length === 0 ? (
          <Empty>백업이 없습니다.</Empty>
        ) : (
          <>
            <table className="hidden w-full text-sm md:table">
              <thead className="text-left text-xs text-muted-foreground">
                <tr className="border-b border-border [&>th]:font-semibold">
                  <th className="py-2.5 pl-4 pr-3">시각</th>
                  <th className="px-3">종류</th>
                  <th className="px-3 text-right">크기</th>
                  <th className="px-3">파일</th>
                  <th className="pr-4" />
                </tr>
              </thead>
              <tbody>
                {items.map((item) => (
                  <tr key={`${item.kind}/${item.file}`} className="border-b border-border last:border-b-0">
                    <td className="whitespace-nowrap py-2 pl-4 pr-3">
                      <b>{formatDate(item.createdAt)}</b>
                      <span className="ml-2 text-xs text-muted-foreground">{formatRelativeTime(item.createdAt)}</span>
                    </td>
                    <td className="px-3">{kind(item)}</td>
                    <td className="whitespace-nowrap px-3 text-right tabular-nums text-muted-foreground">{formatBytes(item.sizeBytes)}</td>
                    <td className="px-3 font-mono text-xs text-muted-foreground">{item.file}</td>
                    <td className="h-12 pr-4 text-right">{action(item)}</td>
                  </tr>
                ))}
              </tbody>
            </table>
            <div className="md:hidden">
              {items.map((item) => (
                <div key={`${item.kind}/${item.file}`} className="flex items-center gap-3 border-b border-border px-4 py-3 last:border-b-0">
                  <div className="min-w-0 flex-1">
                    <p className="flex items-center gap-2 text-sm">
                      <b>{formatDate(item.createdAt)}</b>
                      {kind(item)}
                    </p>
                    <p className="mt-0.5 text-xs text-muted-foreground">
                      {formatRelativeTime(item.createdAt)} · {formatBytes(item.sizeBytes)}
                    </p>
                  </div>
                  {action(item)}
                </div>
              ))}
            </div>
          </>
        )}
      </Card>
      <dl className="mt-3 grid gap-x-6 gap-y-1 text-[13px] text-muted-foreground sm:grid-cols-[auto_1fr] [&>dt]:font-bold [&>dt]:text-foreground">
        <dt>매시간</dt>
        <dd>사람이 있었을 때만 만듭니다. 서버에 최근 24개, 구글 드라이브에 7일.</dd>
        <dt>하루 1개</dt>
        <dd>서버에 7일. 구글 드라이브에는 하루 1개씩 7개, 그 전 것은 주 1개씩 4개.</dd>
        <dt>되돌리기</dt>
        <dd>서버를 멈춰야 해서 이 화면에서는 할 수 없습니다.</dd>
      </dl>
    </div>
  );
}

function Summary({ label, value, sub }: { label: string; value: ReactNode; sub: ReactNode }) {
  return (
    <div className="min-w-0 flex-1 px-4 py-3">
      <p className="text-xs font-semibold text-muted-foreground">{label}</p>
      <p className="mt-0.5 text-base font-bold">
        {value} <span className="whitespace-nowrap text-xs font-normal text-muted-foreground">{sub}</span>
      </p>
    </div>
  );
}
