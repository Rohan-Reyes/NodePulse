import assert from 'node:assert/strict';
import { test } from 'node:test';
import { clampLines, requireConfirm, validateServiceControl } from './validation.js';

test('blocks stopping protected units', () => {
  for (const unit of ['ssh', 'sshd', 'tailscaled', 'nginx', 'pi-hub-status', 'networking', 'systemd-networkd']) {
    const r = validateServiceControl(unit, 'stop');
    assert.equal(r.ok, false, `Expected stop on ${unit} to be blocked`);
  }
});

test('allows restarting non-stop-blocked and protected units', () => {
  assert.equal(validateServiceControl('iperf3', 'stop').ok, true);
  assert.equal(validateServiceControl('nginx', 'restart').ok, true);
  assert.equal(validateServiceControl('pi-hub-status', 'restart').ok, true);
});

test('rejects invalid unit names', () => {
  assert.equal(validateServiceControl('ssh; rm -rf /', 'restart').ok, false);
  assert.equal(validateServiceControl('../etc/passwd', 'start').ok, false);
});

test('clamps log lines to 1..500', () => {
  assert.equal(clampLines(undefined), 100);
  assert.equal(clampLines(0), 1);
  assert.equal(clampLines(9999), 500);
  assert.equal(clampLines(42.9), 42);
});

test('requires explicit confirm: true on Cloudflare writes', () => {
  assert.equal(requireConfirm(undefined, 'cf_upsert_dns_record').ok, false);
  assert.equal(requireConfirm(false, 'cf_upsert_dns_record').ok, false);
  assert.equal(requireConfirm(true, 'cf_upsert_dns_record').ok, true);
});
