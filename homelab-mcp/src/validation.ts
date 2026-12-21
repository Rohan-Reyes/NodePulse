export const STOP_BLOCKED_UNITS = new Set([
  'ssh',
  'sshd',
  'tailscaled',
  'nginx',
  'pi-hub-status',
  'networking',
  'systemd-networkd',
]);

export const UNIT_RE = /^[a-zA-Z0-9._-]+$/;

export function validateServiceControl(
  unit: string,
  action: 'start' | 'stop' | 'restart'
): { ok: true } | { ok: false; reason: string } {
  if (!unit || !UNIT_RE.test(unit)) {
    return { ok: false, reason: `Invalid unit name '${unit}'` };
  }
  if (action === 'stop' && STOP_BLOCKED_UNITS.has(unit)) {
    return {
      ok: false,
      reason: `Refusing to stop protected unit '${unit}' to prevent self-lockout.`,
    };
  }
  return { ok: true };
}

export function clampLines(lines: number | undefined): number {
  const n = Number.isFinite(lines) ? Math.floor(lines as number) : 100;
  return Math.max(1, Math.min(500, n));
}

export function requireConfirm(confirm: boolean | undefined, opName: string): { ok: true } | { ok: false; reason: string } {
  if (confirm !== true) {
    return { ok: false, reason: `${opName} requires explicit confirm: true parameter.` };
  }
  return { ok: true };
}
