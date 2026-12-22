<div align="center">

<img src="docs/images/icon-512.png" width="96" alt="NodePulse icon">

# NodePulse

**Watch and control your Linux homelab from your phone, your browser or an AI agent. Live every 2 seconds, on LAN, Tailscale or a read-only tunnel.**

[![Latest release](https://img.shields.io/github/v/release/Rohan-Reyes/NodePulse?label=download&color=10B981)](https://github.com/Rohan-Reyes/NodePulse/releases/latest)
[![Android 8.0+](https://img.shields.io/badge/Android-8.0%2B-3DDC84?logo=android&logoColor=white)](#install)
[![Kotlin + Compose](https://img.shields.io/badge/Kotlin-Jetpack%20Compose-7F52FF?logo=kotlin&logoColor=white)](android-app/)
[![React + Tailwind](https://img.shields.io/badge/Web-React%20%2B%20Tailwind-38BDF8?logo=react&logoColor=white)](web-dashboard/)
[![MCP server](https://img.shields.io/badge/MCP-server-F59E0B)](homelab-mcp/)
[![CI](https://github.com/Rohan-Reyes/NodePulse/actions/workflows/ci.yml/badge.svg)](https://github.com/Rohan-Reyes/NodePulse/actions/workflows/ci.yml)
[![License: MIT](https://img.shields.io/badge/License-MIT-blue.svg)](LICENSE)

[**Download the APK**](https://github.com/Rohan-Reyes/NodePulse/releases/latest) · [API contract](docs/hub-api-v2.md) · [Web dashboard](web-dashboard/) · [Speaker alarm](server/lan-beep/) · [Report a bug](https://github.com/Rohan-Reyes/NodePulse/issues/new)

<img src="docs/images/banner.png" alt="NodePulse on Android: Monitor, Home and Services screens">

</div>

## Why NodePulse

Most homelab dashboards only show graphs, need a stack of containers, or put control ports on the internet. NodePulse is one small API with three clients that all show the same thing.

- **Control, not just graphs.** Start, stop and restart services, read their logs, pause Pi-hole and reboot the host, from the phone or the browser.
- **Works away from home, stays locked down.** The app tries LAN, then Tailscale, then a Cloudflare Tunnel. Over the tunnel it is read-only.
- **It tells you when the network breaks.** The server beeps through its own speaker when the LAN drops or the internet is unreachable, and stays silent at night.

## Screenshots

<table>
  <tr>
    <td align="center"><img src="docs/images/home.png" width="160"><br><sub><b>Home</b><br>Live status and controls</sub></td>
    <td align="center"><img src="docs/images/monitor.png" width="160"><br><sub><b>Monitor</b><br>24-hour trends and hardware</sub></td>
    <td align="center"><img src="docs/images/services.png" width="160"><br><sub><b>Services</b><br>Services, units, processes</sub></td>
    <td align="center"><img src="docs/images/apps.png" width="160"><br><sub><b>Apps</b><br>Opens on the current route</sub></td>
    <td align="center"><img src="docs/images/tools.png" width="160"><br><sub><b>Tools</b><br>Speedtest, outage monitor, power</sub></td>
  </tr>
</table>

## Features

| | |
|---|---|
| **Live status** | CPU, memory, temperature, storage, network speed, Pi-hole and every service, pushed every 2 seconds, with polling as a fallback. |
| **Trends** | CPU, memory, temperature and power over 1, 6 or 24 hours, with current, minimum, average and maximum. |
| **Hardware details** | Storage tiers, SMART drive health, disk activity, energy use and cost, Docker containers and host details. |
| **Service control** | Start, stop or restart allowlisted `systemd` units, see their PID, memory, uptime and restarts, and search their `journalctl` logs. |
| **Running and processes** | Every running unit, failed unit and container, plus a process list sorted by CPU or memory. |
| **Standby services** | Services that are stopped on purpose, such as TV gaming while the TV is off, show as standby and not as a fault. |
| **Speaker alarm** | Beeps on the server when the LAN drops, falls below gigabit, or the internet is unreachable. Silent from 22:00 to 07:00 by default. |
| **Web app launcher** | Opens your self-hosted apps on whichever route is active, with their own icons, search and filters. |
| **Outage monitor** | Android checks the server about every 15 minutes and notifies you when it goes down, comes back, loses gigabit or loses internet. |
| **Speedtest** | Ping, download and upload between your device and the server, with history. |
| **Widgets and tiles** | Three Android home-screen widgets: a server overview that shows more as you make it bigger (up to service count, network speed and alarm and Pi-hole switches), alarm and Pi-hole controls, and a one-row status badge. The overview and badge say when the server is unreachable and when it was last seen, and switches are disabled then and on the read-only tunnel. They use your accent colour, and tapping the status or meters opens the app. Quick Settings tiles cover the alarm and pausing Pi-hole. |
| **Make it yours** | Server name, five accent colours, pinned services, and automatic or fixed route. |
| **AI agents** | An MCP server with service control, logs and Pi-hole, plus Cloudflare DNS and tunnel tools that need explicit confirmation to write. |

### Android and web

| | Android | Web |
|---|:---:|:---:|
| Live status, trends and hardware details | ✅ | ✅ |
| Service control, logs, running units and processes | ✅ | ✅ |
| Alarm and Pi-hole controls | ✅ | ✅ |
| App launcher, pinned services, speedtest history | ✅ | ✅ |
| Host reboot and shutdown | ✅ with fingerprint or PIN | ✅ with confirmation |
| Background notifications, widgets and tiles | ✅ | — |
| Command palette (`Ctrl+K`) | — | ✅ |

## Install

1. Download the APK from the [latest release](https://github.com/Rohan-Reyes/NodePulse/releases/latest) on your phone, open it, and allow installs from unknown sources if asked.
2. Launch **NodePulse**, tap **Configure Server**, and fill in what you have:
   - **LAN URL**, e.g. `http://192.168.1.10`
   - **Tailscale URL**, e.g. `http://100.x.y.z`
   - **Cloudflare Tunnel URL**, e.g. `https://pulse.example.com` (read-only)
   - **Bearer token**, from `/etc/pi-hub-status.env` on the server. Without it you can look but not control.
3. Allow notifications so outage alerts can reach you.
4. **On HyperOS or MIUI:** turn on **Autostart** and set **Battery saver** to **No restrictions**, or the background checks may be stopped.

> **You need a server that speaks the [NodePulse API](docs/hub-api-v2.md).** The Python backend that runs on my own server is not in this repository yet, so for now the clients are for people who implement that contract themselves.

<details>
<summary>Optional: install and whitelist with ADB</summary>

```bash
adb install -r NodePulse.apk
adb shell dumpsys deviceidle whitelist +site.atensystems.m700hub
adb shell appops set site.atensystems.m700hub RUN_ANY_IN_BACKGROUND allow
```
</details>

### Speaker alarm

For a Linux host with an internal speaker, ALSA tools (`aplay`, `amixer`) and Python 3:

```bash
sudo install -m755 server/lan-beep/lan-beep.py /usr/local/bin/lan-beep.py
sudo install -m644 server/lan-beep/lan-beep.service /etc/systemd/system/lan-beep.service
sudo systemctl edit --full lan-beep    # set IFACE, ALSA_CARD_NAME, DESKTOP_USER and the quiet hours
sudo systemctl enable --now lan-beep
sudo python3 /usr/local/bin/lan-beep.py --play link    # hear it once
```

| Problem | Sound | Repeats |
|---|---|---|
| LAN down or below gigabit | Three beeps | Every 5 seconds |
| Internet unreachable for about 30 seconds | Two falling tones | Every 30 seconds |
| Back to normal | Short rising chime | Once |

## FAQ

**Why are the buttons greyed out?**
You are connected through the tunnel, which is read-only. Join your LAN or Tailscale and tap the route badge at the top. If the buttons work but return an error, check the bearer token in Settings.

**Why can't I stop `ssh` or `nginx`?**
Stopping them would lock you out of the server, so the API refuses. You can still restart them.

**A service says "standby". Is it broken?**
No. It is stopped on purpose until something it depends on is available. A service that crashed shows as failed.

**The alarm plays but I can't hear it.**
Run the `--play link` command above. If that is silent too, check that `ALSA_CARD_NAME` matches a card in `aplay -l`. The alarm unmutes the internal speaker for each sound and puts your volume back afterwards.

**How quickly does the phone notice an outage?**
Within about 15 minutes, which is the shortest interval Android allows for this kind of background work. The speaker alarm reacts within seconds.

## How it works

```text
Android app ─┐
Web app ─────┼─►  Nginx :80  ─►  hub API (Python, 127.0.0.1:8099)  ─►  systemd, journald, Pi-hole, SMART, Docker
MCP server ──┘        │                      ▲
                      │                      └── /run/lan-beep/status.json  ◄── lan-beep (speaker alarm)
                      └─ write routes: LAN and Tailscale addresses only
```

The API pushes a snapshot every 2 seconds over Server-Sent Events. The full contract is in [docs/hub-api-v2.md](docs/hub-api-v2.md).

<details>
<summary><b>Security model</b></summary>
<br>

| Layer | Protection |
|---|---|
| **Token** | Checked in constant time on every v2 write and log request. If the server has no token set, those routes are refused. |
| **Network** | Nginx only accepts v2 writes and log requests from LAN and Tailscale addresses. The public tunnel is read-only. |
| **Storage** | Android keeps the token in `EncryptedSharedPreferences`. The MCP server reads it from environment variables. |
| **Services** | Only allowlisted units can be controlled, and `stop` is always refused for units that would lock you out. |
| **Host power** | Reboot and shutdown need a confirmation header, and a fingerprint or PIN on Android if one is set up. |

</details>

## Build from source

```bash
git clone https://github.com/Rohan-Reyes/NodePulse.git
cd NodePulse
```

| Part | Build |
|---|---|
| **Android** (Gradle 9.3+) | Open `android-app/` in Android Studio, or run `gradle assembleDebug` there |
| **Web** (Node 22) | `cd web-dashboard && npm ci && npm run build`, then copy `dist/` to `/v2/` in your web root |
| **MCP server** (Node 22) | `cd homelab-mcp && npm ci && npm run build && npm test`, then see `.env.example` and `mcp.json.example` |

<details>
<summary>Regenerating the README images</summary>

`python tools/make_readme_images.py <dir>` builds `docs/images/` and the banner from `adb exec-out screencap -p` captures named `home.png`, `monitor.png`, `services.png`, `apps.png` and `tools.png`.
</details>

## Project layout

```
android-app/     Android app (Kotlin, Jetpack Compose)
web-dashboard/   Web dashboard (React, TypeScript, Tailwind)
homelab-mcp/     MCP server for AI agents
server/lan-beep/ Speaker alarm service
docs/            API contract and README images
tools/           README image generator
```

## Support

NodePulse is free and open source ([MIT](LICENSE)). If it saved you a trip to the server, you can [buy me a coffee](https://buymeacoffee.com/rohan_reyes) ☕. Bug reports are just as welcome: [open an issue](https://github.com/Rohan-Reyes/NodePulse/issues/new).

<sub>Made by Rohan Reyes · [ATEN Systems](https://aten-systems.site).</sub>
