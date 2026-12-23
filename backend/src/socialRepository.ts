import { existsSync } from "node:fs";
import { DatabaseSync } from "node:sqlite";
import { itemIconUrl } from "./achievementIcons.js";

// The plugin keeps friends, votes, the market and trade logs in its own SQLite file.
const socialDbPath =
  process.env.SOCIAL_DB_PATH
  ?? `${process.env.MINECRAFT_DATA_PATH ?? "/minecraft-data"}/plugins/PyundleKit/social.sqlite3`;

function withSocialDatabase<T>(handler: (database: DatabaseSync) => T, fallback: T): T {
  if (!existsSync(socialDbPath)) {
    return fallback;
  }
  const database = new DatabaseSync(socialDbPath, { readOnly: true });
  try {
    return handler(database);
  } catch {
    return fallback;
  } finally {
    database.close();
  }
}

/** As the plugin writes it (ItemCodec.view and MarketWants.json). */
type StoredItem = { id: string; n: number; name?: string; ench?: boolean; kind?: string; enchs?: string[]; dur?: number; left?: number };

export type TradeItem = StoredItem & { icon: string | null };

export type TradeLogRecord = {
  id: number;
  kind: "direct" | "market";
  at: number;
  a: { uuid: string; name: string; items: TradeItem[] };
  b: { uuid: string | null; name: string | null; items: TradeItem[] };
  result: "pending" | "done" | "failed";
  reason: string | null;
  location: string | null;
};

type TradeRow = {
  id: number;
  kind: string;
  at: number;
  a_key: string;
  a_name: string;
  a_items: string;
  b_key: string | null;
  b_name: string | null;
  b_items: string | null;
  result: string;
  reason: string | null;
  location: string | null;
};

function parseItems(text: string | null): TradeItem[] {
  if (!text) {
    return [];
  }
  try {
    const value = JSON.parse(text) as StoredItem[];
    return Array.isArray(value)
      ? value.map(({ id, n, name, ench, kind, enchs, dur, left }) => ({ id, n, name, ench, kind, enchs, dur, left, icon: itemIconUrl(id) }))
      : [];
  } catch {
    return [];
  }
}

export function listTrades(limit = 500): TradeLogRecord[] {
  return withSocialDatabase((database) => {
    const rows = database
      .prepare("SELECT id, kind, at, a_key, a_name, a_items, b_key, b_name, b_items, result, reason, location FROM trades ORDER BY at DESC LIMIT ?")
      .all(limit) as TradeRow[];
    return rows.map((row) => ({
      id: row.id,
      kind: row.kind === "market" ? "market" : "direct",
      at: row.at,
      a: { uuid: row.a_key, name: row.a_name, items: parseItems(row.a_items) },
      b: { uuid: row.b_key, name: row.b_name, items: parseItems(row.b_items) },
      result: row.result === "done" ? "done" : row.result === "failed" ? "failed" : "pending",
      reason: row.reason,
      location: row.location
    }));
  }, []);
}

export type EventRecord = {
  id: number;
  kind: "boss" | "blood" | "meteor";
  name: string;
  startedAt: number;
  endedAt: number | null;
  /** null while it lasts. boss: killed, failed, closed. blood: dawn, stopped. meteor: mined. */
  result: string | null;
  /** Account names. */
  people: string[];
};

/** Past boss fights, blood moons and meteors. The table came with plugin 0.14; before that the list is empty. */
export function listEvents(limit = 100): EventRecord[] {
  return withSocialDatabase((database) => {
    const rows = database
      .prepare("SELECT id, kind, name, started_at, ended_at, result, people FROM event_log ORDER BY started_at DESC, id DESC LIMIT ?")
      .all(limit) as Array<{
        id: number; kind: EventRecord["kind"]; name: string; started_at: number; ended_at: number | null; result: string | null; people: string;
      }>;
    return rows.map((row) => ({
      id: row.id,
      kind: row.kind,
      name: row.name,
      startedAt: row.started_at,
      endedAt: row.ended_at,
      result: row.result,
      people: JSON.parse(row.people) as string[]
    }));
  }, []);
}

export type ReputationRecord = {
  score: number;
  up: number;
  down: number;
  recent: Array<{ at: number; voter: string; value: number }>;
};

export function getReputation(uuid: string): ReputationRecord {
  const key = uuid.toLowerCase();
  return withSocialDatabase((database) => {
    const totals = database
      .prepare("SELECT SUM(CASE WHEN value > 0 THEN 1 ELSE 0 END) AS up, SUM(CASE WHEN value < 0 THEN 1 ELSE 0 END) AS down FROM votes WHERE target = ?")
      .get(key) as { up: number | null; down: number | null } | undefined;
    const recent = database
      .prepare("SELECT at, voter, value FROM votes WHERE target = ? ORDER BY at DESC LIMIT 30")
      .all(key) as Array<{ at: number; voter: string; value: number }>;
    const up = totals?.up ?? 0;
    const down = totals?.down ?? 0;
    return { score: up - down, up, down, recent };
  }, { score: 0, up: 0, down: 0, recent: [] });
}
