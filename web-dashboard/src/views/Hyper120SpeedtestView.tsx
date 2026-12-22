import { useEffect, useState } from 'react';
import { ExternalLink, Gauge, Zap } from 'lucide-react';
import { fetchHyper120, fetchSpeedtestHistory } from '../api/hubClient';
import { fmtNum, type Hyper120Response, type SpeedtestResult } from '../types';
import { BarChart } from '../components/BarChart';
import { CARD, Segmented } from '../components/ui';

type Range = '24h' | '7d' | '30d';

const RANGES: ReadonlyArray<{ id: Range; label: string }> = [
  { id: '24h', label: '24h' },
  { id: '7d', label: '7d' },
  { id: '30d', label: '30d' },
];

const TITLE = 'mb-3 text-sm font-semibold text-zinc-900 dark:text-zinc-100';
const HEAD = 'border-b border-zinc-200 text-zinc-500 dark:border-zinc-800';
const BODY = 'divide-y divide-zinc-200/70 dark:divide-zinc-800/70';

export function Hyper120SpeedtestView() {
  const [range, setRange] = useState<Range>('24h');
  const [data, setData] = useState<Hyper120Response | null>(null);
  const [err, setErr] = useState<string | null>(null);
  const [tests, setTests] = useState<SpeedtestResult[] | null>(null);
  const [testsErr, setTestsErr] = useState<string | null>(null);

  useEffect(() => {
    let alive = true;
    setErr(null);
    setData(null);
    fetchHyper120(range)
      .then((d) => alive && setData(d))
      .catch((e) => alive && setErr(e instanceof Error ? e.message : 'Failed to load'));
    return () => {
      alive = false;
    };
  }, [range]);

  useEffect(() => {
    fetchSpeedtestHistory()
      .then((d) => setTests(d.history ?? []))
      .catch((e) => setTestsErr(e instanceof Error ? e.message : 'Failed to load'));
  }, []);

  const summary = Object.entries(data?.summary ?? {}).filter(([, v]) => v === null || typeof v !== 'object');
  const versions = data?.summary?.versions ?? [];
  const bars = (data?.days ?? []).map((d) => ({
    label: range === '24h' ? (d.date ?? '').slice(-5) : (d.date ?? '').slice(5, 16),
    value: d.new_users ?? null,
  }));
  // newest first
  const recent = [...(tests ?? [])].sort((a, b) => (b.timestamp ?? '').localeCompare(a.timestamp ?? '')).slice(0, 20);

  return (
    <div className="space-y-4">
      <div className="flex flex-col gap-3 sm:flex-row sm:items-center sm:justify-between">
        <div>
          <h1 className="text-xl font-bold text-zinc-900 dark:text-zinc-100">Hyper120 &amp; Speedtest</h1>
          <p className="text-xs text-zinc-500">Release analytics and integrated LAN/Tailscale speedtest.</p>
        </div>
        <div className="flex items-center gap-2">
          <Segmented options={RANGES} value={range} onChange={setRange} />
          <a
            href={`http://${window.location.hostname}:8121/`}
            target="_blank"
            rel="noopener noreferrer"
            className="inline-flex items-center gap-1.5 rounded-xl bg-emerald-600 px-3 py-2 text-xs font-semibold text-white hover:bg-emerald-500"
          >
            <Zap className="h-3.5 w-3.5" /> Open :8121
          </a>
        </div>
      </div>

      {/* Hyper120 Summary */}
      <div className={CARD}>
        <h2 className={TITLE}>Hyper120 Summary ({range})</h2>
        {err ? (
          <div className="text-xs text-red-500">{err}</div>
        ) : !data ? (
          <div className="text-xs text-zinc-500">Loading…</div>
        ) : (
          <div className="grid grid-cols-2 gap-3 sm:grid-cols-4">
            {summary.map(([k, v]) => (
              <div key={k} className="rounded-xl border border-zinc-200/80 bg-zinc-50 p-3 dark:border-zinc-800 dark:bg-zinc-950/60">
                <div className="text-[11px] uppercase tracking-wide text-zinc-500">{k.replace(/_/g, ' ')}</div>
                <div className="mt-1 text-lg font-bold tabular-nums text-zinc-900 dark:text-zinc-100">
                  {typeof v === 'number' ? v.toLocaleString() : String(v ?? '—')}
                </div>
              </div>
            ))}
          </div>
        )}
      </div>

      {data && (
        <div className="grid grid-cols-1 gap-3 lg:grid-cols-3">
          <div className={`lg:col-span-2 ${CARD}`}>
            <h2 className={TITLE}>New users per {data.bucket_sec === 3600 ? 'hour' : data.bucket_sec === 86400 ? 'day' : 'bucket'}</h2>
            {bars.length ? <BarChart bars={bars} unit="new users" /> : <div className="text-xs text-zinc-500">No data.</div>}
          </div>
          <div className={CARD}>
            <h2 className={TITLE}>Versions</h2>
            {versions.length === 0 ? (
              <div className="text-xs text-zinc-500">No version data.</div>
            ) : (
              <div className="max-h-52 overflow-auto">
                <table className="w-full text-left text-xs">
                  <thead className={HEAD}>
                    <tr>
                      <th className="py-1.5 pr-3">Version</th>
                      <th className="py-1.5 pr-3 text-right">Total</th>
                      <th className="py-1.5 text-right">Active 24h</th>
                    </tr>
                  </thead>
                  <tbody className={BODY}>
                    {versions.map((v, i) => (
                      <tr key={v.v ?? i}>
                        <td className="py-1.5 pr-3 font-medium text-zinc-900 dark:text-zinc-100">{v.v || '—'}</td>
                        <td className="py-1.5 pr-3 text-right tabular-nums">{v.total?.toLocaleString() ?? '—'}</td>
                        <td className="py-1.5 text-right tabular-nums">{v.active_24h?.toLocaleString() ?? '—'}</td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
            )}
          </div>
        </div>
      )}

      {/* Integrated Speedtest Card */}
      <div className="flex flex-col items-start justify-between gap-4 rounded-2xl border border-zinc-200 bg-white p-5 shadow-xs sm:flex-row sm:items-center dark:border-zinc-800 dark:bg-zinc-900/70">
        <div className="flex items-start gap-3">
          <div className="flex h-11 w-11 items-center justify-center rounded-xl bg-sky-500/15 text-sky-500">
            <Gauge className="h-6 w-6" />
          </div>
          <div>
            <h2 className="text-base font-semibold text-zinc-900 dark:text-zinc-100">Integrated M700 Speedtest</h2>
            <p className="text-xs text-zinc-500">
              Served directly by <code className="font-mono">pi-hub-status.service</code> at <code className="font-mono">/speedtest/</code> (full gigabit, unbuffered).
            </p>
          </div>
        </div>
        <a
          href="/speedtest/"
          className="inline-flex items-center gap-1.5 rounded-xl bg-sky-600 px-4 py-2 text-sm font-semibold text-white hover:bg-sky-500"
        >
          Launch Speedtest <ExternalLink className="h-4 w-4" />
        </a>
      </div>

      {/* Speedtest history */}
      <div className={`overflow-auto ${CARD}`}>
        <h2 className={TITLE}>Speedtest history{tests ? ` (latest ${recent.length} of ${tests.length})` : ''}</h2>
        {testsErr ? (
          <div className="text-xs text-red-500">{testsErr}</div>
        ) : !tests ? (
          <div className="text-xs text-zinc-500">Loading…</div>
        ) : recent.length === 0 ? (
          <div className="text-xs text-zinc-500">No tests recorded yet.</div>
        ) : (
          <table className="w-full text-left text-xs whitespace-nowrap">
            <thead className={HEAD}>
              <tr>
                {['When', 'Device', 'Link', 'Down Mbps', 'Up Mbps', 'Ping ms', 'Jitter ms'].map((h) => (
                  <th key={h} className="py-2 pr-3">
                    {h}
                  </th>
                ))}
              </tr>
            </thead>
            <tbody className={BODY}>
              {recent.map((t, i) => (
                <tr key={t.id ?? i}>
                  <td className="py-2 pr-3 text-zinc-500">{t.timestamp ? new Date(t.timestamp).toLocaleString() : '—'}</td>
                  <td className="py-2 pr-3 font-medium text-zinc-900 dark:text-zinc-100">{t.device || '—'}</td>
                  <td className="py-2 pr-3 text-zinc-500">{t.connectionType || '—'}</td>
                  {[t.downloadMbps, t.uploadMbps, t.pingMs, t.jitterMs].map((n, j) => (
                    <td key={j} className="py-2 pr-3 tabular-nums">
                      {fmtNum(n)}
                    </td>
                  ))}
                </tr>
              ))}
            </tbody>
          </table>
        )}
      </div>
    </div>
  );
}
