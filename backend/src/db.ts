import { mkdirSync } from "node:fs";
import { dirname } from "node:path";
import { DatabaseSync } from "node:sqlite";

// Backend-owned state only: actions queued for the plugin and last known player positions.
// Player data itself lives in the plugin's files and is read from there.
const dbPath = process.env.DB_PATH ?? "/app/data/pyundle.sqlite3";

mkdirSync(dirname(dbPath), { recursive: true });

export const db = new DatabaseSync(dbPath);

db.exec(`
  PRAGMA journal_mode = WAL;

  CREATE TABLE IF NOT EXISTS pending_server_actions (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    action_type TEXT NOT NULL,
    payload TEXT NOT NULL,
    created_at TEXT NOT NULL
  );

  CREATE TABLE IF NOT EXISTS player_locations (
    uuid TEXT PRIMARY KEY,
    world TEXT,
    x REAL,
    y REAL,
    z REAL,
    updated_at TEXT NOT NULL
  );

  DROP TABLE IF EXISTS members;
  DROP TABLE IF EXISTS pending_player_actions;
`);

export function closeDatabase() {
  db.close();
}
