import type { MemberLocation } from "../../types";

/** "12월 23일 20:14", with the year when it is not this year. */
export function formatDate(value: string | number | null, now = new Date()) {
  if (value === null) {
    return "-";
  }
  const date = new Date(value);
  const two = (part: number) => String(part).padStart(2, "0");
  const year = date.getFullYear() === now.getFullYear() ? "" : `${date.getFullYear()}년 `;
  return `${year}${date.getMonth() + 1}월 ${date.getDate()}일 ${two(date.getHours())}:${two(date.getMinutes())}`;
}

export function worldName(world: string | null) {
  if (!world) {
    return "";
  }
  if (world === "pyundle_boss") {
    return "보스 아레나";
  }
  return world.includes("nether") ? "네더" : world.includes("the_end") ? "엔드" : "오버월드";
}

export function formatCoordinates(location: Pick<MemberLocation, "x" | "y" | "z"> | null) {
  return location ? `(${Math.round(location.x)}, ${Math.round(location.y)}, ${Math.round(location.z)})` : "-";
}

export function formatPlace(location: MemberLocation | null) {
  return location ? `${worldName(location.world)} ${formatCoordinates(location)}`.trim() : "-";
}

export function formatNumber(value: number) {
  return value.toLocaleString("ko-KR");
}

export function formatRelativeTime(value: string | null, now = Date.now()) {
  const minutes = value ? Math.floor((now - new Date(value).getTime()) / 60_000) : NaN;
  if (Number.isNaN(minutes)) {
    return null;
  }
  if (minutes < 1) {
    return "방금";
  }
  if (minutes < 60) {
    return `${minutes}분 전`;
  }
  return minutes < 60 * 24 ? `${Math.floor(minutes / 60)}시간 전` : `${Math.floor(minutes / 60 / 24)}일 전`;
}

/** "3일 4시간", "2시간 5분", "7분" */
export function formatDuration(seconds: number) {
  const days = Math.floor(seconds / 86400);
  const hours = Math.floor((seconds % 86400) / 3600);
  const minutes = Math.floor((seconds % 3600) / 60);
  if (days > 0) {
    return `${days}일 ${hours}시간`;
  }
  return hours > 0 ? `${hours}시간 ${minutes}분` : `${Math.max(0, minutes)}분`;
}

export function formatBytes(value: number | null | undefined) {
  if (value === null || value === undefined) {
    return "-";
  }
  const gb = value / 1024 ** 3;
  if (gb >= 100) {
    return `${Math.round(gb)} GB`;
  }
  if (gb >= 1) {
    return `${gb.toFixed(1)} GB`;
  }
  const mb = value / 1024 ** 2;
  return `${mb < 10 ? mb.toFixed(1) : Math.round(mb)} MB`;
}

export function memberLabel(member: { displayName: string | null; name: string }) {
  return member.displayName ?? member.name;
}

/** Joined at least once. */
export function hasJoined(member: { lastJoinedAt: string | null; lastQuitAt: string | null; online?: boolean }) {
  return Boolean(member.online || member.lastJoinedAt || member.lastQuitAt);
}

export function lastSeen(member: { lastJoinedAt: string | null; lastQuitAt: string | null }) {
  return member.lastQuitAt ?? member.lastJoinedAt;
}
