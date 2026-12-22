import { useEffect, useRef, useState } from 'react';
import { Check, Copy, ExternalLink, Play, RefreshCw, ShieldAlert, Square, Terminal, X } from 'lucide-react';
import { controlService, fetchServiceLogs, getStoredToken } from '../api/hubClient';
import { fmtBytes, fmtPct, fmtUptime, resolveAppUrl, type RouteMode, type ServiceItem } from '../types';
import { copyText } from '../copyText';
import { PinButton, Segmented, statusDot } from './ui';
import { ConfirmModal } from './ConfirmModal';

interface ServiceDrawerProps {
  service: ServiceItem | null;
  routeMode: RouteMode;
  pinned: boolean;
  onTogglePin: (s: ServiceItem) => void;
  stopBlocked: string[];
  onClose: () => void;
  onRefresh: () => void;
  onToast: (msg: string) => void;
  onRequestToken: () => void;
}

type LineCount = '100' | '300' | '500';
const LINE_OPTIONS = (['100', '300', '500'] as const).map((n) => ({ id: n, label: n }));
const LINK =
  'inline-flex items-center gap-1.5 rounded-lg border border-zinc-300 px-2.5 py-1.5 font-semibold text-zinc-800 hover:bg-zinc-100 dark:border-zinc-700 dark:text-zinc-200 dark:hover:bg-zinc-800';

export function ServiceDrawer({
  service,
  routeMode,
  pinned,
  onTogglePin,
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

  const [lines, setLines] = useState<LineCount>('100');
  const [filter, setFilter] = useState('');
  const [copied, setCopied] = useState(false);
  // Only the newest request may update the panel.
  const request = useRef(0);

  const loadLogs = async () => {
    if (!service) return;
    const id = ++request.current;
    setLoadingLogs(true);
    setLogErr(null);
    try {
      const res = await fetchServiceLogs(service.unit, Number(lines));
      if (id === request.current) setLogs(res.output || '(no log output)');
    } catch (e) {
      if (id === request.current) setLogErr(e instanceof Error ? e.message : 'Failed to load logs');
    } finally {
      if (id === request.current) setLoadingLogs(false);
    }
  };

  useEffect(() => {
    setFilter('');
  }, [service?.unit]);

  useEffect(() => {
    request.current++;
    setLoadingLogs(false);
    if (service) {
      setLogs('');
      setLogErr(null);
      if (getStoredToken()) loadLogs();
    }
  }, [service?.unit, lines]);

  if (!service) return null;

  const isProtected = stopBlocked.includes(service.unit);
  const needle = filter.trim().toLowerCase();
  const visibleLogs = needle
    ? logs.split('\n').filter((l) => l.toLowerCase().includes(needle)).join('\n')
    : logs;
  const openUrl = service.link ? resolveAppUrl(service.link, routeMode) : null;
  const publicUrl = service.link?.public;

  const stats: Array<[string, string]> = [
    ['PID', service.pid ? String(service.pid) : '—'],
    [
      'Port',
      service.port == null
        ? '—'
        : `${service.port}${service.port_open == null ? '' : service.port_open ? ' · open' : ' · closed'}`,
    ],
    ['CPU', fmtPct(service.cpu_percent)],
    ['Memory', fmtBytes(service.memory)],
    ['Uptime', fmtUptime(service.uptime_s)],
    ['Restarts', service.restarts != null ? String(service.restarts) : '—'],
    ['Availability', fmtPct(service.availability)],
    ['State', service.standby ? 'standby' : service.active || '—'],
  ];

  const copyLogs = async () => {
    if (await copyText(visibleLogs)) {
      setCopied(true);
      window.setTimeout(() => setCopied(false), 1500);
    } else {
      onToast('Copy failed');
    }
  };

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
              <span className={`h-2.5 w-2.5 shrink-0 rounded-full ${statusDot(service)}`} />
              <h2 className="truncate text-lg font-semibold text-zinc-900 dark:text-zinc-100">
                {service.name}
              </h2>
            </div>
            <p className="mt-1 text-xs text-zinc-500">
              unit: <code className="font-mono text-zinc-700 dark:text-zinc-300">{service.unit}</code> ·{' '}
              {service.group} · {service.standby ? 'standby (TV off)' : `${service.active}/${service.sub}`}
            </p>
            <p className="mt-1 text-xs text-zinc-500">{service.desc}</p>
          </div>
          <div className="ml-auto">
            <PinButton pinned={pinned} onClick={() => onTogglePin(service)} />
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
          {stats.map(([name, value]) => (
            <div key={name} className="rounded-lg bg-zinc-100 p-2 dark:bg-zinc-900">
              <div className="text-zinc-500">{name}</div>
              <div className="truncate font-semibold tabular-nums">{value}</div>
            </div>
          ))}
          {(openUrl || publicUrl) && (
            <div className="col-span-4 flex flex-wrap gap-2">
              {openUrl && openUrl !== '#' && (
                <a href={openUrl} target="_blank" rel="noopener noreferrer" className={LINK}>
                  Open <ExternalLink className="h-3.5 w-3.5" />
                </a>
              )}
              {publicUrl && publicUrl !== openUrl && (
                <a href={publicUrl} target="_blank" rel="noopener noreferrer" className={LINK}>
                  Public link <ExternalLink className="h-3.5 w-3.5" />
                </a>
              )}
            </div>
          )}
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
          <div className="mb-2 flex items-center justify-between gap-2">
            <div className="flex items-center gap-1.5 text-xs font-semibold text-zinc-700 dark:text-zinc-300">
              <Terminal className="h-4 w-4 text-emerald-500" />
              journalctl logs
            </div>
            <div className="flex items-center gap-2">
              <Segmented<LineCount> options={LINE_OPTIONS} value={lines} onChange={setLines} />
              <button
                onClick={loadLogs}
                disabled={loadingLogs}
                className="rounded-lg border border-zinc-300 px-2.5 py-1 text-xs font-medium hover:bg-zinc-100 disabled:opacity-50 dark:border-zinc-700 dark:hover:bg-zinc-800"
              >
                {loadingLogs ? 'Loading…' : 'Refresh Logs'}
              </button>
            </div>
          </div>
          <div className="mb-2 flex items-center gap-2">
            <input
              value={filter}
              onChange={(e) => setFilter(e.target.value)}
              placeholder="Filter in logs…"
              className="min-w-0 flex-1 rounded-lg border border-zinc-300 bg-zinc-50 px-3 py-1.5 text-xs focus:border-emerald-500 focus:outline-none dark:border-zinc-700 dark:bg-zinc-900"
            />
            <button
              onClick={copyLogs}
              disabled={!visibleLogs}
              className="inline-flex items-center gap-1.5 rounded-lg border border-zinc-300 px-2.5 py-1.5 text-xs font-medium hover:bg-zinc-100 disabled:opacity-50 dark:border-zinc-700 dark:hover:bg-zinc-800"
            >
              {copied ? <Check className="h-3.5 w-3.5" /> : <Copy className="h-3.5 w-3.5" />}
              {copied ? 'Copied' : 'Copy'}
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
              {visibleLogs || (logs ? 'No lines match the filter.' : null) || (loadingLogs ? 'Loading journalctl output…' : 'Click "Refresh Logs" to fetch logs.')}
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
