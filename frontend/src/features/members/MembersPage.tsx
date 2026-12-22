import { useCallback } from "react";
import { addWhitelistMember, removeWhitelistMember, updateDisplayName, updateOperator } from "../../api";
import type { RosterMember } from "../../types";
import { MemberAchievementView } from "../achievements/MemberAchievementView";
import type { PageActions } from "../data/usePageActions";
import type { PageData } from "../data/usePageData";
import type { AppRoute } from "../navigation/routes";
import { memberLabel } from "./formatters";
import { MemberModal, type MemberTab } from "./MemberModal";
import { MemberProfileView } from "./MemberProfileView";
import { MemberStatisticsView } from "./MemberStatisticsView";
import { MembersView } from "./MembersView";

type MembersRoute = Extract<
  AppRoute,
  { section: "members" | "member-detail" | "member-statistics" | "member-achievements" }
>;

function tabOf(route: MembersRoute): MemberTab {
  switch (route.section) {
    case "member-statistics":
      return "statistics";
    case "member-achievements":
      return "achievements";
    default:
      return "info";
  }
}

function tabRoute(tab: MemberTab, uuid: string): AppRoute {
  switch (tab) {
    case "statistics":
      return { section: "member-statistics", uuid };
    case "achievements":
      return { section: "member-achievements", uuid };
    default:
      return { section: "member-detail", uuid };
  }
}

// The member list, with the details of one member in a popup when the address names one.
export function MembersPage({
  route,
  data,
  actions,
  navigate
}: {
  route: MembersRoute;
  data: PageData;
  actions: PageActions;
  navigate: (route: AppRoute) => void;
}) {
  const openUuid = route.section === "members" ? null : route.uuid;
  const tab = tabOf(route);
  const close = useCallback(() => navigate({ section: "members" }), [navigate]);

  function removeMember(entry: RosterMember) {
    if (window.confirm(`${memberLabel(entry)}(${entry.name})을(를) 화이트리스트에서 뺄까요?`)) {
      void actions.run(() => removeWhitelistMember(entry.name), "화이트리스트에서 뺐습니다.");
    }
  }

  return (
    <>
      <MembersView
        members={data.roster}
        onOpen={(uuid) => navigate({ section: "member-detail", uuid })}
        onAdd={(name, displayName) =>
          actions.run(() => addWhitelistMember(name, displayName), `${displayName}(${name})을(를) 추가했습니다.`)
        }
        onRemove={removeMember}
      />
      {openUuid ? (
        <MemberModal
          member={data.roster?.find((entry) => entry.uuid === openUuid) ?? null}
          tab={tab}
          onTab={(next) => navigate(tabRoute(next, openUuid))}
          onClose={close}
        >
          {tab === "info" ? (
            <MemberProfileView
              member={data.member && data.member.uuid === openUuid ? data.member : null}
              onRename={async (displayName) => {
                await actions.run(() => updateDisplayName(openUuid, displayName), "표시 이름을 바꿨습니다.");
              }}
              onToggleOperator={async (operator) => {
                await actions.run(
                  () => updateOperator(openUuid, operator),
                  operator ? "관리자를 켰습니다." : "관리자를 껐습니다."
                );
              }}
              onOpenAchievements={() => navigate(tabRoute("achievements", openUuid))}
              onOpenStatistics={() => navigate(tabRoute("statistics", openUuid))}
            />
          ) : tab === "statistics" ? (
            <MemberStatisticsView data={data.memberStatistics} loading={data.memberStatistics === null} />
          ) : (
            <MemberAchievementView
              data={data.memberAchievements}
              loading={data.memberAchievements === null}
              onOpenDetail={(achievementId) => navigate({ section: "achievement-detail", achievementId })}
            />
          )}
        </MemberModal>
      ) : null}
    </>
  );
}
