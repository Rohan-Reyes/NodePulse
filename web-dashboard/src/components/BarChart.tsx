import { useState } from 'react';

export interface Bar {
  label: string;
  value: number | null;
}

/** Single-series column chart with a hover readout. Missing values leave a gap. */
export function BarChart({ bars, unit }: { bars: Bar[]; unit: string }) {
  const [hover, setHover] = useState<number | null>(null);
  const max = Math.max(1, ...bars.map((b) => b.value ?? 0));
  const active = hover != null ? bars[hover] : undefined;
  const total = bars.reduce((a, b) => a + (b.value ?? 0), 0);

  return (
    <div>
      <div className="mb-2 flex justify-between text-xs text-zinc-500">
        <span className="tabular-nums">
          {active ? `${active.label}: ${active.value?.toLocaleString() ?? '—'} ${unit}` : `${total.toLocaleString()} ${unit} in range`}
        </span>
        <span className="tabular-nums">peak {max.toLocaleString()}</span>
      </div>
      <div className="flex h-32 items-end gap-0.5 border-b border-zinc-200 dark:border-zinc-800" onMouseLeave={() => setHover(null)}>
        {bars.map((b, i) => (
          <div key={i} className="flex h-full flex-1 items-end" onMouseEnter={() => setHover(i)} title={`${b.label}: ${b.value ?? '—'} ${unit}`}>
            <div
              className={`w-full rounded-t ${hover === i ? 'bg-emerald-400' : 'bg-emerald-500'}`}
              style={{ height: `${((b.value ?? 0) / max) * 100}%` }}
            />
          </div>
        ))}
      </div>
      <div className="mt-1 flex justify-between text-[10px] text-zinc-400">
        <span>{bars[0]?.label}</span>
        <span>{bars[bars.length - 1]?.label}</span>
      </div>
    </div>
  );
}
