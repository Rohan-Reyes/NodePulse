import type { ActivityResponse, HistoryPoint, HubMeta, HubSnapshot, Hyper120Response, LanAlarmState, SpeedtestResult } from '../types';

const TOKEN_KEY = 'm700_hub_bearer_token';

export function getStoredToken(): string {
  try {
    return localStorage.getItem(TOKEN_KEY) || '';
  } catch {
    return '';
  }
}

export function setStoredToken(token: string) {
  try {
    if (token.trim()) localStorage.setItem(TOKEN_KEY, token.trim());
    else localStorage.removeItem(TOKEN_KEY);
  } catch {
    // ignore storage errors
  }
}

function authHeaders(includeJson = true): HeadersInit {
  const h: Record<string, string> = {};
  if (includeJson) h['Content-Type'] = 'application/json';
  const tok = getStoredToken();
  if (tok) h['Authorization'] = `Bearer ${tok}`;
  return h;
}

export async function fetchMeta(): Promise<HubMeta> {
  const r = await fetch('/hub-api/v2/meta', { cache: 'no-store' });
  if (!r.ok) throw new Error(`HTTP ${r.status}`);
  return r.json();
}

export async function fetchSnapshot(): Promise<HubSnapshot> {
  const r = await fetch('/hub-api/status', { cache: 'no-store' });
  if (!r.ok) throw new Error(`HTTP ${r.status}`);
  return r.json();
}

export async function fetchActivity(): Promise<ActivityResponse> {
  const r = await fetch('/hub-api/activity', { cache: 'no-store' });
  if (!r.ok) throw new Error(`HTTP ${r.status}`);
  return r.json();
}

export async function fetchHistory(): Promise<{ points: HistoryPoint[] }> {
  const r = await fetch('/hub-api/history', { cache: 'no-store' });
  if (!r.ok) throw new Error(`HTTP ${r.status}`);
  return r.json();
}

export async function fetchHyper120(range: '24h' | '7d' | '30d'): Promise<Hyper120Response> {
  const r = await fetch(`/hub-api/hyper120-history?range=${range}`, { cache: 'no-store' });
  if (!r.ok) throw new Error(`HTTP ${r.status}`);
  return r.json();
}

export async function fetchSpeedtestHistory(): Promise<{ history?: SpeedtestResult[] }> {
  const r = await fetch('/speedtest/api/history', { cache: 'no-store' });
  if (!r.ok) throw new Error(`HTTP ${r.status}`);
  return r.json();
}

export async function fetchLanAlarm(): Promise<LanAlarmState> {
  const r = await fetch('/hub-api/lan-alarm', { cache: 'no-store' });
  if (!r.ok) throw new Error(`HTTP ${r.status}`);
  return r.json();
}

export async function setLanAlarm(enabled: boolean): Promise<LanAlarmState> {
  const tok = getStoredToken();
  const url = tok ? '/hub-api/v2/lan-alarm' : '/hub-api/lan-alarm';
  const r = await fetch(url, {
    method: 'POST',
    headers: authHeaders(true),
    body: JSON.stringify({ enabled }),
  });
  const d = await r.json().catch(() => ({}));
  if (!r.ok) throw new Error(d.error || `HTTP ${r.status}`);
  return d;
}

export async function testLanAlarm(): Promise<void> {
  const tok = getStoredToken();
  const url = tok ? '/hub-api/v2/lan-alarm/test' : '/hub-api/lan-alarm/test';
  const r = await fetch(url, {
    method: 'POST',
    headers: authHeaders(true),
    body: '{}',
  });
  const d = await r.json().catch(() => ({}));
  if (!r.ok || d.ok === false) throw new Error(d.error || `HTTP ${r.status}`);
}

export async function setPiHoleBlocking(blocking: boolean, timer: number | null): Promise<void> {
  const tok = getStoredToken();
  const url = tok ? '/hub-api/v2/pihole/blocking' : '/hub-api/pihole/blocking';
  const r = await fetch(url, {
    method: 'POST',
    headers: authHeaders(true),
    body: JSON.stringify({ blocking, timer }),
  });
  const d = await r.json().catch(() => ({}));
  if (!r.ok) throw new Error(d.error || `HTTP ${r.status}`);
}

export async function controlService(
  unit: string,
  action: 'start' | 'stop' | 'restart'
): Promise<{ ok: boolean; unit: string; action: string; status?: Record<string, unknown> }> {
  const r = await fetch(`/hub-api/v2/services/${encodeURIComponent(unit)}/${action}`, {
    method: 'POST',
    headers: authHeaders(true),
    body: '{}',
  });
  const d = await r.json().catch(() => ({}));
  if (!r.ok) throw new Error(d.error || `HTTP ${r.status}`);
  return d;
}

export async function fetchServiceLogs(unit: string, lines = 120): Promise<{ unit: string; lines: number; output: string }> {
  const r = await fetch(`/hub-api/v2/services/${encodeURIComponent(unit)}/logs?lines=${lines}`, {
    headers: authHeaders(false),
    cache: 'no-store',
  });
  const d = await r.json().catch(() => ({}));
  if (!r.ok) throw new Error(d.error || `HTTP ${r.status}`);
  return d;
}

export async function systemPower(action: 'reboot' | 'shutdown'): Promise<void> {
  const r = await fetch(`/hub-api/v2/system/${action}`, {
    method: 'POST',
    headers: {
      ...authHeaders(true),
      'X-Confirm-Action': action,
    },
    body: '{}',
  });
  const d = await r.json().catch(() => ({}));
  if (!r.ok) throw new Error(d.error || `HTTP ${r.status}`);
}
