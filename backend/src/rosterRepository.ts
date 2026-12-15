import { existsSync, readFileSync } from "node:fs";
import { DatabaseSync } from "node:sqlite";
import { getAchievementDefinitionMap, getAchievementDefinitions } from "./achievementDefinitions.js";

// Player roster for the whitelist-based server: whitelist.json is the member list,
// the plugin's members.yml holds display names and its achievement database holds
// profiles, scores and unlocks. Everything is keyed by the Java UUID.

function dataPath() {
  return process.env.MINECRAFT_DATA_PATH ?? "/minecraft-data";
}

function achievementDbPath() {
  return process.env.ACHIEVEMENT_DB_PATH ?? `${dataPath()}/plugins/PyundleKit/achievements.sqlite3`;
}

export type RosterEntry = {
  uuid: string;
  /** Minecraft account name, used for console commands. */
  name: string;
  displayName: string | null;
  whitelisted: boolean;
  operator: boolean;
  firstJoinedAt: string | null;
  lastJoinedAt: string | null;
  lastQuitAt: string | null;
  score: number;
  unlockedAchievements: number;
};

export type RosterAchievement = {
  achievementId: string;
  achievementName: string;
  unlockedAt: string;
  isFirst: boolean;
  points: number;
};

function readJsonList(file: string): Array<{ uuid?: string; name?: string }> {
  const path = `${dataPath()}/${file}`;
  if (!existsSync(path)) {
    return [];
  }
  try {
    const parsed = JSON.parse(readFileSync(path, "utf8"));
    return Array.isArray(parsed) ? parsed : [];
  } catch {
    return [];
  }
}

function unquoteYaml(raw: string) {
  return raw.trim()
    .replace(/^'(.*)'$/, (_m, inner: string) => inner.replace(/''/g, "'"))
    .replace(/^"(.*)"$/, "$1");
}

/** Reads members.yml: members.<uuid>.displayName and .profileName. */
export function readMemberNames() {
  const path = `${dataPath()}/plugins/PyundleKit/members.yml`;
  const names = new Map<string, string>();
  const profileNames = new Map<string, string>();
  if (!existsSync(path)) {
    return { names, profileNames };
  }

  let current: string | null = null;
  for (const line of readFileSync(path, "utf8").split(/\r?\n/)) {
    const key = line.match(/^ {2}'?([0-9a-f-]{36})'?:\s*$/i);
    if (key) {
      current = key[1].toLowerCase();
      continue;
    }
    const value = line.match(/^ {4}(displayName|profileName):\s*(.*)$/);
    if (current && value) {
      const unquoted = unquoteYaml(value[2]);
      if (unquoted.length > 0) {
        (value[1] === "displayName" ? names : profileNames).set(current, unquoted);
      }
    }
  }
  return { names, profileNames };
}

function withAchievementDb<T>(handler: (database: DatabaseSync) => T, fallback: T): T {
  const path = achievementDbPath();
  if (!existsSync(path)) {
    return fallback;
  }
  const database = new DatabaseSync(path, { readOnly: true });
  try {
    return handler(database);
  } finally {
    database.close();
  }
}

type ProfileRow = {
  player_key: string;
  player_name: string;
  first_joined_at: string;
  last_joined_at: string;
  last_quit_at: string | null;
};

export function listRoster(): RosterEntry[] {
  const whitelist = readJsonList("whitelist.json");
  const ops = new Set(readJsonList("ops.json").map((entry) => entry.uuid?.toLowerCase()));
  const { names: displayNames, profileNames } = readMemberNames();

  const { profiles, scores, unlockCounts } = withAchievementDb((database) => ({
    profiles: database.prepare(
      "SELECT player_key, player_name, first_joined_at, last_joined_at, last_quit_at FROM player_profiles"
    ).all() as ProfileRow[],
    scores: database.prepare(
      "SELECT player_key, stat_value FROM player_stats WHERE stat_key = 'score'"
    ).all() as Array<{ player_key: string; stat_value: number }>,
    unlockCounts: database.prepare(
      "SELECT player_key, COUNT(*) AS count FROM achievement_unlocks GROUP BY player_key"
    ).all() as Array<{ player_key: string; count: number }>
  }), { profiles: [] as ProfileRow[], scores: [], unlockCounts: [] });

  const profileMap = new Map(profiles.map((row) => [row.player_key.toLowerCase(), row]));
  const scoreMap = new Map(scores.map((row) => [row.player_key.toLowerCase(), Number(row.stat_value)]));
  const unlockMap = new Map(unlockCounts.map((row) => [row.player_key.toLowerCase(), Number(row.count)]));

  const entries = new Map<string, RosterEntry>();
  const add = (uuid: string, name: string, whitelisted: boolean) => {
    const key = uuid.toLowerCase();
    const existing = entries.get(key);
    if (existing) {
      existing.whitelisted ||= whitelisted;
      return;
    }
    const profile = profileMap.get(key);
    entries.set(key, {
      uuid: key,
      // The plugin stores the shown name in player_profiles, so take the account name
      // from the whitelist or members.yml first.
      name: whitelisted ? name : (profileNames.get(key) ?? name),
      displayName: displayNames.get(key) ?? null,
      whitelisted,
      operator: ops.has(key),
      firstJoinedAt: profile?.first_joined_at ?? null,
      lastJoinedAt: profile?.last_joined_at ?? null,
      lastQuitAt: profile?.last_quit_at ?? null,
      score: scoreMap.get(key) ?? 0,
      unlockedAchievements: unlockMap.get(key) ?? 0
    });
  };

  for (const entry of whitelist) {
    if (entry.uuid && entry.name) {
      add(entry.uuid, entry.name, true);
    }
  }
  // Players who joined before but were removed from the whitelist stay visible.
  for (const profile of profiles) {
    const key = profile.player_key.toLowerCase();
    add(key, profileNames.get(key) ?? profile.player_name, false);
  }

  return [...entries.values()];
}

export function getRosterEntry(uuid: string) {
  return listRoster().find((entry) => entry.uuid === uuid.toLowerCase()) ?? null;
}

export function listRosterAchievements(uuid: string) {
  const definitionMap = getAchievementDefinitionMap();
  const rows = withAchievementDb((database) => database.prepare(`
    SELECT achievement_id, unlocked_at, first_unlock, awarded_points
    FROM achievement_unlocks
    WHERE lower(player_key) = ?
    ORDER BY unlocked_at DESC
  `).all(uuid.toLowerCase()) as Array<{
    achievement_id: string;
    unlocked_at: string;
    first_unlock: number;
    awarded_points: number;
  }>, []);

  const items: RosterAchievement[] = rows.map((row) => ({
    achievementId: row.achievement_id,
    achievementName: definitionMap.get(row.achievement_id)?.name ?? row.achievement_id,
    unlockedAt: row.unlocked_at,
    isFirst: row.first_unlock === 1,
    points: Number(row.awarded_points)
  }));

  return {
    totalAchievements: getAchievementDefinitions().length,
    items
  };
}

export function readPlayerStats(uuid: string) {
  const rows = withAchievementDb((database) => database.prepare(
    "SELECT stat_key, stat_value FROM player_stats WHERE lower(player_key) = ?"
  ).all(uuid.toLowerCase()) as Array<{ stat_key: string; stat_value: number }>, []);
  return Object.fromEntries(rows.map((row) => [row.stat_key, Number(row.stat_value)]));
}

/** Minecraft Java names: 3-16 chars of letters, digits and underscore. */
export function isValidPlayerName(name: string) {
  return /^[A-Za-z0-9_]{3,16}$/.test(name);
}
