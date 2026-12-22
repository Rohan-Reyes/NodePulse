import {
  Activity,
  AlertTriangle,
  Bell,
  BellOff,
  Cpu,
  Gauge,
  HardDrive,
  MemoryStick,
  Network,
  Power,
  ShieldCheck,
  ShieldOff,
  Star,
  Thermometer,
} from 'lucide-react';
import { fmtBps, fmtBytes, fmtNum, fmtPct, fmtUptime, type HubSnapshot, type ServiceItem } from '../types';
import { serviceKey } from '../hooks/usePins';
import { PinButton, statusDot } from '../components/ui';
import { Sparkline } from '../components/Sparkline';

interface OverviewViewProps {
  snapshot: HubSnapshot;
  cpuSeries: number[];
  memSeries: number[];
  tempSeries: number[];
  rxSeries: number[];
  busyAlarm: boolean;
  busyPihole: boolean;
  onToggleAlarm: () => void;
  onTestAlarm: () => void;
  onTogglePihole: () => void;
  onOpenReboot: () => void;
  pins: string[];
  onTogglePin: (s: ServiceItem) => void;
  onSelectService: (s: ServiceItem) => void;
}

export function OverviewView({
  snapshot,
  cpuSeries,
  memSeries,
  tempSeries,
  rxSeries,
  busyAlarm,
  busyPihole,
  onToggleAlarm,
  onTestAlarm,
  onTogglePihole,
  onOpenReboot,
  pins,
  onTogglePin,
  onSelectService,
}: OverviewViewProps) {
  const pinned = snapshot.services.filter((s) => pins.includes(serviceKey(s)));
  const sys = snapshot.system;
  const la = snapshot.lan_alarm;
  const ph = snapshot.extras?.pihole;
  const memPct = sys.mem_total ? (sys.mem_used / sys.mem_total) * 100 : 0;
  const diskPct = sys.disk_total ? (sys.disk_used / sys.disk_total) * 100 : 0;
  const failingSvcs = snapshot.services.filter((s) => s.active !== 'active' && !s.standby);
  const standbyCount = snapshot.services.filter((s) => s.standby).length;
  const expectedCount = snapshot.services.length - standbyCount;
  const alerts: string[] = [];
  if (la?.state === 'down') alerts.push('LAN (eno1) is DISCONNECTED!');
  else if (la?.state === 'slow') alerts.push(`LAN (eno1) linked at ${la.speed ?? '?'} Mb/s (expected 1000 Mb/s)`);
  if (la?.internet === false && la.state !== 'down') alerts.push('Internet is unreachable from the server');
  if ((sys.temp_c ?? 0) >= 80) alerts.push(`CPU temperature elevated: ${sys.temp_c?.toFixed(1)}°C`);
  if (failingSvcs.length > 0) alerts.push(`${failingSvcs.length} service(s) inactive: ${failingSvcs.map((s) => s.name).join(', ')}`);

  const phEnabled = ph?.blocking === 'enabled';

  return (
    <div className="space-y-4">
      {/* Alerts strip */}
      {alerts.length > 0 && (
        <div className="flex flex-col gap-1.5 rounded-2xl border border-red-500/30 bg-red-500/10 p-3.5 text-sm text-red-700 dark:text-red-300">
          {alerts.map((a, i) => (
            <div key={i} className="flex items-center gap-2 font-medium">
              <AlertTriangle className="h-4 w-4 shrink-0" />
              <span>{a}</span>
            </div>
          ))}
        </div>
      )}

      {/* Hero Bento Card */}
      <div className="rounded-2xl border border-zinc-200 bg-white p-5 shadow-xs dark:border-zinc-800 dark:bg-zinc-900/70">
        <div className="flex flex-col gap-4 lg:flex-row lg:items-center lg:justify-between">
          <div>
            <div className="text-xs font-medium text-zinc-500">
              {sys.model} · {sys.distro} · Kernel {sys.kernel}
            </div>
            <div className="mt-1 flex items-center gap-2.5">
              <span
                className={`h-3 w-3 rounded-full ${
                  alerts.length === 0 ? 'bg-emerald-500 shadow-[0_0_0_4px_rgba(16,185,129,0.2)]' : 'bg-amber-500'
                }`}
              />
              <h1 className="text-2xl font-bold tracking-tight text-zinc-900 dark:text-zinc-100">
                {alerts.length === 0 ? 'All Systems Healthy' : 'Attention Needed'}
              </h1>
            </div>
            <div className="mt-2.5 flex flex-wrap gap-2 text-xs text-zinc-500">
              <span className="rounded-full border border-zinc-200 bg-zinc-50 px-2.5 py-0.5 dark:border-zinc-700 dark:bg-zinc-800/70">
                Uptime <b className="text-zinc-900 dark:text-zinc-100">{fmtUptime(sys.uptime_s)}</b>
              </span>
              <span className="rounded-full border border-zinc-200 bg-zinc-50 px-2.5 py-0.5 dark:border-zinc-700 dark:bg-zinc-800/70">
                NIC <b className="text-zinc-900 dark:text-zinc-100">{sys.nic_speed || '—'}</b>
              </span>
              <span className="rounded-full border border-zinc-200 bg-zinc-50 px-2.5 py-0.5 dark:border-zinc-700 dark:bg-zinc-800/70">
                Load{' '}
                <b className="tabular-nums text-zinc-900 dark:text-zinc-100">
                  {(sys.load || []).map((x) => fmtNum(x, 2)).join(' / ') || '—'}
                </b>
              </span>
              <span className="rounded-full border border-zinc-200 bg-zinc-50 px-2.5 py-0.5 dark:border-zinc-700 dark:bg-zinc-800/70">
                Services{' '}
                <b className="text-emerald-600 dark:text-emerald-400">
                  {expectedCount - failingSvcs.length}/{expectedCount}
                </b>
                {standbyCount > 0 && ` · ${standbyCount} on standby (TV off)`}
              </span>
            </div>
          </div>

          <div className="flex flex-wrap items-center gap-2">
            <button
              onClick={onToggleAlarm}
              disabled={busyAlarm}
              className={`inline-flex items-center gap-1.5 rounded-xl border px-3 py-2 text-xs font-semibold transition disabled:opacity-50 ${
                la?.enabled !== false
                  ? 'border-emerald-500/40 bg-emerald-500/15 text-emerald-700 dark:text-emerald-300'
                  : 'border-zinc-300 bg-zinc-100 text-zinc-700 dark:border-zinc-700 dark:bg-zinc-800 dark:text-zinc-300'
              }`}
            >
              {la?.enabled !== false ? <Bell className="h-3.5 w-3.5" /> : <BellOff className="h-3.5 w-3.5" />}
              Alarm: {la?.enabled === false ? 'OFF' : la?.quiet ? `ON (silent until ${la.quiet_end})` : 'ON'}
            </button>
            <button
              onClick={onTestAlarm}
              className="inline-flex items-center gap-1.5 rounded-xl border border-zinc-300 bg-zinc-50 px-3 py-2 text-xs font-semibold text-zinc-800 hover:bg-zinc-100 dark:border-zinc-700 dark:bg-zinc-800 dark:text-zinc-200 dark:hover:bg-zinc-700"
            >
              <Bell className="h-3.5 w-3.5 text-amber-500" />
              Test Alarm
            </button>
            <a
              href="/speedtest/"
              className="inline-flex items-center gap-1.5 rounded-xl border border-zinc-300 bg-zinc-50 px-3 py-2 text-xs font-semibold text-zinc-800 hover:bg-zinc-100 dark:border-zinc-700 dark:bg-zinc-800 dark:text-zinc-200 dark:hover:bg-zinc-700"
            >
              <Gauge className="h-3.5 w-3.5 text-sky-500" />
              Speedtest
            </a>
            <button
              onClick={onOpenReboot}
              className="inline-flex items-center gap-1.5 rounded-xl border border-red-500/30 bg-red-500/10 px-3 py-2 text-xs font-semibold text-red-600 hover:bg-red-500/20 dark:text-red-400"
            >
              <Power className="h-3.5 w-3.5" />
              Power
            </button>
          </div>
        </div>
      </div>

      {/* Pinned services */}
      <div className="rounded-2xl border border-zinc-200 bg-white p-4 shadow-xs dark:border-zinc-800 dark:bg-zinc-900/70">
        <div className="mb-3 flex items-center gap-2 text-xs font-semibold uppercase tracking-wide text-zinc-500">
          <Star className="h-3.5 w-3.5 text-amber-500" /> Pinned Services ({pinned.length})
        </div>
        {pinned.length === 0 ? (
          <p className="text-xs text-zinc-500">Star a service in the Services view to keep it here.</p>
        ) : (
          <div className="grid grid-cols-1 gap-2 sm:grid-cols-2 lg:grid-cols-4">
            {pinned.map((s) => (
              <div
                key={serviceKey(s)}
                className="flex items-center gap-1 rounded-xl border border-zinc-200/80 bg-zinc-50 pr-1 text-xs dark:border-zinc-800 dark:bg-zinc-950/60"
              >
                <button onClick={() => onSelectService(s)} className="flex min-w-0 flex-1 items-center gap-2 px-3 py-2 text-left">
                  <span className={`h-2 w-2 shrink-0 rounded-full ${statusDot(s)}`} />
                  <span className="min-w-0">
                    <span className="block truncate font-semibold text-zinc-900 dark:text-zinc-100">{s.name}</span>
                    <span className="block truncate text-[10px] text-zinc-500">
                      {s.standby ? 'Standby (TV off)' : s.active === 'active' ? `CPU ${fmtPct(s.cpu_percent)} · ${fmtBytes(s.memory)}` : s.active}
                    </span>
                  </span>
                </button>
                <PinButton pinned onClick={() => onTogglePin(s)} />
              </div>
            ))}
          </div>
        )}
      </div>

      {/* 6 KPI Sparkline Cards */}
      <div className="grid grid-cols-1 gap-3 sm:grid-cols-2 xl:grid-cols-3">
        <KpiCard
          label="CPU Usage"
          icon={<Cpu className="h-4 w-4 text-emerald-500" />}
          value={fmtPct(sys.cpu_percent)}
          sub={`${sys.cores ?? '—'} cores · max ${sys.max_mhz ?? '—'} MHz`}
          series={cpuSeries}
          color="#10b981"
        />
        <KpiCard
          label="Memory"
          icon={<MemoryStick className="h-4 w-4 text-sky-500" />}
          value={sys.mem_total && sys.mem_used != null ? `${memPct.toFixed(0)}%` : '—'}
          sub={`${fmtBytes(sys.mem_used)} / ${fmtBytes(sys.mem_total)}`}
          series={memSeries}
          color="#0ea5e9"
        />
        <KpiCard
          label="CPU Temp"
          icon={<Thermometer className="h-4 w-4 text-amber-500" />}
          value={sys.temp_c != null ? `${sys.temp_c.toFixed(1)}°C` : '—'}
          sub={(sys.drives ?? []).map((d) => `${d.kind} ${d.temp_c != null ? `${d.temp_c}°C` : '—'}`).join(' · ') || '—'}
          series={tempSeries}
          color="#f59e0b"
        />
        <KpiCard
          label="Network (eno1)"
          icon={<Network className="h-4 w-4 text-violet-500" />}
          value={fmtBps(sys.net_rx_bps)}
          sub={`TX ${fmtBps(sys.net_tx_bps)} · ${sys.nic_speed || '—'}`}
          series={rxSeries}
          color="#8b5cf6"
        />
        <div className="rounded-2xl border border-zinc-200 bg-white p-4 shadow-xs dark:border-zinc-800 dark:bg-zinc-900/70">
          <div className="flex items-center justify-between text-xs font-medium text-zinc-500">
            <span className="flex items-center gap-1.5">
              <HardDrive className="h-4 w-4 text-cyan-500" /> Merged Storage
            </span>
            <span className="tabular-nums">{diskPct.toFixed(0)}%</span>
          </div>
          <div className="mt-2 text-2xl font-bold tabular-nums text-zinc-900 dark:text-zinc-100">
            {fmtBytes(sys.disk_used)}
          </div>
          <div className="mt-0.5 text-xs text-zinc-500">of {fmtBytes(sys.disk_total)} (SSD + 2TB HDD)</div>
          <div className="mt-3 h-2 overflow-hidden rounded-full bg-zinc-200 dark:bg-zinc-800">
            <div className="h-full rounded-full bg-cyan-500 transition-all" style={{ width: `${Math.min(100, diskPct)}%` }} />
          </div>
        </div>
        <div className="rounded-2xl border border-zinc-200 bg-white p-4 shadow-xs dark:border-zinc-800 dark:bg-zinc-900/70">
          <div className="flex items-center justify-between text-xs font-medium text-zinc-500">
            <span className="flex items-center gap-1.5">
              {phEnabled ? (
                <ShieldCheck className="h-4 w-4 text-emerald-500" />
              ) : (
                <ShieldOff className="h-4 w-4 text-amber-500" />
              )}
              Pi-hole DNS
            </span>
            <button
              onClick={onTogglePihole}
              disabled={busyPihole}
              className="rounded-full border border-zinc-300 px-2.5 py-0.5 text-[11px] font-semibold text-zinc-700 hover:bg-zinc-100 disabled:opacity-50 dark:border-zinc-700 dark:text-zinc-300 dark:hover:bg-zinc-800"
            >
              {busyPihole ? '…' : phEnabled ? 'Pause 5m' : 'Resume'}
            </button>
          </div>
          <div className="mt-2 text-2xl font-bold tabular-nums text-zinc-900 dark:text-zinc-100">
            {fmtPct(ph?.percent)}
          </div>
          <div className="mt-0.5 text-xs text-zinc-500">
            {ph ? `${ph.blocked?.toLocaleString() ?? '—'} blocked of ${ph.queries?.toLocaleString() ?? '—'} queries` : 'Waiting for stats'}
          </div>
        </div>
      </div>

      {/* Docker containers summary */}
      {sys.docker_summary?.length > 0 && (
        <div className="rounded-2xl border border-zinc-200 bg-white p-4 shadow-xs dark:border-zinc-800 dark:bg-zinc-900/70">
          <div className="mb-3 flex items-center gap-2 text-xs font-semibold uppercase tracking-wide text-zinc-500">
            <Activity className="h-3.5 w-3.5 text-emerald-500" /> Docker Containers ({sys.docker_summary.length})
          </div>
          <div className="grid grid-cols-2 gap-2 sm:grid-cols-3 lg:grid-cols-5">
            {sys.docker_summary.map((c) => (
              <div
                key={c.name}
                className="flex items-center gap-2 rounded-xl border border-zinc-200/80 bg-zinc-50 px-3 py-2 text-xs dark:border-zinc-800 dark:bg-zinc-950/60"
              >
                <span className={`h-2 w-2 shrink-0 rounded-full ${c.healthy ? 'bg-emerald-500' : 'bg-amber-500'}`} />
                <div className="min-w-0">
                  <div className="truncate font-semibold text-zinc-900 dark:text-zinc-100">{c.name}</div>
                  <div className="truncate text-[10px] text-zinc-500">{c.status}</div>
                </div>
              </div>
            ))}
          </div>
        </div>
      )}
    </div>
  );
}

function KpiCard({
  label,
  icon,
  value,
  sub,
  series,
  color,
}: {
  label: string;
  icon: React.ReactNode;
  value: string;
  sub: string;
  series: number[];
  color: string;
}) {
  return (
    <div className="rounded-2xl border border-zinc-200 bg-white p-4 shadow-xs dark:border-zinc-800 dark:bg-zinc-900/70">
      <div className="flex items-center justify-between text-xs font-medium text-zinc-500">
        <span className="flex items-center gap-1.5">
          {icon} {label}
        </span>
      </div>
      <div className="mt-2 text-2xl font-bold tabular-nums text-zinc-900 dark:text-zinc-100">{value}</div>
      <div className="mt-0.5 text-xs text-zinc-500">{sub}</div>
      <Sparkline data={series} color={color} className="mt-2" />
    </div>
  );
}
