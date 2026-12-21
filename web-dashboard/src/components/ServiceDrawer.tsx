import { useEffect, useState } from 'react';
import { Play, RefreshCw, ShieldAlert, Square, Terminal, X } from 'lucide-react';
import { controlService, fetchServiceLogs, getStoredToken } from '../api/hubClient';
import { fmtBytes, fmtUptime, type ServiceItem } from '../types';
import { ConfirmModal } from './ConfirmModal';

interface ServiceDrawerProps {
  service: ServiceItem | null;
  stopBlocked: string[];
  onClose: () => void;
  onRefresh: () => void;
  onToast: (msg: string) => void;
  onRequestToken: () => void;
}

export function ServiceDrawer({
  service,
  stopBlocked,
  onClose,
  onRefresh,
  onToast,
  onRequestToken,
}: ServiceDrawerProps) {
  const [logs, setLogs] = useState('');
  const [loadingLogs, setLoadingLogs] = useState(false);
  const [logErr, setLogErr] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);
  const [confirmAction, setConfirmAction] = useState<'stop' | 'restart' | null>(null);

  const loadLogs = async () => {
    if (!service) return;
    setLoadingLogs(true);
    setLogErr(null);
    try {
      const res = await fetchServiceLogs(service.unit, 120);
      setLogs(res.output || '(no log output)');
    } catch (e) {
      setLogErr(e instanceof Error ? e.message : 'Failed to load logs');
    } finally {
      setLoadingLogs(false);
    }
  };

  useEffect(() => {
    if (service) {
      setLogs('');
      setLogErr(null);
      if (getStoredToken()) loadLogs();
    }
  }, [service?.unit]);

  if (!service) return null;

  const isProtected = stopBlocked.includes(service.unit);
  const isActive = service.active === 'active';

  const runAction = async (action: 'start' | 'stop' | 'restart') => {
    if (!getStoredToken()) {
      onRequestToken();
      return;
    }
    setBusy(true);
    try {
      await controlService(service.unit, action);
      onToast(`${service.unit}: ${action} requested`);
      setTimeout(() => {
        onRefresh();
        loadLogs();
      }, 600);
    } catch (e) {
      onToast(`Error: ${e instanceof Error ? e.message : 'Action failed'}`);
    } finally {
      setBusy(false);
      setConfirmAction(null);
    }
  };

  return (
    <>
      <div className="fixed inset-0 z-40 bg-black/50 backdrop-blur-xs" onClick={onClose} />
      <aside className="fixed inset-y-0 right-0 z-50 flex w-full max-w-xl flex-col border-l border-zinc-200 bg-white shadow-2xl dark:border-zinc-800 dark:bg-zinc-950">
        <div className="flex items-start justify-between border-b border-zinc-200 p-5 dark:border-zinc-800">
          <div className="min-w-0">
            <div className="flex items-center gap-2">
              <span
                className={`h-2.5 w-2.5 rounded-full ${
                  isActive ? 'bg-emerald-500' : 'bg-red-500'
                }`}
              />
              <h2 className="truncate text-lg font-semibold text-zinc-900 dark:text-zinc-100">
                {service.name}
              </h2>
            </div>
            <p className="mt-1 text-xs text-zinc-500">
              unit: <code className="font-mono text-zinc-700 dark:text-zinc-300">{service.unit}</code> ·{' '}
              {service.group} · {service.active}/{service.sub}
            </p>
            <p className="mt-1 text-xs text-zinc-500">{service.desc}</p>
          </div>
          <button
            onClick={onClose}
            className="rounded-lg p-1.5 text-zinc-500 hover:bg-zinc-100 dark:hover:bg-zinc-800"
            aria-label="Close drawer"
          >
            <X className="h-5 w-5" />
          </button>
        </div>

        <div className="grid grid-cols-4 gap-2 border-b border-zinc-200 px-5 py-3 text-xs dark:border-zinc-800">
          <div className="rounded-lg bg-zinc-100 p-2 dark:bg-zinc-900">
            <div className="text-zinc-500">Port</div>
            <div className="font-semibold tabular-nums">{service.port ?? '—'}</div>
          </div>
          <div className="rounded-lg bg-zinc-100 p-2 dark:bg-zinc-900">
            <div className="text-zinc-500">CPU</div>
            <div className="font-semibold tabular-nums">{(service.cpu_percent ?? 0).toFixed(1)}%</div>
          </div>
          <div className="rounded-lg bg-zinc-100 p-2 dark:bg-zinc-900">
            <div className="text-zinc-500">Memory</div>
            <div className="font-semibold tabular-nums">{fmtBytes(service.memory)}</div>
          </div>
          <div className="rounded-lg bg-zinc-100 p-2 dark:bg-zinc-900">
            <div className="text-zinc-500">Uptime</div>
            <div className="font-semibold tabular-nums">{fmtUptime(service.uptime_s)}</div>
          </div>
        </div>

        <div className="flex flex-wrap items-center gap-2 border-b border-zinc-200 px-5 py-3 dark:border-zinc-800">
          <button
            disabled={busy}
            onClick={() => runAction('start')}
            className="inline-flex items-center gap-1.5 rounded-xl bg-emerald-600 px-3 py-1.5 text-xs font-semibold text-white hover:bg-emerald-500 disabled:opacity-50"
          >
            <Play className="h-3.5 w-3.5" /> Start
          </button>
          <button
            disabled={busy}
            onClick={() => (isProtected ? setConfirmAction('restart') : runAction('restart'))}
            className="inline-flex items-center gap-1.5 rounded-xl bg-amber-600 px-3 py-1.5 text-xs font-semibold text-white hover:bg-amber-500 disabled:opacity-50"
          >
            <RefreshCw className="h-3.5 w-3.5" /> Restart
          </button>
          <button
            disabled={busy || isProtected}
            onClick={() => setConfirmAction('stop')}
            title={isProtected ? 'Protected unit: stop blocked to prevent self-lockout' : 'Stop service'}
            className="inline-flex items-center gap-1.5 rounded-xl bg-red-600 px-3 py-1.5 text-xs font-semibold text-white hover:bg-red-500 disabled:cursor-not-allowed disabled:opacity-40"
          >
            <Square className="h-3.5 w-3.5" /> Stop
          </button>
          {isProtected && (
            <span className="inline-flex items-center gap-1 rounded-full bg-amber-500/15 px-2.5 py-1 text-[11px] font-medium text-amber-600 dark:text-amber-400">
              <ShieldAlert className="h-3 w-3" /> Protected (no stop)
            </span>
          )}
        </div>

        <div className="flex min-h-0 flex-1 flex-col p-5">
          <div className="mb-2 flex items-center justify-between">
            <div className="flex items-center gap-1.5 text-xs font-semibold text-zinc-700 dark:text-zinc-300">
              <Terminal className="h-4 w-4 text-emerald-500" />
              journalctl logs (last 120 lines)
            </div>
            <button
              onClick={loadLogs}
              disabled={loadingLogs}
              className="rounded-lg border border-zinc-300 px-2.5 py-1 text-xs font-medium hover:bg-zinc-100 disabled:opacity-50 dark:border-zinc-700 dark:hover:bg-zinc-800"
            >
              {loadingLogs ? 'Loading…' : 'Refresh Logs'}
            </button>
          </div>

          {!getStoredToken() ? (
            <div className="flex flex-1 flex-col items-center justify-center rounded-xl border border-dashed border-zinc-300 p-6 text-center dark:border-zinc-800">
              <p className="text-sm text-zinc-500">Bearer token required to view logs and control services.</p>
              <button
                onClick={onRequestToken}
                className="mt-3 rounded-xl bg-emerald-600 px-4 py-2 text-xs font-semibold text-white hover:bg-emerald-500"
              >
                Set API Token
              </button>
            </div>
          ) : logErr ? (
            <div className="rounded-xl border border-red-500/30 bg-red-500/10 p-4 text-xs text-red-500">
              {logErr}
            </div>
          ) : (
            <pre className="flex-1 overflow-auto rounded-xl border border-zinc-200 bg-zinc-950 p-3 font-mono text-[11px] leading-relaxed text-zinc-200 dark:border-zinc-800">
              {logs || (loadingLogs ? 'Loading journalctl output…' : 'Click "Refresh Logs" to fetch logs.')}
            </pre>
          )}
        </div>
      </aside>

      <ConfirmModal
        open={confirmAction !== null}
        title={`${confirmAction === 'stop' ? 'Stop' : 'Restart'} ${service.name}?`}
        description={`This will run systemctl ${confirmAction} ${service.unit} on homelab.`}
        confirmLabel={confirmAction === 'stop' ? 'Stop Unit' : 'Restart Unit'}
        danger={confirmAction === 'stop'}
        busy={busy}
        onCancel={() => setConfirmAction(null)}
        onConfirm={() => confirmAction && runAction(confirmAction)}
      />
    </>
  );
}
