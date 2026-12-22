import { useMemo, useState } from 'react';
import { Search } from 'lucide-react';
import { fmtBytes, fmtPct, fmtUptime, type ServiceItem } from '../types';
import { useActivity } from '../hooks/useActivity';
import { serviceKey } from '../hooks/usePins';
import { ProcessTable, RunningPanel } from '../components/ActivityPanels';
import { chipClass, PinButton, SEARCH_INPUT, Segmented, statusDot } from '../components/ui';

interface ServicesViewProps {
  services: ServiceItem[];
  pins: string[];
  onTogglePin: (s: ServiceItem) => void;
  onSelectService: (s: ServiceItem) => void;
}

type Tab = 'services' | 'running' | 'processes';

const CATEGORIES = ['All', 'Web apps', 'ATEN', 'Network', 'Infra', 'Issues'];
const COLS = 'md:grid-cols-[20px_minmax(200px,1fr)_80px_70px_90px_80px_70px]';

const isIssue = (s: ServiceItem) => s.active !== 'active' && !s.standby;
const inCategory = (s: ServiceItem, c: string) => (c === 'All' ? true : c === 'Issues' ? isIssue(s) : s.group === c);

export function ServicesView({ services, pins, onTogglePin, onSelectService }: ServicesViewProps) {
  const [tab, setTab] = useState<Tab>('services');
  const [cat, setCat] = useState('All');
  const [q, setQ] = useState('');
  const { activity, error } = useActivity(tab !== 'services');

  const filtered = useMemo(() => {
    const term = q.trim().toLowerCase();
    return services.filter(
      (s) =>
        inCategory(s, cat) &&
        (!term || [s.name, s.unit, s.desc].some((v) => (v || '').toLowerCase().includes(term)))
    );
  }, [services, cat, q]);

  return (
    <div className="space-y-4">
      <div className="flex flex-col gap-3 sm:flex-row sm:items-center sm:justify-between">
        <Segmented<Tab>
          options={[
            { id: 'services', label: `Services (${services.length})` },
            { id: 'running', label: 'Running' },
            { id: 'processes', label: 'Processes' },
          ]}
          value={tab}
          onChange={setTab}
        />

        {tab === 'services' && (
          <div className="relative w-full sm:w-64">
            <Search className="pointer-events-none absolute top-2.5 left-3 h-4 w-4 text-zinc-400" />
            <input value={q} onChange={(e) => setQ(e.target.value)} placeholder="Filter services…" className={SEARCH_INPUT} />
          </div>
        )}
      </div>

      {tab === 'services' && (
        <>
          <div className="flex flex-wrap gap-2">
            {CATEGORIES.map((c) => (
              <button key={c} onClick={() => setCat(c)} className={chipClass(cat === c)}>
                {c} ({services.filter((s) => inCategory(s, c)).length})
              </button>
            ))}
          </div>

          <div className="overflow-hidden rounded-2xl border border-zinc-200 bg-white shadow-xs dark:border-zinc-800 dark:bg-zinc-900/70">
            <div className="hidden border-b border-zinc-200 pr-12 md:block dark:border-zinc-800">
              <div className={`grid gap-3 px-4 py-2.5 text-[11px] font-semibold uppercase tracking-wide text-zinc-500 ${COLS}`}>
                <span />
                <span>Service</span>
                <span>Port</span>
                <span>CPU</span>
                <span>Memory</span>
                <span>Uptime</span>
                <span>Avail</span>
              </div>
            </div>
            <div className="divide-y divide-zinc-200/70 dark:divide-zinc-800/70">
              {filtered.length === 0 && (
                <div className="py-6 text-center text-xs text-zinc-500">
                  {cat === 'Issues' && !q.trim() ? 'No issues. Everything expected to run is active.' : 'No services match.'}
                </div>
              )}
              {filtered.map((s) => (
                <div key={`${s.group}-${serviceKey(s)}`} className="flex items-center pr-3 hover:bg-zinc-50 dark:hover:bg-zinc-800/50">
                  <button
                    onClick={() => onSelectService(s)}
                    className={`grid min-w-0 flex-1 grid-cols-[20px_1fr] items-center gap-3 px-4 py-3 text-left ${COLS}`}
                  >
                    <span className={`h-2.5 w-2.5 rounded-full ${statusDot(s)}`} />
                    <div className="min-w-0">
                      <div className="truncate text-sm font-semibold text-zinc-900 dark:text-zinc-100">{s.name}</div>
                      <div className="truncate text-xs text-zinc-500">
                        <code className="font-mono">{s.unit}</code> · {s.desc}
                      </div>
                    </div>
                    {[s.port ?? '—', fmtPct(s.cpu_percent), fmtBytes(s.memory), fmtUptime(s.uptime_s)].map((v, i) => (
                      <span key={i} className="hidden text-xs tabular-nums text-zinc-600 md:block dark:text-zinc-400">
                        {v}
                      </span>
                    ))}
                    <span
                      className={`hidden text-xs tabular-nums md:block ${
                        s.standby ? 'text-zinc-500' : 'text-emerald-600 dark:text-emerald-400'
                      }`}
                    >
                      {s.standby ? 'Standby' : fmtPct(s.availability)}
                    </span>
                  </button>
                  <PinButton pinned={pins.includes(serviceKey(s))} onClick={() => onTogglePin(s)} />
                </div>
              ))}
            </div>
          </div>
        </>
      )}

      {tab !== 'services' && !activity && (
        <div className="py-8 text-center text-xs text-zinc-500">{error ?? 'Loading activity…'}</div>
      )}
      {tab === 'running' && activity && <RunningPanel running={activity.running} />}
      {tab === 'processes' && activity && <ProcessTable processes={activity.processes} />}
    </div>
  );
}
