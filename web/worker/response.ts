const CORS_HEADERS: Record<string, string> = {
  'Access-Control-Allow-Origin': '*',
  'Access-Control-Allow-Methods': 'GET, POST, PUT, PATCH, DELETE, OPTIONS',
  'Access-Control-Allow-Headers': 'Content-Type, Authorization, X-Request-ID',
  'Content-Type': 'application/json; charset=utf-8',
  'X-Content-Type-Options': 'nosniff',
  'Referrer-Policy': 'strict-origin-when-cross-origin',
};

export function successResponse<T>(data: T, requestId: string, status = 200): Response {
  return new Response(JSON.stringify({ success: true, data, request_id: requestId }), {
    status,
    headers: { ...CORS_HEADERS, 'X-Request-ID': requestId },
  });
}

export function errorResponse(code: string, message: string, requestId: string, status = 400): Response {
  return new Response(
    JSON.stringify({ success: false, error: { code, message }, request_id: requestId }),
    { status, headers: { ...CORS_HEADERS, 'X-Request-ID': requestId } }
  );
}

export function handleCors(request: Request): Response | null {
  if (request.method === 'OPTIONS') {
    return new Response(null, { status: 204, headers: CORS_HEADERS });
  }
  return null;
}
