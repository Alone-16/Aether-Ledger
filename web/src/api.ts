export interface Session {
  accessToken: string;
  refreshToken: string;
  user: { id: string; email: string; name: string | null };
}

const KEY = 'aether_ledger_session';

export function loadSession(): Session | null {
  try {
    const raw = localStorage.getItem(KEY);
    return raw ? (JSON.parse(raw) as Session) : null;
  } catch {
    return null;
  }
}

export function saveSession(s: Session | null) {
  if (s) localStorage.setItem(KEY, JSON.stringify(s));
  else localStorage.removeItem(KEY);
}

export function formatInr(minor: number): string {
  const neg = minor < 0;
  const abs = Math.abs(minor);
  const whole = Math.floor(abs / 100);
  const frac = abs % 100;
  const s = String(whole);
  const grouped =
    s.length <= 3
      ? s
      : `${s
          .slice(0, -3)
          .split('')
          .reverse()
          .join('')
          .match(/.{1,2}/g)!
          .join(',')
          .split('')
          .reverse()
          .join('')},${s.slice(-3)}`;
  return `${neg ? '−' : ''}₹${grouped}${frac === 0 ? '' : `.${String(frac).padStart(2, '0')}`}`;
}

export async function apiFetch<T>(
  path: string,
  options: RequestInit = {},
  session: Session | null = loadSession(),
  onSessionUpdate?: (s: Session | null) => void
): Promise<T> {
  const headers = new Headers(options.headers || {});
  headers.set('Content-Type', 'application/json');
  if (session?.accessToken) {
    headers.set('Authorization', `Bearer ${session.accessToken}`);
  }

  let res = await fetch(path, { ...options, headers });

  if (res.status === 401 && session?.refreshToken) {
    const refreshRes = await fetch('/v1/auth/refresh', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ refresh_token: session.refreshToken }),
    });
    if (refreshRes.ok) {
      const json = (await refreshRes.json()) as { data: { access_token: string } };
      const updated: Session = { ...session, accessToken: json.data.access_token };
      saveSession(updated);
      onSessionUpdate?.(updated);
      headers.set('Authorization', `Bearer ${updated.accessToken}`);
      res = await fetch(path, { ...options, headers });
    } else {
      saveSession(null);
      onSessionUpdate?.(null);
    }
  }

  const body = (await res.json()) as { success: boolean; data: T; error?: { message: string } };
  if (!res.ok || !body.success) {
    throw new Error(body.error?.message || `Request failed (${res.status})`);
  }
  return body.data;
}
