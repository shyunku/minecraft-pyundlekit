import { ArrowDown } from "lucide-react";
import { useCallback, useLayoutEffect, useMemo, useRef, useState } from "react";
import { cn } from "../../lib/utils";
import type { ServerLogLine } from "../../types";
import { matchesFilter, readLogLines, type LogFilter, type LogKind } from "./logLines";

const COLOR: Record<LogKind, string> = {
  chat: "text-slate-50",
  join: "text-emerald-400",
  warn: "text-amber-300",
  error: "text-red-400",
  info: "text-slate-400"
};
const NEAR_BOTTOM = 30;

/** The server log. Stays at the newest line unless the reader has scrolled up. */
export function LogBox({
  lines,
  filter = "all",
  empty,
  onTop,
  className
}: {
  lines: ServerLogLine[];
  filter?: LogFilter;
  empty: string;
  /** Called at the top end, or when the box is not full, to load older lines. */
  onTop?: () => void;
  className?: string;
}) {
  const box = useRef<HTMLDivElement>(null);
  const atBottom = useRef(true);
  const before = useRef({ first: -1, height: 0 });
  const [away, setAway] = useState(false);
  const shown = useMemo(() => readLogLines(lines).filter((line) => matchesFilter(line, filter)), [lines, filter]);

  const toBottom = useCallback(() => {
    const element = box.current;
    if (element) {
      element.scrollTop = element.scrollHeight;
    }
  }, []);

  useLayoutEffect(() => {
    const element = box.current;
    if (!element) {
      return;
    }
    const first = lines[0]?.index ?? -1;
    if (atBottom.current) {
      toBottom();
    } else if (before.current.first > first) {
      // Older lines came in above: keep the same lines in view.
      element.scrollTop += element.scrollHeight - before.current.height;
    }
    before.current = { first, height: element.scrollHeight };
    if (element.scrollHeight <= element.clientHeight) {
      // Few lines match the filter: look for more in the older ones.
      onTop?.();
    }
  }, [shown, lines, toBottom, onTop]);

  return (
    <div className={cn("relative min-h-0", className)}>
      <div
        ref={box}
        tabIndex={0}
        role="log"
        aria-label="서버 로그"
        className="h-full overflow-y-auto rounded-lg bg-log px-3 py-2 font-mono text-xs leading-5"
        onScroll={(event) => {
          const { scrollHeight, scrollTop, clientHeight } = event.currentTarget;
          atBottom.current = scrollHeight - scrollTop - clientHeight < NEAR_BOTTOM;
          setAway(!atBottom.current);
          if (scrollTop <= 0 && scrollHeight > clientHeight) {
            onTop?.();
          }
        }}
      >
        {shown.length === 0 ? <p className="text-slate-400">{empty}</p> : null}
        {shown.map((line) => (
          <div key={line.index} className={cn("whitespace-pre-wrap break-all", COLOR[line.kind])}>
            {line.prefix ? <span className="text-slate-500">{line.prefix}</span> : null}
            {line.text}
          </div>
        ))}
      </div>
      {away ? (
        <button
          type="button"
          onClick={toBottom}
          className="absolute bottom-3 right-4 inline-flex items-center gap-1 rounded-full bg-primary px-3 py-1.5 text-xs font-semibold text-primary-foreground shadow"
        >
          <ArrowDown className="h-3.5 w-3.5" />맨 아래로
        </button>
      ) : null}
    </div>
  );
}
