import { readFileSync } from "node:fs";

import { describe, expect, it } from "vitest";

const migration = readFileSync(
  new URL(
    "../migrations/20261207090000_shift_south_boya_north_10m_again.sql",
    import.meta.url,
  ),
  "utf8",
);

describe("second Boya north shift migration", () => {
  it("moves only the Boya center and leaves its check-in area unchanged", () => {
    expect(migration).toContain("latitude = 39.726341");
    expect(migration).toContain("longitude = 116.169149");
    expect(migration).toContain("coordinate_verified = false");
    expect(migration).not.toContain("check_in_area =");
    expect(migration).not.toContain("39.726251");
  });

  it("records the applied migration version", () => {
    expect(migration).toContain("20261207090000");
    expect(migration).toContain("shift_south_boya_north_10m_again");
  });
});
