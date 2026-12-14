export const booleanGameruleOrder = [
  "keepInventory",
  "pvp",
  "doMobSpawning",
  "mobGriefing",
  "doDaylightCycle",
  "doWeatherCycle",
  "doFireTick",
  "tntExplodes",
  "naturalRegeneration",
  "showCoordinates",
  "doImmediateRespawn",
  "showDeathMessages",
  "doMobLoot",
  "doTileDrops",
  "fallDamage",
  "fireDamage",
  "drowningDamage",
  "disableRaids",
  "sendCommandFeedback",
  "freezeDamage"
] as const;

export const integerGameruleOrder = [
  "randomTickSpeed",
  "spawnRadius"
] as const;

export type BooleanGameruleKey = (typeof booleanGameruleOrder)[number];
export type IntegerGameruleKey = (typeof integerGameruleOrder)[number];
export type GameruleKey = BooleanGameruleKey | IntegerGameruleKey;

export const defaultBooleanGamerules: Record<BooleanGameruleKey, boolean> = {
  keepInventory: false,
  pvp: true,
  doMobSpawning: true,
  mobGriefing: true,
  doDaylightCycle: true,
  doWeatherCycle: true,
  doFireTick: true,
  tntExplodes: true,
  naturalRegeneration: true,
  showCoordinates: false,
  doImmediateRespawn: false,
  showDeathMessages: true,
  doMobLoot: true,
  doTileDrops: true,
  fallDamage: true,
  fireDamage: true,
  drowningDamage: true,
  disableRaids: false,
  sendCommandFeedback: true,
  freezeDamage: true
};

export const defaultIntegerGamerules: Record<IntegerGameruleKey, number> = {
  randomTickSpeed: 3,
  spawnRadius: 10
};

export const unsupportedGamerules = new Set<GameruleKey>(["showCoordinates"]);
