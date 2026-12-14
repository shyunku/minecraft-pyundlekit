import type { ServerState } from "../../types";

export const booleanGamerules = [
  { key: "keepInventory", label: "keepInventory", description: "사망 시 인벤토리 유지" },
  { key: "pvp", label: "pvp", description: "PVP" },
  { key: "doMobSpawning", label: "doMobSpawning", description: "몹 스폰" },
  { key: "mobGriefing", label: "mobGriefing", description: "몹 지형 파괴" },
  { key: "doDaylightCycle", label: "doDaylightCycle", description: "낮밤 사이클" },
  { key: "doWeatherCycle", label: "doWeatherCycle", description: "날씨 사이클" },
  { key: "doFireTick", label: "doFireTick", description: "불 번짐" },
  { key: "tntExplodes", label: "tntExplodes", description: "TNT 폭발" },
  { key: "naturalRegeneration", label: "naturalRegeneration", description: "자연 체력 회복" },
  { key: "showCoordinates", label: "showCoordinates", description: "좌표 표시" },
  { key: "doImmediateRespawn", label: "doImmediateRespawn", description: "즉시 리스폰" },
  { key: "showDeathMessages", label: "showDeathMessages", description: "사망 메시지" },
  { key: "doMobLoot", label: "doMobLoot", description: "몹 아이템 드롭" },
  { key: "doTileDrops", label: "doTileDrops", description: "블럭 아이템 드롭" },
  { key: "fallDamage", label: "fallDamage", description: "낙하 데미지" },
  { key: "fireDamage", label: "fireDamage", description: "화염 데미지" },
  { key: "drowningDamage", label: "drowningDamage", description: "익사 데미지" },
  { key: "disableRaids", label: "disableRaids", description: "레이드 비활성화" },
  { key: "sendCommandFeedback", label: "sendCommandFeedback", description: "명령어 피드백" },
  { key: "freezeDamage", label: "freezeDamage", description: "동결 데미지" }
] as const;

export const integerGamerules = [
  { key: "randomTickSpeed", label: "randomTickSpeed", description: "틱 속도", defaultValue: 3 },
  { key: "spawnRadius", label: "spawnRadius", description: "스폰 반경", defaultValue: 10 }
] as const;

export const difficulties = ["peaceful", "easy", "normal", "hard"] as const;

export type CommandSuggestion = {
  value: string;
  insertValue: string;
  detail: string;
};

export type CommandHint = {
  title: string;
  format: string;
  description: string;
};

export type CommandAssistState = {
  hint: CommandHint;
  suggestions: CommandSuggestion[];
};

type CommandCatalogEntry = {
  name: string;
  description: string;
  format: string;
  subcommands?: readonly string[];
};

const commandCatalog: CommandCatalogEntry[] = [
  {
    name: "advancement",
    description: "플레이어의 발전과제를 부여하거나 제거합니다.",
    format: "/advancement <grant|revoke> <targets> <everything|only|from|through|until>"
  },
  {
    name: "attribute",
    description: "엔티티의 속성 값을 조회하거나 변경합니다.",
    format: "/attribute <target> <attribute> <get|base|modifier>"
  },
  {
    name: "bossbar",
    description: "보스바를 생성하거나 수정합니다.",
    format: "/bossbar <add|get|list|remove|set>"
  },
  {
    name: "clear",
    description: "플레이어 인벤토리 아이템을 제거합니다.",
    format: "/clear [targets] [item] [maxCount]"
  },
  {
    name: "clone",
    description: "블럭 영역을 다른 위치로 복제합니다.",
    format: "/clone <begin> <end> <destination> [replace|masked|filtered]"
  },
  {
    name: "damage",
    description: "대상에게 직접 데미지를 줍니다.",
    format: "/damage <target> <amount> [damageType] [at entity]"
  },
  {
    name: "defaultgamemode",
    description: "기본 게임모드를 변경합니다.",
    format: "/defaultgamemode <survival|creative|adventure|spectator>"
  },
  {
    name: "difficulty",
    description: "서버 난이도를 변경합니다.",
    format: "/difficulty <peaceful|easy|normal|hard>"
  },
  {
    name: "gamerule",
    description: "게임룰 값을 변경합니다.",
    format: "/gamerule <rule> <value>"
  },
  {
    name: "gamemode",
    description: "플레이어 게임모드를 변경합니다.",
    format: "/gamemode <survival|creative|adventure|spectator> [player]"
  },
  {
    name: "help",
    description: "명령어 도움말을 조회합니다.",
    format: "/help [page|command]"
  },
  {
    name: "item",
    description: "슬롯 아이템을 수정하거나 교체합니다.",
    format: "/item <modify|replace> entity|block ..."
  },
  {
    name: "time",
    description: "시간대를 변경합니다.",
    format: "/time set <day|noon|night|midnight|ticks>"
  },
  {
    name: "weather",
    description: "날씨를 변경합니다.",
    format: "/weather <clear|rain|thunder> [duration]"
  },
  {
    name: "tp",
    description: "플레이어를 다른 위치나 대상에게 이동시킵니다.",
    format: "/tp <target> <destination|x y z>"
  },
  {
    name: "teleport",
    description: "플레이어를 다른 위치나 대상에게 이동시킵니다.",
    format: "/teleport <target> <destination|x y z>"
  },
  {
    name: "give",
    description: "플레이어에게 아이템을 지급합니다.",
    format: "/give <target> <item> [amount]"
  },
  {
    name: "effect",
    description: "상태 효과를 부여하거나 해제합니다.",
    format: "/effect <give|clear> <target> <effect> [seconds] [amplifier]"
  },
  {
    name: "say",
    description: "콘솔 이름으로 전체 채팅을 보냅니다.",
    format: "/say <message>"
  },
  {
    name: "kick",
    description: "플레이어를 서버에서 내보냅니다.",
    format: "/kick <player> [reason]"
  },
  {
    name: "kill",
    description: "대상을 즉시 처치합니다.",
    format: "/kill [target]"
  },
  {
    name: "list",
    description: "현재 접속자 목록을 확인합니다.",
    format: "/list"
  },
  {
    name: "locate",
    description: "구조물 위치를 찾습니다.",
    format: "/locate <structure>"
  },
  {
    name: "locatebiome",
    description: "바이옴 위치를 찾습니다.",
    format: "/locatebiome <biome>"
  },
  {
    name: "loot",
    description: "루팅 테이블에서 아이템을 생성합니다.",
    format: "/loot <give|insert|spawn|replace> ..."
  },
  {
    name: "me",
    description: "행동형 채팅을 보냅니다.",
    format: "/me <action>"
  },
  {
    name: "msg",
    description: "특정 플레이어에게 귓속말을 보냅니다.",
    format: "/msg <target> <message>"
  },
  {
    name: "particle",
    description: "파티클을 소환합니다.",
    format: "/particle <name> [pos] [delta] [speed] [count]"
  },
  {
    name: "place",
    description: "구조물/피처를 배치합니다.",
    format: "/place <feature|jigsaw|structure|template> ..."
  },
  {
    name: "playsound",
    description: "특정 플레이어에게 사운드를 재생합니다.",
    format: "/playsound <sound> <source> <targets> [pos] [volume] [pitch]"
  },
  {
    name: "recipe",
    description: "레시피를 부여하거나 제거합니다.",
    format: "/recipe <give|take> <targets> <recipe>"
  },
  {
    name: "reload",
    description: "데이터팩과 명령 기능을 다시 불러옵니다.",
    format: "/reload"
  },
  {
    name: "save-all",
    description: "월드 저장을 즉시 수행합니다.",
    format: "/save-all [flush]"
  },
  {
    name: "save-off",
    description: "자동 저장을 끕니다.",
    format: "/save-off"
  },
  {
    name: "save-on",
    description: "자동 저장을 켭니다.",
    format: "/save-on"
  },
  {
    name: "seed",
    description: "현재 월드 시드를 확인합니다.",
    format: "/seed"
  },
  {
    name: "setblock",
    description: "지정 위치의 블럭을 바꿉니다.",
    format: "/setblock <pos> <block> [destroy|keep|replace]"
  },
  {
    name: "setworldspawn",
    description: "월드 기본 스폰 지점을 설정합니다.",
    format: "/setworldspawn [pos] [angle]"
  },
  {
    name: "spawnpoint",
    description: "플레이어 스폰 지점을 설정합니다.",
    format: "/spawnpoint [targets] [pos] [angle]"
  },
  {
    name: "spreadplayers",
    description: "플레이어를 넓게 퍼뜨립니다.",
    format: "/spreadplayers <center> <spreadDistance> <maxRange> <respectTeams> <targets>"
  },
  {
    name: "stop",
    description: "서버를 종료합니다.",
    format: "/stop"
  },
  {
    name: "summon",
    description: "엔티티를 소환합니다.",
    format: "/summon <entity> [pos] [nbt]"
  },
  {
    name: "tag",
    description: "엔티티 태그를 추가/제거/조회합니다.",
    format: "/tag <targets> <add|remove|list> [name]"
  },
  {
    name: "team",
    description: "팀을 생성하거나 수정합니다.",
    format: "/team <add|empty|join|leave|list|modify|remove>"
  },
  {
    name: "teammsg",
    description: "같은 팀에게 귓속말을 보냅니다.",
    format: "/teammsg <message>"
  },
  {
    name: "title",
    description: "타이틀/서브타이틀/액션바를 전송합니다.",
    format: "/title <targets> <title|subtitle|actionbar|times|clear|reset>"
  },
  {
    name: "whitelist",
    description: "화이트리스트를 제어합니다.",
    format: "/whitelist <on|off|list|add|remove|reload>"
  },
  {
    name: "worldborder",
    description: "월드 보더를 제어합니다.",
    format: "/worldborder <add|center|damage|get|set|warning>"
  },
  {
    name: "xp",
    description: "경험치를 조회하거나 부여합니다.",
    format: "/xp <add|set|query> <targets> <amount>"
  },
  {
    name: "experience",
    description: "경험치를 조회하거나 부여합니다.",
    format: "/experience <add|set|query> <targets> <amount>"
  }
] as const;

const gamemodes = ["survival", "creative", "adventure", "spectator"] as const;
const timePresets = ["day", "noon", "night", "midnight"] as const;
const weatherOptions = ["clear", "rain", "thunder"] as const;
const targetSelectors = ["@a", "@p", "@s"] as const;
const exampleItems = ["stone", "bread", "torch", "diamond", "nether_star", "oak_log", "iron_pickaxe"] as const;
const exampleEffects = ["speed", "strength", "regeneration", "night_vision", "jump_boost"] as const;
const exampleEntities = ["minecraft:zombie", "minecraft:cow", "minecraft:villager", "minecraft:item_frame"] as const;
const exampleStructures = ["minecraft:village_plains", "minecraft:ancient_city", "minecraft:stronghold", "minecraft:trial_chambers"] as const;
const exampleBiomes = ["minecraft:plains", "minecraft:cherry_grove", "minecraft:desert", "minecraft:mangrove_swamp"] as const;
const exampleBlocks = ["minecraft:stone", "minecraft:glass", "minecraft:torch", "minecraft:chest"] as const;
const exampleDamageTypes = ["generic", "player_attack", "magic", "fall", "lava", "drown"] as const;
const whitelistActions = ["on", "off", "list", "add", "remove", "reload"] as const;
const timeActions = ["set", "add", "query"] as const;
const titleActions = ["title", "subtitle", "actionbar", "times", "clear", "reset"] as const;
const experienceActions = ["add", "set", "query"] as const;
const worldborderActions = ["add", "center", "damage", "get", "set", "warning"] as const;
const recipeActions = ["give", "take"] as const;
const teamActions = ["add", "empty", "join", "leave", "list", "modify", "remove"] as const;
const tagActions = ["add", "remove", "list"] as const;

function filterSuggestions(
  suggestions: CommandSuggestion[],
  currentToken: string
) {
  const normalized = currentToken.trim().toLowerCase();
  if (!normalized) {
    return suggestions;
  }

  return suggestions
    .filter((item) => item.value.toLowerCase().startsWith(normalized));
}

function toSuggestions(values: Array<{ value: string; detail: string }>) {
  return values.map((item) => ({
    value: item.value,
    insertValue: item.value,
    detail: item.detail
  }));
}

function buildMemberSuggestions(
  members: Array<{ label: string; insertValue: string; detail: string }>
) {
  return members.map((member) => ({
    value: member.label,
    insertValue: member.insertValue,
    detail: member.detail
  }));
}

function buildTopLevelSuggestions(currentToken: string) {
  return filterSuggestions(
    commandCatalog.map((item) => ({
      value: item.name,
      insertValue: item.name,
      detail: item.format
    })),
    currentToken
  );
}

function defaultHint(): CommandHint {
  return {
    title: "명령어 실행",
    format: "/<command> [arguments]",
    description: "Java/Paper 서버 콘솔 기준 명령: Tab으로 후보를 완성하고 Enter로 실행"
  };
}

export function getCommandAssistState(
  input: string,
  serverState: ServerState | null,
  members: Array<{ label: string; insertValue: string; detail: string }>
): CommandAssistState {
  const normalizedInput = input.replace(/^\/+/, "");
  const hasTrailingSpace = /\s$/.test(normalizedInput);
  const tokens = normalizedInput.trim().length > 0 ? normalizedInput.trim().split(/\s+/) : [];
  const command = tokens[0]?.toLowerCase() ?? "";
  const currentToken = hasTrailingSpace ? "" : tokens[tokens.length - 1] ?? "";
  const tokenPosition = tokens.length === 0 ? 0 : hasTrailingSpace ? tokens.length + 1 : tokens.length;
  const gameruleKeys = [...booleanGamerules.map((rule) => rule.key), ...integerGamerules.map((rule) => rule.key)];
  const memberSuggestions = buildMemberSuggestions(members);

  if (tokens.length === 0) {
    return {
      hint: defaultHint(),
      suggestions: buildTopLevelSuggestions("")
    };
  }

  if (tokens.length === 1 && !hasTrailingSpace) {
    return {
      hint: defaultHint(),
      suggestions: buildTopLevelSuggestions(currentToken)
    };
  }

  switch (command) {
    case "difficulty":
      return {
        hint: {
          title: "난이도 변경",
          format: "/difficulty <peaceful|easy|normal|hard>",
          description: `현재 난이도: ${serverState?.difficulty ?? "normal"}`
        },
        suggestions: tokenPosition === 2
          ? filterSuggestions(
              toSuggestions(difficulties.map((value) => ({
                value,
                detail: "난이도 값"
              }))),
              currentToken
            )
          : []
      };
    case "gamerule": {
      const selectedRule = tokens[1] ?? "";
      const selectedIntegerRule = integerGamerules.find((rule) => rule.key === selectedRule);
      const selectedBooleanRule = booleanGamerules.find((rule) => rule.key === selectedRule);

      if (tokenPosition === 2) {
        return {
          hint: {
            title: "게임룰 변경",
            format: "/gamerule <rule> <value>",
            description: "게임룰 이름을 먼저 선택하세요."
          },
          suggestions: filterSuggestions(
            toSuggestions(gameruleKeys.map((value) => ({
              value,
              detail: "게임룰"
            }))),
            currentToken
          )
        };
      }

      if (tokenPosition === 3) {
        if (selectedBooleanRule) {
          return {
            hint: {
              title: selectedBooleanRule.key,
              format: `/gamerule ${selectedBooleanRule.key} <true|false>`,
              description: selectedBooleanRule.description
            },
            suggestions: toSuggestions([
              { value: "true", detail: "켜기" },
              { value: "false", detail: "끄기" }
            ])
          };
        }

        if (selectedIntegerRule) {
          return {
            hint: {
              title: selectedIntegerRule.key,
              format: `/gamerule ${selectedIntegerRule.key} <number>`,
              description: `${selectedIntegerRule.description} (기본 ${selectedIntegerRule.defaultValue})`
            },
            suggestions: [{
              value: String(serverState?.integerGamerules[selectedIntegerRule.key] ?? selectedIntegerRule.defaultValue),
              insertValue: String(serverState?.integerGamerules[selectedIntegerRule.key] ?? selectedIntegerRule.defaultValue),
              detail: "현재 값"
            }]
          };
        }
      }

      return {
        hint: {
          title: selectedRule || "게임룰 변경",
          format: selectedBooleanRule
            ? `/gamerule ${selectedBooleanRule.key} <true|false>`
            : selectedIntegerRule
              ? `/gamerule ${selectedIntegerRule.key} <number>`
              : "/gamerule <rule> <value>",
          description: selectedBooleanRule?.description
            ?? (selectedIntegerRule
              ? `${selectedIntegerRule.description} (기본 ${selectedIntegerRule.defaultValue})`
              : "게임룰 이름과 값을 입력하세요.")
        },
        suggestions: selectedBooleanRule
          ? filterSuggestions(
              toSuggestions([
                { value: "true", detail: "켜기" },
                { value: "false", detail: "끄기" }
              ]),
              currentToken
            )
          : []
      };
    }
    case "gamemode":
      return {
        hint: {
          title: "게임모드 변경",
          format: "/gamemode <survival|creative|adventure|spectator> [player]",
          description: "대상 플레이어를 생략하면 선택자 기준으로 적용됩니다."
        },
        suggestions:
          tokenPosition === 2
            ? filterSuggestions(
                toSuggestions(gamemodes.map((value) => ({
                  value,
                  detail: "게임모드"
                }))),
                currentToken
              )
            : tokenPosition === 3
              ? filterSuggestions(
                [...memberSuggestions, ...toSuggestions(targetSelectors.map((value) => ({
                  value,
                  detail: "대상 선택자"
                })))],
                currentToken
              )
              : []
      };
    case "defaultgamemode":
      return {
        hint: {
          title: "기본 게임모드 변경",
          format: "/defaultgamemode <survival|creative|adventure|spectator>",
          description: "새로 접속하는 플레이어의 기본 게임모드를 바꿉니다."
        },
        suggestions: tokenPosition === 2
          ? filterSuggestions(
              toSuggestions(gamemodes.map((value) => ({
                value,
                detail: "게임모드"
              }))),
              currentToken
            )
          : []
      };
    case "time":
      return {
        hint: {
          title: "시간 변경",
          format: "/time <set|add|query> ...",
          description: "set/add/query 중 하나를 선택하세요."
        },
        suggestions:
          tokenPosition === 2
            ? filterSuggestions(
                toSuggestions(timeActions.map((value) => ({
                  value,
                  detail: "시간 조작"
                }))),
                currentToken
              )
            : tokenPosition === 3 && tokens[1] === "set"
              ? filterSuggestions(
                  toSuggestions(timePresets.map((value) => ({
                    value,
                    detail: "시간 프리셋"
                  }))),
                  currentToken
                )
              : tokenPosition === 3 && tokens[1] === "query"
                ? filterSuggestions(
                    toSuggestions([
                      { value: "daytime", detail: "현재 낮 시간" },
                      { value: "gametime", detail: "총 게임 시간" },
                      { value: "day", detail: "총 날짜 수" }
                    ]),
                    currentToken
                  )
                : tokenPosition === 3 && tokens[1] === "add"
                  ? filterSuggestions(
                      [{ value: "1000", insertValue: "1000", detail: "예시 틱 값" }],
                      currentToken
                    )
                  : []
      };
    case "weather":
      return {
        hint: {
          title: "날씨 변경",
          format: "/weather <clear|rain|thunder> [duration]",
          description: "지속 시간은 초 단위입니다."
        },
        suggestions:
          tokenPosition === 2
            ? filterSuggestions(
                toSuggestions(weatherOptions.map((value) => ({
                  value,
                  detail: "날씨 상태"
                }))),
                currentToken
              )
            : tokenPosition === 3
              ? filterSuggestions(
                  [{
                    value: "600",
                    insertValue: "600",
                    detail: "예시 지속 시간(초)"
                  }],
                  currentToken
                )
              : []
      };
    case "damage":
      return {
        hint: {
          title: "직접 데미지",
          format: "/damage <target> <amount> [damageType] [at entity]",
          description: "대상 뒤에는 데미지 수치를, 그다음엔 데미지 타입을 입력하세요."
        },
        suggestions:
          tokenPosition === 2
            ? filterSuggestions(
                [...memberSuggestions, ...toSuggestions(targetSelectors.map((value) => ({
                  value,
                  detail: "대상 선택자"
                })))],
                currentToken
              )
            : tokenPosition === 3
              ? filterSuggestions(
                  [
                    { value: "1", insertValue: "1", detail: "약한 피해" },
                    { value: "4", insertValue: "4", detail: "기본 피해" },
                    { value: "8", insertValue: "8", detail: "강한 피해" },
                    { value: "20", insertValue: "20", detail: "치명적 피해" }
                  ],
                  currentToken
                )
              : tokenPosition === 4
                ? filterSuggestions(
                    toSuggestions(exampleDamageTypes.map((value) => ({
                      value,
                      detail: "데미지 타입"
                    }))),
                    currentToken
                  )
                : tokenPosition === 6 && tokens[4] === "at"
                  ? filterSuggestions(
                      [...memberSuggestions, ...toSuggestions(targetSelectors.map((value) => ({
                        value,
                        detail: "기준 엔티티"
                      })))],
                      currentToken
                    )
                  : []
      };
    case "tp":
    case "teleport":
      return {
        hint: {
          title: "텔레포트",
          format: `/${command} <target> <destination|x y z>`,
          description: "플레이어 이름 또는 좌표를 입력하세요."
        },
        suggestions: tokenPosition <= 3
          ? filterSuggestions(
              [...memberSuggestions, ...toSuggestions(targetSelectors.map((value) => ({
                value,
                detail: "대상 선택자"
              })))],
              currentToken
            )
          : []
      };
    case "give":
      return {
        hint: {
          title: "아이템 지급",
          format: "/give <target> <item> [amount]",
          description: "대상 플레이어와 아이템 ID를 입력하세요."
        },
        suggestions:
          tokenPosition === 2
            ? filterSuggestions(
                [...memberSuggestions, ...toSuggestions(targetSelectors.map((value) => ({
                  value,
                  detail: "대상 선택자"
                })))],
                currentToken
              )
            : tokenPosition === 3
              ? filterSuggestions(
                  toSuggestions(exampleItems.map((value) => ({
                    value,
                    detail: "예시 아이템"
                  }))),
                  currentToken
                )
              : []
      };
    case "clear":
      return {
        hint: {
          title: "인벤토리 비우기",
          format: "/clear [targets] [item] [maxCount]",
          description: "대상 플레이어나 아이템 종류를 입력하세요."
        },
        suggestions:
          tokenPosition === 2
            ? filterSuggestions(
                [...memberSuggestions, ...toSuggestions(targetSelectors.map((value) => ({
                  value,
                  detail: "대상 선택자"
                })))],
                currentToken
              )
            : tokenPosition === 3
              ? filterSuggestions(
                  toSuggestions(exampleItems.map((value) => ({
                    value,
                    detail: "예시 아이템"
                  }))),
                  currentToken
                )
              : []
      };
    case "effect":
      return {
        hint: {
          title: "상태 효과",
          format: "/effect <give|clear> <target> <effect> [seconds] [amplifier]",
          description: "부여 또는 해제를 선택한 뒤 대상을 입력하세요."
        },
        suggestions:
          tokenPosition === 2
            ? filterSuggestions(
                toSuggestions([
                  { value: "give", detail: "효과 부여" },
                  { value: "clear", detail: "효과 제거" }
                ]),
                currentToken
              )
            : tokenPosition === 3
              ? filterSuggestions(
                  [...memberSuggestions, ...toSuggestions(targetSelectors.map((value) => ({
                    value,
                    detail: "대상 선택자"
                  })))],
                  currentToken
                )
              : tokenPosition === 4
                ? filterSuggestions(
                    toSuggestions(exampleEffects.map((value) => ({
                      value,
                      detail: "예시 효과"
                    }))),
                    currentToken
                  )
                : []
      };
    case "kick":
      return {
        hint: {
          title: "플레이어 강퇴",
          format: "/kick <player> [reason]",
          description: "등록된 플레이어 이름을 기준으로 후보를 보여줍니다."
        },
        suggestions: tokenPosition === 2 ? filterSuggestions(memberSuggestions, currentToken) : []
      };
    case "kill":
      return {
        hint: {
          title: "플레이어/엔티티 처치",
          format: "/kill [target]",
          description: "대상을 비우면 자기 자신, 콘솔에서는 대상 지정이 필요합니다."
        },
        suggestions: tokenPosition === 2
          ? filterSuggestions(
              [...memberSuggestions, ...toSuggestions(targetSelectors.map((value) => ({
                value,
                detail: "대상 선택자"
              })))],
              currentToken
            )
          : []
      };
    case "locate":
      return {
        hint: {
          title: "구조물 찾기",
          format: "/locate <structure>",
          description: "대표 구조물 후보를 표시합니다."
        },
        suggestions: tokenPosition === 2
          ? filterSuggestions(
              toSuggestions(exampleStructures.map((value) => ({
                value,
                detail: "구조물 ID"
              }))),
              currentToken
            )
          : []
      };
    case "locatebiome":
      return {
        hint: {
          title: "바이옴 찾기",
          format: "/locatebiome <biome>",
          description: "대표 바이옴 후보를 표시합니다."
        },
        suggestions: tokenPosition === 2
          ? filterSuggestions(
              toSuggestions(exampleBiomes.map((value) => ({
                value,
                detail: "바이옴 ID"
              }))),
              currentToken
            )
          : []
      };
    case "recipe":
      return {
        hint: {
          title: "레시피 제어",
          format: "/recipe <give|take> <targets> <recipe>",
          description: "레시피 부여/회수만 바로 안내합니다."
        },
        suggestions: tokenPosition === 2
          ? filterSuggestions(
              toSuggestions(recipeActions.map((value) => ({
                value,
                detail: "레시피 동작"
              }))),
              currentToken
            )
          : []
      };
    case "save-all":
      return {
        hint: {
          title: "월드 저장",
          format: "/save-all [flush]",
          description: "즉시 저장하고 싶으면 flush를 붙이면 됩니다."
        },
        suggestions: tokenPosition === 2
          ? filterSuggestions(
              [{ value: "flush", insertValue: "flush", detail: "디스크까지 즉시 반영" }],
              currentToken
            )
          : []
      };
    case "setblock":
      return {
        hint: {
          title: "블럭 변경",
          format: "/setblock <pos> <block> [destroy|keep|replace]",
          description: "좌표 뒤에 블럭 ID를 입력하세요."
        },
        suggestions: tokenPosition === 3
          ? filterSuggestions(
              toSuggestions(exampleBlocks.map((value) => ({
                value,
                detail: "예시 블럭"
              }))),
              currentToken
            )
          : []
      };
    case "spawnpoint":
      return {
        hint: {
          title: "개인 스폰 지점 설정",
          format: "/spawnpoint [targets] [pos] [angle]",
          description: "대상 플레이어와 좌표를 입력하세요."
        },
        suggestions: tokenPosition === 2
          ? filterSuggestions(
              [...memberSuggestions, ...toSuggestions(targetSelectors.map((value) => ({
                value,
                detail: "대상 선택자"
              })))],
              currentToken
            )
          : []
      };
    case "summon":
      return {
        hint: {
          title: "엔티티 소환",
          format: "/summon <entity> [pos] [nbt]",
          description: "대표 엔티티 ID 후보를 표시합니다."
        },
        suggestions: tokenPosition === 2
          ? filterSuggestions(
              toSuggestions(exampleEntities.map((value) => ({
                value,
                detail: "엔티티 ID"
              }))),
              currentToken
            )
          : []
      };
    case "tag":
      return {
        hint: {
          title: "태그 관리",
          format: "/tag <targets> <add|remove|list> [name]",
          description: "대상과 동작을 순서대로 입력하세요."
        },
        suggestions:
          tokenPosition === 2
            ? filterSuggestions(
                [...memberSuggestions, ...toSuggestions(targetSelectors.map((value) => ({
                  value,
                  detail: "대상 선택자"
                })))],
                currentToken
              )
            : tokenPosition === 3
              ? filterSuggestions(
                  toSuggestions(tagActions.map((value) => ({
                    value,
                    detail: "태그 동작"
                  }))),
                  currentToken
                )
              : []
      };
    case "team":
      return {
        hint: {
          title: "팀 관리",
          format: "/team <add|empty|join|leave|list|modify|remove>",
          description: "대표 team 하위 명령만 안내합니다."
        },
        suggestions: tokenPosition === 2
          ? filterSuggestions(
              toSuggestions(teamActions.map((value) => ({
                value,
                detail: "team 하위 명령"
              }))),
              currentToken
            )
          : []
      };
    case "title":
      return {
        hint: {
          title: "타이틀 전송",
          format: "/title <targets> <title|subtitle|actionbar|times|clear|reset>",
          description: "대상 이후에 보낼 타이틀 종류를 선택하세요."
        },
        suggestions:
          tokenPosition === 2
            ? filterSuggestions(
                [...memberSuggestions, ...toSuggestions(targetSelectors.map((value) => ({
                  value,
                  detail: "대상 선택자"
                })))],
                currentToken
              )
            : tokenPosition === 3
              ? filterSuggestions(
                  toSuggestions(titleActions.map((value) => ({
                    value,
                    detail: "title 하위 명령"
                  }))),
                  currentToken
                )
              : []
      };
    case "whitelist":
      return {
        hint: {
          title: "화이트리스트",
          format: "/whitelist <on|off|list|add|remove|reload>",
          description: "대표 whitelist 하위 명령을 안내합니다."
        },
        suggestions: tokenPosition === 2
          ? filterSuggestions(
              toSuggestions(whitelistActions.map((value) => ({
                value,
                detail: "whitelist 동작"
              }))),
              currentToken
            )
          : []
      };
    case "worldborder":
      return {
        hint: {
          title: "월드 보더",
          format: "/worldborder <add|center|damage|get|set|warning>",
          description: "월드 보더 대표 하위 명령을 안내합니다."
        },
        suggestions: tokenPosition === 2
          ? filterSuggestions(
              toSuggestions(worldborderActions.map((value) => ({
                value,
                detail: "worldborder 동작"
              }))),
              currentToken
            )
          : []
      };
    case "xp":
    case "experience":
      return {
        hint: {
          title: "경험치 조작",
          format: `/${command} <add|set|query> <targets> <amount>`,
          description: "행동과 대상을 순서대로 입력하세요."
        },
        suggestions:
          tokenPosition === 2
            ? filterSuggestions(
                toSuggestions(experienceActions.map((value) => ({
                  value,
                  detail: "경험치 동작"
                }))),
                currentToken
              )
            : tokenPosition === 3
              ? filterSuggestions(
                  [...memberSuggestions, ...toSuggestions(targetSelectors.map((value) => ({
                    value,
                    detail: "대상 선택자"
                  })))],
                  currentToken
                )
              : []
      };
    case "say":
      return {
        hint: {
          title: "전체 채팅",
          format: "/say <message>",
          description: "뒤에 적는 내용이 전체 플레이어에게 그대로 전송됩니다."
        },
        suggestions: []
      };
    default: {
      const matched = commandCatalog.find((item) => item.name === command);
      return {
        hint: matched
          ? {
              title: matched.name,
              format: matched.format,
              description: matched.description
            }
          : defaultHint(),
        suggestions: matched ? [] : buildTopLevelSuggestions(currentToken)
      };
  }
}
}
