import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";

import {
  authenticateAuthorization,
  requireAccountPrincipal,
} from "../functions/api/auth.ts";
import { hashSessionToken } from "../functions/api/session.ts";

function jsonResponse(body: unknown, status = 200): Response {
  return new Response(JSON.stringify(body), {
    status,
    headers: { "Content-Type": "application/json" },
  });
}

beforeEach(() => {
  process.env.AUTH_MODE = "HYBRID";
  process.env.DEMO_AUTH_TOKEN = "legacy-token";
  process.env.DEMO_USER_ID = "usr_demo01";
  process.env.SESSION_TOKEN_PEPPER = "test-pepper";
  process.env.STORAGE_API_BASE = "https://test.example";
  process.env.CLOUDBASE_API_KEY = "test-key";
});

afterEach(() => {
  vi.unstubAllGlobals();
});

describe("request authentication", () => {
  it("accepts the configured demo token in HYBRID mode", async () => {
    await expect(
      authenticateAuthorization("Bearer legacy-token"),
    ).resolves.toEqual({ kind: "DEMO", userId: "usr_demo01" });
  });

  it("resolves a real session to its token owner and session id", async () => {
    const token = "active-account-token";
    vi.stubGlobal(
      "fetch",
      vi.fn(async (input: string | URL | Request) => {
        const url = new URL(typeof input === "string" ? input : input.toString());
        if (url.pathname.endsWith("/user_sessions")) {
          expect(url.searchParams.get("token_hash")).toBe(`eq.${hashSessionToken(token)}`);
          return jsonResponse([
            {
              id: "ses_active",
              user_id: "usr_campus",
              created_at: "2026-11-30T12:00:00.000Z",
              revoked_at: null,
              revocation_reason: null,
            },
          ]);
        }
        if (url.pathname.endsWith("/users")) {
          return jsonResponse([
            {
              id: "usr_campus",
              username: "Campus_Player",
              role: "USER",
            },
          ]);
        }
        return jsonResponse([]);
      }),
    );

    await expect(
      authenticateAuthorization(`Bearer ${token}`),
    ).resolves.toEqual({
      kind: "ACCOUNT",
      userId: "usr_campus",
      sessionId: "ses_active",
      issuedAt: "2026-11-30T12:00:00.000Z",
      account: {
        id: "usr_campus",
        username: "Campus_Player",
        role: "USER",
      },
    });
  });

  it("maps a replaced session to AUTH_SESSION_REPLACED", async () => {
    vi.stubGlobal(
      "fetch",
      vi.fn(async () =>
        jsonResponse([
          {
            id: "ses_old",
            user_id: "usr_campus",
            created_at: "2026-11-30T12:00:00.000Z",
            revoked_at: "2026-11-30T12:01:00.000Z",
            revocation_reason: "REPLACED",
          },
        ]),
      ),
    );

    await expect(
      authenticateAuthorization("Bearer replaced-token"),
    ).rejects.toMatchObject({ code: "AUTH_SESSION_REPLACED" });
  });

  it("maps a logged-out session to AUTH_SESSION_LOGGED_OUT", async () => {
    vi.stubGlobal(
      "fetch",
      vi.fn(async () =>
        jsonResponse([
          {
            id: "ses_old",
            user_id: "usr_campus",
            created_at: "2026-11-30T12:00:00.000Z",
            revoked_at: "2026-11-30T12:01:00.000Z",
            revocation_reason: "LOGGED_OUT",
          },
        ]),
      ),
    );

    await expect(
      authenticateAuthorization("Bearer logged-out-token"),
    ).rejects.toMatchObject({ code: "AUTH_SESSION_LOGGED_OUT" });
  });

  it("rejects demo authentication in ACCOUNT mode", async () => {
    process.env.AUTH_MODE = "ACCOUNT";

    await expect(
      authenticateAuthorization("Bearer legacy-token"),
    ).rejects.toMatchObject({ code: "AUTH_DEMO_DISABLED" });
  });

  it("requires a bearer token for protected operations", async () => {
    await expect(authenticateAuthorization(undefined)).rejects.toMatchObject({
      code: "AUTH_REQUIRED",
    });
  });

  it("prevents demo principals from using account-only operations", () => {
    expect(() =>
      requireAccountPrincipal({ kind: "DEMO", userId: "usr_demo01" }),
    ).toThrowError(expect.objectContaining({ code: "AUTH_DEMO_DISABLED" }));
  });
});
