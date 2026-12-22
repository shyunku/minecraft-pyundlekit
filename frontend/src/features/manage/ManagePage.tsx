import { useMemo } from "react";
import { toast } from "sonner";
import { executeServerCommand, sendServerNotice, updateServerDifficulty, updateServerGamerule } from "../../api";
import type { RosterMember, ServerState } from "../../types";
import type { PageActions } from "../data/usePageActions";
import { memberLabel } from "../members/formatters";
import { ManageView } from "./ManageView";

export function ManagePage({
  serverState,
  roster,
  logRefreshToken,
  onLogsChanged,
  actions
}: {
  serverState: ServerState | null;
  roster: RosterMember[] | null;
  logRefreshToken: number;
  onLogsChanged: () => void;
  actions: PageActions;
}) {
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

  async function executeCommand(command: string) {
    try {
      const result = await executeServerCommand(command);
      if (result.output !== undefined) {
        toast.success(result.output.trim() || `/${command} 실행됨`);
        onLogsChanged();
      }
    } catch (error) {
      actions.reportError(error);
    }
  }

  return (
    <ManageView
      serverState={serverState}
      commandTargets={commandTargets}
      logRefreshToken={logRefreshToken}
      onSendNotice={async (message) => {
        await actions.run(() => sendServerNotice(message), "공지를 보냈습니다.");
      }}
      onExecuteCommand={executeCommand}
      onChangeDifficulty={async (difficulty) => {
        await actions.run(() => updateServerDifficulty(difficulty), "난이도를 바꿨습니다.");
      }}
      onChangeBooleanRule={async (key, value) => {
        await actions.run(() => updateServerGamerule(key, value), `${key}: ${value ? "켬" : "끔"}`);
      }}
      onChangeIntegerRule={async (key, value) => {
        await actions.run(() => updateServerGamerule(key, value), `${key}: ${value}`);
      }}
    />
  );
}
