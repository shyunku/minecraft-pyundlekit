import { existsSync, readFileSync } from "node:fs";
import path from "node:path";
import { getAchievementDefinitions } from "./achievementDefinitions.js";

// Achievement icons, matching the in-game menu. The mapping comes from the plugin's
// AchievementIcons.java ("minecraft:<item>" or "pyundle:<texture>"). Vanilla textures are
// not in the repository: deploy/admin/mc-extract-icons copies them from the official
// client jar into MC_ASSETS_PATH (item/, block/), next to our own pyundle/ textures.

const iconsSourcePath = process.env.ACHIEVEMENT_ICONS_PATH ?? "/achievement-source/AchievementIcons.java";
export const mcAssetsPath = process.env.MC_ASSETS_PATH ?? "/opt/pyundle-admin/mc";

let mapping: { icons: Map<string, string>; ids: Map<string, string>; fallback: string } | null = null;
let tiers: Map<string, number> | null = null;
const resolved = new Map<string, string | null>();

function loadMapping() {
  if (mapping) {
    return mapping;
  }
  const icons = new Map<string, string>();
  const ids = new Map<string, string>();
  let fallback = "minecraft:book";
  if (existsSync(iconsSourcePath)) {
    const source = readFileSync(iconsSourcePath, "utf8");
    for (const match of source.matchAll(/icons\.put\("([^"]+)",\s*"([^"]+)"\)/g)) {
      icons.set(match[1], match[2]);
    }
    for (const match of source.matchAll(/ids\.put\("([^"]+)",\s*"([^"]+)"\)/g)) {
      ids.set(match[1], match[2]);
    }
    const fallbackMatch = /FALLBACK\s*=\s*"([^"]+)"/.exec(source);
    if (fallbackMatch) {
      fallback = fallbackMatch[1];
    }
  }
  mapping = { icons, ids, fallback };
  return mapping;
}

function baseKey(statKey: string) {
  const separator = statKey.indexOf(":");
  return separator < 0 ? statKey : statKey.substring(0, separator);
}

function iconIdFor(id: string, statKey: string) {
  const { icons, ids, fallback } = loadMapping();
  return ids.get(id) ?? icons.get(baseKey(statKey)) ?? fallback;
}

// Same rule as AchievementIcons.tierFor: 1-based position among achievements of one stat.
export function achievementTier(id: string) {
  if (!tiers) {
    const byStat = new Map<string, Array<{ id: string; threshold: number }>>();
    for (const definition of getAchievementDefinitions()) {
      const key = baseKey(definition.statKey);
      byStat.set(key, [...(byStat.get(key) ?? []), { id: definition.id, threshold: definition.threshold }]);
    }
    tiers = new Map();
    for (const series of byStat.values()) {
      if (series.length < 2) continue;
      [...series].sort((a, b) => a.threshold - b.threshold).forEach((entry, index) => tiers!.set(entry.id, index + 1));
    }
  }
  return tiers.get(id) ?? 0;
}

// Items drawn as 3D models in game have no flat texture; these look close enough.
const ALIASES: Record<string, string> = {
  enchanted_golden_apple: "item/gold_nugget.png",
  cobblestone_wall: "block/cobblestone.png",
  snow_block: "block/powder_snow.png",
  dried_ghast: "block/dried_ghast_hydration_0_north.png",
  creeper_head: "item/creeper_banner_pattern.png",
  skeleton_skull: "item/skull_banner_pattern.png",
  wither_skeleton_skull: "block/wither_rose.png",
  zombie_head: "item/zombie_villager_spawn_egg.png",
  player_head: "item/allay_spawn_egg.png",
  dragon_head: "item/dragon_breath.png",
  daylight_detector: "block/daylight_detector_top.png"
};

// Returns a site path such as /mc/item/diamond.png, or null when no texture is available.
function urlFor(iconId: string): string | null {
  if (resolved.has(iconId)) {
    return resolved.get(iconId) ?? null;
  }
  const [namespace, name] = iconId.includes(":") ? iconId.split(":", 2) : ["minecraft", iconId];
  const candidates =
    namespace === "pyundle"
      ? [`pyundle/${name}.png`]
      : [
          ...(ALIASES[name] ? [ALIASES[name]] : []),
          `item/${name}.png`,
          `item/${name}_00.png`,
          `item/${name}_standby.png`,
          `block/${name}.png`,
          `block/${name}_front.png`,
          `block/${name}_side.png`,
          `block/${name}_top.png`,
          `block/${name}_head_up.png`
        ];
  const found = /^[a-z0-9_]+$/.test(name ?? "") ? candidates.find((file) => existsSync(path.join(mcAssetsPath, file))) : undefined;
  const url = found ? `/mc/${found}` : null;
  resolved.set(iconId, url);
  return url;
}

/** Texture URL for an item id such as "minecraft:diamond" (trade logs). */
export function itemIconUrl(itemId: string) {
  return urlFor(itemId);
}

export function achievementIconUrl(id: string, statKey: string) {
  const { fallback } = loadMapping();
  return urlFor(iconIdFor(id, statKey)) ?? urlFor(fallback);
}
