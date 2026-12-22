import { useEffect, useState } from 'react';
import { Box, HardDrive, Network, Server, Zap } from 'lucide-react';
import { fetchHistory } from '../api/hubClient';
import { fmtBps, fmtBytes, fmtNum, type HistoryPoint, type HubSnapshot } from '../types';
import { useActivity } from '../hooks/useActivity';
import { Sparkline } from '../components/Sparkline';
import { TrendCard } from '../components/TrendCard';
import { CARD, Segmented } from '../components/ui';

interface TelemetryViewProps {
  snapshot: HubSnapshot;
}

type Range = '1h' | '6h' | '24h';

const RANGES: ReadonlyArray<{ id: Range; label: string; ms: number }> = [
  { id: '1h', label: '1h', ms: 3_600_000 },
  { id: '6h', label: '6h', ms: 21_600_000 },
  { id: '24h', label: '24h', ms: 86_400_000 },
];

const TRENDS = [
  { label: 'CPU', key: 'cpu', unit: '%', color: '#10b981' },
  { label: 'Memory', key: 'mem', unit: '%', color: '#0ea5e9' },
  { label: 'Temperature', key: 'temp', unit: '°C', color: '#f59e0b' },
  { label: 'Power', key: 'watts', unit: ' W', color: '#a855f7' },
] as const;

const HEADING = 'mb-3 flex items-center gap-1.5 text-sm font-semibold text-zinc-900 dark:text-zinc-100';
const TILE = 'rounded-xl border border-zinc-200/80 bg-zinc-50 p-3 text-xs dark:border-zinc-800 dark:bg-zinc-950/60';

export function TelemetryView({ snapshot }: TelemetryViewProps) {
  const [history, setHistory] = useState<HistoryPoint[]>([]);
  const [historyErr, setHistoryErr] = useState(false);
  const [range, setRange] = useState<Range>('24h');
  const { activity, error: activityErr } = useActivity();

  useEffect(() => {
    let alive = true;
    const load = () =>
      fetchHistory()
        .then((d) => {
          if (!alive) return;
          setHistory(d.points || []);
          setHistoryErr(false);
        })
        .catch(() => alive && setHistoryErr(true));
    load();
    const id = window.setInterval(load, 60_000);
    return () => {
      alive = false;
      clearInterval(id);
    };
  }, []);

  const sys = snapshot.system;
  const energy = snapshot.hardware?.energy;
  const lastT = history.length ? history[history.length - 1].t : 0;
  const since = lastT - (RANGES.find((r) => r.id === range)?.ms ?? 0);
  const windowed = history.filter((p) => p.t > since);
  const points = (key: string) =>
    windowed.flatMap((p) => {
      const v = p[key];
      return typeof v === 'number' ? [{ t: p.t, v }] : [];
    });

  const disks = activity?.disk?.disks ?? [];
  const diskHistory = activity?.disk?.history ?? [];
  const containers = activity?.running?.containers;
  const containerRows =
    containers ??
    (sys.docker_summary ?? []).map((c) => ({ ...c, state: c.healthy ? 'running' : 'unhealthy', image: null, ports: null }));

  const money = (n: number | null | undefined) => (n == null ? '—' : `${energy?.currency ?? ''}${n.toFixed(2)}`);
  const unitVal = (n: number | null | undefined, unit: string, digits = 1) =>
    n == null ? '—' : `${fmtNum(n, digits)} ${unit}`;

  const energyTiles: Array<[string, string, string]> = energy
    ? [
        ['Recorded', unitVal(energy.kwh, 'kWh', 2), energy.since ? `since ${new Date(energy.since).toLocaleDateString()}` : ''],
        ['Average', unitVal(energy.avg_w, 'W'), `24h ${unitVal(energy.avg_24h_w, 'W')}`],
        [
          'Peak',
          unitVal(energy.peak_w, 'W'),
          `24h ${unitVal(energy.peak_24h_w, 'W')}${energy.peak_ts ? ` · ${new Date(energy.peak_ts).toLocaleString()}` : ''}`,
        ],
        ['Minimum', unitVal(energy.min_w, 'W'), ''],
        ['Daily', unitVal(energy.daily_kwh, 'kWh', 3), money(energy.daily_cost)],
        ['Monthly', unitVal(energy.monthly_kwh, 'kWh', 2), money(energy.monthly_cost)],
        ['Yearly', unitVal(energy.yearly_kwh, 'kWh'), money(energy.yearly_cost)],
        ['At the wall (est.)', unitVal(energy.wall_monthly_kwh, 'kWh/mo'), `${money(energy.wall_monthly_cost)} per month`],
      ]
    : [];

  const hostRows: Array<[string, string]> = [
    ['Host', sys.hostname || '—'],
    ['CPU', sys.cpu_model || '—'],
    ['Cores', sys.cores != null ? `${sys.cores} · max ${sys.max_mhz ?? '—'} MHz` : '—'],
    ['OS', sys.distro || '—'],
    ['Kernel', sys.kernel || '—'],
    ['Architecture', sys.arch || '—'],
    ['Memory', `${fmtBytes(sys.mem_used)} / ${fmtBytes(sys.mem_total)}`],
    ['Cached', fmtBytes(sys.mem_cached)],
    ['Swap', `${fmtBytes(sys.swap_used)} / ${fmtBytes(sys.swap_total)}`],
  ];

  return (
    <div className="space-y-4">
      <div className="flex flex-col gap-3 sm:flex-row sm:items-center sm:justify-between">
        <div>
          <h1 className="text-xl font-bold text-zinc-900 dark:text-zinc-100">Telemetry &amp; Hardware</h1>
          <p className="text-xs text-zinc-500">
            {historyErr && history.length === 0
              ? 'Trend history is unavailable.'
              : `Trends from 1-minute averages (${windowed.length} samples in range).`}
          </p>
        </div>
        <Segmented options={RANGES} value={range} onChange={setRange} />
      </div>

      <div className="grid grid-cols-1 gap-3 md:grid-cols-2 xl:grid-cols-4">
        {TRENDS.map((c) => (
          <TrendCard key={c.key} label={c.label} unit={c.unit} color={c.color} points={points(c.key)} />
        ))}
      </div>

      {/* Disk activity */}
      <div className={CARD}>
        <h2 className={HEADING}>
          <HardDrive className="h-4 w-4 text-cyan-500" /> Disk Activity
        </h2>
        {disks.length === 0 ? (
          <div className="py-4 text-center text-xs text-zinc-500">
            {activityErr ?? (activity ? 'No disk activity reported.' : 'Loading disk activity…')}
          </div>
        ) : (
          <div className="grid grid-cols-1 gap-3 lg:grid-cols-2">
            {disks.map((d) => {
              const series = (i: 0 | 1) => diskHistory.map((h) => (h[d.dev] as number[] | undefined)?.[i] ?? 0);
              return (
                <div key={d.dev} className={TILE}>
                  <div className="flex items-center justify-between gap-2">
                    <span className="font-semibold text-zinc-900 dark:text-zinc-100">{d.label || d.dev}</span>
                    <span className="tabular-nums text-zinc-500">
                      {d.busy_pct != null ? `${d.busy_pct.toFixed(1)}% busy` : '—'}
                    </span>
                  </div>
                  <div className="truncate text-zinc-500">
                    <code className="font-mono">{d.dev}</code> · {d.model || '—'} · {d.mounts?.join(', ') || '—'}
                  </div>
                  <div className="mt-2 grid grid-cols-2 gap-3">
                    {(
                      [
                        ['Read', d.read_bps, d.read_iops, series(0), '#0ea5e9'],
                        ['Write', d.write_bps, d.write_iops, series(1), '#f59e0b'],
                      ] as const
                    ).map(([name, bps, iops, data, color]) => (
                      <div key={name}>
                        <div className="text-[10px] uppercase tracking-wide text-zinc-500">{name}</div>
                        <div className="text-sm font-bold tabular-nums text-zinc-900 dark:text-zinc-100">{fmtBps(bps)}</div>
                        <div className="tabular-nums text-zinc-500">{iops != null ? `${iops.toFixed(1)} IOPS` : '—'}</div>
                        <Sparkline data={data} color={color} className="mt-1" />
                      </div>
                    ))}
                  </div>
                </div>
              );
            })}
          </div>
        )}
      </div>

      {/* Energy */}
      <div className={CARD}>
        <h2 className={HEADING}>
          <Zap className="h-4 w-4 text-violet-500" /> Energy
        </h2>
        {energy ? (
          <div className="grid grid-cols-2 gap-2 md:grid-cols-4">
            {energyTiles.map(([name, value, sub]) => (
              <div key={name} className={TILE}>
                <div className="text-[10px] uppercase tracking-wide text-zinc-500">{name}</div>
                <div className="text-lg font-bold tabular-nums text-zinc-900 dark:text-zinc-100">{value}</div>
                <div className="tabular-nums text-zinc-500">{sub}</div>
              </div>
            ))}
          </div>
        ) : (
          <div className="py-4 text-center text-xs text-zinc-500">No energy data reported.</div>
        )}
      </div>

      {/* Network totals and host details */}
      <div className="grid grid-cols-1 gap-3 lg:grid-cols-2">
        <div className={CARD}>
          <h2 className={HEADING}>
            <Network className="h-4 w-4 text-violet-500" /> Network
          </h2>
          <div className="grid grid-cols-2 gap-2">
            {[
              ['Received total', fmtBytes(sys.net_rx_total), `now ${fmtBps(sys.net_rx_bps)}`],
              ['Sent total', fmtBytes(sys.net_tx_total), `now ${fmtBps(sys.net_tx_bps)}`],
            ].map(([name, value, sub]) => (
              <div key={name} className={TILE}>
                <div className="text-[10px] uppercase tracking-wide text-zinc-500">{name}</div>
                <div className="text-lg font-bold tabular-nums text-zinc-900 dark:text-zinc-100">{value}</div>
                <div className="tabular-nums text-zinc-500">{sub}</div>
              </div>
            ))}
          </div>
          <p className="mt-2 text-xs text-zinc-500">Link: {sys.nic_speed || '—'} · totals count from the last boot.</p>
        </div>

        <div className={CARD}>
          <h2 className={HEADING}>
            <Server className="h-4 w-4 text-emerald-500" /> Host Details
          </h2>
          <dl className="divide-y divide-zinc-200/70 text-xs dark:divide-zinc-800/70">
            {hostRows.map(([name, value]) => (
              <div key={name} className="flex justify-between gap-3 py-1.5">
                <dt className="text-zinc-500">{name}</dt>
                <dd className="text-right font-medium tabular-nums text-zinc-900 dark:text-zinc-100">{value}</dd>
              </div>
            ))}
          </dl>
        </div>
      </div>

      {/* Storage Tiers */}
      <div className="grid grid-cols-1 gap-3 lg:grid-cols-2">
        <div className={CARD}>
          <h2 className={HEADING}>Storage Tiers</h2>
          <div className="space-y-3">
            {(sys.storage_tiers || []).map((t) => {
              const pct = t.total ? (t.used / t.total) * 100 : 0;
              return (
                <div key={t.path} className="space-y-1 text-xs">
                  <div className="flex flex-wrap justify-between gap-x-2">
                    <span className="font-medium text-zinc-900 dark:text-zinc-100">
                      {t.label} <code className="text-zinc-500">{t.path}</code>
                    </span>
                    <span className="tabular-nums text-zinc-500">
                      {fmtBytes(t.used)} / {fmtBytes(t.total)} ({pct.toFixed(0)}%)
                    </span>
                  </div>
                  <div className="h-2 overflow-hidden rounded-full bg-zinc-200 dark:bg-zinc-800">
                    <div className="h-full rounded-full bg-emerald-500" style={{ width: `${Math.min(100, pct)}%` }} />
                  </div>
                </div>
              );
            })}
          </div>
        </div>

        <div className={CARD}>
          <h2 className={HEADING}>
            <HardDrive className="h-4 w-4 text-sky-500" /> SMART Drives
          </h2>
          <div className="space-y-3">
            {(sys.drives || []).map((d) => (
              <div key={d.dev} className={TILE}>
                <div className="flex items-center justify-between gap-2">
                  <span className="font-semibold text-zinc-900 dark:text-zinc-100">
                    {d.model} ({d.kind})
                  </span>
                  <span
                    className={`rounded-full px-2 py-0.5 text-[10px] font-bold ${
                      d.passed == null
                        ? 'bg-zinc-500/15 text-zinc-500'
                        : d.passed
                          ? 'bg-emerald-500/15 text-emerald-500'
                          : 'bg-red-500/15 text-red-500'
                    }`}
                  >
                    {d.passed == null ? '—' : d.passed ? 'PASSED' : 'FAIL'}
                  </span>
                </div>
                <div className="mt-1.5 grid grid-cols-3 gap-2 text-zinc-500">
                  <span>Temp: {d.temp_c != null ? `${d.temp_c}°C` : '—'}</span>
                  <span>Power-on: {d.power_on_hours != null ? `${d.power_on_hours}h` : '—'}</span>
                  <span>TBW: {d.tbw_gb != null ? `${(d.tbw_gb / 1024).toFixed(1)} TB` : '—'}</span>
                  <span>Wear left: {d.wear_remaining_pct != null ? `${d.wear_remaining_pct}%` : '—'}</span>
                  <span>Reallocated: {d.reallocated ?? '—'}</span>
                  <span>Pending: {d.pending ?? '—'}</span>
                </div>
              </div>
            ))}
          </div>
        </div>
      </div>

      {/* Docker containers */}
      <div className={CARD}>
        <h2 className={HEADING}>
          <Box className="h-4 w-4 text-emerald-500" /> Docker Containers ({containerRows.length})
        </h2>
        {containerRows.length === 0 ? (
          <div className="py-4 text-center text-xs text-zinc-500">No containers reported.</div>
        ) : (
          <div className="grid grid-cols-1 gap-2 sm:grid-cols-2 xl:grid-cols-3">
            {containerRows.map((c) => (
              <div key={c.name} className={TILE}>
                <div className="flex items-center gap-2">
                  <span className={`h-2 w-2 shrink-0 rounded-full ${c.state === 'running' ? 'bg-emerald-500' : 'bg-amber-500'}`} />
                  <span className="truncate font-semibold text-zinc-900 dark:text-zinc-100">{c.name}</span>
                </div>
                <div className="mt-1 truncate text-zinc-500">{c.status || '—'}</div>
                <div className="truncate font-mono text-[10px] text-zinc-400">
                  {c.image || '—'}
                  {c.ports?.length ? ` · :${c.ports.join(', :')}` : ''}
                </div>
              </div>
            ))}
          </div>
        )}
      </div>
    </div>
  );
}
