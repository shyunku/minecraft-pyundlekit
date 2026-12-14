import { db } from "./db.js";

export type PendingServerAction = {
  id: number;
  actionType: string;
  payload: string;
  createdAt: string;
};

function mapPendingServerAction(row: {
  id: number;
  action_type: string;
  payload: string;
  created_at: string;
}): PendingServerAction {
  return {
    id: row.id,
    actionType: row.action_type,
    payload: row.payload,
    createdAt: row.created_at
  };
}

export function queueServerAction(actionType: string, payload: Record<string, unknown>) {
  const now = new Date().toISOString();

  db.prepare(`
    INSERT INTO pending_server_actions (
      action_type,
      payload,
      created_at
    ) VALUES (?, ?, ?)
  `).run(actionType, JSON.stringify(payload), now);
}

export function pullPendingServerActions(limit = 50) {
  const rows = db.prepare(`
    SELECT
      id,
      action_type,
      payload,
      created_at
    FROM pending_server_actions
    ORDER BY id ASC
    LIMIT ?
  `).all(limit) as Array<{
    id: number;
    action_type: string;
    payload: string;
    created_at: string;
  }>;

  if (rows.length === 0) {
    return [];
  }

  const ids = rows.map((row) => row.id);
  const placeholders = ids.map(() => "?").join(", ");
  db.prepare(`DELETE FROM pending_server_actions WHERE id IN (${placeholders})`).run(...ids);

  return rows.map(mapPendingServerAction);
}
