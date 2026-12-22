import { AchievementDetailView } from "../achievements/AchievementDetailView";
import { AchievementsPage } from "../achievements/AchievementsPage";
import { BackupView } from "../backup/BackupView";
import { useBackupActions } from "../backup/useBackupActions";
import { DashboardView } from "../dashboard/DashboardView";
import type { PageActions } from "../data/usePageActions";
import type { PageData } from "../data/usePageData";
import { ManagePage } from "../manage/ManagePage";
import { MapView } from "../map/MapView";
import { MembersPage } from "../members/MembersPage";
import { TradesView } from "../trades/TradesView";
import type { AppRoute } from "./routes";

// Picks the page for the current address.
export function ActivePage({
  route,
  data,
  actions,
  logRefreshToken,
  onLogsChanged,
  navigate
}: {
  route: AppRoute;
  data: PageData;
  actions: PageActions;
  logRefreshToken: number;
  onLogsChanged: () => void;
  navigate: (route: AppRoute) => void;
}) {
  // Kept here so that "starting" survives a visit to another tab.
  const backup = useBackupActions(actions);
  const openMember = (uuid: string) => navigate({ section: "member-detail", uuid });

  switch (route.section) {
    case "dashboard":
      return (
        <DashboardView data={data.dashboard} onOpenMember={openMember} onOpenLogs={() => navigate({ section: "manage" })} />
      );
    case "members":
    case "member-detail":
    case "member-achievements":
    case "member-statistics":
      return <MembersPage route={route} data={data} actions={actions} navigate={navigate} />;
    case "achievements":
      return <AchievementsPage ranking={data.ranking} overview={data.achievements} onOpenMember={openMember} />;
    case "achievement-detail":
      return (
        <AchievementDetailView
          data={data.achievementDetail}
          loading={data.achievementDetail === null}
          onBack={() => window.history.back()}
          onOpenMemberDetail={openMember}
        />
      );
    case "manage":
      return (
        <ManagePage
          serverState={data.serverState}
          roster={data.roster}
          logRefreshToken={logRefreshToken}
          onLogsChanged={onLogsChanged}
          actions={actions}
        />
      );
    case "backup":
      return (
        <BackupView data={data.backups} starting={backup.starting} onStart={backup.start} onDelete={backup.remove} />
      );
    case "trades":
      return <TradesView />;
    case "map":
      return <MapView />;
  }
}
