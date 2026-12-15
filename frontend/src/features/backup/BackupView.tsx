import { Trash2 } from "lucide-react";
import { useEffect, useState } from "react";
import { Button } from "../../components/ui/button";
import { Card } from "../../components/ui/card";
import type { BackupItem, BackupList } from "../../types";
import { PageTitle } from "../layout/AppShell";
import { formatBytes, formatDate } from "../members/formatters";

const KIND_LABEL = { hourly: "매시간", daily: "하루 1개", manual: "수동" } as const;

export function BackupView({
  data,
  starting,
  onStart,
  onDelete
}: {
  data: BackupList | null;
  starting: boolean;
  onStart: () => void;
  onDelete: (item: BackupItem, includeRemote: boolean) => Promise<boolean>;
}) {
  const [pending, setPending] = useState<BackupItem | null>(null);
  const [deleting, setDeleting] = useState(false);
  const [includeRemote, setIncludeRemote] = useState(true);

  useEffect(() => {
    if (!pending) {
      return;
    }
    const onKey = (event: KeyboardEvent) => event.key === "Escape" && !deleting && setPending(null);
    window.addEventListener("keydown", onKey);
    return () => window.removeEventListener("keydown", onKey);
  }, [pending, deleting]);

  async function confirmDelete() {
    if (!pending) {
      return;
    }
    setDeleting(true);
    try {
      if (await onDelete(pending, includeRemote)) {
        setPending(null);
      }
    } finally {
      setDeleting(false);
    }
  }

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
            <span className="ml-auto hidden truncate font-mono text-xs text-muted-foreground sm:inline">{item.file}</span>
            {item.kind === "manual" ? null : (
              <Button
                type="button"
                variant="outline"
                size="sm"
                className="ml-auto shrink-0 text-destructive sm:ml-0"
                disabled={data.running}
                onClick={() => {
                  setIncludeRemote(true);
                  setPending(item);
                }}
              >
                <Trash2 className="mr-1 h-3.5 w-3.5" />
                삭제
              </Button>
            )}
          </div>
        ))}
        <p className="mt-3 text-sm text-muted-foreground">
          매시간 자동 백업(사람이 있었을 때만), 최근 24개 + 하루 1개씩 7일 보관. 백업할 때마다 원격(구글 드라이브)에도 올라가고 드라이브엔
          매시간 것은 7일, 하루 것은 180일 남습니다. 복원은 서버를 멈춰야 해서 SSH로만 합니다.
        </p>
      </Card>

      {pending ? (
        <div
          className="fixed inset-0 z-40 flex items-center justify-center bg-black/40 p-4"
          onMouseDown={(event) => event.target === event.currentTarget && !deleting && setPending(null)}
        >
          <div role="dialog" aria-modal="true" className="w-full max-w-sm rounded-2xl border border-border bg-card p-5 shadow-2xl">
            <p className="text-base font-bold">이 백업을 지울까요?</p>
            <p className="mt-2 text-sm text-muted-foreground">
              {formatDate(pending.createdAt)} · {KIND_LABEL[pending.kind]} · {formatBytes(pending.sizeBytes)}
              <br />
              <span className="font-mono text-xs">{pending.file}</span>
            </p>
            <p className="mt-3 text-sm">
              {includeRemote
                ? "서버 백업과 구글 드라이브 사본을 같이 지웁니다. 서버 파일은 되돌릴 수 없고, 드라이브 사본은 드라이브 휴지통으로 가서 30일 안에는 되살릴 수 있습니다."
                : "서버 백업만 지웁니다(되돌릴 수 없음). 구글 드라이브 사본은 그대로 남습니다."}
            </p>
            <label className="mt-3 flex cursor-pointer items-center gap-2 text-sm">
              <input
                type="checkbox"
                className="h-4 w-4"
                checked={includeRemote}
                disabled={deleting}
                onChange={(event) => setIncludeRemote(event.target.checked)}
              />
              구글 드라이브 사본도 같이 지우기
            </label>
            <div className="mt-5 flex justify-end gap-2">
              <Button type="button" variant="outline" disabled={deleting} onClick={() => setPending(null)}>
                취소
              </Button>
              <Button type="button" variant="destructive" disabled={deleting} onClick={() => void confirmDelete()}>
                {deleting ? "지우는 중…" : "삭제"}
              </Button>
            </div>
          </div>
        </div>
      ) : null}
    </div>
  );
}
