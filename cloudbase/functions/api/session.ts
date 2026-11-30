import {
  createHash,
  randomBytes,
  randomUUID,
} from "node:crypto";

import { requiredEnv } from "./config.ts";

export interface IssuedSessionToken {
  sessionId: string;
  token: string;
  tokenHash: string;
}

export function hashSessionToken(token: string): string {
  const pepper = requiredEnv("SESSION_TOKEN_PEPPER");
  return createHash("sha256").update(`${pepper}:${token}`).digest("hex");
}

export function issueSessionToken(): IssuedSessionToken {
  const token = randomBytes(32).toString("base64url");
  return {
    sessionId: `ses_${randomUUID().replaceAll("-", "")}`,
    token,
    tokenHash: hashSessionToken(token),
  };
}
