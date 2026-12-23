import { Copy } from "lucide-react";
import { useEffect, useState } from "react";
import { toast } from "sonner";
import { fetchMemberReputation } from "../../api";
import { Button } from "../../components/ui/button";
import { Card, CardTitle } from "../../components/ui/card";
import { Input } from "../../components/ui/input";
import { Empty, Row, Switch, Tag } from "../../components/ui/parts";
import { cn } from "../../lib/utils";
import type { MemberReputation, RosterMemberDetail } from "../../types";
import { formatCoordinates, formatDate, formatNumber, formatPlace, formatRelativeTime, lastSeen } from "./formatters";
import { Hearts } from "./MemberTable";

export function MemberProfileView({
  member,
  onRename,
  onToggleOperator,
  onRemove,
  onOpenAchievements
}: {
  member: RosterMemberDetail | null;
  onRename: (displayName: string) => Promise<unknown>;
  onToggleOperator: (operator: boolean) => void;
  onRemove: () => void;
  onOpenAchievements: () => void;
}) {
  if (!member) {
    return <Empty>불러오는 중…</Empty>;
  }

  async function copyUuid(uuid: string) {
    try {
      await navigator.clipboard.writeText(uuid);
      toast.success("UUID를 복사했습니다.");
    } catch {
      toast.error("복사하지 못했습니다.");
    }
  }

  return (
    <div>
      <div className="grid gap-3 md:grid-cols-2">
        <Card className="px-4 py-1">
          <Row label="현재·마지막 위치">{formatPlace(member.location)}</Row>
          <Row label="생성 좌표">{formatCoordinates(member.initialSpawn)}</Row>
          <Row label="처음 접속">{formatDate(member.firstJoinedAt)}</Row>
          <Row label="마지막 접속">{member.online ? "지금 접속 중" : (formatRelativeTime(lastSeen(member)) ?? "-")}</Row>
          <Row label="UUID">
            <button
              type="button"
              onClick={() => void copyUuid(member.uuid)}
              title="눌러서 복사"
              className="inline-flex max-w-full items-center gap-1.5 font-mono text-xs text-muted-foreground hover:text-foreground"
            >
              <span className="truncate">{member.uuid}</span>
              <Copy className="h-3.5 w-3.5 shrink-0" />
            </button>
          </Row>
        </Card>
        <Card className="px-4 py-1">
          <Row label="체력">{member.online ? <Hearts member={member} /> : "-"}</Row>
          <Row label="점수">{formatNumber(member.score)}점</Row>
          <Row label="업적">
            <button type="button" className="text-primary hover:underline" onClick={onOpenAchievements}>
              {member.unlockedAchievements}개 보기
            </button>
          </Row>
          <Row label="화이트리스트">{member.whitelisted ? "들어 있음" : "빠짐"}</Row>
          <Row label="관리자 권한(op)">
            <span className="inline-flex items-center gap-2">
              <span className="text-xs text-muted-foreground">{member.operator ? "켜짐" : "꺼짐"}</span>
              <Switch on={member.operator} label="관리자 권한" onChange={onToggleOperator} />
            </span>
          </Row>
        </Card>
      </div>
      <DisplayName key={`${member.uuid}/${member.displayName ?? ""}`} member={member} onRename={onRename} />
      <Reputation uuid={member.uuid} />
      {member.whitelisted ? (
        <div className="mt-3 flex flex-wrap items-center gap-3 rounded-xl border border-destructive/30 bg-destructive/5 p-4">
          <div className="min-w-0 flex-1">
            <p className="text-sm font-bold">화이트리스트에서 삭제</p>
            <p className="text-xs text-muted-foreground">서버에 들어올 수 없게 됩니다. 기록은 남습니다.</p>
          </div>
          <Button variant="dangerOutline" onClick={onRemove}>
            삭제
          </Button>
        </div>
      ) : null}
    </div>
  );
}

function DisplayName({ member, onRename }: { member: RosterMemberDetail; onRename: (displayName: string) => Promise<unknown> }) {
  const [draft, setDraft] = useState(member.displayName ?? "");
  const [busy, setBusy] = useState(false);
  const changed = draft.trim() !== (member.displayName ?? "");

  return (
    <Card className="mt-3 p-4">
      <CardTitle>표시 이름</CardTitle>
      <form
        className="mt-2 flex gap-2"
        onSubmit={(event) => {
          event.preventDefault();
          if (changed && !busy) {
            setBusy(true);
            void onRename(draft.trim()).finally(() => setBusy(false));
          }
        }}
      >
        <Input value={draft} maxLength={16} onChange={(event) => setDraft(event.target.value)} placeholder={member.name} aria-label="표시 이름" />
        <Button type="submit" disabled={!changed || busy}>
          저장
        </Button>
      </form>
      <p className="mt-2 text-xs text-muted-foreground">비우고 저장하면 마크 닉네임으로 돌아갑니다.</p>
    </Card>
  );
}

function Reputation({ uuid }: { uuid: string }) {
  const [data, setData] = useState<MemberReputation | null>(null);

  useEffect(() => {
    let alive = true;
    setData(null);
    fetchMemberReputation(uuid).then(
      (value) => alive && setData(value),
      () => undefined
    );
    return () => {
      alive = false;
    };
  }, [uuid]);

  if (!data) {
    return null;
  }
  return (
    <Card className="mt-3 p-4">
      <CardTitle
        right={
          data.recent.length === 0 ? null : (
            <>
              <b className={cn(data.score > 0 ? "text-ok" : data.score < 0 && "text-destructive")}>
                {data.score > 0 ? "+" : ""}
                {data.score}
              </b>
              <span className="text-xs text-muted-foreground">
                좋아요 {data.up} · 싫어요 {data.down}
              </span>
            </>
          )
        }
      >
        평판
      </CardTitle>
      {data.recent.length === 0 ? (
        <p className="mt-1 text-sm text-muted-foreground">받은 표가 없습니다.</p>
      ) : (
        <div className="mt-1 text-sm">
          {data.recent.map((vote) => (
            <div key={`${vote.at}/${vote.voter}`} className="flex items-center gap-3 border-b border-border py-2 last:border-b-0">
              <span className="text-xs text-muted-foreground">{formatDate(vote.at)}</span>
              <b className="truncate">{vote.voterName}</b>
              <span className="ml-auto">
                <Tag tone={vote.value > 0 ? "ok" : "bad"}>{vote.value > 0 ? "좋아요" : "싫어요"}</Tag>
              </span>
            </div>
          ))}
        </div>
      )}
    </Card>
  );
}
