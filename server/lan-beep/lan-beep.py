#!/usr/bin/env python3
"""NodePulse alarm: sounds the host's internal speaker when the LAN link drops
or slows down, or when the internet is unreachable. Silent during quiet hours.

  lan-beep.py                     run the watcher (systemd service)
  lan-beep.py --play link|internet|ok   play one sound now (ignores quiet hours)
"""
import fcntl, io, json, math, os, re, socket, struct, subprocess, sys, threading, time, wave

env = os.environ.get
IFACE = env("IFACE", "eno1")
EXPECT_MBPS = int(env("EXPECT_MBPS", "1000"))
INTERVAL = float(env("INTERVAL", "2"))
REPEAT_SECS = float(env("REPEAT_SECS", "5"))                     # link down / slow
INTERNET_REPEAT_SECS = float(env("INTERNET_REPEAT_SECS", "30"))  # internet unreachable
PROBES = [p.rsplit(":", 1) for p in env("PROBES", "1.1.1.1:443 8.8.8.8:443 9.9.9.9:443").split()]
PROBE_INTERVAL = float(env("PROBE_INTERVAL", "10"))
PROBE_FAILS = int(env("PROBE_FAILS", "3"))
QUIET_START = env("QUIET_START", "22:00")
QUIET_END = env("QUIET_END", "07:00")
STATE_FILE = env("STATE_FILE", "/var/lib/lan-beep/enabled")
STATUS_FILE = env("STATUS_FILE", "/run/lan-beep/status.json")
LOCK_FILE = env("LOCK_FILE", "/run/lock/lan-beep.lock")
CARD = env("ALSA_CARD_NAME", "PCH")
DESKTOP_USER = env("DESKTOP_USER", "homelab")
DRY_RUN = env("DRY_RUN", "") == "1"

SOUNDS = {  # (Hz, ms); 0 Hz is a pause
    # 2-3 kHz is where a small internal speaker is loudest.
    "link": [(2900, 300), (0, 80), (2900, 300), (0, 80), (2300, 600)],
    "internet": [(2900, 450), (0, 100), (2100, 700)],
    "ok": [(2100, 150), (0, 70), (2900, 250)],
}


def log(msg):
    print(f"lan-beep: {msg}", flush=True)


# ---------- sound ----------
def make_wav(pattern, rate=48000):
    # Leading silence gives the codec time to wake from power-save.
    out = bytearray(b"\0" * 4 * int(rate * 0.25))
    for freq, ms in pattern:
        n = rate * ms // 1000
        for i in range(n):
            fade = min(1.0, i / 200, (n - i) / 200)
            # Full-scale square wave: about twice the power of a full-scale sine.
            v = int(math.copysign(32000 * fade, math.sin(2 * math.pi * freq * i / rate))) if freq else 0
            out += struct.pack("<hh", v, v)
    out += b"\0" * 4 * int(rate * 0.1)
    buf = io.BytesIO()
    with wave.open(buf, "wb") as w:
        w.setnchannels(2)
        w.setsampwidth(2)
        w.setframerate(rate)
        w.writeframes(bytes(out))
    return buf.getvalue()


def run(cmd, data=None, timeout=10):
    try:
        return subprocess.run(cmd, input=data, capture_output=True, timeout=timeout)
    except (OSError, subprocess.TimeoutExpired) as e:
        return subprocess.CompletedProcess(cmd, 1, b"", str(e).encode())


# WirePlumber mutes the internal speaker while something is in the headphone
# jack, so it has to be unmuted for every sound, then put back.
MIXER = {
    "Master Playback Volume": "100%",
    "Master Playback Switch": "on",
    "Speaker Playback Volume": "100%",
    "Speaker Playback Switch": "on",
}


def mixer_get(name):
    r = run(["amixer", "-c", CARD, "cget", f"iface=MIXER,name={name}"])
    m = re.search(r"^\s*: values=(\S+)", r.stdout.decode(), re.M)
    return m.group(1) if m else None


def mixer_set(name, value):
    run(["amixer", "-q", "-c", CARD, "cset", f"iface=MIXER,name={name}", value])


def play(sound):
    """Play a sound on the internal speaker. Returns True if a player succeeded."""
    if DRY_RUN:
        log(f"PLAY {sound}")
        return True
    data = make_wav(SOUNDS[sound])
    with open(LOCK_FILE, "w") as lock:
        fcntl.flock(lock, fcntl.LOCK_EX)
        saved = {n: mixer_get(n) for n in MIXER}
        try:
            for n, v in MIXER.items():
                mixer_set(n, v)
            r = run(["aplay", "-q", "-D", f"plughw:CARD={CARD},DEV=0", "-"], data)
            if r.returncode == 0:
                return True
            # Card is in use by the desktop session: go through its sound server.
            log(f"direct playback failed ({r.stderr.decode().strip()}), trying the sound server")
            uid = run(["id", "-u", DESKTOP_USER]).stdout.decode().strip()
            as_user = ["runuser", "-u", DESKTOP_USER, "--", "env", f"XDG_RUNTIME_DIR=/run/user/{uid}"]
            sink = "@DEFAULT_AUDIO_SINK@"
            vol = re.search(r"Volume: ([\d.]+)( \[MUTED\])?",
                            run(as_user + ["wpctl", "get-volume", sink]).stdout.decode())
            run(as_user + ["wpctl", "set-mute", sink, "0"])
            run(as_user + ["wpctl", "set-volume", sink, "1.0"])
            for n, v in MIXER.items():  # the sound server may have just changed these
                mixer_set(n, v)
            try:
                r = run(as_user + ["aplay", "-q", "-D", "pulse", "-"], data)
            finally:
                if vol:
                    run(as_user + ["wpctl", "set-volume", sink, vol.group(1)])
                    run(as_user + ["wpctl", "set-mute", sink, "1" if vol.group(2) else "0"])
            if r.returncode == 0:
                return True
            log(f"playback FAILED: {r.stderr.decode().strip()}")
            return False
        finally:
            for n, v in saved.items():
                if v is not None:
                    mixer_set(n, v)


# ---------- checks ----------
def read(path, default=""):
    try:
        with open(path) as f:
            return f.read().strip()
    except (OSError, ValueError):
        return default


def link_state():
    if read(f"/sys/class/net/{IFACE}/carrier", "0") != "1":
        return "down"
    try:
        return "ok" if int(read(f"/sys/class/net/{IFACE}/speed", "0")) >= EXPECT_MBPS else "slow"
    except ValueError:
        return "slow"


def internet_ok():
    for host, port in PROBES:
        try:
            socket.create_connection((host, int(port)), timeout=2).close()
            return True
        except OSError:
            continue
    return False


class InternetWatch(threading.Thread):
    """Needs several failed rounds in a row, so one lost packet is not an alarm."""

    def __init__(self):
        super().__init__(daemon=True)
        self.up = None  # None until the first result
        self.fails = 0

    def run(self):
        while True:
            if internet_ok():
                self.fails, self.up = 0, True
            else:
                self.fails += 1
                if self.fails >= PROBE_FAILS:
                    self.up = False
            time.sleep(PROBE_INTERVAL)


def minutes(hhmm):
    h, m = hhmm.split(":")
    return int(h) * 60 + int(m)


def in_quiet_hours(now_min, start=QUIET_START, end=QUIET_END):
    s, e = minutes(start), minutes(end)
    if s == e:
        return False
    return s <= now_min < e if s < e else now_min >= s or now_min < e


def is_enabled():
    return read(STATE_FILE, "1") != "0"


def write_status(**status):
    tmp = STATUS_FILE + ".tmp"
    try:
        with open(tmp, "w") as f:
            json.dump(status, f)
        os.replace(tmp, STATUS_FILE)
    except OSError as e:
        log(f"cannot write status: {e}")


# ---------- main loop ----------
def main():
    watch = InternetWatch()
    watch.start()
    log(f"watching {IFACE} (>= {EXPECT_MBPS} Mb/s) and the internet, quiet {QUIET_START}-{QUIET_END}")
    prev_fault, prev_mute, sounded, last_play = None, None, False, 0.0
    while True:
        link, internet = link_state(), watch.up
        fault = link if link != "ok" else "internet" if internet is False else None
        t = time.localtime()
        quiet, enabled = in_quiet_hours(t.tm_hour * 60 + t.tm_min), is_enabled()
        write_status(link=link, internet=internet, quiet=quiet, quiet_start=QUIET_START,
                     quiet_end=QUIET_END, ts=time.time())
        mute = "off" if not enabled else "quiet hours" if quiet else None
        if mute != prev_mute:
            log(f"alarm {'silent: ' + mute if mute else 'armed'}")
            prev_mute = mute
        if fault != prev_fault:
            log(f"fault: {fault or 'none, all OK'}")
            last_play = 0.0
            prev_fault = fault
        if fault is None:
            if sounded and not mute:
                play("ok")
            sounded = False
        elif not mute:
            repeat = INTERNET_REPEAT_SECS if fault == "internet" else REPEAT_SECS
            if last_play == 0.0 or time.monotonic() - last_play >= repeat:
                play("internet" if fault == "internet" else "link")
                last_play, sounded = time.monotonic(), True
        time.sleep(INTERVAL)


if __name__ == "__main__":
    if len(sys.argv) == 3 and sys.argv[1] == "--play" and sys.argv[2] in SOUNDS:
        sys.exit(0 if play(sys.argv[2]) else 1)
    if len(sys.argv) > 1:
        sys.exit(__doc__)
    main()
