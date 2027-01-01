-- Aether Ledger v1 — Canonical SQLite DDL
-- Shared 1:1 between:
--   1. Android Room database (WAL mode, single source of truth on Realme GT 7T)
--   2. Future Cloudflare D1 database (aether_ledger_db)
--
-- Rules:
--   * All IDs: UUIDv7 TEXT (time-sortable, client-generated, collision-free)
--   * All money: INTEGER minor units (e.g. INR paise = rupees * 100). NEVER REAL/FLOAT.
--   * All timestamps: INTEGER epoch milliseconds UTC.
--   * Every journal entry has >= 2 postings whose signed amounts sum to 0.
--   * Past journal entries are immutable; edits use linked reversal entries.

PRAGMA foreign_keys = ON;

CREATE TABLE IF NOT EXISTS accounts (
    id TEXT PRIMARY KEY NOT NULL,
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

CREATE TABLE IF NOT EXISTS counterparties (
    id TEXT PRIMARY KEY NOT NULL,
    display_name TEXT NOT NULL,
    note TEXT,
    receivable_account_id TEXT NOT NULL UNIQUE REFERENCES accounts(id),
    payable_account_id TEXT NOT NULL UNIQUE REFERENCES accounts(id),
    is_archived INTEGER NOT NULL DEFAULT 0,
    created_at INTEGER NOT NULL,
    updated_at INTEGER NOT NULL,
    deleted_at INTEGER
);

CREATE TABLE IF NOT EXISTS journal_entries (
    id TEXT PRIMARY KEY NOT NULL,
    entry_type TEXT NOT NULL CHECK (
        entry_type IN (
            'EXPENSE','INCOME','TRANSFER',
            'LEND','BORROW','REPAY_IN','REPAY_OUT',
            'REFUND','FORGIVE','OPENING','ADJUSTMENT',
            'REVERSAL','GOAL_BUY'
        )
    ),
    currency_code TEXT NOT NULL DEFAULT 'INR',
    occurred_at INTEGER NOT NULL,
    note TEXT NOT NULL DEFAULT '',
    counterparty_id TEXT REFERENCES counterparties(id),
    related_entry_id TEXT REFERENCES journal_entries(id),
    reverses_entry_id TEXT UNIQUE REFERENCES journal_entries(id),
    idempotency_key TEXT NOT NULL UNIQUE,
    created_at INTEGER NOT NULL,
    updated_at INTEGER NOT NULL,
    deleted_at INTEGER
);

CREATE INDEX IF NOT EXISTS idx_journal_occurred ON journal_entries(occurred_at DESC);
CREATE INDEX IF NOT EXISTS idx_journal_type_occurred ON journal_entries(entry_type, occurred_at DESC);
CREATE INDEX IF NOT EXISTS idx_journal_counterparty ON journal_entries(counterparty_id, occurred_at DESC);

CREATE TABLE IF NOT EXISTS postings (
    id TEXT PRIMARY KEY NOT NULL,
    entry_id TEXT NOT NULL REFERENCES journal_entries(id) ON DELETE RESTRICT,
    account_id TEXT NOT NULL REFERENCES accounts(id) ON DELETE RESTRICT,
    amount_minor INTEGER NOT NULL CHECK (amount_minor != 0),
    memo TEXT
);

CREATE INDEX IF NOT EXISTS idx_postings_entry ON postings(entry_id);
CREATE INDEX IF NOT EXISTS idx_postings_account ON postings(account_id);

CREATE TABLE IF NOT EXISTS goals (
    id TEXT PRIMARY KEY NOT NULL,
    title TEXT NOT NULL,
    target_minor INTEGER NOT NULL CHECK (target_minor > 0),
    currency_code TEXT NOT NULL DEFAULT 'INR',
    target_date_epoch_day INTEGER,
    icon_key TEXT NOT NULL DEFAULT 'target',
    color_token TEXT,
    status TEXT NOT NULL DEFAULT 'ACTIVE' CHECK (status IN ('ACTIVE','REACHED','PURCHASED','ARCHIVED')),
    purchased_entry_id TEXT REFERENCES journal_entries(id),
    created_at INTEGER NOT NULL,
    updated_at INTEGER NOT NULL,
    deleted_at INTEGER
);

CREATE TABLE IF NOT EXISTS goal_allocations (
    id TEXT PRIMARY KEY NOT NULL,
    goal_id TEXT NOT NULL REFERENCES goals(id),
    backing_account_id TEXT NOT NULL REFERENCES accounts(id),
    amount_minor INTEGER NOT NULL CHECK (amount_minor != 0),
    note TEXT,
    entry_id TEXT REFERENCES journal_entries(id),
    created_at INTEGER NOT NULL,
    deleted_at INTEGER
);

CREATE INDEX IF NOT EXISTS idx_goal_alloc_goal ON goal_allocations(goal_id, created_at DESC);
CREATE INDEX IF NOT EXISTS idx_goal_alloc_account ON goal_allocations(backing_account_id);

CREATE TABLE IF NOT EXISTS sync_outbox (
    seq INTEGER PRIMARY KEY AUTOINCREMENT,
    entity_type TEXT NOT NULL CHECK (entity_type IN ('account','counterparty','journal_entry','goal','goal_allocation')),
    entity_id TEXT NOT NULL,
    operation TEXT NOT NULL CHECK (operation IN ('UPSERT','TOMBSTONE')),
    payload_json TEXT NOT NULL,
    idempotency_key TEXT NOT NULL UNIQUE,
    created_at INTEGER NOT NULL,
    synced_at INTEGER
);

CREATE INDEX IF NOT EXISTS idx_sync_outbox_pending ON sync_outbox(synced_at, seq);
