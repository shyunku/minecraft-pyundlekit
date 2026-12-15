import { X } from "lucide-react";
import { useEffect, type ReactNode } from "react";
import { PlayerAvatar } from "../../components/ui/avatar";
import type { RosterMember } from "../../types";
import { formatRelativeTime, memberLabel } from "./formatters";

export type MemberTab = "info" | "statistics" | "achievements";

const TABS: Array<{ id: MemberTab; label: string }> = [
  { id: "info", label: "정보" },
  { id: "statistics", label: "통계" },
  { id: "achievements", label: "업적" }
];

export function MemberModal({
  member,
  tab,
  onTab,
  onClose,
  children
}: {
  member: RosterMember | null;
  tab: MemberTab;
  onTab: (tab: MemberTab) => void;
  onClose: () => void;
  children: ReactNode;
}) {
  useEffect(() => {
    const onKey = (event: KeyboardEvent) => event.key === "Escape" && onClose();
    window.addEventListener("keydown", onKey);
    return () => window.removeEventListener("keydown", onKey);
  }, [onClose]);

  const label = member ? memberLabel(member) : "";
  return (
    <div
      className="fixed inset-0 z-40 flex items-center justify-center bg-black/40 p-3 sm:p-6"
      onMouseDown={(event) => event.target === event.currentTarget && onClose()}
    >
      <div
        role="dialog"
        aria-modal="true"
        className="flex max-h-full w-full max-w-3xl flex-col overflow-hidden rounded-2xl border border-border bg-background shadow-2xl"
      >
        <div className="flex items-center gap-3 border-b border-border bg-card px-5 pt-4">
          <div className="min-w-0 flex-1">
            <div className="flex items-center gap-2.5">
              {member ? <PlayerAvatar uuid={member.uuid} label={label} size={32} /> : null}
              <b className="truncate text-lg">{label || "불러오는 중…"}</b>
              {member ? <span className="truncate text-sm text-muted-foreground">{member.name}</span> : null}
              {member ? <Presence member={member} /> : null}
            </div>
            <div className="mt-3 flex gap-1">
              {TABS.map((item) => (
                <button
                  key={item.id}
                  type="button"
                  onClick={() => onTab(item.id)}
                  className={`-mb-px border-b-2 px-3 pb-2 text-sm font-semibold transition ${
                    item.id === tab ? "border-primary text-foreground" : "border-transparent text-muted-foreground hover:text-foreground"
                  }`}
                >
                  {item.label}
                </button>
              ))}
            </div>
          </div>
          <button
            type="button"
            onClick={onClose}
            aria-label="닫기"
            className="mb-auto inline-flex h-9 w-9 shrink-0 items-center justify-center rounded-lg border border-border hover:bg-accent"
          >
            <X className="h-4 w-4" />
          </button>
        </div>
        <div className="min-h-0 flex-1 overflow-auto p-5">{children}</div>
      </div>
    </div>
  );
}

function Presence({ member }: { member: RosterMember }) {
  if (member.online) {
    return (
      <span className="flex shrink-0 items-center gap-1.5 text-sm text-green-600">
        <span className="inline-block h-2 w-2 rounded-full bg-green-500" />
        접속 중
      </span>
    );
  }
  if (member.lastQuitAt || member.lastJoinedAt) {
    return (
      <span className="shrink-0 text-sm text-muted-foreground">
        마지막 접속 {formatRelativeTime(member.lastQuitAt ?? member.lastJoinedAt)}
      </span>
    );
  }
  return <span className="shrink-0 rounded-full bg-red-500/10 px-2 py-0.5 text-xs font-semibold text-red-400">미접속</span>;
}
