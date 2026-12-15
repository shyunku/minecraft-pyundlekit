import { db } from "./db.js";

// Live player state pushed by the plugin every few seconds (keyed by lower-case UUID).

export type OnlinePlayer = {
  uuid: string;
  name: string;
  displayName: string;
  world: string | null;
  x: number | null;
  y: number | null;
  z: number | null;
  health: number | null;
  foodLevel: number | null;
  updatedAt: string;
};

export type PlayerLocation = {
  world: string | null;
  x: number;
  y: number;
  z: number;
  updatedAt: string;
};

let online = new Map<string, OnlinePlayer>();
let lastSnapshotAt = 0;
const SNAPSHOT_STALE_MS = 60_000;

export function replaceOnlinePlayers(players: OnlinePlayer[]) {
  online = new Map(players.map((player) => [player.uuid, player]));
  lastSnapshotAt = Date.now();
  const upsert = db.prepare(`
    INSERT INTO player_locations (uuid, world, x, y, z, updated_at) VALUES (?, ?, ?, ?, ?, ?)
    ON CONFLICT(uuid) DO UPDATE SET world = excluded.world, x = excluded.x, y = excluded.y,
      z = excluded.z, updated_at = excluded.updated_at
  `);
  for (const player of players) {
    if (player.x !== null && player.y !== null && player.z !== null) {
      upsert.run(player.uuid, player.world, player.x, player.y, player.z, player.updatedAt);
    }
  }
}

export function markPlayerLeft(uuid: string) {
  online.delete(uuid.toLowerCase());
}

/** Online players, or an empty list when the plugin stopped reporting. */
export function listOnlinePlayers() {
  if (Date.now() - lastSnapshotAt > SNAPSHOT_STALE_MS) {
    return [];
  }
  return [...online.values()];
}

export function isPluginReporting() {
  return Date.now() - lastSnapshotAt <= SNAPSHOT_STALE_MS;
}

export function getOnlinePlayer(uuid: string) {
  return listOnlinePlayers().find((player) => player.uuid === uuid.toLowerCase()) ?? null;
}

export function getLastLocation(uuid: string): PlayerLocation | null {
  const row = db.prepare("SELECT world, x, y, z, updated_at FROM player_locations WHERE uuid = ?")
    .get(uuid.toLowerCase()) as { world: string | null; x: number; y: number; z: number; updated_at: string } | undefined;
  return row ? { world: row.world, x: row.x, y: row.y, z: row.z, updatedAt: row.updated_at } : null;
}
