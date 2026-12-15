import { useCallback, useEffect, useMemo, useRef, useState } from "react";
import { Toaster, toast } from "sonner";
import {
  ApiError,
  addWhitelistMember,
  executeServerCommand,
  fetchAchievementDetail,
  fetchAchievementOverview,
  fetchAuthSession,
  fetchBackups,
  fetchDashboard,
  fetchMemberAchievements,
  fetchMemberStatistics,
  fetchRanking,
  fetchRoster,
  fetchRosterMember,
  fetchServerState,
  loginAdmin,
  logoutAdmin,
  removeWhitelistMember,
  sendServerNotice,
  deleteBackup,
  startBackup,
  subscribeDashboardEvents,
  updateDisplayName,
  updateOperator,
  updateServerDifficulty,
  updateServerGamerule
} from "./api";
import { AchievementDetailView } from "./features/achievements/AchievementDetailView";
import { AchievementsPage } from "./features/achievements/AchievementsPage";
import { MemberAchievementView } from "./features/achievements/MemberAchievementView";
import { AdminLoginView } from "./features/auth/AdminLoginView";
import { BackupView } from "./features/backup/BackupView";
import { TradesView } from "./features/trades/TradesView";
import { MapView } from "./features/map/MapView";
import { DashboardView } from "./features/dashboard/DashboardView";
import { AppShell } from "./features/layout/AppShell";
import { ManageView } from "./features/manage/ManageView";
import { formatBytes, memberLabel } from "./features/members/formatters";
import { MemberProfileView } from "./features/members/MemberProfileView";
import { MemberModal, type MemberTab } from "./features/members/MemberModal";
import { MembersView } from "./features/members/MembersView";
import { MemberStatisticsView } from "./features/members/MemberStatisticsView";
import { buildHashRoute, getSection, parseHashRoute, type AppRoute } from "./features/navigation/routes";
import type {
  AchievementDetailData,
  AchievementOverview,
  BackupList,
  DashboardData,
  MemberAchievementOverview,
  MemberStatisticsOverview,
  RankingItem,
  RosterMember,
  RosterMemberDetail,
  ServerState
} from "./types";

type AuthStatus = "checking" | "authenticated" | "unauthenticated";
const THEME_KEY = "pyundle-admin-theme";
const POLL_MS = 5_000;

function errorMessage(error: unknown) {
  return error instanceof Error ? error.message : "요청에 실패했습니다.";
}

export default function App() {
  const [authStatus, setAuthStatus] = useState<AuthStatus>("checking");
  const [authError, setAuthError] = useState<string | null>(null);
  const [password, setPassword] = useState("");
  const [authSubmitting, setAuthSubmitting] = useState(false);
  const [route, setRoute] = useState<AppRoute>(() => parseHashRoute(window.location.hash));
  const [dark, setDark] = useState(() => localStorage.getItem(THEME_KEY) === "dark");

  const [dashboard, setDashboard] = useState<DashboardData | null>(null);
  const [roster, setRoster] = useState<RosterMember[] | null>(null);
  const [member, setMember] = useState<RosterMemberDetail | null>(null);
  const [memberAchievements, setMemberAchievements] = useState<MemberAchievementOverview | null>(null);
  const [memberStatistics, setMemberStatistics] = useState<MemberStatisticsOverview | null>(null);
  const [ranking, setRanking] = useState<RankingItem[] | null>(null);
  const [achievements, setAchievements] = useState<AchievementOverview | null>(null);
  const [achievementDetail, setAchievementDetail] = useState<AchievementDetailData | null>(null);
  const [serverState, setServerState] = useState<ServerState | null>(null);
  const [backups, setBackups] = useState<BackupList | null>(null);
  const [backupStarting, setBackupStarting] = useState(false);
  const [logRefreshToken, setLogRefreshToken] = useState(0);
  const routeRef = useRef(route);
  routeRef.current = route;

  useEffect(() => {
    document.documentElement.classList.toggle("dark", dark);
    localStorage.setItem(THEME_KEY, dark ? "dark" : "light");
  }, [dark]);

  useEffect(() => {
    const onHashChange = () => setRoute(parseHashRoute(window.location.hash));
    window.addEventListener("hashchange", onHashChange);
    return () => window.removeEventListener("hashchange", onHashChange);
  }, []);

  const navigate = useCallback((next: AppRoute) => {
    window.location.hash = buildHashRoute(next);
  }, []);

  const handleError = useCallback((error: unknown) => {
    if (error instanceof ApiError && error.status === 401) {
      setAuthStatus("unauthenticated");
      return;
    }
    toast.error(errorMessage(error));
  }, []);

  useEffect(() => {
    fetchAuthSession()
      .then((session) => setAuthStatus(session.authenticated ? "authenticated" : "unauthenticated"))
      .catch((error) => {
        setAuthError(errorMessage(error));
        setAuthStatus("unauthenticated");
      });
  }, []);

  // Loads whatever the current page shows. Called on navigation, on a timer and on live events.
  const refresh = useCallback(async () => {
    const current = routeRef.current;
    const tasks: Array<Promise<unknown>> = [fetchDashboard().then(setDashboard)];
    switch (current.section) {
      case "members":
        tasks.push(fetchRoster().then((data) => setRoster(data.items)));
        break;
      case "member-detail":
        tasks.push(fetchRoster().then((data) => setRoster(data.items)));
        tasks.push(fetchRosterMember(current.uuid).then(setMember));
        break;
      case "member-achievements":
        tasks.push(fetchRoster().then((data) => setRoster(data.items)));
        tasks.push(fetchMemberAchievements(current.uuid).then(setMemberAchievements));
        break;
      case "member-statistics":
        tasks.push(fetchRoster().then((data) => setRoster(data.items)));
        tasks.push(fetchMemberStatistics(current.uuid).then(setMemberStatistics));
        break;
      case "achievements":
        tasks.push(fetchRanking().then((data) => setRanking(data.items)));
        tasks.push(fetchAchievementOverview().then(setAchievements));
        break;
      case "achievement-detail":
        tasks.push(fetchAchievementDetail(current.achievementId).then(setAchievementDetail));
        break;
      case "manage":
        tasks.push(fetchServerState().then(setServerState));
        tasks.push(fetchRoster().then((data) => setRoster(data.items)));
        break;
      case "backup":
        tasks.push(fetchBackups().then(setBackups));
        break;
    }
    const results = await Promise.allSettled(tasks);
    const failure = results.find((result) => result.status === "rejected");
    if (failure && failure.status === "rejected") {
      handleError(failure.reason);
    }
  }, [handleError]);

  useEffect(() => {
    if (authStatus !== "authenticated") {
      return;
    }
    if (route.section === "member-detail") {
      setMember(null);
    }
    if (route.section === "member-achievements") {
      setMemberAchievements(null);
    }
    if (route.section === "member-statistics") {
      setMemberStatistics(null);
    }
    if (route.section === "achievement-detail") {
      setAchievementDetail(null);
    }
    void refresh();
  }, [authStatus, route, refresh]);

  useEffect(() => {
    if (authStatus !== "authenticated") {
      return;
    }
    const timer = window.setInterval(() => {
      if (document.visibilityState === "visible") {
        void refresh();
      }
    }, POLL_MS);
    return () => window.clearInterval(timer);
  }, [authStatus, refresh]);

  useEffect(() => {
    if (authStatus !== "authenticated") {
      return;
    }
    const source = subscribeDashboardEvents((event) => {
      if (event.type === "server.notice.broadcasted" && event.message) {
        toast(`공지: ${event.message}`);
      }
      if (event.type === "server.command.executed" && event.command) {
        (event.success ? toast.success : toast.error)(event.message || `/${event.command}`);
        setLogRefreshToken((value) => value + 1);
      }
      if (["player.joined", "player.left", "member.changed", "achievements.updated"].includes(event.type)) {
        void refresh();
      }
    });
    return () => source.close();
  }, [authStatus, refresh]);

  async function handleLogin() {
    setAuthSubmitting(true);
    setAuthError(null);
    try {
      await loginAdmin(password);
      setPassword("");
      setAuthStatus("authenticated");
    } catch (error) {
      setAuthError(errorMessage(error));
    } finally {
      setAuthSubmitting(false);
    }
  }

  async function handleLogout() {
    await logoutAdmin().catch(() => undefined);
    setAuthStatus("unauthenticated");
  }

  async function runAction(action: () => Promise<unknown>, success: string) {
    try {
      await action();
      toast.success(success);
      await refresh();
      return true;
    } catch (error) {
      handleError(error);
      return false;
    }
  }

  const commandTargets = useMemo(
    () =>
      (roster ?? [])
        .filter((entry) => entry.whitelisted)
        .map((entry) => ({
          label: memberLabel(entry),
          insertValue: entry.name,
          detail: entry.displayName ? `마크 닉네임: ${entry.name}` : "멤버"
        })),
    [roster]
  );

  const closeMember = useCallback(() => navigate({ section: "members" }), [navigate]);
  const section = getSection(route);
  const hostMemory = dashboard?.status.hostMemory;

  let page: React.ReactNode = null;
  switch (route.section) {
    case "dashboard":
      page = (
        <DashboardView
          data={dashboard}
          onOpenMember={(uuid) => navigate({ section: "member-detail", uuid })}
          onOpenLogs={() => navigate({ section: "manage" })}
        />
      );
      break;
    case "members":
    case "member-detail":
    case "member-achievements":
    case "member-statistics": {
      const openUuid = route.section === "members" ? null : route.uuid;
      const tab: MemberTab =
        route.section === "member-statistics" ? "statistics" : route.section === "member-achievements" ? "achievements" : "info";
      page = (
        <>
          <MembersView
            members={roster}
            onOpen={(uuid) => navigate({ section: "member-detail", uuid })}
            onAdd={(name, displayName) =>
              runAction(() => addWhitelistMember(name, displayName), `${displayName}(${name})을(를) 추가했습니다.`)
            }
            onRemove={(entry) => {
              if (window.confirm(`${memberLabel(entry)}(${entry.name})을(를) 화이트리스트에서 뺄까요?`)) {
                void runAction(() => removeWhitelistMember(entry.name), "화이트리스트에서 뺐습니다.");
              }
            }}
          />
          {openUuid ? (
            <MemberModal
              member={roster?.find((entry) => entry.uuid === openUuid) ?? null}
              tab={tab}
              onTab={(next) =>
                navigate(
                  next === "info"
                    ? { section: "member-detail", uuid: openUuid }
                    : next === "statistics"
                      ? { section: "member-statistics", uuid: openUuid }
                      : { section: "member-achievements", uuid: openUuid }
                )
              }
              onClose={closeMember}
            >
              {tab === "info" ? (
                <MemberProfileView
                  embedded
                  member={member && member.uuid === openUuid ? member : null}
                  onBack={closeMember}
                  onRename={async (displayName) => {
                    await runAction(() => updateDisplayName(openUuid, displayName), "표시 이름을 바꿨습니다.");
                  }}
                  onToggleOperator={async (operator) => {
                    await runAction(() => updateOperator(openUuid, operator), operator ? "관리자를 켰습니다." : "관리자를 껐습니다.");
                  }}
                  onOpenAchievements={() => navigate({ section: "member-achievements", uuid: openUuid })}
                  onOpenStatistics={() => navigate({ section: "member-statistics", uuid: openUuid })}
                />
              ) : tab === "statistics" ? (
                <MemberStatisticsView embedded data={memberStatistics} loading={memberStatistics === null} onBack={closeMember} />
              ) : (
                <MemberAchievementView
                  embedded
                  data={memberAchievements}
                  loading={memberAchievements === null}
                  onBack={closeMember}
                  onOpenDetail={(achievementId) => navigate({ section: "achievement-detail", achievementId })}
                />
              )}
            </MemberModal>
          ) : null}
        </>
      );
      break;
    }
    case "achievements":
      page = (
        <AchievementsPage
          ranking={ranking}
          overview={achievements}
          onOpenMember={(uuid) => navigate({ section: "member-detail", uuid })}
        />
      );
      break;
    case "achievement-detail":
      page = (
        <AchievementDetailView
          data={achievementDetail}
          loading={achievementDetail === null}
          onBack={() => window.history.back()}
          onOpenMemberDetail={(uuid) => navigate({ section: "member-detail", uuid })}
        />
      );
      break;
    case "manage":
      page = (
        <ManageView
          serverState={serverState}
          commandTargets={commandTargets}
          logRefreshToken={logRefreshToken}
          onSendNotice={async (message) => {
            await runAction(() => sendServerNotice(message), "공지를 보냈습니다.");
          }}
          onExecuteCommand={async (command) => {
            try {
              const result = await executeServerCommand(command);
              if (result.output !== undefined) {
                toast.success(result.output.trim() || `/${command} 실행됨`);
                setLogRefreshToken((value) => value + 1);
              }
            } catch (error) {
              handleError(error);
            }
          }}
          onChangeDifficulty={async (difficulty) => {
            await runAction(() => updateServerDifficulty(difficulty), "난이도를 바꿨습니다.");
          }}
          onChangeBooleanRule={async (key, value) => {
            await runAction(() => updateServerGamerule(key, value), `${key}: ${value ? "켬" : "끔"}`);
          }}
          onChangeIntegerRule={async (key, value) => {
            await runAction(() => updateServerGamerule(key, value), `${key}: ${value}`);
          }}
        />
      );
      break;
    case "backup":
      page = (
        <BackupView
          data={backups}
          starting={backupStarting}
          onStart={() => {
            setBackupStarting(true);
            void runAction(startBackup, "백업을 시작했습니다. 1~2분 걸립니다.").finally(() => setBackupStarting(false));
          }}
          onDelete={async (item, includeRemote) => {
            try {
              const result = await deleteBackup(item.kind, item.file, includeRemote);
              (result.remote === "failed" ? toast.warning : toast.success)(result.message);
              await refresh();
              return true;
            } catch (error) {
              handleError(error);
              return false;
            }
          }}
        />
      );
      break;
    case "trades":
      page = <TradesView />;
      break;
    case "map":
      page = <MapView />;
      break;
  }

  return (
    <>
      <Toaster position="top-right" closeButton richColors theme={dark ? "dark" : "light"} />
      {authStatus === "checking" ? (
        <div className="flex min-h-screen items-center justify-center text-sm text-muted-foreground">불러오는 중…</div>
      ) : authStatus === "unauthenticated" ? (
        <AdminLoginView
          error={authError}
          password={password}
          submitting={authSubmitting}
          onChangePassword={setPassword}
          onSubmit={() => void handleLogin()}
        />
      ) : (
        <AppShell
          section={section}
          serverOnline={dashboard ? dashboard.status.online : null}
          onlineCount={dashboard?.onlineCount ?? 0}
          hostAvailableText={hostMemory ? formatBytes(hostMemory.availableBytes) : null}
          dark={dark}
          onToggleTheme={() => setDark((value) => !value)}
          onNavigate={(next) => navigate({ section: next } as AppRoute)}
          onLogout={() => void handleLogout()}
        >
          {page}
        </AppShell>
      )}
    </>
  );
}
