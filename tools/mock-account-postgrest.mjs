import http from "node:http";
import { URL } from "node:url";

const port = Number(process.env.MOCK_POSTGREST_PORT ?? "54321");
const users = new Map();
const sessions = new Map();

function json(response, status, body) {
  response.writeHead(status, { "Content-Type": "application/json" });
  response.end(JSON.stringify(body));
}

async function body(request) {
  const chunks = [];
  for await (const chunk of request) chunks.push(chunk);
  return chunks.length ? JSON.parse(Buffer.concat(chunks).toString("utf8")) : {};
}

function findByNormalized(value) {
  return [...users.values()].find((user) => user.username_normalized === value);
}

const server = http.createServer(async (request, response) => {
  const url = new URL(request.url ?? "/", `http://${request.headers.host}`);
  const path = url.pathname;

  try {
    if (path.endsWith("/rpc/register_account") && request.method === "POST") {
      const input = await body(request);
      if (findByNormalized(input.p_username_normalized)) {
        json(response, 409, { message: "duplicate username" });
        return;
      }
      const issuedAt = new Date().toISOString();
      users.set(input.p_user_id, {
        id: input.p_user_id,
        username: input.p_username,
        username_normalized: input.p_username_normalized,
        password_hash: input.p_password_hash,
        role: "USER",
      });
      sessions.set(input.p_token_hash, {
        id: input.p_session_id,
        user_id: input.p_user_id,
        created_at: issuedAt,
        revoked_at: null,
        revocation_reason: null,
      });
      json(response, 200, {
        user: { id: input.p_user_id, username: input.p_username, role: "USER" },
        session: { id: input.p_session_id, issuedAt },
      });
      return;
    }

    if (path.endsWith("/rpc/replace_account_session") && request.method === "POST") {
      const input = await body(request);
      if (!users.has(input.p_user_id)) {
        json(response, 500, { message: "ACCOUNT_NOT_FOUND" });
        return;
      }
      const issuedAt = new Date().toISOString();
      for (const session of sessions.values()) {
        if (session.user_id === input.p_user_id && session.revoked_at === null) {
          session.revoked_at = issuedAt;
          session.revocation_reason = "REPLACED";
        }
      }
      sessions.set(input.p_token_hash, {
        id: input.p_session_id,
        user_id: input.p_user_id,
        created_at: issuedAt,
        revoked_at: null,
        revocation_reason: null,
      });
      json(response, 200, {
        session: { id: input.p_session_id, issuedAt },
      });
      return;
    }

    if (path.endsWith("/rpc/logout_account_session") && request.method === "POST") {
      const input = await body(request);
      const session = sessions.get(input.p_token_hash);
      if (!session) {
        json(response, 200, { status: "INVALID" });
        return;
      }
      if (session.revoked_at === null) {
        session.revoked_at = new Date().toISOString();
        session.revocation_reason = "LOGGED_OUT";
        json(response, 200, { status: "ACTIVE" });
        return;
      }
      json(response, 200, { status: session.revocation_reason ?? "INVALID" });
      return;
    }

    if (path.endsWith("/users") && request.method === "GET") {
      const id = url.searchParams.get("id")?.replace(/^eq\./, "");
      const normalized = url.searchParams.get("username_normalized")?.replace(/^eq\./, "");
      const user = id ? users.get(id) : normalized ? findByNormalized(normalized) : undefined;
      json(response, 200, user ? [user] : []);
      return;
    }

    if (path.endsWith("/user_sessions") && request.method === "GET") {
      const hash = url.searchParams.get("token_hash")?.replace(/^eq\./, "");
      const session = hash ? sessions.get(hash) : undefined;
      json(response, 200, session ? [session] : []);
      return;
    }

    if (path.endsWith("/puzzles")) {
      json(response, 200, [{ id: "puzzle_liangxiang_campus" }]);
      return;
    }

    if (path.endsWith("/exploration_centers") || path.endsWith("/checkins") || path.endsWith("/fragment_grants")) {
      json(response, 200, []);
      return;
    }

    json(response, 404, { message: `Unhandled mock path: ${request.method} ${path}` });
  } catch (error) {
    json(response, 500, { message: error instanceof Error ? error.message : String(error) });
  }
});

server.listen(port, "127.0.0.1", () => {
  console.log(`mock postgrest listening on 127.0.0.1:${port}`);
});
