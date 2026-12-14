export type AppRoute =
  | { section: "members" }
  | { section: "member-detail"; memberId: number }
  | { section: "member-statistics"; memberId: number }
  | { section: "member-achievements"; memberId: number }
  | { section: "management" }
  | { section: "server" }
  | { section: "general" }
  | { section: "achievements" }
  | { section: "achievement-detail"; achievementId: string; memberId?: number };

export function parseHashRoute(hash: string): AppRoute {
  const normalized = hash.replace(/^#/, "") || "/members";
  const segments = normalized.split("/").filter(Boolean);

  if (segments[0] === "members" && segments.length === 2) {
    const memberId = Number(segments[1]);
    if (Number.isInteger(memberId) && memberId > 0) {
      return { section: "member-detail", memberId };
    }
  }

  if (segments[0] === "members" && segments[2] === "statistics") {
    const memberId = Number(segments[1]);
    if (Number.isInteger(memberId) && memberId > 0) {
      return { section: "member-statistics", memberId };
    }
  }

  if (segments[0] === "members" && segments[2] === "achievements" && segments[3]) {
    const memberId = Number(segments[1]);
    if (Number.isInteger(memberId) && memberId > 0) {
      return {
        section: "achievement-detail",
        memberId,
        achievementId: decodeURIComponent(segments[3])
      };
    }
  }

  if (segments[0] === "members" && segments[2] === "achievements") {
    const memberId = Number(segments[1]);
    if (Number.isInteger(memberId) && memberId > 0) {
      return { section: "member-achievements", memberId };
    }
  }

  if (segments[0] === "management") {
    return { section: "management" };
  }

  if (segments[0] === "server") {
    return { section: "server" };
  }

  if (segments[0] === "general" && segments[1] === "achievements" && segments[2]) {
    return { section: "achievement-detail", achievementId: decodeURIComponent(segments[2]) };
  }

  if (segments[0] === "general" && segments[1] === "achievements") {
    return { section: "achievements" };
  }

  if (segments[0] === "general") {
    return { section: "general" };
  }

  return { section: "members" };
}

export function buildHashRoute(route: AppRoute) {
  switch (route.section) {
    case "members":
      return "#/members";
    case "member-detail":
      return `#/members/${route.memberId}`;
    case "member-statistics":
      return `#/members/${route.memberId}/statistics`;
    case "member-achievements":
      return `#/members/${route.memberId}/achievements`;
    case "management":
      return "#/management";
    case "server":
      return "#/server";
    case "general":
      return "#/general";
    case "achievements":
      return "#/general/achievements";
    case "achievement-detail":
      if (route.memberId) {
        return `#/members/${route.memberId}/achievements/${encodeURIComponent(route.achievementId)}`;
      }
      return `#/general/achievements/${encodeURIComponent(route.achievementId)}`;
  }
}

export function getPrimarySection(route: AppRoute) {
  switch (route.section) {
    case "server":
      return "server";
    case "management":
      return "management";
    case "general":
    case "achievements":
    case "achievement-detail":
      return "general";
    case "member-statistics":
    case "member-achievements":
    default:
      return "members";
  }
}

export function isSubPage(route: AppRoute) {
  return (
    route.section === "member-detail"
    || route.section === "member-statistics"
    || route.section === "member-achievements"
    || route.section === "management"
    || route.section === "achievements"
    || route.section === "achievement-detail"
  );
}
