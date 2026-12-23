import { useCallback } from "react";
import { addWhitelistMember, removeWhitelistMember, updateDisplayName, updateOperator } from "../../api";
import { useAsk } from "../../components/ui/confirm";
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

  const ask = useAsk();
  const openMember = data.roster?.find((entry) => entry.uuid === openUuid) ?? null;

  function removeMember(entry: RosterMember) {
    const label = memberLabel(entry);
    ask({
      title: "화이트리스트에서 삭제할까요?",
      about: { member: { uuid: entry.uuid, label } },
      name: label,
      detail: entry.name,
      text: `${
        entry.online ? "지금 접속 중이라 바로 내보내고, 다시 들어올 수 없게 됩니다." : "서버에 들어올 수 없게 됩니다."
      } 업적과 기록은 남고, 다시 추가하면 이어집니다.`,
      yes: "삭제",
      danger: true,
      onYes: () => actions.run(() => removeWhitelistMember(entry.name), `${label}님을 화이트리스트에서 뺐습니다.`)
    });
  }

  function changeOperator(entry: RosterMember, operator: boolean) {
    const label = memberLabel(entry);
    ask({
      title: operator ? "관리자 권한을 줄까요?" : "관리자 권한을 끌까요?",
      about: { member: { uuid: entry.uuid, label } },
      name: label,
      detail: entry.name,
      text: operator ? "게임 안에서 모든 관리자 명령을 쓸 수 있게 됩니다." : "게임 안에서 관리자 명령을 쓸 수 없게 됩니다.",
      yes: operator ? "켜기" : "끄기",
      onYes: () => actions.run(() => updateOperator(entry.uuid, operator), `관리자 권한을 ${operator ? "켰습니다" : "껐습니다"}.`)
    });
  }

  return (
    <>
      <MembersView
        members={data.roster}
        onOpen={(uuid) => navigate({ section: "member-detail", uuid })}
        onAdd={(name, displayName) =>
          actions.run(() => addWhitelistMember(name, displayName), `${displayName}(${name})님을 추가했습니다.`)
        }
        onRemove={removeMember}
      />
      {openUuid ? (
        <MemberModal
          member={openMember}
          tab={tab}
          onTab={(next) => navigate(tabRoute(next, openUuid))}
          onClose={close}
        >
          {tab === "info" ? (
            <MemberProfileView
              member={data.member && data.member.uuid === openUuid ? data.member : null}
              onRename={(displayName) => actions.run(() => updateDisplayName(openUuid, displayName), "표시 이름을 바꿨습니다.")}
              onToggleOperator={(operator) => openMember && changeOperator(openMember, operator)}
              onRemove={() => openMember && removeMember(openMember)}
              onOpenAchievements={() => navigate(tabRoute("achievements", openUuid))}
            />
          ) : tab === "statistics" ? (
            <MemberStatisticsView data={data.memberStatistics} />
          ) : (
            <MemberAchievementView
              data={data.memberAchievements}
              onOpenDetail={(achievementId) => navigate({ section: "achievement-detail", achievementId })}
            />
          )}
        </MemberModal>
      ) : null}
    </>
  );
}
