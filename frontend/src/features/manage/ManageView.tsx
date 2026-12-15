import { Send } from "lucide-react";
import { useState } from "react";
import { Button } from "../../components/ui/button";
import { Card, CardContent, CardHeader, CardTitle } from "../../components/ui/card";
import { Input } from "../../components/ui/input";
import type { ServerState } from "../../types";
import { PageTitle } from "../layout/AppShell";
import { ManagementView, type CommandTarget } from "../management/ManagementView";
import { ServerWorldView } from "../server/ServerWorldView";

export function ManageView({
  serverState,
  commandTargets,
  logRefreshToken,
  onSendNotice,
  onExecuteCommand,
  onChangeDifficulty,
  onChangeBooleanRule,
  onChangeIntegerRule
}: {
  serverState: ServerState | null;
  commandTargets: CommandTarget[];
  logRefreshToken: number;
  onSendNotice: (message: string) => Promise<void>;
  onExecuteCommand: (command: string) => Promise<void>;
  onChangeDifficulty: (difficulty: ServerState["difficulty"]) => Promise<void>;
  onChangeBooleanRule: (key: string, value: boolean) => Promise<void>;
  onChangeIntegerRule: (key: string, value: number) => Promise<void>;
}) {
  const [notice, setNotice] = useState("");
  const [sending, setSending] = useState(false);

  async function send() {
    const message = notice.trim();
    if (!message || sending) {
      return;
    }
    setSending(true);
    try {
      await onSendNotice(message);
      setNotice("");
    } finally {
      setSending(false);
    }
  }

  return (
    <div>
      <PageTitle>관리</PageTitle>
      <div className="grid gap-3 xl:grid-cols-[minmax(0,1.2fr)_minmax(0,1fr)]">
        <div className="min-w-0">
          <ManagementView
            serverState={serverState}
            commandTargets={commandTargets}
            logRefreshToken={logRefreshToken}
            onExecuteCommand={onExecuteCommand}
          />
        </div>
        <div className="min-w-0 space-y-3">
          <Card>
            <CardHeader>
              <CardTitle>공지 보내기</CardTitle>
            </CardHeader>
            <CardContent className="flex gap-2">
              <Input
                value={notice}
                onChange={(event) => setNotice(event.target.value)}
                placeholder="모두에게 보낼 공지"
                onKeyDown={(event) => event.key === "Enter" && void send()}
              />
              <Button type="button" disabled={!notice.trim() || sending} onClick={() => void send()}>
                <Send className="mr-1.5 h-4 w-4" />
                보내기
              </Button>
            </CardContent>
          </Card>
          <ServerWorldView
            serverState={serverState}
            onChangeDifficulty={onChangeDifficulty}
            onChangeBooleanRule={onChangeBooleanRule}
            onChangeIntegerRule={onChangeIntegerRule}
          />
        </div>
      </div>
    </div>
  );
}
