import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";

import { registerAccount } from "../functions/api/handlers/accounts.ts";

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

describe("account registration", () => {
  it("normalizes the username and issues a session through the atomic registration RPC", async () => {
    let rpcBody: Record<string, unknown> | undefined;
    vi.stubGlobal(
      "fetch",
      vi.fn(async (input: string | URL | Request, init?: RequestInit) => {
        const url = new URL(typeof input === "string" ? input : input.toString());
        expect(url.pathname).toContain("/rpc/register_account");
        expect(init?.method).toBe("POST");
        rpcBody = JSON.parse(String(init?.body)) as Record<string, unknown>;
        return jsonResponse({
          user: {
            id: rpcBody.p_user_id,
            username: rpcBody.p_username,
            role: "USER",
          },
          session: {
            id: rpcBody.p_session_id,
            issuedAt: "2026-11-30T12:00:00.000Z",
          },
        });
      }),
    );

    const result = await registerAccount({
      username: "Campus123",
      password: "campus-password-123",
    });

    expect(rpcBody).toMatchObject({
      p_username: "Campus123",
      p_username_normalized: "campus123",
    });
    expect(String(rpcBody?.p_user_id)).toMatch(/^usr_/);
    expect(String(rpcBody?.p_session_id)).toMatch(/^ses_/);
    expect(String(rpcBody?.p_password_hash)).toMatch(/^scrypt\$/);
    expect(String(rpcBody?.p_token_hash)).toMatch(/^[0-9a-f]{64}$/);
    expect(result.token.length).toBeGreaterThanOrEqual(32);
    expect(result.user).toEqual({
      id: String(rpcBody?.p_user_id),
      username: "Campus123",
      role: "USER",
    });
    expect(result.session.id).toBe(String(rpcBody?.p_session_id));
  });

  it("rejects an invalid username before calling the database", async () => {
    const fetchMock = vi.fn();
    vi.stubGlobal("fetch", fetchMock);

    await expect(
      registerAccount({ username: "bad-name", password: "campus-password-123" }),
    ).rejects.toMatchObject({ code: "USERNAME_INVALID" });
    expect(fetchMock).not.toHaveBeenCalled();
  });

  it("accepts pure numeric and pure alphabetic usernames", async () => {
    vi.stubGlobal(
      "fetch",
      vi.fn(async (input: string | URL | Request, init?: RequestInit) => {
        const url = new URL(typeof input === "string" ? input : input.toString());
        expect(url.pathname).toContain("/rpc/register_account");
        const rpcBody = JSON.parse(String(init?.body)) as Record<string, unknown>;
        return jsonResponse({
          user: {
            id: rpcBody.p_user_id,
            username: rpcBody.p_username,
            role: "USER",
          },
          session: {
            id: rpcBody.p_session_id,
            issuedAt: "2026-11-30T12:00:00.000Z",
          },
        });
      }),
    );

    await expect(
      registerAccount({ username: "1120243266", password: "campus-password-123" }),
    ).resolves.toMatchObject({ user: { username: "1120243266" } });
    await expect(
      registerAccount({ username: "CampusUser", password: "campus-password-123" }),
    ).resolves.toMatchObject({ user: { username: "CampusUser" } });
  });

  it("rejects a password outside the frozen length rule", async () => {
    const fetchMock = vi.fn();
    vi.stubGlobal("fetch", fetchMock);

    await expect(
      registerAccount({ username: "campus123", password: "short" }),
    ).rejects.toMatchObject({ code: "PASSWORD_INVALID" });
    expect(fetchMock).not.toHaveBeenCalled();
  });

  it("maps a registration uniqueness conflict to USERNAME_TAKEN", async () => {
    vi.stubGlobal(
      "fetch",
      vi.fn(async () =>
        jsonResponse(
          { message: "duplicate key value violates unique constraint" },
          409,
        ),
      ),
    );

    await expect(
      registerAccount({
        username: "Campus123",
        password: "campus-password-123",
      }),
    ).rejects.toMatchObject({ code: "USERNAME_TAKEN" });
  });
});
