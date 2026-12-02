import { describe, expect, it } from "vitest";

import {
  hashPassword,
  verifyPassword,
} from "../functions/api/passwords.ts";

describe("password hashing", () => {
  it("stores a verifiable scrypt hash without the plaintext password", async () => {
    const password = "campus-password-123";

    const encoded = await hashPassword(password);

    expect(encoded).toMatch(/^scrypt\$/);
    expect(encoded).not.toContain(password);
    await expect(verifyPassword(password, encoded)).resolves.toBe(true);
  });

  it("rejects a different password", async () => {
    const encoded = await hashPassword("campus-password-123");

    await expect(verifyPassword("wrong-password", encoded)).resolves.toBe(false);
  });

  it("rejects a malformed stored hash without throwing", async () => {
    await expect(verifyPassword("campus-password-123", "not-a-hash")).resolves.toBe(false);
  });
});
