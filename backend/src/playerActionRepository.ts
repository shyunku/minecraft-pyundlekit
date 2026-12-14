import { db } from "./db.js";

export type PendingPlayerAction = {
  id: number;
  actionType: string;
  playerName: string | null;
  xuid: string | null;
  reason: string | null;
  adminEnabled: boolean | null;
  createdAt: string;
};

function mapPendingPlayerAction(row: {
  id: number;
  action_type: string;
  player_name: string | null;
  xuid: string | null;
  reason: string | null;
  admin_enabled: number | null;
  created_at: string;
}): PendingPlayerAction {
  return {
    id: row.id,
    actionType: row.action_type,
    playerName: row.player_name,
    xuid: row.xuid,
    reason: row.reason,
    adminEnabled: row.admin_enabled === null ? null : row.admin_enabled === 1,
    createdAt: row.created_at
  };
}

export function queueKickPlayerAction(
  xuid: string | null,
  playerName: string | null,
  reason: string
) {
  const now = new Date().toISOString();

  db.prepare(`
    INSERT INTO pending_player_actions (
      action_type,
      player_name,
      xuid,
      reason,
      admin_enabled,
      created_at
    ) VALUES ('kick', ?, ?, ?, NULL, ?)
  `).run(playerName, xuid, reason, now);
}

export function queueSyncAdminPlayerAction(
  xuid: string | null,
  playerName: string | null,
  isAdmin: boolean
) {
  const now = new Date().toISOString();

  db.prepare(`
    INSERT INTO pending_player_actions (
      action_type,
      player_name,
      xuid,
      reason,
      admin_enabled,
      created_at
    ) VALUES ('sync_admin', ?, ?, NULL, ?, ?)
  `).run(playerName, xuid, isAdmin ? 1 : 0, now);
}

export function pullPendingPlayerActions(limit = 50) {
  const rows = db.prepare(`
    SELECT
      id,
      action_type,
      player_name,
      xuid,
      reason,
      admin_enabled,
      created_at
    FROM pending_player_actions
    ORDER BY id ASC
    LIMIT ?
  `).all(limit) as Array<{
    id: number;
    action_type: string;
    player_name: string | null;
    xuid: string | null;
    reason: string | null;
    admin_enabled: number | null;
    created_at: string;
  }>;

  if (rows.length === 0) {
    return [];
  }

  const ids = rows.map((row) => row.id);
  const placeholders = ids.map(() => "?").join(", ");
  db.prepare(`DELETE FROM pending_player_actions WHERE id IN (${placeholders})`).run(...ids);

  return rows.map(mapPendingPlayerAction);
}
