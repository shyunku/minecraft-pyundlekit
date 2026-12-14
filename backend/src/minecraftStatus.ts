import net from "node:net";

const minecraftHost = process.env.MINECRAFT_HOST ?? "minecraft";
const minecraftPort = Number(process.env.MINECRAFT_PORT ?? 25565);
const protocolVersion = Number(process.env.MINECRAFT_PROTOCOL_VERSION ?? 767);
const requestTimeoutMs = Number(process.env.MINECRAFT_STATUS_TIMEOUT_MS ?? 1500);
type OnlinePlayerState = {
  playerName: string;
  xuid: string | null;
  nickname: string | null;
  world: string | null;
  x: number | null;
  y: number | null;
  z: number | null;
  health: number | null;
  foodLevel: number | null;
};

let liveOnlinePlayers = new Map<string, OnlinePlayerState>();

type MinecraftStatusResponse = {
  players?: {
    online?: number;
  };
};

type MinecraftPingStatus = {
  reachable: boolean;
  online: number;
};

function normalizePlayerName(playerName: string) {
  return (playerName.startsWith(".") ? playerName.slice(1) : playerName).toLowerCase();
}

function encodeVarInt(value: number) {
  const bytes: number[] = [];
  let current = value >>> 0;

  do {
    let temp = current & 0b0111_1111;
    current >>>= 7;

    if (current !== 0) {
      temp |= 0b1000_0000;
    }

    bytes.push(temp);
  } while (current !== 0);

  return Buffer.from(bytes);
}

function encodeString(value: string) {
  const encoded = Buffer.from(value, "utf8");

  return Buffer.concat([encodeVarInt(encoded.length), encoded]);
}

function decodeVarInt(buffer: Buffer, offset: number) {
  let value = 0;
  let position = 0;
  let cursor = offset;

  while (cursor < buffer.length) {
    const currentByte = buffer[cursor];
    value |= (currentByte & 0b0111_1111) << position;

    cursor += 1;
    if ((currentByte & 0b1000_0000) === 0) {
      return { value, bytesRead: cursor - offset };
    }

    position += 7;
    if (position >= 35) {
      throw new Error("VarInt is too large");
    }
  }

  return null;
}

function buildHandshakePacket(host: string, port: number) {
  const packet = Buffer.concat([
    encodeVarInt(0x00),
    encodeVarInt(protocolVersion),
    encodeString(host),
    Buffer.from([(port >> 8) & 0xff, port & 0xff]),
    encodeVarInt(0x01)
  ]);

  return Buffer.concat([encodeVarInt(packet.length), packet]);
}

const statusRequestPacket = Buffer.from([0x01, 0x00]);

function parseStatusResponse(buffer: Buffer) {
  const packetLength = decodeVarInt(buffer, 0);
  if (!packetLength || buffer.length < packetLength.bytesRead + packetLength.value) {
    return null;
  }

  const packetOffset = packetLength.bytesRead;
  const packetId = decodeVarInt(buffer, packetOffset);
  if (!packetId) {
    return null;
  }

  if (packetId.value !== 0x00) {
    throw new Error(`Unexpected packet id: ${packetId.value}`);
  }

  const jsonLength = decodeVarInt(buffer, packetOffset + packetId.bytesRead);
  if (!jsonLength) {
    return null;
  }

  const jsonOffset = packetOffset + packetId.bytesRead + jsonLength.bytesRead;
  const jsonEnd = jsonOffset + jsonLength.value;

  if (buffer.length < jsonEnd) {
    return null;
  }

  return JSON.parse(buffer.subarray(jsonOffset, jsonEnd).toString("utf8")) as MinecraftStatusResponse;
}

async function fetchMinecraftPingStatus() {
  return await new Promise<MinecraftPingStatus>((resolve) => {
    const socket = new net.Socket();
    const chunks: Buffer[] = [];
    let settled = false;

    function finish(value: MinecraftPingStatus) {
      if (settled) {
        return;
      }

      settled = true;
      socket.destroy();
      resolve(value);
    }

    socket.setTimeout(requestTimeoutMs);

    socket.once("connect", () => {
      socket.write(buildHandshakePacket(minecraftHost, minecraftPort));
      socket.write(statusRequestPacket);
    });

    socket.on("data", (chunk) => {
      chunks.push(chunk);

      try {
        const payload = parseStatusResponse(Buffer.concat(chunks));
        if (!payload) {
          return;
        }

        finish({
          reachable: true,
          online: payload.players?.online ?? 0
        });
      } catch (error) {
        console.warn("Failed to parse Minecraft status response", error);
        finish({
          reachable: false,
          online: 0
        });
      }
    });

    socket.once("timeout", () => finish({ reachable: false, online: 0 }));
    socket.once("error", () => finish({ reachable: false, online: 0 }));
    socket.once("close", () => finish({ reachable: false, online: 0 }));
    socket.connect(minecraftPort, minecraftHost);
  });
}

export async function registerOnlinePlayer(playerName: string) {
  await registerOnlinePlayerSession(playerName, null);
}

export async function registerOnlinePlayerSession(playerName: string, xuid: string | null) {
  const normalizedPlayerName = normalizePlayerName(playerName);
  liveOnlinePlayers.set(normalizedPlayerName, {
    playerName: normalizedPlayerName,
    xuid,
    nickname: normalizePlayerName(playerName),
    world: null,
    x: null,
    y: null,
    z: null,
    health: null,
    foodLevel: null
  });
}

export async function unregisterOnlinePlayer(playerName: string) {
  await unregisterOnlinePlayerSession(playerName, null);
}

export async function unregisterOnlinePlayerSession(playerName: string, xuid: string | null) {
  const normalizedPlayerName = normalizePlayerName(playerName);
  liveOnlinePlayers.delete(normalizedPlayerName);

  if (!xuid) {
    return;
  }

  for (const [key, onlinePlayer] of liveOnlinePlayers.entries()) {
    if (onlinePlayer.xuid === xuid) {
      liveOnlinePlayers.delete(key);
    }
  }
}

export async function replaceOnlinePlayerSessions(
  sessions: Array<{
    playerName: string;
    xuid: string | null;
    nickname?: string | null;
    world?: string | null;
    x?: number | null;
    y?: number | null;
    z?: number | null;
    health?: number | null;
    foodLevel?: number | null;
  }>
) {
  const nextOnlinePlayers = new Map<string, OnlinePlayerState>();

  for (const session of sessions) {
    const normalizedPlayerName = normalizePlayerName(session.playerName);
    nextOnlinePlayers.set(normalizedPlayerName, {
      playerName: normalizedPlayerName,
      xuid: session.xuid,
      nickname: session.nickname ?? null,
      world: session.world ?? null,
      x: session.x ?? null,
      y: session.y ?? null,
      z: session.z ?? null,
      health: session.health ?? null,
      foodLevel: session.foodLevel ?? null
    });
  }

  liveOnlinePlayers = nextOnlinePlayers;
}

export function findOnlinePlayerState(playerName: string, xuid: string | null) {
  if (xuid) {
    for (const onlinePlayer of liveOnlinePlayers.values()) {
      if (onlinePlayer.xuid === xuid) {
        return onlinePlayer;
      }
    }
  }

  return liveOnlinePlayers.get(normalizePlayerName(playerName)) ?? null;
}

export function listOnlinePlayerStates() {
  return [...liveOnlinePlayers.values()];
}

export async function fetchOnlinePresence() {
  const onlinePlayers = liveOnlinePlayers;
  const minecraftStatus = await fetchMinecraftPingStatus();

  return {
    byPlayerName: new Set([...onlinePlayers.values()].map((onlinePlayer) => onlinePlayer.playerName)),
    byXuid: new Set(
      [...onlinePlayers.values()]
        .map((onlinePlayer) => onlinePlayer.xuid)
        .filter((xuid): xuid is string => xuid !== null)
    ),
    totalOnlineMembers: Math.max(onlinePlayers.size, minecraftStatus.online)
  };
}

export async function readMinecraftAvailability() {
  const status = await fetchMinecraftPingStatus();
  return status.reachable;
}

export async function fetchOnlineMemberCounts(
  registeredMembers: Array<{ playerName: string; xuid: string | null }>
) {
  const onlinePresence = await fetchOnlinePresence();
  const registeredOnlineMembers = registeredMembers.filter((member) => {
    if (member.xuid && onlinePresence.byXuid.has(member.xuid)) {
      return true;
    }

    return onlinePresence.byPlayerName.has(normalizePlayerName(member.playerName));
  }).length;

  return {
    registeredOnlineMembers,
    totalOnlineMembers: onlinePresence.totalOnlineMembers
  };
}
