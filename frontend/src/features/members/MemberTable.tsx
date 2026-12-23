import { ArrowDown, Ellipsis, Heart } from "lucide-react";
import { useEffect, useRef, useState, type KeyboardEvent, type ReactNode } from "react";
import { PlayerAvatar } from "../../components/ui/avatar";
import { Tag } from "../../components/ui/parts";
import { cn } from "../../lib/utils";
import type { RosterMember } from "../../types";
import { formatNumber, formatPlace, formatRelativeTime, hasJoined, lastSeen, memberLabel } from "./formatters";

export type MemberSort = "online" | "name" | "last" | "score";

export function Seen({ member }: { member: RosterMember }) {
  if (member.online) {
    return <span className="font-semibold text-ok">접속 중</span>;
  }
  return hasJoined(member) ? <>{formatRelativeTime(lastSeen(member))}</> : <Tag tone="primary">새 멤버</Tag>;
}

export function Hearts({ member }: { member: RosterMember }) {
  if (!member.online || member.health === null) {
    return null;
  }
  const health = Math.ceil(member.health);
  return (
    <span className={cn("inline-flex items-center gap-1", health <= 10 && "font-semibold text-warn")}>
      <Heart className="h-3.5 w-3.5" />
      {health} / 20
    </span>
  );
}

type TableProps = {
  members: RosterMember[];
  sort: MemberSort;
  onSort: (sort: MemberSort) => void;
  onOpen: (uuid: string) => void;
  /** Not given for people who are off the whitelist. */
  onRemove?: (member: RosterMember) => void;
};

/** A table on wide screens, a list on phones. */
export function MemberTable({ members, sort, onSort, onOpen, onRemove }: TableProps) {
  const header = (label: string, key: MemberSort) => (
    <button type="button" onClick={() => onSort(key)} className={cn("inline-flex items-center gap-1 hover:text-foreground", sort === key && "text-foreground")}>
      {label}
      {sort === key ? <ArrowDown className="h-3 w-3" /> : null}
    </button>
  );
  const open = (member: RosterMember) => ({
    tabIndex: 0,
    onClick: () => onOpen(member.uuid),
    onKeyDown: (event: KeyboardEvent) => {
      if (event.key === "Enter" && event.target === event.currentTarget) {
        onOpen(member.uuid);
      }
    }
  });
  const menu = (member: RosterMember) =>
    onRemove ? (
      <MoreMenu label={`${memberLabel(member)} 더 보기`}>
        {[
          { text: "상세 보기", run: () => onOpen(member.uuid) },
          { text: "화이트리스트에서 삭제", run: () => onRemove(member), danger: true }
        ]}
      </MoreMenu>
    ) : null;

  return (
    <>
      <table className="hidden w-full text-sm md:table">
        <thead className="text-left text-xs text-muted-foreground">
          <tr className="border-b border-border [&>th]:py-2.5 [&>th]:font-semibold">
            <th className="pl-4 pr-3">{header("멤버", "name")}</th>
            <th className="hidden px-3 lg:table-cell">마크 닉네임</th>
            <th className="px-3">위치</th>
            <th className="hidden px-3 lg:table-cell">체력</th>
            <th className="px-3">{header("마지막 접속", "last")}</th>
            <th className="px-3 text-right">{header("점수", "score")}</th>
            <th className="w-10 pr-4" />
          </tr>
        </thead>
        <tbody>
          {members.map((member) => (
            <tr key={member.uuid} {...open(member)} className="cursor-pointer border-b border-border last:border-b-0 hover:bg-accent/60">
              <td className="py-2 pl-4 pr-3">
                <span className="flex items-center gap-2.5">
                  <PlayerAvatar uuid={member.uuid} label={memberLabel(member)} online={member.online} />
                  <b className="max-w-44 truncate">{memberLabel(member)}</b>
                  {member.operator ? <Tag tone="primary">관리자</Tag> : null}
                </span>
              </td>
              <td className="hidden px-3 py-2 text-muted-foreground lg:table-cell">{member.name}</td>
              <td className="whitespace-nowrap px-3 py-2 text-muted-foreground">{formatPlace(member.location)}</td>
              <td className="hidden whitespace-nowrap px-3 py-2 text-muted-foreground lg:table-cell">
                {member.online ? <Hearts member={member} /> : "-"}
              </td>
              <td className="whitespace-nowrap px-3 py-2 text-muted-foreground">
                <Seen member={member} />
              </td>
              <td className="px-3 py-2 text-right tabular-nums">{formatNumber(member.score)}</td>
              <td className="py-2 pr-4 text-right">{menu(member)}</td>
            </tr>
          ))}
        </tbody>
      </table>
      <div className="md:hidden">
        {members.map((member) => (
          <div
            key={member.uuid}
            role="button"
            {...open(member)}
            className="flex cursor-pointer items-center gap-3 border-b border-border px-4 py-3 last:border-b-0"
          >
            <PlayerAvatar uuid={member.uuid} label={memberLabel(member)} size={36} online={member.online} />
            <div className="min-w-0 flex-1">
              <p className="flex items-center gap-1.5">
                <b className="truncate text-sm">{memberLabel(member)}</b>
                {member.operator ? <Tag tone="primary">관리자</Tag> : null}
              </p>
              <p className="mt-0.5 flex flex-wrap gap-x-2 text-xs text-muted-foreground">
                <span>
                  <Seen member={member} />
                </span>
                {member.location ? <span>{formatPlace(member.location)}</span> : null}
                <Hearts member={member} />
              </p>
            </div>
            {menu(member)}
          </div>
        ))}
      </div>
    </>
  );
}

function MoreMenu({ label, children }: { label: string; children: Array<{ text: string; run: () => void; danger?: boolean }> }) {
  const [open, setOpen] = useState(false);
  const [up, setUp] = useState(false);
  const box = useRef<HTMLSpanElement>(null);

  useEffect(() => {
    if (!open) {
      return;
    }
    const outside = (event: PointerEvent) => !box.current?.contains(event.target as Node) && setOpen(false);
    const escape = (event: globalThis.KeyboardEvent) => event.key === "Escape" && setOpen(false);
    window.addEventListener("pointerdown", outside);
    window.addEventListener("keydown", escape);
    return () => {
      window.removeEventListener("pointerdown", outside);
      window.removeEventListener("keydown", escape);
    };
  }, [open]);

  const item = ({ text, run, danger }: { text: string; run: () => void; danger?: boolean }): ReactNode => (
    <button
      key={text}
      type="button"
      role="menuitem"
      onClick={() => {
        setOpen(false);
        run();
      }}
      className={cn("rounded-md px-3 py-2 text-left text-sm", danger ? "text-destructive hover:bg-destructive/10" : "hover:bg-accent")}
    >
      {text}
    </button>
  );

  return (
    <span ref={box} className="relative inline-flex" onClick={(event) => event.stopPropagation()}>
      <button
        type="button"
        aria-label={label}
        aria-haspopup="menu"
        aria-expanded={open}
        onClick={(event) => {
          // Opens upwards near the bottom of the screen, above the phone menu.
          setUp(event.currentTarget.getBoundingClientRect().bottom > window.innerHeight - 170);
          setOpen(!open);
        }}
        className="inline-flex h-8 w-8 items-center justify-center rounded-lg text-muted-foreground hover:bg-accent hover:text-foreground"
      >
        <Ellipsis className="h-4 w-4" />
      </button>
      {open ? (
        <span
          role="menu"
          className={cn(
            "absolute right-0 z-20 flex w-48 flex-col rounded-lg border border-border bg-card p-1 text-left text-foreground shadow-lg",
            up ? "bottom-9" : "top-9"
          )}
        >
          {children.map(item)}
        </span>
      ) : null}
    </span>
  );
}
