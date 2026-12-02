import { beforeEach, describe, expect, it } from "vitest";

import {
  hashSessionToken,
  issueSessionToken,
} from "../functions/api/session.ts";

beforeEach(() => {
  process.env.SESSION_TOKEN_PEPPER = "test-session-pepper";
});

describe("session tokens", () => {
  it("issues a high-entropy token and only a derived token hash", () => {
    const issued = issueSessionToken();

    expect(issued.token.length).toBeGreaterThanOrEqual(32);
    expect(issued.sessionId).toMatch(/^ses_/);
    expect(issued.tokenHash).toMatch(/^[0-9a-f]{64}$/);
    expect(issued.tokenHash).not.toContain(issued.token);
    expect(hashSessionToken(issued.token)).toBe(issued.tokenHash);
  });

  it("produces different tokens for different issues", () => {
    const first = issueSessionToken();
    const second = issueSessionToken();

    expect(first.token).not.toBe(second.token);
    expect(first.sessionId).not.toBe(second.sessionId);
    expect(first.tokenHash).not.toBe(second.tokenHash);
  });
});
