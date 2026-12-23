import type {
  AchievementDetailData,
  AchievementOverview,
  BackupList,
  MemberReputation,
  TradeLogItem,
  DashboardData,
  EventAction,
  EventsData,
  MemberAchievementOverview,
  MemberStatisticsOverview,
  RankingItem,
  RosterMember,
  RosterMemberDetail,
  ServerLogPage,
  ServerState
} from "./types";

type DashboardEvent = {
  type: string;
  timestamp: string;
  message?: string;
  state?: ServerState;
  achievementId?: string | null;
  requestId?: string;
  command?: string;
  success?: boolean;
  total?: number;
  onlineCount?: number;
};

export class ApiError extends Error {
  status: number;

  constructor(message: string, status: number) {
    super(message);
    this.status = status;
  }
}

export function resolveApiBaseUrl() {
  if (typeof window === "undefined") {
    return "http://backend:19135";
  }

  if (window.location.port === "3000") {
    const { protocol, hostname } = window.location;
    return `${protocol}//${hostname}:19135`;
  }

  return "";
}

async function requestJson<T>(path: string, init?: RequestInit): Promise<T> {
  const response = await fetch(`${resolveApiBaseUrl()}${path}`, {
    credentials: "include",
    ...init,
    headers: {
      ...(init?.headers ?? {})
    }
  });

  const payload = response.status === 204
    ? null
    : await response.json().catch(() => null);

  if (!response.ok) {
    const message =
      payload && typeof payload === "object" && "message" in payload && typeof payload.message === "string"
        ? payload.message
        : `Request failed: ${response.status}`;
    throw new ApiError(message, response.status);
  }

  return payload as T;
}

export async function fetchAuthSession() {
  return requestJson<{ authenticated: boolean }>("/api/auth/session");
}

export async function loginAdmin(password: string) {
  return requestJson<{ ok: boolean }>("/api/auth/login", {
    method: "POST",
    headers: {
      "Content-Type": "application/json"
    },
    body: JSON.stringify({ password })
  });
}

export async function logoutAdmin() {
  return requestJson<{ ok: boolean }>("/api/auth/logout", {
    method: "POST"
  });
}

export async function fetchServerState() {
  return requestJson<ServerState>("/api/server/state");
}

export async function fetchServerLogs(options?: { before?: number; limit?: number }) {
  const params = new URLSearchParams({
    limit: String(options?.limit ?? 50)
  });

  if (options?.before !== undefined) {
    params.set("before", String(options.before));
  }

  return requestJson<ServerLogPage>(`/api/server/logs?${params.toString()}`);
}

export async function sendServerNotice(message: string) {
  await requestJson<{ ok?: boolean; message?: string }>("/api/server/notice", {
    method: "POST",
    headers: {
      "Content-Type": "application/json"
    },
    body: JSON.stringify({ message })
  });
}

export async function updateServerDifficulty(difficulty: ServerState["difficulty"]) {
  const payload = await requestJson<{ state?: ServerState; message?: string }>("/api/server/difficulty", {
    method: "POST",
    headers: {
      "Content-Type": "application/json"
    },
    body: JSON.stringify({ difficulty })
  });

  return payload.state ?? null;
}

export async function updateServerGamerule(key: string, value: boolean | number) {
  const payload = await requestJson<{ state?: ServerState; message?: string }>(`/api/server/gamerules/${key}`, {
    method: "POST",
    headers: {
      "Content-Type": "application/json"
    },
    body: JSON.stringify({ value })
  });

  return payload.state ?? null;
}

export async function executeServerCommand(command: string) {
  return requestJson<{
    ok?: boolean;
    requestId?: string;
    message?: string;
    output?: string;
  }>("/api/server/commands", {
    method: "POST",
    headers: {
      "Content-Type": "application/json"
    },
    body: JSON.stringify({ command })
  });
}

export async function fetchAchievementOverview() {
  return requestJson<AchievementOverview>("/api/achievements");
}

export async function fetchAchievementDetail(achievementId: string) {
  return requestJson<AchievementDetailData>(`/api/achievements/${encodeURIComponent(achievementId)}`);
}

const RECONNECT_MS = 5_000;

/** Server-sent events. The browser reconnects by itself unless the server refused; then this tries again. */
export function subscribeDashboardEvents(onEvent: (event: DashboardEvent) => void, onConnected: (connected: boolean) => void) {
  let source: EventSource;
  let retry = 0;

  function open() {
    source = new EventSource(`${resolveApiBaseUrl()}/api/events/stream`, { withCredentials: true });
    source.onopen = () => onConnected(true);
    source.onmessage = (event) => onEvent(JSON.parse(event.data) as DashboardEvent);
    source.onerror = () => {
      onConnected(false);
      if (source.readyState === EventSource.CLOSED) {
        retry = window.setTimeout(open, RECONNECT_MS);
      }
    };
  }

  open();
  return {
    close() {
      window.clearTimeout(retry);
      source.close();
    }
  };
}

export async function fetchDashboard() {
  return requestJson<DashboardData>("/api/dashboard");
}

export async function fetchRoster() {
  return requestJson<{ items: RosterMember[]; pluginReporting: boolean }>("/api/roster");
}

export async function fetchRosterMember(uuid: string) {
  return requestJson<RosterMemberDetail>(`/api/roster/${encodeURIComponent(uuid)}`);
}

export async function fetchMemberAchievements(uuid: string) {
  return requestJson<MemberAchievementOverview>(`/api/roster/${encodeURIComponent(uuid)}/achievements`);
}

export async function fetchMemberStatistics(uuid: string) {
  return requestJson<MemberStatisticsOverview>(`/api/roster/${encodeURIComponent(uuid)}/statistics`);
}

export async function fetchRanking() {
  return requestJson<{ items: RankingItem[] }>("/api/ranking");
}

function jsonInit(method: string, body?: unknown): RequestInit {
  return {
    method,
    headers: { "Content-Type": "application/json" },
    body: body === undefined ? undefined : JSON.stringify(body)
  };
}

export async function addWhitelistMember(name: string, displayName: string) {
  return requestJson<{ ok: boolean; output: string }>("/api/whitelist", jsonInit("POST", { name, displayName }));
}

export async function removeWhitelistMember(name: string) {
  return requestJson<{ ok: boolean; output: string }>(`/api/whitelist/${encodeURIComponent(name)}`, jsonInit("DELETE"));
}

export async function updateDisplayName(uuid: string, displayName: string) {
  return requestJson<{ ok: boolean; output: string }>(
    `/api/roster/${encodeURIComponent(uuid)}/display-name`,
    jsonInit("PUT", { displayName })
  );
}

export async function updateOperator(uuid: string, operator: boolean) {
  return requestJson<{ ok: boolean; output: string }>(
    `/api/roster/${encodeURIComponent(uuid)}/operator`,
    jsonInit("POST", { operator })
  );
}

export async function fetchEvents() {
  return requestJson<EventsData>("/api/events");
}

export async function runEventAction(action: EventAction) {
  return requestJson<{ message: string }>(`/api/events/actions/${action}`, jsonInit("POST"));
}

export async function fetchTrades() {
  return requestJson<{ items: TradeLogItem[] }>("/api/trades");
}

export async function fetchMemberReputation(uuid: string) {
  return requestJson<MemberReputation>(`/api/roster/${uuid}/reputation`);
}

export async function fetchBackups() {
  return requestJson<BackupList>("/api/backups");
}

export async function startBackup() {
  return requestJson<{ started: boolean; message: string }>("/api/backups", jsonInit("POST"));
}

export async function deleteBackup(kind: string, file: string, includeRemote: boolean) {
  return requestJson<{ deleted: boolean; remote: string; message: string }>(
    `/api/backups/${encodeURIComponent(kind)}/${encodeURIComponent(file)}?remote=${includeRemote ? 1 : 0}`,
    jsonInit("DELETE")
  );
}
