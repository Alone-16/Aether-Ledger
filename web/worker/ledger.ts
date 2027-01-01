import type { Env, JwtClaims } from './env';
import { isOwnerAdmin } from './auth';
import { errorResponse, successResponse } from './response';

interface SyncMutation {
  seq: number;
  entity_type: string;
  entity_id: string;
  operation: 'UPSERT' | 'TOMBSTONE';
  payload: Record<string, unknown>;
  idempotency_key: string;
  created_at: number;
}

export async function handleLedgerRoutes(
  request: Request,
  env: Env,
  requestId: string,
  pathname: string,
  claims: JwtClaims
): Promise<Response | null> {
  const userId = claims.sub;
  const db = env.LEDGER_DB;
  const method = request.method;

  // ── 1. PUSH OFFLINE / REAL-TIME DIFFS FROM ANDROID ───────────────────────────
  if (method === 'POST' && pathname === '/v1/ledger/sync/push') {
    const body = (await request.json().catch(() => ({}))) as {
      device_id?: string;
      mutations?: SyncMutation[];
    };
    const deviceId = typeof body.device_id === 'string' ? body.device_id.slice(0, 80) : 'android';
    const mutations = Array.isArray(body.mutations) ? body.mutations : [];
    const ackedSeqs: number[] = [];

    for (const m of mutations) {
      if (!m || !m.idempotency_key || typeof m.seq !== 'number') continue;

      const seen = await db
        .prepare('SELECT id FROM sync_log WHERE idempotency_key = ?;')
        .bind(m.idempotency_key)
        .first<{ id: string }>();
      if (seen) {
        ackedSeqs.push(m.seq);
        continue;
      }

      const now = Date.now();
      const p = m.payload || {};

      try {
        if (m.entity_type === 'soft_delete_all' && m.operation === 'TOMBSTONE') {
          const deletedAt = typeof p.deleted_at === 'number' ? p.deleted_at : now;
          await db.batch([
            db.prepare('UPDATE journal_entries SET deleted_at = ?, updated_at = ? WHERE user_id = ? AND deleted_at IS NULL;').bind(deletedAt, now, userId),
            db.prepare('UPDATE counterparties SET deleted_at = ?, updated_at = ? WHERE user_id = ? AND deleted_at IS NULL;').bind(deletedAt, now, userId),
            db.prepare('UPDATE goals SET deleted_at = ?, updated_at = ? WHERE user_id = ? AND deleted_at IS NULL;').bind(deletedAt, now, userId),
            db.prepare('UPDATE goal_allocations SET deleted_at = ? WHERE user_id = ? AND deleted_at IS NULL;').bind(deletedAt, userId),
            db.prepare("UPDATE accounts SET deleted_at = ?, updated_at = ? WHERE user_id = ? AND deleted_at IS NULL AND subtype != 'UNIFIED' AND type = 'ASSET';").bind(deletedAt, now, userId),
          ]);
        } else if (m.entity_type === 'account') {
          await db
            .prepare(
              `INSERT INTO accounts (id, user_id, name, type, subtype, currency_code, icon_key, color_token, is_archived, sort_order, created_at, updated_at, deleted_at)
               VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
               ON CONFLICT(id) DO UPDATE SET
                 name = excluded.name,
                 type = excluded.type,
                 subtype = excluded.subtype,
                 currency_code = excluded.currency_code,
                 icon_key = excluded.icon_key,
                 is_archived = excluded.is_archived,
                 sort_order = excluded.sort_order,
                 updated_at = excluded.updated_at,
                 deleted_at = excluded.deleted_at;`
            )
            .bind(
              String(p.id || m.entity_id),
              userId,
              String(p.name || 'Account'),
              String(p.type || 'EXPENSE'),
              String(p.subtype || 'GENERAL'),
              String(p.currency_code || 'INR'),
              String(p.icon_key || 'wallet'),
              p.color_token ?? null,
              Number(p.is_archived || 0),
              Number(p.sort_order || 0),
              Number(p.created_at || now),
              Number(p.updated_at || now),
              m.operation === 'TOMBSTONE' ? Number(p.deleted_at || now) : (p.deleted_at ?? null)
            )
            .run();
        } else if (m.entity_type === 'counterparty') {
          await db
            .prepare(
              `INSERT INTO counterparties (id, user_id, display_name, note, receivable_account_id, payable_account_id, is_archived, created_at, updated_at, deleted_at)
               VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
               ON CONFLICT(id) DO UPDATE SET
                 display_name = excluded.display_name,
                 note = excluded.note,
                 is_archived = excluded.is_archived,
                 updated_at = excluded.updated_at,
                 deleted_at = excluded.deleted_at;`
            )
            .bind(
              String(p.id || m.entity_id),
              userId,
              String(p.display_name || 'Person'),
              p.note ?? null,
              String(p.receivable_account_id || ''),
              String(p.payable_account_id || ''),
              Number(p.is_archived || 0),
              Number(p.created_at || now),
              Number(p.updated_at || now),
              m.operation === 'TOMBSTONE' ? Number(p.deleted_at || now) : (p.deleted_at ?? null)
            )
            .run();
        } else if (m.entity_type === 'journal_entry') {
          const entryId = String(p.id || m.entity_id);
          await db
            .prepare(
              `INSERT INTO journal_entries (id, user_id, entry_type, currency_code, occurred_at, note, counterparty_id, related_entry_id, reverses_entry_id, idempotency_key, created_at, updated_at, deleted_at)
               VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
               ON CONFLICT(id) DO UPDATE SET
                 entry_type = excluded.entry_type,
                 currency_code = excluded.currency_code,
                 occurred_at = excluded.occurred_at,
                 note = excluded.note,
                 counterparty_id = excluded.counterparty_id,
                 related_entry_id = excluded.related_entry_id,
                 reverses_entry_id = excluded.reverses_entry_id,
                 updated_at = excluded.updated_at,
                 deleted_at = COALESCE(excluded.deleted_at, journal_entries.deleted_at);`
            )
            .bind(
              entryId,
              userId,
              String(p.entry_type || 'EXPENSE'),
              String(p.currency_code || 'INR'),
              Number(p.occurred_at || now),
              String(p.note || ''),
              p.counterparty_id ?? null,
              p.related_entry_id ?? null,
              p.reverses_entry_id ?? null,
              String(p.idempotency_key || `entry:${entryId}`),
              Number(p.created_at || now),
              Number(p.updated_at || now),
              m.operation === 'TOMBSTONE' ? Number(p.deleted_at || now) : (p.deleted_at ?? null)
            )
            .run();

          if (Array.isArray(p.postings)) {
            for (const rawPosting of p.postings) {
              const po = rawPosting as Record<string, unknown>;
              await db
                .prepare(
                  `INSERT OR IGNORE INTO postings (id, user_id, entry_id, account_id, amount_minor, memo)
                   VALUES (?, ?, ?, ?, ?, ?);`
                )
                .bind(
                  String(po.id),
                  userId,
                  entryId,
                  String(po.account_id),
                  Number(po.amount_minor),
                  po.memo ?? null
                )
                .run();
            }
          }
        } else if (m.entity_type === 'goal') {
          await db
            .prepare(
              `INSERT INTO goals (id, user_id, title, target_minor, currency_code, target_date_epoch_day, icon_key, color_token, status, purchased_entry_id, created_at, updated_at, deleted_at)
               VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
               ON CONFLICT(id) DO UPDATE SET
                 title = excluded.title,
                 target_minor = excluded.target_minor,
                 status = excluded.status,
                 purchased_entry_id = excluded.purchased_entry_id,
                 updated_at = excluded.updated_at,
                 deleted_at = excluded.deleted_at;`
            )
            .bind(
              String(p.id || m.entity_id),
              userId,
              String(p.title || 'Goal'),
              Number(p.target_minor || 100),
              String(p.currency_code || 'INR'),
              p.target_date_epoch_day ?? null,
              String(p.icon_key || 'target'),
              p.color_token ?? null,
              String(p.status || 'ACTIVE'),
              p.purchased_entry_id ?? null,
              Number(p.created_at || now),
              Number(p.updated_at || now),
              m.operation === 'TOMBSTONE' ? Number(p.deleted_at || now) : (p.deleted_at ?? null)
            )
            .run();
        } else if (m.entity_type === 'goal_allocation') {
          await db
            .prepare(
              `INSERT INTO goal_allocations (id, user_id, goal_id, backing_account_id, amount_minor, note, entry_id, created_at, deleted_at)
               VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
               ON CONFLICT(id) DO UPDATE SET
                 deleted_at = excluded.deleted_at;`
            )
            .bind(
              String(p.id || m.entity_id),
              userId,
              String(p.goal_id),
              String(p.backing_account_id),
              Number(p.amount_minor),
              p.note ?? null,
              p.entry_id ?? null,
              Number(p.created_at || now),
              m.operation === 'TOMBSTONE' ? Number(p.deleted_at || now) : (p.deleted_at ?? null)
            )
            .run();
        }

        await db
          .prepare(
            `INSERT INTO sync_log (id, user_id, device_id, idempotency_key, entity_type, entity_id, operation, applied_at)
             VALUES (?, ?, ?, ?, ?, ?, ?, ?);`
          )
          .bind(crypto.randomUUID(), userId, deviceId, m.idempotency_key, m.entity_type, m.entity_id, m.operation, now)
          .run();

        ackedSeqs.push(m.seq);
      } catch (err) {
        console.error('[Sync Push Error]', m.entity_type, m.entity_id, err);
        return errorResponse(
          'SYNC_MUTATION_FAILED',
          `Failed applying ${m.entity_type}:${m.entity_id}: ${err instanceof Error ? err.message : String(err)}`,
          requestId,
          500
        );
      }
    }

    return successResponse({ acked_seqs: ackedSeqs, server_cursor: String(Date.now()) }, requestId);
  }

  // ── 2. PULL INCREMENTAL CHANGES SINCE CURSOR ─────────────────────────────────
  if (method === 'GET' && pathname === '/v1/ledger/sync/pull') {
    const url = new URL(request.url);
    const cursor = Number(url.searchParams.get('cursor') || '0');

    const [accounts, counterparties, entries, postings, goals, allocations, hardDeletes] = await Promise.all([
      db.prepare('SELECT * FROM accounts WHERE user_id = ? AND updated_at > ? ORDER BY updated_at ASC;').bind(userId, cursor).all(),
      db.prepare('SELECT * FROM counterparties WHERE user_id = ? AND updated_at > ? ORDER BY updated_at ASC;').bind(userId, cursor).all(),
      db.prepare('SELECT * FROM journal_entries WHERE user_id = ? AND updated_at > ? ORDER BY updated_at ASC;').bind(userId, cursor).all(),
      db.prepare('SELECT p.* FROM postings p INNER JOIN journal_entries j ON j.id = p.entry_id WHERE p.user_id = ? AND j.updated_at > ?;').bind(userId, cursor).all(),
      db.prepare('SELECT * FROM goals WHERE user_id = ? AND updated_at > ? ORDER BY updated_at ASC;').bind(userId, cursor).all(),
      db.prepare('SELECT * FROM goal_allocations WHERE user_id = ? AND created_at > ? ORDER BY created_at ASC;').bind(userId, cursor).all(),
      db.prepare("SELECT entity_type, entity_id, applied_at FROM sync_log WHERE user_id = ? AND operation = 'HARD_DELETE' AND applied_at > ? ORDER BY applied_at ASC;").bind(userId, cursor).all(),
    ]);

    return successResponse(
      {
        server_cursor: String(Date.now()),
        accounts: accounts.results,
        counterparties: counterparties.results,
        journal_entries: entries.results,
        postings: postings.results,
        goals: goals.results,
        goal_allocations: allocations.results,
        hard_deletes: hardDeletes.results,
      },
      requestId
    );
  }

  // ── 3. ADMIN / WEB DASHBOARD OVERVIEW ────────────────────────────────────────
  if (method === 'GET' && pathname === '/v1/ledger/admin/overview') {
    const [assetRow, reserveRow, peopleRows, deletedEntriesRow, syncRows, categoryRows] = await Promise.all([
      db.prepare("SELECT COALESCE(SUM(p.amount_minor), 0) AS total FROM postings p INNER JOIN accounts a ON a.id = p.account_id INNER JOIN journal_entries j ON j.id = p.entry_id WHERE p.user_id = ? AND a.type = 'ASSET' AND j.deleted_at IS NULL;").bind(userId).first<{ total: number }>(),
      db.prepare("SELECT COALESCE(SUM(ga.amount_minor), 0) AS total FROM goal_allocations ga INNER JOIN goals g ON g.id = ga.goal_id WHERE ga.user_id = ? AND ga.deleted_at IS NULL AND g.deleted_at IS NULL AND g.status IN ('ACTIVE','REACHED');").bind(userId).first<{ total: number }>(),
      db.prepare(
        `SELECT c.id, c.display_name, c.deleted_at,
                COALESCE((SELECT SUM(p.amount_minor) FROM postings p INNER JOIN journal_entries j ON j.id = p.entry_id WHERE p.account_id = c.receivable_account_id AND j.deleted_at IS NULL), 0) AS rec,
                COALESCE((SELECT SUM(p.amount_minor) FROM postings p INNER JOIN journal_entries j ON j.id = p.entry_id WHERE p.account_id = c.payable_account_id AND j.deleted_at IS NULL), 0) AS pay
         FROM counterparties c WHERE c.user_id = ?;`
      ).bind(userId).all<{ id: string; display_name: string; deleted_at: number | null; rec: number; pay: number }>(),
      db.prepare('SELECT COUNT(*) AS cnt FROM journal_entries WHERE user_id = ? AND deleted_at IS NOT NULL;').bind(userId).first<{ cnt: number }>(),
      db.prepare('SELECT * FROM sync_log WHERE user_id = ? ORDER BY applied_at DESC LIMIT 20;').bind(userId).all(),
      db.prepare(
        `SELECT a.name, COALESCE(SUM(p.amount_minor), 0) AS total_minor
         FROM postings p
         INNER JOIN accounts a ON a.id = p.account_id
         INNER JOIN journal_entries j ON j.id = p.entry_id
         WHERE p.user_id = ? AND a.type = 'EXPENSE' AND j.deleted_at IS NULL
         GROUP BY a.id
         HAVING total_minor > 0
         ORDER BY total_minor DESC;`
      ).bind(userId).all<{ name: string; total_minor: number }>(),
    ]);

    const totalAssets = Number(assetRow?.total || 0);
    const reserved = Math.max(0, Number(reserveRow?.total || 0));
    let owedToYou = 0;
    let youOwe = 0;
    for (const p of peopleRows.results) {
      if (p.deleted_at != null) continue;
      const net = Number(p.rec) + Number(p.pay);
      if (net > 0) owedToYou += net;
      else if (net < 0) youOwe += -net;
    }

    return successResponse(
      {
        is_admin: isOwnerAdmin(claims, env),
        total_assets_minor: totalAssets,
        reserved_in_goals_minor: reserved,
        owed_to_you_minor: owedToYou,
        you_owe_minor: youOwe,
        safe_to_spend_minor: totalAssets - reserved - youOwe,
        soft_deleted_entries_count: Number(deletedEntriesRow?.cnt || 0),
        spending_by_category: categoryRows.results,
        recent_sync: syncRows.results,
      },
      requestId
    );
  }

  // ── 4. ADMIN RECORDS LIST (ACTIVE + SOFT-DELETED) ────────────────────────────
  if (method === 'GET' && pathname === '/v1/ledger/admin/records') {
    const entries = await db
      .prepare(
        `SELECT j.*, c.display_name AS counterparty_name,
                COALESCE((SELECT MAX(ABS(p.amount_minor)) FROM postings p WHERE p.entry_id = j.id), 0) AS headline_minor
         FROM journal_entries j
         LEFT JOIN counterparties c ON c.id = j.counterparty_id
         WHERE j.user_id = ?
         ORDER BY j.occurred_at DESC
         LIMIT 500;`
      )
      .bind(userId)
      .all();
    const goals = await db
      .prepare(
        `SELECT g.*, COALESCE((SELECT SUM(ga.amount_minor) FROM goal_allocations ga WHERE ga.goal_id = g.id AND ga.deleted_at IS NULL), 0) AS saved_minor
         FROM goals g WHERE g.user_id = ? ORDER BY g.created_at DESC;`
      )
      .bind(userId)
      .all();
    const counterparties = await db
      .prepare('SELECT * FROM counterparties WHERE user_id = ? ORDER BY display_name ASC;')
      .bind(userId)
      .all();

    return successResponse(
      {
        entries: entries.results,
        goals: goals.results,
        counterparties: counterparties.results,
      },
      requestId
    );
  }

  // ── 5. EDIT DESCRIPTION (ALLOWED FOR USER + ADMIN) ───────────────────────────
  const noteMatch = pathname.match(/^\/v1\/ledger\/admin\/entries\/([^/]+)\/note$/);
  if (method === 'PATCH' && noteMatch) {
    const entryId = decodeURIComponent(noteMatch[1]);
    const body = (await request.json().catch(() => ({}))) as { note?: string };
    const note = typeof body.note === 'string' ? body.note.trim().slice(0, 240) : '';
    const now = Date.now();
    await db
      .prepare('UPDATE journal_entries SET note = ?, updated_at = ? WHERE id = ? AND user_id = ?;')
      .bind(note, now, entryId, userId)
      .run();
    return successResponse({ id: entryId, note, updated_at: now }, requestId);
  }

  // ── 6. RESTORE SOFT-DELETED ENTRY (ADMIN ONLY) ───────────────────────────────
  const restoreMatch = pathname.match(/^\/v1\/ledger\/admin\/entries\/([^/]+)\/restore$/);
  if (method === 'POST' && restoreMatch) {
    if (!isOwnerAdmin(claims, env)) {
      return errorResponse('FORBIDDEN', 'Admin access required.', requestId, 403);
    }
    const entryId = decodeURIComponent(restoreMatch[1]);
    const now = Date.now();
    await db
      .prepare('UPDATE journal_entries SET deleted_at = NULL, updated_at = ? WHERE id = ? AND user_id = ?;')
      .bind(now, entryId, userId)
      .run();
    return successResponse({ id: entryId, restored: true }, requestId);
  }

  // ── 7. HARD DELETE SINGLE ENTRY (ADMIN ONLY) ─────────────────────────────────
  const delMatch = pathname.match(/^\/v1\/ledger\/admin\/entries\/([^/]+)$/);
  if (method === 'DELETE' && delMatch) {
    if (!isOwnerAdmin(claims, env)) {
      return errorResponse('FORBIDDEN', 'Permanent deletion requires Admin access.', requestId, 403);
    }
    const entryId = decodeURIComponent(delMatch[1]);
    const now = Date.now();
    await db.batch([
      db.prepare('UPDATE journal_entries SET reverses_entry_id = NULL WHERE reverses_entry_id = ? AND user_id = ?;').bind(entryId, userId),
      db.prepare('UPDATE journal_entries SET related_entry_id = NULL WHERE related_entry_id = ? AND user_id = ?;').bind(entryId, userId),
      db.prepare('DELETE FROM postings WHERE entry_id = ? AND user_id = ?;').bind(entryId, userId),
      db.prepare('DELETE FROM journal_entries WHERE id = ? AND user_id = ?;').bind(entryId, userId),
      db.prepare(
        `INSERT INTO sync_log (id, user_id, device_id, idempotency_key, entity_type, entity_id, operation, applied_at)
         VALUES (?, ?, 'admin-web', ?, 'journal_entry', ?, 'HARD_DELETE', ?);`
      ).bind(crypto.randomUUID(), userId, `hard_del:entry:${entryId}:${now}`, entryId, now),
    ]);
    return successResponse({ id: entryId, deleted_permanently: true }, requestId);
  }

  // ── 8. PURGE ALL SOFT-DELETED RECORDS (ADMIN ONLY) ───────────────────────────
  if (method === 'POST' && pathname === '/v1/ledger/admin/purge-deleted') {
    if (!isOwnerAdmin(claims, env)) {
      return errorResponse('FORBIDDEN', 'Permanent purge requires Admin access.', requestId, 403);
    }
    const now = Date.now();
    const [delEntries, delAllocs, delGoals, delPeople] = await Promise.all([
      db.prepare('SELECT id FROM journal_entries WHERE user_id = ? AND deleted_at IS NOT NULL;').bind(userId).all<{ id: string }>(),
      db.prepare('SELECT id FROM goal_allocations WHERE user_id = ? AND deleted_at IS NOT NULL;').bind(userId).all<{ id: string }>(),
      db.prepare('SELECT id FROM goals WHERE user_id = ? AND deleted_at IS NOT NULL;').bind(userId).all<{ id: string }>(),
      db.prepare('SELECT id FROM counterparties WHERE user_id = ? AND deleted_at IS NOT NULL;').bind(userId).all<{ id: string }>(),
    ]);

    const statements: D1PreparedStatement[] = [];
    for (const r of delEntries.results) {
      statements.push(db.prepare("INSERT INTO sync_log (id, user_id, device_id, idempotency_key, entity_type, entity_id, operation, applied_at) VALUES (?, ?, 'admin-web', ?, 'journal_entry', ?, 'HARD_DELETE', ?);").bind(crypto.randomUUID(), userId, `purge:entry:${r.id}:${now}`, r.id, now));
    }
    for (const r of delAllocs.results) {
      statements.push(db.prepare("INSERT INTO sync_log (id, user_id, device_id, idempotency_key, entity_type, entity_id, operation, applied_at) VALUES (?, ?, 'admin-web', ?, 'goal_allocation', ?, 'HARD_DELETE', ?);").bind(crypto.randomUUID(), userId, `purge:ga:${r.id}:${now}`, r.id, now));
    }
    for (const r of delGoals.results) {
      statements.push(db.prepare("INSERT INTO sync_log (id, user_id, device_id, idempotency_key, entity_type, entity_id, operation, applied_at) VALUES (?, ?, 'admin-web', ?, 'goal', ?, 'HARD_DELETE', ?);").bind(crypto.randomUUID(), userId, `purge:goal:${r.id}:${now}`, r.id, now));
    }
    for (const r of delPeople.results) {
      statements.push(db.prepare("INSERT INTO sync_log (id, user_id, device_id, idempotency_key, entity_type, entity_id, operation, applied_at) VALUES (?, ?, 'admin-web', ?, 'counterparty', ?, 'HARD_DELETE', ?);").bind(crypto.randomUUID(), userId, `purge:cp:${r.id}:${now}`, r.id, now));
    }
    statements.push(
      db.prepare('DELETE FROM postings WHERE user_id = ? AND entry_id IN (SELECT id FROM journal_entries WHERE user_id = ? AND deleted_at IS NOT NULL);').bind(userId, userId),
      db.prepare('DELETE FROM journal_entries WHERE user_id = ? AND deleted_at IS NOT NULL;').bind(userId),
      db.prepare('DELETE FROM goal_allocations WHERE user_id = ? AND deleted_at IS NOT NULL;').bind(userId),
      db.prepare('DELETE FROM goals WHERE user_id = ? AND deleted_at IS NOT NULL;').bind(userId),
      db.prepare('DELETE FROM counterparties WHERE user_id = ? AND deleted_at IS NOT NULL;').bind(userId),
    );
    await db.batch(statements);
    return successResponse({ purged: true }, requestId);
  }

  return null;
}
