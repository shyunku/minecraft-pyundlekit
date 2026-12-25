import type { ServerLogLine } from "../../types";

export type LogKind = "chat" | "join" | "warn" | "error" | "info";
export type LogFilter = "all" | "chat" | "join" | "warn";
export type ShownLine = { index: number; kind: LogKind; prefix: string; text: string };

// "[26.12.25 09:31:31] [Server thread/INFO]: message": the backend puts the date in front of the log file's time.
const HEAD = /^\[((?:\d{2}\.\d{2}\.\d{2} )?\d{2}:\d{2}:\d{2})(?:\] \[[^\]]*?\/| )(INFO|WARN|ERROR|FATAL|DEBUG)\]: ?(.*)$/;
const CHAT = /^(\[Not Secure\] )?<[^>]+> /;
const JOIN = / (joined the game|left the game)$| joined with client mod |^\S+ (lost connection|\(.*\) lost connection)|님이 (접속|퇴장|나갔)/;

function kindOf(level: string, text: string): LogKind {
  if (level === "ERROR" || level === "FATAL") {
    return "error";
  }
  if (level === "WARN") {
    return "warn";
  }
  return CHAT.test(text) ? "chat" : JOIN.test(text) ? "join" : "info";
}

/** Lines without a head (stack traces) belong to the line above. */
export function readLogLines(lines: ServerLogLine[]): ShownLine[] {
  let last: LogKind = "info";
  return lines.map(({ index, text }) => {
    const head = HEAD.exec(text);
    if (!head) {
      return { index, kind: last, prefix: "", text };
    }
    last = kindOf(head[2], head[3]);
    return { index, kind: last, prefix: `[${head[1]} ${head[2]}]: `, text: head[3] };
  });
}

export function matchesFilter(line: ShownLine, filter: LogFilter) {
  return filter === "all" || line.kind === filter || (filter === "warn" && line.kind === "error");
}
