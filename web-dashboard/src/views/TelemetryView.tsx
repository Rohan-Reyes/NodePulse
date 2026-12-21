import { useEffect, useState } from 'react';
import { HardDrive, LineChart } from 'lucide-react';
import { fetchActivity, fetchHistory } from '../api/hubClient';
import { fmtBytes, type ActivityResponse, type HistoryPoint, type HubSnapshot } from '../types';
import { Sparkline } from '../components/Sparkline';

interface TelemetryViewProps {
  snapshot: HubSnapshot;
}

export function TelemetryView({ snapshot }: TelemetryViewProps) {
  const [history, setHistory] = useState<HistoryPoint[]>([]);
  const [activity, setActivity] = useState<ActivityResponse | null>(null);

  useEffect(() => {
    fetchHistory().then((d) => setHistory(d.points || [])).catch(() => {});
    fetchActivity().then((d) => setActivity(d)).catch(() => {});
    const id = window.setInterval(() => {
      fetchActivity().then((d) => setActivity(d)).catch(() => {});
    }, 5000);
    return () => clearInterval(id);
  }, []);

  const sys = snapshot.system;
  const pick = (k: string) => history.slice(-120).map((p) => (typeof p[k] === 'number' ? (p[k] as number) : 0));

  return (
    <div className="space-y-4">
      <div>
        <h1 className="text-xl font-bold text-zinc-900 dark:text-zinc-100">Telemetry &amp; Hardware</h1>
        <p className="text-xs text-zinc-500">24h trends (1-minute averages), storage tiers, SMART drives, and host specs.</p>
      </div>

      {/* Trend charts */}
      <div className="grid grid-cols-1 gap-3 md:grid-cols-2 xl:grid-cols-4">
        {[
          { label: 'CPU %', key: 'cpu', color: '#10b981' },
          { label: 'Memory %', key: 'mem', color: '#0ea5e9' },
          { label: 'Temp °C', key: 'temp', color: '#f59e0b' },
          { label: 'Power W', key: 'watts', color: '#a855f7' },
        ].map((c) => {
          const vals = pick(c.key);
          const last = vals.length ? vals[vals.length - 1] : null;
          return (
            <div
              key={c.key}
              className="rounded-2xl border border-zinc-200 bg-white p-4 shadow-xs dark:border-zinc-800 dark:bg-zinc-900/70"
            >
              <div className="flex items-center justify-between text-xs font-medium text-zinc-500">
                <span className="flex items-center gap-1.5">
                  <LineChart className="h-3.5 w-3.5" style={{ color: c.color }} /> {c.label}
                </span>
                <span className="font-semibold tabular-nums text-zinc-900 dark:text-zinc-100">
                  {last !== null ? last.toFixed(1) : '—'}
                </span>
              </div>
              <Sparkline data={vals} color={c.color} height={64} className="mt-3" />
              <div className="mt-1 text-[10px] text-zinc-400">{history.length} persisted samples</div>
            </div>
          );
        })}
      </div>

      {/* Storage Tiers */}
      <div className="grid grid-cols-1 gap-3 lg:grid-cols-2">
        <div className="rounded-2xl border border-zinc-200 bg-white p-4 shadow-xs dark:border-zinc-800 dark:bg-zinc-900/70">
          <h2 className="mb-3 text-sm font-semibold text-zinc-900 dark:text-zinc-100">Storage Tiers</h2>
          <div className="space-y-3">
            {(sys.storage_tiers || []).map((t) => {
              const pct = t.total ? (t.used / t.total) * 100 : 0;
              return (
                <div key={t.path} className="space-y-1 text-xs">
                  <div className="flex justify-between">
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

        <div className="rounded-2xl border border-zinc-200 bg-white p-4 shadow-xs dark:border-zinc-800 dark:bg-zinc-900/70">
          <h2 className="mb-3 flex items-center gap-1.5 text-sm font-semibold text-zinc-900 dark:text-zinc-100">
            <HardDrive className="h-4 w-4 text-sky-500" /> SMART Drives
          </h2>
          <div className="space-y-3">
            {(sys.drives || []).map((d) => (
              <div
                key={d.dev}
                className="rounded-xl border border-zinc-200/80 bg-zinc-50 p-3 text-xs dark:border-zinc-800 dark:bg-zinc-950/60"
              >
                <div className="flex items-center justify-between">
                  <span className="font-semibold text-zinc-900 dark:text-zinc-100">
                    {d.model} ({d.kind})
                  </span>
                  <span
                    className={`rounded-full px-2 py-0.5 text-[10px] font-bold ${
                      d.passed ? 'bg-emerald-500/15 text-emerald-500' : 'bg-red-500/15 text-red-500'
                    }`}
                  >
                    {d.passed ? 'PASSED' : 'FAIL'}
                  </span>
                </div>
                <div className="mt-1.5 grid grid-cols-3 gap-2 text-zinc-500">
                  <span>Temp: {d.temp_c ?? '—'}°C</span>
                  <span>POH: {d.power_on_hours ?? '—'}h</span>
                  <span>TBW: {d.tbw_gb ? `${(d.tbw_gb / 1024).toFixed(1)} TB` : '—'}</span>
                </div>
              </div>
            ))}
          </div>
        </div>
      </div>

      {/* Raw Disk I/O snapshot summary */}
      {activity?.disk && (
        <div className="rounded-2xl border border-zinc-200 bg-white p-4 shadow-xs dark:border-zinc-800 dark:bg-zinc-900/70">
          <h2 className="mb-2 text-sm font-semibold text-zinc-900 dark:text-zinc-100">Storage Activity (10m)</h2>
          <pre className="max-h-52 overflow-auto rounded-xl bg-zinc-950 p-3 font-mono text-[11px] text-zinc-300">
            {JSON.stringify(activity.disk, null, 2)}
          </pre>
        </div>
      )}
    </div>
  );
}
