import { useCallback, useEffect, useState } from 'react';
import { LogOut, Pencil, RefreshCw, RotateCcw, Shield, Trash2 } from 'lucide-react';
import { apiFetch, formatInr, loadSession, saveSession, type Session } from './api';

interface Overview {
  is_admin: boolean;
  total_assets_minor: number;
  reserved_in_goals_minor: number;
  owed_to_you_minor: number;
  you_owe_minor: number;
  safe_to_spend_minor: number;
  soft_deleted_entries_count: number;
  spending_by_category: Array<{ name: string; total_minor: number }>;
  recent_sync: Array<{
    id: string;
    device_id: string;
    entity_type: string;
    operation: string;
    applied_at: number;
  }>;
}

interface EntryRow {
  id: string;
  entry_type: string;
  occurred_at: number;
  note: string;
  counterparty_name: string | null;
  headline_minor: number;
  reverses_entry_id: string | null;
  deleted_at: number | null;
}

export default function App() {
  const [session, setSession] = useState<Session | null>(() => loadSession());
  const [overview, setOverview] = useState<Overview | null>(null);
  const [entries, setEntries] = useState<EntryRow[]>([]);
  const [showDeleted, setShowDeleted] = useState<'active' | 'deleted' | 'all'>('all');
  const [search, setSearch] = useState('');
  const [editingId, setEditingId] = useState<string | null>(null);
  const [editNote, setEditNote] = useState('');
  const [error, setError] = useState<string | null>(null);
  const [loading, setLoading] = useState(false);

  const loadData = useCallback(async (s: Session) => {
    setLoading(true);
    setError(null);
    try {
      const [ov, rec] = await Promise.all([
        apiFetch<Overview>('/v1/ledger/admin/overview', {}, s, setSession),
        apiFetch<{ entries: EntryRow[] }>('/v1/ledger/admin/records', {}, s, setSession),
      ]);
      setOverview(ov);
      setEntries(rec.entries);
    } catch (e) {
      setError(e instanceof Error ? e.message : 'Failed to load data');
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    if (session) void loadData(session);
  }, [session, loadData]);

  if (!session) {
    return (
      <LoginView
        onLogin={(s) => {
          saveSession(s);
          setSession(s);
        }}
      />
    );
  }

  const filtered = entries.filter((e) => {
    const delOk =
      showDeleted === 'all' ||
      (showDeleted === 'active' && !e.deleted_at) ||
      (showDeleted === 'deleted' && Boolean(e.deleted_at));
    const q = search.trim().toLowerCase();
    const qOk =
      !q ||
      e.note.toLowerCase().includes(q) ||
      (e.counterparty_name || '').toLowerCase().includes(q) ||
      e.entry_type.toLowerCase().includes(q);
    return delOk && qOk;
  });

  const maxCat = Math.max(1, ...(overview?.spending_by_category.map((c) => c.total_minor) || [1]));

  return (
    <div className="min-h-screen bg-bg text-text">
      <header className="sticky top-0 z-10 border-b border-border bg-bg/95 backdrop-blur">
        <div className="mx-auto flex max-w-6xl items-center justify-between px-5 py-3">
          <div className="flex items-center gap-3">
            <h1 className="text-lg font-semibold tracking-tight">Aether Ledger</h1>
            {overview?.is_admin && (
              <span className="inline-flex items-center gap-1 rounded-full border border-accent/40 bg-accent/10 px-2.5 py-0.5 text-xs font-medium text-accent">
                <Shield className="h-3 w-3" /> Admin
              </span>
            )}
          </div>
          <div className="flex items-center gap-3">
            <span className="hidden text-xs text-muted sm:inline">{session.user.email}</span>
            <button
              onClick={() => void loadData(session)}
              className="rounded-lg border border-border bg-surface p-2 text-text-secondary hover:border-accent"
              title="Refresh"
            >
              <RefreshCw className={`h-4 w-4 ${loading ? 'animate-spin' : ''}`} />
            </button>
            <button
              onClick={() => {
                saveSession(null);
                setSession(null);
              }}
              className="inline-flex items-center gap-1.5 rounded-lg border border-border bg-surface px-3 py-1.5 text-xs text-text-secondary hover:border-outflow hover:text-outflow"
            >
              <LogOut className="h-3.5 w-3.5" /> Sign out
            </button>
          </div>
        </div>
      </header>

      <main className="mx-auto max-w-6xl space-y-6 px-5 py-6">
        {error && (
          <div className="rounded-xl border border-outflow/40 bg-outflow/10 px-4 py-3 text-sm text-outflow">
            {error}
          </div>
        )}

        {/* KPI summary */}
        <section className="grid grid-cols-2 gap-3 lg:grid-cols-5">
          <KpiCard label="Safe to spend" value={formatInr(overview?.safe_to_spend_minor || 0)} tone="text" />
          <KpiCard label="You have" value={formatInr(overview?.total_assets_minor || 0)} tone="inflow" />
          <KpiCard label="Goal reserve" value={formatInr(overview?.reserved_in_goals_minor || 0)} tone="accent" />
          <KpiCard label="Owed to you" value={formatInr(overview?.owed_to_you_minor || 0)} tone="lent" />
          <KpiCard label="You owe" value={formatInr(overview?.you_owe_minor || 0)} tone="borrowed" />
        </section>

        {/* Spending by tag + Sync Log */}
        <section className="grid gap-4 lg:grid-cols-2">
          <div className="rounded-2xl border border-border bg-surface p-5">
            <h2 className="mb-4 text-sm font-semibold">Spending by tag</h2>
            {overview && overview.spending_by_category.length > 0 ? (
              <div className="space-y-3">
                {overview.spending_by_category.map((cat) => (
                  <div key={cat.name} className="space-y-1">
                    <div className="flex justify-between text-xs">
                      <span className="text-text-secondary">{cat.name}</span>
                      <span className="tabular-nums font-medium text-text">{formatInr(cat.total_minor)}</span>
                    </div>
                    <div className="h-2 overflow-hidden rounded-full bg-surface-elevated">
                      <div
                        className="h-full rounded-full bg-accent"
                        style={{ width: `${Math.max(4, Math.round((cat.total_minor / maxCat) * 100))}%` }}
                      />
                    </div>
                  </div>
                ))}
              </div>
            ) : (
              <p className="text-xs text-muted">No synced spending yet.</p>
            )}
          </div>

          <div className="rounded-2xl border border-border bg-surface p-5">
            <div className="mb-3 flex items-center justify-between">
              <h2 className="text-sm font-semibold">Recent device sync</h2>
              {(overview?.soft_deleted_entries_count || 0) > 0 && overview?.is_admin && (
                <button
                  onClick={async () => {
                    if (!confirm(`Permanently purge all ${overview.soft_deleted_entries_count} soft-deleted entries from D1? This cannot be undone.`)) return;
                    await apiFetch('/v1/ledger/admin/purge-deleted', { method: 'POST' }, session, setSession);
                    void loadData(session);
                  }}
                  className="rounded-lg border border-outflow/40 bg-outflow/10 px-2.5 py-1 text-xs font-medium text-outflow hover:bg-outflow/20"
                >
                  Purge deleted ({overview.soft_deleted_entries_count})
                </button>
              )}
            </div>
            <div className="max-h-48 space-y-2 overflow-y-auto text-xs">
              {overview?.recent_sync.length ? (
                overview.recent_sync.map((s) => (
                  <div key={s.id} className="flex items-center justify-between border-b border-border/60 pb-1.5">
                    <span className="text-text-secondary">
                      {s.operation} {s.entity_type}
                    </span>
                    <span className="tabular-nums text-muted">
                      {new Date(s.applied_at).toLocaleString()}
                    </span>
                  </div>
                ))
              ) : (
                <p className="text-muted">Waiting for first sync from your Realme GT 7T.</p>
              )}
            </div>
          </div>
        </section>

        {/* Entries Table (active + soft-deleted + Admin controls) */}
        <section className="rounded-2xl border border-border bg-surface p-5">
          <div className="mb-4 flex flex-col gap-3 sm:flex-row sm:items-center sm:justify-between">
            <div className="flex items-center gap-2">
              {(['all', 'active', 'deleted'] as const).map((tab) => (
                <button
                  key={tab}
                  onClick={() => setShowDeleted(tab)}
                  className={`rounded-lg px-3 py-1.5 text-xs font-medium capitalize ${
                    showDeleted === tab
                      ? 'bg-accent text-on-accent'
                      : 'border border-border bg-surface-well text-text-secondary'
                  }`}
                >
                  {tab === 'deleted'
                    ? `Deleted (${overview?.soft_deleted_entries_count || 0})`
                    : tab}
                </button>
              ))}
            </div>
            <input
              value={search}
              onChange={(e) => setSearch(e.target.value)}
              placeholder="Search note, person, type"
              className="rounded-lg border border-border bg-surface-well px-3 py-1.5 text-xs text-text placeholder:text-muted focus:border-accent focus:outline-none"
            />
          </div>

          <div className="overflow-x-auto">
            <table className="w-full text-left text-xs">
              <thead className="border-b border-border text-muted">
                <tr>
                  <th className="py-2 pr-3 font-medium">Type</th>
                  <th className="py-2 pr-3 font-medium">Description</th>
                  <th className="py-2 pr-3 font-medium">Person</th>
                  <th className="py-2 pr-3 text-right font-medium">Amount</th>
                  <th className="py-2 pr-3 font-medium">Status</th>
                  <th className="py-2 text-right font-medium">Actions</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-border/60">
                {filtered.map((row) => (
                  <tr key={row.id} className={row.deleted_at ? 'opacity-65' : ''}>
                    <td className="py-2.5 pr-3 whitespace-nowrap text-text-secondary">{row.entry_type}</td>
                    <td className="py-2.5 pr-3">
                      {editingId === row.id ? (
                        <div className="flex items-center gap-1.5">
                          <input
                            value={editNote}
                            onChange={(e) => setEditNote(e.target.value)}
                            className="rounded border border-accent bg-surface-well px-2 py-1 text-xs text-text focus:outline-none"
                          />
                          <button
                            onClick={async () => {
                              await apiFetch(
                                `/v1/ledger/admin/entries/${encodeURIComponent(row.id)}/note`,
                                { method: 'PATCH', body: JSON.stringify({ note: editNote }) },
                                session,
                                setSession
                              );
                              setEditingId(null);
                              void loadData(session);
                            }}
                            className="rounded bg-accent px-2 py-1 text-[11px] font-semibold text-on-accent"
                          >
                            Save
                          </button>
                        </div>
                      ) : (
                        <span className={row.deleted_at ? 'line-through' : ''}>
                          {row.note || '—'}
                        </span>
                      )}
                    </td>
                    <td className="py-2.5 pr-3 text-muted">{row.counterparty_name || '—'}</td>
                    <td className="py-2.5 pr-3 text-right tabular-nums font-medium">
                      {formatInr(row.headline_minor)}
                    </td>
                    <td className="py-2.5 pr-3">
                      {row.deleted_at ? (
                        <span className="rounded bg-borrowed/15 px-2 py-0.5 text-[11px] text-borrowed">
                          Deleted on phone
                        </span>
                      ) : (
                        <span className="rounded bg-inflow/15 px-2 py-0.5 text-[11px] text-inflow">
                          Active
                        </span>
                      )}
                    </td>
                    <td className="py-2.5 text-right whitespace-nowrap">
                      <div className="inline-flex items-center gap-1.5">
                        <button
                          title="Edit description"
                          onClick={() => {
                            setEditingId(row.id);
                            setEditNote(row.note);
                          }}
                          className="rounded border border-border p-1.5 text-text-secondary hover:border-accent hover:text-accent"
                        >
                          <Pencil className="h-3.5 w-3.5" />
                        </button>
                        {row.deleted_at && overview?.is_admin && (
                          <button
                            title="Restore"
                            onClick={async () => {
                              await apiFetch(
                                `/v1/ledger/admin/entries/${encodeURIComponent(row.id)}/restore`,
                                { method: 'POST' },
                                session,
                                setSession
                              );
                              void loadData(session);
                            }}
                            className="rounded border border-border p-1.5 text-inflow hover:border-inflow"
                          >
                            <RotateCcw className="h-3.5 w-3.5" />
                          </button>
                        )}
                        {overview?.is_admin && (
                          <button
                            title="Permanently delete (Admin)"
                            onClick={async () => {
                              if (!confirm('Permanently delete this entry from D1? This cannot be undone.')) return;
                              await apiFetch(
                                `/v1/ledger/admin/entries/${encodeURIComponent(row.id)}`,
                                { method: 'DELETE' },
                                session,
                                setSession
                              );
                              void loadData(session);
                            }}
                            className="rounded border border-border p-1.5 text-outflow hover:border-outflow"
                          >
                            <Trash2 className="h-3.5 w-3.5" />
                          </button>
                        )}
                      </div>
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
            {filtered.length === 0 && (
              <p className="py-8 text-center text-xs text-muted">No entries match this view.</p>
            )}
          </div>
        </section>
      </main>
    </div>
  );
}

function KpiCard({ label, value, tone }: { label: string; value: string; tone: string }) {
  const colorClass =
    tone === 'inflow'
      ? 'text-inflow'
      : tone === 'accent'
        ? 'text-accent'
        : tone === 'lent'
          ? 'text-lent'
          : tone === 'borrowed'
            ? 'text-borrowed'
            : 'text-text';
  return (
    <div className="rounded-xl border border-border bg-surface p-4">
      <p className="text-xs text-muted">{label}</p>
      <p className={`mt-1 tabular-nums text-xl font-bold ${colorClass}`}>{value}</p>
    </div>
  );
}

function LoginView({ onLogin }: { onLogin: (s: Session) => void }) {
  const [email, setEmail] = useState('');
  const [password, setPassword] = useState('');
  const [error, setError] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);

  return (
    <div className="flex min-h-screen items-center justify-center bg-bg p-5">
      <form
        onSubmit={async (e) => {
          e.preventDefault();
          setBusy(true);
          setError(null);
          try {
            const res = await fetch('/v1/auth/login', {
              method: 'POST',
              headers: { 'Content-Type': 'application/json' },
              body: JSON.stringify({ email, password, device_name: 'Aether Ledger Admin Web' }),
            });
            const json = (await res.json()) as {
              success: boolean;
              data?: { access_token: string; refresh_token: string; user: Session['user'] };
              error?: { message: string };
            };
            if (!res.ok || !json.success || !json.data) {
              throw new Error(json.error?.message || 'Sign in failed');
            }
            onLogin({
              accessToken: json.data.access_token,
              refreshToken: json.data.refresh_token,
              user: json.data.user,
            });
          } catch (err) {
            setError(err instanceof Error ? err.message : 'Sign in failed');
          } finally {
            setBusy(false);
          }
        }}
        className="w-full max-w-sm space-y-4 rounded-2xl border border-border bg-surface p-6"
      >
        <div>
          <h1 className="text-xl font-semibold">Aether Ledger Admin</h1>
          <p className="mt-1 text-xs text-muted">
            Sign in with your existing Aether Account (`aether_codex_db`).
          </p>
        </div>
        {error && <p className="rounded-lg bg-outflow/10 px-3 py-2 text-xs text-outflow">{error}</p>}
        <input
          type="email"
          required
          value={email}
          onChange={(e) => setEmail(e.target.value)}
          placeholder="Email"
          className="w-full rounded-xl border border-border bg-surface-well px-3.5 py-2.5 text-sm text-text focus:border-accent focus:outline-none"
        />
        <input
          type="password"
          required
          value={password}
          onChange={(e) => setPassword(e.target.value)}
          placeholder="Password"
          className="w-full rounded-xl border border-border bg-surface-well px-3.5 py-2.5 text-sm text-text focus:border-accent focus:outline-none"
        />
        <button
          disabled={busy}
          className="w-full rounded-xl bg-accent py-2.5 text-sm font-semibold text-on-accent disabled:opacity-50"
        >
          {busy ? 'Signing in…' : 'Sign in'}
        </button>
      </form>
    </div>
  );
}
