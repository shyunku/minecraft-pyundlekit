import type { ReactNode } from "react";
import { PlayerAvatar } from "../../components/ui/avatar";
import { Tag } from "../../components/ui/parts";
import { Popup, PopupClose } from "../../components/ui/popup";
import { cn } from "../../lib/utils";
import type { RosterMember } from "../../types";
import { formatRelativeTime, hasJoined, lastSeen, memberLabel } from "./formatters";
import { Seen } from "./MemberTable";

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
  const label = member ? memberLabel(member) : "불러오는 중…";
  return (
    <Popup
      title={label}
      onClose={onClose}
      className="md:h-[680px] md:max-w-3xl"
      header={
        <div className="border-b border-border bg-card px-4 pt-4 md:px-5">
          <div className="flex items-center gap-3">
            {member ? <PlayerAvatar uuid={member.uuid} label={label} size={40} online={member.online} /> : null}
            <div className="min-w-0 flex-1">
              <p className="flex items-center gap-2">
                <b className="truncate text-lg leading-6">{label}</b>
                {member?.operator ? <Tag tone="primary">관리자</Tag> : null}
              </p>
              {member ? (
                <p className="truncate text-sm text-muted-foreground">
                  {member.name} ·{" "}
                  {member.online || !hasJoined(member) ? <Seen member={member} /> : `마지막 접속 ${formatRelativeTime(lastSeen(member))}`}
                </p>
              ) : null}
            </div>
            <PopupClose />
          </div>
          <div role="tablist" className="mt-3 flex gap-1">
            {TABS.map((item) => (
              <button
                key={item.id}
                type="button"
                role="tab"
                aria-selected={item.id === tab}
                onClick={() => onTab(item.id)}
                className={cn(
                  "-mb-px border-b-2 px-3 pb-2 text-sm font-semibold",
                  item.id === tab ? "border-primary text-foreground" : "border-transparent text-muted-foreground hover:text-foreground"
                )}
              >
                {item.label}
              </button>
            ))}
          </div>
        </div>
      }
    >
      {children}
    </Popup>
  );
}
