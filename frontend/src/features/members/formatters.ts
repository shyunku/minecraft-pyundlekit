import type { MemberDetail, MemberLocation } from "../../types";

export function formatDate(value: string | null) {
  if (!value) {
    return "-";
  }

  return new Date(value).toLocaleString("ko-KR", {
    year: "numeric",
    month: "2-digit",
    day: "2-digit",
    hour: "2-digit",
    minute: "2-digit"
  });
}

export function formatCoordinateTriplet(location: MemberLocation | null) {
  if (!location) {
    return "-";
  }

  return `(${Math.round(location.x)}, ${Math.round(location.y)}, ${Math.round(location.z)})`;
}

export function formatScore(value: number) {
  return `${new Intl.NumberFormat("ko-KR").format(value)}점`;
}

export function formatRelativeTime(value: string | null, now = new Date()) {
  if (!value) {
    return null;
  }

  const date = new Date(value);
  const timestamp = date.getTime();

  if (Number.isNaN(timestamp)) {
    return null;
  }

  const diffSeconds = Math.max(0, Math.floor((now.getTime() - timestamp) / 1000));
  const units = [
    { seconds: 60 * 60 * 24 * 365, label: "년" },
    { seconds: 60 * 60 * 24 * 30, label: "달" },
    { seconds: 60 * 60 * 24, label: "일" },
    { seconds: 60 * 60, label: "시간" },
    { seconds: 60, label: "분" },
    { seconds: 1, label: "초" }
  ];

  for (const unit of units) {
    if (diffSeconds >= unit.seconds) {
      return `${Math.floor(diffSeconds / unit.seconds)}${unit.label} 전`;
    }
  }

  return "0초 전";
}

export function formatDetailCoordinates(detail: MemberDetail | null) {
  return formatCoordinateTriplet(detail?.currentLocation ?? null);
}
