import cors from "cors";
import { randomUUID } from "node:crypto";
import express from "express";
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
  getMemberAchievementOverview,
  getMemberStatisticsOverview,
  getAchievementSummary,
  listAchievementRecords,
  resetMemberAchievements
} from "./achievementRepository.js";
import { closeDatabase } from "./db.js";
import { publishDashboardEvent, registerDashboardEventStream } from "./liveEvents.js";
import {
  buildMemberSummary,
  createMember,
  deleteAuthCode,
  getMemberDetailById,
  getMemberById,
  getRegisteredMemberByXuid,
  listRegisteredMembers,
  listMembersWithPresence,
  unregisterMember,
  updateMemberAdmin,
  updateMemberLastKnownNickname,
  updateMemberLastKnownLocation,
  verifyAuthCodeAndRegister
} from "./memberRepository.js";
import {
  replaceOnlinePlayerSessions,
  registerOnlinePlayerSession,
  unregisterOnlinePlayerSession
} from "./minecraftStatus.js";
import {
  booleanGameruleOrder,
  integerGameruleOrder,
  unsupportedGamerules
} from "./serverConfig.js";
import {
  pullPendingPlayerActions,
  queueKickPlayerAction,
  queueSyncAdminPlayerAction
} from "./playerActionRepository.js";
import { pullPendingServerActions, queueServerAction } from "./serverActionRepository.js";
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
import { readSystemStatus } from "./systemStatus.js";
import { isRconConfigured, runRconCommand, stripColorCodes } from "./rcon.js";
import {
  getRosterEntry,
  isValidPlayerName,
  listRoster,
  listRosterAchievements,
  readPlayerStats
} from "./rosterRepository.js";

const app = express();
const port = Number(process.env.PORT ?? 19135);
const unregisterKickReason = "관리자에 의해 등록 해제되었습니다.";

app.use(cors({
  origin: true,
  credentials: true
}));
app.use(express.json());
// Caddy on the same host is the only proxy; trust it for the client address.
app.set("trust proxy", "loopback");

const LOGIN_WINDOW_MS = 15 * 60 * 1000;
const LOGIN_MAX_FAILURES = 10;
const loginFailures = new Map<string, { count: number; since: number }>();

function loginBlocked(ip: string) {
  const entry = loginFailures.get(ip);
  if (!entry || Date.now() - entry.since > LOGIN_WINDOW_MS) {
    loginFailures.delete(ip);
    return false;
  }
  return entry.count >= LOGIN_MAX_FAILURES;
}

function recordLoginFailure(ip: string) {
  const entry = loginFailures.get(ip);
  if (!entry || Date.now() - entry.since > LOGIN_WINDOW_MS) {
    loginFailures.set(ip, { count: 1, since: Date.now() });
  } else {
    entry.count += 1;
  }
}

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
  if (loginBlocked(clientIp)) {
    response.status(429).json({
      message: "로그인 시도가 너무 많습니다. 15분 뒤에 다시 시도해주세요."
    });
    return;
  }

  if (!authenticateAdminPassword(password)) {
    recordLoginFailure(clientIp);
    response.status(401).json({
      message: "비밀번호가 올바르지 않습니다."
    });
    return;
  }

  writeAdminSession(response, createAdminSessionToken());
  response.json({
    ok: true
  });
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

app.get("/api/roster", (_request, response) => {
  response.json({ items: listRoster() });
});

app.get("/api/roster/:uuid", (request, response) => {
  const entry = getRosterEntry(request.params.uuid);
  if (!entry) {
    response.status(404).json({ message: "플레이어를 찾을 수 없습니다." });
    return;
  }
  response.json({ ...entry, stats: readPlayerStats(entry.uuid) });
});

app.get("/api/roster/:uuid/achievements", (request, response) => {
  const entry = getRosterEntry(request.params.uuid);
  if (!entry) {
    response.status(404).json({ message: "플레이어를 찾을 수 없습니다." });
    return;
  }
  response.json({ player: entry, ...listRosterAchievements(entry.uuid) });
});

app.get("/api/ranking", (_request, response) => {
  const items = listRoster()
    .filter((entry) => entry.whitelisted || entry.score > 0)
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

app.post("/api/whitelist", async (request, response) => {
  const name = typeof request.body?.name === "string" ? request.body.name.trim() : "";
  if (!isValidPlayerName(name)) {
    response.status(400).json({ message: "마크 닉네임은 영문·숫자·_ 3~16자입니다." });
    return;
  }
  const output = await sendRcon(response, `whitelist add ${name}`);
  if (output !== null) {
    response.json({ ok: true, output });
  }
});

app.delete("/api/whitelist/:name", async (request, response) => {
  const name = request.params.name.trim();
  if (!isValidPlayerName(name)) {
    response.status(400).json({ message: "마크 닉네임은 영문·숫자·_ 3~16자입니다." });
    return;
  }
  const output = await sendRcon(response, `whitelist remove ${name}`);
  if (output !== null) {
    response.json({ ok: true, output });
  }
});

app.put("/api/roster/:uuid/display-name", async (request, response) => {
  const entry = getRosterEntry(request.params.uuid);
  if (!entry) {
    response.status(404).json({ message: "플레이어를 찾을 수 없습니다." });
    return;
  }
  const raw = typeof request.body?.displayName === "string" ? request.body.displayName.trim() : "";
  // Empty resets to the Minecraft name. Control characters would break the console command.
  if (raw.length > 16 || /[\u0000-\u001f\u007f\u00a7]/.test(raw) || raw.toLowerCase() === "reset") {
    response.status(400).json({ message: "표시 이름은 16자 이하, 줄바꿈·색 코드 없이 적어주세요." });
    return;
  }
  const output = await sendRcon(response, `pyundle name ${entry.name} ${raw.length === 0 ? "reset" : raw}`);
  if (output !== null) {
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
    response.json({ ok: true, output });
  }
});

app.get("/api/members/summary", async (_request, response) => {
  response.json(await buildMemberSummary());
});

app.get("/api/members", async (_request, response) => {
  response.json({
    items: await listMembersWithPresence(),
    summary: await buildMemberSummary()
  });
});

app.get("/api/events/stream", (request, response) => {
  registerDashboardEventStream(request, response);
});

app.get("/api/members/:id", async (request, response) => {
  const member = await getMemberDetailById(Number(request.params.id));

  if (!member) {
    response.status(404).json({
      message: "Member not found"
    });
    return;
  }

  response.json(member);
});

app.get("/api/members/:id/achievements", (request, response) => {
  const overview = getMemberAchievementOverview(Number(request.params.id));

  if (!overview) {
    response.status(404).json({
      message: "Member achievements not found"
    });
    return;
  }

  response.json(overview);
});

app.get("/api/members/:id/statistics", (request, response) => {
  const overview = getMemberStatisticsOverview(Number(request.params.id));

  if (!overview) {
    response.status(404).json({
      message: "Member statistics not found"
    });
    return;
  }

  response.json(overview);
});

app.post("/api/members/:id/achievements/reset", (request, response) => {
  try {
    const overview = resetMemberAchievements(Number(request.params.id));

    if (!overview) {
      response.status(404).json({
        message: "Member achievements not found"
      });
      return;
    }

    publishDashboardEvent("achievements.updated", {
      achievementId: null
    });

    response.json(overview);
  } catch (error) {
    response.status(500).json({
      message: error instanceof Error ? error.message : "업적 초기화에 실패했습니다."
    });
  }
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

app.post("/api/server/commands", async (request, response) => {
  const command = typeof request.body?.command === "string"
    ? request.body.command.trim()
    : "";

  if (command.length === 0) {
    response.status(400).json({
      message: "command is required"
    });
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
  queueServerAction("execute_command", {
    requestId,
    command
  });

  response.status(202).json({
    ok: true,
    requestId
  });
});

app.get("/api/system/status", async (_request, response) => {
  try {
    response.json(await readSystemStatus());
  } catch (error) {
    response.status(500).json({
      message: error instanceof Error ? error.message : "Failed to read system status"
    });
  }
});

app.get("/api/achievements/summary", (_request, response) => {
  response.json(getAchievementSummary());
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

app.get("/api/plugin/auth-status/:xuid", (request, response) => {
  const member = getRegisteredMemberByXuid(request.params.xuid);

  response.json({
    registered: member !== null,
    playerName: member?.playerName ?? null,
    isAdmin: member?.isAdmin ?? false
  });
});

app.get("/api/plugin/members/registered", (_request, response) => {
  response.json({
    items: listRegisteredMembers()
  });
});

app.get("/api/plugin/members/summary", async (_request, response) => {
  response.json(await buildMemberSummary());
});

app.post("/api/plugin/auth-verify", (request, response) => {
  const xuid = typeof request.body?.xuid === "string" ? request.body.xuid.trim() : "";
  const authCode =
    typeof request.body?.authCode === "string" ? request.body.authCode.trim() : "";

  if (xuid.length === 0 || authCode.length === 0) {
    response.status(400).json({
      message: "xuid and authCode are required"
    });
    return;
  }

  const result = verifyAuthCodeAndRegister(xuid, authCode);

  if (result.status === "invalid_code") {
    response.status(400).json({
      status: result.status,
      playerName: null,
      message: "인증 코드가 틀렸습니다.",
      isAdmin: false
    });
    return;
  }

  if (result.status === "conflict") {
    response.status(409).json({
      status: result.status,
      playerName: null,
      message: "이미 다른 멤버에 연결된 계정입니다.",
      isAdmin: false
    });
    return;
  }

  if (result.status === "registered" && result.member) {
    publishDashboardEvent("member.registered", {
      memberId: result.member.id,
      playerName: result.member.playerName
    });
  }

  response.json({
    status: result.status,
    playerName: result.member?.playerName ?? null,
    isAdmin: result.member?.isAdmin ?? false
  });
});

app.post("/api/plugin/player-events", async (request, response) => {
  const type = typeof request.body?.type === "string" ? request.body.type.trim() : "";
  const playerName =
    typeof request.body?.playerName === "string" ? request.body.playerName.trim() : "";
  const xuid = typeof request.body?.xuid === "string" ? request.body.xuid.trim() : null;
  const nickname =
    typeof request.body?.nickname === "string" ? request.body.nickname.trim() : null;

  if ((type !== "join" && type !== "quit") || playerName.length === 0) {
    response.status(400).json({
      message: "type(join|quit) and playerName are required"
    });
    return;
  }

  if (type === "join") {
    updateMemberLastKnownNickname(xuid, playerName, nickname);
    await registerOnlinePlayerSession(playerName, xuid);
    publishDashboardEvent("player.joined", { playerName });
  } else {
    await unregisterOnlinePlayerSession(playerName, xuid);
    publishDashboardEvent("player.left", { playerName });
  }

  response.json({
    ok: true
  });
});

app.get("/api/plugin/player-actions", (request, response) => {
  const limit = Number(request.query.limit ?? 50);

  response.json({
    items: pullPendingPlayerActions(Number.isNaN(limit) ? 50 : limit)
  });
});

app.get("/api/plugin/server-actions", (request, response) => {
  const limit = Number(request.query.limit ?? 50);

  response.json({
    items: pullPendingServerActions(Number.isNaN(limit) ? 50 : limit)
  });
});

app.post("/api/plugin/player-snapshot", async (request, response) => {
  const items = Array.isArray(request.body?.items) ? request.body.items : [];
  const sessions = items.flatMap((item: unknown) => {
    if (typeof item !== "object" || item === null) {
      return [];
    }

    const candidate = item as {
      playerName?: unknown;
      xuid?: unknown;
      nickname?: unknown;
      world?: unknown;
      x?: unknown;
      y?: unknown;
      z?: unknown;
      health?: unknown;
      foodLevel?: unknown;
    };
    if (typeof candidate.playerName !== "string" || candidate.playerName.trim().length === 0) {
      return [];
    }

    if (
      typeof candidate.xuid !== "string" &&
      candidate.xuid !== null &&
      typeof candidate.xuid !== "undefined"
    ) {
      return [];
    }

    return [{
      playerName: candidate.playerName.trim(),
      xuid: typeof candidate.xuid === "string" ? candidate.xuid.trim() : null,
      nickname: typeof candidate.nickname === "string" ? candidate.nickname.trim() : null,
      world: typeof candidate.world === "string" ? candidate.world.trim() : null,
      x: typeof candidate.x === "number" ? candidate.x : null,
      y: typeof candidate.y === "number" ? candidate.y : null,
      z: typeof candidate.z === "number" ? candidate.z : null,
      health: typeof candidate.health === "number" ? candidate.health : null,
      foodLevel: typeof candidate.foodLevel === "number" ? candidate.foodLevel : null
    }];
  });

  sessions.forEach((session: {
    playerName: string;
    xuid: string | null;
    nickname: string | null;
    world?: string | null;
    x?: number | null;
    y?: number | null;
    z?: number | null;
  }) => {
    updateMemberLastKnownNickname(session.xuid, session.playerName, session.nickname);
    updateMemberLastKnownLocation(session.xuid, session.playerName, {
      world: session.world ?? null,
      x: session.x ?? null,
      y: session.y ?? null,
      z: session.z ?? null
    });
  });
  await replaceOnlinePlayerSessions(sessions);
  publishDashboardEvent("player.snapshot", {
    totalOnlineMembers: sessions.length
  });

  response.json({
    ok: true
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

app.post("/api/members", async (request, response) => {
  const playerName =
    typeof request.body?.playerName === "string" ? request.body.playerName.trim() : "";

  if (playerName.length === 0) {
    response.status(400).json({
      message: "playerName is required"
    });
    return;
  }

  try {
    const member = createMember(playerName);
    publishDashboardEvent("member.created", {
      memberId: member.id,
      playerName: member.playerName
    });

    response.status(201).json({
      item: member,
      summary: await buildMemberSummary()
    });
  } catch (error) {
    const message = error instanceof Error ? error.message : "Failed to create member";

    if (message.includes("UNIQUE")) {
      response.status(409).json({
        message: "이미 존재하는 플레이어 이름입니다."
      });
      return;
    }

    response.status(500).json({ message });
  }
});

app.post("/api/members/:id/unregister", async (request, response) => {
  const memberId = Number(request.params.id);
  const member = getMemberById(memberId);

  if (!member) {
    response.status(404).json({
      message: "Member not found"
    });
    return;
  }

  if (!member.isRegistered) {
    response.status(400).json({
      message: "이미 미등록 상태입니다."
    });
    return;
  }

  if (member.xuid || member.playerName) {
    queueKickPlayerAction(member.xuid, member.playerName, unregisterKickReason);
  }

  const deletedId = unregisterMember(memberId);
  publishDashboardEvent("member.deleted", {
    memberId,
    playerName: member.playerName
  });

  response.json({
    deletedId,
    summary: await buildMemberSummary()
  });
});

app.delete("/api/members/:id/auth-code", async (request, response) => {
  const memberId = Number(request.params.id);
  const member = getMemberById(memberId);

  if (!member) {
    response.status(404).json({
      message: "Member not found"
    });
    return;
  }

  if (member.isRegistered) {
    response.status(400).json({
      message: "등록된 유저의 인증 코드는 삭제할 수 없습니다."
    });
    return;
  }

  const deletedId = deleteAuthCode(memberId);
  publishDashboardEvent("member.deleted", {
    memberId,
    playerName: member.playerName
  });

  response.json({
    deletedId,
    summary: await buildMemberSummary()
  });
});

app.post("/api/members/:id/admin", async (request, response) => {
  const memberId = Number(request.params.id);
  const member = getMemberById(memberId);
  const isAdmin = request.body?.isAdmin === true;

  if (!member) {
    response.status(404).json({
      message: "Member not found"
    });
    return;
  }

  if (!member.isRegistered) {
    response.status(400).json({
      message: "등록된 멤버에게만 관리자 권한을 부여할 수 있습니다."
    });
    return;
  }

  const updatedMember = updateMemberAdmin(memberId, isAdmin);
  if (!updatedMember) {
    response.status(500).json({
      message: "관리자 권한을 갱신하지 못했습니다."
    });
    return;
  }

  queueSyncAdminPlayerAction(updatedMember.xuid, updatedMember.playerName, isAdmin);
  publishDashboardEvent("member.admin.updated", {
    memberId: updatedMember.id,
    isAdmin
  });

  response.json({
    item: updatedMember,
    summary: await buildMemberSummary()
  });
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
