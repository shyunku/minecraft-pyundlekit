import { Send } from "lucide-react";
import { useCallback, useMemo, useState } from "react";
import { toast } from "sonner";
import { executeServerCommand, sendServerNotice, updateServerDifficulty, updateServerGamerule } from "../../api";
import { Button } from "../../components/ui/button";
import { Card, CardTitle } from "../../components/ui/card";
import { Input } from "../../components/ui/input";
import { PageTitle } from "../../components/ui/parts";
import type { RosterMember, ServerState } from "../../types";
import type { useLiveEvents } from "../data/useLiveEvents";
import type { PageActions } from "../data/usePageActions";
import { memberLabel } from "../members/formatters";
import { Console } from "./Console";
import { DifficultyCard, GameRulesCard } from "./WorldSettings";

export function ManagePage({
  serverState,
  roster,
  live,
  actions
}: {
  serverState: ServerState | null;
  roster: RosterMember[] | null;
  live: ReturnType<typeof useLiveEvents>;
  actions: PageActions;
}) {
  const { refreshLogs } = live;
  const { reportError } = actions;
  const targets = useMemo(
    () =>
      (roster ?? [])
        .filter((entry) => entry.whitelisted)
        .map((entry) => ({ label: memberLabel(entry), insertValue: entry.name, detail: entry.displayName ? `마크 닉네임: ${entry.name}` : "멤버" }))
        .sort((left, right) => left.label.localeCompare(right.label, "ko")),
    [roster]
  );

  const runCommand = useCallback(
    async (command: string) => {
      try {
        const result = await executeServerCommand(command);
        if (result.output !== undefined) {
          toast.success(result.output.trim() || `/${command} 실행했습니다.`);
          refreshLogs();
        }
        return true;
      } catch (error) {
        reportError(error);
        return false;
      }
    },
    [refreshLogs, reportError]
  );

  return (
    <div className="flex flex-col lg:h-full">
      <PageTitle>관리</PageTitle>
      <div className="grid min-h-0 gap-3 lg:flex-1 lg:grid-cols-[minmax(0,1.4fr)_minmax(0,1fr)] lg:grid-rows-[minmax(0,1fr)]">
        <Console
          serverState={serverState}
          targets={targets}
          refreshToken={live.logRefreshToken}
          connected={live.connected}
          onRun={runCommand}
          onError={reportError}
        />
        <div className="min-w-0 space-y-3 lg:overflow-y-auto lg:pr-1">
          <NoticeCard onSend={(message) => actions.run(() => sendServerNotice(message), "공지를 보냈습니다.")} />
          <DifficultyCard
            value={serverState?.difficulty ?? null}
            onChange={(difficulty, label) => actions.run(() => updateServerDifficulty(difficulty), `난이도: ${label}`)}
          />
          <GameRulesCard
            state={serverState}
            onChange={(key, value, message) => actions.run(() => updateServerGamerule(key, value), message)}
          />
        </div>
      </div>
    </div>
  );
}

function NoticeCard({ onSend }: { onSend: (message: string) => Promise<boolean> }) {
  const [text, setText] = useState("");
  const [sending, setSending] = useState(false);

  async function send() {
    const message = text.trim();
    if (!message || sending) {
      return;
    }
    setSending(true);
    try {
      if (await onSend(message)) {
        setText("");
      }
    } finally {
      setSending(false);
    }
  }

  return (
    <Card className="p-4">
      <CardTitle>공지 보내기</CardTitle>
      <form
        className="mt-2 flex gap-2"
        onSubmit={(event) => {
          event.preventDefault();
          void send();
        }}
      >
        <Input value={text} onChange={(event) => setText(event.target.value)} placeholder="모두에게 보낼 공지" aria-label="공지" autoComplete="off" />
        <Button type="submit" disabled={!text.trim() || sending}>
          <Send className="h-4 w-4" />
          보내기
        </Button>
      </form>
    </Card>
  );
}
