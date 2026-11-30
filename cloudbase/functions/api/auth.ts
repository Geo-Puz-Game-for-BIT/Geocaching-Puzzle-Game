import { timingSafeEqual } from "node:crypto";
import type { IncomingMessage } from "node:http";

import {
  readAuthMode,
  requiredEnv,
} from "./config.ts";
import { selectRows } from "./db.ts";
import { ApiError } from "./errors.ts";
import type { AccountUser, UserRole } from "./handlers/accounts.ts";
import { hashSessionToken } from "./session.ts";

export interface DemoPrincipal {
  kind: "DEMO";
  userId: string;
}

export interface AccountPrincipal {
  kind: "ACCOUNT";
  userId: string;
  sessionId: string;
  issuedAt: string;
  account: AccountUser;
}

export type AuthPrincipal = DemoPrincipal | AccountPrincipal;

interface SessionAuthRow {
  id: string;
  user_id: string;
  created_at: string;
  revoked_at: string | null;
  revocation_reason: "REPLACED" | "LOGGED_OUT" | null;
}

interface UserAuthRow {
  id: string;
  username: string;
  role: UserRole;
}

function bearerToken(authorization: string | undefined): string {
  const match = authorization?.match(/^Bearer\s+(.+)$/i);
  const token = match?.[1]?.trim();
  if (!token) {
    throw new ApiError("AUTH_REQUIRED", "A bearer token is required");
  }
  return token;
}

function tokenMatches(token: string, expected: string | undefined): boolean {
  if (!expected) {
    return false;
  }
  const left = Buffer.from(token);
  const right = Buffer.from(expected);
  return left.length === right.length && timingSafeEqual(left, right);
}

export function isConfiguredDemoToken(token: string): boolean {
  return tokenMatches(token, process.env.DEMO_AUTH_TOKEN?.trim());
}

export function extractBearerToken(authorization: string | undefined): string {
  return bearerToken(authorization);
}

function revokedSessionError(reason: SessionAuthRow["revocation_reason"]): ApiError {
  if (reason === "REPLACED") {
    return new ApiError(
      "AUTH_SESSION_REPLACED",
      "This session was replaced by a newer login",
    );
  }
  if (reason === "LOGGED_OUT") {
    return new ApiError(
      "AUTH_SESSION_LOGGED_OUT",
      "This session has already logged out",
    );
  }
  return new ApiError("AUTH_SESSION_INVALID", "Session token is invalid");
}

export async function authenticateAuthorization(
  authorization: string | undefined,
): Promise<AuthPrincipal> {
  const token = bearerToken(authorization);
  const mode = readAuthMode();
  const demoToken = process.env.DEMO_AUTH_TOKEN?.trim();

  if (tokenMatches(token, demoToken)) {
    if (mode === "ACCOUNT") {
      throw new ApiError(
        "AUTH_DEMO_DISABLED",
        "Demo authentication is disabled",
      );
    }
    return {
      kind: "DEMO",
      userId: requiredEnv("DEMO_USER_ID"),
    };
  }

  if (mode === "DEMO") {
    throw new ApiError("AUTH_REQUIRED", "A valid bearer token is required");
  }

  const tokenHash = hashSessionToken(token);
  const sessions = await selectRows<SessionAuthRow>("user_sessions", {
    select: "id,user_id,created_at,revoked_at,revocation_reason",
    token_hash: `eq.${tokenHash}`,
    limit: "1",
  });
  const session = sessions[0];
  if (!session) {
    throw new ApiError("AUTH_SESSION_INVALID", "Session token is invalid");
  }
  if (session.revoked_at) {
    throw revokedSessionError(session.revocation_reason);
  }

  const users = await selectRows<UserAuthRow>("users", {
    select: "id,username,role",
    id: `eq.${session.user_id}`,
    limit: "1",
  });
  const user = users[0];
  if (!user) {
    throw new ApiError("AUTH_SESSION_INVALID", "Session account no longer exists");
  }

  return {
    kind: "ACCOUNT",
    userId: user.id,
    sessionId: session.id,
    issuedAt: session.created_at,
    account: user,
  };
}

export async function authenticateRequest(
  request: IncomingMessage,
): Promise<AuthPrincipal> {
  const authorization = request.headers.authorization;
  return authenticateAuthorization(
    typeof authorization === "string" ? authorization : undefined,
  );
}

export function requireAccountPrincipal(
  principal: AuthPrincipal,
): AccountPrincipal {
  if (principal.kind !== "ACCOUNT") {
    throw new ApiError(
      "AUTH_DEMO_DISABLED",
      "This operation requires a real account session",
    );
  }
  return principal;
}
