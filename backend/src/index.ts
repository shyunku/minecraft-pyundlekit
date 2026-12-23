import cors from "cors";
import express from "express";
import { randomUUID } from "node:crypto";
import {
  authenticateAdminPassword,
  clearAdminSession,
  createAdminSessionToken,
  isAdminAuthConfigured,
  readAdminSession,
  requireAdminSession,
  writeAdminSession
} from "./adminAuth.js";
import {
  getAchievementDetailRecord,
  getAchievementSummary,
  getMemberAchievementOverview,
  getMemberStatisticsOverview,
  listAchievementRecords
} from "./achievementRepository.js";
import { mcAssetsPath } from "./achievementIcons.js";
import { deleteBackup, isDeletableBackup, listBackups, startBackup } from "./backups.js";
import { closeDatabase } from "./db.js";
import { isEventAction, readEventStatus, runEventAction } from "./gameEvents.js";
import { getInitialSpawnLocation } from "./initialSpawnRepository.js";
import { publishDashboardEvent, registerDashboardEventStream } from "./liveEvents.js";
import { LoginGuard } from "./loginGuard.js";
import {
  getLastLocation,
  getOnlinePlayer,
  isPluginReporting,
  listOnlinePlayers,
  markPlayerLeft,
  replaceOnlinePlayers,
  type OnlinePlayer
} from "./onlinePlayers.js";
import { isRconConfigured, runRconCommand, stripColorCodes } from "./rcon.js";
import {
  getRosterEntry,
  isValidPlayerName,
  listRoster,
  readPlayerStats,
  type RosterEntry
} from "./rosterRepository.js";
import { pullPendingServerActions, queueServerAction } from "./serverActionRepository.js";
import {
  booleanGameruleOrder,
  integerGameruleOrder,
  unsupportedGamerules,
  type BooleanGameruleKey,
  type IntegerGameruleKey
} from "./serverConfig.js";
import {
  getServerState,
  publishNoticeBroadcast,
  replaceServerState,
  setBooleanGamerule,
  setIntegerGamerule,
  setServerDifficulty,
  type ServerDifficulty
} from "./serverState.js";
import { initializeServerLogWatcher, listServerLogs } from "./serverLogRepository.js";
import { readServerStatus } from "./serverStatus.js";
import { getReputation, listEvents, listTrades } from "./socialRepository.js";

const app = express();
const port = Number(process.env.PORT ?? 19135);

// On the server the page and the API share one origin, so no other site gets CORS headers. The local
// page runs on port 3000 (see resolveApiBaseUrl in the frontend).
app.use(cors({
  origin: process.env.NODE_ENV === "production" ? false : /^https?:\/\/[^/]+:3000$/,
  credentials: true
}));

app.use(express.json());
// Achievement icon textures. On the server Caddy serves /mc itself; this is for local runs.
app.use("/mc", express.static(mcAssetsPath, { fallthrough: false, maxAge: "7d" }));
// Caddy on the same host is the only proxy; trust it for the client address.
app.set("trust proxy", "loopback");

const loginGuard = new LoginGuard();

app.get("/health", (_request, response) => {
  response.json({
    status: "ok",
    service: "pyundle-backend",
    port,
    timestamp: new Date().toISOString()
  });
});

app.get("/api/auth/session", (request, response) => {
  if (!isAdminAuthConfigured()) {
    response.status(500).json({
      authenticated: false,
      message: "관리자 인증이 설정되지 않았습니다."
    });
    return;
  }

  response.json({
    authenticated: readAdminSession(request)
  });
});

app.post("/api/auth/login", (request, response) => {
  if (!isAdminAuthConfigured()) {
    response.status(500).json({
      message: "관리자 인증이 설정되지 않았습니다."
    });
    return;
  }

  const password = typeof request.body?.password === "string" ? request.body.password : "";
  if (password.trim().length === 0) {
    response.status(400).json({
      message: "비밀번호를 입력해주세요."
    });
    return;
  }

  const clientIp = request.ip ?? "unknown";
  const blocked = loginGuard.blocked(clientIp);
  if (blocked) {
    response.status(429).set("Retry-After", String(blocked.retryAfterSeconds)).json(blocked);
    return;
  }

  if (!authenticateAdminPassword(password)) {
    const message = loginGuard.fail(clientIp);
    // The try that used up the limit already hears how long the lock lasts.
    const locked = loginGuard.blocked(clientIp);
    response.status(locked ? 429 : 401).json(locked ?? { message });
    return;
  }

  loginGuard.succeed(clientIp);
  writeAdminSession(response, createAdminSessionToken());
  response.json({
    ok: true
  });
});

// Login check for other services behind the same domain (Caddy forward_auth for the live map).
app.get("/api/auth/check", (request, response) => {
  response.status(isAdminAuthConfigured() && readAdminSession(request) ? 204 : 401).end();
});

app.post("/api/auth/logout", (_request, response) => {
  clearAdminSession(response);
  response.json({
    ok: true
  });
});

app.use("/api", (request, response, next) => {
  if (request.path.startsWith("/plugin/")) {
    // Plugin endpoints have no login; only the plugin on this host may call them directly,
    // never through the public reverse proxy.
    if (request.headers["x-forwarded-for"] !== undefined) {
      response.status(404).end();
      return;
    }
    next();
    return;
  }

  if (request.path.startsWith("/auth/")) {
    next();
    return;
  }

  requireAdminSession(request, response, next);
});

// --- Whitelist-based roster (Java UUID keyed) ---

// --- Members: the whitelist, with live state from the plugin ---

function withLiveState(entry: RosterEntry) {
  const live = getOnlinePlayer(entry.uuid);
  const last = getLastLocation(entry.uuid);
  return {
    ...entry,
    online: live !== null,
    location: live && live.x !== null
      ? { world: live.world, x: live.x, y: live.y ?? 0, z: live.z ?? 0, updatedAt: live.updatedAt }
      : last,
    health: live?.health ?? null,
    foodLevel: live?.foodLevel ?? null
  };
}

app.get("/api/roster", (_request, response) => {
  response.json({ items: listRoster().map(withLiveState), pluginReporting: isPluginReporting() });
});

app.get("/api/roster/:uuid", (request, response) => {
  const entry = getRosterEntry(request.params.uuid);
  if (!entry) {
    response.status(404).json({ message: "플레이어를 찾을 수 없습니다." });
    return;
  }
  response.json({
    ...withLiveState(entry),
    initialSpawn: getInitialSpawnLocation(entry.uuid),
    stats: readPlayerStats(entry.uuid)
  });
});

app.get("/api/roster/:uuid/achievements", (request, response) => {
  const overview = getMemberAchievementOverview(request.params.uuid);
  if (!overview) {
    response.status(404).json({ message: "플레이어를 찾을 수 없습니다." });
    return;
  }
  response.json(overview);
});

app.get("/api/roster/:uuid/statistics", (request, response) => {
  const overview = getMemberStatisticsOverview(request.params.uuid);
  if (!overview) {
    response.status(404).json({ message: "플레이어를 찾을 수 없습니다." });
    return;
  }
  response.json(overview);
});

app.get("/api/roster/:uuid/reputation", (request, response) => {
  const reputation = getReputation(request.params.uuid);
  const names = new Map(listRoster().map((entry) => [entry.uuid, entry.displayName ?? entry.name]));
  response.json({
    ...reputation,
    recent: reputation.recent.map((vote) => ({ ...vote, voterName: names.get(vote.voter.toLowerCase()) ?? vote.voter }))
  });
});

app.get("/api/trades", (_request, response) => {
  response.json({ items: listTrades() });
});

app.get("/api/ranking", (_request, response) => {
  const items = listRoster()
    .filter((entry) => entry.whitelisted)
    .sort((left, right) => right.score - left.score)
    .map((entry, index) => ({ rank: index + 1, ...entry }));
  response.json({ items });
});

async function sendRcon(response: express.Response, command: string) {
  if (!isRconConfigured()) {
    response.status(503).json({ message: "RCON이 설정되지 않았습니다." });
    return null;
  }
  try {
    return stripColorCodes(await runRconCommand(command));
  } catch (error) {
    response.status(502).json({ message: error instanceof Error ? error.message : "RCON 오류" });
    return null;
  }
}

function readDisplayName(value: unknown) {
  const raw = typeof value === "string" ? value.trim() : "";
  // Control characters or colour codes would leak into the console command.
  if (raw.length > 16 || /[\u0000-\u001f\u007f\u00a7]/.test(raw) || raw.toLowerCase() === "reset") {
    return null;
  }
  return raw;
}

app.post("/api/whitelist", async (request, response) => {
  const name = typeof request.body?.name === "string" ? request.body.name.trim() : "";
  const displayName = readDisplayName(request.body?.displayName);
  if (!isValidPlayerName(name)) {
    response.status(400).json({ message: "마크 닉네임은 영문·숫자·_ 3~16자입니다." });
    return;
  }
  if (!displayName) {
    response.status(400).json({ message: "표시 이름을 16자 이하로 적어주세요." });
    return;
  }
  const added = await sendRcon(response, `whitelist add ${name}`);
  if (added === null) {
    return;
  }
  if (!/added|already/i.test(added)) {
    // Unknown account names come back as "That player does not exist".
    response.status(400).json({ message: added.trim() || "화이트리스트에 넣지 못했습니다." });
    return;
  }
  const named = await sendRcon(response, `pyundle name ${name} ${displayName}`);
  if (named === null) {
    return;
  }
  publishDashboardEvent("member.changed", { name });
  response.json({ ok: true, output: `${added.trim()}\n${named.trim()}` });
});

app.delete("/api/whitelist/:name", async (request, response) => {
  const name = request.params.name.trim();
  if (!isValidPlayerName(name)) {
    response.status(400).json({ message: "마크 닉네임은 영문·숫자·_ 3~16자입니다." });
    return;
  }
  const output = await sendRcon(response, `whitelist remove ${name}`);
  if (output !== null) {
    // Taking a name off the list does not send out someone who is on the server.
    if (listOnlinePlayers().some((player) => player.name.toLowerCase() === name.toLowerCase())
      && await sendRcon(response, `kick ${name} 화이트리스트에서 빠졌습니다.`) === null) {
      return;
    }
    publishDashboardEvent("member.changed", { name });
    response.json({ ok: true, output });
  }
});

app.put("/api/roster/:uuid/display-name", async (request, response) => {
  const entry = getRosterEntry(request.params.uuid);
  if (!entry) {
    response.status(404).json({ message: "플레이어를 찾을 수 없습니다." });
    return;
  }
  const displayName = readDisplayName(request.body?.displayName);
  if (displayName === null) {
    response.status(400).json({ message: "표시 이름은 16자 이하, 줄바꿈·색 코드 없이 적어주세요." });
    return;
  }
  const output = await sendRcon(response, `pyundle name ${entry.name} ${displayName.length === 0 ? "reset" : displayName}`);
  if (output !== null) {
    publishDashboardEvent("member.changed", { name: entry.name });
    response.json({ ok: true, output });
  }
});

app.post("/api/roster/:uuid/operator", async (request, response) => {
  const entry = getRosterEntry(request.params.uuid);
  if (!entry || typeof request.body?.operator !== "boolean") {
    response.status(400).json({ message: "operator(true/false)가 필요합니다." });
    return;
  }
  const output = await sendRcon(response, `${request.body.operator ? "op" : "deop"} ${entry.name}`);
  if (output !== null) {
    publishDashboardEvent("member.changed", { name: entry.name });
    response.json({ ok: true, output });
  }
});

// --- Dashboard, server, backups ---

app.get("/api/events/stream", (request, response) => {
  registerDashboardEventStream(request, response);
});

app.get("/api/dashboard", async (_request, response) => {
  const status = await readServerStatus();
  const roster = listRoster();
  const online = listOnlinePlayers().map((player) => {
    const entry = roster.find((candidate) => candidate.uuid === player.uuid);
    return { ...player, displayName: entry?.displayName ?? player.displayName };
  });
  const backups = await listBackups();
  response.json({
    status,
    onlineCount: online.length,
    memberCount: roster.filter((entry) => entry.whitelisted).length,
    online,
    latestBackup: backups.items[0] ?? null,
    logs: listServerLogs(undefined, 40)
  });
});

app.get("/api/events", async (_request, response) => {
  const { state, status } = await readEventStatus();
  const names = new Map(listRoster().map((entry) => [entry.name.toLowerCase(), entry.displayName ?? entry.name]));
  const shown = (people: string[]) => people.map((name) => names.get(name.toLowerCase()) ?? name);
  response.json({
    state,
    status: status && { ...status, arenas: status.arenas.map((arena) => ({ ...arena, people: shown(arena.people) })) },
    items: listEvents().map((item) => ({ ...item, people: shown(item.people) }))
  });
});

app.post("/api/events/actions/:action", async (request, response) => {
  const { action } = request.params;
  if (!isEventAction(action)) {
    response.status(404).json({ message: "없는 동작입니다." });
    return;
  }
  try {
    const result = await runEventAction(action);
    response.status(result.ok ? 200 : 409).json(result);
  } catch (error) {
    response.status(502).json({ message: error instanceof Error ? error.message : "RCON 오류" });
  }
});

app.get("/api/backups", async (_request, response) => {
  response.json(await listBackups());
});

app.post("/api/backups", async (_request, response) => {
  try {
    const result = await startBackup();
    response.status(result.started ? 202 : 409).json(result);
  } catch {
    response.status(500).json({ message: "백업을 시작하지 못했습니다." });
  }
});

app.delete("/api/backups/:kind/:file", async (request, response) => {
  const { kind, file } = request.params;
  if (!isDeletableBackup(kind, file)) {
    response.status(400).json({ message: "지울 수 없는 백업입니다." });
    return;
  }
  try {
    const result = await deleteBackup(kind, file, request.query.remote !== "0");
    response.status(result.deleted ? 200 : 409).json(result);
  } catch {
    response.status(500).json({ message: "백업을 지우지 못했습니다." });
  }
});

app.post("/api/server/commands", async (request, response) => {
  const command = typeof request.body?.command === "string" ? request.body.command.trim() : "";
  if (command.length === 0) {
    response.status(400).json({ message: "command is required" });
    return;
  }

  if (isRconConfigured()) {
    const output = await sendRcon(response, command);
    if (output !== null) {
      response.json({ ok: true, output });
    }
    return;
  }

  const requestId = randomUUID();
  queueServerAction("execute_command", { requestId, command });
  response.status(202).json({ ok: true, requestId });
});

app.get("/api/server/state", (_request, response) => {
  response.json(getServerState());
});

app.get("/api/server/logs", (request, response) => {
  const before = request.query.before === undefined
    ? undefined
    : Number(request.query.before);
  const limit = request.query.limit === undefined
    ? undefined
    : Number(request.query.limit);

  response.json(
    listServerLogs(
      Number.isInteger(before) ? before : undefined,
      Number.isInteger(limit) ? limit : undefined
    )
  );
});

app.post("/api/server/notice", (request, response) => {
  const message = typeof request.body?.message === "string" ? request.body.message.trim() : "";

  if (message.length === 0) {
    response.status(400).json({
      message: "message is required"
    });
    return;
  }

  queueServerAction("broadcast_notice", { message });
  response.json({ ok: true });
});

app.post("/api/server/difficulty", (request, response) => {
  const difficulty = typeof request.body?.difficulty === "string"
    ? request.body.difficulty.trim().toLowerCase()
    : "";

  if (!["peaceful", "easy", "normal", "hard"].includes(difficulty)) {
    response.status(400).json({
      message: "difficulty is invalid"
    });
    return;
  }

  queueServerAction("set_difficulty", {
    difficulty
  });
  setServerDifficulty(difficulty as ServerDifficulty);

  response.json({
    ok: true,
    state: getServerState()
  });
});

app.post("/api/server/gamerules/:key", (request, response) => {
  const key = request.params.key;
  const state = getServerState();

  if (unsupportedGamerules.has(key as never)) {
    response.status(400).json({
      message: "현재 Paper에서 지원하지 않는 항목입니다."
    });
    return;
  }

  if (booleanGameruleOrder.includes(key as never)) {
    const value = request.body?.value === true;
    queueServerAction("set_gamerule", { key, value });
    setBooleanGamerule(key as never, value);
    response.json({ ok: true, state: getServerState() });
    return;
  }

  if (integerGameruleOrder.includes(key as never)) {
    const value = Number(request.body?.value);
    if (!Number.isInteger(value) || value < 0) {
      response.status(400).json({
        message: "0 이상의 정수를 입력해야 합니다."
      });
      return;
    }

    queueServerAction("set_gamerule", { key, value });
    setIntegerGamerule(key as never, value);
    response.json({ ok: true, state: getServerState() });
    return;
  }

  response.status(404).json({
    message: "unknown gamerule"
  });
});

app.get("/api/achievements", (_request, response) => {
  response.json({
    summary: getAchievementSummary(),
    items: listAchievementRecords()
  });
});

app.get("/api/achievements/:id", (request, response) => {
  const detail = getAchievementDetailRecord(request.params.id);

  if (!detail) {
    response.status(404).json({
      message: "Achievement not found"
    });
    return;
  }

  response.json(detail);
});

// --- Plugin endpoints (localhost only, see the /api guard above) ---

app.get("/api/plugin/player-actions", (_request, response) => {
  // Player actions were used by the old code-based registration; nothing is queued now.
  response.json({ items: [] });
});

app.post("/api/plugin/player-events", (request, response) => {
  const type = typeof request.body?.type === "string" ? request.body.type.trim() : "";
  const uuid = typeof request.body?.uuid === "string" ? request.body.uuid.trim().toLowerCase() : "";
  const playerName = typeof request.body?.playerName === "string" ? request.body.playerName.trim() : "";
  if ((type !== "join" && type !== "quit") || uuid.length === 0) {
    response.status(400).json({ message: "type(join|quit) and uuid are required" });
    return;
  }
  if (type === "quit") {
    markPlayerLeft(uuid);
  }
  publishDashboardEvent(type === "join" ? "player.joined" : "player.left", { playerName, uuid });
  response.json({ ok: true });
});

app.post("/api/plugin/player-snapshot", (request, response) => {
  const items: unknown[] = Array.isArray(request.body?.items) ? request.body.items : [];
  const now = new Date().toISOString();
  const number = (value: unknown) => (typeof value === "number" && Number.isFinite(value) ? value : null);
  const players = items.flatMap((item): OnlinePlayer[] => {
    if (typeof item !== "object" || item === null) {
      return [];
    }
    const candidate = item as Record<string, unknown>;
    if (typeof candidate.uuid !== "string" || candidate.uuid.trim().length === 0) {
      return [];
    }
    const name = typeof candidate.nickname === "string" ? candidate.nickname.trim() : "";
    return [{
      uuid: candidate.uuid.trim().toLowerCase(),
      name,
      displayName: typeof candidate.playerName === "string" ? candidate.playerName.trim() : name,
      world: typeof candidate.world === "string" ? candidate.world : null,
      x: number(candidate.x),
      y: number(candidate.y),
      z: number(candidate.z),
      health: number(candidate.health),
      foodLevel: number(candidate.foodLevel),
      updatedAt: now
    }];
  });
  replaceOnlinePlayers(players);
  publishDashboardEvent("player.snapshot", { onlineCount: players.length });
  response.json({ ok: true });
});

app.get("/api/plugin/server-actions", (request, response) => {
  const limit = Number(request.query.limit ?? 50);

  response.json({
    items: pullPendingServerActions(Number.isNaN(limit) ? 50 : limit)
  });
});

app.post("/api/plugin/server-state", (request, response) => {
  const difficulty = typeof request.body?.difficulty === "string"
    ? request.body.difficulty.trim().toLowerCase()
    : "";
  const booleanGamerules = typeof request.body?.booleanGamerules === "object" && request.body.booleanGamerules !== null
    ? request.body.booleanGamerules as Record<string, unknown>
    : {};
  const integerGamerules = typeof request.body?.integerGamerules === "object" && request.body.integerGamerules !== null
    ? request.body.integerGamerules as Record<string, unknown>
    : {};

  if (!["peaceful", "easy", "normal", "hard"].includes(difficulty)) {
    response.status(400).json({
      message: "difficulty is invalid"
    });
    return;
  }

  replaceServerState({
    difficulty: difficulty as ServerDifficulty,
    booleanGamerules: Object.fromEntries(
      booleanGameruleOrder.map((key) => [key, booleanGamerules[key] === true])
    ) as ReturnType<typeof getServerState>["booleanGamerules"],
    integerGamerules: Object.fromEntries(
      integerGameruleOrder.map((key) => [key, Number(integerGamerules[key] ?? 0)])
    ) as ReturnType<typeof getServerState>["integerGamerules"]
  });

  response.json({
    ok: true
  });
});

app.post("/api/plugin/notices", (request, response) => {
  const message = typeof request.body?.message === "string" ? request.body.message.trim() : "";

  if (message.length === 0) {
    response.status(400).json({
      message: "message is required"
    });
    return;
  }

  publishNoticeBroadcast(message);
  response.json({ ok: true });
});

app.post("/api/plugin/command-results", (request, response) => {
  const requestId = typeof request.body?.requestId === "string" ? request.body.requestId.trim() : "";
  const command = typeof request.body?.command === "string" ? request.body.command.trim() : "";
  const success = request.body?.success === true;
  const message = typeof request.body?.message === "string" ? request.body.message.trim() : "";

  if (requestId.length === 0 || command.length === 0) {
    response.status(400).json({
      message: "requestId and command are required"
    });
    return;
  }

  publishDashboardEvent("server.command.executed", {
    requestId,
    command,
    success,
    message
  });

  response.json({ ok: true });
});

app.post("/api/plugin/achievements/updated", (request, response) => {
  const achievementId =
    typeof request.body?.achievementId === "string" ? request.body.achievementId.trim() : null;

  publishDashboardEvent("achievements.updated", {
    achievementId
  });

  response.json({ ok: true });
});

// HOST=127.0.0.1 on the production host: only the local reverse proxy reaches the backend.
const host = process.env.HOST ?? "0.0.0.0";
app.listen(port, host, () => {
  console.log(`pyundle-backend listening on ${host}:${port}`);
});

initializeServerLogWatcher();

process.on("SIGINT", () => {
  closeDatabase();
  process.exit(0);
});

process.on("SIGTERM", () => {
  closeDatabase();
  process.exit(0);
});
