import type {
  AchievementDetailData,
  AchievementOverview,
  MemberAchievementOverview,
  MemberDetail,
  MemberRecord,
  MemberStatisticsOverview,
  MemberSummary,
  ServerLogPage,
  ServerState,
  SystemStatus
} from "./types";

type MemberListResponse = {
  items: MemberRecord[];
  summary: MemberSummary;
};

type MemberMutationResponse = {
  item: MemberRecord;
  summary: MemberSummary;
};

type MemberDeleteResponse = {
  deletedId: number;
  summary: MemberSummary;
};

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
};

export class ApiError extends Error {
  status: number;

  constructor(message: string, status: number) {
    super(message);
    this.status = status;
  }
}

function resolveApiBaseUrl() {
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

export async function fetchMembers(): Promise<MemberListResponse> {
  return requestJson<MemberListResponse>("/api/members");
}

export async function createMember(playerName: string) {
  return requestJson<MemberMutationResponse>("/api/members", {
    method: "POST",
    headers: {
      "Content-Type": "application/json"
    },
    body: JSON.stringify({ playerName })
  });
}

export async function fetchMemberDetail(memberId: number) {
  return requestJson<MemberDetail>(`/api/members/${memberId}`);
}

export async function unregisterMember(memberId: number) {
  return requestJson<MemberDeleteResponse>(`/api/members/${memberId}/unregister`, {
    method: "POST"
  });
}

export async function updateMemberAdmin(memberId: number, isAdmin: boolean) {
  return requestJson<MemberMutationResponse>(`/api/members/${memberId}/admin`, {
    method: "POST",
    headers: {
      "Content-Type": "application/json"
    },
    body: JSON.stringify({ isAdmin })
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

export async function fetchSystemStatus() {
  return requestJson<SystemStatus>("/api/system/status");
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

export async function fetchMemberAchievements(memberId: number) {
  return requestJson<MemberAchievementOverview>(`/api/members/${memberId}/achievements`);
}

export async function fetchMemberStatistics(memberId: number) {
  return requestJson<MemberStatisticsOverview>(`/api/members/${memberId}/statistics`);
}

export async function resetMemberAchievements(memberId: number) {
  return requestJson<MemberAchievementOverview>(`/api/members/${memberId}/achievements/reset`, {
    method: "POST"
  });
}

export async function deleteMemberAuthCode(memberId: number) {
  return requestJson<MemberDeleteResponse>(`/api/members/${memberId}/auth-code`, {
    method: "DELETE"
  });
}

export function subscribeDashboardEvents(onEvent: (event: DashboardEvent) => void) {
  const eventSource = new EventSource(`${resolveApiBaseUrl()}/api/events/stream`, {
    withCredentials: true
  });

  eventSource.onmessage = (event) => {
    const payload = JSON.parse(event.data) as DashboardEvent;
    onEvent(payload);
  };

  eventSource.onerror = () => {
    if (typeof document !== "undefined" && document.visibilityState === "hidden") {
      eventSource.close();
    }
  };

  return eventSource;
}
