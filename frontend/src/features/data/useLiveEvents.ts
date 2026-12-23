import { useCallback, useEffect, useState } from "react";
import { toast } from "sonner";
import { subscribeDashboardEvents } from "../../api";
import type { Refresh } from "./usePageData";

const REFRESH_EVENTS = ["player.joined", "player.left", "member.changed", "achievements.updated"];

// Server-sent events: toasts, page refreshes, and a token that tells the log view to reload.
export function useLiveEvents(enabled: boolean, refresh: Refresh) {
  const [logRefreshToken, setLogRefreshToken] = useState(0);
  const [connected, setConnected] = useState(true);
  const refreshLogs = useCallback(() => setLogRefreshToken((value) => value + 1), []);

  useEffect(() => {
    if (!enabled) {
      return;
    }
    let onlineCount: number | null = null;
    const source = subscribeDashboardEvents((event) => {
      if (event.type === "server.notice.broadcasted" && event.message) {
        toast(`공지: ${event.message}`);
      }
      if (event.type === "server.command.executed" && event.command) {
        (event.success ? toast.success : toast.error)(event.message || `/${event.command}`);
        refreshLogs();
      }
      if (event.type === "server.logs.updated") {
        refreshLogs();
      }
      if (REFRESH_EVENTS.includes(event.type)) {
        void refresh();
      }
      // The join event comes before the backend counts the player. Snapshots arrive every second
      // and carry the count, so the header stays right on tabs that do not poll the dashboard.
      if (event.type === "player.snapshot" && event.onlineCount !== undefined) {
        const changed = onlineCount !== null && onlineCount !== event.onlineCount;
        onlineCount = event.onlineCount;
        if (changed) {
          void refresh();
        }
      }
    }, setConnected);
    return () => source.close();
  }, [enabled, refresh, refreshLogs]);

  return { logRefreshToken, refreshLogs, connected };
}
