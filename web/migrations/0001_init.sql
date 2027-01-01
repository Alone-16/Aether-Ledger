-- Aether Ledger D1 Migration 0001 — Mirrors Android Room v2 schema 1:1 with user_id partitioning & soft-delete (deleted_at)
-- All money: INTEGER minor units (INR paise). Never REAL/FLOAT.
-- All timestamps: INTEGER epoch milliseconds UTC.

CREATE TABLE IF NOT EXISTS accounts (
    id TEXT PRIMARY KEY NOT NULL,
    user_id TEXT NOT NULL,
    name TEXT NOT NULL,
    type TEXT NOT NULL CHECK (type IN ('ASSET','LIABILITY','INCOME','EXPENSE','EQUITY','RECEIVABLE','PAYABLE')),
    subtype TEXT NOT NULL DEFAULT 'GENERAL',
    currency_code TEXT NOT NULL DEFAULT 'INR',
    icon_key TEXT NOT NULL DEFAULT 'wallet',
    color_token TEXT,
    is_archived INTEGER NOT NULL DEFAULT 0,
    sort_order INTEGER NOT NULL DEFAULT 0,
    created_at INTEGER NOT NULL,
    updated_at INTEGER NOT NULL,
    deleted_at INTEGER
);
CREATE INDEX IF NOT EXISTS idx_accounts_user ON accounts(user_id, updated_at);

CREATE TABLE IF NOT EXISTS counterparties (
    id TEXT PRIMARY KEY NOT NULL,
    user_id TEXT NOT NULL,
    display_name TEXT NOT NULL,
    note TEXT,
    receivable_account_id TEXT NOT NULL UNIQUE,
    payable_account_id TEXT NOT NULL UNIQUE,
    is_archived INTEGER NOT NULL DEFAULT 0,
    created_at INTEGER NOT NULL,
    updated_at INTEGER NOT NULL,
    deleted_at INTEGER
);
CREATE INDEX IF NOT EXISTS idx_counterparties_user ON counterparties(user_id, updated_at);

CREATE TABLE IF NOT EXISTS journal_entries (
    id TEXT PRIMARY KEY NOT NULL,
    user_id TEXT NOT NULL,
    entry_type TEXT NOT NULL,
    currency_code TEXT NOT NULL DEFAULT 'INR',
    occurred_at INTEGER NOT NULL,
    note TEXT NOT NULL DEFAULT '',
    counterparty_id TEXT,
    related_entry_id TEXT,
    reverses_entry_id TEXT UNIQUE,
    idempotency_key TEXT NOT NULL UNIQUE,
    created_at INTEGER NOT NULL,
    updated_at INTEGER NOT NULL,
    deleted_at INTEGER
);
CREATE INDEX IF NOT EXISTS idx_journal_user_occurred ON journal_entries(user_id, occurred_at DESC);
CREATE INDEX IF NOT EXISTS idx_journal_user_updated ON journal_entries(user_id, updated_at);

CREATE TABLE IF NOT EXISTS postings (
    id TEXT PRIMARY KEY NOT NULL,
    user_id TEXT NOT NULL,
    entry_id TEXT NOT NULL,
    account_id TEXT NOT NULL,
    amount_minor INTEGER NOT NULL CHECK (amount_minor != 0),
    memo TEXT
);
CREATE INDEX IF NOT EXISTS idx_postings_entry ON postings(entry_id);
CREATE INDEX IF NOT EXISTS idx_postings_account ON postings(account_id);
CREATE INDEX IF NOT EXISTS idx_postings_user ON postings(user_id);

CREATE TABLE IF NOT EXISTS goals (
    id TEXT PRIMARY KEY NOT NULL,
    user_id TEXT NOT NULL,
    title TEXT NOT NULL,
    target_minor INTEGER NOT NULL CHECK (target_minor > 0),
    currency_code TEXT NOT NULL DEFAULT 'INR',
    target_date_epoch_day INTEGER,
    icon_key TEXT NOT NULL DEFAULT 'target',
    color_token TEXT,
    status TEXT NOT NULL DEFAULT 'ACTIVE',
    purchased_entry_id TEXT,
    created_at INTEGER NOT NULL,
    updated_at INTEGER NOT NULL,
    deleted_at INTEGER
);
CREATE INDEX IF NOT EXISTS idx_goals_user ON goals(user_id, updated_at);

CREATE TABLE IF NOT EXISTS goal_allocations (
    id TEXT PRIMARY KEY NOT NULL,
    user_id TEXT NOT NULL,
    goal_id TEXT NOT NULL,
    backing_account_id TEXT NOT NULL,
    amount_minor INTEGER NOT NULL CHECK (amount_minor != 0),
    note TEXT,
    entry_id TEXT,
    created_at INTEGER NOT NULL,
    deleted_at INTEGER
);
CREATE INDEX IF NOT EXISTS idx_goal_alloc_user_goal ON goal_allocations(user_id, goal_id);

CREATE TABLE IF NOT EXISTS sync_log (
    id TEXT PRIMARY KEY NOT NULL,
    user_id TEXT NOT NULL,
    device_id TEXT NOT NULL,
    idempotency_key TEXT NOT NULL UNIQUE,
    entity_type TEXT NOT NULL,
    entity_id TEXT NOT NULL,
    operation TEXT NOT NULL,
    applied_at INTEGER NOT NULL
);
CREATE INDEX IF NOT EXISTS idx_sync_log_user ON sync_log(user_id, applied_at DESC);
