# earth4222-unlocked

A home control panel that runs **on an ISP fibre router** — no Raspberry Pi, no app, no cloud.
The router (an EARTH-4222 EPON ONT on a Realtek RTL9607C, MIPS32r2 big-endian, BusyBox 1.22, root SSH)
serves a small web app at **`http://tazer`** from its own shell and GNU `netcat`, and drives a WiZ smart bulb over UDP.

📖 **The story behind it:** [read the write-up on Medium](https://tazer.medium.com/71622c05e004?source=friends_link&sk=ba25aa24f362652710bf1ae2bf0f11c1)

<picture>
  <source media="(prefers-color-scheme: dark)" srcset="docs/screenshots/overview-dark.png">
  <img alt="tazer on a phone: Home with bulb control and quick lights, Bulb with brightness, white and colours, Devices with live Wi-Fi speeds, Fibre with signal verdict" src="docs/screenshots/overview-light.png">
</picture>

<sub>Home · Bulb · Devices · Fibre, at phone size. Captured from a local stand-in serving the same pages with real readings; device names changed.</sub>

## Screenshots

Phone (follows the system's light or dark setting):

| Page | Light | Dark |
|---|---|---|
| **Home** | <img src="docs/screenshots/light-home.png" width="260" alt="Home, light theme"> | <img src="docs/screenshots/dark-home.png" width="260" alt="Home, dark theme"> |
| **Bulb** | <img src="docs/screenshots/light-bulb.png" width="260" alt="Bulb, light theme"> | <img src="docs/screenshots/dark-bulb.png" width="260" alt="Bulb, dark theme"> |
| **Devices** | <img src="docs/screenshots/light-devices.png" width="260" alt="Devices, light theme"> | <img src="docs/screenshots/dark-devices.png" width="260" alt="Devices, dark theme"> |
| **Fibre** | <img src="docs/screenshots/light-fibre.png" width="260" alt="Fibre, light theme"> | <img src="docs/screenshots/dark-fibre.png" width="260" alt="Fibre, dark theme"> |

Mac / wide screens (two columns):

| Light | Dark |
|---|---|
| <img src="docs/screenshots/light-desktop.png" width="420" alt="Home on a wide screen, light theme"> | <img src="docs/screenshots/dark-desktop.png" width="420" alt="Home on a wide screen, dark theme"> |

<sub>Captured from a local stand-in serving the same pages with real readings; device names changed.</sub>

## What it does
- **Bulb** — on/off, brightness, white temperature, colours, WiZ scenes and speed, sleep timer.
- **Devices** — who's on Wi-Fi with a device-type icon (phone, computer, TV, smart home, router) and OS guessed from its name and Wi-Fi chip, band, signal, live ↓/↑ speed and data since joining (from the Wi-Fi driver's `/proc/wlan*/sta_info`), wired devices from the bridge table.
- **TV** — a remote for an Android TV: arrows, OK, Back, Home, play/pause, rewind/forward, volume, mute, standby (arrow keys work too on a computer), plus a **Keyboard** card that types text on the TV — for search boxes and rename dialogs. The router can't speak ADB (every connection needs an RSA signature, and it has no crypto tools), so the TV runs its own listener: its built-in toybox `nc -L` and a whitelisted key script, started over adb. A small hidden app on the TV (`tv-app/`, tvarm) restarts it at boot and every 15 min through the TV's own adb on localhost, so TV reboots and power cuts don't break the remote; the Mac's `tv-arm.sh` is the first-time setup and a backup. The router finds the TV by MAC, so DHCP can move it.
- **Fibre** — a live optical scope: receive/transmit power, temperature, voltage and laser bias via the router's own `diag` tool with a healthy/weak/critical verdict, a link-budget headroom bar, your EPON **LLID** and the **MPCP clock** (the 16 ns-tick counter the OLT keeps the ONT synced to) ticking live, and a 24 h laser-health chart (Rx + bias) from a background logger.
- **Internet-down alarm** — pings out every 20 s; on an outage the bulb blinks and stays red, then returns to what it showed before.
- **`http://tazer`** — a spare LAN IP on the router, port 80 redirected to the app, and our own `dnsmasq` 2.90 answering the name and serving all LAN DNS via Google DNS (8.8.8.8/8.8.4.4).

## Layout
```
router/            everything that runs on the router (all in RAM: /run/wiz)
  wiz.sh           HTTP handler + bulb/tv/type/devices/fibre/timer API + alarm loop (deployed as /run/wiz/sh)
  up.sh            starts the server, the alarm, the name/DNS setup; prints a checklist
  deploy.sh        copies it all to the router and runs up.sh (run again after a router reboot)
  build-dnsmasq.sh builds router/dnsmasq: static soft-float MIPS dnsmasq 2.90 (needs zig); deploy.sh ships it
  config.example.sh  copy to config.sh: your bulb's and TV's MAC and fallback IP (config.sh is git-ignored)
  tvkey.sh         runs on the TV: one key word (or hex text -> `input text`) per connection -> `input keyevent` (whitelist only)
  tv-arm.sh        starts tvkey.sh on the TV over adb (again after a TV reboot; autodeploy.sh does that)
  pages/           the web app: home, bulb, tv, devices, fibre + style.css
  PRODUCT.md       product brief (impeccable design skill)
tv-app/            tvarm: hidden TV app that restarts tvkey.sh at boot and every 15 min (via the TV's own adb); build.sh, no Gradle
bulb.sh, make_shortcut.py, Bulb.shortcut   macOS Shortcuts menu that talks to the bulb directly
firmware/          read-only dump of the router: flash partitions, settings XML (credentials masked), vendor web server
network/           Wi-Fi + internet diagnostics (diag.sh, netdiag.sh, dnsbench.sh) and the 2026-11-25 before/after results
archive/           things that didn't work, with notes (captive-portal welcome pop-up, official BusyBox MIPS builds)
```

## Setup
1. `cp router/config.example.sh router/config.sh` and fill in your bulb's MAC.
2. `router/deploy.sh` (asks for the router's root password once).
3. Open `http://tazer` on any device on the Wi-Fi.
4. Optional, TV remote: turn on ADB over the network on the TV (Developer options), add its MAC to `config.sh`, run `router/tv-arm.sh` and allow the adb prompt on the TV once.
   To survive TV reboots without the Mac: `tv-app/build.sh`, `adb install tv-app/tvarm.apk`, `adb shell am start -n com.tazer.tvarm/.ArmActivity`, then allow its adb prompt (Always allow).

Everything lives in router RAM, so a **router reboot wipes it** — run `deploy.sh` again. The router's
rootfs is read-only and its only boot hook runs custom code in GPON mode only (this is an EPON line), so it
can't self-start. For hands-off recovery, `autodeploy.sh` + the LaunchAgent redeploy from the Mac whenever
tazer is found down on the home network (see `com.tazer.wiz-autodeploy.plist`).

## Router quirks this works around
- No `httpd`, no UDP in BusyBox `nc`; official busybox.net MIPS builds crash (illegal instruction). The router's own **GNU netcat 0.7.1** does UDP (`-u`) but never exits, so the handler waits for the reply and kills it.
- `netcat -e PROG` runs PROG through BusyBox with argv0 = its basename, so the handler file must be named **`sh`**.
- netcat closes with a TCP reset: every response carries `Content-Length` plus a short pause.
- GNU netcat takes one connection per run and needs ~190 ms to re-arm, so three listeners run (8080–8082). The kernel lacks the `statistic`, `multiport`, `u32` and `recent` matches and Macs pick sequential source ports, so connections are spread with the `limit` match as a token bucket: 8081 and 8082 each take at most one new connection per 250 ms, the rest go to 8080. A page and its parallel requests land on different listeners (tested: 30/30 three-at-once requests, no retries). CSS is inlined into each page at deploy and the home page fetches everything in one `/api?a=home` call.
- **dropbear 0.48** silently drops remote commands longer than ~1 KB, so deploy copies `up.sh` and runs it instead of inlining.
- The vendor's `configd` regenerates `/var/dnsmasq.conf` whenever dnsmasq restarts, and its dnsmasq 2.45 drops 10–30% of "no such name/record" answers and, after a PPPoE reconnect, keeps sending from the old WAN address so every lookup fails until reboot. LAN DNS is therefore redirected to our own dnsmasq 2.90 on :5353 (`build-dnsmasq.sh`), which forwards to Google DNS and answers the names. Not 1.1.1.1: it doesn't pass the client subnet on, so CDNs serve this ISP from far away (Apple's CDN: 112 ms and about 30% slower than via 8.8.8.8). If it fails to start, the vendor binary runs the same config; if that fails too, the redirect is removed.
- Too many SSH logins in a row make `inetd` disable SSH for a while. A session that drops mid-way (e.g. during a Wi-Fi restart) does the same. A router restart clears it, and works remotely: web admin at `http://192.168.1.1/admin/login.asp` → Reboot, mode "Last Configuration" (never "Reset to Default").
