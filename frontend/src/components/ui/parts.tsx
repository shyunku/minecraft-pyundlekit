import { LoaderCircle } from "lucide-react";
import type { ReactNode } from "react";
import { cn } from "../../lib/utils";

const TONE = {
  ok: "bg-ok/10 text-ok",
  warn: "bg-warn/10 text-warn",
  bad: "bg-destructive/10 text-destructive",
  mute: "bg-muted text-muted-foreground",
  primary: "bg-primary/10 text-primary"
} as const;

export type Tone = keyof typeof TONE;

export function Tag({ tone = "mute", children }: { tone?: Tone; children: ReactNode }) {
  return (
    <span className={cn("inline-flex shrink-0 items-center whitespace-nowrap rounded-md px-1.5 py-0.5 text-xs font-semibold", TONE[tone])}>
      {children}
    </span>
  );
}

export function PageTitle({ children, note, right }: { children: ReactNode; note?: ReactNode; right?: ReactNode }) {
  return (
    <div className="mb-4 flex flex-wrap items-center gap-2">
      <h1 className="text-xl font-bold">{children}</h1>
      {note ? <span className="text-sm text-muted-foreground">{note}</span> : null}
      {right ? <div className="ml-auto flex gap-2">{right}</div> : null}
    </div>
  );
}

export function Empty({ children }: { children: ReactNode }) {
  return <p className="px-4 py-10 text-center text-sm text-muted-foreground">{children}</p>;
}

export function Bar({ percent, warn = false }: { percent: number; warn?: boolean }) {
  return (
    <div className="mt-2.5 h-1.5 overflow-hidden rounded-full bg-muted">
      <div className={cn("h-full rounded-full", warn ? "bg-warn" : "bg-primary")} style={{ width: `${Math.max(0, Math.min(100, percent))}%` }} />
    </div>
  );
}

export function Segment<K extends string>({
  label,
  options,
  value,
  onChange
}: {
  /** For screen readers. */
  label: string;
  options: Record<K, string>;
  value: K;
  onChange: (value: K) => void;
}) {
  return (
    <div role="group" aria-label={label} className="inline-flex shrink-0 self-start rounded-lg border border-border bg-background p-0.5">
      {(Object.keys(options) as K[]).map((key) => (
        <button
          key={key}
          type="button"
          aria-pressed={value === key}
          onClick={() => onChange(key)}
          className={cn(
            "h-8 whitespace-nowrap rounded-md px-2.5 text-[13px] font-semibold",
            value === key ? "bg-primary text-primary-foreground" : "text-muted-foreground hover:text-foreground"
          )}
        >
          {options[key]}
        </button>
      ))}
    </div>
  );
}

export function Switch({ on, busy = false, label, onChange }: { on: boolean; busy?: boolean; label: string; onChange: (on: boolean) => void }) {
  if (busy) {
    return (
      <span className="inline-flex h-6 w-11 items-center justify-center text-muted-foreground">
        <LoaderCircle className="h-4 w-4 animate-spin" />
      </span>
    );
  }
  return (
    <button
      type="button"
      role="switch"
      aria-checked={on}
      aria-label={label}
      onClick={() => onChange(!on)}
      className={cn("relative inline-flex h-6 w-11 shrink-0 items-center rounded-full transition-colors", on ? "bg-primary" : "bg-muted-foreground/40")}
    >
      <span className={cn("inline-block h-5 w-5 rounded-full bg-white shadow transition-transform", on ? "translate-x-[22px]" : "translate-x-0.5")} />
    </button>
  );
}

/** One "label — value" line of a card. */
export function Row({ label, children }: { label: string; children: ReactNode }) {
  return (
    <div className="flex min-h-11 items-center justify-between gap-4 border-b border-border py-2 last:border-b-0">
      <span className="shrink-0 text-sm text-muted-foreground">{label}</span>
      <span className="min-w-0 text-right text-sm font-semibold">{children}</span>
    </div>
  );
}
