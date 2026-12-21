<div align="center">

<img src="docs/images/icon.svg" width="96" alt="NodePulse icon">

# NodePulse

**Monitor and control your Linux homelab from the web, Android, and AI agents. Zero extra server runtimes, encrypted auth, auto-failover across LAN, Tailscale, and Cloudflare Tunnel.**

[![Latest release](https://img.shields.io/github/v/release/Rohan-Reyes/NodePulse?label=download&color=10B981)](https://github.com/Rohan-Reyes/NodePulse/releases/latest)
[![CI](https://github.com/Rohan-Reyes/NodePulse/actions/workflows/ci.yml/badge.svg)](https://github.com/Rohan-Reyes/NodePulse/actions/workflows/ci.yml)
[![Android 8.0+](https://img.shields.io/badge/Android-8.0%2B-3DDC84?logo=android&logoColor=white)](#android-companion-app)
[![Kotlin + Compose](https://img.shields.io/badge/Kotlin-Jetpack%20Compose-7F52FF?logo=kotlin&logoColor=white)](#android-companion-app)
[![Web SPA](https://img.shields.io/badge/Web%20SPA-React%20%2B%20Tailwind-38BDF8?logo=react&logoColor=white)](#web-dashboard)
[![MCP Server](https://img.shields.io/badge/MCP-Homelab%20%2B%20Cloudflare-F59E0B)](#mcp-server-ai-agents)
[![Zero Secrets](https://img.shields.io/badge/Secrets-Encrypted%20%2F%20Env%20Only-10B981)](#security-model)
[![License: MIT](https://img.shields.io/badge/License-MIT-blue.svg)](LICENSE)

[**Download APK**](https://github.com/Rohan-Reyes/NodePulse/releases/latest) · [**API Contract**](docs/hub-api-v2.md) · [**Web Dashboard**](web-dashboard/) · [**Android App**](android-app/) · [**MCP Server**](homelab-mcp/)

</div>

## Why NodePulse

Most homelab dashboards stop at read-only graphs, need heavy Docker stacks, or expose risky control ports to the internet. NodePulse gives you a complete, lightweight observability and control suite sharing **one** `/hub-api/v2/` contract:

- **Zero extra runtime on the server.** The `:80` dashboard compiles to static HTML/CSS/JS served by Nginx, backed by a single stdlib Python control plane (`pi-hub-status.service`) pushing 2-second Server-Sent Events (SSE).
- **Works anywhere, stays locked down.** The Android app automatically fails over **LAN → Tailscale → Cloudflare Tunnel (read-only)**, while Nginx restricts all mutating `/hub-api/v2/` routes and `journalctl` logs strictly to LAN and Tailscale CIDRs.
- **Built for real hardware.** Includes an internal PC speaker LAN alarm (loops if Ethernet disconnects or drops from `1000 Mb/s` to `100 Mb/s`), Pi-hole 5-minute pause/resume, native LAN/Tailscale speedtest, background outage notifications, and an MCP server for AI coding agents.

## Screenshots

<table>
  <tr>
    <td align="center"><img src="docs/images/home.png" width="200"><br><sub><b>Home</b><br>Live SSE telemetry & quick controls</sub></td>
    <td align="center"><img src="docs/images/services.png" width="200"><br><sub><b>Services</b><br>Search, pin, start/stop/restart & logs</sub></td>
    <td align="center"><img src="docs/images/apps.png" width="200"><br><sub><b>Web Apps</b><br>Real SVG/PNG icons & route-aware links</sub></td>
    <td align="center"><img src="docs/images/tools.png" width="200"><br><sub><b>Tools</b><br>Outage monitor, speedtest & biometric power</sub></td>
  </tr>
</table>

## Features

| | |
|---|---|
| **Live 2s SSE telemetry** | Real-time CPU, memory, CPU/drive temperatures, storage tiers, NIC speed, load average, Pi-hole stats, and service status deltas with automatic polling fallback. |
| **Auto-failover networking** | Probes **LAN → Tailscale → Cloudflare Tunnel (read-only)** automatically and shows a live route badge in the top bar. Tap the badge any time to re-probe. |
| **Allowlisted `systemd` control** | Start, stop, or restart monitored units and stream live `journalctl` logs. Protected self-lockout units (`ssh`, `sshd`, `tailscaled`, `nginx`, `pi-hub-status`, `networking`, `systemd-networkd`) are blocked from `stop` with `403`. |
| **Customizable Android app** | Set your own server display name, LAN/Tailscale/Tunnel URLs, Bearer token (stored in `EncryptedSharedPreferences`), 5 accent themes (`Emerald`, `Sky`, `Violet`, `Amber`, `Rose`), and star/pin any service to Home. |
| **Real Web App icons** | Loads your server's `/app-icons/` (`.png` and `.svg` via Coil) in a 2-column launcher grid and opens apps in Chrome Custom Tabs using the active network route. |
| **Background outage monitor** | `WorkManager` pings your server every 15 minutes in the background and notifies you on **Server Down**, **Back Online**, or **LAN Degraded (< 1000 Mb/s)**—with automatic widget refreshes. |
| **3 Home-screen widgets** | **Hub Status (4×2)**, **Quick Controls (2×2)** (1-tap LAN Alarm + Pi-hole 5m pause), and **Status Badge (2×1)** built with Jetpack Glance. |
| **2 Quick Settings tiles** | Toggle **LAN Alarm** or **Pause Pi-hole 5m** straight from Android Control Center / Quick Settings. |
| **Biometric host power** | Reboot or shutdown the host gated behind Android `BiometricPrompt` + `X-Confirm-Action` header. |
| **Integrated LAN/Tailscale Speedtest** | Full-speed unbuffered HTTP ping, download, upload, and persistent history built into the same backend at `/speedtest/` and runnable natively from Android. |
| **Static Web SPA (`web-dashboard/`)** | Collapsible left rail, `Ctrl+K` / `/` command palette, 5 focused views (`Overview`, `Web Apps`, `Services & Workloads`, `Telemetry & Hardware`, `Hyper120 & Speedtest`), slide-over log drawer, and mobile bottom nav. |
| **Homelab + Cloudflare MCP (`homelab-mcp/`)** | `stdio` MCP server for Claude Code / Antigravity with allowlisted service control, log tailing, Pi-hole/alarm toggles, read-only Cloudflare zone/DNS/tunnel tools, and `confirm: true`-gated Cloudflare DNS & tunnel ingress writes. |

## Architecture

```text
┌─────────────────────────────────────────────────────────────────────────┐
│  Clients:  Web SPA (:80)  ·  Android App (NodePulse)  ·  MCP Server     │
└───────────────────────────────┬─────────────────────────────────────────┘
                                │  LAN / Tailscale (RW + Bearer)
                                │  Cloudflare Tunnel (Read-Only)
                                ▼
┌─────────────────────────────────────────────────────────────────────────┐
│  Nginx (:80)  ──►  /v2/ (static SPA)  ·  /app-icons/  ·  /speedtest/    │
│               ──►  /hub-api/v2/stream (unbuffered SSE, 3600s timeout)   │
│               ──►  /hub-api/v2/* (CIDR-locked to LAN + Tailscale)       │
└───────────────────────────────┬─────────────────────────────────────────┘
                                ▼
┌─────────────────────────────────────────────────────────────────────────┐
│  pi-hub-status.service (127.0.0.1:8099, Python stdlib)                  │
│  · Constant-time Bearer auth from /etc/pi-hub-status.env (chmod 600)    │
│  · Unit allowlist + self-lockout protection + optional alert webhook    │
│  · Integrated Speedtest + Pi-hole API + internal speaker LAN alarm      │
└─────────────────────────────────────────────────────────────────────────┘
```

## Install & Build

### Web Dashboard (`web-dashboard/`)
```bash
cd web-dashboard
npm install
npm run build
# Copy dist/* to your Nginx web root (e.g. /var/www/html/v2/)
```

### Android Companion App (`android-app/`)
1. Open `android-app/` in **Android Studio** (AGP 9.1+, Gradle 9.3+, JDK 21) or build from CLI:
   ```bash
   cd android-app
   ./gradlew assembleDebug
   adb install -r app/build/outputs/apk/debug/app-debug.apk
   ```
2. Launch **NodePulse**, tap **Configure Server** (or the gear icon), and enter:
   - **Server Display Name** (e.g. `My Homelab`)
   - **LAN URL** (e.g. `http://192.168.1.10`)
   - **Tailscale URL** (e.g. `http://100.x.y.z`)
   - **Cloudflare Tunnel URL (RO)** (e.g. `https://pulse.example.com`)
   - **Bearer Token** (from `/etc/pi-hub-status.env` on your server)
3. Allow notifications when prompted so background outage alerts work.

<details>
<summary>Optional: whitelist background monitoring on HyperOS / MIUI</summary>

```bash
adb shell dumpsys deviceidle whitelist +site.atensystems.m700hub
adb shell appops set site.atensystems.m700hub RUN_ANY_IN_BACKGROUND allow
```
</details>

### MCP Server (`homelab-mcp/`)
```bash
cd homelab-mcp
npm install
npm run build
npm test
```
Copy `homelab-mcp/.env.example` and `homelab-mcp/mcp.json.example` into your local Claude Code / Antigravity MCP config using environment variable references (`HUB_API_URL`, `HUB_API_TOKEN`, `CLOUDFLARE_API_TOKEN`, `CLOUDFLARE_ACCOUNT_ID`).

## Security Model

| Layer | Protection |
|---|---|
| **Secrets** | Zero hardcoded tokens, passwords, or private IPs in source code. Server reads `/etc/pi-hub-status.env` (`chmod 600`); Android uses `EncryptedSharedPreferences` (AES-256-GCM); MCP reads `process.env`. |
| **Authentication** | Constant-time Bearer token check (`hmac.compare_digest`) on all mutating `/hub-api/v2/*` routes and `journalctl` logs; fails closed (`503`) if `HUB_API_TOKEN` is unset. |
| **Network boundary** | Nginx restricts write/log routes to LAN (`192.168.100.0/24`) and Tailscale (`100.64.0.0/10`). Public Cloudflare Tunnel endpoints are strictly read-only (`403` on writes). |
| **Self-lockout guard** | Unit names validated against `^[a-zA-Z0-9._-]+$` and an explicit allowlist; `stop` is always refused (`403`) on `ssh`, `sshd`, `tailscaled`, `nginx`, `pi-hub-status`, `networking`, and `systemd-networkd`. |
| **Destructive actions** | Host `reboot`/`shutdown` require `X-Confirm-Action` header + Android `BiometricPrompt`. Cloudflare DNS/Tunnel writes in MCP require explicit `confirm: true`. |

## License

MIT — see [LICENSE](LICENSE).
