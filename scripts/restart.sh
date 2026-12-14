#!/usr/bin/env bash
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
CONTAINER_NAME="${MINECRAFT_CONTAINER_NAME:-pyundle-minecraft}"
SERVICE_NAME="${MINECRAFT_SERVICE_NAME:-minecraft}"
RCON_CMD=(docker exec "$CONTAINER_NAME" rcon-cli)

cd "$ROOT_DIR"

log() {
  printf '[restart] %s\n' "$*"
}

on_error() {
  local exit_code=$?
  log "FAILED at line ${BASH_LINENO[0]} with exit code $exit_code."
  log "Stop here and inspect before retrying; the script intentionally does not mask restart failures."
  exit "$exit_code"
}

trap on_error ERR

rcon() {
  "${RCON_CMD[@]}" "$@"
}

container_running() {
  docker compose ps --status running --services | grep -qx "$SERVICE_NAME"
}

wait_for_rcon() {
  local attempts="${1:-60}"
  local delay="${2:-5}"

  for ((i = 1; i <= attempts; i++)); do
    if rcon list >/tmp/pyundle-restart-rcon-list.out 2>/tmp/pyundle-restart-rcon-list.err; then
      cat /tmp/pyundle-restart-rcon-list.out
      rm -f /tmp/pyundle-restart-rcon-list.out /tmp/pyundle-restart-rcon-list.err
      return 0
    fi

    if ((i == attempts)); then
      log "RCON did not become ready after $((attempts * delay)) seconds."
      log "Last RCON error:"
      cat /tmp/pyundle-restart-rcon-list.err || true
      return 1
    fi

    sleep "$delay"
  done
}

log "Checking Minecraft container state..."
docker compose ps "$SERVICE_NAME"

if container_running; then
  log "Saving live world data with save-all flush..."
  rcon "save-all flush"
else
  log "Minecraft service is not currently running; skipping save-all flush."
fi

log "Restarting Minecraft service..."
docker compose restart "$SERVICE_NAME"

log "Waiting for RCON readiness..."
wait_for_rcon

log "Recent Minecraft logs:"
docker compose logs --tail 80 "$SERVICE_NAME"

log "Minecraft restart complete."
