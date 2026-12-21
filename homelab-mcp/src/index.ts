import { McpServer } from '@modelcontextprotocol/sdk/server/mcp.js';
import { StdioServerTransport } from '@modelcontextprotocol/sdk/server/stdio.js';
import { z } from 'zod';
import { clampLines, requireConfirm, validateServiceControl } from './validation.js';

const HUB_API_URL = (process.env.HUB_API_URL || 'http://192.168.100.22').replace(/\/+$/, '');
const HUB_API_TOKEN = process.env.HUB_API_TOKEN || '';
const CF_TOKEN = process.env.CLOUDFLARE_API_TOKEN || '';
const CF_ACCOUNT_ID = process.env.CLOUDFLARE_ACCOUNT_ID || '';

// Startup diagnostics go strictly to stderr (never stdout for stdio MCP transport)
if (!HUB_API_TOKEN) {
  console.error('[homelab-mcp] WARN: HUB_API_TOKEN is not set; authenticated /hub-api/v2/ tools will fail.');
}
if (!CF_TOKEN) {
  console.error('[homelab-mcp] WARN: CLOUDFLARE_API_TOKEN is not set; Cloudflare tools are disabled.');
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

const server = new McpServer({
  name: 'homelab-m700',
  version: '1.0.0',
});

// ---------------- Homelab Tools ----------------
server.tool('get_system_status', 'Get live M700 CPU, RAM, temps, eno1 link speed, Pi-hole state, and LAN alarm state.', {}, async () => {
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
});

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
        await cfFetch(`/accounts/${encodeURIComponent(acct)}/cfd_tunnel/${encodeURIComponent(tunnel_id)}/configurations`, {
          method: 'PUT',
          body: JSON.stringify({ config: { ingress } }),
        })
      );
    } catch (e) {
      return errText(e instanceof Error ? e.message : String(e));
    }
  }
);

// Startup token scope verification (non-blocking warning to stderr)
if (CF_TOKEN) {
  cfFetch('/user/tokens/verify')
    .then(() => console.error('[homelab-mcp] Cloudflare API token verified.'))
    .catch((e) => console.error(`[homelab-mcp] WARN: Cloudflare token check failed: ${e instanceof Error ? e.message : e}`));
}

const transport = new StdioServerTransport();
await server.connect(transport);
