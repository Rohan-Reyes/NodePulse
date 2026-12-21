import { ExternalLink, Globe } from 'lucide-react';
import { APP_ICON_MAP, resolveAppUrl, type RouteMode, type ServiceItem } from '../types';

interface WebAppsViewProps {
  services: ServiceItem[];
  routeMode: RouteMode;
  onRouteModeChange: (m: RouteMode) => void;
}

const ROUTES: Array<{ id: RouteMode; label: string }> = [
  { id: 'auto', label: 'Auto' },
  { id: 'lan', label: 'LAN' },
  { id: 'tailscale', label: 'Tailscale' },
  { id: 'tunnel', label: 'Tunnel' },
];

export function WebAppsView({ services, routeMode, onRouteModeChange }: WebAppsViewProps) {
  const apps = services.filter((s) => s.link);

  return (
    <div className="space-y-4">
      <div className="flex flex-col gap-3 sm:flex-row sm:items-center sm:justify-between">
        <div>
          <h1 className="text-xl font-bold text-zinc-900 dark:text-zinc-100">Web Apps ({apps.length})</h1>
          <p className="text-xs text-zinc-500">Switch route mode to rewrite all links dynamically.</p>
        </div>
        <div className="inline-flex rounded-xl border border-zinc-200 bg-zinc-100 p-1 dark:border-zinc-800 dark:bg-zinc-900">
          {ROUTES.map((r) => (
            <button
              key={r.id}
              onClick={() => onRouteModeChange(r.id)}
              className={`rounded-lg px-3 py-1.5 text-xs font-semibold transition ${
                routeMode === r.id
                  ? 'bg-white text-zinc-900 shadow-xs dark:bg-zinc-800 dark:text-zinc-100'
                  : 'text-zinc-500 hover:text-zinc-900 dark:hover:text-zinc-200'
              }`}
            >
              {r.label}
            </button>
          ))}
        </div>
      </div>

      <div className="grid grid-cols-1 gap-3 sm:grid-cols-2 lg:grid-cols-3 xl:grid-cols-4">
        {apps.map((app) => {
          const href = resolveAppUrl(app.link, routeMode);
          const icon = APP_ICON_MAP[app.name];
          const isUp = app.active === 'active' && app.port_open !== false;
          return (
            <a
              key={`${app.name}-${app.unit}`}
              href={href}
              target={app.link?.path === '/speedtest/' ? '_self' : '_blank'}
              rel="noopener noreferrer"
              className="group flex flex-col gap-3 rounded-2xl border border-zinc-200 bg-white p-4 shadow-xs transition hover:border-emerald-500/50 hover:shadow-md dark:border-zinc-800 dark:bg-zinc-900/70"
            >
              <div className="flex items-start justify-between">
                <div className="flex h-11 w-11 items-center justify-center overflow-hidden rounded-xl bg-zinc-100 dark:bg-zinc-800">
                  {icon ? (
                    <img src={icon} alt="" className="h-8 w-8 object-contain" />
                  ) : (
                    <Globe className="h-5 w-5 text-emerald-500" />
                  )}
                </div>
                <div className="flex items-center gap-1.5">
                  <span className={`h-2 w-2 rounded-full ${isUp ? 'bg-emerald-500' : 'bg-red-500'}`} />
                  <ExternalLink className="h-3.5 w-3.5 text-zinc-400 transition group-hover:text-emerald-500" />
                </div>
              </div>
              <div className="min-w-0">
                <div className="truncate font-semibold text-zinc-900 dark:text-zinc-100">{app.name}</div>
                <div className="mt-0.5 line-clamp-2 text-xs text-zinc-500">{app.desc}</div>
              </div>
              <div className="mt-auto truncate font-mono text-[10px] text-zinc-400">{href}</div>
            </a>
          );
        })}
      </div>
    </div>
  );
}
