export function requiredEnv(name: string): string {
  const value = process.env[name]?.trim();
  if (!value) {
    throw new Error(`Missing required environment variable: ${name}`);
  }
  return value;
}

export type AuthMode = "DEMO" | "HYBRID" | "ACCOUNT";

export function readAuthMode(): AuthMode {
  const value = (process.env.AUTH_MODE ?? "DEMO").trim().toUpperCase();
  if (value === "DEMO" || value === "HYBRID" || value === "ACCOUNT") {
    return value;
  }
  throw new Error(`Unsupported AUTH_MODE: ${value}`);
}

export function assertAuthModeConfiguration(): void {
  const mode = readAuthMode();
  const demoToken = process.env.DEMO_AUTH_TOKEN?.trim();
  const sessionPepper = process.env.SESSION_TOKEN_PEPPER?.trim();

  if (mode === "ACCOUNT") {
    if (demoToken) {
      throw new Error("ACCOUNT mode must not configure DEMO_AUTH_TOKEN");
    }
    if (!sessionPepper) {
      throw new Error("ACCOUNT mode requires SESSION_TOKEN_PEPPER");
    }
  }

  if (mode === "HYBRID") {
    if (!demoToken) {
      throw new Error("HYBRID mode requires DEMO_AUTH_TOKEN for legacy clients");
    }
    if (!sessionPepper) {
      throw new Error("HYBRID mode requires SESSION_TOKEN_PEPPER");
    }
  }
}

export function optionalNumberEnv(name: string, fallback: number): number {
  const value = process.env[name];
  if (!value) {
    return fallback;
  }
  const parsed = Number(value);
  return Number.isFinite(parsed) ? parsed : fallback;
}

export function booleanEnv(name: string, fallback = false): boolean {
  const value = process.env[name]?.toLowerCase();
  if (value === "true" || value === "1") {
    return true;
  }
  if (value === "false" || value === "0") {
    return false;
  }
  return fallback;
}
