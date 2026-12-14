import {
  startTransition,
  useDeferredValue,
  useEffect,
  useMemo,
  useRef,
  useState
} from "react";
import type { CSSProperties } from "react";
import { Toaster, toast } from "sonner";
import {
  ApiError,
  createMember,
  deleteMemberAuthCode,
  executeServerCommand,
  fetchAchievementDetail,
  fetchAchievementOverview,
  fetchAuthSession,
  fetchMemberAchievements,
  fetchMemberDetail,
  fetchMemberStatistics,
  fetchMembers,
  resetMemberAchievements,
  fetchServerState,
  fetchSystemStatus,
  loginAdmin,
  logoutAdmin,
  sendServerNotice,
  subscribeDashboardEvents,
  updateMemberAdmin,
  updateServerDifficulty,
  updateServerGamerule,
  unregisterMember
} from "./api";
import { AdminHeader } from "./components/layout/AdminHeader";
import { FloatingHomeButton } from "./components/layout/FloatingHomeButton";
import { SystemStatusBar } from "./components/layout/SystemStatusBar";
import { Button } from "./components/ui/button";
import { Tabs } from "./components/ui/tabs";
import { AchievementDetailView } from "./features/achievements/AchievementDetailView";
import { AchievementOverviewView } from "./features/achievements/AchievementOverviewView";
import { MemberAchievementView } from "./features/achievements/MemberAchievementView";
import { AdminLoginView } from "./features/auth/AdminLoginView";
import { GeneralView } from "./features/general/GeneralView";
import { ManagementView } from "./features/management/ManagementView";
import { MemberDashboardView } from "./features/members/MemberDashboardView";
import { MemberDetailView } from "./features/members/MemberDetailView";
import { MemberStatisticsView } from "./features/members/MemberStatisticsView";
import { PrimaryTabs } from "./features/navigation/PrimaryTabs";
import {
  buildHashRoute,
  getPrimarySection,
  type AppRoute,
  parseHashRoute
} from "./features/navigation/routes";
import { ServerWorldView } from "./features/server/ServerWorldView";
import type {
  AchievementDetailData,
  AchievementOverview,
  MemberAchievementOverview,
  MemberDetail,
  MemberRecord,
  MemberStatisticsOverview,
  MemberSummary,
  ServerState,
  SystemStatus
} from "./types";

const defaultRoute: AppRoute = { section: "members" };
const koreanCollator = new Intl.Collator("ko");
type AuthStatus = "checking" | "authenticated" | "unauthenticated";
const memberRefreshEventTypes = new Set([
  "member.created",
  "member.registered",
  "member.deleted",
  "member.admin.updated",
  "player.joined",
  "player.left"
]);

function compareRegisteredMembers(left: MemberRecord, right: MemberRecord) {
  if (right.score !== left.score) {
    return right.score - left.score;
  }

  const nameComparison = koreanCollator.compare(left.playerName, right.playerName);
  if (nameComparison !== 0) {
    return nameComparison;
  }

  if (left.isOnline !== right.isOnline) {
    return left.isOnline ? -1 : 1;
  }

  return 0;
}

function readCurrentRoute() {
  if (typeof window === "undefined") {
    return defaultRoute;
  }

  return parseHashRoute(window.location.hash);
}

export default function App() {
  const [authStatus, setAuthStatus] = useState<AuthStatus>("checking");
  const [authSubmitting, setAuthSubmitting] = useState(false);
  const [authError, setAuthError] = useState<string | null>(null);
  const [rootPassword, setRootPassword] = useState("");
  const [route, setRoute] = useState<AppRoute>(readCurrentRoute);
  const [members, setMembers] = useState<MemberRecord[]>([]);
  const [summary, setSummary] = useState<MemberSummary | null>(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);
  const [query, setQuery] = useState("");
  const [memberView, setMemberView] = useState<"all" | "registered" | "unregistered">("registered");
  const [dialogOpen, setDialogOpen] = useState(false);
  const [newPlayerName, setNewPlayerName] = useState("");
  const [confirmDeleteMember, setConfirmDeleteMember] = useState<MemberRecord | null>(null);
  const [submitting, setSubmitting] = useState(false);
  const [selectedMemberDetail, setSelectedMemberDetail] = useState<MemberDetail | null>(null);
  const [detailLoading, setDetailLoading] = useState(false);
  const [adminUpdating, setAdminUpdating] = useState(false);
  const [serverState, setServerState] = useState<ServerState | null>(null);
  const [serverLogRefreshToken, setServerLogRefreshToken] = useState(0);
  const [systemStatus, setSystemStatus] = useState<SystemStatus | null>(null);
  const [achievementOverview, setAchievementOverview] = useState<AchievementOverview | null>(null);
  const [achievementDetail, setAchievementDetail] = useState<AchievementDetailData | null>(null);
  const [memberAchievementOverview, setMemberAchievementOverview] = useState<MemberAchievementOverview | null>(null);
  const [memberStatisticsOverview, setMemberStatisticsOverview] = useState<MemberStatisticsOverview | null>(null);
  const [achievementLoading, setAchievementLoading] = useState(false);
  const deferredQuery = useDeferredValue(query);
  const lastDashboardEventAtRef = useRef(Date.now());
  const isDocumentVisibleRef = useRef(
    typeof document === "undefined" ? true : document.visibilityState === "visible"
  );

  function resetDashboardState() {
    startTransition(() => {
      setMembers([]);
      setSummary(null);
      setSelectedMemberDetail(null);
      setServerState(null);
      setSystemStatus(null);
      setAchievementOverview(null);
      setAchievementDetail(null);
      setMemberAchievementOverview(null);
      setMemberStatisticsOverview(null);
      setLoading(false);
      setError(null);
      setDetailLoading(false);
      setAchievementLoading(false);
      setAdminUpdating(false);
      setServerLogRefreshToken(0);
    });
  }

  function handleUnauthorized() {
    resetDashboardState();
    setAuthStatus("unauthenticated");
    setAuthError("세션이 만료되었습니다. 다시 로그인해주세요.");
    setRootPassword("");
  }

  function isUnauthorizedError(error: unknown) {
    return error instanceof ApiError && error.status === 401;
  }

  function navigate(nextRoute: AppRoute) {
    if (typeof window === "undefined") {
      setRoute(nextRoute);
      return;
    }

    const nextHash = buildHashRoute(nextRoute);
    if (window.location.hash === nextHash) {
      setRoute(nextRoute);
      return;
    }

    window.location.hash = nextHash;
  }

  function pushToast(message: string, type: "success" | "error" | "info" = "info") {
    const options = {
      duration: 4000
    };

    if (type === "success") {
      toast.success(message, options);
      return;
    }

    if (type === "error") {
      toast.error(message, options);
      return;
    }

    toast(message, options);
  }

  async function loadMembers() {
    try {
      const response = await fetchMembers();

      startTransition(() => {
        setMembers(response.items);
        setSummary(response.summary);
        setError(null);
        setLoading(false);
      });
    } catch (loadError) {
      if (isUnauthorizedError(loadError)) {
        handleUnauthorized();
        return;
      }

      startTransition(() => {
        setError(
          loadError instanceof Error
            ? loadError.message
            : "멤버 목록을 불러오지 못했습니다."
        );
        setLoading(false);
      });
    }
  }

  async function loadServerState() {
    try {
      setServerState(await fetchServerState());
    } catch (loadError) {
      if (isUnauthorizedError(loadError)) {
        handleUnauthorized();
      }
    }
  }

  async function loadSystemStatus() {
    try {
      setSystemStatus(await fetchSystemStatus());
    } catch (loadError) {
      if (isUnauthorizedError(loadError)) {
        handleUnauthorized();
      }
    }
  }

  async function loadMemberDetail(memberId: number, silent = false) {
    if (!silent) {
      setDetailLoading(true);
    }

    try {
      const detail = await fetchMemberDetail(memberId);

      startTransition(() => {
        setSelectedMemberDetail(detail);
        setError(null);
        setDetailLoading(false);
      });
    } catch (detailError) {
      if (isUnauthorizedError(detailError)) {
        handleUnauthorized();
        return;
      }

      startTransition(() => {
        setSelectedMemberDetail(null);
        setError(
          detailError instanceof Error
            ? detailError.message
            : "플레이어 정보를 불러오지 못했습니다."
        );
        setDetailLoading(false);
      });
    }
  }

  async function loadAchievementDetail(achievementId: string, silent = false) {
    if (!silent) {
      setAchievementLoading(true);
    }

    try {
      const response = await fetchAchievementDetail(achievementId);

      startTransition(() => {
        setAchievementDetail(response);
        setError(null);
        setAchievementLoading(false);
      });
    } catch (loadError) {
      if (isUnauthorizedError(loadError)) {
        handleUnauthorized();
        return;
      }

      startTransition(() => {
        setError(
          loadError instanceof Error
            ? loadError.message
            : "업적 상세를 불러오지 못했습니다."
        );
        setAchievementLoading(false);
      });
    }
  }

  async function loadMemberAchievements(memberId: number, silent = false) {
    if (!silent) {
      setAchievementLoading(true);
    }

    try {
      const response = await fetchMemberAchievements(memberId);

      startTransition(() => {
        setMemberAchievementOverview(response);
        setError(null);
        setAchievementLoading(false);
      });
    } catch (loadError) {
      if (isUnauthorizedError(loadError)) {
        handleUnauthorized();
        return;
      }

      startTransition(() => {
        setError(
          loadError instanceof Error
            ? loadError.message
            : "유저 업적 목록을 불러오지 못했습니다."
        );
        setAchievementLoading(false);
      });
    }
  }

  async function loadMemberStatistics(memberId: number, silent = false) {
    if (!silent) {
      setAchievementLoading(true);
    }

    try {
      const response = await fetchMemberStatistics(memberId);

      startTransition(() => {
        setMemberStatisticsOverview(response);
        setError(null);
        setAchievementLoading(false);
      });
    } catch (loadError) {
      if (isUnauthorizedError(loadError)) {
        handleUnauthorized();
        return;
      }

      startTransition(() => {
        setError(
          loadError instanceof Error
            ? loadError.message
            : "유저 통계를 불러오지 못했습니다."
        );
        setAchievementLoading(false);
      });
    }
  }

  async function loadAchievementOverview(silent = false) {
    if (!silent) {
      setAchievementLoading(true);
    }

    try {
      const response = await fetchAchievementOverview();

      startTransition(() => {
        setAchievementOverview(response);
        setError(null);
        setAchievementLoading(false);
      });
    } catch (loadError) {
      if (isUnauthorizedError(loadError)) {
        handleUnauthorized();
        return;
      }

      startTransition(() => {
        setError(
          loadError instanceof Error
            ? loadError.message
            : "업적 목록을 불러오지 못했습니다."
        );
        setAchievementLoading(false);
      });
    }
  }

  useEffect(() => {
    if (typeof window === "undefined") {
      return;
    }

    if (!window.location.hash) {
      window.location.hash = buildHashRoute(defaultRoute);
    }

    const handleHashChange = () => {
      setRoute(parseHashRoute(window.location.hash));
    };

    handleHashChange();
    window.addEventListener("hashchange", handleHashChange);

    return () => {
      window.removeEventListener("hashchange", handleHashChange);
    };
  }, []);

  useEffect(() => {
    void fetchAuthSession()
      .then((session) => {
        setAuthStatus(session.authenticated ? "authenticated" : "unauthenticated");
        setAuthError(null);
      })
      .catch((sessionError) => {
        setAuthStatus("unauthenticated");
        setAuthError(
          sessionError instanceof Error
            ? sessionError.message
            : "인증 상태를 확인하지 못했습니다."
        );
      });
  }, []);

  useEffect(() => {
    if (authStatus !== "authenticated") {
      return;
    }

    void loadMembers();
    void loadServerState();
    void loadSystemStatus();
  }, [authStatus]);

  useEffect(() => {
    if (authStatus !== "authenticated") {
      return;
    }

    const timer = window.setInterval(() => {
      void loadSystemStatus();
    }, 1000);

    return () => {
      window.clearInterval(timer);
    };
  }, [authStatus]);

  useEffect(() => {
    if (authStatus !== "authenticated") {
      return;
    }

    const handleVisibilityChange = () => {
      const isVisible = document.visibilityState === "visible";
      isDocumentVisibleRef.current = isVisible;

      if (!isVisible) {
        return;
      }

      void loadMembers();
    };

    document.addEventListener("visibilitychange", handleVisibilityChange);

    const timer = window.setInterval(() => {
      if (!isDocumentVisibleRef.current) {
        return;
      }

      if (Date.now() - lastDashboardEventAtRef.current < 5000) {
        return;
      }

      void loadMembers();
    }, 5000);

    return () => {
      document.removeEventListener("visibilitychange", handleVisibilityChange);
      window.clearInterval(timer);
    };
  }, [authStatus]);

  useEffect(() => {
    if (authStatus !== "authenticated") {
      return;
    }

    const eventSource = subscribeDashboardEvents((event) => {
      lastDashboardEventAtRef.current = Date.now();

      if (event.type === "server.state.updated" && event.state) {
        setServerState(event.state);
        return;
      }

      if (event.type === "server.notice.broadcasted" && event.message) {
        pushToast(`[시스템] ${event.message}`, "info");
        return;
      }

      if (event.type === "server.command.executed") {
        const commandLabel =
          typeof event.command === "string" && event.command.startsWith("/")
            ? event.command
            : `/${typeof event.command === "string" ? event.command : ""}`;
        pushToast(
          event.success
            ? `명령 실행 성공: ${commandLabel}`
            : `명령 실행 실패: ${event.message || commandLabel}`,
          event.success ? "success" : "error"
        );
        return;
      }

      if (event.type === "server.logs.updated") {
        setServerLogRefreshToken((current) => current + 1);
        return;
      }

      if (event.type === "achievements.updated") {
        if (route.section === "member-achievements") {
          void loadMemberAchievements(route.memberId, true);
        }

        if (route.section === "member-statistics") {
          void loadMemberStatistics(route.memberId, true);
        }

        if (route.section === "achievements") {
          void loadAchievementOverview(true);
        }

        if (route.section === "achievement-detail") {
          void loadAchievementDetail(route.achievementId, true);
        }

        return;
      }

      if (memberRefreshEventTypes.has(event.type)) {
        window.dispatchEvent(new CustomEvent("pyundle:players-updated"));
        void loadMembers();
      }

      if (route.section === "member-detail" && memberRefreshEventTypes.has(event.type)) {
        void loadMemberDetail(route.memberId, true);
      }

      if (route.section === "member-achievements") {
        void loadMemberAchievements(route.memberId, true);
      }

      if (route.section === "member-statistics") {
        void loadMemberStatistics(route.memberId, true);
      }

      if (route.section === "achievements") {
        void loadAchievementOverview(true);
      }

      if (route.section === "achievement-detail") {
        void loadAchievementDetail(route.achievementId, true);
      }
    });

    const handlePageHide = () => {
      eventSource.close();
    };

    window.addEventListener("pagehide", handlePageHide);

    return () => {
      window.removeEventListener("pagehide", handlePageHide);
      eventSource.close();
    };
  }, [authStatus, route]);

  useEffect(() => {
    if (authStatus !== "authenticated") {
      return;
    }

    if (route.section !== "member-detail") {
      setSelectedMemberDetail(null);
      return;
    }

    void loadMemberDetail(route.memberId);
  }, [authStatus, route]);

  useEffect(() => {
    if (authStatus !== "authenticated") {
      return;
    }

    if (route.section !== "member-statistics") {
      return;
    }

    const timer = window.setInterval(() => {
      if (!isDocumentVisibleRef.current) {
        return;
      }

      void loadMemberStatistics(route.memberId, true);
    }, 2000);

    return () => {
      window.clearInterval(timer);
    };
  }, [authStatus, route]);

  useEffect(() => {
    if (authStatus !== "authenticated") {
      return;
    }

    if (route.section !== "member-detail") {
      return;
    }

    const timer = window.setInterval(() => {
      void loadMemberDetail(route.memberId, true);
    }, 1000);

    return () => {
      window.clearInterval(timer);
    };
  }, [authStatus, route]);

  useEffect(() => {
    if (authStatus !== "authenticated") {
      return;
    }

    if (route.section !== "members") {
      return;
    }

    const timer = window.setInterval(() => {
      if (!isDocumentVisibleRef.current) {
        return;
      }

      void loadMembers();
    }, 2000);

    return () => {
      window.clearInterval(timer);
    };
  }, [authStatus, route]);

  useEffect(() => {
    if (authStatus !== "authenticated") {
      return;
    }

    if (route.section !== "achievements") {
      return;
    }

    const timer = window.setInterval(() => {
      if (!isDocumentVisibleRef.current) {
        return;
      }

      void loadAchievementOverview(true);
    }, 2000);

    return () => {
      window.clearInterval(timer);
    };
  }, [authStatus, route]);

  useEffect(() => {
    if (authStatus !== "authenticated") {
      return;
    }

    if (route.section === "member-achievements") {
      void loadMemberAchievements(route.memberId);
      setAchievementDetail(null);
      setAchievementOverview(null);
      setMemberStatisticsOverview(null);
      return;
    }

    if (route.section === "member-statistics") {
      void loadMemberStatistics(route.memberId);
      setAchievementDetail(null);
      setAchievementOverview(null);
      setMemberAchievementOverview(null);
      return;
    }

    if (route.section === "achievements") {
      void loadAchievementOverview();
      setAchievementDetail(null);
      setMemberAchievementOverview(null);
      return;
    }

    if (route.section === "achievement-detail") {
      void loadAchievementDetail(route.achievementId);
      return;
    }

    setAchievementOverview(null);
    setAchievementDetail(null);
    setMemberAchievementOverview(null);
    setMemberStatisticsOverview(null);
  }, [authStatus, route]);

  const filteredMembers = useMemo(() => {
    const needle = deferredQuery.trim().toLowerCase();
    const nextMembers = members.filter((member) => {
      const matchesVisibility =
        memberView === "all"
          ? true
          : memberView === "registered"
            ? member.isRegistered
            : !member.isRegistered;
      const matchesSearch =
        needle.length === 0
          ? true
          : [member.playerName, member.xuid ?? "", member.authCode ?? ""]
              .join(" ")
              .toLowerCase()
              .includes(needle);

      return matchesVisibility && matchesSearch;
    });

    return [...nextMembers].sort((left, right) => {
      if (memberView === "all" && left.isRegistered !== right.isRegistered) {
        return left.isRegistered ? -1 : 1;
      }

      if (left.isRegistered && right.isRegistered) {
        return compareRegisteredMembers(left, right);
      }

      if (left.isOnline !== right.isOnline) {
        return left.isOnline ? -1 : 1;
      }

      return koreanCollator.compare(left.playerName, right.playerName);
    });
  }, [deferredQuery, memberView, members]);

  async function handleCreateMember() {
    if (newPlayerName.trim().length === 0) {
      setError("플레이어 이름을 입력해주세요.");
      return;
    }

    setSubmitting(true);

    try {
      const response = await createMember(newPlayerName.trim());

      startTransition(() => {
        setMembers((current) => [response.item, ...current]);
        setSummary(response.summary);
        setMemberView("unregistered");
        setNewPlayerName("");
        setDialogOpen(false);
        setError(null);
        setSubmitting(false);
      });
    } catch (submitError) {
      if (isUnauthorizedError(submitError)) {
        handleUnauthorized();
        return;
      }

      startTransition(() => {
        setError(
          submitError instanceof Error
            ? submitError.message
            : "신규 멤버 생성에 실패했습니다."
        );
        setSubmitting(false);
      });
    }
  }

  async function handleUnregister(memberId: number) {
    try {
      const response = await unregisterMember(memberId);

      startTransition(() => {
        setMembers((current) => current.filter((member) => member.id !== response.deletedId));
        setSummary(response.summary);
        if (route.section === "member-detail" && route.memberId === memberId) {
          navigate({ section: "members" });
        }
        setSelectedMemberDetail((current) =>
          current?.id === memberId ? null : current
        );
        setError(null);
      });
    } catch (actionError) {
      if (isUnauthorizedError(actionError)) {
        handleUnauthorized();
        return;
      }
      setError(actionError instanceof Error ? actionError.message : "등록 해제에 실패했습니다.");
    }
  }

  async function handleDeleteAuthCode(memberId: number) {
    try {
      const response = await deleteMemberAuthCode(memberId);

      startTransition(() => {
        setMembers((current) => current.filter((member) => member.id !== response.deletedId));
        setSummary(response.summary);
        setError(null);
      });
    } catch (actionError) {
      if (isUnauthorizedError(actionError)) {
        handleUnauthorized();
        return;
      }

      setError(
        actionError instanceof Error ? actionError.message : "인증 코드 삭제에 실패했습니다."
      );
    }
  }

  async function handleToggleAdmin() {
    if (!selectedMemberDetail) {
      return;
    }

    setAdminUpdating(true);

    try {
      const response = await updateMemberAdmin(selectedMemberDetail.id, !selectedMemberDetail.isAdmin);

      startTransition(() => {
        setMembers((current) =>
          current.map((member) =>
            member.id === response.item.id ? { ...member, isAdmin: response.item.isAdmin } : member
          )
        );
        setSelectedMemberDetail((current) =>
          current && current.id === response.item.id
            ? { ...current, isAdmin: response.item.isAdmin, updatedAt: response.item.updatedAt }
            : current
        );
        setSummary(response.summary);
        setError(null);
        setAdminUpdating(false);
      });
    } catch (actionError) {
      if (isUnauthorizedError(actionError)) {
        handleUnauthorized();
        return;
      }

      startTransition(() => {
        setError(
          actionError instanceof Error ? actionError.message : "관리자 권한 변경에 실패했습니다."
        );
        setAdminUpdating(false);
      });
    }
  }

  async function handleSendNotice(message: string) {
    try {
      await sendServerNotice(message);
    } catch (noticeError) {
      if (isUnauthorizedError(noticeError)) {
        handleUnauthorized();
        return;
      }

      throw noticeError;
    }
  }

  async function handleChangeDifficulty(difficulty: ServerState["difficulty"]) {
    let nextState: ServerState | null;
    try {
      nextState = await updateServerDifficulty(difficulty);
    } catch (difficultyError) {
      if (isUnauthorizedError(difficultyError)) {
        handleUnauthorized();
        return;
      }

      throw difficultyError;
    }

    if (nextState) {
      setServerState(nextState);
    }
  }

  async function handleChangeBooleanRule(key: string, value: boolean) {
    let nextState: ServerState | null;
    try {
      nextState = await updateServerGamerule(key, value);
    } catch (ruleError) {
      if (isUnauthorizedError(ruleError)) {
        handleUnauthorized();
        return;
      }

      throw ruleError;
    }

    if (nextState) {
      setServerState(nextState);
    }
  }

  async function handleChangeIntegerRule(key: string, value: number) {
    let nextState: ServerState | null;
    try {
      nextState = await updateServerGamerule(key, value);
    } catch (ruleError) {
      if (isUnauthorizedError(ruleError)) {
        handleUnauthorized();
        return;
      }

      throw ruleError;
    }

    if (nextState) {
      setServerState(nextState);
    }
  }

  async function handleCopyAuthCode(value: string) {
    try {
      if (navigator.clipboard?.writeText && window.isSecureContext) {
        await navigator.clipboard.writeText(value);
      } else {
        const textarea = document.createElement("textarea");
        textarea.value = value;
        textarea.setAttribute("readonly", "");
        textarea.style.position = "fixed";
        textarea.style.opacity = "0";
        textarea.style.pointerEvents = "none";
        document.body.appendChild(textarea);
        textarea.focus();
        textarea.select();

        const copied = document.execCommand("copy");
        document.body.removeChild(textarea);

        if (!copied) {
          throw new Error("copy failed");
        }
      }

      pushToast("인증 코드를 복사했습니다.", "success");
    } catch {
      pushToast("인증 코드 복사에 실패했습니다.", "error");
    }
  }

  async function handleResetMemberAchievements(memberId: number) {
    try {
      const response = await resetMemberAchievements(memberId);

      startTransition(() => {
        setMemberAchievementOverview(response);
        setError(null);
      });

      pushToast("업적을 초기화했습니다.", "success");
    } catch (resetError) {
      if (isUnauthorizedError(resetError)) {
        handleUnauthorized();
        return;
      }

      pushToast(
        resetError instanceof Error
          ? resetError.message
          : "업적 초기화에 실패했습니다.",
        "error"
      );
    }
  }

  const primarySection = getPrimarySection(route);

  async function handleLogin() {
    if (rootPassword.trim().length === 0) {
      setAuthError("비밀번호를 입력해주세요.");
      return;
    }

    setAuthSubmitting(true);

    try {
      await loginAdmin(rootPassword);
      setAuthStatus("authenticated");
      setAuthError(null);
      setRootPassword("");
      setLoading(true);
    } catch (loginError) {
      setAuthError(
        loginError instanceof Error
          ? loginError.message
          : "로그인에 실패했습니다."
      );
    } finally {
      setAuthSubmitting(false);
    }
  }

  async function handleLogout() {
    try {
      await logoutAdmin();
    } catch {
    }

    handleUnauthorized();
  }

  const servicesOnline = (systemStatus?.services.backend ?? false) && (systemStatus?.services.minecraft ?? false);
  const frameInsetShadow = servicesOnline
    ? "inset 0 0 0 3px rgba(22, 163, 74, 0.85)"
    : "inset 0 0 0 3px rgba(220, 38, 38, 0.85)";

  return (
    <div className="min-h-screen bg-background text-foreground">
      <Toaster
        position="top-right"
        className="!left-auto !right-4 !w-[min(360px,calc(100vw-2rem))]"
        expand={false}
        closeButton
        richColors
        offset={16}
        mobileOffset={{
          top: 16,
          right: 16,
          left: "auto"
        }}
        style={{
          width: "min(360px, calc(100vw - 2rem))"
        }}
        toastOptions={{
          style: {
            width: "100%"
          } as CSSProperties,
          classNames: {
            toast:
              "rounded-2xl border border-border/80 bg-card/95 px-3 py-2 text-foreground shadow-xl backdrop-blur !w-full !max-w-full",
            title: "text-[0.8rem] font-medium leading-4"
          }
        }}
      />
      {authStatus === "checking" ? (
        <div className="flex min-h-screen items-center justify-center px-4 text-sm text-muted-foreground">
          인증 상태를 확인하는 중입니다.
        </div>
      ) : authStatus === "unauthenticated" ? (
        <AdminLoginView
          error={authError}
          password={rootPassword}
          submitting={authSubmitting}
          onChangePassword={setRootPassword}
          onSubmit={() => void handleLogin()}
        />
      ) : (
        <>
      <div
        className="mx-auto flex min-h-screen max-w-6xl flex-col px-4 py-4 pb-28 sm:px-6 sm:py-6 sm:pb-32"
        style={{ boxShadow: frameInsetShadow }}
      >
        {route.section === "member-detail" ? (
          <MemberDetailView
            detail={selectedMemberDetail}
            loading={detailLoading}
            onBack={() => navigate({ section: "members" })}
            onOpenAchievements={() => navigate({ section: "member-achievements", memberId: route.memberId })}
            onOpenStatistics={() => navigate({ section: "member-statistics", memberId: route.memberId })}
            onToggleAdmin={() => void handleToggleAdmin()}
            updatingAdmin={adminUpdating}
          />
        ) : route.section === "member-achievements" ? (
          <MemberAchievementView
            data={memberAchievementOverview}
            loading={achievementLoading}
            onBack={() => navigate({ section: "member-detail", memberId: route.memberId })}
            onOpenDetail={(achievementId) => navigate({ section: "achievement-detail", memberId: route.memberId, achievementId })}
            onReset={() => void handleResetMemberAchievements(route.memberId)}
          />
        ) : route.section === "member-statistics" ? (
          <MemberStatisticsView
            data={memberStatisticsOverview}
            loading={achievementLoading}
            onBack={() => navigate({ section: "member-detail", memberId: route.memberId })}
          />
        ) : route.section === "achievements" ? (
          <AchievementOverviewView
            data={achievementOverview}
            loading={achievementLoading}
            onBack={() => navigate({ section: "general" })}
            onOpenDetail={(achievementId) => navigate({ section: "achievement-detail", achievementId })}
          />
        ) : route.section === "achievement-detail" ? (
          <AchievementDetailView
            data={achievementDetail}
            loading={achievementLoading}
            onBack={() => navigate(
              route.memberId
                ? { section: "member-achievements", memberId: route.memberId }
                : { section: "achievements" }
            )}
            onOpenMemberDetail={(memberId) => navigate({ section: "member-detail", memberId })}
          />
        ) : (
          <>
            <AdminHeader
              title="관리자 페이지"
              action={
                <Button
                  className="rounded-full px-4"
                  size="sm"
                  variant="outline"
                  onClick={() => void handleLogout()}
                >
                  로그아웃
                </Button>
              }
            />

            <Tabs value={primarySection} className="flex min-h-0 flex-1 flex-col">
              <PrimaryTabs
                value={primarySection}
                onChange={(value) => {
                  if (value === "server") {
                    navigate({ section: "server" });
                    return;
                  }

                  if (value === "management") {
                    navigate({ section: "management" });
                    return;
                  }

                  if (value === "general") {
                    navigate({ section: "general" });
                    return;
                  }

                  navigate({ section: "members" });
                }}
              />

              <div className="mt-4 flex min-h-0 flex-1 flex-col">
                {route.section === "management" ? (
                  <ManagementView
                    serverState={serverState}
                    members={members}
                    logRefreshToken={serverLogRefreshToken}
                    onExecuteCommand={async (command) => {
                      try {
                        await executeServerCommand(command);
                      } catch (executeError) {
                        pushToast(
                          executeError instanceof Error
                            ? executeError.message
                            : "명령 실행 요청을 전송하지 못했습니다.",
                          "error"
                        );
                      }
                    }}
                  />
                ) : null}

                {route.section === "server" ? (
                  <ServerWorldView
                    serverState={serverState}
                    onChangeDifficulty={handleChangeDifficulty}
                    onChangeBooleanRule={handleChangeBooleanRule}
                    onChangeIntegerRule={handleChangeIntegerRule}
                  />
                ) : null}

                {route.section === "general" ? (
                  <GeneralView
                    onOpenAchievements={() => navigate({ section: "achievements" })}
                    onSendNotice={handleSendNotice}
                  />
                ) : null}

                {route.section === "members" ? (
                  <MemberDashboardView
                    confirmDeleteMember={confirmDeleteMember}
                    dialogOpen={dialogOpen}
                    error={error}
                    filteredMembers={filteredMembers}
                    loading={loading}
                    memberView={memberView}
                    newPlayerName={newPlayerName}
                    query={query}
                    submitting={submitting}
                    summary={summary}
                    onChangeDialogOpen={setDialogOpen}
                    onChangeMemberView={setMemberView}
                    onChangeNewPlayerName={setNewPlayerName}
                    onChangeQuery={setQuery}
                    onCloseDeleteConfirm={() => setConfirmDeleteMember(null)}
                    onConfirmDelete={() => {
                      if (!confirmDeleteMember) {
                        return;
                      }

                      void handleUnregister(confirmDeleteMember.id);
                      setConfirmDeleteMember(null);
                    }}
                    onCreateMember={() => void handleCreateMember()}
                    onDeleteUnregistered={(memberId) => void handleDeleteAuthCode(memberId)}
                    onCopyAuthCode={(value) => void handleCopyAuthCode(value)}
                    onOpenDeleteConfirm={setConfirmDeleteMember}
                    onOpenMemberDetail={(memberId) => navigate({ section: "member-detail", memberId })}
                  />
                ) : null}
              </div>
            </Tabs>
          </>
        )}
      </div>
      <FloatingHomeButton
        onlineRegisteredMembers={summary?.onlineMembers ?? 0}
        onClick={() => navigate({ section: "members" })}
      />
      <SystemStatusBar status={systemStatus} />
        </>
      )}
    </div>
  );
}
