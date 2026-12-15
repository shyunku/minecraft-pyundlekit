import { useEffect, useState } from "react";
import { BackLink } from "../../components/navigation/BackLink";
import { PlayerAvatar } from "../../components/ui/avatar";
import { Button } from "../../components/ui/button";
import { Card } from "../../components/ui/card";
import { Input } from "../../components/ui/input";
import { fetchMemberReputation } from "../../api";
import type { MemberReputation, RosterMemberDetail } from "../../types";
import { formatCoordinateTriplet, formatDate, formatScore, memberLabel } from "./formatters";

function Row({ label, children }: { label: string; children: React.ReactNode }) {
  return (
    <div className="flex items-center justify-between gap-4 border-t border-border py-2.5 first:border-t-0">
      <span className="text-sm text-muted-foreground">{label}</span>
      <span className="text-right text-sm font-semibold">{children}</span>
    </div>
  );
}

export function MemberProfileView({
  member,
  onBack,
  onRename,
  onToggleOperator,
  onOpenAchievements,
  onOpenStatistics,
  embedded = false
}: {
  member: RosterMemberDetail | null;
  onBack: () => void;
  onRename: (displayName: string) => Promise<void>;
  onToggleOperator: (operator: boolean) => Promise<void>;
  onOpenAchievements: () => void;
  onOpenStatistics: () => void;
  embedded?: boolean;
}) {
  const [draft, setDraft] = useState("");
  const [busy, setBusy] = useState(false);

  useEffect(() => {
    setDraft(member?.displayName ?? "");
  }, [member?.uuid, member?.displayName]);

  if (!member) {
    return (
      <div>
        {embedded ? null : <BackLink onClick={onBack} />}
        <p className="py-10 text-center text-sm text-muted-foreground">불러오는 중…</p>
      </div>
    );
  }

  const label = memberLabel(member);
  const changed = draft.trim() !== (member.displayName ?? "");

  async function run(action: () => Promise<void>) {
    setBusy(true);
    try {
      await action();
    } finally {
      setBusy(false);
    }
  }

  return (
    <div className={embedded ? "" : "max-w-3xl"}>
      {embedded ? null : <BackLink onClick={onBack} />}
      {embedded ? null : (
      <div className="mb-4 flex items-center gap-3">
        <PlayerAvatar uuid={member.uuid} label={label} size={40} />
        <div>
          <h1 className="text-xl font-bold">{label}</h1>
          <p className="text-sm text-muted-foreground">{member.name}</p>
        </div>
        <span className={`ml-auto text-sm font-semibold ${member.online ? "text-green-600" : "text-muted-foreground"}`}>
          {member.online
            ? `접속 중${member.health !== null ? ` · ❤ ${Math.ceil(member.health)} · 🍗 ${member.foodLevel ?? "-"}` : ""}`
            : "오프라인"}
        </span>
      </div>
      )}

      <div className="grid gap-3 md:grid-cols-2">
        <Card className="px-4 py-1">
          <Row label="현재·마지막 위치">{formatCoordinateTriplet(member.location)}</Row>
          <Row label="생성 좌표">{formatCoordinateTriplet(member.initialSpawn)}</Row>
          <Row label="처음 접속">{formatDate(member.firstJoinedAt)}</Row>
          <Row label="마지막 접속">{formatDate(member.lastJoinedAt)}</Row>
          <Row label="화이트리스트">{member.whitelisted ? "들어 있음" : "빠짐"}</Row>
          <Row label="UUID">
            <span className="font-mono text-xs">{member.uuid}</span>
          </Row>
        </Card>
        <Card className="px-4 py-1">
          <Row label="점수">{formatScore(member.score)}</Row>
          <Row label="업적">
            <button type="button" className="text-primary hover:underline" onClick={onOpenAchievements}>
              {member.unlockedAchievements}개 보기
            </button>
          </Row>
          <Row label="통계">
            <button type="button" className="text-primary hover:underline" onClick={onOpenStatistics}>
              보기
            </button>
          </Row>
          <Row label="관리자(op)">
            <Button
              type="button"
              size="sm"
              variant={member.operator ? "default" : "outline"}
              disabled={busy}
              onClick={() => void run(() => onToggleOperator(!member.operator))}
            >
              {member.operator ? "켜짐" : "꺼짐"}
            </Button>
          </Row>
        </Card>
      </div>

      <ReputationCard uuid={member.uuid} />

      <Card className="mt-3 p-4">
        <p className="mb-2 text-sm font-semibold text-muted-foreground">표시 이름</p>
        <div className="flex gap-2">
          <Input value={draft} maxLength={16} onChange={(event) => setDraft(event.target.value)} placeholder={member.name} />
          <Button type="button" disabled={!changed || busy} onClick={() => void run(() => onRename(draft.trim()))}>
            저장
          </Button>
        </div>
        <p className="mt-2 text-xs text-muted-foreground">비우고 저장하면 마크 닉네임으로 돌아갑니다.</p>
      </Card>
    </div>
  );
}

function ReputationCard({ uuid }: { uuid: string }) {
  const [data, setData] = useState<MemberReputation | null>(null);

  useEffect(() => {
    setData(null);
    fetchMemberReputation(uuid).then(setData).catch(() => setData({ score: 0, up: 0, down: 0, recent: [] }));
  }, [uuid]);

  if (!data) {
    return null;
  }
  const sign = data.score > 0 ? "+" : "";
  return (
    <Card className="mt-3 p-4">
      <div className="mb-2 flex items-baseline gap-3">
        <span className="text-sm font-semibold text-muted-foreground">평판</span>
        <span className={`text-lg font-bold ${data.score > 0 ? "text-emerald-500" : data.score < 0 ? "text-red-500" : ""}`}>
          {sign}
          {data.score}
        </span>
        <span className="text-sm text-muted-foreground">
          좋아요 {data.up} · 싫어요 {data.down}
        </span>
      </div>
      {data.recent.length === 0 ? (
        <p className="text-sm text-muted-foreground">받은 표가 없습니다.</p>
      ) : (
        <table className="w-full text-sm">
          <thead className="text-left text-xs text-muted-foreground">
            <tr className="border-b border-border">
              <th className="py-1.5">시간</th>
              <th className="py-1.5">누른 사람</th>
              <th className="py-1.5">표</th>
            </tr>
          </thead>
          <tbody>
            {data.recent.map((vote, index) => (
              <tr key={index} className="border-b border-border last:border-b-0">
                <td className="py-1.5 text-muted-foreground">{new Date(vote.at).toLocaleString("ko-KR", { month: "2-digit", day: "2-digit", hour: "2-digit", minute: "2-digit" })}</td>
                <td className="py-1.5 font-semibold">{vote.voterName}</td>
                <td className="py-1.5">{vote.value > 0 ? "👍 좋아요" : "👎 싫어요"}</td>
              </tr>
            ))}
          </tbody>
        </table>
      )}
    </Card>
  );
}
