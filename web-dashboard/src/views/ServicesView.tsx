import { useEffect, useMemo, useState } from 'react';
import { Search } from 'lucide-react';
import { fetchActivity } from '../api/hubClient';
import { fmtBytes, fmtUptime, type ActivityResponse, type ServiceItem } from '../types';

interface ServicesViewProps {
  services: ServiceItem[];
  onSelectService: (s: ServiceItem) => void;
}

const CATEGORIES = ['All', 'Web apps', 'ATEN', 'Network', 'Infra'];

export function ServicesView({ services, onSelectService }: ServicesViewProps) {
  const [tab, setTab] = useState<'services' | 'running' | 'processes'>('services');
  const [cat, setCat] = useState('All');
  const [q, setQ] = useState('');
  const [activity, setActivity] = useState<ActivityResponse | null>(null);

  useEffect(() => {
    if (tab === 'services') return;
    let alive = true;
    const load = () =>
      fetchActivity()
        .then((d) => alive && setActivity(d))
        .catch(() => {});
    load();
    const id = window.setInterval(load, 5000);
    return () => {
      alive = false;
      clearInterval(id);
    };
  }, [tab]);

  const filtered = useMemo(() => {
    const term = q.trim().toLowerCase();
    return services.filter((s) => {
      if (cat !== 'All' && s.group !== cat) return false;
      if (!term) return true;
      return (
        s.name.toLowerCase().includes(term) ||
        s.unit.toLowerCase().includes(term) ||
        s.desc.toLowerCase().includes(term)
      );
    });
  }, [services, cat, q]);

  return (
    <div className="space-y-4">
      <div className="flex flex-col gap-3 sm:flex-row sm:items-center sm:justify-between">
        <div className="inline-flex rounded-xl border border-zinc-200 bg-zinc-100 p-1 dark:border-zinc-800 dark:bg-zinc-900">
          {(['services', 'running', 'processes'] as const).map((t) => (
            <button
              key={t}
              onClick={() => setTab(t)}
              className={`rounded-lg px-3 py-1.5 text-xs font-semibold capitalize transition ${
                tab === t
                  ? 'bg-white text-zinc-900 shadow-xs dark:bg-zinc-800 dark:text-zinc-100'
                  : 'text-zinc-500 hover:text-zinc-900 dark:hover:text-zinc-200'
              }`}
            >
              {t === 'services' ? `Services (${services.length})` : t}
            </button>
          ))}
        </div>

        {tab === 'services' && (
          <div className="relative w-full sm:w-64">
            <Search className="pointer-events-none absolute top-2.5 left-3 h-4 w-4 text-zinc-400" />
            <input
              value={q}
              onChange={(e) => setQ(e.target.value)}
              placeholder="Filter services…"
              className="w-full rounded-xl border border-zinc-200 bg-white py-2 pr-3 pl-9 text-xs text-zinc-900 placeholder:text-zinc-400 focus:border-emerald-500 focus:outline-none dark:border-zinc-800 dark:bg-zinc-900 dark:text-zinc-100"
            />
          </div>
        )}
      </div>

      {tab === 'services' && (
        <>
          <div className="flex flex-wrap gap-2">
            {CATEGORIES.map((c) => {
              const count = c === 'All' ? services.length : services.filter((s) => s.group === c).length;
              return (
                <button
                  key={c}
                  onClick={() => setCat(c)}
                  className={`rounded-full border px-3 py-1 text-xs font-semibold transition ${
                    cat === c
                      ? 'border-emerald-500 bg-emerald-500/15 text-emerald-700 dark:text-emerald-300'
                      : 'border-zinc-200 bg-white text-zinc-600 hover:bg-zinc-100 dark:border-zinc-800 dark:bg-zinc-900 dark:text-zinc-400'
                  }`}
                >
                  {c} ({count})
                </button>
              );
            })}
          </div>

          <div className="overflow-hidden rounded-2xl border border-zinc-200 bg-white shadow-xs dark:border-zinc-800 dark:bg-zinc-900/70">
            <div className="hidden grid-cols-[20px_minmax(200px,1fr)_80px_70px_90px_80px_70px] items-center gap-3 border-b border-zinc-200 px-4 py-2.5 text-[11px] font-semibold uppercase tracking-wide text-zinc-500 md:grid dark:border-zinc-800">
              <span />
              <span>Service</span>
              <span>Port</span>
              <span>CPU</span>
              <span>Memory</span>
              <span>Uptime</span>
              <span>Avail</span>
            </div>
            <div className="divide-y divide-zinc-200/70 dark:divide-zinc-800/70">
              {filtered.map((s) => (
                <button
                  key={`${s.group}-${s.unit}-${s.name}`}
                  onClick={() => onSelectService(s)}
                  className="grid w-full grid-cols-[20px_1fr] items-center gap-3 px-4 py-3 text-left transition hover:bg-zinc-50 md:grid-cols-[20px_minmax(200px,1fr)_80px_70px_90px_80px_70px] dark:hover:bg-zinc-800/50"
                >
                  <span
                    className={`h-2.5 w-2.5 rounded-full ${
                      s.active === 'active' ? 'bg-emerald-500' : 'bg-red-500'
                    }`}
                  />
                  <div className="min-w-0">
                    <div className="truncate text-sm font-semibold text-zinc-900 dark:text-zinc-100">{s.name}</div>
                    <div className="truncate text-xs text-zinc-500">
                      <code className="font-mono">{s.unit}</code> · {s.desc}
                    </div>
                  </div>
                  <span className="hidden text-xs tabular-nums text-zinc-600 md:block dark:text-zinc-400">
                    {s.port ?? '—'}
                  </span>
                  <span className="hidden text-xs tabular-nums text-zinc-600 md:block dark:text-zinc-400">
                    {(s.cpu_percent ?? 0).toFixed(1)}%
                  </span>
                  <span className="hidden text-xs tabular-nums text-zinc-600 md:block dark:text-zinc-400">
                    {fmtBytes(s.memory)}
                  </span>
                  <span className="hidden text-xs tabular-nums text-zinc-600 md:block dark:text-zinc-400">
                    {fmtUptime(s.uptime_s)}
                  </span>
                  <span className="hidden text-xs tabular-nums text-emerald-600 md:block dark:text-emerald-400">
                    {(s.availability ?? 100).toFixed(1)}%
                  </span>
                </button>
              ))}
            </div>
          </div>
        </>
      )}

      {tab === 'running' && (
        <div className="overflow-hidden rounded-2xl border border-zinc-200 bg-white p-4 shadow-xs dark:border-zinc-800 dark:bg-zinc-900/70">
          <div className="divide-y divide-zinc-200/70 text-xs dark:divide-zinc-800/70">
            {(activity?.running || []).length === 0 ? (
              <div className="py-6 text-center text-zinc-500">Loading active units…</div>
            ) : (
              (activity?.running || []).map((r, i) => (
                <div key={i} className="flex flex-wrap items-center justify-between gap-2 py-2.5">
                  <div className="font-medium text-zinc-900 dark:text-zinc-100">
                    {String(r.name || r.unit || 'unit')}
                  </div>
                  <div className="text-zinc-500">
                    {String(r.sub || r.state || r.active || 'running')}
                  </div>
                </div>
              ))
            )}
          </div>
        </div>
      )}

      {tab === 'processes' && (
        <div className="overflow-auto rounded-2xl border border-zinc-200 bg-white p-4 shadow-xs dark:border-zinc-800 dark:bg-zinc-900/70">
          <table className="w-full text-left text-xs">
            <thead className="border-b border-zinc-200 text-zinc-500 dark:border-zinc-800">
              <tr>
                <th className="py-2 pr-3">PID</th>
                <th className="py-2 pr-3">Command</th>
                <th className="py-2 pr-3">CPU</th>
                <th className="py-2">Memory</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-zinc-200/70 dark:divide-zinc-800/70">
              {(activity?.processes || []).slice(0, 40).map((proc, i) => (
                <tr key={i}>
                  <td className="py-2 pr-3 font-mono tabular-nums text-zinc-500">{String(proc.pid ?? '')}</td>
                  <td className="max-w-md truncate py-2 pr-3 font-medium text-zinc-900 dark:text-zinc-100">
                    {String(proc.name ?? proc.cmd ?? proc.comm ?? '')}
                  </td>
                  <td className="py-2 pr-3 tabular-nums">{String(proc.cpu_percent ?? proc.cpu ?? '0')}%</td>
                  <td className="py-2 tabular-nums">
                    {typeof proc.rss === 'number' ? fmtBytes(proc.rss) : String(proc.mem ?? proc.mem_bytes ?? '—')}
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}
    </div>
  );
}
