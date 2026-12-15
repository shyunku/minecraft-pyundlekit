import { readdir, readFile } from "node:fs/promises";
import { isRconConfigured, runRconCommand, stripColorCodes } from "./rcon.js";

// Dashboard numbers: TPS over RCON, Minecraft process memory from /proc, host memory.

export type ServerStatus = {
  online: boolean;
  tps: number | null;
  minecraftMemoryBytes: number | null;
  minecraftMaxMemoryBytes: number | null;
  hostMemory: { totalBytes: number; availableBytes: number } | null;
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
      return { rss, max };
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
  const [tps, hostMemory, minecraft] = await Promise.all([readTps(), readHostMemory(), readMinecraftProcess()]);
  const value: ServerStatus = {
    online: tps.online,
    tps: tps.tps,
    minecraftMemoryBytes: minecraft?.rss ?? null,
    minecraftMaxMemoryBytes: minecraft?.max ?? null,
    hostMemory,
    updatedAt: new Date().toISOString()
  };
  cache = { at: Date.now(), value };
  return value;
}
