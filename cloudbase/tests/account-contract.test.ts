import SwaggerParser from "@apidevtools/swagger-parser";
import { fileURLToPath } from "node:url";
import { describe, expect, it } from "vitest";

import { statusForErrorCode } from "../functions/api/http.ts";

interface SchemaObject {
  properties?: Record<string, SchemaObject>;
  required?: string[];
  writeOnly?: boolean;
  pattern?: string;
  minItems?: number;
  maxItems?: number;
  items?: SchemaObject;
  enum?: unknown[];
  "x-decision-status"?: string;
}

interface OpenApiDocument {
  paths: Record<string, Record<string, unknown>>;
  components: {
    schemas: Record<string, SchemaObject>;
  };
}

const openApiPath = fileURLToPath(
  new URL("../../docs/api/openapi.yaml", import.meta.url),
);

async function loadOpenApi(): Promise<OpenApiDocument> {
  return (await SwaggerParser.dereference(openApiPath)) as unknown as OpenApiDocument;
}

describe("P1 account contract", () => {
  it("exposes registration, login, session and logout endpoints", async () => {
    const openApi = await loadOpenApi();

    expect(openApi.paths["/auth/register"]?.post).toBeDefined();
    expect(openApi.paths["/auth/login"]?.post).toBeDefined();
    expect(openApi.paths["/auth/session"]?.get).toBeDefined();
    expect(openApi.paths["/auth/logout"]?.post).toBeDefined();
  });

  it("returns session tokens from auth responses while passwords remain write-only", async () => {
    const openApi = await loadOpenApi();
    const authResponse = openApi.components.schemas.AuthResponse;
    const data = authResponse.properties?.data;
    const token = data?.properties?.token;

    expect(data?.required).toContain("token");
    expect(token).toBeDefined();
    expect(token?.writeOnly).not.toBe(true);
    expect(openApi.components.schemas.Password.writeOnly).toBe(true);
  });

  it("freezes the confirmed username policy", async () => {
    const openApi = await loadOpenApi();
    const username = openApi.components.schemas.Username;

    expect(username.pattern).toBe("^[A-Za-z][A-Za-z0-9_]{2,19}$");
    expect(username["x-decision-status"]).toBe("confirmed");
  });

  it("defines paged progress with nested points and fixed puzzle summaries", async () => {
    const openApi = await loadOpenApi();
    const progress = openApi.components.schemas.ProgressData;
    const centers = progress.properties?.explorationCenters;
    const center = centers?.items;
    const summaries = progress.properties?.puzzleSummaries;
    const summary = summaries?.items;

    expect(progress.required).toEqual(
      expect.arrayContaining([
        "explorationCenters",
        "nextCursor",
        "completedLandmarkIds",
        "puzzleSummaries",
      ]),
    );
    expect(center?.required).toContain("point");
    expect(center?.properties?.point).toBeDefined();
    expect(summaries?.minItems).toBe(1);
    expect(summaries?.maxItems).toBe(1);
    expect(summary?.required).toEqual(
      expect.arrayContaining([
        "puzzleId",
        "completed",
        "ownedFragmentCount",
        "totalFragmentCount",
      ]),
    );
  });

  it("maps P1 authentication and account errors to contract statuses", () => {
    expect(statusForErrorCode("AUTH_INVALID_CREDENTIALS")).toBe(401);
    expect(statusForErrorCode("AUTH_SESSION_INVALID")).toBe(401);
    expect(statusForErrorCode("AUTH_SESSION_REPLACED")).toBe(401);
    expect(statusForErrorCode("AUTH_SESSION_LOGGED_OUT")).toBe(401);
    expect(statusForErrorCode("AUTH_DEMO_DISABLED")).toBe(401);
    expect(statusForErrorCode("AUTH_RATE_LIMITED")).toBe(429);
    expect(statusForErrorCode("USERNAME_INVALID")).toBe(400);
    expect(statusForErrorCode("USERNAME_TAKEN")).toBe(409);
    expect(statusForErrorCode("PASSWORD_INVALID")).toBe(400);
  });
});
