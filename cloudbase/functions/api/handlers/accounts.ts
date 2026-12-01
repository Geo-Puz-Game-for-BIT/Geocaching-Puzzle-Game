import { randomUUID } from "node:crypto";

import { callRpc, PostgrestError, selectRows } from "../db.ts";
import { ApiError } from "../errors.ts";
import { hashPassword, verifyPassword } from "../passwords.ts";
import { hashSessionToken, issueSessionToken } from "../session.ts";

export type UserRole = "USER" | "ADMIN";

export interface AccountUser {
  id: string;
  username: string;
  role: UserRole;
}

export interface SessionInfo {
  id: string;
  issuedAt: string;
}

export interface AuthResult {
  token: string;
  session: SessionInfo;
  user: AccountUser;
}

interface RegistrationResult {
  user: AccountUser;
  session: SessionInfo;
}

interface LoginUserRow extends AccountUser {
  password_hash: string;
}

interface SessionResult {
  session: SessionInfo;
}

interface LogoutResult {
  status: "ACTIVE" | "LOGGED_OUT" | "REPLACED" | "INVALID";
}

const USERNAME_PATTERN = /^[A-Za-z][A-Za-z0-9_]{2,19}$/;

function unicodeLength(value: string): number {
  return Array.from(value).length;
}

function normalizedUsername(username: string): string {
  return username.toLowerCase();
}

function validateUsername(username: string): void {
  if (!USERNAME_PATTERN.test(username)) {
    throw new ApiError(
      "USERNAME_INVALID",
      "Username must start with a letter and contain 3 to 20 letters, numbers or underscores",
    );
  }
}

function validatePassword(password: string): void {
  const length = unicodeLength(password);
  if (length < 8 || length > 64) {
    throw new ApiError("PASSWORD_INVALID", "Password must contain 8 to 64 characters");
  }
}

function registrationInput(body: unknown): { username: string; password: string } {
  if (typeof body !== "object" || body === null) {
    throw new ApiError("INVALID_REQUEST", "Registration request is invalid");
  }
  const input = body as Record<string, unknown>;
  if (typeof input.username !== "string" || typeof input.password !== "string") {
    throw new ApiError("INVALID_REQUEST", "Username and password are required");
  }
  validateUsername(input.username);
  validatePassword(input.password);
  return { username: input.username, password: input.password };
}

function loginInput(body: unknown): { username: string; password: string } {
  if (typeof body !== "object" || body === null) {
    throw new ApiError("INVALID_REQUEST", "Login request is invalid");
  }
  const input = body as Record<string, unknown>;
  if (
    typeof input.username !== "string" ||
    typeof input.password !== "string" ||
    unicodeLength(input.username) < 1 ||
    unicodeLength(input.username) > 64 ||
    unicodeLength(input.password) < 1 ||
    unicodeLength(input.password) > 64
  ) {
    throw new ApiError("INVALID_REQUEST", "Username and password are required");
  }
  return { username: input.username, password: input.password };
}

export async function registerAccount(body: unknown): Promise<AuthResult> {
  const input = registrationInput(body);
  const userId = `usr_${randomUUID().replaceAll("-", "")}`;
  const issuedSession = issueSessionToken();
  const passwordHash = await hashPassword(input.password);

  let result: RegistrationResult;
  try {
    result = await callRpc<RegistrationResult>("register_account", {
      p_user_id: userId,
      p_username: input.username,
      p_username_normalized: normalizedUsername(input.username),
      p_password_hash: passwordHash,
      p_session_id: issuedSession.sessionId,
      p_token_hash: issuedSession.tokenHash,
    });
  } catch (error) {
    if (error instanceof PostgrestError && error.status === 409) {
      throw new ApiError("USERNAME_TAKEN", "That username is already registered");
    }
    throw error;
  }

  return {
    token: issuedSession.token,
    session: result.session,
    user: result.user,
  };
}

export async function loginAccount(body: unknown): Promise<AuthResult> {
  const input = loginInput(body);
  const users = await selectRows<LoginUserRow>("users", {
    select: "id,username,role,password_hash",
    username_normalized: `eq.${normalizedUsername(input.username)}`,
    limit: "1",
  });
  const user = users[0];
  if (!user || !(await verifyPassword(input.password, user.password_hash))) {
    throw new ApiError(
      "AUTH_INVALID_CREDENTIALS",
      "Username or password is incorrect",
    );
  }

  const issuedSession = issueSessionToken();
  const result = await callRpc<SessionResult>("replace_account_session", {
    p_user_id: user.id,
    p_session_id: issuedSession.sessionId,
    p_token_hash: issuedSession.tokenHash,
  });

  return {
    token: issuedSession.token,
    session: result.session,
    user: {
      id: user.id,
      username: user.username,
      role: user.role,
    },
  };
}

export async function logoutCurrentToken(token: string): Promise<void> {
  const result = await callRpc<LogoutResult>("logout_account_session", {
    p_token_hash: hashSessionToken(token),
  });

  if (result.status === "ACTIVE" || result.status === "LOGGED_OUT") {
    return;
  }
  if (result.status === "REPLACED") {
    throw new ApiError(
      "AUTH_SESSION_REPLACED",
      "This session was replaced by a newer login",
    );
  }
  throw new ApiError("AUTH_SESSION_INVALID", "Session token is invalid");
}
