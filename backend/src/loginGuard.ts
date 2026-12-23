import { execFile } from "node:child_process";

// Limits wrong admin passwords. Kept in memory: the backend restarts rarely and a restart only
// gives a few more tries.
const MINUTE_MS = 60 * 1000;
/** Wrong passwords from one address within the window lock that address. */
const ADDRESS_MAX_FAILURES = 10;
const ADDRESS_WINDOW_MS = 15 * MINUTE_MS;
const ADDRESS_LOCK_MS = 15 * MINUTE_MS;
/**
 * More than this many from all addresses together lock every login: someone may change addresses.
 * deploy/admin/mc-login-alert names these numbers.
 */
const TOTAL_MAX_FAILURES = 50;
const TOTAL_WINDOW_MS = 60 * MINUTE_MS;
const TOTAL_LOCK_MS = 30 * MINUTE_MS;

type AddressEntry = { count: number; since: number; lockedUntil: number };

export type LoginBlock = { message: string; retryAfterSeconds: number };

export class LoginGuard {
  private readonly addresses = new Map<string, AddressEntry>();
  /** Times of the wrong passwords from every address in the last hour, oldest first. */
  private recent: number[] = [];
  private lockedUntil = 0;

  constructor(
    /** Called once when every login gets locked. */
    private readonly onLock: () => void = sendLockAlert,
    private readonly now: () => number = Date.now
  ) {}

  /** What to answer when this address may not try a password now, or null. */
  blocked(address: string): LoginBlock | null {
    const now = this.now();
    if (now < this.lockedUntil) {
      return block(this.lockedUntil - now, "로그인 시도가 너무 많아 모든 로그인이 잠겼습니다.");
    }
    const entry = this.current(address);
    if (entry && now < entry.lockedUntil) {
      return block(entry.lockedUntil - now, "비밀번호를 여러 번 틀려 잠겼습니다.");
    }
    return null;
  }

  /** Counts a wrong password. Returns what to tell the visitor while tries are left. */
  fail(address: string) {
    const now = this.now();
    const entry = this.current(address) ?? { count: 0, since: now, lockedUntil: 0 };
    entry.count += 1;
    if (entry.count >= ADDRESS_MAX_FAILURES) {
      entry.lockedUntil = now + ADDRESS_LOCK_MS;
    }
    this.addresses.set(address, entry);

    this.recent = this.recent.filter((time) => now - time < TOTAL_WINDOW_MS);
    this.recent.push(now);
    if (this.recent.length > TOTAL_MAX_FAILURES) {
      this.recent = [];
      this.lockedUntil = now + TOTAL_LOCK_MS;
      this.onLock();
    }
    const left = ADDRESS_MAX_FAILURES - entry.count;
    return `비밀번호가 맞지 않습니다. ${left}번 더 틀리면 ${ADDRESS_LOCK_MS / MINUTE_MS}분 동안 잠깁니다.`;
  }

  /** A correct password clears the address. */
  succeed(address: string) {
    this.addresses.delete(address);
  }

  private current(address: string) {
    const now = this.now();
    for (const [key, entry] of this.addresses) {
      if (now >= (entry.lockedUntil || entry.since + ADDRESS_WINDOW_MS)) {
        this.addresses.delete(key);
      }
    }
    return this.addresses.get(address);
  }
}

function block(remainingMs: number, reason: string): LoginBlock {
  return {
    message: `${reason} ${Math.ceil(remainingMs / MINUTE_MS)}분 뒤에 다시 시도해 주세요.`,
    retryAfterSeconds: Math.ceil(remainingMs / 1000)
  };
}

// A Discord alert with a fixed text: the backend may only run this script (deploy/admin/pyundle-admin.sudoers).
function sendLockAlert() {
  console.warn("Too many wrong passwords: every login is locked for 30 minutes.");
  execFile("sudo", ["-n", "/usr/local/bin/mc-login-alert"], { timeout: 20_000 }, (error) => {
    if (error) {
      console.error("The login alert could not be sent:", error.message);
    }
  });
}
