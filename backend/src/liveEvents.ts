import type { Request, Response } from "express";

type DashboardEventPayload = {
  type: string;
  timestamp: string;
  [key: string]: unknown;
};

const clients = new Set<Response>();
const keepAliveIntervalMs = 25_000;

export function registerDashboardEventStream(_request: Request, response: Response) {
  response.setHeader("Content-Type", "text/event-stream");
  response.setHeader("Cache-Control", "no-cache, no-transform");
  response.setHeader("Connection", "keep-alive");
  response.setHeader("X-Accel-Buffering", "no");
  response.flushHeaders();
  response.write(`data: ${JSON.stringify({ type: "stream.connected", timestamp: new Date().toISOString() })}\n\n`);

  clients.add(response);

  const keepAliveTimer = setInterval(() => {
    response.write(": keep-alive\n\n");
  }, keepAliveIntervalMs);

  response.on("close", () => {
    clearInterval(keepAliveTimer);
    clients.delete(response);
    response.end();
  });
}

export function publishDashboardEvent(type: string, payload: Record<string, unknown> = {}) {
  if (clients.size === 0) {
    return;
  }

  const data: DashboardEventPayload = {
    type,
    timestamp: new Date().toISOString(),
    ...payload
  };
  const serialized = `data: ${JSON.stringify(data)}\n\n`;

  for (const client of clients) {
    client.write(serialized);
  }
}
