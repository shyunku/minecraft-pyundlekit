import { Archive, ArrowLeftRight, CalendarClock, Gauge, LogOut, Map as MapIcon, Moon, SquareTerminal, Star, Sun, Users } from "lucide-react";
import type { ReactNode } from "react";
import { cn } from "../../lib/utils";
import { buildHashRoute, type Section } from "../navigation/routes";

const NAV: Array<{ id: Section; label: string; icon: typeof Gauge }> = [
  { id: "dashboard", label: "대시보드", icon: Gauge },
  { id: "members", label: "멤버", icon: Users },
  { id: "achievements", label: "업적", icon: Star },
  { id: "manage", label: "관리", icon: SquareTerminal },
  { id: "backup", label: "백업", icon: Archive },
  { id: "trades", label: "거래", icon: ArrowLeftRight },
  { id: "map", label: "지도", icon: MapIcon },
  { id: "events", label: "이벤트", icon: CalendarClock }
];

export function Logo({ size = "sm" }: { size?: "sm" | "lg" }) {
  return (
    <div className="flex shrink-0 items-center gap-2 whitespace-nowrap text-base font-extrabold">
      <span className={cn("inline-block rounded-md bg-gradient-to-br from-[#57b2f0] to-[#2673c9]", size === "lg" ? "h-7 w-7" : "h-6 w-6")} />
      편들 관리자
    </div>
  );
}

export function AppShell({
  section,
  serverOnline,
  onlineCount,
  hostAvailableText,
  dark,
  onToggleTheme,
  onLogout,
  children
}: {
  section: Section;
  serverOnline: boolean | null;
  onlineCount: number;
  hostAvailableText: string | null;
  dark: boolean;
  onToggleTheme: () => void;
  onLogout: () => void;
  children: ReactNode;
}) {
  return (
    <div className="flex h-dvh flex-col text-sm">
      <header className="flex h-14 shrink-0 items-center gap-3 border-b border-border bg-sidebar px-4 md:px-5">
        <Logo />
        <div className="ml-auto flex items-center gap-2 text-sm text-muted-foreground sm:gap-4">
          <span className="flex items-center gap-1.5 whitespace-nowrap">
            <span
              className={cn(
                "inline-block h-2 w-2 rounded-full",
                serverOnline === null ? "bg-muted-foreground" : serverOnline ? "bg-green-500" : "bg-red-500"
              )}
            />
            {serverOnline === false ? (
              "서버 꺼짐"
            ) : (
              <>
                {serverOnline ? <span className="hidden sm:inline">서버 켜짐 ·</span> : null} 접속 {onlineCount}명
              </>
            )}
          </span>
          {hostAvailableText ? <span className="hidden whitespace-nowrap lg:inline">메모리 여유 {hostAvailableText}</span> : null}
          <button
            type="button"
            onClick={onToggleTheme}
            className="inline-flex h-9 w-9 items-center justify-center rounded-lg border border-border bg-card text-foreground hover:bg-accent"
            title={dark ? "밝게" : "어둡게"}
            aria-label={dark ? "밝은 테마로" : "어두운 테마로"}
          >
            {dark ? <Sun className="h-4 w-4" /> : <Moon className="h-4 w-4" />}
          </button>
          <button
            type="button"
            onClick={onLogout}
            aria-label="로그아웃"
            className="inline-flex h-9 items-center gap-1.5 whitespace-nowrap rounded-lg border border-border bg-card px-2.5 font-semibold text-foreground hover:bg-accent sm:px-3"
          >
            <LogOut className="h-4 w-4" />
            <span className="hidden sm:inline">로그아웃</span>
          </button>
        </div>
      </header>
      {/* The menu is at the very bottom on phones and on the left on wider screens. */}
      <div className="flex min-h-0 flex-1 flex-col-reverse md:flex-row">
        <nav
          aria-label="메뉴"
          className="grid shrink-0 auto-cols-fr grid-flow-col border-t border-border bg-sidebar px-1 pb-[env(safe-area-inset-bottom)] md:flex md:w-48 md:flex-col md:gap-1 md:border-r md:border-t-0 md:p-3"
        >
          {NAV.map(({ id, label, icon: Icon }) => {
            const active = id === section;
            return (
              <a
                key={id}
                href={buildHashRoute({ section: id })}
                aria-current={active ? "page" : undefined}
                className={cn(
                  "-mt-px flex min-w-0 flex-col items-center gap-1 whitespace-nowrap border-t-2 py-2 text-[11px] font-semibold md:mt-0 md:flex-row md:gap-2.5 md:rounded-lg md:border-t-0 md:px-3 md:py-2.5 md:text-sm",
                  active
                    ? "border-primary text-primary md:bg-primary/10"
                    : "border-transparent text-muted-foreground hover:text-foreground md:hover:bg-accent"
                )}
              >
                <Icon className="h-5 w-5 md:h-4 md:w-4" />
                {label}
              </a>
            );
          })}
        </nav>
        <main className="min-h-0 min-w-0 flex-1 overflow-y-auto overflow-x-hidden px-4 py-5 md:px-6">{children}</main>
      </div>
    </div>
  );
}
