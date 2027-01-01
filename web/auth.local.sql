-- Local-Dev-Only Auth Mirror for AUTH_DB (matches Aether-Codex/schema.sql)
-- Do NOT run against remote aether_codex_db.
-- Local seeded account: dev@aether.local / aether-dev-2026

CREATE TABLE IF NOT EXISTS users (
    id TEXT PRIMARY KEY,
    email TEXT NOT NULL,
    name TEXT,
    picture TEXT,
    password_hash TEXT,
    created_at INTEGER DEFAULT (unixepoch())
);

CREATE TABLE IF NOT EXISTS refresh_tokens (
    id TEXT PRIMARY KEY,
    user_id TEXT NOT NULL,
    token_hash TEXT NOT NULL,
    device_name TEXT,
    ip_address TEXT,
    expires_at INTEGER NOT NULL,
    created_at INTEGER DEFAULT (unixepoch()),
    last_used_at INTEGER DEFAULT (unixepoch()),
    FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE
);

INSERT OR IGNORE INTO users (id, email, name, picture, password_hash, created_at)
VALUES (
    'usr_ZGV2QGFldGhlci5sb2NhbA',
    'dev@aether.local',
    'Aether Pilot',
    NULL,
    'a1b2c3d4e5f60718293a4b5c6d7e8f90:b404bfd768cc341a8a751d5dd483e4195fb56b97638b798cf2dfb447eb06e73e',
    unixepoch()
);
