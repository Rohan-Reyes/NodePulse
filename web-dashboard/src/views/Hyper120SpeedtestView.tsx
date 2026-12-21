import { useEffect, useState } from 'react';
import { ExternalLink, Gauge, Zap } from 'lucide-react';
import { fetchHyper120 } from '../api/hubClient';
import type { Hyper120Response } from '../types';

export function Hyper120SpeedtestView() {
  const [range, setRange] = useState<'24h' | '7d' | '30d'>('24h');
  const [data, setData] = useState<Hyper120Response | null>(null);
  const [err, setErr] = useState<string | null>(null);

  useEffect(() => {
    setErr(null);
    fetchHyper120(range)
      .then(setData)
      .catch((e) => setErr(e instanceof Error ? e.message : 'Failed to load'));
  }, [range]);

  const summary = data?.summary || {};

  return (
    <div className="space-y-4">
      <div className="flex flex-col gap-3 sm:flex-row sm:items-center sm:justify-between">
        <div>
          <h1 className="text-xl font-bold text-zinc-900 dark:text-zinc-100">Hyper120 &amp; Speedtest</h1>
          <p className="text-xs text-zinc-500">Release analytics and integrated LAN/Tailscale speedtest.</p>
        </div>
        <div className="flex items-center gap-2">
          <div className="inline-flex rounded-xl border border-zinc-200 bg-zinc-100 p-1 dark:border-zinc-800 dark:bg-zinc-900">
            {(['24h', '7d', '30d'] as const).map((r) => (
              <button
                key={r}
                onClick={() => setRange(r)}
                className={`rounded-lg px-3 py-1.5 text-xs font-semibold transition ${
                  range === r
                    ? 'bg-white text-zinc-900 shadow-xs dark:bg-zinc-800 dark:text-zinc-100'
                    : 'text-zinc-500 hover:text-zinc-900 dark:hover:text-zinc-200'
                }`}
              >
                {r}
              </button>
            ))}
          </div>
          <a
            href="http://192.168.100.22:8121/"
            target="_blank"
            rel="noopener noreferrer"
            className="inline-flex items-center gap-1.5 rounded-xl bg-emerald-600 px-3 py-2 text-xs font-semibold text-white hover:bg-emerald-500"
          >
            <Zap className="h-3.5 w-3.5" /> Open :8121
          </a>
        </div>
      </div>

      {/* Hyper120 Summary */}
      <div className="rounded-2xl border border-zinc-200 bg-white p-5 shadow-xs dark:border-zinc-800 dark:bg-zinc-900/70">
        <h2 className="mb-3 text-sm font-semibold text-zinc-900 dark:text-zinc-100">
          Hyper120 Summary ({range})
        </h2>
        {err ? (
          <div className="text-xs text-red-500">{err}</div>
        ) : (
          <div className="grid grid-cols-2 gap-3 sm:grid-cols-4">
            {Object.entries(summary).map(([k, v]) => (
              <div key={k} className="rounded-xl border border-zinc-200/80 bg-zinc-50 p-3 dark:border-zinc-800 dark:bg-zinc-950/60">
                <div className="text-[11px] uppercase tracking-wide text-zinc-500">{k.replace(/_/g, ' ')}</div>
                <div className="mt-1 text-lg font-bold tabular-nums text-zinc-900 dark:text-zinc-100">
                  {typeof v === 'object' ? JSON.stringify(v) : String(v ?? '—')}
                </div>
              </div>
            ))}
          </div>
        )}
      </div>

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
    </div>
  );
}
