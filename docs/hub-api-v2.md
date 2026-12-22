# M700 Hub API v2 Contract

Single source of truth for the `:80` React SPA (`/v2/`), the native Android companion app (`android-app/`), and the Homelab + Cloudflare MCP server (`homelab-mcp/`).

- **Host:** Lenovo ThinkCentre M700 (`homelab`)
- **Backend:** `pi-hub-status.service` (`127.0.0.1:8099`, proxied by Nginx on `:80`)
- **Routes preserved (v1):** All `/hub-api/*` v1 endpoints and all `/speedtest/*` routes remain intact and unchanged.

## Authentication & Network Boundary

- **Secret storage:** `HUB_API_TOKEN` is loaded from `/etc/pi-hub-status.env` (`chmod 600`, systemd `EnvironmentFile=-/etc/pi-hub-status.env`). Never commit or embed tokens in client code.
- **Header:** `Authorization: Bearer <HUB_API_TOKEN>` (constant-time verified with `hmac.compare_digest`).
- **Fail-closed:** If `HUB_API_TOKEN` is unset on the server, authenticated endpoints return `503 Service Unavailable`.
- **Network restriction:** Mutating `/hub-api/v2/*` endpoints and `/logs` are restricted in Nginx to LAN (`192.168.100.0/24`) and Tailscale (`100.64.0.0/10`) CIDRs. Public Cloudflare Tunnel traffic cannot invoke write routes.
- **Content-Type:** Mutating `POST` routes require `Content-Type: application/json` (returns `415` otherwise).

## Unit Allowlist & Self-Lockout Protection

- `ALLOWED_UNITS` is derived dynamically from the monitored `SERVICES` list (plus `lan-beep`).
- `STOP_BLOCKED_UNITS` explicitly rejects `stop` with `403 Forbidden`:
  - `ssh`, `sshd`, `tailscaled`, `nginx`, `pi-hub-status`, `networking`, `systemd-networkd`
- Unit names must match `^[a-zA-Z0-9._-]+$`. Invalid or unlisted units return `403 Forbidden`.

## Endpoints

### `GET /hub-api/v2/meta`
Read-only API metadata (no auth required).
```json
{
  "version": "2.0.0",
  "auth_required": true,
  "allowlist": ["aten-production", "..."],
  "stop_blocked": ["networking", "nginx", "pi-hub-status", "ssh", "sshd", "systemd-networkd", "tailscaled"],
  "alert_webhook_configured": false
}
```

### `GET /hub-api/v2/stream`
Server-Sent Events (`text/event-stream`) pushing live snapshots every **2 seconds**.
- Nginx configured with `proxy_buffering off`, `proxy_read_timeout 3600s`, HTTP/1.1 keepalive.
- Event name: `snapshot`
- Payload JSON:
```json
{
  "generated_at": 1797840000.0,
  "system": { "...": "same schema as /hub-api/status" },
  "hardware": { "...": "same schema as /hub-api/status" },
  "extras": { "...": "pihole, lan, etc." },
  "lan_alarm": { "enabled": true, "state": "ok", "carrier": 1, "speed": 1000, "internet": true, "quiet": false, "quiet_start": "22:00", "quiet_end": "07:00" },
  "services": [ { "group": "...", "unit": "...", "name": "...", "active": "active", "sub": "running", "port_open": true, "link": {} } ],
  "deltas": [ { "unit": "...", "name": "...", "prev": "active", "cur": "failed" } ]
}
```

Each service also has `"standby": true` when it is stopped on purpose (TV services while the TV is off). Clients must not count those as faults. A crashed unit (`failed`), or one that has not started 90 seconds after the TV turned on, is never standby. `availability` is `null` for these units.

### `POST /hub-api/v2/services/{unit}/{action}`
- **Auth:** Bearer required (`401` if missing/invalid).
- **`action`:** `start` | `stop` | `restart` (`400` otherwise).
- **Allowlist:** Must be in `ALLOWED_UNITS` (`403` otherwise).
- **Self-lockout:** `stop` on `STOP_BLOCKED_UNITS` returns `403`.
- **Response (`200`):** `{ "ok": true, "unit": "...", "action": "...", "status": { "active": "...", "sub": "...", "pid": 0, "memory": 0, "restarts": 0 } }`
- **Self-restart (`pi-hub-status`):** Returns `202` and triggers restart asynchronously after `0.5s`.

### `GET /hub-api/v2/services/{unit}/logs?lines=100`
- **Auth:** Bearer required (`401` if missing/invalid); LAN + Tailscale only.
- **Allowlist:** Must be in `ALLOWED_UNITS` (`403` otherwise).
- **`lines`:** Integer clamped/validated to `1..500` (default `100`).
- **Response (`200`):** `{ "unit": "...", "lines": 100, "output": "..." }`

### `POST /hub-api/v2/system/{action}`
- **Auth:** Bearer required (`401` if missing/invalid); LAN + Tailscale only.
- **`action`:** `reboot` | `shutdown` (`400` otherwise).
- **Confirmation header (required):** `X-Confirm-Action: reboot` or `X-Confirm-Action: shutdown` (`400` if missing/mismatched).
- **Response (`202`):** `{ "ok": true, "action": "reboot", "scheduled_in_s": 1.5 }`

### `POST /hub-api/v2/lan-alarm`
- Sound comes from `server/lan-beep/` (`lan-beep.service`): link down/slow repeats every 5 s, internet unreachable every 30 s, silent during `QUIET_START`-`QUIET_END`. `internet` is `null` when the service is not reporting. The state is also in `GET /hub-api/status`.
- **Auth:** Bearer required; JSON body `{ "enabled": true|false }`.
- **Response (`200`):** `{ "enabled": true, "state": "ok", "carrier": 1, "speed": 1000, "internet": true, "quiet": false, "quiet_start": "22:00", "quiet_end": "07:00" }`

### `POST /hub-api/v2/lan-alarm/test`
- **Auth:** Bearer required; JSON body `{}`.
- **Response (`200`):** `{ "ok": true }`

### `POST /hub-api/v2/pihole/blocking`
- **Auth:** Bearer required; JSON body `{ "blocking": true|false, "timer": null | 1..86400 }`.
- **Response (`200`):** Pi-hole blocking state JSON.

## Optional Alert Webhook Configuration

Set in `/etc/pi-hub-status.env` (optional):
- `ALERT_WEBHOOK_URL` — HTTP POST endpoint (e.g., `ntfy` topic URL).
- `ALERT_CPU_TEMP_C` — threshold in °C (default `85`).
- `ALERT_COOLDOWN_S` — minimum seconds between repeated alerts per key (default `900`).

Triggers on:
- `eno1` link down or `< 1000 Mb/s`
- Critical service transition to `failed` / `inactive` (when previously `active`)
- CPU temperature `>= ALERT_CPU_TEMP_C`

## Existing v1 & Speedtest Routes (Preserved)
- `GET /hub-api/status`
- `GET /hub-api/activity`
- `GET /hub-api/history`
- `GET /hub-api/hyper120-history?range=24h|7d|30d`
- `GET /hub-api/hyper120-ping?id=...&v=...`
- `GET /hub-api/lan-alarm`, `POST /hub-api/lan-alarm`, `POST /hub-api/lan-alarm/test`
- `POST /hub-api/pihole/blocking`
- `GET /speedtest/`, `GET/HEAD /speedtest/api/ping`, `GET /speedtest/api/info`, `GET /speedtest/api/download`, `POST /speedtest/api/upload`, `GET/POST/DELETE /speedtest/api/history`
