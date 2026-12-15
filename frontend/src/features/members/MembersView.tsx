import { useMemo, useState } from "react";
import { PlayerAvatar } from "../../components/ui/avatar";
import { Button } from "../../components/ui/button";
import { Card } from "../../components/ui/card";
import { Input } from "../../components/ui/input";
import type { RosterMember } from "../../types";
import { PageTitle } from "../layout/AppShell";
import { formatCoordinateTriplet, formatRelativeTime, memberLabel } from "./formatters";

const NAME_PATTERN = /^[A-Za-z0-9_]{3,16}$/;
const collator = new Intl.Collator("ko");

export function MembersView({
  members,
  onAdd,
  onRemove,
  onOpen
}: {
  members: RosterMember[] | null;
  onAdd: (name: string, displayName: string) => Promise<boolean>;
  onRemove: (member: RosterMember) => void;
  onOpen: (uuid: string) => void;
}) {
  const [name, setName] = useState("");
  const [displayName, setDisplayName] = useState("");
  const [submitting, setSubmitting] = useState(false);
  const [showFormer, setShowFormer] = useState(false);

  const canAdd = NAME_PATTERN.test(name.trim()) && displayName.trim().length > 0 && displayName.trim().length <= 16;

  const sorted = useMemo(() => {
    const list = (members ?? []).filter((member) => member.whitelisted);
    return list.sort((left, right) =>
      left.online !== right.online ? (left.online ? -1 : 1) : collator.compare(memberLabel(left), memberLabel(right))
    );
  }, [members]);
  const former = useMemo(() => (members ?? []).filter((member) => !member.whitelisted), [members]);
  const onlineCount = sorted.filter((member) => member.online).length;

  async function submit() {
    if (!canAdd || submitting) {
      return;
    }
    setSubmitting(true);
    try {
      if (await onAdd(name.trim(), displayName.trim())) {
        setName("");
        setDisplayName("");
      }
    } finally {
      setSubmitting(false);
    }
  }

  return (
    <div>
      <PageTitle note={members ? `${sorted.length}명 · 접속 ${onlineCount}명` : undefined}>멤버</PageTitle>
      <Card className="mb-3 flex flex-col gap-2 p-3 sm:flex-row sm:items-center">
        <Input
          value={name}
          onChange={(event) => setName(event.target.value)}
          placeholder="마크 닉네임 (예: Gamja_12)"
          className="sm:flex-1"
          onKeyDown={(event) => event.key === "Enter" && void submit()}
        />
        <Input
          value={displayName}
          onChange={(event) => setDisplayName(event.target.value)}
          placeholder="표시 이름 (예: 감자)"
          maxLength={16}
          className="sm:flex-1"
          onKeyDown={(event) => event.key === "Enter" && void submit()}
        />
        <Button type="button" disabled={!canAdd || submitting} onClick={() => void submit()}>
          {submitting ? "추가 중…" : "화이트리스트에 추가"}
        </Button>
      </Card>
      {name.length > 0 && !NAME_PATTERN.test(name.trim()) ? (
        <p className="-mt-1 mb-3 text-sm text-destructive">마크 닉네임은 영문·숫자·_ 3~16자입니다.</p>
      ) : null}

      <Card className="px-4 py-1">
        {members === null ? <p className="py-6 text-center text-sm text-muted-foreground">불러오는 중…</p> : null}
        {members !== null && sorted.length === 0 ? (
          <p className="py-6 text-center text-sm text-muted-foreground">화이트리스트가 비어 있습니다.</p>
        ) : null}
        {sorted.map((member) => (
          <MemberRow key={member.uuid} member={member} onOpen={onOpen} onRemove={onRemove} />
        ))}
      </Card>

      {former.length > 0 ? (
        <div className="mt-4">
          <button
            type="button"
            className="text-sm text-muted-foreground hover:text-foreground"
            onClick={() => setShowFormer((value) => !value)}
          >
            {showFormer ? "▾" : "▸"} 화이트리스트에서 빠진 사람 {former.length}명
          </button>
          {showFormer ? (
            <Card className="mt-2 px-4 py-1">
              {former.map((member) => (
                <MemberRow key={member.uuid} member={member} onOpen={onOpen} />
              ))}
            </Card>
          ) : null}
        </div>
      ) : null}
    </div>
  );
}

function MemberRow({
  member,
  onOpen,
  onRemove
}: {
  member: RosterMember;
  onOpen: (uuid: string) => void;
  onRemove?: (member: RosterMember) => void;
}) {
  const label = memberLabel(member);
  return (
    <div
      role="button"
      tabIndex={0}
      onClick={() => onOpen(member.uuid)}
      onKeyDown={(event) => (event.key === "Enter" || event.key === " ") && onOpen(member.uuid)}
      className="-mx-2 flex cursor-pointer flex-wrap items-center gap-x-3 gap-y-1 rounded-lg border-t border-border px-2 py-2.5 first:border-t-0 hover:bg-accent/60"
    >
      <span className={`inline-block h-2 w-2 rounded-full ${member.online ? "bg-green-500" : "bg-gray-400"}`} />
      <PlayerAvatar uuid={member.uuid} label={label} />
      <span className="w-28 truncate font-bold">{label}</span>
      <span className="w-32 truncate text-sm text-muted-foreground">{member.name}</span>
      <span className="hidden w-40 text-sm text-muted-foreground md:inline">{formatCoordinateTriplet(member.location)}</span>
      <span className="hidden w-20 text-sm text-muted-foreground lg:inline">
        {member.online && member.health !== null ? `❤ ${Math.ceil(member.health)} / 20` : ""}
      </span>
      {member.online || member.lastQuitAt || member.lastJoinedAt ? (
        <span className="text-sm text-muted-foreground">
          {member.online ? "접속 중" : `마지막 접속 ${formatRelativeTime(member.lastQuitAt ?? member.lastJoinedAt)}`}
        </span>
      ) : (
        <span className="rounded-full bg-red-500/10 px-2 py-0.5 text-xs font-semibold text-red-400">미접속</span>
      )}
      <span className="ml-auto flex items-center gap-1.5">
        {member.operator ? (
          <span className="rounded border border-border bg-background px-1.5 text-xs text-muted-foreground">관리자</span>
        ) : null}
        {onRemove ? (
          <Button
            type="button"
            variant="outline"
            size="sm"
            className="text-destructive"
            onClick={(event) => {
              event.stopPropagation();
              onRemove(member);
            }}
          >
            화이트리스트 삭제
          </Button>
        ) : null}
      </span>
    </div>
  );
}
