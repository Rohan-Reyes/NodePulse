import { useState } from 'react';
import { Search } from 'lucide-react';
import { fmtBytes, fmtPct, fmtUptime, type ActivityResponse } from '../types';
import { CARD, SEARCH_INPUT, Segmented } from './ui';

const TABLE_CARD = `overflow-auto ${CARD}`;
const HEAD = 'border-b border-zinc-200 text-zinc-500 dark:border-zinc-800';
const BODY = 'divide-y divide-zinc-200/70 dark:divide-zinc-800/70';
const TITLE = 'mb-2 text-sm font-semibold text-zinc-900 dark:text-zinc-100';
const NAME = 'font-medium text-zinc-900 dark:text-zinc-100';

export function RunningPanel({ running }: { running: ActivityResponse['running'] | null | undefined }) {
  const units = running?.systemd ?? [];
  const failed = running?.failed ?? [];
  const containers = running?.containers ?? [];

  return (
    <div className="space-y-4">
      <div className={TABLE_CARD}>
        <h2 className={TITLE}>Failed units ({failed.length})</h2>
        {failed.length === 0 ? (
          <div className="text-xs text-zinc-500">No failed units.</div>
        ) : (
          <ul className={`text-xs ${BODY}`}>
            {failed.map((f) => (
              <li key={f} className="flex items-center gap-2 py-2">
                <span className="h-2 w-2 shrink-0 rounded-full bg-red-500" />
                <code className={`font-mono ${NAME}`}>{f}</code>
              </li>
            ))}
          </ul>
        )}
      </div>

      <div className={TABLE_CARD}>
        <h2 className={TITLE}>Containers ({containers.length})</h2>
        <table className="w-full text-left text-xs">
          <thead className={HEAD}>
            <tr>
              <th className="py-2 pr-3">Name</th>
              <th className="py-2 pr-3">State</th>
              <th className="py-2 pr-3">Status</th>
              <th className="py-2 pr-3">Image</th>
              <th className="py-2">Ports</th>
            </tr>
          </thead>
          <tbody className={BODY}>
            {containers.map((c) => (
              <tr key={c.name}>
                <td className={`py-2 pr-3 ${NAME}`}>{c.name}</td>
                <td className={`py-2 pr-3 ${c.state === 'running' ? 'text-emerald-600 dark:text-emerald-400' : 'text-amber-600 dark:text-amber-400'}`}>
                  {c.state || '—'}
                </td>
                <td className="py-2 pr-3 text-zinc-500">{c.status || '—'}</td>
                <td className="py-2 pr-3 font-mono text-zinc-500">{c.image || '—'}</td>
                <td className="py-2 tabular-nums text-zinc-500">{c.ports?.length ? c.ports.join(', ') : '—'}</td>
              </tr>
            ))}
          </tbody>
        </table>
      </div>

      <div className={TABLE_CARD}>
        <h2 className={TITLE}>Systemd units ({units.length})</h2>
        <table className="w-full text-left text-xs">
          <thead className={HEAD}>
            <tr>
              <th className="py-2 pr-3">Unit</th>
              <th className="py-2 pr-3">Description</th>
              <th className="py-2 pr-3">Memory</th>
              <th className="py-2">Uptime</th>
            </tr>
          </thead>
          <tbody className={BODY}>
            {units.map((u) => (
              <tr key={u.unit}>
                <td className={`py-2 pr-3 font-mono ${NAME}`}>{u.unit}</td>
                <td className="max-w-md truncate py-2 pr-3 text-zinc-500">{u.desc || '—'}</td>
                <td className="py-2 pr-3 whitespace-nowrap tabular-nums">{fmtBytes(u.memory)}</td>
                <td className="py-2 whitespace-nowrap tabular-nums">{fmtUptime(u.uptime_s)}</td>
              </tr>
            ))}
          </tbody>
        </table>
      </div>
    </div>
  );
}

type SortKey = 'cpu' | 'memory';
const MAX_ROWS = 100;

export function ProcessTable({ processes }: { processes: ActivityResponse['processes'] | null | undefined }) {
  const [q, setQ] = useState('');
  const [sort, setSort] = useState<SortKey>('cpu');
  const term = q.trim().toLowerCase();
  const matches = (processes?.list ?? [])
    .filter((p) => !term || [p.name, p.cmd, p.user, String(p.pid)].some((v) => (v || '').toLowerCase().includes(term)))
    .sort((a, b) => (sort === 'cpu' ? (b.cpu ?? 0) - (a.cpu ?? 0) : (b.rss ?? 0) - (a.rss ?? 0)));
  const rows = matches.slice(0, MAX_ROWS);

  return (
    <div className="space-y-3">
      <div className="flex flex-col gap-3 sm:flex-row sm:items-center sm:justify-between">
        <div className="relative w-full sm:w-72">
          <Search className="pointer-events-none absolute top-2.5 left-3 h-4 w-4 text-zinc-400" />
          <input value={q} onChange={(e) => setQ(e.target.value)} placeholder="Search name, command, user, PID…" className={SEARCH_INPUT} />
        </div>
        <Segmented<SortKey>
          options={[
            { id: 'cpu', label: 'Sort by CPU' },
            { id: 'memory', label: 'Sort by memory' },
          ]}
          value={sort}
          onChange={setSort}
        />
      </div>

      <p className="text-xs text-zinc-500">
        Showing {rows.length} of {matches.length} listed · {processes?.total ?? '—'} processes, {processes?.threads ?? '—'} threads on{' '}
        {processes?.cores ?? '—'} cores
      </p>

      <div className={TABLE_CARD}>
        <table className="w-full text-left text-xs">
          <thead className={HEAD}>
            <tr>
              <th className="py-2 pr-3">PID</th>
              <th className="py-2 pr-3">Name / command</th>
              <th className="py-2 pr-3">User</th>
              <th className="py-2 pr-3">CPU</th>
              <th className="py-2 pr-3">Memory</th>
              <th className="py-2">Threads</th>
            </tr>
          </thead>
          <tbody className={BODY}>
            {rows.map((p) => (
              <tr key={p.pid}>
                <td className="py-2 pr-3 font-mono tabular-nums text-zinc-500">{p.pid}</td>
                <td className="w-full max-w-0 min-w-40 py-2 pr-3">
                  <div className={`truncate ${NAME}`}>{p.name || '—'}</div>
                  <div className="truncate font-mono text-[10px] text-zinc-500" title={p.cmd ?? undefined}>
                    {p.cmd || '—'}
                  </div>
                </td>
                <td className="py-2 pr-3 text-zinc-500">{p.user || '—'}</td>
                <td className="py-2 pr-3 tabular-nums">{fmtPct(p.cpu)}</td>
                <td className="py-2 pr-3 whitespace-nowrap tabular-nums">{fmtBytes(p.rss)}</td>
                <td className="py-2 tabular-nums">{p.threads ?? '—'}</td>
              </tr>
            ))}
          </tbody>
        </table>
        {rows.length === 0 && <div className="py-6 text-center text-xs text-zinc-500">No processes match.</div>}
      </div>
    </div>
  );
}
