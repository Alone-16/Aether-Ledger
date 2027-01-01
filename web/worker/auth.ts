import type { AuthUser, Env, JwtClaims } from './env';
import { deriveUserIdFromEmail, hashPassword, hashToken, signJWT, verifyJWT, verifyPassword } from './jwt';
import { errorResponse, successResponse } from './response';

interface UserRow extends AuthUser {
  password_hash?: string | null;
}

export async function authenticateRequest(request: Request, env: Env): Promise<JwtClaims | null> {
  const authHeader = request.headers.get('Authorization');
  if (authHeader && authHeader.startsWith('Bearer ')) {
    const claims = await verifyJWT(authHeader.slice(7).trim(), env.JWT_SECRET);
    if (claims?.sub) return claims;
  }
  return null;
}

export function isOwnerAdmin(claims: JwtClaims, env: Env): boolean {
  const configured = (env.OWNER_EMAIL || '').trim().toLowerCase();
  if (!configured) {
    // Allow authenticated local dev; fail closed in production until OWNER_EMAIL is set.
    return (env.ENVIRONMENT || 'development') !== 'production';
  }
  return (claims.email || '').trim().toLowerCase() === configured;
}

async function issueTokens(
  request: Request,
  env: Env,
  requestId: string,
  user: AuthUser,
  deviceName?: string
): Promise<Response> {
  const accessToken = await signJWT(
    { sub: user.id, email: user.email, name: user.name || undefined },
    env.JWT_SECRET,
    900
  );
  const rawRefresh = `${crypto.randomUUID()}-${crypto.randomUUID()}`;
  const tokenHash = await hashToken(rawRefresh);
  const expiresAt = Math.floor(Date.now() / 1000) + 30 * 24 * 3600;
  const ip = request.headers.get('CF-Connecting-IP') || '127.0.0.1';
  const device = deviceName || request.headers.get('User-Agent') || 'Aether Ledger';

  await env.AUTH_DB.prepare(
    `INSERT INTO refresh_tokens (id, user_id, token_hash, device_name, ip_address, expires_at, created_at, last_used_at)
     VALUES (?, ?, ?, ?, ?, ?, unixepoch(), unixepoch());`
  )
    .bind(crypto.randomUUID(), user.id, tokenHash, device, ip, expiresAt)
    .run();

  return successResponse(
    {
      user,
      access_token: accessToken,
      refresh_token: rawRefresh,
      expires_in: 900,
    },
    requestId
  );
}

export async function handlePublicAuthRoutes(
  request: Request,
  env: Env,
  requestId: string,
  pathname: string
): Promise<Response | null> {
  if (request.method === 'POST' && pathname === '/v1/auth/login') {
    const body = (await request.json().catch(() => ({}))) as Record<string, unknown>;
    const email = typeof body.email === 'string' ? body.email.toLowerCase().trim() : '';
    const password = typeof body.password === 'string' ? body.password : '';
    const deviceName = typeof body.device_name === 'string' ? body.device_name.slice(0, 120) : undefined;
    if (!email.includes('@') || !password) {
      return errorResponse('INVALID_INPUT', 'Email and password are required.', requestId, 400);
    }
    const userId = deriveUserIdFromEmail(email);
    const row = await env.AUTH_DB.prepare(
      'SELECT id, email, name, picture, password_hash FROM users WHERE LOWER(TRIM(email)) = ? OR id = ?;'
    )
      .bind(email, userId)
      .first<UserRow>();
    if (!row || !row.password_hash) {
      return errorResponse('INVALID_CREDENTIALS', 'Invalid email or password.', requestId, 401);
    }
    const valid = await verifyPassword(password, row.password_hash);
    if (!valid) {
      return errorResponse('INVALID_CREDENTIALS', 'Invalid email or password.', requestId, 401);
    }
    return issueTokens(
      request,
      env,
      requestId,
      { id: row.id, email: row.email, name: row.name, picture: row.picture },
      deviceName
    );
  }

  if (request.method === 'POST' && pathname === '/v1/auth/register') {
    const body = (await request.json().catch(() => ({}))) as Record<string, unknown>;
    const email = typeof body.email === 'string' ? body.email.toLowerCase().trim() : '';
    const password = typeof body.password === 'string' ? body.password : '';
    const name = typeof body.name === 'string' ? body.name.trim().slice(0, 80) : '';
    const deviceName = typeof body.device_name === 'string' ? body.device_name.slice(0, 120) : undefined;
    if (!email.includes('@') || password.length < 6) {
      return errorResponse('INVALID_INPUT', 'Valid email and password (6+ chars) required.', requestId, 400);
    }
    const userId = deriveUserIdFromEmail(email);
    const existing = await env.AUTH_DB.prepare(
      'SELECT id FROM users WHERE LOWER(TRIM(email)) = ? OR id = ?;'
    )
      .bind(email, userId)
      .first<{ id: string }>();
    if (existing) {
      return errorResponse('USER_EXISTS', 'Account already exists. Please sign in.', requestId, 409);
    }
    const passwordHash = await hashPassword(password);
    const user: AuthUser = { id: userId, email, name: name || email.split('@')[0], picture: null };
    await env.AUTH_DB.prepare(
      `INSERT INTO users (id, email, name, picture, password_hash, created_at)
       VALUES (?, ?, ?, NULL, ?, unixepoch());`
    )
      .bind(user.id, user.email, user.name, passwordHash)
      .run();
    return issueTokens(request, env, requestId, user, deviceName);
  }

  if (request.method === 'POST' && pathname === '/v1/auth/refresh') {
    const body = (await request.json().catch(() => ({}))) as Record<string, unknown>;
    const refreshToken = typeof body.refresh_token === 'string' ? body.refresh_token : '';
    if (!refreshToken) {
      return errorResponse('INVALID_INPUT', 'Missing refresh_token', requestId, 400);
    }
    const tokenHash = await hashToken(refreshToken);
    const rec = await env.AUTH_DB.prepare(
      'SELECT user_id FROM refresh_tokens WHERE token_hash = ? AND expires_at > unixepoch();'
    )
      .bind(tokenHash)
      .first<{ user_id: string }>();
    if (!rec) {
      return errorResponse('INVALID_REFRESH_TOKEN', 'Refresh token expired or revoked', requestId, 401);
    }
    await env.AUTH_DB.prepare(
      'UPDATE refresh_tokens SET last_used_at = unixepoch(), expires_at = unixepoch() + ? WHERE token_hash = ?;'
    )
      .bind(30 * 24 * 3600, tokenHash)
      .run();
    const userRow = await env.AUTH_DB.prepare('SELECT id, email, name, picture FROM users WHERE id = ?;')
      .bind(rec.user_id)
      .first<AuthUser>();
    const accessToken = await signJWT(
      { sub: rec.user_id, email: userRow?.email, name: userRow?.name || undefined },
      env.JWT_SECRET,
      900
    );
    return successResponse({ access_token: accessToken, expires_in: 900, user: userRow }, requestId);
  }

  if (request.method === 'POST' && pathname === '/v1/auth/logout') {
    const body = (await request.json().catch(() => ({}))) as Record<string, unknown>;
    if (typeof body.refresh_token === 'string' && body.refresh_token) {
      const tokenHash = await hashToken(body.refresh_token);
      await env.AUTH_DB.prepare('DELETE FROM refresh_tokens WHERE token_hash = ?;').bind(tokenHash).run();
    }
    return successResponse({ ok: true }, requestId);
  }

  return null;
}
