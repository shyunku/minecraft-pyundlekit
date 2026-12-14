import { mkdirSync } from "node:fs";
import { dirname } from "node:path";
import { DatabaseSync } from "node:sqlite";
import { memberSeeds } from "./data/memberSeeds.js";

const dbPath = process.env.DB_PATH ?? "/app/data/pyundle.sqlite3";

mkdirSync(dirname(dbPath), { recursive: true });

export const db = new DatabaseSync(dbPath);

db.exec(`
  PRAGMA journal_mode = WAL;
  PRAGMA foreign_keys = ON;

  CREATE TABLE IF NOT EXISTS members (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    player_name TEXT NOT NULL UNIQUE COLLATE NOCASE,
    xuid TEXT UNIQUE,
    last_known_nickname TEXT,
    last_world TEXT,
    last_x REAL,
    last_y REAL,
    last_z REAL,
    is_registered INTEGER NOT NULL DEFAULT 0,
    is_admin INTEGER NOT NULL DEFAULT 0,
    auth_code TEXT,
    created_at TEXT NOT NULL,
    updated_at TEXT NOT NULL,
    registered_at TEXT
  );

  CREATE UNIQUE INDEX IF NOT EXISTS idx_members_auth_code_unique
  ON members(auth_code)
  WHERE auth_code IS NOT NULL;

  CREATE TABLE IF NOT EXISTS pending_player_actions (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    action_type TEXT NOT NULL,
    player_name TEXT,
    xuid TEXT,
    reason TEXT,
    admin_enabled INTEGER,
    created_at TEXT NOT NULL
  );

  CREATE TABLE IF NOT EXISTS pending_server_actions (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    action_type TEXT NOT NULL,
    payload TEXT NOT NULL,
    created_at TEXT NOT NULL
  );
`);

const memberColumns = db.prepare("PRAGMA table_info(members)").all() as Array<{ name: string }>;
if (!memberColumns.some((column) => column.name === "last_known_nickname")) {
  db.exec("ALTER TABLE members ADD COLUMN last_known_nickname TEXT");
}
if (!memberColumns.some((column) => column.name === "last_world")) {
  db.exec("ALTER TABLE members ADD COLUMN last_world TEXT");
}
if (!memberColumns.some((column) => column.name === "last_x")) {
  db.exec("ALTER TABLE members ADD COLUMN last_x REAL");
}
if (!memberColumns.some((column) => column.name === "last_y")) {
  db.exec("ALTER TABLE members ADD COLUMN last_y REAL");
}
if (!memberColumns.some((column) => column.name === "last_z")) {
  db.exec("ALTER TABLE members ADD COLUMN last_z REAL");
}
if (!memberColumns.some((column) => column.name === "is_admin")) {
  db.exec("ALTER TABLE members ADD COLUMN is_admin INTEGER NOT NULL DEFAULT 0");
}

const actionColumns = db.prepare("PRAGMA table_info(pending_player_actions)").all() as Array<{ name: string }>;
if (!actionColumns.some((column) => column.name === "admin_enabled")) {
  db.exec("ALTER TABLE pending_player_actions ADD COLUMN admin_enabled INTEGER");
}

const countRow = db.prepare("SELECT COUNT(*) AS count FROM members").get() as {
  count: number;
};

if (countRow.count === 0) {
  const insert = db.prepare(`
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
    ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
  `);

  const now = new Date().toISOString();

  for (const member of memberSeeds) {
    insert.run(
      member.playerName,
      member.xuid,
      null,
      null,
      null,
      null,
      null,
      member.isRegistered ? 1 : 0,
      member.isAdmin ? 1 : 0,
      member.isRegistered ? null : member.authCode ?? null,
      now,
      now,
      member.isRegistered ? now : null
    );
  }
}

export function closeDatabase() {
  db.close();
}

export type MemberRow = {
  id: number;
  player_name: string;
  xuid: string | null;
  last_known_nickname: string | null;
  last_world: string | null;
  last_x: number | null;
  last_y: number | null;
  last_z: number | null;
  is_registered: number;
  is_admin: number;
  auth_code: string | null;
  created_at: string;
  updated_at: string;
  registered_at: string | null;
};
