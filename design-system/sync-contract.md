# Aether Ledger — Future Web Companion & Sync Contract (v1)

Status: **Frozen design contract** (Phase 2 — Android runs 100% offline in Phase 1).

## Ecosystem Alignment

Matches the existing Aether Cloudflare Workers + D1 topology (`Aether Nexus`, `Aether Archive`, `Aether Chronicle`, `Aether Tracker`):

| Binding | Database | Access | Purpose |
| --- | --- | --- | --- |
| `LEDGER_DB` | `aether_ledger_db` | Read / Write | 1:1 mirror of `design-system/schema.sql` plus `user_id` column partitioning |
| `AUTH_DB` | `aether_codex_db` | Auth R/W (shared) | Shared Aether Account (`users`, `refresh_tokens`) + JWT secret verification |

## Endpoints (Future Worker `/v1/ledger/*`)

1. `POST /v1/ledger/sync/push`
   - Body: `{ deviceId: string, mutations: OutboxMutation[] }`
   - Each mutation carries `{ idempotencyKey, entityType, entityId, operation, payload, createdAt }`.
   - Server applies inside a D1 batch transaction; duplicates matching `idempotency_key` return `ACCEPTED_DUPLICATE` (safe retry under flaky mobile data / Realme UI background pause).
   - Returns `{ ackedSeqs: number[], serverCursor: string }`.
2. `GET /v1/ledger/sync/pull?cursor=<opaque>&limit=200`
   - Returns `{ changes: SyncChange[], nextCursor: string, hasMore: boolean }`.
3. `GET /v1/ledger/summary?currency=INR`
   - Server-computed read model for web dashboard widgets (`totalAssetsMinor`, `totalReceivableMinor`, `totalPayableMinor`, `goalReservedMinor`, `safeToSpendMinor`).

## Design Token Sharing

`design-system/tokens.json` is the single source of truth for both:
- Android Jetpack Compose (`scripts/generate-android-tokens.mjs` -> `GeneratedTokens.kt`)
- Future React 19 + Vite + Tailwind v4 web companion (`@theme` CSS custom properties + shadcn/ui semantic mapping)

## Conflict Strategy

Because Phase 1/2 is single-owner personal accounting with immutable journal entries:
- `journal_entries` & `postings`: **append-only** (never conflict; edits are linked `REVERSAL` entries with `reverses_entry_id UNIQUE`).
- Mutable metadata (`accounts.name`, `counterparties.display_name`, `goals.title`, `goals.status`): **last-writer-wins by `updated_at` epoch ms UTC**.
- `sync_outbox` records stay un-purged locally until `synced_at IS NOT NULL` is confirmed by server ack.

## App vs. Web Admin Permission Matrix

| Action | Android App | Future Web Dashboard (Admin) |
| --- | --- | --- |
| Log transactions / IOUs / Goals | Allowed | Allowed |
| Reverse entry (immutable undo) | Allowed | Allowed |
| Edit metadata / Forgive balance | Allowed | Allowed |
| **Hard delete entry / person / goal** | **Blocked (by design)** | **Admin only** |
| **Full DB reset / destructive purge** | **Blocked (by design)** | **Admin only** |

All money on the phone rolls up into a single unified primary wallet (`My Money`, subtype `UNIFIED`). Legacy `CASH`/`BANK`/`UPI` accounts are safely archived and preserved in `accounts` so historical totals never drift.
