import { existsSync } from "node:fs";
import { DatabaseSync } from "node:sqlite";
import { db } from "./db.js";
import { getAchievementDefinitionMap, getAchievementDefinitions } from "./achievementDefinitions.js";
import type {
  AchievementDetailRecord,
  AchievementListRecord,
  AchievementSummary,
  MemberAchievementOverview,
  MemberStatisticsCategory,
  MemberStatisticsOverview
} from "./types.js";

type RegisteredMemberRow = {
  id: number;
  player_name: string;
  xuid: string | null;
};

type UnlockRow = {
  achievement_id: string;
  player_key: string;
  player_name: string;
  awarded_points: number;
  first_unlock: number;
  unlocked_at: string;
};

const achievementDbPath =
  process.env.ACHIEVEMENT_DB_PATH
  ?? `${process.env.MINECRAFT_DATA_PATH ?? "/minecraft-data"}/plugins/PyundleKit/achievements.sqlite3`;

function withAchievementDatabase<T>(handler: (database: DatabaseSync) => T) {
  if (!existsSync(achievementDbPath)) {
    return null;
  }

  const database = new DatabaseSync(achievementDbPath, {
    readOnly: true
  });

  try {
    return handler(database);
  } finally {
    database.close();
  }
}

function withWritableAchievementDatabase<T>(handler: (database: DatabaseSync) => T) {
  if (!existsSync(achievementDbPath)) {
    return null;
  }

  const database = new DatabaseSync(achievementDbPath);

  try {
    return handler(database);
  } finally {
    database.close();
  }
}

function getRegisteredMembers() {
  const rows = db.prepare(`
    SELECT id, player_name, xuid
    FROM members
    WHERE is_registered = 1
    ORDER BY player_name COLLATE NOCASE ASC
  `).all() as RegisteredMemberRow[];

  const byPlayerKey = new Map<string, { memberId: number; playerName: string }>();
  for (const row of rows) {
    if (row.xuid) {
      byPlayerKey.set(row.xuid, {
        memberId: row.id,
        playerName: row.player_name
      });
    }
  }

  return {
    total: rows.length,
    byPlayerKey
  };
}

function getRegisteredUnlockRows() {
  const { byPlayerKey } = getRegisteredMembers();
  const rows = withAchievementDatabase((database) =>
    database.prepare(`
      SELECT achievement_id, player_key, player_name, awarded_points, first_unlock, unlocked_at
      FROM achievement_unlocks
      WHERE achievement_id <> 'all_achievements'
      ORDER BY unlocked_at ASC, achievement_id ASC
    `).all() as UnlockRow[]
  ) ?? [];

  return rows.filter((row) => byPlayerKey.has(row.player_key));
}

export function getAchievementSummary(): AchievementSummary {
  const definitions = getAchievementDefinitions();
  const unlockRows = getRegisteredUnlockRows();
  const clearedIds = new Set(unlockRows.map((row) => row.achievement_id));
  const unlockedAchievements = definitions.filter((definition) => clearedIds.has(definition.id)).length;

  return {
    unlockedAchievements,
    totalAchievements: definitions.length,
    completionRate: definitions.length === 0 ? 0 : (unlockedAchievements / definitions.length) * 100
  };
}

export function getRegisteredMemberScoreMap(): Map<string, number> {
  const rows = withAchievementDatabase((database) =>
    database.prepare(`
      SELECT player_key, stat_value
      FROM player_stats
      WHERE stat_key = 'score'
    `).all() as Array<{ player_key: string; stat_value: number }>
  ) ?? [];

  const scores = new Map<string, number>();
  for (const row of rows) {
    scores.set(row.player_key, Number(row.stat_value ?? 0));
  }

  return scores;
}

export function listAchievementRecords(): AchievementListRecord[] {
  const definitions = getAchievementDefinitions();
  const definitionMap = getAchievementDefinitionMap();
  const { total, byPlayerKey } = getRegisteredMembers();
  const unlockRows = getRegisteredUnlockRows();

  const clearCounts = new Map<string, number>();
  for (const row of unlockRows) {
    clearCounts.set(row.achievement_id, (clearCounts.get(row.achievement_id) ?? 0) + 1);
  }

  return definitions
    .map((definition) => {
      const clearCount = clearCounts.get(definition.id) ?? 0;
      return {
        id: definition.id,
        name: definition.name,
        description: definition.description,
        points: definition.points,
        clearCount,
        totalRegisteredMembers: total,
        clearRate: total === 0 ? 0 : (clearCount / total) * 100,
        order: definition.order
      };
    })
    .sort((left, right) => {
      if (right.clearRate !== left.clearRate) {
        return right.clearRate - left.clearRate;
      }

      const leftDef = definitionMap.get(left.id);
      const rightDef = definitionMap.get(right.id);
      return (leftDef?.order ?? 0) - (rightDef?.order ?? 0);
    });
}

export function getAchievementDetailRecord(achievementId: string): AchievementDetailRecord | null {
  const definitions = getAchievementDefinitions();
  const definition = definitions.find((candidate) => candidate.id === achievementId);
  if (!definition) {
    return null;
  }

  const { total, byPlayerKey } = getRegisteredMembers();
  const clearers = getRegisteredUnlockRows()
    .filter((row) => row.achievement_id === achievementId)
    .map((row) => ({
      memberId: byPlayerKey.get(row.player_key)?.memberId ?? null,
      playerName: byPlayerKey.get(row.player_key)?.playerName ?? row.player_name,
      unlockedAt: row.unlocked_at,
      isFirst: row.first_unlock === 1,
      awardedPoints: row.awarded_points
    }))
    .sort((left, right) => left.unlockedAt.localeCompare(right.unlockedAt));

  return {
    id: definition.id,
    name: definition.name,
    description: definition.description,
    points: definition.points,
    clearCount: clearers.length,
    totalRegisteredMembers: total,
    clearRate: total === 0 ? 0 : (clearers.length / total) * 100,
    clearers
  };
}

export function getMemberAchievementOverview(memberId: number): MemberAchievementOverview | null {
  const member = db.prepare(`
    SELECT id, player_name, xuid, is_registered
    FROM members
    WHERE id = ?
  `).get(memberId) as
    | { id: number; player_name: string; xuid: string | null; is_registered: number }
    | undefined;

  if (!member || member.is_registered !== 1 || !member.xuid) {
    return null;
  }

  const definitionMap = getAchievementDefinitionMap();
  const definitions = getAchievementDefinitions();
  const items = getRegisteredUnlockRows()
    .filter((row) => row.player_key === member.xuid)
    .map((row) => ({
      achievementId: row.achievement_id,
      achievementName: definitionMap.get(row.achievement_id)?.name ?? row.achievement_id,
      unlockedAt: row.unlocked_at,
      isFirst: row.first_unlock === 1
    }))
    .sort((left, right) => right.unlockedAt.localeCompare(left.unlockedAt));

  return {
    memberId: member.id,
    memberName: member.player_name,
    summary: {
      unlockedAchievements: items.length,
      totalAchievements: definitions.length,
      completionRate: definitions.length === 0 ? 0 : (items.length / definitions.length) * 100
    },
    items
  };
}

function countMarkerStats(stats: Map<string, number>, prefix: string) {
  let count = 0;

  for (const [key, value] of stats.entries()) {
    if (key.startsWith(prefix) && value > 0) {
      count++;
    }
  }

  return count;
}

export function getMemberStatisticsOverview(memberId: number): MemberStatisticsOverview | null {
  const member = db.prepare(`
    SELECT id, player_name, xuid, is_registered
    FROM members
    WHERE id = ?
  `).get(memberId) as
    | { id: number; player_name: string; xuid: string | null; is_registered: number }
    | undefined;

  if (!member || member.is_registered !== 1 || !member.xuid) {
    return null;
  }

  const definitions = getAchievementDefinitions();
  const unlockRows = withAchievementDatabase((database) =>
    database.prepare(`
      SELECT achievement_id, awarded_points
      FROM achievement_unlocks
      WHERE player_key = ?
        AND achievement_id <> 'all_achievements'
    `).all(member.xuid) as Array<{ achievement_id: string; awarded_points: number }>
  ) ?? [];
  const statsRows = withAchievementDatabase((database) =>
    database.prepare(`
      SELECT stat_key, stat_value
      FROM player_stats
      WHERE player_key = ?
    `).all(member.xuid) as Array<{ stat_key: string; stat_value: number }>
  ) ?? [];

  const stats = new Map<string, number>();
  for (const row of statsRows) {
    stats.set(row.stat_key, Number(row.stat_value ?? 0));
  }

  const totalScore = stats.get("score") ?? 0;
  const achievementScore = unlockRows.reduce((sum, row) => sum + Number(row.awarded_points ?? 0), 0);
  const unlockedAchievements = unlockRows.length;
  const biomeSeenCount = countMarkerStats(stats, "biome_seen:");
  const chunkSeenCount = countMarkerStats(stats, "chunk_seen:");

  const categories: MemberStatisticsCategory[] = [
    {
      id: "activity",
      title: "활동",
      items: [
        { key: "playtime", label: "누적 플레이타임", value: stats.get("playtime") ?? 0, format: "duration" },
        { key: "jump_count", label: "점프 수", value: stats.get("jump_count") ?? 0, format: "count" },
        { key: "consecutive_days", label: "연속 접속 일수", value: stats.get("consecutive_days") ?? 0, format: "count" },
        { key: "night_owl_count", label: "새벽 접속 일수", value: stats.get("night_owl_count") ?? 0, format: "count" },
        { key: "early_bird_count", label: "아침 접속 일수", value: stats.get("early_bird_count") ?? 0, format: "count" },
        { key: "buddy_time_max", label: "최대 동시 접속 시간", value: stats.get("buddy_time_max") ?? 0, format: "duration" }
      ]
    },
    {
      id: "gathering",
      title: "채굴·수집",
      items: [
        { key: "block_break", label: "블록 파괴 수", value: stats.get("block_break") ?? 0, format: "count" },
        { key: "wood_chop", label: "벌목 수", value: stats.get("wood_chop") ?? 0, format: "count" },
        { key: "farm_harvest", label: "농작물 수확 수", value: stats.get("farm_harvest") ?? 0, format: "count" },
        { key: "coal_mine", label: "석탄 채굴 수", value: stats.get("coal_mine") ?? 0, format: "count" },
        { key: "copper_mine", label: "구리 채굴 수", value: stats.get("copper_mine") ?? 0, format: "count" },
        { key: "iron_mine", label: "철 채굴 수", value: stats.get("iron_mine") ?? 0, format: "count" },
        { key: "gold_mine", label: "금 채굴 수", value: stats.get("gold_mine") ?? 0, format: "count" },
        { key: "redstone_mine", label: "레드스톤 채굴 수", value: stats.get("redstone_mine") ?? 0, format: "count" },
        { key: "lapis_mine", label: "청금석 채굴 수", value: stats.get("lapis_mine") ?? 0, format: "count" },
        { key: "diamond_mine", label: "다이아 채굴 수", value: stats.get("diamond_mine") ?? 0, format: "count" },
        { key: "emerald_mine", label: "에메랄드 채굴 수", value: stats.get("emerald_mine") ?? 0, format: "count" },
        { key: "netherite_mine", label: "고대 잔해 채굴 수", value: stats.get("netherite_mine") ?? 0, format: "count" }
      ]
    },
    {
      id: "combat",
      title: "전투·사망",
      items: [
        { key: "mob_kill", label: "몹 처치 수", value: stats.get("mob_kill") ?? 0, format: "count" },
        { key: "pvp_kill", label: "PVP 처치 수", value: stats.get("pvp_kill") ?? 0, format: "count" },
        { key: "bow_kill", label: "활 처치 수", value: stats.get("bow_kill") ?? 0, format: "count" },
        { key: "crit_kill", label: "크리티컬 수", value: stats.get("crit_kill") ?? 0, format: "count" },
        { key: "bare_hand_kill", label: "맨손 처치 수", value: stats.get("bare_hand_kill") ?? 0, format: "count" },
        { key: "dragon_kill", label: "엔더 드래곤 처치 수", value: stats.get("dragon_kill") ?? 0, format: "count" },
        { key: "wither_kill", label: "위더 처치 수", value: stats.get("wither_kill") ?? 0, format: "count" },
        { key: "death_count", label: "총 사망 수", value: stats.get("death_count") ?? 0, format: "count" },
        { key: "death_mob", label: "몹에게 사망", value: stats.get("death_mob") ?? 0, format: "count" },
        { key: "death_fall", label: "낙사 수", value: stats.get("death_fall") ?? 0, format: "count" },
        { key: "death_explode", label: "폭발 사망 수", value: stats.get("death_explode") ?? 0, format: "count" },
        { key: "shield_block", label: "방패 막기 수", value: stats.get("shield_block") ?? 0, format: "count" },
        { key: "totem_use", label: "토템 사용 수", value: stats.get("totem_use") ?? 0, format: "count" }
      ]
    },
    {
      id: "exploration",
      title: "탐험·이동",
      items: [
        { key: "travel_distance", label: "총 이동 거리", value: stats.get("travel_distance") ?? 0, format: "distance" },
        { key: "nether_distance", label: "네더 이동 거리", value: stats.get("nether_distance") ?? 0, format: "distance" },
        { key: "end_distance", label: "엔드 이동 거리", value: stats.get("end_distance") ?? 0, format: "distance" },
        { key: "boat_distance", label: "보트 이동 거리", value: stats.get("boat_distance") ?? 0, format: "distance" },
        { key: "horse_distance", label: "말 이동 거리", value: stats.get("horse_distance") ?? 0, format: "distance" },
        { key: "minecart_distance", label: "광산수레 이동 거리", value: stats.get("minecart_distance") ?? 0, format: "distance" },
        { key: "portal_use", label: "포탈 사용 수", value: stats.get("portal_use") ?? 0, format: "count" },
        { key: "biome_seen_count", label: "발견한 바이옴 수", value: biomeSeenCount, format: "count" },
        { key: "chunk_seen_count", label: "방문한 새 청크 수", value: chunkSeenCount, format: "count" },
        { key: "highest_y", label: "최고 Y", value: stats.get("highest_y") ?? 0, format: "plain" },
        { key: "lowest_y", label: "최저 Y", value: stats.get("lowest_y") ?? 0, format: "plain" },
        { key: "nether_visit", label: "네더 첫 방문", value: (stats.get("nether_visit") ?? 0) > 0, format: "boolean" },
        { key: "end_visit", label: "엔드 첫 방문", value: (stats.get("end_visit") ?? 0) > 0, format: "boolean" }
      ]
    },
    {
      id: "life",
      title: "생활",
      items: [
        { key: "cook_count", label: "조리 횟수", value: stats.get("cook_count") ?? 0, format: "count" },
        { key: "trade_count", label: "주민 거래 횟수", value: stats.get("trade_count") ?? 0, format: "count" },
        { key: "breed_count", label: "동물 교배 횟수", value: stats.get("breed_count") ?? 0, format: "count" },
        { key: "bed_sleep", label: "수면 횟수", value: stats.get("bed_sleep") ?? 0, format: "count" },
        { key: "enchant_count", label: "인챈트 횟수", value: stats.get("enchant_count") ?? 0, format: "count" },
        { key: "anvil_use", label: "모루 사용 수", value: stats.get("anvil_use") ?? 0, format: "count" },
        { key: "grindstone_use", label: "숫돌 사용 수", value: stats.get("grindstone_use") ?? 0, format: "count" },
        { key: "milk_drink", label: "우유 마신 횟수", value: stats.get("milk_drink") ?? 0, format: "count" },
        { key: "bread_eat", label: "빵 먹은 횟수", value: stats.get("bread_eat") ?? 0, format: "count" },
        { key: "apple_eat", label: "사과 먹은 횟수", value: stats.get("apple_eat") ?? 0, format: "count" },
        { key: "golden_apple_eat", label: "황금 사과 먹은 횟수", value: stats.get("golden_apple_eat") ?? 0, format: "count" }
      ]
    }
  ];

  return {
    memberId: member.id,
    memberName: member.player_name,
    summary: {
      totalScore,
      achievementScore,
      activityScore: Math.max(0, totalScore - achievementScore),
      unlockedAchievements,
      totalAchievements: definitions.length,
      completionRate: definitions.length === 0 ? 0 : (unlockedAchievements / definitions.length) * 100
    },
    categories
  };
}

export function getMemberLastJoinedAt(playerKey: string | null): string | null {
  if (!playerKey) {
    return null;
  }

  try {
    const row = withAchievementDatabase((database) =>
      database.prepare(`
        SELECT last_joined_at
        FROM player_profiles
        WHERE player_key = ?
        LIMIT 1
      `).get(playerKey) as { last_joined_at: string | null } | undefined
    );

    return row?.last_joined_at ?? null;
  } catch (error) {
    if (error instanceof Error) {
      console.warn(`Failed to read last joined time for ${playerKey}: ${error.message}`);
    }

    return null;
  }
}

export function resetMemberAchievements(memberId: number): MemberAchievementOverview | null {
  const member = db.prepare(`
    SELECT id, player_name, xuid, is_registered
    FROM members
    WHERE id = ?
  `).get(memberId) as
    | { id: number; player_name: string; xuid: string | null; is_registered: number }
    | undefined;

  if (!member || member.is_registered !== 1 || !member.xuid) {
    return null;
  }

  withWritableAchievementDatabase((database) => {
    const deleteUnlocks = database.prepare("DELETE FROM achievement_unlocks WHERE player_key = ?");
    const deleteStats = database.prepare("DELETE FROM player_stats WHERE player_key = ?");
    const deleteProfile = database.prepare("DELETE FROM player_profiles WHERE player_key = ?");

    deleteUnlocks.run(member.xuid);
    deleteStats.run(member.xuid);
    deleteProfile.run(member.xuid);
  });

  return {
    memberId: member.id,
    memberName: member.player_name,
    summary: {
      unlockedAchievements: 0,
      totalAchievements: getAchievementDefinitions().length,
      completionRate: 0
    },
    items: []
  };
}
