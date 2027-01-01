import type { Env } from './env';
import { authenticateRequest, handlePublicAuthRoutes } from './auth';
import { handleLedgerRoutes } from './ledger';
import { errorResponse, handleCors, successResponse } from './response';

export default {
  async fetch(request: Request, env: Env): Promise<Response> {
    const requestId = crypto.randomUUID();
    const cors = handleCors(request);
    if (cors) return cors;

    const url = new URL(request.url);
    const pathname = url.pathname;

    if (!pathname.startsWith('/v1/')) {
      if (env.ASSETS) return env.ASSETS.fetch(request);
      return new Response('Aether Ledger Worker running.', { status: 200 });
    }

    try {
      if (request.method === 'GET' && pathname === '/v1/health') {
        return successResponse(
          { service: 'aether-ledger', status: 'ok', environment: env.ENVIRONMENT || 'development' },
          requestId
        );
      }

      const publicAuth = await handlePublicAuthRoutes(request, env, requestId, pathname);
      if (publicAuth) return publicAuth;

      const claims = await authenticateRequest(request, env);
      if (!claims?.sub) {
        return errorResponse('UNAUTHORIZED', 'Sign in with your Aether Account.', requestId, 401);
      }

      if (request.method === 'GET' && pathname === '/v1/auth/me') {
        return successResponse({ user: { id: claims.sub, email: claims.email, name: claims.name } }, requestId);
      }

      const ledgerRes = await handleLedgerRoutes(request, env, requestId, pathname, claims);
      if (ledgerRes) return ledgerRes;

      return errorResponse('NOT_FOUND', `Route not found: ${request.method} ${pathname}`, requestId, 404);
    } catch (err) {
      return errorResponse('INTERNAL_ERROR', err instanceof Error ? err.message : 'Internal error', requestId, 500);
    }
  },
};
