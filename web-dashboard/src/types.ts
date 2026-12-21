export interface StorageTier {
  label: string;
  path: string;
  total: number;
  used: number;
  free: number;
}

export interface DriveInfo {
  dev: string;
  model: string;
  serial: string;
  kind: string;
  capacity: number;
  passed: boolean;
  temp_c: number | null;
  power_on_hours: number | null;
  wear_remaining_pct: number | null;
  reallocated: number | null;
  pending: number | null;
  tbw_gb: number | null;
}

export interface DockerContainer {
  name: string;
  healthy: boolean;
  status: string;
}

export interface SystemInfo {
  hostname: string;
  model: string;
  cpu_model: string;
  distro: string;
  kernel: string;
  arch: string;
  max_mhz: number;
  cpu_percent: number;
  cores: number;
  load: number[];
  mem_total: number;
  mem_used: number;
  mem_cached: number;
  swap_total: number;
  swap_used: number;
  disk_total: number;
  disk_used: number;
  storage_tiers: StorageTier[];
  drives: DriveInfo[];
  docker_summary: DockerContainer[];
  nic_speed: string;
  temp_c: number | null;
  uptime_s: number;
  net_rx_bps: number;
  net_tx_bps: number;
  net_rx_total: number;
  net_tx_total: number;
}

export interface ServiceLink {
  port?: number;
  path?: string;
  url?: string;
  public?: string;
}

export interface ServiceItem {
  group: string;
  unit: string;
  name: string;
  desc: string;
  active: string;
  sub: string;
  pid: number;
  memory: number;
  cpu_percent: number;
  uptime_s: number;
  restarts: number;
  availability: number;
  port: number | null;
  port_open: boolean | null;
  link: ServiceLink | null;
}

export interface LanAlarmState {
  enabled: boolean;
  state: 'ok' | 'slow' | 'down';
  carrier: number;
  speed: number | null;
}

export interface PiHoleExtras {
  queries: number;
  blocked: number;
  percent: number;
  domains: number;
  clients: number;
  blocking: string;
  timer: number | null;
}

export interface HubSnapshot {
  generated_at: number;
  system: SystemInfo;
  hardware: {
    cores?: Array<Record<string, unknown>>;
    pmic?: Record<string, unknown>;
    throttled?: Record<string, unknown>;
    energy?: Record<string, unknown>;
  };
  extras?: {
    pihole?: PiHoleExtras;
    visitors?: Record<string, unknown>;
    app_users?: { total_users: number; active_24h: number };
    app_downloads?: {
      site_clicks: number;
      site_unique: number;
      site_today: number;
      site_today_unique: number;
      github_total: number;
      github_latest: number;
      latest_tag: string;
    };
  };
  lan_alarm?: LanAlarmState;
  services: ServiceItem[];
  deltas?: Array<{ unit: string; name: string; prev: string; cur: string }>;
}

export interface HubMeta {
  version: string;
  auth_required: boolean;
  allowlist: string[];
  stop_blocked: string[];
  alert_webhook_configured: boolean;
}

export interface ActivityResponse {
  generated_at: number;
  disk: Record<string, unknown>;
  running: Array<Record<string, unknown>>;
  processes: Array<Record<string, unknown>>;
}

export interface HistoryPoint {
  t: number;
  cpu?: number;
  mem?: number;
  temp?: number;
  watts?: number;
  rx?: number;
  tx?: number;
  [key: string]: unknown;
}

export interface Hyper120Response {
  range: string;
  bucket_sec: number;
  days: Array<Record<string, unknown>>;
  summary: Record<string, unknown>;
}

export type RouteMode = 'auto' | 'lan' | 'tailscale' | 'tunnel';
export type ViewId = 'overview' | 'webapps' | 'services' | 'telemetry' | 'hyper120';

export const APP_ICON_MAP: Record<string, string> = {
  'M700 Speedtest': '/app-icons/m700-speedtest.svg',
  'Filestash Office': '/app-icons/filestash.svg',
  'Homelab NAS': '/app-icons/homelab-nas.svg',
  'Syncthing': '/app-icons/syncthing.png',
  'Uptime Kuma': '/app-icons/uptime-kuma.svg',
  'Pi-hole': '/app-icons/pi-hole.png',
  'CasaOS': '/app-icons/casaos.png',
  'AList': '/app-icons/alist.svg',
  'MySpeed': '/app-icons/myspeed.png',
  'OptimAIze': '/app-icons/optimaize.svg',
  'Hyper120': '/app-icons/hyper120.svg',
  'Hyper120 Dashboard': '/app-icons/hyper120.svg',
  'Conclave': '/app-icons/conclave.svg',
  'My Finance': '/app-icons/my-finance.svg',
  'Career Radar': '/app-icons/career-radar.svg',
  'MVPINKS Server Panel': '/app-icons/mvpinks.png',
  'ATEN Production': '/app-icons/aten-prod.png',
  'ATEN Staging': '/app-icons/aten-staging.png',
};

export const LAN_HOST = '192.168.100.22';
export const TS_HOST = '100.110.125.51';

export function resolveAppUrl(link: ServiceLink | null, mode: RouteMode): string {
  if (!link) return '#';
  const h = window.location.hostname;
  const activeHost =
    mode === 'lan'
      ? LAN_HOST
      : mode === 'tailscale'
      ? TS_HOST
      : mode === 'tunnel'
      ? ''
      : h === TS_HOST
      ? TS_HOST
      : LAN_HOST;

  if (mode === 'tunnel' && link.public) return link.public;
  if (link.path) return mode === 'tunnel' && link.public ? link.public : `http://${activeHost || h}${link.path}`;
  if (link.port) return `http://${activeHost || h}:${link.port}/`;
  if (link.url) return link.url;
  if (link.public) return link.public;
  return '#';
}

export function fmtBytes(b: number | null | undefined): string {
  if (!b || b <= 0) return '0 B';
  const units = ['B', 'KB', 'MB', 'GB', 'TB'];
  let v = b;
  let i = 0;
  while (v >= 1024 && i < units.length - 1) {
    v /= 1024;
    i++;
  }
  return `${v >= 10 || i === 0 ? v.toFixed(0) : v.toFixed(1)} ${units[i]}`;
}

export function fmtBps(bps: number | null | undefined): string {
  if (!bps || bps < 0) return '0 B/s';
  return `${fmtBytes(bps)}/s`;
}

export function fmtUptime(s: number | null | undefined): string {
  if (!s || s <= 0) return '—';
  const d = Math.floor(s / 86400);
  const h = Math.floor((s % 86400) / 3600);
  const m = Math.floor((s % 3600) / 60);
  if (d > 0) return `${d}d ${h}h`;
  if (h > 0) return `${h}h ${m}m`;
  return `${m}m`;
}
