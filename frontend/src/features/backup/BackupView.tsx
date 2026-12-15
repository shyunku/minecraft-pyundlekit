import { Button } from "../../components/ui/button";
import { Card } from "../../components/ui/card";
import type { BackupList } from "../../types";
import { PageTitle } from "../layout/AppShell";
import { formatBytes, formatDate } from "../members/formatters";

const KIND_LABEL = { hourly: "매시간", daily: "하루 1개", manual: "수동" } as const;

export function BackupView({
  data,
  starting,
  onStart
}: {
  data: BackupList | null;
  starting: boolean;
  onStart: () => void;
}) {
  return (
    <div className="max-w-3xl">
      <PageTitle>백업</PageTitle>
      <Card className="p-4">
        <div className="mb-2 flex items-center justify-between">
          <span className="text-sm font-semibold text-muted-foreground">월드 백업</span>
          <Button type="button" disabled={!data?.available || data.running || starting} onClick={onStart}>
            {data?.running || starting ? "백업 중…" : "지금 백업"}
          </Button>
        </div>
        {data && !data.available ? (
          <p className="py-6 text-center text-sm text-muted-foreground">백업 목록을 읽을 수 없습니다(서버 설정 필요).</p>
        ) : null}
        {data?.available && data.items.length === 0 ? (
          <p className="py-6 text-center text-sm text-muted-foreground">백업이 없습니다.</p>
        ) : null}
        {data?.items.map((item) => (
          <div key={`${item.kind}/${item.file}`} className="flex items-center gap-3 border-t border-border py-2.5 first:border-t-0">
            <b className="w-44 text-sm">{formatDate(item.createdAt)}</b>
            <span className="w-20 text-sm text-muted-foreground">{formatBytes(item.sizeBytes)}</span>
            <span className="rounded border border-border bg-background px-1.5 text-xs text-muted-foreground">
              {KIND_LABEL[item.kind]}
            </span>
            <span className="ml-auto truncate font-mono text-xs text-muted-foreground">{item.file}</span>
          </div>
        ))}
        <p className="mt-3 text-sm text-muted-foreground">
          매시간 자동 백업(사람이 있었을 때만), 최근 24개 + 하루 1개씩 7일 보관. 백업할 때마다 원격(구글 드라이브)에도 올라갑니다. 복원은
          서버를 멈춰야 해서 SSH로만 합니다.
        </p>
      </Card>
    </div>
  );
}
