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
  availability: number | null;
  /** Stopped on purpose, e.g. TV services while the TV is off. */
  standby?: boolean;
  port: number | null;
  port_open: boolean | null;
  link: ServiceLink | null;
}

export interface LanAlarmState {
  enabled: boolean;
  state: 'ok' | 'slow' | 'down';
  carrier: number;
  speed: number | null;
  internet?: boolean | null;
  quiet?: boolean;
  quiet_start?: string | null;
  quiet_end?: string | null;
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

export interface EnergyStats {
  kwh?: number | null;
  since?: number | null;
  min_w?: number | null;
  avg_w?: number | null;
  peak_w?: number | null;
  peak_ts?: number | null;
  avg_24h_w?: number | null;
  peak_24h_w?: number | null;
  daily_kwh?: number | null;
  daily_cost?: number | null;
  monthly_kwh?: number | null;
  monthly_cost?: number | null;
  yearly_kwh?: number | null;
  yearly_cost?: number | null;
  wall_monthly_kwh?: number | null;
  wall_monthly_cost?: number | null;
  currency?: string | null;
  cost_per_kwh?: number | null;
}

export interface HubSnapshot {
  generated_at: number;
  system: SystemInfo;
  hardware: {
    cores?: Array<Record<string, unknown>>;
    pmic?: Record<string, unknown>;
    throttled?: Record<string, unknown>;
    energy?: EnergyStats | null;
  } | null;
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

export interface DiskActivity {
  dev: string;
  label?: string | null;
  model?: string | null;
  mounts?: string[] | null;
  read_bps?: number | null;
  write_bps?: number | null;
  read_iops?: number | null;
  write_iops?: number | null;
  busy_pct?: number | null;
}

/** One sample: "t" plus a [read_bps, write_bps] pair per disk device. */
export interface DiskSample {
  t: number;
  [dev: string]: number | number[];
}

export interface SystemdUnit {
  unit: string;
  desc?: string | null;
  pid?: number | null;
  memory?: number | null;
  uptime_s?: number | null;
  tracked?: boolean;
}

export interface RunningContainer {
  name: string;
  state?: string | null;
  status?: string | null;
  image?: string | null;
  ports?: number[] | null;
}

export interface ProcessInfo {
  pid: number;
  name?: string | null;
  cmd?: string | null;
  user?: string | null;
  state?: string | null;
  cpu?: number | null;
  rss?: number | null;
  mem_pct?: number | null;
  threads?: number | null;
  age_s?: number | null;
}

export interface ActivityResponse {
  generated_at: number;
  disk?: {
    disks?: DiskActivity[];
    history?: DiskSample[];
    sample_sec?: number;
  } | null;
  running?: {
    systemd?: SystemdUnit[];
    failed?: string[];
    containers?: RunningContainer[];
  } | null;
  processes?: {
    list?: ProcessInfo[];
    total?: number | null;
    threads?: number | null;
    running?: number | null;
    cores?: number | null;
    interval_s?: number | null;
  } | null;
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

export interface Hyper120Version {
  v?: string | null;
  total?: number | null;
  active_24h?: number | null;
}

export interface Hyper120Response {
  range: string;
  bucket_sec: number;
  days?: Array<{ t?: number; date?: string | null; new_users?: number | null }>;
  summary?: {
    versions?: Hyper120Version[] | null;
    [key: string]: number | string | null | Hyper120Version[] | undefined;
  } | null;
}

export interface SpeedtestResult {
  id?: string;
  timestamp?: string | null;
  device?: string | null;
  connectionType?: string | null;
  downloadMbps?: number | null;
  uploadMbps?: number | null;
  pingMs?: number | null;
  jitterMs?: number | null;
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

export function fmtNum(n: number | null | undefined, digits = 1): string {
  return n == null || !Number.isFinite(n) ? '—' : n.toFixed(digits);
}

export function fmtPct(n: number | null | undefined): string {
  return n == null || !Number.isFinite(n) ? '—' : `${n.toFixed(1)}%`;
}

export function fmtBytes(b: number | null | undefined): string {
  if (b == null || !Number.isFinite(b)) return '—';
  if (b <= 0) return '0 B';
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
  if (bps == null || !Number.isFinite(bps)) return '—';
  if (bps <= 0) return '0 B/s';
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
