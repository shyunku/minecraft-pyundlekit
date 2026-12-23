export type Section = "dashboard" | "members" | "achievements" | "manage" | "backup" | "trades" | "map" | "events";

export type AppRoute =
  | { section: "dashboard" }
  | { section: "members" }
  | { section: "member-detail"; uuid: string }
  | { section: "member-statistics"; uuid: string }
  | { section: "member-achievements"; uuid: string }
  | { section: "achievements" }
  | { section: "achievement-detail"; achievementId: string }
  | { section: "manage" }
  | { section: "backup" }
  | { section: "trades" }
  | { section: "map" }
  | { section: "events" };

const UUID_PATTERN = /^[0-9a-f-]{36}$/i;

export function parseHashRoute(hash: string): AppRoute {
  const segments = (hash.replace(/^#/, "") || "/dashboard").split("/").filter(Boolean);
  const [first, second, third] = segments;

  if (first === "members" && second && UUID_PATTERN.test(second)) {
    if (third === "statistics") {
      return { section: "member-statistics", uuid: second };
    }
    if (third === "achievements") {
      return { section: "member-achievements", uuid: second };
    }
    return { section: "member-detail", uuid: second };
  }
  if (first === "members") {
    return { section: "members" };
  }
  if (first === "achievements" && second) {
    return { section: "achievement-detail", achievementId: decodeURIComponent(second) };
  }
  if (first === "achievements") {
    return { section: "achievements" };
  }
  if (first === "manage") {
    return { section: "manage" };
  }
  if (first === "backup") {
    return { section: "backup" };
  }
  if (first === "trades") {
    return { section: "trades" };
  }
  if (first === "map") {
    return { section: "map" };
  }
  if (first === "events") {
    return { section: "events" };
  }
  return { section: "dashboard" };
}

export function buildHashRoute(route: AppRoute) {
  switch (route.section) {
    case "dashboard":
      return "#/dashboard";
    case "members":
      return "#/members";
    case "member-detail":
      return `#/members/${route.uuid}`;
    case "member-statistics":
      return `#/members/${route.uuid}/statistics`;
    case "member-achievements":
      return `#/members/${route.uuid}/achievements`;
    case "achievements":
      return "#/achievements";
    case "achievement-detail":
      return `#/achievements/${encodeURIComponent(route.achievementId)}`;
    case "manage":
      return "#/manage";
    case "backup":
      return "#/backup";
    case "trades":
      return "#/trades";
    case "map":
      return "#/map";
    case "events":
      return "#/events";
  }
}

export function getSection(route: AppRoute): Section {
  switch (route.section) {
    case "member-detail":
    case "member-statistics":
    case "member-achievements":
      return "members";
    case "achievement-detail":
      return "achievements";
    default:
      return route.section;
  }
}
