import { randomInt } from "node:crypto";
import { db, type MemberRow } from "./db.js";
import { getMemberLastJoinedAt, getRegisteredMemberScoreMap } from "./achievementRepository.js";
import { getInitialSpawnLocation } from "./initialSpawnRepository.js";
import {
  fetchOnlineMemberCounts,
  fetchOnlinePresence,
  findOnlinePlayerState
} from "./minecraftStatus.js";
import type { MemberDetail, MemberRecord, MemberSummary } from "./types.js";

function resolveStoredLocation(row: MemberRow) {
  return row.last_world !== null &&
    row.last_x !== null &&
    row.last_y !== null &&
    row.last_z !== null
    ? {
        world: row.last_world,
        x: row.last_x,
        y: row.last_y,
        z: row.last_z
      }
    : null;
}

function mapMember(row: MemberRow, isOnline = false): MemberRecord {
  return {
    id: row.id,
    playerName: row.player_name,
    commandTarget: row.last_known_nickname ?? row.player_name,
    xuid: row.xuid,
    isRegistered: row.is_registered === 1,
    isAdmin: row.is_admin === 1,
    isOnline,
    score: 0,
    scoreRank: null,
    currentLocation: resolveStoredLocation(row),
    authCode: row.auth_code,
    createdAt: row.created_at,
    updatedAt: row.updated_at,
    registeredAt: row.registered_at,
    lastJoinedAt: null
  };
}

function generateAuthCode() {
  while (true) {
    const candidate = `${randomInt(0, 1_000_000)}`.padStart(6, "0");
    const existing = db
      .prepare("SELECT id FROM members WHERE auth_code = ?")
      .get(candidate) as { id: number } | undefined;

    if (!existing) {
      return candidate;
    }
  }
}

export function listMembers() {
  const rows = db.prepare(`
    SELECT
      id,
      player_name,
      xuid,
      last_known_nickname,
      last_world,
      last_x,
      last_y,
      last_z,
      is_registered,
      is_admin,
      auth_code,
      created_at,
      updated_at,
      registered_at
    FROM members
    ORDER BY is_registered DESC, updated_at DESC, id DESC
  `).all() as MemberRow[];

  return rows.map((row) => mapMember(row));
}

export function listRegisteredMembers() {
  return listMembers()
    .filter((member) => member.isRegistered)
    .map((member) => ({
      playerName: member.playerName,
      xuid: member.xuid
    }));
}

export async function listMembersWithPresence() {
  const members = listMembers();
  const scoreMap = getRegisteredMemberScoreMap();
  const scoreRankMap = new Map<string, number>();
  Array.from(scoreMap.entries())
    .filter(([, score]) => score > 0)
    .sort((left, right) => right[1] - left[1])
    .forEach(([playerKey], index) => {
      scoreRankMap.set(playerKey, index + 1);
    });
  await fetchOnlinePresence();

  return members.map((member) => {
    const onlineState = findOnlinePlayerState(member.playerName, member.xuid);

    return {
      ...member,
      commandTarget: onlineState?.nickname ?? member.commandTarget,
      isOnline: onlineState !== null,
      score: member.xuid ? (scoreMap.get(member.xuid) ?? 0) : 0,
      scoreRank: member.xuid ? (scoreRankMap.get(member.xuid) ?? null) : null,
      lastJoinedAt: getMemberLastJoinedAt(member.xuid),
      currentLocation:
        onlineState &&
        onlineState.world !== null &&
        onlineState.x !== null &&
        onlineState.y !== null &&
        onlineState.z !== null
          ? {
              world: onlineState.world,
              x: onlineState.x,
              y: onlineState.y,
              z: onlineState.z
            }
          : member.currentLocation
    };
  });
}

export function getMemberById(id: number) {
  const row = db.prepare(`
    SELECT
      id,
      player_name,
      xuid,
      last_known_nickname,
      last_world,
      last_x,
      last_y,
      last_z,
      is_registered,
      is_admin,
      auth_code,
      created_at,
      updated_at,
      registered_at
    FROM members
    WHERE id = ?
  `).get(id) as MemberRow | undefined;

  return row ? mapMember(row) : null;
}

export async function getMemberDetailById(id: number): Promise<MemberDetail | null> {
  const member = getMemberById(id);
  if (!member) {
    return null;
  }

  const scoreMap = getRegisteredMemberScoreMap();
  const scoreRankMap = new Map<string, number>();
  Array.from(scoreMap.entries())
    .filter(([, score]) => score > 0)
    .sort((left, right) => right[1] - left[1])
    .forEach(([playerKey], index) => {
      scoreRankMap.set(playerKey, index + 1);
    });
  const onlineState = findOnlinePlayerState(member.playerName, member.xuid);
  const currentLocation =
    onlineState &&
    onlineState.world !== null &&
    onlineState.x !== null &&
    onlineState.y !== null &&
    onlineState.z !== null
      ? {
          world: onlineState.world,
          x: onlineState.x,
          y: onlineState.y,
          z: onlineState.z
        }
      : member.currentLocation;

  return {
    ...member,
    commandTarget: onlineState?.nickname ?? member.commandTarget,
    isOnline: onlineState !== null,
    score: member.xuid ? (scoreMap.get(member.xuid) ?? 0) : 0,
    scoreRank: member.xuid ? (scoreRankMap.get(member.xuid) ?? null) : null,
    nickname: onlineState?.nickname ?? member.commandTarget ?? null,
    health: onlineState?.health ?? null,
    foodLevel: onlineState?.foodLevel ?? null,
    currentLocation,
    lastJoinedAt: getMemberLastJoinedAt(member.xuid),
    initialSpawnLocation: getInitialSpawnLocation(member.xuid)
  };
}

export function getRegisteredMemberByXuid(xuid: string) {
  const row = db.prepare(`
    SELECT
      id,
      player_name,
      xuid,
      last_known_nickname,
      last_world,
      last_x,
      last_y,
      last_z,
      is_registered,
      is_admin,
      auth_code,
      created_at,
      updated_at,
      registered_at
    FROM members
    WHERE xuid = ? AND is_registered = 1
  `).get(xuid) as MemberRow | undefined;

  return row ? mapMember(row) : null;
}

export function verifyAuthCodeAndRegister(xuid: string, authCode: string) {
  const existingRegisteredMember = getRegisteredMemberByXuid(xuid);
  if (existingRegisteredMember) {
    return {
      status: "already_registered" as const,
      member: existingRegisteredMember
    };
  }

  const pendingRow = db.prepare(`
    SELECT
      id,
      player_name,
      xuid,
      last_known_nickname,
      last_world,
      last_x,
      last_y,
      last_z,
      is_registered,
      is_admin,
      auth_code,
      created_at,
      updated_at,
      registered_at
    FROM members
    WHERE auth_code = ? AND is_registered = 0
  `).get(authCode) as MemberRow | undefined;

  if (!pendingRow) {
    return {
      status: "invalid_code" as const,
      member: null
    };
  }

  const now = new Date().toISOString();

  try {
    db.prepare(`
      UPDATE members
      SET
        xuid = ?,
        is_registered = 1,
        auth_code = NULL,
        updated_at = ?,
        registered_at = ?
      WHERE id = ?
    `).run(xuid, now, now, pendingRow.id);
  } catch (error) {
    const message = error instanceof Error ? error.message : "Failed to register member";

    if (message.includes("UNIQUE")) {
      return {
        status: "conflict" as const,
        member: null
      };
    }

    throw error;
  }

  return {
    status: "registered" as const,
    member: getMemberById(pendingRow.id)
  };
}

export async function buildMemberSummary(): Promise<MemberSummary> {
  const members = listMembers();
  const onlineCounts = await fetchOnlineMemberCounts(
    members
      .filter((member) => member.isRegistered)
      .map((member) => ({ playerName: member.playerName, xuid: member.xuid }))
  );
  const row = db.prepare(`
    SELECT
      COUNT(*) AS total_members,
      SUM(CASE WHEN is_registered = 1 THEN 1 ELSE 0 END) AS registered_members,
      SUM(CASE WHEN is_registered = 0 THEN 1 ELSE 0 END) AS unregistered_members,
      SUM(CASE WHEN auth_code IS NOT NULL THEN 1 ELSE 0 END) AS code_pending_members
    FROM members
  `).get() as {
    total_members: number;
    registered_members: number | null;
    unregistered_members: number | null;
    code_pending_members: number | null;
  };

  return {
    totalMembers: row.total_members,
    registeredMembers: row.registered_members ?? 0,
    unregisteredMembers: row.unregistered_members ?? 0,
    codePendingMembers: row.code_pending_members ?? 0,
    onlineMembers: onlineCounts.registeredOnlineMembers,
    totalOnlineMembers: onlineCounts.totalOnlineMembers
  };
}

export function createMember(playerName: string) {
  const now = new Date().toISOString();
  const authCode = generateAuthCode();

  db.prepare(`
    INSERT INTO members (
      player_name,
      xuid,
      last_known_nickname,
      last_world,
      last_x,
      last_y,
      last_z,
      is_registered,
      is_admin,
      auth_code,
      created_at,
      updated_at,
      registered_at
    ) VALUES (?, NULL, NULL, NULL, NULL, NULL, NULL, 0, 0, ?, ?, ?, NULL)
  `).run(playerName, authCode, now, now);

  const row = db.prepare(`
    SELECT
      id,
      player_name,
      xuid,
      last_known_nickname,
      last_world,
      last_x,
      last_y,
      last_z,
      is_registered,
      is_admin,
      auth_code,
      created_at,
      updated_at,
      registered_at
    FROM members
    WHERE player_name = ?
  `).get(playerName) as MemberRow;

  return mapMember(row);
}

export function unregisterMember(id: number) {
  db.prepare("DELETE FROM members WHERE id = ?").run(id);

  return id;
}

export function deleteAuthCode(id: number) {
  db.prepare("DELETE FROM members WHERE id = ?").run(id);

  return id;
}

export function updateMemberAdmin(id: number, isAdmin: boolean) {
  const now = new Date().toISOString();

  db.prepare(`
    UPDATE members
    SET
      is_admin = ?,
      updated_at = ?
    WHERE id = ?
  `).run(isAdmin ? 1 : 0, now, id);

  return getMemberById(id);
}

export function updateMemberLastKnownNickname(xuid: string | null, playerName: string, nickname: string | null) {
  const normalizedNickname = nickname?.trim() ? nickname.trim() : null;
  const now = new Date().toISOString();

  if (xuid && xuid.trim().length > 0) {
    db.prepare(`
      UPDATE members
      SET
        last_known_nickname = COALESCE(?, last_known_nickname),
        updated_at = ?
      WHERE xuid = ?
    `).run(normalizedNickname, now, xuid.trim());
    return;
  }

  db.prepare(`
    UPDATE members
    SET
      last_known_nickname = COALESCE(?, last_known_nickname),
      updated_at = ?
    WHERE lower(player_name) = lower(?)
  `).run(normalizedNickname, now, playerName.trim());
}

export function updateMemberLastKnownLocation(
  xuid: string | null,
  playerName: string,
  location: { world: string | null; x: number | null; y: number | null; z: number | null }
) {
  const now = new Date().toISOString();

  if (
    location.world === null ||
    location.x === null ||
    location.y === null ||
    location.z === null
  ) {
    return;
  }

  if (xuid && xuid.trim().length > 0) {
    db.prepare(`
      UPDATE members
      SET
        last_world = ?,
        last_x = ?,
        last_y = ?,
        last_z = ?,
        updated_at = ?
      WHERE xuid = ?
    `).run(location.world, location.x, location.y, location.z, now, xuid.trim());
    return;
  }

  db.prepare(`
    UPDATE members
    SET
      last_world = ?,
      last_x = ?,
      last_y = ?,
      last_z = ?,
      updated_at = ?
    WHERE lower(player_name) = lower(?)
  `).run(location.world, location.x, location.y, location.z, now, playerName.trim());
}
