import type { ReactNode } from "react";

type AdminHeaderProps = {
  title: string;
  accent?: "blue" | "green" | "neutral";
  action?: ReactNode;
};

export function AdminHeader({
  title,
  accent = "neutral",
  action
}: AdminHeaderProps) {
  const accentClassName =
    accent === "blue"
      ? "bg-sky-500"
      : accent === "green"
        ? "bg-emerald-500"
        : "bg-primary";

  return (
    <header className="mb-5 px-1 pt-2">
      <div className="flex items-center justify-between gap-3">
        <div className="flex min-w-0 items-center gap-3">
        <div className={`h-10 w-1.5 rounded-full ${accentClassName}`} />
        <div className="min-w-0">
          <h1 className="truncate text-3xl font-semibold tracking-tight text-foreground">
            {title}
          </h1>
        </div>
        </div>
        {action ? <div className="shrink-0">{action}</div> : null}
      </div>
    </header>
  );
}
