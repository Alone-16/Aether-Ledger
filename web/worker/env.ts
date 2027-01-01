export interface Env {
  LEDGER_DB: D1Database;
  AUTH_DB: D1Database;
  ASSETS?: Fetcher;
  ENVIRONMENT?: string;
  JWT_SECRET?: string;
  OWNER_EMAIL?: string;
}

export interface JwtClaims {
  sub: string;
  email?: string;
  name?: string;
  iat: number;
  exp: number;
}

export interface AuthUser {
  id: string;
  email: string;
  name: string | null;
  picture: string | null;
}
