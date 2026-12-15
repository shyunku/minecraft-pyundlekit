import { execFile } from "node:child_process";
import { readFile } from "node:fs/promises";
import { promisify } from "node:util";

// World backups are root-owned. The backend may only run two fixed commands through sudo
// (see deploy/admin/pyundle-admin.sudoers): list archives and start a forced backup.

const run = promisify(execFile);
const LIST_COMMAND = "/usr/local/bin/mc-backup-list";
const START_UNIT = "mc-backup-now.service";

export type BackupItem = {
  file: string;
  kind: "hourly" | "daily" | "manual";
  sizeBytes: number;
  createdAt: string;
};

export async function listBackups(): Promise<{ items: BackupItem[]; running: boolean; available: boolean }> {
  let items: BackupItem[] = [];
  let available = true;
  try {
    // BACKUP_LIST_FILE lets local development read a prepared listing instead of calling sudo.
    const stdout = process.env.BACKUP_LIST_FILE
      ? await readFile(process.env.BACKUP_LIST_FILE, "utf8")
      : (await run("sudo", ["-n", LIST_COMMAND], { timeout: 10_000 })).stdout;
    items = stdout.split("\n").filter(Boolean).flatMap((line) => {
      const [kind, file, size, mtime] = line.split("\t");
      if (!file || !size || !mtime) {
        return [];
      }
      return [{
        file,
        kind: (kind === "daily" || kind === "manual" ? kind : "hourly") as BackupItem["kind"],
        sizeBytes: Number(size),
        createdAt: new Date(Number(mtime) * 1000).toISOString()
      }];
    }).sort((left, right) => right.createdAt.localeCompare(left.createdAt));
  } catch {
    available = false;
  }
  return { items, running: await isBackupRunning(), available };
}

async function isBackupRunning() {
  try {
    const { stdout } = await run("systemctl", ["is-active", "mc-backup.service", START_UNIT], { timeout: 5_000 });
    return stdout.split("\n").some((state) => state === "activating" || state === "active");
  } catch (error) {
    const stdout = (error as { stdout?: string }).stdout ?? "";
    return stdout.split("\n").some((state) => state === "activating" || state === "active");
  }
}

export async function startBackup() {
  if (await isBackupRunning()) {
    return { started: false, message: "이미 백업 중입니다." };
  }
  await run("sudo", ["-n", "/usr/bin/systemctl", "start", "--no-block", START_UNIT], { timeout: 10_000 });
  return { started: true, message: "백업을 시작했습니다." };
}
