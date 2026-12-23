import { useEffect, useMemo, useState, type KeyboardEvent } from "react";
import { Button } from "../../components/ui/button";
import { Card, CardTitle } from "../../components/ui/card";
import { Input } from "../../components/ui/input";
import { Segment } from "../../components/ui/parts";
import { cn } from "../../lib/utils";
import type { ServerState } from "../../types";
import { getCommandAssistState } from "../server/config";
import { LogBox } from "../server/LogBox";
import type { LogFilter } from "../server/logLines";
import { useServerLogs } from "../server/useServerLogs";

const FILTER: Record<LogFilter, string> = { all: "전체", chat: "채팅", join: "접속", warn: "경고" };

export type CommandTarget = { label: string; insertValue: string; detail: string };

/** The server log with the command line under it. */
export function Console({
  serverState,
  targets,
  refreshToken,
  connected,
  onRun,
  onError
}: {
  serverState: ServerState | null;
  targets: CommandTarget[];
  refreshToken: number;
  connected: boolean;
  onRun: (command: string) => Promise<boolean>;
  onError: (error: unknown) => void;
}) {
  const [filter, setFilter] = useState<LogFilter>("all");
  const { lines, loading, loadOlder } = useServerLogs(refreshToken, onError);
  return (
    <Card className="flex h-[560px] min-h-0 min-w-0 flex-col p-4 lg:h-auto">
      <CardTitle
        right={
          <>
            <Segment label="로그 골라 보기" options={FILTER} value={filter} onChange={setFilter} />
            <span className="inline-flex items-center gap-1.5 whitespace-nowrap text-xs text-muted-foreground">
              <span className={cn("h-1.5 w-1.5 rounded-full", connected ? "bg-green-500" : "bg-red-500")} />
              {connected ? "실시간" : "끊김"}
            </span>
          </>
        }
      >
        콘솔
      </CardTitle>
      <LogBox
        lines={lines}
        filter={filter}
        empty={loading ? "불러오는 중…" : filter === "all" ? "표시할 로그가 없습니다." : "여기에 해당하는 로그가 없습니다."}
        onTop={loadOlder}
        className="my-2 flex-1"
      />
      <CommandLine serverState={serverState} targets={targets} onRun={onRun} />
    </Card>
  );
}

function CommandLine({
  serverState,
  targets,
  onRun
}: {
  serverState: ServerState | null;
  targets: CommandTarget[];
  onRun: (command: string) => Promise<boolean>;
}) {
  const [text, setText] = useState("");
  const [focused, setFocused] = useState(false);
  const [selected, setSelected] = useState(0);
  const [running, setRunning] = useState(false);
  const { suggestions, hint } = useMemo(() => getCommandAssistState(text, serverState, targets), [text, serverState, targets]);

  useEffect(() => setSelected(0), [text, suggestions.length]);

  function apply(value: string) {
    // Replaces the word being typed, or adds one after a space.
    setText(`${text.replace(/\S*$/, "")}${value} `);
  }

  async function run() {
    const command = text.trim();
    if (!command || running) {
      return;
    }
    setRunning(true);
    try {
      if (await onRun(command)) {
        // Keep what was typed while the command ran.
        setText((current) => (current.trim() === command ? "" : current));
      }
    } finally {
      setRunning(false);
    }
  }

  function onKeyDown(event: KeyboardEvent<HTMLInputElement>) {
    if (event.nativeEvent.isComposing) {
      return;
    }
    const count = suggestions.length;
    if (event.key === "Enter") {
      event.preventDefault();
      void run();
    } else if (count > 0 && (event.key === "ArrowDown" || event.key === "ArrowUp")) {
      event.preventDefault();
      setSelected((current) => (current + (event.key === "ArrowDown" ? 1 : count - 1)) % count);
    } else if (count > 0 && event.key === "Tab" && !event.shiftKey && text.length > 0) {
      event.preventDefault();
      apply((suggestions[selected] ?? suggestions[0]).insertValue);
    }
  }

  return (
    <div className="relative">
      {focused && suggestions.length > 0 ? (
        <div
          role="listbox"
          aria-label="명령 후보"
          className="absolute bottom-full left-0 right-0 z-20 mb-2 max-h-56 overflow-y-auto rounded-lg border border-border bg-card p-1 shadow-xl"
        >
          {suggestions.map((suggestion, index) => (
            <div
              key={`${suggestion.value}-${suggestion.detail}`}
              role="option"
              aria-selected={index === selected}
              ref={index === selected ? (element) => element?.scrollIntoView({ block: "nearest" }) : undefined}
              onMouseDown={(event) => {
                event.preventDefault();
                apply(suggestion.insertValue);
              }}
              className={cn("flex cursor-pointer items-center gap-3 rounded-md px-3 py-1.5 text-sm hover:bg-accent", index === selected && "bg-accent")}
            >
              <b className="shrink-0">{suggestion.value}</b>
              <span className="ml-auto truncate text-xs text-muted-foreground">{suggestion.detail}</span>
            </div>
          ))}
        </div>
      ) : null}
      <div className="flex gap-2">
        <div className="relative min-w-0 flex-1">
          <span className="absolute left-3 top-2.5 font-mono text-sm font-bold text-muted-foreground">/</span>
          <Input
            value={text}
            onChange={(event) => setText(event.target.value.replace(/^\/+/, ""))}
            onFocus={() => setFocused(true)}
            onBlur={() => setFocused(false)}
            onKeyDown={onKeyDown}
            placeholder="명령 (예: time set day)"
            aria-label="명령"
            autoComplete="off"
            autoCapitalize="none"
            spellCheck={false}
            className="pl-7 font-mono"
          />
        </div>
        <Button disabled={!text.trim() || running} onClick={() => void run()}>
          실행
        </Button>
      </div>
      <p className="mt-1.5 truncate text-xs text-muted-foreground">{text.trim() ? hint.format : "Tab으로 후보를 채우고 Enter로 실행합니다."}</p>
    </div>
  );
}
