import { readdir, readFile, statfs } from "node:fs/promises";
import { isRconConfigured, runRconCommand, stripColorCodes } from "./rcon.js";

// Dashboard numbers: TPS over RCON, Minecraft process memory and start time from /proc, host memory, disk.

export type ServerStatus = {
  online: boolean;
  tps: number | null;
  minecraftMemoryBytes: number | null;
  minecraftMaxMemoryBytes: number | null;
  hostMemory: { totalBytes: number; availableBytes: number } | null;
  disk: { totalBytes: number; freeBytes: number } | null;
  /** When the Minecraft process started. */
  startedAt: string | null;
  updatedAt: string;
};

let cache: { at: number; value: ServerStatus } | null = null;
const CACHE_MS = 4_000;

async function readTps() {
  if (!isRconConfigured()) {
    return { online: false, tps: null };
  }
  try {
    const output = stripColorCodes(await runRconCommand("tps"));
    // "TPS from last 1m, 5m, 15m: 20.0, 20.0, 20.0" (values may carry a leading '*')
    const match = output.match(/:\s*\*?([\d.]+)/);
    return { online: true, tps: match ? Number(match[1]) : null };
  } catch {
    return { online: false, tps: null };
  }
}

async function readHostMemory() {
  try {
    const meminfo = await readFile("/proc/meminfo", "utf8");
    const value = (key: string) => Number(meminfo.match(new RegExp(`^${key}:\\s+(\\d+)`, "m"))?.[1] ?? 0) * 1024;
    return { totalBytes: value("MemTotal"), availableBytes: value("MemAvailable") };
  } catch {
    return null;
  }
}

async function readDisk() {
  try {
    const stat = await statfs(process.env.MINECRAFT_DATA_PATH ?? "/minecraft-data");
    return { totalBytes: stat.blocks * stat.bsize, freeBytes: stat.bavail * stat.bsize };
  } catch {
    return null;
  }
}

/** Start time of a process: boot time plus field 22 of its stat file, which counts 1/100 seconds since boot. */
async function readProcessStart(pid: string) {
  const boot = Number((await readFile("/proc/stat", "utf8")).match(/^btime (\d+)/m)?.[1]);
  const stat = await readFile(`/proc/${pid}/stat`, "utf8");
  // The process name (field 2) may hold spaces, so count from its closing bracket.
  const ticks = Number(stat.slice(stat.lastIndexOf(")") + 2).split(" ")[19]);
  const at = (boot + ticks / 100) * 1000;
  return Number.isFinite(at) ? new Date(at).toISOString() : null;
}

async function readMinecraftProcess() {
  try {
    for (const entry of await readdir("/proc")) {
      if (!/^\d+$/.test(entry)) {
        continue;
      }
      let cmdline: string;
      try {
        cmdline = (await readFile(`/proc/${entry}/cmdline`, "utf8")).split("\0").join(" ");
      } catch {
        continue;
      }
      if (!/java/.test(cmdline) || !/paper.*\.jar|server\.jar/i.test(cmdline)) {
        continue;
      }
      const status = await readFile(`/proc/${entry}/status`, "utf8");
      const rss = Number(status.match(/^VmRSS:\s+(\d+)/m)?.[1] ?? 0) * 1024;
      const xmx = cmdline.match(/-Xmx(\d+)([GgMm])/);
      const max = xmx ? Number(xmx[1]) * (xmx[2].toLowerCase() === "g" ? 1024 ** 3 : 1024 ** 2) : null;
      return { rss, max, startedAt: await readProcessStart(entry) };
    }
  } catch {
    // Not on Linux, or /proc is not readable.
  }
  return null;
}

export async function readServerStatus(): Promise<ServerStatus> {
  if (cache && Date.now() - cache.at < CACHE_MS) {
    return cache.value;
  }
  const [tps, hostMemory, disk, minecraft] = await Promise.all([
    readTps(),
    readHostMemory(),
    readDisk(),
    readMinecraftProcess()
  ]);
  const value: ServerStatus = {
    online: tps.online,
    tps: tps.tps,
    minecraftMemoryBytes: minecraft?.rss ?? null,
    minecraftMaxMemoryBytes: minecraft?.max ?? null,
    hostMemory,
    disk,
    startedAt: minecraft?.startedAt ?? null,
    updatedAt: new Date().toISOString()
  };
  cache = { at: Date.now(), value };
  return value;
}
