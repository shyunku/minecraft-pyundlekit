import { useEffect } from "react";
import type { Refresh } from "./usePageData";

const POLL_MS = 5_000;
/** Every 12th poll (once a minute) also reloads the server status in the header, on every tab. */
const FULL_EVERY = 12;

// Refreshes on a timer while the browser tab is visible, and right away when it becomes visible.
export function usePolling(enabled: boolean, refresh: Refresh) {
  useEffect(() => {
    if (!enabled) {
      return;
    }
    const isVisible = () => document.visibilityState === "visible";
    let polls = 0;
    const timer = window.setInterval(() => {
      if (isVisible()) {
        polls += 1;
        void refresh(polls % FULL_EVERY === 0 ? "full" : "poll");
      }
    }, POLL_MS);
    const onVisibilityChange = () => {
      if (isVisible()) {
        void refresh();
      }
    };
    document.addEventListener("visibilitychange", onVisibilityChange);
    return () => {
      window.clearInterval(timer);
      document.removeEventListener("visibilitychange", onVisibilityChange);
    };
  }, [enabled, refresh]);
}
