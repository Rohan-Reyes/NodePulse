import { useEffect, useState } from 'react';
import {
  Activity,
  ChevronLeft,
  ChevronRight,
  Gauge,
  Grid3X3,
  KeyRound,
  Layers,
  LayoutDashboard,
  Moon,
  RefreshCw,
  Search,
  Sun,
  X,
} from 'lucide-react';
import {
  fetchMeta,
  getStoredToken,
  setLanAlarm,
  setPiHoleBlocking,
  setStoredToken,
  systemPower,
  testLanAlarm,
} from './api/hubClient';
import { useHubStream } from './hooks/useHubStream';
import { serviceKey, usePins } from './hooks/usePins';
import type { HubMeta, RouteMode, ServiceItem, ViewId } from './types';
import { CommandPalette } from './components/CommandPalette';
import { ServiceDrawer } from './components/ServiceDrawer';
import { ConfirmModal } from './components/ConfirmModal';
import { OverviewView } from './views/OverviewView';
import { WebAppsView } from './views/WebAppsView';
import { ServicesView } from './views/ServicesView';
import { TelemetryView } from './views/TelemetryView';
import { Hyper120SpeedtestView } from './views/Hyper120SpeedtestView';

const NAV_ITEMS: Array<{ id: ViewId; label: string; icon: typeof LayoutDashboard }> = [
  { id: 'overview', label: 'Overview', icon: LayoutDashboard },
  { id: 'webapps', label: 'Web Apps', icon: Grid3X3 },
  { id: 'services', label: 'Services', icon: Layers },
  { id: 'telemetry', label: 'Telemetry', icon: Activity },
  { id: 'hyper120', label: 'Hyper120', icon: Gauge },
];

export default function App() {
  const { snapshot, mode, error, cpuSeries, memSeries, tempSeries, rxSeries, refresh } = useHubStream();
  const [view, setView] = useState<ViewId>('overview');
  const [routeMode, setRouteMode] = useState<RouteMode>('auto');
  const [collapsed, setCollapsed] = useState(false);
  const [dark, setDark] = useState(true);
  const [paletteOpen, setPaletteOpen] = useState(false);
  const [selectedService, setSelectedService] = useState<ServiceItem | null>(null);
  const [meta, setMeta] = useState<HubMeta | null>(null);
  const [toastMsg, setToastMsg] = useState<string | null>(null);
  const [busyAlarm, setBusyAlarm] = useState(false);
  const [busyPihole, setBusyPihole] = useState(false);
  const [powerModal, setPowerModal] = useState<'reboot' | 'shutdown' | null>(null);
  const [powerPicker, setPowerPicker] = useState(false);
  const [tokenModal, setTokenModal] = useState(false);
  const [tokenDraft, setTokenDraft] = useState('');

  const { pins, togglePin } = usePins();
  // Follow live updates while the drawer is open.
  const drawerService = selectedService
    ? snapshot?.services.find((s) => serviceKey(s) === serviceKey(selectedService)) ?? selectedService
    : null;

  const toast = (msg: string) => {
    setToastMsg(msg);
    window.setTimeout(() => setToastMsg((cur) => (cur === msg ? null : cur)), 3200);
  };

  useEffect(() => {
    document.documentElement.classList.toggle('dark', dark);
  }, [dark]);

  useEffect(() => {
    fetchMeta().then(setMeta).catch(() => {});
  }, []);

  useEffect(() => {
    const onKey = (e: KeyboardEvent) => {
      const target = e.target as HTMLElement | null;
      const typing = target && /INPUT|TEXTAREA|SELECT/.test(target.tagName);
      if ((e.ctrlKey || e.metaKey) && e.key.toLowerCase() === 'k') {
        e.preventDefault();
        setPaletteOpen((v) => !v);
      } else if (e.key === '/' && !typing && !paletteOpen) {
        e.preventDefault();
        setPaletteOpen(true);
      } else if (e.key === 'Escape') {
        setPaletteOpen(false);
        setPowerPicker(false);
      }
    };
    window.addEventListener('keydown', onKey);
    return () => window.removeEventListener('keydown', onKey);
  }, [paletteOpen]);

  const handleToggleAlarm = async () => {
    const next = snapshot?.lan_alarm?.enabled === false;
    setBusyAlarm(true);
    try {
      const d = await setLanAlarm(next);
      toast(`Alarm turned ${d.enabled ? 'ON' : 'OFF'}`);
      refresh();
    } catch (e) {
      toast(`Alarm error: ${e instanceof Error ? e.message : 'failed'}`);
    } finally {
      setBusyAlarm(false);
    }
  };

  const handleTestAlarm = async () => {
    try {
      await testLanAlarm();
      toast('Test alarm played on the server speaker');
    } catch (e) {
      toast(`Alarm test failed: ${e instanceof Error ? e.message : 'failed'}`);
    }
  };

  const handleTogglePihole = async () => {
    const enabled = snapshot?.extras?.pihole?.blocking === 'enabled';
    setBusyPihole(true);
    try {
      await setPiHoleBlocking(!enabled, enabled ? 300 : null);
      toast(enabled ? 'Pi-hole paused for 5 minutes' : 'Pi-hole blocking resumed');
      refresh();
    } catch (e) {
      toast(`Pi-hole error: ${e instanceof Error ? e.message : 'failed'}`);
    } finally {
      setBusyPihole(false);
    }
  };

  const handlePower = async () => {
    if (!powerModal) return;
    if (!getStoredToken()) {
      setPowerModal(null);
      setTokenDraft('');
      setTokenModal(true);
      return;
    }
    try {
      await systemPower(powerModal);
      toast(`System ${powerModal} scheduled`);
    } catch (e) {
      toast(`Power error: ${e instanceof Error ? e.message : 'failed'}`);
    } finally {
      setPowerModal(null);
    }
  };

  const stopBlocked = meta?.stop_blocked || [
    'ssh',
    'sshd',
    'tailscaled',
    'nginx',
    'pi-hub-status',
    'networking',
    'systemd-networkd',
  ];

  return (
    <div className="min-h-screen bg-zinc-50 text-zinc-900 dark:bg-zinc-950 dark:text-zinc-100">
      <div className="flex min-h-screen">
        {/* Desktop Collapsible Left Rail */}
        <aside
          className={`sticky top-0 hidden h-screen shrink-0 flex-col border-r border-zinc-200 bg-white transition-all md:flex dark:border-zinc-800 dark:bg-zinc-900/70 ${
            collapsed ? 'w-16' : 'w-60'
          }`}
        >
          <div className="flex h-14 items-center justify-between border-b border-zinc-200 px-3 dark:border-zinc-800">
            {!collapsed && (
              <div className="min-w-0 px-1">
                <div className="truncate text-sm font-bold">NodePulse</div>
                <div className="truncate text-[11px] text-zinc-500">homelab · :80</div>
              </div>
            )}
            <button
              onClick={() => setCollapsed((c) => !c)}
              className="rounded-lg p-1.5 text-zinc-500 hover:bg-zinc-100 dark:hover:bg-zinc-800"
              aria-label="Toggle sidebar"
            >
              {collapsed ? <ChevronRight className="h-4 w-4" /> : <ChevronLeft className="h-4 w-4" />}
            </button>
          </div>

          <nav className="flex-1 space-y-1 p-2">
            {NAV_ITEMS.map((item) => {
              const Icon = item.icon;
              const active = view === item.id;
              return (
                <button
                  key={item.id}
                  onClick={() => setView(item.id)}
                  className={`flex w-full items-center gap-3 rounded-xl px-3 py-2.5 text-sm font-medium transition ${
                    active
                      ? 'bg-emerald-500/15 text-emerald-700 dark:text-emerald-300'
                      : 'text-zinc-600 hover:bg-zinc-100 dark:text-zinc-400 dark:hover:bg-zinc-800/70'
                  }`}
                  title={item.label}
                >
                  <Icon className="h-4 w-4 shrink-0" />
                  {!collapsed && <span className="truncate">{item.label}</span>}
                </button>
              );
            })}
          </nav>

          <div className="border-t border-zinc-200 p-3 text-xs dark:border-zinc-800">
            <div className="flex items-center gap-2 text-zinc-500">
              <span
                className={`h-2 w-2 rounded-full ${
                  mode === 'sse' ? 'bg-emerald-500' : mode === 'polling' ? 'bg-amber-500' : 'bg-zinc-400'
                }`}
              />
              {!collapsed && <span>{mode === 'sse' ? 'Live SSE (2s)' : mode === 'polling' ? 'Polling (3s)' : 'Connecting…'}</span>}
            </div>
          </div>
        </aside>

        {/* Main Column */}
        <div className="flex min-w-0 flex-1 flex-col pb-20 md:pb-6">
          {/* Compact Top Bar */}
          <header className="sticky top-0 z-30 flex h-14 items-center justify-between gap-3 border-b border-zinc-200 bg-white/85 px-4 backdrop-blur-md dark:border-zinc-800 dark:bg-zinc-950/85">
            <button
              onClick={() => setPaletteOpen(true)}
              className="flex w-full max-w-sm items-center gap-2 rounded-xl border border-zinc-200 bg-zinc-50 px-3 py-1.5 text-left text-xs text-zinc-500 hover:border-zinc-300 dark:border-zinc-800 dark:bg-zinc-900 dark:hover:border-zinc-700"
            >
              <Search className="h-3.5 w-3.5" />
              <span className="flex-1 truncate">Search apps, services, actions…</span>
              <kbd className="hidden rounded border border-zinc-300 px-1.5 py-0.5 text-[10px] sm:inline dark:border-zinc-700">
                Ctrl+K
              </kbd>
            </button>

            <div className="flex items-center gap-1.5">
              <button
                onClick={() => {
                  setTokenDraft(getStoredToken());
                  setTokenModal(true);
                }}
                className={`inline-flex items-center gap-1.5 rounded-xl border px-2.5 py-1.5 text-xs font-medium transition ${
                  getStoredToken()
                    ? 'border-emerald-500/30 bg-emerald-500/10 text-emerald-600 dark:text-emerald-400'
                    : 'border-zinc-200 text-zinc-600 hover:bg-zinc-100 dark:border-zinc-800 dark:text-zinc-400 dark:hover:bg-zinc-800'
                }`}
                title="Configure Bearer token for v2 controls and logs"
              >
                <KeyRound className="h-3.5 w-3.5" />
                <span className="hidden sm:inline">{getStoredToken() ? 'Auth Set' : 'Token'}</span>
              </button>
              <button
                onClick={refresh}
                className="rounded-xl border border-zinc-200 p-1.5 text-zinc-600 hover:bg-zinc-100 dark:border-zinc-800 dark:text-zinc-400 dark:hover:bg-zinc-800"
                aria-label="Refresh"
              >
                <RefreshCw className="h-4 w-4" />
              </button>
              <button
                onClick={() => setDark((d) => !d)}
                className="rounded-xl border border-zinc-200 p-1.5 text-zinc-600 hover:bg-zinc-100 dark:border-zinc-800 dark:text-zinc-400 dark:hover:bg-zinc-800"
                aria-label="Toggle theme"
              >
                {dark ? <Sun className="h-4 w-4" /> : <Moon className="h-4 w-4" />}
              </button>
            </div>
          </header>

          {/* View Content */}
          <main className="mx-auto w-full max-w-7xl flex-1 p-4 sm:p-6">
            {error && !snapshot && (
              <div className="mb-4 rounded-xl border border-red-500/30 bg-red-500/10 p-3 text-sm text-red-500">
                {error}
              </div>
            )}

            {!snapshot ? (
              <div className="flex h-64 items-center justify-center text-sm text-zinc-500">
                Connecting to NodePulse…
              </div>
            ) : (
              <>
                {view === 'overview' && (
                  <OverviewView
                    snapshot={snapshot}
                    cpuSeries={cpuSeries}
                    memSeries={memSeries}
                    tempSeries={tempSeries}
                    rxSeries={rxSeries}
                    busyAlarm={busyAlarm}
                    busyPihole={busyPihole}
                    onToggleAlarm={handleToggleAlarm}
                    onTestAlarm={handleTestAlarm}
                    onTogglePihole={handleTogglePihole}
                    onOpenReboot={() => setPowerPicker(true)}
                    pins={pins}
                    onTogglePin={togglePin}
                    onSelectService={setSelectedService}
                  />
                )}
                {view === 'webapps' && (
                  <WebAppsView
                    services={snapshot.services}
                    routeMode={routeMode}
                    onRouteModeChange={setRouteMode}
                  />
                )}
                {view === 'services' && (
                  <ServicesView
                    services={snapshot.services}
                    pins={pins}
                    onTogglePin={togglePin}
                    onSelectService={setSelectedService}
                  />
                )}
                {view === 'telemetry' && <TelemetryView snapshot={snapshot} />}
                {view === 'hyper120' && <Hyper120SpeedtestView />}
              </>
            )}
          </main>
        </div>
      </div>

      {/* Mobile Sticky Bottom Nav */}
      <nav className="fixed inset-x-0 bottom-0 z-30 flex items-center justify-around border-t border-zinc-200 bg-white/95 px-2 py-1.5 backdrop-blur-md md:hidden dark:border-zinc-800 dark:bg-zinc-950/95">
        {NAV_ITEMS.map((item) => {
          const Icon = item.icon;
          const active = view === item.id;
          return (
            <button
              key={item.id}
              onClick={() => setView(item.id)}
              className={`flex flex-col items-center gap-0.5 rounded-xl px-2.5 py-1 text-[10px] font-medium ${
                active ? 'text-emerald-600 dark:text-emerald-400' : 'text-zinc-500'
              }`}
            >
              <Icon className="h-4 w-4" />
              <span>{item.label}</span>
            </button>
          );
        })}
      </nav>

      {/* Command Palette */}
      <CommandPalette
        open={paletteOpen}
        onClose={() => setPaletteOpen(false)}
        services={snapshot?.services || []}
        routeMode={routeMode}
        onSelectView={setView}
        onSelectService={(s) => setSelectedService(s)}
        onTestAlarm={handleTestAlarm}
        onToggleAlarm={handleToggleAlarm}
      />

      {/* Service Slide-Over Drawer */}
      <ServiceDrawer
        service={drawerService}
        routeMode={routeMode}
        pinned={drawerService ? pins.includes(serviceKey(drawerService)) : false}
        onTogglePin={togglePin}
        stopBlocked={stopBlocked}
        onClose={() => setSelectedService(null)}
        onRefresh={refresh}
        onToast={toast}
        onRequestToken={() => {
          setTokenDraft(getStoredToken());
          setTokenModal(true);
        }}
      />

      {/* Power Picker Modal */}
      {powerPicker && (
        <div
          className="fixed inset-0 z-50 flex items-center justify-center bg-black/60 p-4 backdrop-blur-xs"
          onClick={() => setPowerPicker(false)}
        >
          <div
            className="w-full max-w-sm rounded-2xl border border-zinc-200 bg-white p-5 shadow-2xl dark:border-zinc-800 dark:bg-zinc-900"
            onClick={(e) => e.stopPropagation()}
          >
            <div className="flex items-center justify-between">
              <h3 className="text-base font-semibold">Host Power Actions</h3>
              <button onClick={() => setPowerPicker(false)} className="rounded-lg p-1 text-zinc-500 hover:bg-zinc-800">
                <X className="h-4 w-4" />
              </button>
            </div>
            <p className="mt-1 text-xs text-zinc-500">Requires Bearer token and confirmation header.</p>
            <div className="mt-4 flex flex-col gap-2">
              <button
                onClick={() => {
                  setPowerPicker(false);
                  setPowerModal('reboot');
                }}
                className="rounded-xl bg-amber-600 px-4 py-2.5 text-sm font-semibold text-white hover:bg-amber-500"
              >
                Reboot M700
              </button>
              <button
                onClick={() => {
                  setPowerPicker(false);
                  setPowerModal('shutdown');
                }}
                className="rounded-xl bg-red-600 px-4 py-2.5 text-sm font-semibold text-white hover:bg-red-500"
              >
                Shutdown M700
              </button>
            </div>
          </div>
        </div>
      )}

      <ConfirmModal
        open={powerModal !== null}
        title={`Confirm host ${powerModal}?`}
        description={`This sends POST /hub-api/v2/system/${powerModal} with X-Confirm-Action: ${powerModal}.`}
        confirmLabel={powerModal === 'reboot' ? 'Reboot Now' : 'Shutdown Now'}
        danger={powerModal === 'shutdown'}
        onCancel={() => setPowerModal(null)}
        onConfirm={handlePower}
      />

      {/* Token Modal */}
      {tokenModal && (
        <div
          className="fixed inset-0 z-50 flex items-center justify-center bg-black/60 p-4 backdrop-blur-xs"
          onClick={() => setTokenModal(false)}
        >
          <div
            className="w-full max-w-md rounded-2xl border border-zinc-200 bg-white p-5 shadow-2xl dark:border-zinc-800 dark:bg-zinc-900"
            onClick={(e) => e.stopPropagation()}
          >
            <h3 className="text-base font-semibold">NodePulse API Bearer Token</h3>
            <p className="mt-1 text-xs text-zinc-500">
              Stored locally in your browser&apos;s localStorage only. Never bundled in code.
            </p>
            <input
              type="password"
              value={tokenDraft}
              onChange={(e) => setTokenDraft(e.target.value)}
              placeholder="Paste HUB_API_TOKEN from /etc/pi-hub-status.env"
              className="mt-3 w-full rounded-xl border border-zinc-300 bg-zinc-50 px-3 py-2 font-mono text-xs focus:border-emerald-500 focus:outline-none dark:border-zinc-700 dark:bg-zinc-950"
            />
            <div className="mt-4 flex justify-end gap-2">
              <button
                onClick={() => {
                  setStoredToken('');
                  setTokenModal(false);
                  toast('API token cleared');
                }}
                className="rounded-xl border border-zinc-300 px-3 py-1.5 text-xs font-medium dark:border-zinc-700"
              >
                Clear
              </button>
              <button
                onClick={() => {
                  setStoredToken(tokenDraft);
                  setTokenModal(false);
                  toast('API token saved locally');
                }}
                className="rounded-xl bg-emerald-600 px-4 py-1.5 text-xs font-semibold text-white hover:bg-emerald-500"
              >
                Save Token
              </button>
            </div>
          </div>
        </div>
      )}

      {/* Toast */}
      {toastMsg && (
        <div className="fixed bottom-16 left-1/2 z-50 -translate-x-1/2 rounded-full border border-zinc-700 bg-zinc-900 px-4 py-2 text-xs font-medium text-white shadow-xl md:bottom-5">
          {toastMsg}
        </div>
      )}
    </div>
  );
}
