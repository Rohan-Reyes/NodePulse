import { useEffect, useState } from 'react';
import type { ServiceItem } from '../types';

const PINS_KEY = 'm700_hub_pinned_services';

/** Several services can share one unit (for example "docker"), so the name is part of the key. */
export const serviceKey = (s: ServiceItem) => `${s.unit}|${s.name}`;

function readPins(): string[] {
  try {
    const v = JSON.parse(localStorage.getItem(PINS_KEY) || '[]');
    return Array.isArray(v) ? v.filter((x): x is string => typeof x === 'string') : [];
  } catch {
    return [];
  }
}

export function usePins() {
  const [pins, setPins] = useState<string[]>(readPins);

  useEffect(() => {
    try {
      localStorage.setItem(PINS_KEY, JSON.stringify(pins));
    } catch {
      // ignore storage errors
    }
  }, [pins]);

  const togglePin = (s: ServiceItem) => {
    const k = serviceKey(s);
    setPins((cur) => (cur.includes(k) ? cur.filter((x) => x !== k) : [...cur, k]));
  };

  return { pins, togglePin };
}
