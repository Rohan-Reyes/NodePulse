import { useState } from 'react';
import { LineChart } from 'lucide-react';
import { fmtNum } from '../types';
import { Sparkline } from './Sparkline';
import { CARD } from './ui';

export interface TrendPoint {
  t: number;
  v: number;
}

export function TrendCard({ label, unit, color, points }: { label: string; unit: string; color: string; points: TrendPoint[] }) {
  const [hover, setHover] = useState<number | null>(null);
  const vals = points.map((p) => p.v);
  const hovered = hover != null ? points[hover] : undefined;
  const shown = hovered ?? points[points.length - 1];
  const stats: Array<[string, number | null]> = [
    ['Min', vals.length ? Math.min(...vals) : null],
    ['Avg', vals.length ? vals.reduce((a, b) => a + b, 0) / vals.length : null],
    ['Max', vals.length ? Math.max(...vals) : null],
  ];
  const withUnit = (n: number | null | undefined) => (n == null ? '—' : `${fmtNum(n)}${unit}`);

  return (
    <div className={CARD}>
      <div className="flex items-center justify-between text-xs font-medium text-zinc-500">
        <span className="flex items-center gap-1.5">
          <LineChart className="h-3.5 w-3.5" style={{ color }} /> {label}
        </span>
        <span>{hovered ? new Date(hovered.t).toLocaleTimeString([], { hour: '2-digit', minute: '2-digit' }) : 'Current'}</span>
      </div>
      <div className="mt-1 text-2xl font-bold tabular-nums text-zinc-900 dark:text-zinc-100">{withUnit(shown?.v)}</div>
      <div
        className="relative mt-2"
        onMouseMove={(e) => {
          if (points.length < 2) return;
          const box = e.currentTarget.getBoundingClientRect();
          const ratio = (e.clientX - box.left) / box.width;
          setHover(Math.max(0, Math.min(points.length - 1, Math.round(ratio * (points.length - 1)))));
        }}
        onMouseLeave={() => setHover(null)}
      >
        <Sparkline data={vals} color={color} height={64} />
        {hover != null && points.length > 1 && (
          <div
            className="pointer-events-none absolute inset-y-0 w-px bg-zinc-400"
            style={{ left: `${(hover / (points.length - 1)) * 100}%` }}
          />
        )}
      </div>
      <div className="mt-2 grid grid-cols-3 gap-2 text-xs">
        {stats.map(([name, n]) => (
          <div key={name}>
            <div className="text-[10px] uppercase tracking-wide text-zinc-500">{name}</div>
            <div className="font-semibold tabular-nums text-zinc-900 dark:text-zinc-100">{withUnit(n)}</div>
          </div>
        ))}
      </div>
    </div>
  );
}
