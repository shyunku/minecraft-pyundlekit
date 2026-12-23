import { createHmac, scryptSync, timingSafeEqual } from "node:crypto";
import type { NextFunction, Request, Response } from "express";

const authCookieName = "pyundle_admin_session";
const tokenLifetimeSeconds = 60 * 60 * 24 * 7;

type SessionPayload = {
  sub: "root";
  iat: number;
  exp: number;
};

function base64UrlEncode(value: string | Buffer) {
  return Buffer.from(value)
    .toString("base64")
    .replaceAll("+", "-")
    .replaceAll("/", "_")
    .replace(/=+$/g, "");
}

function base64UrlDecode(value: string) {
  const normalized = value.replaceAll("-", "+").replaceAll("_", "/");
  const padding = normalized.length % 4 === 0 ? "" : "=".repeat(4 - (normalized.length % 4));
  return Buffer.from(`${normalized}${padding}`, "base64").toString("utf8");
}

function signToken(value: string, secret: string) {
  return createHmac("sha256", secret).update(value).digest("base64url");
}

function parseCookies(request: Request) {
  const cookieHeader = request.headers.cookie;
  if (!cookieHeader) {
    return new Map<string, string>();
  }

  return new Map(
    cookieHeader
      .split(";")
      .map((entry) => entry.trim())
      .filter((entry) => entry.includes("="))
      .map((entry) => {
        const separatorIndex = entry.indexOf("=");
        return [
          decodeURIComponent(entry.slice(0, separatorIndex)),
          decodeURIComponent(entry.slice(separatorIndex + 1))
        ] as const;
      })
  );
}

function getRootPassword() {
  return process.env.ADMIN_ROOT_PASSWORD?.trim() ?? "";
}

// Production stores only a hash: scrypt$<N>$<r>$<p>$<salt base64>$<hash base64>,
// written by deploy/admin/pyundle-admin-passwd. ADMIN_ROOT_PASSWORD is for local development.
function getPasswordHash() {
  return process.env.ADMIN_PASSWORD_HASH?.trim() ?? "";
}

function getJwtSecret() {
  return process.env.ADMIN_JWT_SECRET?.trim() || getRootPassword();
}

function verifyPasswordHash(password: string, encoded: string) {
  const parts = encoded.split("$");
  if (parts.length !== 6 || parts[0] !== "scrypt") {
    return false;
  }
  const [, n, r, p, salt, hash] = parts;
  const expected = Buffer.from(hash, "base64");
  try {
    const received = scryptSync(password, Buffer.from(salt, "base64"), expected.length, {
      N: Number(n),
      r: Number(r),
      p: Number(p),
      maxmem: 128 * Number(n) * Number(r) * 2
    });
    return received.length === expected.length && timingSafeEqual(received, expected);
  } catch {
    return false;
  }
}

function getCookieOptions(maxAgeSeconds: number) {
  const options = [
    "Path=/",
    "HttpOnly",
    "SameSite=Lax",
    `Max-Age=${maxAgeSeconds}`
  ];
  // Set COOKIE_SECURE=true when the page is served over HTTPS.
  if (process.env.COOKIE_SECURE === "true") {
    options.push("Secure");
  }
  return options;
}

export function isAdminAuthConfigured() {
  return (getPasswordHash().length > 0 || getRootPassword().length > 0) && getJwtSecret().length > 0;
}

export function createAdminSessionToken() {
  const now = Math.floor(Date.now() / 1000);
  const payload: SessionPayload = {
    sub: "root",
    iat: now,
    exp: now + tokenLifetimeSeconds
  };
  const header = {
    alg: "HS256",
    typ: "JWT"
  };
  const encodedHeader = base64UrlEncode(JSON.stringify(header));
  const encodedPayload = base64UrlEncode(JSON.stringify(payload));
  const signature = signToken(`${encodedHeader}.${encodedPayload}`, getJwtSecret());

  return `${encodedHeader}.${encodedPayload}.${signature}`;
}

export function verifyAdminSessionToken(token: string) {
  const parts = token.split(".");
  if (parts.length !== 3) {
    return false;
  }

  const [encodedHeader, encodedPayload, signature] = parts;
  const expectedSignature = signToken(`${encodedHeader}.${encodedPayload}`, getJwtSecret());
  const received = Buffer.from(signature);
  const expected = Buffer.from(expectedSignature);

  if (received.length !== expected.length || !timingSafeEqual(received, expected)) {
    return false;
  }

  try {
    const payload = JSON.parse(base64UrlDecode(encodedPayload)) as SessionPayload;
    const now = Math.floor(Date.now() / 1000);
    // iat too: a login from when they lasted longer ends after the current lifetime.
    return payload.sub === "root" && payload.exp > now && payload.iat + tokenLifetimeSeconds > now;
  } catch {
    return false;
  }
}

export function authenticateAdminPassword(password: string) {
  const passwordHash = getPasswordHash();
  if (passwordHash.length > 0) {
    return verifyPasswordHash(password, passwordHash);
  }

  const rootPassword = getRootPassword();
  if (rootPassword.length === 0) {
    return false;
  }

  const received = Buffer.from(password);
  const expected = Buffer.from(rootPassword);

  return received.length === expected.length && timingSafeEqual(received, expected);
}

export function readAdminSession(request: Request) {
  const token = parseCookies(request).get(authCookieName);
  if (!token) {
    return false;
  }

  return verifyAdminSessionToken(token);
}

export function writeAdminSession(response: Response, token: string) {
  response.append(
    "Set-Cookie",
    [`${authCookieName}=${encodeURIComponent(token)}`, ...getCookieOptions(tokenLifetimeSeconds)].join("; ")
  );
}

export function clearAdminSession(response: Response) {
  response.append(
    "Set-Cookie",
    [`${authCookieName}=`, ...getCookieOptions(0)].join("; ")
  );
}

export function requireAdminSession(request: Request, response: Response, next: NextFunction) {
  if (readAdminSession(request)) {
    next();
    return;
  }

  response.status(401).json({
    message: "로그인이 필요합니다."
  });
}
