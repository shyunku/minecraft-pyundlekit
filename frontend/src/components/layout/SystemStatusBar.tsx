import type { SystemStatus } from "../../types";

function formatGiB(bytes: number) {
  return `${(bytes / 1024 / 1024 / 1024).toFixed(2)}G`;
}

function resolveBarColor(usageRate: number) {
  const percent = usageRate * 100;
  if (percent < 70) {
    return {
      fill: "bg-emerald-500",
      text: "text-emerald-500"
    };
  }

  if (percent < 80) {
    return {
      fill: "bg-yellow-400",
      text: "text-yellow-400"
    };
  }

  if (percent < 90) {
    return {
      fill: "bg-orange-500",
      text: "text-orange-500"
    };
  }

  return {
    fill: "bg-red-500",
    text: "text-red-500"
  };
}

export function SystemStatusBar({ status }: { status: SystemStatus | null }) {
  const usageRate = status?.memory.usageRate ?? 0;
  const usedBytes = status?.memory.usedBytes ?? 0;
  const totalBytes = status?.memory.totalBytes ?? 0;
  const usagePercent = `${(usageRate * 100).toFixed(1)}%`;
  const colors = resolveBarColor(usageRate);

  return (
    <div className="fixed inset-x-0 bottom-0 z-40 border-t border-border/60 bg-background/96 backdrop-blur">
      <div className="mx-auto max-w-6xl px-4 py-3 sm:px-6">
        <p className="mb-1 text-[11px] font-medium tracking-wide text-muted-foreground">
          시스템 메모리 사용량
        </p>
        <div className="flex items-center gap-3">
          <div className="relative h-[1.3rem] flex-1 overflow-hidden rounded-full bg-zinc-800">
            <div
              className={`absolute inset-y-0 left-0 transition-all duration-200 ease-in-out ${colors.fill}`}
              style={{ width: `${Math.max(0, Math.min(100, usageRate * 100))}%` }}
            />
            <div
              className="absolute inset-0 flex items-center justify-end px-4 text-[0.7rem] font-semibold text-white"
              style={{ textShadow: "0 0 4px black" }}
            >
              <span className="shrink-0">
                {formatGiB(usedBytes)}/{formatGiB(totalBytes)}
              </span>
            </div>
          </div>
          <span className={`w-14 text-right text-base font-semibold transition-colors duration-200 ease-in-out ${colors.text}`}>
            {usagePercent}
          </span>
        </div>
      </div>
    </div>
  );
}
