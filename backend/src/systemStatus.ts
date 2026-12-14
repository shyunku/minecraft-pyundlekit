import { readFile } from "node:fs/promises";
import { readMinecraftAvailability } from "./minecraftStatus.js";
import type { SystemStatus } from "./types.js";

const MEMINFO_PATH = "/proc/meminfo";
const KIB_TO_BYTES = 1024;

function parseMeminfoValue(source: string, key: string) {
  const match = source.match(new RegExp(`^${key}:\\s+(\\d+)\\s+kB$`, "m"));
  return match ? Number(match[1]) * KIB_TO_BYTES : null;
}

export async function readSystemStatus(): Promise<SystemStatus> {
  const meminfo = await readFile(MEMINFO_PATH, "utf8");
  const totalBytes = parseMeminfoValue(meminfo, "MemTotal") ?? 0;
  const availableBytes =
    parseMeminfoValue(meminfo, "MemAvailable")
    ?? parseMeminfoValue(meminfo, "MemFree")
    ?? 0;
  const usedBytes = Math.max(0, totalBytes - availableBytes);
  const usageRate = totalBytes > 0 ? usedBytes / totalBytes : 0;
  const minecraftOnline = await readMinecraftAvailability();

  return {
    memory: {
      usedBytes,
      totalBytes,
      usageRate
    },
    services: {
      backend: true,
      minecraft: minecraftOnline
    },
    updatedAt: new Date().toISOString()
  };
}
