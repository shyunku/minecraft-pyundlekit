import { Archive, ArrowLeftRight, Gauge, LogOut, Map as MapIcon, Moon, Star, Sun, TerminalSquare, Users } from "lucide-react";
import type { ReactNode } from "react";
import type { Section } from "../navigation/routes";

const NAV: Array<{ id: Section; label: string; icon: typeof Gauge }> = [
  { id: "dashboard", label: "대시보드", icon: Gauge },
  { id: "members", label: "멤버", icon: Users },
  { id: "achievements", label: "업적", icon: Star },
  { id: "manage", label: "관리", icon: TerminalSquare },
  { id: "backup", label: "백업", icon: Archive },
  { id: "trades", label: "거래", icon: ArrowLeftRight },
  { id: "map", label: "지도", icon: MapIcon }
];

export function AppShell({
  section,
  serverOnline,
  onlineCount,
  hostAvailableText,
  dark,
  onToggleTheme,
  onNavigate,
  onLogout,
  children
}: {
  section: Section;
  serverOnline: boolean | null;
  onlineCount: number;
  hostAvailableText: string | null;
  dark: boolean;
  onToggleTheme: () => void;
  onNavigate: (section: Section) => void;
  onLogout: () => void;
  children: ReactNode;
}) {
  return (
    <div className="flex h-screen flex-col">
      <header className="flex h-14 shrink-0 items-center gap-4 border-b border-border bg-sidebar px-5">
        <div className="flex shrink-0 items-center gap-2 whitespace-nowrap text-base font-extrabold">
          <span className="inline-block h-6 w-6 rounded-md bg-gradient-to-br from-green-400 to-green-600" />
          편들 관리자
        </div>
        <div className="ml-auto flex items-center gap-2 text-sm text-muted-foreground sm:gap-4">
          <span className="flex items-center gap-1.5 whitespace-nowrap">
            <span
              className={`inline-block h-2 w-2 rounded-full ${
                serverOnline === null ? "bg-muted-foreground" : serverOnline ? "bg-green-500" : "bg-red-500"
              }`}
            />
            {serverOnline === false ? "서버 꺼짐" : (
              <>
                <span className="hidden sm:inline">서버 켜짐 · </span>
                {onlineCount}명
              </>
            )}
          </span>
          {hostAvailableText ? <span className="hidden sm:inline">메모리 여유 {hostAvailableText}</span> : null}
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
            className="inline-flex h-9 items-center gap-1.5 rounded-lg border border-border bg-card px-3 font-semibold text-foreground hover:bg-accent"
          >
            <LogOut className="h-4 w-4" />
            <span className="hidden sm:inline">로그아웃</span>
          </button>
        </div>
      </header>
      <div className="flex min-h-0 flex-1 flex-col md:flex-row">
        <nav className="flex shrink-0 gap-1 overflow-x-auto border-b border-border bg-sidebar p-2 md:w-52 md:flex-col md:border-b-0 md:border-r md:p-3">
          {NAV.map((item) => {
            const Icon = item.icon;
            const active = item.id === section;
            return (
              <button
                key={item.id}
                type="button"
                onClick={() => onNavigate(item.id)}
                className={`flex shrink-0 items-center gap-2.5 rounded-lg px-3 py-2.5 text-sm font-semibold transition ${
                  active ? "bg-background text-foreground" : "text-muted-foreground hover:bg-accent hover:text-foreground"
                }`}
              >
                <Icon className="h-4 w-4" />
                {item.label}
              </button>
            );
          })}
        </nav>
        <main className="min-w-0 flex-1 overflow-auto px-4 py-5 md:px-6">{children}</main>
      </div>
    </div>
  );
}

export function PageTitle({ children, note }: { children: ReactNode; note?: ReactNode }) {
  return (
    <h1 className="mb-4 flex items-baseline gap-2 text-xl font-bold">
      {children}
      {note ? <span className="text-sm font-normal text-muted-foreground">{note}</span> : null}
    </h1>
  );
}
