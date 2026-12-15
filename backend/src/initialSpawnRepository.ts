import { existsSync, readFileSync } from "node:fs";
import { resolve } from "node:path";
import type { MemberLocation } from "./types.js";

const spawnPointFileCandidates = [
  `${process.env.MINECRAFT_DATA_PATH ?? "/minecraft-data"}/plugins/PyundleKit/spawn-points.yml`,
  resolve(process.cwd(), "docker/data/plugins/PyundleKit/spawn-points.yml")
];

function resolveSpawnPointPath() {
  return spawnPointFileCandidates.find((candidate) => existsSync(candidate)) ?? null;
}

function escapeRegExp(value: string) {
  return value.replace(/[.*+?^${}()|[\]\\]/g, "\\$&");
}

function parseField(block: string, field: "world" | "x" | "y" | "z") {
  const match = block.match(new RegExp(`^\\s{4}${field}:\\s+(.+)$`, "m"));
  return match?.[1]?.trim() ?? null;
}

export function getInitialSpawnLocation(xuid: string | null): MemberLocation | null {
  if (!xuid) {
    return null;
  }

  const spawnPointPath = resolveSpawnPointPath();
  if (!spawnPointPath) {
    return null;
  }

  const content = readFileSync(spawnPointPath, "utf8");
  const blockMatch = content.match(
    new RegExp(`^\\s*'${escapeRegExp(xuid)}':\\s*\\n((?:\\s{4}.*(?:\\n|$))+)`, "m")
  );

  if (!blockMatch) {
    return null;
  }

  const block = blockMatch[1];
  const world = parseField(block, "world");
  const x = Number(parseField(block, "x"));
  const y = Number(parseField(block, "y"));
  const z = Number(parseField(block, "z"));

  if (!world || Number.isNaN(x) || Number.isNaN(y) || Number.isNaN(z)) {
    return null;
  }

  return {
    world,
    x,
    y,
    z
  };
}
