import { useEffect, useMemo, useState } from 'react';
import { Bell, Gauge, Grid3X3, Layers, Search, Terminal, X } from 'lucide-react';
import { resolveAppUrl, type RouteMode, type ServiceItem, type ViewId } from '../types';

interface CommandPaletteProps {
  open: boolean;
  onClose: () => void;
  services: ServiceItem[];
  routeMode: RouteMode;
  onSelectView: (v: ViewId) => void;
  onSelectService: (s: ServiceItem) => void;
  onTestAlarm: () => void;
  onToggleAlarm: () => void;
}

export function CommandPalette({
  open,
  onClose,
  services,
  routeMode,
  onSelectView,
  onSelectService,
  onTestAlarm,
  onToggleAlarm,
}: CommandPaletteProps) {
  const [q, setQ] = useState('');

  useEffect(() => {
    if (open) setQ('');
  }, [open]);

  const apps = useMemo(() => services.filter((s) => s.link), [services]);

  const results = useMemo(() => {
    const term = q.trim().toLowerCase();
    const actions = [
      { id: 'act-toggle-alarm', label: 'Toggle Alarm', hint: 'Quick Action', icon: Bell, run: () => onToggleAlarm() },
      { id: 'act-test-alarm', label: 'Test Alarm', hint: 'Quick Action', icon: Bell, run: () => onTestAlarm() },
      { id: 'act-speedtest', label: 'Open Speedtest (/speedtest/)', hint: 'Tool', icon: Gauge, run: () => window.open('/speedtest/', '_self') },
      { id: 'v-overview', label: 'Go to Overview', hint: 'View', icon: Grid3X3, run: () => onSelectView('overview') },
      { id: 'v-webapps', label: 'Go to Web Apps', hint: 'View', icon: Grid3X3, run: () => onSelectView('webapps') },
      { id: 'v-services', label: 'Go to Services & Workloads', hint: 'View', icon: Layers, run: () => onSelectView('services') },
      { id: 'v-telemetry', label: 'Go to Telemetry & Hardware', hint: 'View', icon: Terminal, run: () => onSelectView('telemetry') },
      { id: 'v-hyper120', label: 'Go to Hyper120 & Speedtest', hint: 'View', icon: Gauge, run: () => onSelectView('hyper120') },
    ];
    const appItems = apps.map((a) => ({
      id: `app-${a.name}`,
      label: `Open ${a.name}`,
      hint: `App · ${a.group}`,
      icon: Grid3X3,
      run: () => window.open(resolveAppUrl(a.link, routeMode), '_blank', 'noopener'),
    }));
    const svcItems = services.map((s) => ({
      id: `svc-${s.unit}-${s.name}`,
      label: s.name,
      hint: `Service · ${s.unit} (${s.standby ? 'standby' : s.active})`,
      icon: Layers,
      run: () => onSelectService(s),
    }));
    const all = [...actions, ...appItems, ...svcItems];
    if (!term) return all.slice(0, 14);
    return all.filter((x) => x.label.toLowerCase().includes(term) || x.hint.toLowerCase().includes(term)).slice(0, 20);
  }, [q, apps, services, routeMode, onSelectView, onSelectService, onTestAlarm, onToggleAlarm]);

  if (!open) return null;

  return (
    <div className="fixed inset-0 z-50 flex items-start justify-center bg-black/60 px-4 pt-[12vh] backdrop-blur-xs" onClick={onClose}>
      <div
        className="w-full max-w-xl overflow-hidden rounded-2xl border border-zinc-200 bg-white shadow-2xl dark:border-zinc-800 dark:bg-zinc-900"
        onClick={(e) => e.stopPropagation()}
      >
        <div className="flex items-center gap-3 border-b border-zinc-200 px-4 py-3 dark:border-zinc-800">
          <Search className="h-4 w-4 text-zinc-400" />
          <input
            autoFocus
            value={q}
            onChange={(e) => setQ(e.target.value)}
            placeholder="Search 25 apps, 43 services, or quick actions…"
            className="w-full bg-transparent text-sm text-zinc-900 placeholder:text-zinc-400 focus:outline-none dark:text-zinc-100"
          />
          <button onClick={onClose} className="rounded-md p-1 text-zinc-400 hover:bg-zinc-100 dark:hover:bg-zinc-800">
            <X className="h-4 w-4" />
          </button>
        </div>
        <div className="max-h-[55vh] overflow-y-auto p-2">
          {results.length === 0 ? (
            <div className="px-3 py-8 text-center text-sm text-zinc-500">No matches found.</div>
          ) : (
            results.map((item) => {
              const Icon = item.icon;
              return (
                <button
                  key={item.id}
                  onClick={() => {
                    item.run();
                    onClose();
                  }}
                  className="flex w-full items-center gap-3 rounded-xl px-3 py-2.5 text-left text-sm text-zinc-800 hover:bg-zinc-100 dark:text-zinc-200 dark:hover:bg-zinc-800/80"
                >
                  <Icon className="h-4 w-4 shrink-0 text-emerald-500" />
                  <span className="min-w-0 flex-1 truncate font-medium">{item.label}</span>
                  <span className="shrink-0 text-xs text-zinc-500">{item.hint}</span>
                </button>
              );
            })
          )}
        </div>
      </div>
    </div>
  );
}
