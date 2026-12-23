import { ChevronDown, ChevronRight } from "lucide-react";
import { useMemo, useState } from "react";
import { Button } from "../../components/ui/button";
import { Card } from "../../components/ui/card";
import { Input, SearchInput } from "../../components/ui/input";
import { Empty, PageTitle, Segment } from "../../components/ui/parts";
import type { RosterMember } from "../../types";
import { hasJoined, lastSeen, memberLabel } from "./formatters";
import { MemberTable, type MemberSort } from "./MemberTable";

const NAME_PATTERN = /^[A-Za-z0-9_]{3,16}$/;
const FILTER = { all: "전체", online: "접속 중", never: "안 들어옴" } as const;
const collator = new Intl.Collator("ko");

const byName = (left: RosterMember, right: RosterMember) => collator.compare(memberLabel(left), memberLabel(right));
/** Online people were seen just now. */
const seenAt = (member: RosterMember) => (member.online ? Infinity : new Date(lastSeen(member) ?? 0).getTime());
const ORDER: Record<MemberSort, (left: RosterMember, right: RosterMember) => number> = {
  online: (left, right) => Number(right.online) - Number(left.online) || byName(left, right),
  name: byName,
  last: (left, right) => (seenAt(left) === seenAt(right) ? byName(left, right) : seenAt(right) > seenAt(left) ? 1 : -1),
  score: (left, right) => right.score - left.score || byName(left, right)
};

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
  const [query, setQuery] = useState("");
  const [filter, setFilter] = useState<keyof typeof FILTER>("all");
  const [sort, setSort] = useState<MemberSort>("online");
  const [showFormer, setShowFormer] = useState(false);

  const current = useMemo(() => (members ?? []).filter((member) => member.whitelisted), [members]);
  const former = useMemo(() => (members ?? []).filter((member) => !member.whitelisted).sort(ORDER[sort]), [members, sort]);
  const shown = useMemo(() => {
    const text = query.trim().toLowerCase();
    return current
      .filter((member) => `${memberLabel(member)} ${member.name}`.toLowerCase().includes(text))
      .filter((member) => filter === "all" || (filter === "online" ? member.online : !hasJoined(member)))
      .sort(ORDER[sort]);
  }, [current, query, filter, sort]);

  return (
    <div>
      <PageTitle note={members ? `${current.length}명 · 접속 ${current.filter((member) => member.online).length}명` : undefined}>멤버</PageTitle>
      <AddMember onAdd={onAdd} />
      <div className="mb-3 flex flex-col gap-2 sm:flex-row sm:items-center">
        <SearchInput value={query} onChange={setQuery} placeholder="이름·닉네임 검색" className="sm:w-64" inputClassName="bg-card" />
        <Segment label="멤버 골라 보기" options={FILTER} value={filter} onChange={setFilter} />
      </div>
      <Card>
        {members === null ? (
          <Empty>불러오는 중…</Empty>
        ) : shown.length === 0 ? (
          <Empty>
            {current.length === 0
              ? "화이트리스트가 비어 있습니다."
              : query.trim()
                ? `"${query.trim()}"에 맞는 멤버가 없습니다.`
                : "여기에 해당하는 멤버가 없습니다."}
          </Empty>
        ) : (
          <MemberTable members={shown} sort={sort} onSort={setSort} onOpen={onOpen} onRemove={onRemove} />
        )}
      </Card>
      {former.length > 0 ? (
        <div className="mt-4">
          <button
            type="button"
            aria-expanded={showFormer}
            className="inline-flex items-center gap-1 text-sm text-muted-foreground hover:text-foreground"
            onClick={() => setShowFormer((value) => !value)}
          >
            {showFormer ? <ChevronDown className="h-4 w-4" /> : <ChevronRight className="h-4 w-4" />}
            화이트리스트에서 빠진 사람 {former.length}명
          </button>
          {showFormer ? (
            <Card className="mt-2">
              <MemberTable members={former} sort={sort} onSort={setSort} onOpen={onOpen} />
            </Card>
          ) : null}
        </div>
      ) : null}
    </div>
  );
}

function AddMember({ onAdd }: { onAdd: (name: string, displayName: string) => Promise<boolean> }) {
  const [name, setName] = useState("");
  const [displayName, setDisplayName] = useState("");
  const [badName, setBadName] = useState(false);
  const [submitting, setSubmitting] = useState(false);
  const filled = name.trim().length > 0 && displayName.trim().length > 0;

  async function submit() {
    if (!filled || submitting) {
      return;
    }
    if (!NAME_PATTERN.test(name.trim())) {
      setBadName(true);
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
    <Card className="mb-3 p-3">
      <form
        className="flex flex-col gap-2 sm:flex-row"
        onSubmit={(event) => {
          event.preventDefault();
          void submit();
        }}
      >
        <Input
          value={name}
          onChange={(event) => {
            setName(event.target.value);
            setBadName(false);
          }}
          placeholder="마크 닉네임 (예: Gamja_12)"
          aria-label="마크 닉네임"
          aria-invalid={badName}
          autoComplete="off"
          className="sm:flex-1"
        />
        <Input
          value={displayName}
          onChange={(event) => setDisplayName(event.target.value)}
          placeholder="표시 이름 (예: 감자)"
          aria-label="표시 이름"
          autoComplete="off"
          maxLength={16}
          className="sm:flex-1"
        />
        <Button type="submit" disabled={!filled || submitting}>
          {submitting ? "추가 중…" : "화이트리스트에 추가"}
        </Button>
      </form>
      {badName ? <p className="mt-2 text-sm text-destructive">마크 닉네임은 영문·숫자·_ 3~16자입니다.</p> : null}
    </Card>
  );
}
