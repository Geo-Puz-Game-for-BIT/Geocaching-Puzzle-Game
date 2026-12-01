import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";

import {
  loginAccount,
  logoutCurrentToken,
  registerAccount,
} from "../functions/api/handlers/accounts.ts";
import { hashPassword } from "../functions/api/passwords.ts";
import { hashSessionToken } from "../functions/api/session.ts";

function jsonResponse(body: unknown, status = 200): Response {
  return new Response(JSON.stringify(body), {
    status,
    headers: { "Content-Type": "application/json" },
  });
}

beforeEach(() => {
  process.env.STORAGE_API_BASE = "https://test.example";
  process.env.CLOUDBASE_API_KEY = "test-key";
  process.env.SESSION_TOKEN_PEPPER = "test-pepper";
});

afterEach(() => {
  vi.unstubAllGlobals();
});

describe("account login", () => {
  it("returns the same credentials error when the username does not exist", async () => {
    vi.stubGlobal(
      "fetch",
      vi.fn(async () => jsonResponse([])),
    );

    await expect(
      loginAccount({ username: "missing_user", password: "campus-password-123" }),
    ).rejects.toMatchObject({ code: "AUTH_INVALID_CREDENTIALS" });
  });

  it("returns the same credentials error for a wrong password", async () => {
    const passwordHash = await hashPassword("correct-password");
    vi.stubGlobal(
      "fetch",
      vi.fn(async () =>
        jsonResponse([
          {
            id: "usr_campus",
            username: "campus_player",
            role: "USER",
            password_hash: passwordHash,
          },
        ]),
      ),
    );

    await expect(
      loginAccount({ username: "campus_player", password: "wrong-password" }),
    ).rejects.toMatchObject({ code: "AUTH_INVALID_CREDENTIALS" });
  });

  it("replaces the active session through the atomic RPC and returns a new token", async () => {
    const passwordHash = await hashPassword("campus-password-123");
    let rpcBody: Record<string, unknown> | undefined;
    vi.stubGlobal(
      "fetch",
      vi.fn(async (input: string | URL | Request, init?: RequestInit) => {
        const url = new URL(typeof input === "string" ? input : input.toString());
        if (url.pathname.endsWith("/users")) {
          return jsonResponse([
            {
              id: "usr_campus",
              username: "Campus_Player",
              role: "USER",
              password_hash: passwordHash,
            },
          ]);
        }
        expect(url.pathname).toContain("/rpc/replace_account_session");
        rpcBody = JSON.parse(String(init?.body)) as Record<string, unknown>;
        return jsonResponse({
          session: {
            id: rpcBody.p_session_id,
            issuedAt: "2026-11-30T12:10:00.000Z",
          },
        });
      }),
    );

    const result = await loginAccount({
      username: "Campus_Player",
      password: "campus-password-123",
    });

    expect(rpcBody).toMatchObject({ p_user_id: "usr_campus" });
    expect(String(rpcBody?.p_session_id)).toMatch(/^ses_/);
    expect(String(rpcBody?.p_token_hash)).toMatch(/^[0-9a-f]{64}$/);
    expect(result.user).toEqual({
      id: "usr_campus",
      username: "Campus_Player",
      role: "USER",
    });
    expect(result.token.length).toBeGreaterThanOrEqual(32);
  });

  it("accepts a password whose Unicode length is valid but UTF-16 length exceeds 64", async () => {
    const password = "😀".repeat(40);
    const passwordHash = await hashPassword(password);
    vi.stubGlobal(
      "fetch",
      vi.fn(async (input: string | URL | Request, init?: RequestInit) => {
        const url = new URL(typeof input === "string" ? input : input.toString());
        if (url.pathname.endsWith("/users")) {
          return jsonResponse([
            {
              id: "usr_unicode",
              username: "Unicode_Player",
              role: "USER",
              password_hash: passwordHash,
            },
          ]);
        }
        expect(url.pathname).toContain("/rpc/replace_account_session");
        const body = JSON.parse(String(init?.body)) as Record<string, unknown>;
        return jsonResponse({
          session: {
            id: body.p_session_id,
            issuedAt: "2026-12-01T10:00:00.000Z",
          },
        });
      }),
    );

    const result = await loginAccount({
      username: "Unicode_Player",
      password,
    });

    expect(result.user.id).toBe("usr_unicode");
    expect(result.token.length).toBeGreaterThanOrEqual(32);
  });

  it("can register and then log in with the same Unicode password", async () => {
    const password = "😀".repeat(40);
    let registeredUser:
      | {
          id: string;
          username: string;
          role: "USER";
          password_hash: string;
        }
      | undefined;
    vi.stubGlobal(
      "fetch",
      vi.fn(async (input: string | URL | Request, init?: RequestInit) => {
        const url = new URL(typeof input === "string" ? input : input.toString());
        if (url.pathname.endsWith("/rpc/register_account")) {
          const body = JSON.parse(String(init?.body)) as Record<string, unknown>;
          registeredUser = {
            id: String(body.p_user_id),
            username: String(body.p_username),
            role: "USER",
            password_hash: String(body.p_password_hash),
          };
          return jsonResponse({
            user: {
              id: registeredUser.id,
              username: registeredUser.username,
              role: registeredUser.role,
            },
            session: {
              id: body.p_session_id,
              issuedAt: "2026-12-01T10:00:00.000Z",
            },
          });
        }
        if (url.pathname.endsWith("/users")) {
          return jsonResponse(registeredUser ? [registeredUser] : []);
        }
        expect(url.pathname).toContain("/rpc/replace_account_session");
        const body = JSON.parse(String(init?.body)) as Record<string, unknown>;
        return jsonResponse({
          session: {
            id: body.p_session_id,
            issuedAt: "2026-12-01T10:05:00.000Z",
          },
        });
      }),
    );

    const registered = await registerAccount({
      username: "Unicode_Player",
      password,
    });
    const loggedIn = await loginAccount({
      username: "Unicode_Player",
      password,
    });

    expect(loggedIn.user.id).toBe(registered.user.id);
  });
});

describe("account logout", () => {
  it("hashes the current token and lets the database close an active session", async () => {
    let rpcBody: Record<string, unknown> | undefined;
    vi.stubGlobal(
      "fetch",
      vi.fn(async (input: string | URL | Request, init?: RequestInit) => {
        const url = new URL(typeof input === "string" ? input : input.toString());
        expect(url.pathname).toContain("/rpc/logout_account_session");
        rpcBody = JSON.parse(String(init?.body)) as Record<string, unknown>;
        return jsonResponse({ status: "ACTIVE" });
      }),
    );
    const token = "session-token-value-with-more-than-32-characters";

    await expect(logoutCurrentToken(token)).resolves.toBeUndefined();
    expect(rpcBody?.p_token_hash).toBe(hashSessionToken(token));
  });

  it("treats a repeated logout of the same token as successful", async () => {
    vi.stubGlobal(
      "fetch",
      vi.fn(async () => jsonResponse({ status: "LOGGED_OUT" })),
    );

    await expect(
      logoutCurrentToken("already-logged-out-token"),
    ).resolves.toBeUndefined();
  });

  it("rejects a token whose session was replaced", async () => {
    vi.stubGlobal(
      "fetch",
      vi.fn(async () => jsonResponse({ status: "REPLACED" })),
    );

    await expect(
      logoutCurrentToken("replaced-session-token"),
    ).rejects.toMatchObject({ code: "AUTH_SESSION_REPLACED" });
  });

  it("rejects an unknown token", async () => {
    vi.stubGlobal(
      "fetch",
      vi.fn(async () => jsonResponse({ status: "INVALID" })),
    );

    await expect(
      logoutCurrentToken("unknown-session-token"),
    ).rejects.toMatchObject({ code: "AUTH_SESSION_INVALID" });
  });
});
