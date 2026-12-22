import { useEffect, useState } from 'react';
import { fetchActivity } from '../api/hubClient';
import type { ActivityResponse } from '../types';

export function useActivity(enabled = true) {
  const [activity, setActivity] = useState<ActivityResponse | null>(null);
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    if (!enabled) return;
    let alive = true;
    const load = () =>
      fetchActivity()
        .then((d) => {
          if (!alive) return;
          setActivity(d);
          setError(null);
        })
        .catch((e) => alive && setError(e instanceof Error ? e.message : 'Failed to load activity'));
    load();
    const id = window.setInterval(load, 5000);
    return () => {
      alive = false;
      clearInterval(id);
    };
  }, [enabled]);

  return { activity, error };
}
