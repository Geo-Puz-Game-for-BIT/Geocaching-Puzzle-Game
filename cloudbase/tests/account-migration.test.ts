import { readFileSync } from "node:fs";

import { describe, expect, it } from "vitest";

const migration = readFileSync(
  new URL(
    "../migrations/20261130120000_account_session_and_progress.sql",
    import.meta.url,
  ),
  "utf8",
);

describe("account session and progress migration", () => {
  it("extends existing users without breaking legacy demo rows", () => {
    expect(migration).toContain("ALTER TABLE users");
    expect(migration).toContain("ADD COLUMN IF NOT EXISTS username");
    expect(migration).toContain("ADD COLUMN IF NOT EXISTS username_normalized");
    expect(migration).toContain("ADD COLUMN IF NOT EXISTS password_hash");
    expect(migration).toContain("ADD COLUMN IF NOT EXISTS role");
    expect(migration).toContain("ADD COLUMN IF NOT EXISTS last_login_at");
    expect(migration).not.toMatch(/ALTER COLUMN username SET NOT NULL/);
  });

  it("allows at most one active session per account", () => {
    expect(migration).toContain("CREATE TABLE IF NOT EXISTS user_sessions");
    expect(migration).toContain("uq_user_sessions_active");
    expect(migration).toContain("WHERE revoked_at IS NULL");
  });

  it("creates account-scoped exploration centers with a stable server sequence", () => {
    expect(migration).toContain("CREATE TABLE IF NOT EXISTS exploration_centers");
    expect(migration).toContain("client_id");
    expect(migration).toContain("sync_seq bigint GENERATED ALWAYS AS IDENTITY");
    expect(migration).toContain("UNIQUE (user_id, client_id)");
  });

  it("defines atomic registration, replacement and logout functions", () => {
    expect(migration).toContain("FUNCTION register_account");
    expect(migration).toContain("FUNCTION replace_account_session");
    expect(migration).toContain("FUNCTION logout_account_session");
    expect(migration).toContain("FOR UPDATE");
  });
});
