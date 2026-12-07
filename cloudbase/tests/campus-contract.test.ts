import { readFileSync } from "node:fs";

import { describe, expect, it } from "vitest";

import {
  validateCampusContract,
  type CampusCatalogFixture,
} from "../scripts/campus-contract.ts";

const fixture = JSON.parse(
  readFileSync(
    new URL("../../docs/api/fixtures/campus-catalog.json", import.meta.url),
    "utf8",
  ),
) as CampusCatalogFixture;
const androidCatalog = readFileSync(
  new URL(
    "../../android-app/app/src/main/java/com/bitse/geotreasure/core/model/LiangxiangTreasureCatalog.kt",
    import.meta.url,
  ),
  "utf8",
);
const coordinateMigration = readFileSync(
  new URL(
    "../migrations/20261110180000_update_liangxiang_landmark_coordinates.sql",
    import.meta.url,
  ),
  "utf8",
);
const boyaFineTuneMigration = readFileSync(
  new URL(
    "../migrations/20261206090000_shift_south_boya_north_10m.sql",
    import.meta.url,
  ),
  "utf8",
);
const boyaSecondShiftMigration = readFileSync(
  new URL(
    "../migrations/20261207090000_shift_south_boya_north_10m_again.sql",
    import.meta.url,
  ),
  "utf8",
);

function mutatedFixture(): CampusCatalogFixture {
  return structuredClone(fixture);
}

describe("canonical campus contract", () => {
  it("accepts the confirmed 12-piece fixture", () => {
    expect(() => validateCampusContract(mutatedFixture(), androidCatalog)).not.toThrow();
  });

  it("keeps the database coordinate migration aligned with the canonical fixture", () => {
    const entries = [...coordinateMigration.matchAll(/\('(?<id>lmk_[a-z_]+)',\s*(?<latitude>[0-9.]+),\s*(?<longitude>[0-9.]+),/g)]
      .map((match) => ({
        id: match.groups!.id,
        latitude: Number(match.groups!.latitude),
        longitude: Number(match.groups!.longitude),
      }));
    const overrideMigrations = [boyaFineTuneMigration, boyaSecondShiftMigration];
    const effective = entries.map((entry) => {
      let current = entry;
      for (const migration of overrideMigrations) {
        const override = [...migration.matchAll(
          /UPDATE landmarks SET\s+latitude = (?<latitude>[0-9.]+),\s+longitude = (?<longitude>[0-9.]+),[\s\S]*?WHERE id = '(?<id>lmk_[a-z_]+)';/g,
        )].find((match) => match.groups!.id === current.id);
        if (override) {
          current = {
            id: current.id,
            latitude: Number(override.groups!.latitude),
            longitude: Number(override.groups!.longitude),
          };
        }
      }
      return current;
    });
    const expected = fixture.landmarks.map(({ id, latitude, longitude }) => ({ id, latitude, longitude }));

    expect(effective).toHaveLength(12);
    expect(effective.sort((a, b) => a.id.localeCompare(b.id))).toEqual(
      expected.sort((a, b) => a.id.localeCompare(b.id)),
    );
  });

  it("rejects swapped piece indexes", () => {
    const invalid = mutatedFixture();
    const north = invalid.sections[0];
    [north.fragments[0].pieceIndex, north.fragments[1].pieceIndex] = [
      north.fragments[1].pieceIndex,
      north.fragments[0].pieceIndex,
    ];

    expect(() => validateCampusContract(invalid, androidCatalog)).toThrow(/pieceIndex/i);
  });

  it("rejects a fragment in the wrong campus section", () => {
    const invalid = mutatedFixture();
    invalid.sections[0].campusZone = "EAST";

    expect(() => validateCampusContract(invalid, androidCatalog)).toThrow(/campusZone|section/i);
  });

  it("rejects mismatched landmark, fragment, or task IDs", () => {
    const invalid = mutatedFixture();
    invalid.sections[0].fragments[0].landmarkId = "lmk_other";
    invalid.sections[0].fragments[0].id = "fragment_other";
    invalid.sections[0].fragments[0].taskId = "task_other";

    expect(() => validateCampusContract(invalid, androidCatalog)).toThrow(/landmarkId|fragment|task/i);
  });

  it("rejects coordinates that do not match the Android baseline", () => {
    const invalid = mutatedFixture();
    invalid.landmarks[0].latitude = 0;

    expect(() => validateCampusContract(invalid, androidCatalog)).toThrow(/latitude|coordinate/i);
  });
});
