import { randomUUID } from "node:crypto";

import { afterEach, describe, expect, it } from "vitest";

import {
  callRpc,
  deleteRows,
  insertRow,
  PostgrestError,
  selectRows,
} from "../functions/api/db.ts";
import { getProgress } from "../functions/api/handlers/progress.ts";

const runDatabaseIntegration = process.env.RUN_DATABASE_INTEGRATION === "1";
const createdUserIds: string[] = [];

function hex(character: string): string {
  return character.repeat(64);
}

async function createAccount(username: string): Promise<{
  userId: string;
  sessionId: string;
  tokenHash: string;
}> {
  const suffix = randomUUID().replaceAll("-", "").slice(0, 12);
  const userId = `usr_itest_account_${suffix}`;
  const sessionId = `ses_${randomUUID().replaceAll("-", "")}`;
  const tokenHash = hex(suffix[0] ?? "a");
  createdUserIds.push(userId);
  await callRpc("register_account", {
    p_user_id: userId,
    p_username: username,
    p_username_normalized: username.toLowerCase(),
    p_password_hash: "scrypt$test",
    p_session_id: sessionId,
    p_token_hash: tokenHash,
  });
  return { userId, sessionId, tokenHash };
}

afterEach(async () => {
  if (!runDatabaseIntegration) {
    return;
  }
  for (const userId of createdUserIds.splice(0)) {
    await deleteRows("users", { id: `eq.${userId}` });
  }
});

describe.skipIf(!runDatabaseIntegration)("account PostgreSQL integration", () => {
  it("allows one active session and records replacement and logout reasons", async () => {
    const account = await createAccount(
      `itest_${randomUUID().replaceAll("-", "").slice(0, 10)}`,
    );
    const replacementSessionId = `ses_${randomUUID().replaceAll("-", "")}`;
    const replacementHash = hex("b");

    await callRpc("replace_account_session", {
      p_user_id: account.userId,
      p_session_id: replacementSessionId,
      p_token_hash: replacementHash,
    });

    const sessions = await selectRows<{
      id: string;
      revoked_at: string | null;
      revocation_reason: string | null;
    }>("user_sessions", {
      select: "id,revoked_at,revocation_reason",
      user_id: `eq.${account.userId}`,
      order: "created_at.asc",
    });

    expect(sessions).toHaveLength(2);
    expect(sessions[0]).toMatchObject({
      id: account.sessionId,
      revocation_reason: "REPLACED",
    });
    expect(sessions[0]?.revoked_at).toEqual(expect.any(String));
    expect(sessions[1]).toMatchObject({
      id: replacementSessionId,
      revoked_at: null,
    });

    await expect(
      insertRow("user_sessions", {
        id: `ses_${randomUUID().replaceAll("-", "")}`,
        user_id: account.userId,
        token_hash: hex("c"),
      }),
    ).rejects.toBeInstanceOf(PostgrestError);

    await expect(
      callRpc("logout_account_session", { p_token_hash: replacementHash }),
    ).resolves.toEqual({ status: "ACTIVE" });
    await expect(
      callRpc("logout_account_session", { p_token_hash: replacementHash }),
    ).resolves.toEqual({ status: "LOGGED_OUT" });
  });

  it("isolates exploration centers by account and restores them in sequence order", async () => {
    const accountA = await createAccount(
      `itest_a_${randomUUID().replaceAll("-", "").slice(0, 8)}`,
    );
    const accountB = await createAccount(
      `itest_b_${randomUUID().replaceAll("-", "").slice(0, 8)}`,
    );
    await insertRow("exploration_centers", {
      id: `expc_${randomUUID().replaceAll("-", "")}`,
      user_id: accountA.userId,
      client_id: "exp_a_one",
      latitude: 39.73,
      longitude: 116.17,
      accuracy_meters: 8,
      observed_at: "2026-11-30T10:00:00.000Z",
    });
    await insertRow("exploration_centers", {
      id: `expc_${randomUUID().replaceAll("-", "")}`,
      user_id: accountB.userId,
      client_id: "exp_b_one",
      latitude: 39.74,
      longitude: 116.18,
      accuracy_meters: 9,
      observed_at: "2026-11-30T10:01:00.000Z",
    });

    const progressA = await getProgress(accountA.userId, {
      cursor: null,
      limit: 100,
    });
    const progressB = await getProgress(accountB.userId, {
      cursor: null,
      limit: 100,
    });

    expect(progressA.explorationCenters.map((center) => center.clientId)).toEqual([
      "exp_a_one",
    ]);
    expect(progressB.explorationCenters.map((center) => center.clientId)).toEqual([
      "exp_b_one",
    ]);
    expect(progressA.completedLandmarkIds).toEqual([]);
    expect(progressB.completedLandmarkIds).toEqual([]);
  });
});
