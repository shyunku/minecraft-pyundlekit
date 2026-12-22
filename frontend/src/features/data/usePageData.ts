import { useCallback, useEffect, useRef, useState } from "react";
import {
  ApiError,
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
  fetchServerState
} from "../../api";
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
} from "../../types";
import type { AppRoute } from "../navigation/routes";
import type { RequestErrors } from "./useRequestErrors";

/** "poll" is the timer; "full" also reloads the dashboard data that the header shows on every tab. */
export type Refresh = (mode?: "full" | "poll") => Promise<void>;

async function checkSession() {
  const session = await fetchAuthSession();
  if (!session.authenticated) {
    throw new ApiError("로그인이 필요합니다.", 401);
  }
}

// Holds what the pages show. Data stays when leaving a tab, so coming back does not start empty.
export function usePageData(route: AppRoute, enabled: boolean, errors: RequestErrors) {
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
  const routeRef = useRef(route);
  routeRef.current = route;
  const dashboardFailed = useRef(false);

  const loadDashboard = useCallback(async () => {
    try {
      setDashboard(await fetchDashboard());
      dashboardFailed.current = false;
    } catch (error) {
      dashboardFailed.current = true;
      throw error;
    }
  }, []);

  const loadPage = useCallback((current: AppRoute): Array<Promise<unknown>> => {
    const loadRoster = () => fetchRoster().then((data) => setRoster(data.items));
    switch (current.section) {
      case "members":
        return [loadRoster()];
      case "member-detail":
        return [loadRoster(), fetchRosterMember(current.uuid).then(setMember)];
      case "member-achievements":
        return [loadRoster(), fetchMemberAchievements(current.uuid).then(setMemberAchievements)];
      case "member-statistics":
        return [loadRoster(), fetchMemberStatistics(current.uuid).then(setMemberStatistics)];
      case "achievements":
        return [
          fetchRanking().then((data) => setRanking(data.items)),
          fetchAchievementOverview().then(setAchievements)
        ];
      case "achievement-detail":
        return [fetchAchievementDetail(current.achievementId).then(setAchievementDetail)];
      case "manage":
        return [fetchServerState().then(setServerState), loadRoster()];
      case "backup":
        return [fetchBackups().then(setBackups)];
      default:
        return [];
    }
  }, []);

  const refresh = useCallback<Refresh>(async (mode = "full") => {
    const current = routeRef.current;
    const tasks: Array<Promise<unknown>> = [];
    // The dashboard request makes the backend read the server status and the backup list, so the
    // timer sends it only on the dashboard tab, or to fill the header after a failed attempt.
    if (mode === "full" || current.section === "dashboard" || dashboardFailed.current) {
      tasks.push(loadDashboard());
    }
    tasks.push(...loadPage(current));
    if (tasks.length === 0) {
      // Trades and map have nothing to poll here; still notice an expired login or a dead backend.
      tasks.push(checkSession());
    }
    const results = await Promise.allSettled(tasks);
    const failure = results.find((result) => result.status === "rejected");
    if (failure && failure.status === "rejected") {
      errors.reportRefresh(failure.reason);
    } else {
      errors.clearRefresh();
    }
  }, [errors, loadDashboard, loadPage]);

  useEffect(() => {
    if (!enabled) {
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
  }, [enabled, route, refresh]);

  return {
    data: {
      dashboard,
      roster,
      member,
      memberAchievements,
      memberStatistics,
      ranking,
      achievements,
      achievementDetail,
      serverState,
      backups
    },
    refresh
  };
}

export type PageData = ReturnType<typeof usePageData>["data"];
