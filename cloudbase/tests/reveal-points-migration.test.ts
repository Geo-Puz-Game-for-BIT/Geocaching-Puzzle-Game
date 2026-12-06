import { readFileSync } from "node:fs";

import { describe, expect, it } from "vitest";

const migration = readFileSync(
  new URL(
    "../migrations/20261206100000_add_reveal_points_and_apply_boya_shift.sql",
    import.meta.url,
  ),
  "utf8",
);

describe("landmark reveal points repair migration", () => {
  it("adds reveal points without overwriting existing check-in ranges", () => {
    expect(migration).toContain("ADD COLUMN IF NOT EXISTS reveal_points jsonb");
    expect(migration).toContain("DEFAULT '[]'::jsonb");
    expect(migration).toContain("lmk_north_lake");
    expect(migration).toContain("39.735705");
    expect(migration).toContain("39.734873");
    expect(migration).toContain("39.734074");
    expect(migration).not.toContain("check_in_area =");
  });

  it("applies the pending Boya north shift without touching other landmark centers", () => {
    expect(migration).toContain("39.726251");
    expect(migration).toContain("116.169149");
    expect(migration).not.toContain("39.726161");
    expect(migration.match(/UPDATE landmarks SET/gi)).toHaveLength(2);
    expect(migration).toContain("INSERT INTO cloudbase_migrations.schema_migrations");
  });
});
