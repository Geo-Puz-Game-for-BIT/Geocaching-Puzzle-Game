import { beforeEach, describe, expect, it } from "vitest";

import {
  assertAuthModeConfiguration,
  readAuthMode,
} from "../functions/api/config.ts";

beforeEach(() => {
  delete process.env.AUTH_MODE;
  delete process.env.DEMO_AUTH_TOKEN;
  delete process.env.SESSION_TOKEN_PEPPER;
});

describe("authentication mode", () => {
  it("defaults to DEMO for backward-compatible local and old deployments", () => {
    expect(readAuthMode()).toBe("DEMO");
    expect(() => assertAuthModeConfiguration()).not.toThrow();
  });

  it("accepts HYBRID when demo and account authentication are both configured", () => {
    process.env.AUTH_MODE = "HYBRID";
    process.env.DEMO_AUTH_TOKEN = "legacy-token";
    process.env.SESSION_TOKEN_PEPPER = "pepper";

    expect(readAuthMode()).toBe("HYBRID");
    expect(() => assertAuthModeConfiguration()).not.toThrow();
  });

  it("rejects demo authentication configuration in ACCOUNT mode", () => {
    process.env.AUTH_MODE = "ACCOUNT";
    process.env.DEMO_AUTH_TOKEN = "legacy-token";
    process.env.SESSION_TOKEN_PEPPER = "pepper";

    expect(() => assertAuthModeConfiguration()).toThrow(/DEMO_AUTH_TOKEN/);
  });

  it("rejects an unknown authentication mode", () => {
    process.env.AUTH_MODE = "UNKNOWN";

    expect(() => readAuthMode()).toThrow(/AUTH_MODE/);
  });
});
