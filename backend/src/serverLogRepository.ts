import { closeSync, existsSync, openSync, readSync, statSync } from "node:fs";
import { resolve } from "node:path";
import { publishDashboardEvent } from "./liveEvents.js";

export type ServerLogLine = {
  index: number;
  text: string;
};

export type ServerLogPage = {
  items: ServerLogLine[];
  total: number;
  nextBefore: number | null;
};

const DEFAULT_LIMIT = 50;
const MAX_LIMIT = 200;
const WATCH_INTERVAL_MS = 1_000;
const MAX_CACHED_LINES = 5_000;
const TAIL_CHUNK_BYTES = 64 * 1024;
const MAX_TAIL_BYTES = 2 * 1024 * 1024;
const LOG_FILE_CANDIDATES = [
  `${process.env.MINECRAFT_DATA_PATH ?? "/minecraft-data"}/logs/latest.log`,
  resolve(process.cwd(), "docker/data/logs/latest.log")
];

let cachedLines: string[] = [];
let lastSize = -1;
let lastMtimeMs = 0;
let refreshing = false;

function resolveLogPath() {
  return LOG_FILE_CANDIDATES.find((candidate) => existsSync(candidate)) ?? null;
}

function normalizeLines(source: string) {
  return source
    .replace(/\r/g, "")
    .split("\n")
    .filter((line) => line.length > 0);
}

function takeRecentLines(lines: string[]) {
  if (lines.length <= MAX_CACHED_LINES) {
    return lines;
  }

  return lines.slice(-MAX_CACHED_LINES);
}

function readRecentLines(path: string) {
  const stat = statSync(path);
  const fileSize = stat.size;
  const fd = openSync(path, "r");

  try {
    let collected = "";
    let position = fileSize;
    let consumedBytes = 0;

    while (position > 0 && consumedBytes < MAX_TAIL_BYTES) {
      const chunkSize = Math.min(TAIL_CHUNK_BYTES, position, MAX_TAIL_BYTES - consumedBytes);
      position -= chunkSize;
      const buffer = Buffer.allocUnsafe(chunkSize);
      readSync(fd, buffer, 0, chunkSize, position);
      collected = buffer.toString("utf8") + collected;
      consumedBytes += chunkSize;

      const lineCount = normalizeLines(collected).length;
      if (lineCount >= MAX_CACHED_LINES + 1) {
        break;
      }
    }

    return {
      lines: takeRecentLines(normalizeLines(collected)),
      mtimeMs: stat.mtimeMs,
      size: stat.size
    };
  } finally {
    closeSync(fd);
  }
}

function readSnapshot() {
  const path = resolveLogPath();
  if (!path) {
    return {
      lines: [] as string[],
      mtimeMs: 0,
      size: -1
    };
  }

  return readRecentLines(path);
}

export function initializeServerLogWatcher() {
  const initial = readSnapshot();
  cachedLines = initial.lines;
  lastMtimeMs = initial.mtimeMs;
  lastSize = initial.size;

  const timer = setInterval(() => {
    if (refreshing) {
      return;
    }

    const path = resolveLogPath();
    if (!path) {
      return;
    }

    try {
      refreshing = true;
      const stat = statSync(path);
      if (stat.mtimeMs === lastMtimeMs && stat.size === lastSize) {
        return;
      }

      const next = readSnapshot();
      const changed =
        next.mtimeMs !== lastMtimeMs
        || next.size !== lastSize
        || next.lines.length !== cachedLines.length
        || next.lines.at(-1) !== cachedLines.at(-1);

      cachedLines = next.lines;
      lastMtimeMs = next.mtimeMs;
      lastSize = next.size;

      if (changed) {
        publishDashboardEvent("server.logs.updated", {
          total: cachedLines.length
        });
      }
    } catch {
    } finally {
      refreshing = false;
    }
  }, WATCH_INTERVAL_MS);

  timer.unref();
}

export function listServerLogs(before?: number, limit = DEFAULT_LIMIT): ServerLogPage {
  const boundedLimit = Math.max(1, Math.min(MAX_LIMIT, limit));
  const total = cachedLines.length;
  const end = before === undefined ? total : Math.max(0, Math.min(before, total));
  const start = Math.max(0, end - boundedLimit);

  return {
    items: cachedLines.slice(start, end).map((text, offset) => ({
      index: start + offset,
      text
    })),
    total,
    nextBefore: start > 0 ? start : null
  };
}
