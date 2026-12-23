import { runRconCommand, stripColorCodes } from "./rcon.js";

// Blood moon, meteors and boss arenas: the state comes from "/pyundle event json", changes go through the
// plugin's own commands. Meteor places and times are not in there: the admin plays too.

export type ArenaStatus = { boss: string; state: "opening" | "fight" | "done"; left: string | null; people: string[] };

export type EventStatus = {
  blood: { on: boolean; night: boolean; left: number; chance: number; unlocked: boolean };
  meteor: { today: "planned" | "fallen" | "none"; cores: number; falling: boolean };
  arenas: ArenaStatus[];
  /** Players in the overworld; a meteor needs one. */
  overworld: number;
};

async function command(text: string) {
  return stripColorCodes(await runRconCommand(text)).trim();
}

/** "offline" when the server does not answer, "old" when the plugin is older than this page. */
export async function readEventStatus(): Promise<{ state: "ok" | "old" | "offline"; status: EventStatus | null }> {
  let reply: string;
  try {
    reply = await command("pyundle event json");
  } catch {
    return { state: "offline", status: null };
  }
  try {
    return { state: "ok", status: JSON.parse(reply) as EventStatus };
  } catch {
    return { state: "old", status: null };
  }
}

export type EventAction = "blood-start" | "blood-stop" | "meteor" | "arenas-close";

const ACTIONS: Record<EventAction, { command: string; done: string; refused?: RegExp }> = {
  "blood-start": { command: "pyundle event bloodmoon start", done: "블러드문을 시작했습니다.", refused: /시작할 수 있습니다/ },
  "blood-stop": { command: "pyundle event bloodmoon stop", done: "블러드문을 멈췄습니다." },
  meteor: { command: "pyundle event meteor now", done: "운석이 떨어질 자리를 찾고 있습니다. 잠시 뒤 떨어집니다.", refused: /필요합니다|이미/ },
  "arenas-close": { command: "pyundle boss close", done: "아레나를 닫았습니다. 인장은 돌려줬습니다." }
};

export function isEventAction(value: string): value is EventAction {
  return Object.hasOwn(ACTIONS, value);
}

const REFUSED: Partial<Record<EventAction, string>> = {
  "blood-start": "게임 안이 밤일 때만 시작할 수 있습니다.",
  meteor: "지금은 떨어뜨릴 수 없습니다. 오버월드에 사람이 있어야 하고, 떨어지는 중인 운석이 없어야 합니다."
};

export async function runEventAction(action: EventAction): Promise<{ ok: boolean; message: string }> {
  const { command: text, done, refused } = ACTIONS[action];
  const reply = await command(text);
  if (refused?.test(reply)) {
    return { ok: false, message: REFUSED[action] ?? reply };
  }
  return { ok: true, message: done };
}
