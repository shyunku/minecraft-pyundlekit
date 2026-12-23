import { AchievementsPage } from "../achievements/AchievementsPage";
import { BackupView } from "../backup/BackupView";
import { useBackupActions } from "../backup/useBackupActions";
import { DashboardView } from "../dashboard/DashboardView";
import type { useLiveEvents } from "../data/useLiveEvents";
import type { PageActions } from "../data/usePageActions";
import type { PageData, Refresh } from "../data/usePageData";
import { EventsPage } from "../events/EventsPage";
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
  live,
  refresh,
  navigate
}: {
  route: AppRoute;
  data: PageData;
  actions: PageActions;
  live: ReturnType<typeof useLiveEvents>;
  refresh: Refresh;
  navigate: (route: AppRoute) => void;
}) {
  // Kept here so that "starting" survives a visit to another tab.
  const backup = useBackupActions(actions);
  const openMember = (uuid: string) => navigate({ section: "member-detail", uuid });

  switch (route.section) {
    case "dashboard":
      return <DashboardView data={data.dashboard} onOpenMember={openMember} />;
    case "members":
    case "member-detail":
    case "member-achievements":
    case "member-statistics":
      return <MembersPage route={route} data={data} actions={actions} navigate={navigate} />;
    case "achievements":
    case "achievement-detail":
      return (
        <AchievementsPage
          ranking={data.ranking}
          overview={data.achievements}
          openId={route.section === "achievement-detail" ? route.achievementId : null}
          detail={data.achievementDetail}
          onOpen={(achievementId) => navigate({ section: "achievement-detail", achievementId })}
          onClose={() => navigate({ section: "achievements" })}
          onOpenMember={(uuid) => navigate({ section: "member-achievements", uuid })}
        />
      );
    case "manage":
      return <ManagePage serverState={data.serverState} roster={data.roster} live={live} actions={actions} />;
    case "backup":
      return (
        <BackupView
          data={data.backups}
          disk={data.dashboard?.status.disk ?? null}
          starting={backup.starting}
          onStart={backup.start}
          onDelete={backup.remove}
        />
      );
    case "trades":
      return <TradesView items={data.trades} onRefresh={() => refresh("full")} />;
    case "map":
      return <MapView />;
    case "events":
      return <EventsPage data={data.events} actions={actions} />;
  }
}
