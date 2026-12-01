import { request as httpRequest } from "node:http";
import type { AddressInfo } from "node:net";

import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";

import { createApp } from "../functions/api/app.ts";

interface RawResponse {
  status: number;
  headers: Record<string, string | string[] | undefined>;
  body: string;
}

function jsonResponse(body: unknown, status = 200): Response {
  return new Response(JSON.stringify(body), {
    status,
    headers: { "Content-Type": "application/json" },
  });
}

function call(
  baseUrl: string,
  path: string,
  options: {
    method?: string;
    body?: unknown;
    authorization?: string;
  } = {},
): Promise<RawResponse> {
  return new Promise((resolve, reject) => {
    const payload =
      options.body === undefined ? undefined : JSON.stringify(options.body);
    const request = httpRequest(
      `${baseUrl}${path}`,
      {
        method: options.method ?? "GET",
        headers: {
          ...(options.authorization
            ? { Authorization: options.authorization }
            : {}),
          "X-Request-Id": "123e4567-e89b-42d3-a456-426614174000",
          ...(payload ? { "Content-Type": "application/json" } : {}),
        },
      },
      (response) => {
        const chunks: Buffer[] = [];
        response.on("data", (chunk: Buffer) => chunks.push(chunk));
        response.on("end", () => {
          resolve({
            status: response.statusCode ?? 0,
            headers: response.headers,
            body: Buffer.concat(chunks).toString("utf8"),
          });
        });
      },
    );
    request.on("error", reject);
    request.end(payload);
  });
}

async function withServer<T>(run: (baseUrl: string) => Promise<T>): Promise<T> {
  const server = createApp();
  await new Promise<void>((resolve) => server.listen(0, "127.0.0.1", resolve));
  const address = server.address() as AddressInfo;
  try {
    return await run(`http://127.0.0.1:${String(address.port)}`);
  } finally {
    await new Promise<void>((resolve, reject) =>
      server.close((error) => (error ? reject(error) : resolve())),
    );
  }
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

describe("account routes", () => {
  it("returns 201 from public registration", async () => {
    vi.stubGlobal(
      "fetch",
      vi.fn(async (input: string | URL | Request, init?: RequestInit) => {
        const url = new URL(typeof input === "string" ? input : input.toString());
        expect(url.pathname).toContain("/rpc/register_account");
        const body = JSON.parse(String(init?.body)) as Record<string, unknown>;
        return jsonResponse({
          user: {
            id: body.p_user_id,
            username: body.p_username,
            role: "USER",
          },
          session: {
            id: body.p_session_id,
            issuedAt: "2026-11-30T12:00:00.000Z",
          },
        });
      }),
    );

    await withServer(async (baseUrl) => {
      const response = await call(baseUrl, "/api/v1/auth/register", {
        method: "POST",
        body: {
          username: "Campus_Player",
          password: "campus-password-123",
        },
      });

      expect(response.status).toBe(201);
      const parsed = JSON.parse(response.body) as {
        data: { token: string; user: { username: string } };
      };
      expect(parsed.data.token.length).toBeGreaterThanOrEqual(32);
      expect(parsed.data.user.username).toBe("Campus_Player");
    });
  });

  it("returns the account and session from GET /auth/session", async () => {
    vi.stubGlobal(
      "fetch",
      vi.fn(async (input: string | URL | Request) => {
        const url = new URL(typeof input === "string" ? input : input.toString());
        if (url.pathname.endsWith("/user_sessions")) {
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

    await withServer(async (baseUrl) => {
      const response = await call(baseUrl, "/api/v1/auth/session", {
        authorization: "Bearer account-token",
      });

      expect(response.status).toBe(200);
      expect(JSON.parse(response.body)).toMatchObject({
        data: {
          session: { id: "ses_active" },
          user: { id: "usr_campus", username: "Campus_Player" },
        },
      });
    });
  });

  it("returns 204 with no JSON body after logout", async () => {
    vi.stubGlobal(
      "fetch",
      vi.fn(async (input: string | URL | Request) => {
        const url = new URL(typeof input === "string" ? input : input.toString());
        expect(url.pathname).toContain("/rpc/logout_account_session");
        return jsonResponse({ status: "ACTIVE" });
      }),
    );

    await withServer(async (baseUrl) => {
      const response = await call(baseUrl, "/api/v1/auth/logout", {
        method: "POST",
        authorization: "Bearer account-token",
      });

      expect(response.status).toBe(204);
      expect(response.body).toBe("");
      expect(response.headers["x-request-id"]).toBe(
        "123e4567-e89b-42d3-a456-426614174000",
      );
    });
  });

  it("allows account sessions to read progress", async () => {
    vi.stubGlobal(
      "fetch",
      vi.fn(async (input: string | URL | Request) => {
        const url = new URL(typeof input === "string" ? input : input.toString());
        const table = url.pathname.split("/").pop();
        if (table === "user_sessions") {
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
        if (table === "users") {
          return jsonResponse([
            { id: "usr_campus", username: "Campus_Player", role: "USER" },
          ]);
        }
        if (table === "puzzles") {
          return jsonResponse([{ id: "puzzle_liangxiang_campus" }]);
        }
        return jsonResponse([]);
      }),
    );

    await withServer(async (baseUrl) => {
      const response = await call(baseUrl, "/api/v1/progress", {
        authorization: "Bearer account-token",
      });

      expect(response.status).toBe(200);
      expect(JSON.parse(response.body)).toMatchObject({
        data: {
          explorationCenters: [],
          completedLandmarkIds: [],
          puzzleSummaries: [
            {
              puzzleId: "puzzle_liangxiang_campus",
              totalFragmentCount: 12,
            },
          ],
        },
      });
    });
  });

  it("rejects demo tokens from account-only progress", async () => {
    await withServer(async (baseUrl) => {
      const response = await call(baseUrl, "/api/v1/progress", {
        authorization: "Bearer legacy-token",
      });

      expect(response.status).toBe(401);
      expect(JSON.parse(response.body)).toMatchObject({
        error: { code: "AUTH_DEMO_DISABLED" },
      });
    });
  });

  it("rejects registration and login before database access in DEMO mode", async () => {
    process.env.AUTH_MODE = "DEMO";
    const fetchMock = vi.fn();
    vi.stubGlobal("fetch", fetchMock);

    await withServer(async (baseUrl) => {
      const registration = await call(baseUrl, "/api/v1/auth/register", {
        method: "POST",
        body: {
          username: "Demo_Blocked",
          password: "campus-password-123",
        },
      });
      const login = await call(baseUrl, "/api/v1/auth/login", {
        method: "POST",
        body: {
          username: "Demo_Blocked",
          password: "campus-password-123",
        },
      });

      expect(registration.status).toBe(401);
      expect(registration.body).toContain('"code":"AUTH_REQUIRED"');
      expect(login.status).toBe(401);
      expect(login.body).toContain('"code":"AUTH_REQUIRED"');
      expect(fetchMock).not.toHaveBeenCalled();
    });
  });

  it("keeps registration available in ACCOUNT mode without a demo token", async () => {
    process.env.AUTH_MODE = "ACCOUNT";
    delete process.env.DEMO_AUTH_TOKEN;
    vi.stubGlobal(
      "fetch",
      vi.fn(async (input: string | URL | Request, init?: RequestInit) => {
        const url = new URL(typeof input === "string" ? input : input.toString());
        expect(url.pathname).toContain("/rpc/register_account");
        const body = JSON.parse(String(init?.body)) as Record<string, unknown>;
        return jsonResponse({
          user: {
            id: body.p_user_id,
            username: body.p_username,
            role: "USER",
          },
          session: {
            id: body.p_session_id,
            issuedAt: "2026-12-01T10:00:00.000Z",
          },
        });
      }),
    );

    await withServer(async (baseUrl) => {
      const response = await call(baseUrl, "/api/v1/auth/register", {
        method: "POST",
        body: {
          username: "Account_Mode",
          password: "campus-password-123",
        },
      });

      expect(response.status).toBe(201);
    });
  });
});
