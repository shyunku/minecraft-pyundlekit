import { publishDashboardEvent } from "./liveEvents.js";
import {
  defaultBooleanGamerules,
  defaultIntegerGamerules,
  unsupportedGamerules,
  type BooleanGameruleKey,
  type GameruleKey,
  type IntegerGameruleKey
} from "./serverConfig.js";

export type ServerDifficulty = "peaceful" | "easy" | "normal" | "hard";

export type ServerState = {
  difficulty: ServerDifficulty;
  booleanGamerules: Record<BooleanGameruleKey, boolean>;
  integerGamerules: Record<IntegerGameruleKey, number>;
  unsupportedGamerules: GameruleKey[];
  updatedAt: string;
};

let currentServerState: ServerState = {
  difficulty: "normal",
  booleanGamerules: { ...defaultBooleanGamerules },
  integerGamerules: { ...defaultIntegerGamerules },
  unsupportedGamerules: [...unsupportedGamerules],
  updatedAt: new Date().toISOString()
};

export function getServerState() {
  return currentServerState;
}

export function setServerDifficulty(difficulty: ServerDifficulty) {
  currentServerState = {
    ...currentServerState,
    difficulty,
    updatedAt: new Date().toISOString()
  };

  publishDashboardEvent("server.state.updated", {
    state: currentServerState
  });
}

export function setBooleanGamerule(key: BooleanGameruleKey, value: boolean) {
  currentServerState = {
    ...currentServerState,
    booleanGamerules: {
      ...currentServerState.booleanGamerules,
      [key]: value
    },
    updatedAt: new Date().toISOString()
  };

  publishDashboardEvent("server.state.updated", {
    state: currentServerState
  });
}

export function setIntegerGamerule(key: IntegerGameruleKey, value: number) {
  currentServerState = {
    ...currentServerState,
    integerGamerules: {
      ...currentServerState.integerGamerules,
      [key]: value
    },
    updatedAt: new Date().toISOString()
  };

  publishDashboardEvent("server.state.updated", {
    state: currentServerState
  });
}

export function replaceServerState(
  nextState: Pick<ServerState, "difficulty" | "booleanGamerules" | "integerGamerules">
) {
  const changed =
    currentServerState.difficulty !== nextState.difficulty
    || JSON.stringify(currentServerState.booleanGamerules) !== JSON.stringify(nextState.booleanGamerules)
    || JSON.stringify(currentServerState.integerGamerules) !== JSON.stringify(nextState.integerGamerules);

  currentServerState = {
    difficulty: nextState.difficulty,
    booleanGamerules: { ...nextState.booleanGamerules },
    integerGamerules: { ...nextState.integerGamerules },
    unsupportedGamerules: [...unsupportedGamerules],
    updatedAt: new Date().toISOString()
  };

  if (changed) {
    publishDashboardEvent("server.state.updated", {
      state: currentServerState
    });
  }
}

export function publishNoticeBroadcast(message: string) {
  publishDashboardEvent("server.notice.broadcasted", {
    message
  });
}
