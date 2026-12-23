import { Socket } from "node:net";

// Minimal Source RCON client for the local Minecraft server.
// Only localhost is allowed so the RCON password never crosses the network.

const PACKET_AUTH = 3;
const PACKET_COMMAND = 2;
const TIMEOUT_MS = 5000;
/** The server cuts a long reply into parts of this many characters. */
const REPLY_PART_LENGTH = 4096;
const LOCAL_HOSTS = new Set(["127.0.0.1", "::1", "localhost"]);

function rconHost() {
  return process.env.RCON_HOST?.trim() || "127.0.0.1";
}

function rconPort() {
  return Number(process.env.RCON_PORT ?? 25575);
}

function rconPassword() {
  return process.env.RCON_PASSWORD ?? "";
}

export function isRconConfigured() {
  return rconPassword().length > 0 && LOCAL_HOSTS.has(rconHost());
}

function encode(id: number, type: number, body: string) {
  const payload = Buffer.from(body, "utf8");
  const packet = Buffer.alloc(14 + payload.length);
  packet.writeInt32LE(10 + payload.length, 0);
  packet.writeInt32LE(id, 4);
  packet.writeInt32LE(type, 8);
  payload.copy(packet, 12);
  return packet;
}

/** Runs one console command over RCON and returns the server's reply text. */
export function runRconCommand(command: string): Promise<string> {
  if (!isRconConfigured()) {
    return Promise.reject(new Error("RCON이 설정되지 않았습니다."));
  }

  const trimmed = command.trim().replace(/^\//, "");
  return new Promise((resolve, reject) => {
    const socket = new Socket();
    let buffer = Buffer.alloc(0);
    let authenticated = false;
    let reply = "";
    let settled = false;

    const finish = (error: Error | null) => {
      if (settled) {
        return;
      }
      settled = true;
      socket.destroy();
      if (error) {
        reject(error);
      } else {
        resolve(reply);
      }
    };

    socket.setTimeout(TIMEOUT_MS, () => finish(authenticated ? null : new Error("RCON 응답 시간 초과")));
    socket.on("error", (error) => finish(error));
    socket.on("close", () => finish(new Error("RCON 연결이 끊겼습니다.")));
    socket.on("data", (chunk) => {
      buffer = Buffer.concat([buffer, chunk]);
      while (buffer.length >= 4) {
        const length = buffer.readInt32LE(0);
        if (buffer.length < length + 4) {
          return;
        }
        const id = buffer.readInt32LE(4);
        const body = buffer.toString("utf8", 12, length + 2);
        buffer = buffer.subarray(length + 4);

        if (!authenticated) {
          if (id === -1) {
            finish(new Error("RCON 인증 실패"));
            return;
          }
          authenticated = true;
          socket.write(encode(2, PACKET_COMMAND, trimmed));
          continue;
        }

        if (id === 2) {
          reply += body;
          if (body.length < REPLY_PART_LENGTH) {
            finish(null);
            return;
          }
          if (reply.length === body.length) {
            // More parts may follow: the answer to an empty command marks the end. It must not go out together
            // with the command, because the server drops the connection when it reads two packets at once.
            socket.write(encode(3, PACKET_COMMAND, ""));
          }
        } else if (id === 3) {
          finish(null);
          return;
        }
      }
    });

    socket.connect(rconPort(), rconHost(), () => {
      socket.write(encode(1, PACKET_AUTH, rconPassword()));
    });
  });
}

/** Removes Minecraft section-sign colour codes from RCON output. */
export function stripColorCodes(text: string) {
  return text.replace(/§[0-9a-fk-or]/gi, "");
}
