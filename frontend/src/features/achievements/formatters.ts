export function formatPercentage(value: number) {
  return `${value.toFixed(1)}%`;
}

export function formatShortPercentage(value: number) {
  return `${Math.round(value)}%`;
}

export function formatDateTime(value: string) {
  return new Intl.DateTimeFormat("ko-KR", {
    year: "numeric",
    month: "2-digit",
    day: "2-digit",
    hour: "2-digit",
    minute: "2-digit",
    hour12: false
  }).format(new Date(value));
}
