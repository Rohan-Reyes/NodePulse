import { Star } from 'lucide-react';
import type { ReactNode } from 'react';
import type { ServiceItem } from '../types';

export const CARD =
  'rounded-2xl border border-zinc-200 bg-white p-4 shadow-xs dark:border-zinc-800 dark:bg-zinc-900/70';

export const SEARCH_INPUT =
  'w-full rounded-xl border border-zinc-200 bg-white py-2 pr-3 pl-9 text-xs text-zinc-900 placeholder:text-zinc-400 focus:border-emerald-500 focus:outline-none dark:border-zinc-800 dark:bg-zinc-900 dark:text-zinc-100';

export const chipClass = (on: boolean) =>
  `rounded-full border px-3 py-1 text-xs font-semibold transition ${
    on
      ? 'border-emerald-500 bg-emerald-500/15 text-emerald-700 dark:text-emerald-300'
      : 'border-zinc-200 bg-white text-zinc-600 hover:bg-zinc-100 dark:border-zinc-800 dark:bg-zinc-900 dark:text-zinc-400'
  }`;

/** Standby means stopped on purpose (TV off), so it is neutral and never an error. */
export const statusDot = (s: ServiceItem) =>
  s.active === 'active' ? 'bg-emerald-500' : s.standby ? 'bg-zinc-400' : 'bg-red-500';

export function Segmented<T extends string>({
  options,
  value,
  onChange,
}: {
  options: ReadonlyArray<{ id: T; label: ReactNode }>;
  value: T;
  onChange: (v: T) => void;
}) {
  return (
    <div className="inline-flex self-start rounded-xl border border-zinc-200 bg-zinc-100 p-1 dark:border-zinc-800 dark:bg-zinc-900">
      {options.map((o) => (
        <button
          key={o.id}
          onClick={() => onChange(o.id)}
          aria-pressed={value === o.id}
          className={`rounded-lg px-3 py-1.5 text-xs font-semibold transition ${
            value === o.id
              ? 'bg-white text-zinc-900 shadow-xs dark:bg-zinc-800 dark:text-zinc-100'
              : 'text-zinc-500 hover:text-zinc-900 dark:hover:text-zinc-200'
          }`}
        >
          {o.label}
        </button>
      ))}
    </div>
  );
}

export function PinButton({ pinned, onClick }: { pinned: boolean; onClick: () => void }) {
  const label = pinned ? 'Unpin from Overview' : 'Pin to Overview';
  return (
    <button
      onClick={onClick}
      title={label}
      aria-label={label}
      aria-pressed={pinned}
      className={`shrink-0 rounded-lg p-1.5 hover:bg-zinc-100 dark:hover:bg-zinc-800 ${
        pinned ? 'text-amber-500' : 'text-zinc-400'
      }`}
    >
      <Star className="h-4 w-4" fill={pinned ? 'currentColor' : 'none'} />
    </button>
  );
}
