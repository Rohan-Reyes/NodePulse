import { useEffect, useRef, useState } from 'react';
import { fetchLanAlarm, fetchSnapshot } from '../api/hubClient';
import type { HubSnapshot } from '../types';

export function useHubStream() {
  const [snapshot, setSnapshot] = useState<HubSnapshot | null>(null);
  const [mode, setMode] = useState<'sse' | 'polling' | 'connecting'>('connecting');
  const [error, setError] = useState<string | null>(null);
  const [cpuSeries, setCpuSeries] = useState<number[]>([]);
  const [memSeries, setMemSeries] = useState<number[]>([]);
  const [tempSeries, setTempSeries] = useState<number[]>([]);
  const [rxSeries, setRxSeries] = useState<number[]>([]);
  const pollRef = useRef<number | null>(null);

  const pushPoint = (s: HubSnapshot) => {
    const sys = s.system;
    if (!sys) return;
    setCpuSeries((prev) => [...prev.slice(-29), sys.cpu_percent ?? 0]);
    setMemSeries((prev) => [...prev.slice(-29), sys.mem_total ? (sys.mem_used / sys.mem_total) * 100 : 0]);
    setTempSeries((prev) => [...prev.slice(-29), sys.temp_c ?? 0]);
    setRxSeries((prev) => [...prev.slice(-29), (sys.net_rx_bps ?? 0) / 1024]);
  };

  const refresh = async () => {
    try {
      const [s, la] = await Promise.all([fetchSnapshot(), fetchLanAlarm().catch(() => undefined)]);
      const merged: HubSnapshot = { ...s, lan_alarm: la ?? s.lan_alarm };
      setSnapshot(merged);
      pushPoint(merged);
      setError(null);
    } catch (e) {
      setError(e instanceof Error ? e.message : 'Connection failed');
    }
  };

  useEffect(() => {
    let es: EventSource | null = null;
    let closed = false;

    const startPolling = () => {
      if (pollRef.current !== null || closed) return;
      setMode('polling');
      refresh();
      pollRef.current = window.setInterval(refresh, 3000);
    };

    try {
      es = new EventSource('/hub-api/v2/stream');
      es.addEventListener('snapshot', (ev) => {
        if (closed) return;
        try {
          const data = JSON.parse((ev as MessageEvent).data) as HubSnapshot;
          setSnapshot(data);
          pushPoint(data);
          setMode('sse');
          setError(null);
          if (pollRef.current !== null) {
            clearInterval(pollRef.current);
            pollRef.current = null;
          }
        } catch {
          // ignore malformed event
        }
      });
      es.onerror = () => {
        if (closed) return;
        setError('SSE disconnected, falling back to polling');
        startPolling();
      };
    } catch {
      startPolling();
    }

    return () => {
      closed = true;
      es?.close();
      if (pollRef.current !== null) clearInterval(pollRef.current);
    };
  }, []);

  return { snapshot, mode, error, cpuSeries, memSeries, tempSeries, rxSeries, refresh };
}
