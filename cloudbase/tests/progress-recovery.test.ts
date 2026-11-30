import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";

import { getProgress } from "../functions/api/handlers/progress.ts";

function jsonResponse(body: unknown, status = 200): Response {
  return new Response(JSON.stringify(body), {
    status,
    headers: { "Content-Type": "application/json" },
  });
}

const fragments = Array.from({ length: 12 }, (_, index) => ({
  id: `fragment_${String(index)}`,
}));

function installProgressFetch(): void {
  vi.stubGlobal(
    "fetch",
    vi.fn(async (input: string | URL | Request) => {
      const url = new URL(typeof input === "string" ? input : input.toString());
      const table = url.pathname.split("/").pop();

      if (table === "exploration_centers") {
        expect(url.searchParams.get("user_id")).toBe("eq.usr_a");
        const after = url.searchParams.get("sync_seq");
        const page = [
          {
            client_id: "exp_first",
            sync_seq: 1,
            latitude: 39.73,
            longitude: 116.17,
            accuracy_meters: 8,
            observed_at: "2026-11-30T10:00:00.000Z",
          },
          {
            client_id: "exp_second",
            sync_seq: 2,
            latitude: 39.74,
            longitude: 116.18,
            accuracy_meters: 9,
            observed_at: "2026-11-30T10:01:00.000Z",
          },
        ].filter((row) => !after || row.sync_seq > Number(after.slice(3)));
        return jsonResponse(page.slice(0, Number(url.searchParams.get("limit"))));
      }

      if (table === "checkins") {
        expect(url.searchParams.get("user_id")).toBe("eq.usr_a");
        return jsonResponse([{ landmark_id: "lmk_north_lake" }]);
      }

      if (table === "puzzles") {
        return jsonResponse([
          {
            id: "puzzle_liangxiang_campus",
            name: "良乡校区探索图",
          },
        ]);
      }

      if (table === "fragments") {
        return jsonResponse(fragments);
      }

      if (table === "fragment_grants") {
        expect(url.searchParams.get("user_id")).toBe("eq.usr_a");
        return jsonResponse([{ fragment_id: "fragment_0" }]);
      }

      return jsonResponse([]);
    }),
  );
}

beforeEach(() => {
  process.env.STORAGE_API_BASE = "https://test.example";
  process.env.CLOUDBASE_API_KEY = "test-key";
});

afterEach(() => {
  vi.unstubAllGlobals();
});

describe("account progress recovery", () => {
  it("returns a stable first page with an opaque continuation cursor", async () => {
    installProgressFetch();

    const progress = await getProgress("usr_a", {
      cursor: null,
      limit: 1,
    });

    expect(progress.explorationCenters).toEqual([
      {
        clientId: "exp_first",
        syncSeq: 1,
        point: { latitude: 39.73, longitude: 116.17 },
        accuracyMeters: 8,
        observedAt: "2026-11-30T10:00:00.000Z",
      },
    ]);
    expect(progress.nextCursor).toEqual(expect.any(String));
    expect(progress.completedLandmarkIds).toEqual(["lmk_north_lake"]);
    expect(progress.puzzleSummaries).toEqual([
      {
        puzzleId: "puzzle_liangxiang_campus",
        completed: false,
        ownedFragmentCount: 1,
        totalFragmentCount: 12,
      },
    ]);
  });

  it("continues after the last sync sequence without repeating the first row", async () => {
    installProgressFetch();
    const first = await getProgress("usr_a", { cursor: null, limit: 1 });

    const second = await getProgress("usr_a", {
      cursor: first.nextCursor,
      limit: 1,
    });

    expect(second.explorationCenters.map((center) => center.clientId)).toEqual([
      "exp_second",
    ]);
    expect(second.nextCursor).toBeNull();
  });

  it("rejects a malformed cursor instead of silently restarting", async () => {
    installProgressFetch();

    await expect(
      getProgress("usr_a", { cursor: "not-a-cursor", limit: 100 }),
    ).rejects.toMatchObject({ code: "INVALID_REQUEST" });
  });
});
