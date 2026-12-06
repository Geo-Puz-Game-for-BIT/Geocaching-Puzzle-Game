import { selectRows } from "../db.ts";
import { ApiError } from "../errors.ts";

const DEFAULT_PAGE_SIZE = 100;
const MAX_PAGE_SIZE = 200;
const CANONICAL_PUZZLE_ID = "puzzle_liangxiang_campus";
const TOTAL_FRAGMENT_COUNT = 12;

interface ExplorationCenterRow {
  client_id: string;
  sync_seq: number;
  latitude: number;
  longitude: number;
  accuracy_meters: number;
  observed_at: string;
}

interface CheckInLandmarkRow {
  landmark_id: string;
}

interface PuzzleRow {
  id: string;
}

interface GrantRow {
  fragment_id: string;
}

export interface ExplorationCenter {
  clientId: string;
  syncSeq: number;
  point: {
    latitude: number;
    longitude: number;
  };
  accuracyMeters: number;
  observedAt: string;
}

export interface PuzzleSummary {
  puzzleId: string;
  completed: boolean;
  ownedFragmentCount: number;
  totalFragmentCount: number;
}

export interface ProgressData {
  explorationCenters: ExplorationCenter[];
  nextCursor: string | null;
  completedLandmarkIds: string[];
  puzzleSummaries: PuzzleSummary[];
}

interface ProgressOptions {
  cursor: string | null;
  limit: number;
}

function decodeCursor(cursor: string | null): number | null {
  if (cursor === null || cursor === "") {
    return null;
  }
  try {
    const parsed = JSON.parse(Buffer.from(cursor, "base64url").toString("utf8")) as {
      syncSeq?: unknown;
    };
    if (
      typeof parsed.syncSeq !== "number" ||
      !Number.isSafeInteger(parsed.syncSeq) ||
      parsed.syncSeq < 1
    ) {
      throw new Error("invalid syncSeq");
    }
    return parsed.syncSeq;
  } catch {
    throw new ApiError("INVALID_REQUEST", "Progress cursor is invalid");
  }
}

function encodeCursor(syncSeq: number): string {
  return Buffer.from(JSON.stringify({ syncSeq }), "utf8").toString("base64url");
}

function normalizeLimit(limit: number): number {
  if (!Number.isInteger(limit) || limit < 1 || limit > MAX_PAGE_SIZE) {
    throw new ApiError(
      "INVALID_REQUEST",
      `Progress limit must be between 1 and ${String(MAX_PAGE_SIZE)}`,
    );
  }
  return limit;
}

export async function getProgress(
  userId: string,
  options: ProgressOptions = { cursor: null, limit: DEFAULT_PAGE_SIZE },
): Promise<ProgressData> {
  const afterSyncSeq = decodeCursor(options.cursor);
  const limit = normalizeLimit(options.limit);

  const centerQuery: Record<string, string> = {
    select: "client_id,sync_seq,latitude,longitude,accuracy_meters,observed_at",
    user_id: `eq.${userId}`,
    order: "sync_seq.asc",
    limit: String(limit + 1),
  };
  if (afterSyncSeq !== null) {
    centerQuery.sync_seq = `gt.${String(afterSyncSeq)}`;
  }

  const [centers, checkIns, puzzles, grants] = await Promise.all([
    selectRows<ExplorationCenterRow>("exploration_centers", centerQuery),
    selectRows<CheckInLandmarkRow>("checkins", {
      select: "landmark_id",
      user_id: `eq.${userId}`,
    }),
    selectRows<PuzzleRow>("puzzles", {
      select: "id",
      id: `eq.${CANONICAL_PUZZLE_ID}`,
      limit: "1",
    }),
    selectRows<GrantRow>("fragment_grants", {
      select: "fragment_id",
      user_id: `eq.${userId}`,
    }),
  ]);

  if (!puzzles[0]) {
    throw new ApiError("PUZZLE_NOT_FOUND", "The canonical campus puzzle is missing");
  }

  const hasMore = centers.length > limit;
  const pageRows = centers.slice(0, limit);
  const last = pageRows.at(-1);
  const ownedFragmentCount = new Set(grants.map((grant) => grant.fragment_id)).size;

  return {
    explorationCenters: pageRows.map((row) => ({
      clientId: row.client_id,
      syncSeq: row.sync_seq,
      point: {
        latitude: row.latitude,
        longitude: row.longitude,
      },
      accuracyMeters: row.accuracy_meters,
      observedAt: row.observed_at,
    })),
    nextCursor: hasMore && last ? encodeCursor(last.sync_seq) : null,
    completedLandmarkIds: [
      ...new Set(checkIns.map((row) => row.landmark_id)),
    ],
    puzzleSummaries: [
      {
        puzzleId: CANONICAL_PUZZLE_ID,
        completed: ownedFragmentCount === TOTAL_FRAGMENT_COUNT,
        ownedFragmentCount,
        totalFragmentCount: TOTAL_FRAGMENT_COUNT,
      },
    ],
  };
}
