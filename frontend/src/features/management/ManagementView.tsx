import { TerminalSquare, Wrench } from "lucide-react";
import { useEffect, useMemo, useRef, useState } from "react";
import { fetchServerLogs } from "../../api";
import { Button } from "../../components/ui/button";
import { Card, CardContent, CardHeader, CardTitle } from "../../components/ui/card";
import { Input } from "../../components/ui/input";
import {
  getCommandAssistState
} from "../server/config";
import type { MemberRecord, ServerLogLine, ServerState } from "../../types";

export function ManagementView({
  serverState,
  members,
  logRefreshToken,
  onExecuteCommand
}: {
  serverState: ServerState | null;
  members: MemberRecord[];
  logRefreshToken: number;
  onExecuteCommand: (command: string) => Promise<void>;
}) {
  const [commandInput, setCommandInput] = useState("");
  const [commandSubmitting, setCommandSubmitting] = useState(false);
  const [commandFocused, setCommandFocused] = useState(false);
  const [selectedSuggestionIndex, setSelectedSuggestionIndex] = useState(0);
  const [logs, setLogs] = useState<ServerLogLine[]>([]);
  const [nextBefore, setNextBefore] = useState<number | null>(null);
  const [logsLoading, setLogsLoading] = useState(true);
  const [loadingOlder, setLoadingOlder] = useState(false);
  const logContainerRef = useRef<HTMLDivElement | null>(null);

  const registeredMemberNames = useMemo(
    () =>
      members
        .filter((member) => member.isRegistered)
        .map((member) => ({
          label: member.playerName,
          insertValue: member.commandTarget,
          detail:
            member.commandTarget !== member.playerName
              ? `실제 닉네임: ${member.commandTarget}`
              : "등록된 플레이어"
        }))
        .sort((left, right) => left.label.localeCompare(right.label, "ko")),
    [members]
  );

  const commandAssist = useMemo(
    () => getCommandAssistState(commandInput, serverState, registeredMemberNames),
    [commandInput, registeredMemberNames, serverState]
  );

  useEffect(() => {
    setSelectedSuggestionIndex(0);
  }, [commandInput, commandAssist.suggestions.length]);

  useEffect(() => {
    let cancelled = false;

    async function loadInitialLogs() {
      setLogsLoading(true);
      try {
        const page = await fetchServerLogs({ limit: 80 });
        if (cancelled) {
          return;
        }

        setLogs(page.items);
        setNextBefore(page.nextBefore);

        requestAnimationFrame(() => {
          const element = logContainerRef.current;
          if (element) {
            element.scrollTop = element.scrollHeight;
          }
        });
      } finally {
        if (!cancelled) {
          setLogsLoading(false);
        }
      }
    }

    void loadInitialLogs();

    return () => {
      cancelled = true;
    };
  }, []);

  useEffect(() => {
    if (logRefreshToken === 0) {
      return;
    }

    let cancelled = false;
    const element = logContainerRef.current;
    const shouldStickToBottom = element
      ? element.scrollHeight - element.scrollTop - element.clientHeight < 24
      : true;

    async function refreshLatestLogs() {
      const page = await fetchServerLogs({ limit: 80 });
      if (cancelled) {
        return;
      }

      setLogs((current) => {
        const merged = new Map<number, ServerLogLine>();
        current.forEach((line) => merged.set(line.index, line));
        page.items.forEach((line) => merged.set(line.index, line));
        return Array.from(merged.values()).sort((left, right) => left.index - right.index);
      });
      setNextBefore((current) => current ?? page.nextBefore);

      if (shouldStickToBottom) {
        requestAnimationFrame(() => {
          const nextElement = logContainerRef.current;
          if (nextElement) {
            nextElement.scrollTop = nextElement.scrollHeight;
          }
        });
      }
    }

    void refreshLatestLogs();

    return () => {
      cancelled = true;
    };
  }, [logRefreshToken]);

  async function handleLoadOlderLogs() {
    if (loadingOlder || nextBefore === null) {
      return;
    }

    const element = logContainerRef.current;
    const previousScrollHeight = element?.scrollHeight ?? 0;
    setLoadingOlder(true);

    try {
      const page = await fetchServerLogs({ before: nextBefore, limit: 50 });
      setLogs((current) => {
        const merged = new Map<number, ServerLogLine>();
        page.items.forEach((line) => merged.set(line.index, line));
        current.forEach((line) => merged.set(line.index, line));
        return Array.from(merged.values()).sort((left, right) => left.index - right.index);
      });
      setNextBefore(page.nextBefore);

      requestAnimationFrame(() => {
        const nextElement = logContainerRef.current;
        if (nextElement) {
          nextElement.scrollTop = nextElement.scrollHeight - previousScrollHeight;
        }
      });
    } finally {
      setLoadingOlder(false);
    }
  }

  function applySuggestion(insertValue: string) {
    const hasTrailingSpace = /\s$/.test(commandInput);
    const tokens = commandInput.trim().length > 0 ? commandInput.trim().split(/\s+/) : [];

    if (tokens.length === 0) {
      setCommandInput(`${insertValue} `);
      return;
    }

    if (tokens.length === 1 && !hasTrailingSpace) {
      setCommandInput(`${insertValue} `);
      return;
    }

    if (hasTrailingSpace) {
      setCommandInput(`${commandInput}${insertValue} `);
      return;
    }

    const nextTokens = [...tokens];
    nextTokens[nextTokens.length - 1] = insertValue;
    setCommandInput(`${nextTokens.join(" ")} `);
  }

  function applySelectedSuggestion() {
    if (commandAssist.suggestions.length === 0) {
      return;
    }

    const activeSuggestion =
      commandAssist.suggestions[selectedSuggestionIndex] ?? commandAssist.suggestions[0];
    applySuggestion(activeSuggestion.insertValue);
  }

  async function handleExecuteCommand() {
    const trimmed = commandInput.trim();
    if (!trimmed) {
      return;
    }

    setCommandSubmitting(true);
    try {
      await onExecuteCommand(`/${trimmed}`);
      setCommandInput("");
    } finally {
      setCommandSubmitting(false);
    }
  }

  return (
    <div className="flex h-[calc(100vh-14.5rem)] max-h-[calc(100vh-14.5rem)] min-h-0 flex-col gap-4 overflow-hidden">
      <Card className="flex min-h-0 flex-1 flex-col overflow-hidden">
        <CardHeader>
          <div className="flex items-center gap-2">
            <TerminalSquare className="h-5 w-5 text-sky-600" />
            <CardTitle>서버 로그</CardTitle>
          </div>
        </CardHeader>
        <CardContent className="flex min-h-0 flex-1 overflow-hidden p-5 pt-0">
          <div
            ref={logContainerRef}
            className="h-full w-full overflow-auto rounded-2xl border border-emerald-500/20 bg-black px-4 py-3 font-mono text-xs leading-[1.05rem] text-emerald-400"
            onScroll={(event) => {
              if (event.currentTarget.scrollTop <= 0) {
                void handleLoadOlderLogs();
              }
            }}
          >
            {loadingOlder ? (
              <p className="pb-3 text-center text-[11px] text-emerald-300/70">
                이전 로그를 불러오는 중입니다.
              </p>
            ) : null}

            {logsLoading ? (
              <p className="text-sm text-emerald-300/70">서버 로그를 불러오는 중입니다.</p>
            ) : null}

            {!logsLoading && logs.length === 0 ? (
              <p className="text-sm text-emerald-300/70">표시할 로그가 없습니다.</p>
            ) : null}

            {logs.map((line) => (
              <div key={line.index} className="min-w-max whitespace-pre">
                {line.text}
              </div>
            ))}
          </div>
        </CardContent>
      </Card>

      <Card>
        <CardHeader>
          <div className="flex items-center gap-2">
            <Wrench className="h-5 w-5 text-orange-500" />
            <CardTitle>명령 실행</CardTitle>
          </div>
        </CardHeader>
        <CardContent className="space-y-3">
          <div className="space-y-1">
            <div className="flex items-center gap-2 text-xs text-muted-foreground">
              <TerminalSquare className="h-4 w-4" />
              <span>{commandAssist.hint.format}</span>
            </div>
            <p className="text-xs text-muted-foreground">{commandAssist.hint.description}</p>
          </div>

          <div className="flex gap-2">
            <div className="relative flex flex-1 gap-2">
              <button
                type="button"
                className={`flex h-11 w-11 shrink-0 items-center justify-center rounded-2xl border border-input bg-background text-base font-semibold transition ${
                  commandAssist.suggestions.length > 0
                    ? "text-foreground hover:bg-muted/60 active:bg-muted"
                    : "cursor-default text-muted-foreground"
                }`}
                onMouseDown={(event) => {
                  event.preventDefault();
                  applySelectedSuggestion();
                }}
                aria-label="자동완성"
              >
                /
              </button>

              <Input
                className="h-11"
                value={commandInput}
                placeholder="difficulty hard"
                onFocus={() => setCommandFocused(true)}
                onBlur={() => setCommandFocused(false)}
                onChange={(event) => setCommandInput(event.target.value.replace(/\//g, ""))}
                onKeyDown={(event) => {
                  if (event.key === "ArrowDown" && commandAssist.suggestions.length > 0) {
                    event.preventDefault();
                    setSelectedSuggestionIndex((current) =>
                      (current + 1) % commandAssist.suggestions.length
                    );
                    return;
                  }

                  if (event.key === "ArrowUp" && commandAssist.suggestions.length > 0) {
                    event.preventDefault();
                    setSelectedSuggestionIndex((current) =>
                      (current - 1 + commandAssist.suggestions.length) % commandAssist.suggestions.length
                    );
                    return;
                  }

                  if (event.key === "Tab" && commandAssist.suggestions.length > 0) {
                    event.preventDefault();
                    applySelectedSuggestion();
                    return;
                  }

                  if (event.key === "Enter") {
                    event.preventDefault();
                    void handleExecuteCommand();
                  }
                }}
              />

              {commandFocused && commandAssist.suggestions.length > 0 ? (
                <div className="absolute left-[3.25rem] right-0 top-[calc(100%+0.5rem)] z-20 max-h-[220px] overflow-y-auto overflow-x-hidden rounded-2xl border border-border/80 bg-card/95 shadow-xl backdrop-blur pointer-events-auto">
                  {commandAssist.suggestions.map((suggestion, index) => {
                    const active = index === selectedSuggestionIndex;
                    return (
                      <div
                        key={`${suggestion.value}-${suggestion.detail}`}
                        className={`flex items-center justify-between px-3 py-2 text-left transition ${
                          active ? "bg-muted text-foreground" : "bg-transparent text-foreground"
                        }`}
                        onMouseDown={(event) => {
                          event.preventDefault();
                          applySuggestion(suggestion.insertValue);
                        }}
                      >
                        <span className="min-w-0 flex-1 truncate pr-4 text-sm font-semibold">
                          {suggestion.value}
                        </span>
                        <span className="max-w-[52%] shrink truncate text-right text-xs text-muted-foreground">
                          {suggestion.detail}
                        </span>
                      </div>
                    );
                  })}
                </div>
              ) : null}
            </div>
            <Button
              className="h-11"
              onClick={() => void handleExecuteCommand()}
              disabled={commandSubmitting || commandInput.trim().length === 0}
            >
              실행
            </Button>
          </div>
        </CardContent>
      </Card>
    </div>
  );
}
