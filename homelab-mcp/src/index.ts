import { createServer, type IncomingMessage, type ServerResponse } from 'node:http';
import { createHash, createHmac, randomBytes, timingSafeEqual } from 'node:crypto';
import { McpServer } from '@modelcontextprotocol/sdk/server/mcp.js';
import { StreamableHTTPServerTransport } from '@modelcontextprotocol/sdk/server/streamableHttp.js';
import { z } from 'zod';
import { clampLines, requireConfirm, validateServiceControl } from './validation.js';

const HOST = process.env.HOST || '127.0.0.1';
const PORT = Number(process.env.PORT || 8788);
const PUBLIC_BASE_URL = (process.env.PUBLIC_BASE_URL || 'https://mcp.aten-systems.site').replace(/\/+$/, '');
const MCP_API_TOKEN = process.env.MCP_API_TOKEN || '';
const OAUTH_CLIENT_ID = process.env.OAUTH_CLIENT_ID || '';
const OAUTH_CLIENT_SECRET = process.env.OAUTH_CLIENT_SECRET || '';
const HUB_API_URL = (process.env.HUB_API_URL || 'http://127.0.0.1:8099').replace(/\/+$/, '');
const HUB_API_TOKEN = process.env.HUB_API_TOKEN || '';
const CF_TOKEN = process.env.CLOUDFLARE_API_TOKEN || '';
const CF_ACCOUNT_ID = process.env.CLOUDFLARE_ACCOUNT_ID || '';

if (!MCP_API_TOKEN) {
  console.error('[homelab-mcp] WARN: MCP_API_TOKEN is not set; /mcp will fail closed with 503.');
}
if (!OAUTH_CLIENT_ID || !OAUTH_CLIENT_SECRET) {
  console.error('[homelab-mcp] WARN: OAUTH_CLIENT_ID/OAUTH_CLIENT_SECRET not set; OAuth endpoints disabled.');
}
if (!HUB_API_TOKEN) {
  console.error('[homelab-mcp] WARN: HUB_API_TOKEN is not set; authenticated /hub-api/v2/ tools will fail.');
}

interface AuthCodeRecord {
  clientId: string;
  redirectUri: string;
  codeChallenge?: string;
  codeChallengeMethod?: string;
  expiresAt: number;
}

const authCodes = new Map<string, AuthCodeRecord>();

function safeEq(a: string, b: string): boolean {
  const ab = Buffer.from(a, 'utf8');
  const bb = Buffer.from(b, 'utf8');
  return ab.length === bb.length && timingSafeEqual(ab, bb);
}

function signToken(kind: 'access' | 'refresh', ttlSec: number): string {
  const exp = Math.floor(Date.now() / 1000) + ttlSec;
  const nonce = randomBytes(12).toString('hex');
  const payload = `${kind}.${exp}.${nonce}`;
  const sig = createHmac('sha256', MCP_API_TOKEN).update(payload).digest('base64url');
  return `${payload}.${sig}`;
}

function verifySignedToken(token: string, expectedKind: 'access' | 'refresh'): boolean {
  if (!MCP_API_TOKEN) return false;
  const parts = token.split('.');
  if (parts.length !== 4) return false;
  const [kind, expStr, nonce, sig] = parts;
  if (kind !== expectedKind) return false;
  const exp = Number(expStr);
  if (!Number.isFinite(exp) || exp < Math.floor(Date.now() / 1000)) return false;
  const payload = `${kind}.${expStr}.${nonce}`;
  const expectedSig = createHmac('sha256', MCP_API_TOKEN).update(payload).digest('base64url');
  return safeEq(sig, expectedSig);
}

function verifyBearer(req: IncomingMessage): { ok: true } | { ok: false; code: number; error: string } {
  if (!MCP_API_TOKEN) {
    return { ok: false, code: 503, error: 'MCP_API_TOKEN is not configured on server' };
  }
  const auth = req.headers.authorization || '';
  if (!auth.startsWith('Bearer ')) {
    return { ok: false, code: 401, error: 'Missing Bearer token' };
  }
  const supplied = auth.slice(7).trim();
  if (!supplied) return { ok: false, code: 401, error: 'Empty Bearer token' };
  if (safeEq(supplied, MCP_API_TOKEN) || verifySignedToken(supplied, 'access')) {
    return { ok: true };
  }
  return { ok: false, code: 401, error: 'Invalid or expired Bearer token' };
}

async function readBody(req: IncomingMessage, maxBytes = 65536): Promise<string> {
  const chunks: Buffer[] = [];
  let total = 0;
  for await (const c of req) {
    const buf = Buffer.isBuffer(c) ? c : Buffer.from(c);
    total += buf.length;
    if (total > maxBytes) throw new Error('Request body too large');
    chunks.push(buf);
  }
  return Buffer.concat(chunks).toString('utf8');
}

function parseFormOrJson(raw: string, contentType = ''): Record<string, string> {
  if (contentType.includes('application/json')) {
    try {
      const obj = JSON.parse(raw || '{}') as Record<string, unknown>;
      const out: Record<string, string> = {};
      for (const [k, v] of Object.entries(obj)) out[k] = String(v ?? '');
      return out;
    } catch {
      return {};
    }
  }
  const params = new URLSearchParams(raw);
  const out: Record<string, string> = {};
  for (const [k, v] of params.entries()) out[k] = v;
  return out;
}

function extractClientCreds(req: IncomingMessage, body: Record<string, string>): { id: string; secret: string } {
  const auth = req.headers.authorization || '';
  if (auth.startsWith('Basic ')) {
    const decoded = Buffer.from(auth.slice(6).trim(), 'base64').toString('utf8');
    const idx = decoded.indexOf(':');
    if (idx !== -1) {
      return { id: decoded.slice(0, idx), secret: decoded.slice(idx + 1) };
    }
  }
  return { id: body.client_id || '', secret: body.client_secret || '' };
}

function escHtml(s: string): string {
  return s.replace(/[&<>"']/g, (c) => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c] || c));
}

async function hubFetch(path: string, init: RequestInit = {}, auth = false): Promise<unknown> {
  const headers: Record<string, string> = { ...(init.headers as Record<string, string> | undefined) };
  if (init.body && !headers['Content-Type']) {
    headers['Content-Type'] = 'application/json';
  }
  if (auth) {
    if (!HUB_API_TOKEN) throw new Error('HUB_API_TOKEN environment variable is required.');
    headers['Authorization'] = `Bearer ${HUB_API_TOKEN}`;
  }
  const res = await fetch(`${HUB_API_URL}${path}`, { ...init, headers });
  const text = await res.text();
  let data: unknown = text;
  try {
    data = JSON.parse(text);
  } catch {
    // plain text fallback
  }
  if (!res.ok) {
    throw new Error(`Hub API ${res.status} on ${path}: ${typeof data === 'string' ? data : JSON.stringify(data)}`);
  }
  return data;
}

async function cfFetch(path: string, init: RequestInit = {}): Promise<unknown> {
  if (!CF_TOKEN) throw new Error('CLOUDFLARE_API_TOKEN environment variable is not set.');
  const headers: Record<string, string> = {
    Authorization: `Bearer ${CF_TOKEN}`,
    ...(init.headers as Record<string, string> | undefined),
  };
  if (init.body && !headers['Content-Type']) {
    headers['Content-Type'] = 'application/json';
  }
  const res = await fetch(`https://api.cloudflare.com/client/v4${path}`, { ...init, headers });
  const data = (await res.json().catch(() => ({}))) as { success?: boolean; errors?: unknown; result?: unknown };
  if (!res.ok || data.success === false) {
    throw new Error(`Cloudflare API ${res.status} on ${path}: ${JSON.stringify(data.errors || data)}`);
  }
  return data.result;
}

function okText(val: unknown) {
  return { content: [{ type: 'text' as const, text: JSON.stringify(val, null, 2) }] };
}

function errText(msg: string) {
  return { content: [{ type: 'text' as const, text: msg }], isError: true };
}

function buildMcpServer(): McpServer {
  const server = new McpServer({
    name: 'homelab-m700',
    version: '2.0.0',
  });

  // ---------------- Homelab Tools ----------------
  server.tool(
    'get_system_status',
    'Get live M700 CPU, RAM, temps, eno1 link speed, Pi-hole state, and LAN alarm state.',
    {},
    async () => {
      try {
        const [status, alarm] = await Promise.all([
          hubFetch('/hub-api/status') as Promise<Record<string, unknown>>,
          hubFetch('/hub-api/lan-alarm'),
        ]);
        return okText({
          generated_at: status.generated_at,
          system: status.system,
          extras: status.extras,
          lan_alarm: alarm,
        });
      } catch (e) {
        return errText(e instanceof Error ? e.message : String(e));
      }
    }
  );

  server.tool(
    'list_services',
    'List M700 monitored services, filterable by category and active status.',
    {
      category: z.enum(['Web apps', 'ATEN', 'Network', 'Infra']).optional(),
      status: z.enum(['active', 'inactive', 'failed']).optional(),
    },
    async ({ category, status }) => {
      try {
        const data = (await hubFetch('/hub-api/status')) as { services?: Array<Record<string, unknown>> };
        let list = data.services || [];
        if (category) list = list.filter((s) => s.group === category);
        if (status) list = list.filter((s) => s.active === status);
        return okText({ count: list.length, services: list });
      } catch (e) {
        return errText(e instanceof Error ? e.message : String(e));
      }
    }
  );

  server.tool(
    'get_service_logs',
    'Tail journalctl logs for any allowlisted M700 systemd unit.',
    {
      unit: z.string().min(1).max(64),
      lines: z.number().int().min(1).max(500).optional(),
    },
    async ({ unit, lines }) => {
      const v = validateServiceControl(unit, 'restart');
      if (!v.ok) return errText(v.reason);
      try {
        const n = clampLines(lines);
        const res = await hubFetch(`/hub-api/v2/services/${encodeURIComponent(unit)}/logs?lines=${n}`, {}, true);
        return okText(res);
      } catch (e) {
        return errText(e instanceof Error ? e.message : String(e));
      }
    }
  );

  server.tool(
    'control_service',
    'Start, stop, or restart an allowlisted M700 systemd unit. Refuses stopping protected units.',
    {
      unit: z.string().min(1).max(64),
      action: z.enum(['start', 'stop', 'restart']),
    },
    async ({ unit, action }) => {
      const v = validateServiceControl(unit, action);
      if (!v.ok) return errText(v.reason);
      try {
        const res = await hubFetch(
          `/hub-api/v2/services/${encodeURIComponent(unit)}/${action}`,
          { method: 'POST', body: '{}' },
          true
        );
        return okText(res);
      } catch (e) {
        return errText(e instanceof Error ? e.message : String(e));
      }
    }
  );

  server.tool(
    'toggle_pihole',
    'Enable or pause Pi-hole DNS blocking (optional pause timer in seconds).',
    {
      blocking: z.boolean(),
      timer: z.number().int().min(1).max(86400).nullable().optional(),
    },
    async ({ blocking, timer }) => {
      try {
        const res = await hubFetch(
          '/hub-api/v2/pihole/blocking',
          { method: 'POST', body: JSON.stringify({ blocking, timer: timer ?? (blocking ? null : 300) }) },
          true
        );
        return okText(res);
      } catch (e) {
        return errText(e instanceof Error ? e.message : String(e));
      }
    }
  );

  server.tool(
    'toggle_lan_alarm',
    'Enable or disable the M700 internal PC speaker LAN alarm.',
    { enabled: z.boolean() },
    async ({ enabled }) => {
      try {
        const res = await hubFetch(
          '/hub-api/v2/lan-alarm',
          { method: 'POST', body: JSON.stringify({ enabled }) },
          true
        );
        return okText(res);
      } catch (e) {
        return errText(e instanceof Error ? e.message : String(e));
      }
    }
  );

  server.tool('test_lan_alarm', 'Play a test 3-beep LAN alarm on the M700 internal PC speaker.', {}, async () => {
    try {
      const res = await hubFetch('/hub-api/v2/lan-alarm/test', { method: 'POST', body: '{}' }, true);
      return okText(res);
    } catch (e) {
      return errText(e instanceof Error ? e.message : String(e));
    }
  });

  server.tool(
    'get_hyper120_summary',
    'Fetch Hyper120 analytics summary for 24h, 7d, or 30d.',
    { range: z.enum(['24h', '7d', '30d']).default('24h') },
    async ({ range }) => {
      try {
        const res = await hubFetch(`/hub-api/hyper120-history?range=${range}`);
        return okText(res);
      } catch (e) {
        return errText(e instanceof Error ? e.message : String(e));
      }
    }
  );

  server.tool('run_speedtest_summary', 'Read recent M700 LAN/Tailscale speedtest history.', {}, async () => {
    try {
      const res = await hubFetch('/speedtest/api/history');
      return okText(res);
    } catch (e) {
      return errText(e instanceof Error ? e.message : String(e));
    }
  });

  // ---------------- Cloudflare Tools ----------------
  server.tool('cf_list_zones', 'List Cloudflare DNS zones visible to CLOUDFLARE_API_TOKEN.', {}, async () => {
    try {
      return okText(await cfFetch('/zones'));
    } catch (e) {
      return errText(e instanceof Error ? e.message : String(e));
    }
  });

  server.tool(
    'cf_list_dns_records',
    'List DNS records for a Cloudflare zone.',
    {
      zone_id: z.string().min(1),
      name: z.string().optional(),
      type: z.string().optional(),
    },
    async ({ zone_id, name, type }) => {
      try {
        const qs = new URLSearchParams();
        if (name) qs.set('name', name);
        if (type) qs.set('type', type);
        const q = qs.toString() ? `?${qs.toString()}` : '';
        return okText(await cfFetch(`/zones/${encodeURIComponent(zone_id)}/dns_records${q}`));
      } catch (e) {
        return errText(e instanceof Error ? e.message : String(e));
      }
    }
  );

  server.tool(
    'cf_list_tunnels',
    'List Cloudflare Zero-Trust tunnels in the configured account.',
    { account_id: z.string().optional() },
    async ({ account_id }) => {
      const acct = account_id || CF_ACCOUNT_ID;
      if (!acct) return errText('CLOUDFLARE_ACCOUNT_ID env var or account_id argument is required.');
      try {
        return okText(await cfFetch(`/accounts/${encodeURIComponent(acct)}/cfd_tunnel`));
      } catch (e) {
        return errText(e instanceof Error ? e.message : String(e));
      }
    }
  );

  server.tool(
    'cf_get_tunnel_ingress',
    'Get the ingress configuration for a Cloudflare Zero-Trust tunnel.',
    {
      tunnel_id: z.string().min(1),
      account_id: z.string().optional(),
    },
    async ({ tunnel_id, account_id }) => {
      const acct = account_id || CF_ACCOUNT_ID;
      if (!acct) return errText('CLOUDFLARE_ACCOUNT_ID env var or account_id argument is required.');
      try {
        return okText(
          await cfFetch(`/accounts/${encodeURIComponent(acct)}/cfd_tunnel/${encodeURIComponent(tunnel_id)}/configurations`)
        );
      } catch (e) {
        return errText(e instanceof Error ? e.message : String(e));
      }
    }
  );

  server.tool(
    'cf_upsert_dns_record',
    'Create or update a Cloudflare DNS record. GATED: requires confirm: true.',
    {
      zone_id: z.string().min(1),
      record_id: z.string().optional(),
      type: z.enum(['A', 'AAAA', 'CNAME', 'TXT', 'MX']),
      name: z.string().min(1),
      content: z.string().min(1),
      proxied: z.boolean().optional(),
      ttl: z.number().int().min(1).optional(),
      confirm: z.boolean(),
    },
    async ({ zone_id, record_id, type, name, content, proxied, ttl, confirm }) => {
      const g = requireConfirm(confirm, 'cf_upsert_dns_record');
      if (!g.ok) return errText(g.reason);
      try {
        const body = JSON.stringify({ type, name, content, proxied: proxied ?? true, ttl: ttl ?? 1 });
        const path = record_id
          ? `/zones/${encodeURIComponent(zone_id)}/dns_records/${encodeURIComponent(record_id)}`
          : `/zones/${encodeURIComponent(zone_id)}/dns_records`;
        const method = record_id ? 'PUT' : 'POST';
        return okText(await cfFetch(path, { method, body }));
      } catch (e) {
        return errText(e instanceof Error ? e.message : String(e));
      }
    }
  );

  server.tool(
    'cf_update_tunnel_ingress',
    'Update a Cloudflare Tunnel ingress ruleset. GATED: requires confirm: true.',
    {
      tunnel_id: z.string().min(1),
      account_id: z.string().optional(),
      ingress: z.array(
        z.object({
          hostname: z.string().optional(),
          path: z.string().optional(),
          service: z.string().min(1),
        })
      ),
      confirm: z.boolean(),
    },
    async ({ tunnel_id, account_id, ingress, confirm }) => {
      const g = requireConfirm(confirm, 'cf_update_tunnel_ingress');
      if (!g.ok) return errText(g.reason);
      const acct = account_id || CF_ACCOUNT_ID;
      if (!acct) return errText('CLOUDFLARE_ACCOUNT_ID env var or account_id argument is required.');
      try {
        return okText(
          await cfFetch(
            `/accounts/${encodeURIComponent(acct)}/cfd_tunnel/${encodeURIComponent(tunnel_id)}/configurations`,
            {
              method: 'PUT',
              body: JSON.stringify({ config: { ingress } }),
            }
          )
        );
      } catch (e) {
        return errText(e instanceof Error ? e.message : String(e));
      }
    }
  );

  return server;
}

function setCors(res: ServerResponse) {
  res.setHeader('Access-Control-Allow-Origin', '*');
  res.setHeader('Access-Control-Allow-Methods', 'GET, POST, DELETE, OPTIONS');
  res.setHeader('Access-Control-Allow-Headers', 'Content-Type, Authorization, Mcp-Session-Id, MCP-Protocol-Version');
  res.setHeader('Access-Control-Expose-Headers', 'Mcp-Session-Id');
}

function sendJson(res: ServerResponse, code: number, data: unknown, extraHeaders: Record<string, string> = {}) {
  res.writeHead(code, { 'Content-Type': 'application/json', 'Cache-Control': 'no-store', ...extraHeaders });
  res.end(JSON.stringify(data));
}

const httpServer = createServer(async (req, res) => {
  setCors(res);
  const fullUrl = new URL(req.url || '/', PUBLIC_BASE_URL);
  const urlPath = fullUrl.pathname;

  if (req.method === 'OPTIONS') {
    res.writeHead(204);
    res.end();
    return;
  }

  // Health check
  if (urlPath === '/health' && req.method === 'GET') {
    return sendJson(res, 200, {
      ok: true,
      service: 'homelab-mcp',
      transport: 'streamable-http',
      authConfigured: Boolean(MCP_API_TOKEN),
      oauthConfigured: Boolean(OAUTH_CLIENT_ID && OAUTH_CLIENT_SECRET),
      cloudflareConfigured: Boolean(CF_TOKEN),
    });
  }

  // OAuth 2.1 Discovery (RFC 9728 + RFC 8414)
  if (
    (urlPath === '/.well-known/oauth-protected-resource' ||
      urlPath === '/.well-known/oauth-protected-resource/mcp') &&
    req.method === 'GET'
  ) {
    return sendJson(res, 200, {
      resource: `${PUBLIC_BASE_URL}/mcp`,
      authorization_servers: [PUBLIC_BASE_URL],
      bearer_methods_supported: ['header'],
    });
  }

  if (urlPath === '/.well-known/oauth-authorization-server' && req.method === 'GET') {
    return sendJson(res, 200, {
      issuer: PUBLIC_BASE_URL,
      authorization_endpoint: `${PUBLIC_BASE_URL}/oauth/authorize`,
      token_endpoint: `${PUBLIC_BASE_URL}/oauth/token`,
      response_types_supported: ['code'],
      grant_types_supported: ['authorization_code', 'client_credentials', 'refresh_token'],
      token_endpoint_auth_methods_supported: ['client_secret_post', 'client_secret_basic'],
      code_challenge_methods_supported: ['S256', 'plain'],
    });
  }

  // OAuth Authorize (interactive consent requiring OAUTH_CLIENT_SECRET)
  if (urlPath === '/oauth/authorize' && req.method === 'GET') {
    if (!OAUTH_CLIENT_ID || !OAUTH_CLIENT_SECRET) {
      return sendJson(res, 503, { error: 'OAuth not configured' });
    }
    const clientId = fullUrl.searchParams.get('client_id') || '';
    const redirectUri = fullUrl.searchParams.get('redirect_uri') || '';
    const state = fullUrl.searchParams.get('state') || '';
    const codeChallenge = fullUrl.searchParams.get('code_challenge') || '';
    const codeChallengeMethod = fullUrl.searchParams.get('code_challenge_method') || 'S256';
    if (!safeEq(clientId, OAUTH_CLIENT_ID) || !redirectUri.startsWith('https://')) {
      return sendJson(res, 400, { error: 'invalid_request', error_description: 'Invalid client_id or redirect_uri' });
    }
    res.writeHead(200, { 'Content-Type': 'text/html; charset=utf-8', 'Cache-Control': 'no-store' });
    res.end(`<!doctype html><html><head><meta name="viewport" content="width=device-width,initial-scale=1"><title>Authorize NodePulse MCP</title>
<style>body{font-family:system-ui,sans-serif;background:#090b10;color:#f4f4f5;display:flex;align-items:center;justify-content:center;min-height:100vh;margin:0;padding:16px}.card{background:#11141c;border:1px solid #252b3b;border-radius:16px;padding:24px;max-width:400px;width:100%}h2{margin:0 0 8px}p{color:#9ca3af;font-size:14px}input{width:100%;box-sizing:border-box;padding:10px 12px;border-radius:10px;border:1px solid #252b3b;background:#090b10;color:#fff;margin:12px 0}button{width:100%;padding:11px;border:none;border-radius:10px;background:#10b981;color:#032217;font-weight:700;cursor:pointer}</style></head>
<body><form class="card" method="POST" action="/oauth/authorize">
<h2>Authorize NodePulse MCP</h2>
<p>Enter your OAuth Client Secret to grant access to <b>${escHtml(clientId)}</b>.</p>
<input type="hidden" name="client_id" value="${escHtml(clientId)}"/>
<input type="hidden" name="redirect_uri" value="${escHtml(redirectUri)}"/>
<input type="hidden" name="state" value="${escHtml(state)}"/>
<input type="hidden" name="code_challenge" value="${escHtml(codeChallenge)}"/>
<input type="hidden" name="code_challenge_method" value="${escHtml(codeChallengeMethod)}"/>
<input type="password" name="client_secret" placeholder="OAuth Client Secret" required autofocus/>
<button type="submit">Approve &amp; Connect</button>
</form></body></html>`);
    return;
  }

  if (urlPath === '/oauth/authorize' && req.method === 'POST') {
    if (!OAUTH_CLIENT_ID || !OAUTH_CLIENT_SECRET) {
      return sendJson(res, 503, { error: 'OAuth not configured' });
    }
    const body = parseFormOrJson(await readBody(req), req.headers['content-type'] || '');
    const { client_id = '', client_secret = '', redirect_uri = '', state = '', code_challenge = '', code_challenge_method = 'S256' } = body;
    if (!safeEq(client_id, OAUTH_CLIENT_ID) || !safeEq(client_secret, OAUTH_CLIENT_SECRET) || !redirect_uri.startsWith('https://')) {
      return sendJson(res, 403, { error: 'access_denied', error_description: 'Invalid credentials' });
    }
    const code = randomBytes(24).toString('base64url');
    authCodes.set(code, {
      clientId: client_id,
      redirectUri: redirect_uri,
      codeChallenge: code_challenge || undefined,
      codeChallengeMethod: code_challenge_method || 'S256',
      expiresAt: Date.now() + 5 * 60 * 1000,
    });
    const redir = new URL(redirect_uri);
    redir.searchParams.set('code', code);
    if (state) redir.searchParams.set('state', state);
    res.writeHead(302, { Location: redir.toString() });
    res.end();
    return;
  }

  // OAuth Token Endpoint
  if (urlPath === '/oauth/token' && req.method === 'POST') {
    if (!OAUTH_CLIENT_ID || !OAUTH_CLIENT_SECRET || !MCP_API_TOKEN) {
      return sendJson(res, 503, { error: 'server_error', error_description: 'OAuth not configured' });
    }
    const body = parseFormOrJson(await readBody(req), req.headers['content-type'] || '');
    const { id, secret } = extractClientCreds(req, body);
    const grantType = body.grant_type || '';

    if (!safeEq(id, OAUTH_CLIENT_ID) || !safeEq(secret, OAUTH_CLIENT_SECRET)) {
      return sendJson(res, 401, { error: 'invalid_client', error_description: 'Invalid client_id or client_secret' });
    }

    if (grantType === 'client_credentials') {
      return sendJson(res, 200, {
        access_token: signToken('access', 86400),
        token_type: 'Bearer',
        expires_in: 86400,
      });
    }

    if (grantType === 'authorization_code') {
      const code = body.code || '';
      const rec = authCodes.get(code);
      authCodes.delete(code);
      if (!rec || rec.expiresAt < Date.now() || !safeEq(rec.clientId, id)) {
        return sendJson(res, 400, { error: 'invalid_grant', error_description: 'Invalid or expired authorization code' });
      }
      if (rec.codeChallenge) {
        const verifier = body.code_verifier || '';
        const computed =
          rec.codeChallengeMethod === 'plain'
            ? verifier
            : createHash('sha256').update(verifier).digest('base64url');
        if (!safeEq(computed, rec.codeChallenge)) {
          return sendJson(res, 400, { error: 'invalid_grant', error_description: 'PKCE verification failed' });
        }
      }
      return sendJson(res, 200, {
        access_token: signToken('access', 86400),
        refresh_token: signToken('refresh', 30 * 86400),
        token_type: 'Bearer',
        expires_in: 86400,
      });
    }

    if (grantType === 'refresh_token') {
      const rt = body.refresh_token || '';
      if (!verifySignedToken(rt, 'refresh')) {
        return sendJson(res, 400, { error: 'invalid_grant', error_description: 'Invalid refresh token' });
      }
      return sendJson(res, 200, {
        access_token: signToken('access', 86400),
        refresh_token: signToken('refresh', 30 * 86400),
        token_type: 'Bearer',
        expires_in: 86400,
      });
    }

    return sendJson(res, 400, { error: 'unsupported_grant_type' });
  }

  // Streamable HTTP MCP endpoint
  if (urlPath === '/mcp') {
    const auth = verifyBearer(req);
    if (!auth.ok) {
      const extra: Record<string, string> =
        auth.code === 401
          ? { 'WWW-Authenticate': `Bearer resource_metadata="${PUBLIC_BASE_URL}/.well-known/oauth-protected-resource"` }
          : {};
      return sendJson(res, auth.code, { error: auth.error }, extra);
    }

    const server = buildMcpServer();
    const transport = new StreamableHTTPServerTransport({ sessionIdGenerator: undefined });
    res.on('close', () => {
      transport.close().catch(() => {});
      server.close().catch(() => {});
    });

    try {
      await server.connect(transport);
      await transport.handleRequest(req, res);
    } catch (err) {
      if (!res.headersSent) {
        sendJson(res, 500, { error: err instanceof Error ? err.message : 'Internal MCP error' });
      }
    }
    return;
  }

  sendJson(res, 404, { error: 'Not Found' });
});

if (CF_TOKEN) {
  cfFetch('/user/tokens/verify')
    .then(() => console.error('[homelab-mcp] Cloudflare API token verified.'))
    .catch((e) => console.error(`[homelab-mcp] WARN: Cloudflare token check failed: ${e instanceof Error ? e.message : e}`));
}

httpServer.listen(PORT, HOST, () => {
  console.error(`[homelab-mcp] Streamable HTTP MCP + OAuth 2.1 listening on http://${HOST}:${PORT}/mcp`);
});
