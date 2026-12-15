import { execFile } from "node:child_process";
import { readFile, writeFile } from "node:fs/promises";
import { promisify } from "node:util";

// World backups are root-owned. The backend may only run three fixed commands through sudo
// (see deploy/admin/pyundle-admin.sudoers): list archives, start a forced backup and delete
// one archive (locally and, if asked, its Google Drive copy, which goes to the Drive trash).

const run = promisify(execFile);
const LIST_COMMAND = "/usr/local/bin/mc-backup-list";
const START_UNIT = "mc-backup-now.service";
const DELETE_COMMAND = "/usr/local/bin/mc-backup-delete";
const FILE_PATTERN = {
  hourly: /^world-\d{4}-\d{2}-\d{2}_\d{4}\.tar\.gz$/,
  daily: /^world-\d{4}-\d{2}-\d{2}\.tar\.gz$/
} as const;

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

export function isDeletableBackup(kind: string, file: string): kind is "hourly" | "daily" {
  return (kind === "hourly" || kind === "daily") && FILE_PATTERN[kind].test(file);
}

const REMOTE_MESSAGE = {
  trashed: "구글 드라이브 사본은 휴지통으로 옮겼습니다.",
  missing: "구글 드라이브에는 사본이 없었습니다.",
  skipped: "구글 드라이브 사본은 그대로 뒀습니다.",
  failed: "구글 드라이브 사본은 지우지 못했습니다. 드라이브에서 직접 지워 주세요."
} as const;

export async function deleteBackup(kind: "hourly" | "daily", file: string, includeRemote: boolean) {
  if (await isBackupRunning()) {
    return { deleted: false, remote: "skipped" as const, message: "백업 중에는 지울 수 없습니다." };
  }
  if (process.env.BACKUP_LIST_FILE) {
    const listing = await readFile(process.env.BACKUP_LIST_FILE, "utf8");
    const kept = listing.split("\n").filter((line) => !line.startsWith(`${kind}\t${file}\t`));
    await writeFile(process.env.BACKUP_LIST_FILE, kept.join("\n"));
    const remote = includeRemote ? ("trashed" as const) : ("skipped" as const);
    return { deleted: true, remote, message: `백업을 지웠습니다. ${REMOTE_MESSAGE[remote]}` };
  }
  const args = ["-n", DELETE_COMMAND, kind, file, ...(includeRemote ? [] : ["--keep-remote"])];
  const { stdout } = await run("sudo", args, { timeout: 60_000 });
  const match = /remote=(trashed|missing|skipped|failed)/.exec(stdout);
  const remote = (match?.[1] ?? "failed") as keyof typeof REMOTE_MESSAGE;
  return { deleted: true, remote, message: `백업을 지웠습니다. ${REMOTE_MESSAGE[remote]}` };
}
