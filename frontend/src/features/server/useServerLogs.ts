import { useCallback, useEffect, useRef, useState } from "react";
import { fetchServerLogs } from "../../api";
import type { ServerLogLine } from "../../types";

const FIRST_LINES = 120;
const MAX_REFRESH_LINES = 200;
const OLDER_LINES = 100;
const MAX_KEPT_LINES = 3_000;

// The log of the manage tab: the newest lines, new ones as they come, older ones on request.
export function useServerLogs(refreshToken: number, onError: (error: unknown) => void) {
  const [lines, setLines] = useState<ServerLogLine[]>([]);
  const [loading, setLoading] = useState(true);
  const [nextBefore, setNextBefore] = useState<number | null>(null);
  const loadingOlder = useRef(false);

  useEffect(() => {
    let alive = true;
    fetchServerLogs({ limit: refreshToken === 0 ? FIRST_LINES : MAX_REFRESH_LINES })
      .then((page) => {
        if (!alive) {
          return;
        }
        const first = page.items[0]?.index ?? 0;
        setLines((current) => {
          const last = current[current.length - 1]?.index ?? -1;
          // After a gap (or an admin backend restart, which counts from 0 again) start over with the new page.
          const joined = current.length > 0 && first <= last + 1 && page.total > last;
          if (!joined) {
            setNextBefore(page.nextBefore);
            return page.items;
          }
          const added = page.items.filter((line) => line.index > last);
          return added.length === 0 ? current : [...current, ...added].slice(-MAX_KEPT_LINES);
        });
      })
      .catch((error: unknown) => alive && refreshToken === 0 && onError(error))
      .finally(() => alive && setLoading(false));
    return () => {
      alive = false;
    };
  }, [refreshToken, onError]);

  const loadOlder = useCallback(() => {
    if (loadingOlder.current || nextBefore === null) {
      return;
    }
    loadingOlder.current = true;
    fetchServerLogs({ before: nextBefore, limit: OLDER_LINES })
      .then((page) => {
        setLines((current) => [...page.items.filter((line) => line.index < (current[0]?.index ?? Infinity)), ...current]);
        setNextBefore(page.nextBefore);
      })
      .catch(onError)
      .finally(() => {
        loadingOlder.current = false;
      });
  }, [nextBefore, onError]);

  return { lines, loading, loadOlder };
}
