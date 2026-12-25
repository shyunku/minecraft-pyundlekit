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
/** Number of the first cached line. Numbers only grow, also when old lines leave the cache or a new log file begins. */
let firstIndex = 0;
/** The last line when it had no line break yet. */
let openLine = "";
let lastSize = -1;
let lastMtimeMs = 0;
let refreshing = false;

function resolveLogPath() {
  return LOG_FILE_CANDIDATES.find((candidate) => existsSync(candidate)) ?? null;
}

// Every console command of this page logs two of these lines, which would push out everything else.
const OWN_NOISE = /Thread RCON Client \S+ (started|shutting down)$/;
const TIME = /^\[(\d{2}):(\d{2}):(\d{2})(?=\])/;
const KOREA_MS = 9 * 60 * 60 * 1_000;
/** Lines of different threads can be a moment out of order; only more than this means the day before. */
const OUT_OF_ORDER_SECONDS = 60;

/**
 * The log has only the time, on the server's own clock (UTC on the live server); the page shows the Korean date and
 * time. The last line is from the last change of the file, the days are counted back from there.
 */
function toKoreanTime(lines: string[], mtimeMs: number) {
  const day = new Date(mtimeMs);
  let later = day.getHours() * 3_600 + day.getMinutes() * 60 + day.getSeconds();
  const result = [...lines];
  for (let index = lines.length - 1; index >= 0; index -= 1) {
    const time = TIME.exec(lines[index]);
    if (!time) {
      continue;
    }
    const [hour, minute, second] = time.slice(1).map(Number);
    const seconds = hour * 3_600 + minute * 60 + second;
    if (seconds > later + OUT_OF_ORDER_SECONDS) {
      day.setDate(day.getDate() - 1);
    }
    later = seconds;
    const at = new Date(day.getFullYear(), day.getMonth(), day.getDate(), hour, minute, second).getTime();
    // "2026-12-25T09:31:31.000Z" to "26.12.25 09:31:31"
    const korean = new Date(at + KOREA_MS).toISOString().slice(2, 19).replace("T", " ").replace(/-/g, ".");
    result[index] = `[${korean}${lines[index].slice(time[0].length)}`;
  }
  return result;
}

function normalizeLines(source: string) {
  return source
    .replace(/\r/g, "")
    .split("\n")
    .filter((line) => line.length > 0 && !OWN_NOISE.test(line));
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
      lines: toKoreanTime(takeRecentLines(normalizeLines(collected)), stat.mtimeMs),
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

/** Reads what was added since the last look. */
function readAppended(path: string, from: number, to: number) {
  const fd = openSync(path, "r");
  try {
    const buffer = Buffer.allocUnsafe(to - from);
    readSync(fd, buffer, 0, buffer.length, from);
    return buffer.toString("utf8");
  } finally {
    closeSync(fd);
  }
}

function append(lines: string[]) {
  if (lines.length === 0) {
    return;
  }
  const all = [...cachedLines, ...lines];
  cachedLines = takeRecentLines(all);
  firstIndex += all.length - cachedLines.length;
  publishDashboardEvent("server.logs.updated", { total: firstIndex + cachedLines.length });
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

      if (lastSize >= 0 && stat.size >= lastSize && stat.size - lastSize <= MAX_TAIL_BYTES) {
        const text = openLine + readAppended(path, lastSize, stat.size);
        const end = text.lastIndexOf("\n") + 1;
        openLine = text.slice(end);
        append(toKoreanTime(normalizeLines(text.slice(0, end)), stat.mtimeMs));
      } else {
        // A new file after a restart or at midnight.
        openLine = "";
        append(readRecentLines(path).lines);
      }
      lastMtimeMs = stat.mtimeMs;
      lastSize = stat.size;
    } catch {
    } finally {
      refreshing = false;
    }
  }, WATCH_INTERVAL_MS);

  timer.unref();
}

export function listServerLogs(before?: number, limit = DEFAULT_LIMIT): ServerLogPage {
  const boundedLimit = Math.max(1, Math.min(MAX_LIMIT, limit));
  const total = firstIndex + cachedLines.length;
  const end = before === undefined ? total : Math.max(firstIndex, Math.min(before, total));
  const start = Math.max(firstIndex, end - boundedLimit);

  return {
    items: cachedLines.slice(start - firstIndex, end - firstIndex).map((text, offset) => ({
      index: start + offset,
      text
    })),
    total,
    nextBefore: start > firstIndex ? start : null
  };
}
