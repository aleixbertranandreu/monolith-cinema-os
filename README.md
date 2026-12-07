<div align="center">

# Monolith Cinema OS

**A zero-bloat, architectural 1080p home-cinema OS and companion web remote engineered for budget 1 GB RAM Amlogic T950S (`txhd2`) Android 13 projectors.**

[![Build & Verify](https://github.com/aleixbertranandreu/monolith-cinema-os/actions/workflows/android-build.yml/badge.svg)](https://github.com/aleixbertranandreu/monolith-cinema-os/actions/workflows/android-build.yml)
[![Android 13](https://img.shields.io/badge/Android-13%20(Amlogic%20T950S)-09090B?style=flat-square&labelColor=131317&color=F4F4F5)](docs/HARDWARE.md)
[![True 1080p](https://img.shields.io/badge/Panel-True%201920%C3%971080%20%40%20320dpi-09090B?style=flat-square&labelColor=131317&color=E5484D)](docs/HARDWARE.md)
[![License: MIT](https://img.shields.io/badge/License-MIT-09090B?style=flat-square&labelColor=131317&color=71717A)](LICENSE)

<br/>

<img src="docs/assets/showcase.gif" alt="Monolith Cinema OS live studio themes showcase" width="920" />

*Live 1080p capture directly from the projector — cycling zero-RAM GPU studio themes (`Leica Noir`, `Carbon & Sand`, `Studio Sage`, `Cold Platinum`) with Double-Bezel typographic monolith tiles and zero third-party app icons.*

</div>

---

## Why This Exists

Budget Chinese Android 13 projectors (like the **NK-TV350009** built on the **Amlogic T950S / `txhd2`** SoC with **1 GB RAM / 8 GB eMMC**) ship with surprisingly capable optical hardware—a real **1920×1080 dual-port 8-bit LVDS panel**, hardware **HEVC / H.264 / VP9** decoding, **Wi-Fi 6**, and a motorized lens—strangled by awful factory software:

- **Artificially locked to 720p UI:** Even though the panel is native `1920×1080`, a hidden static RRO (`/product/overlay/LowRamOverlay.apk`), `mesondisplay.cfg`, and `vendor/build.prop` forced the entire UI down to blurry `1280×720`.
- **31 MB free RAM out of the box:** Ad-ridden stock launchers, EShare background services, and telemetry daemons ate nearly all of the 958 MB RAM, causing lag and crashes.
- **Plaintext HTTP telemetry & OTA:** `com.jixin.ota` polled an unencrypted IP over HTTP port 80; `com.jixin.analytics` ran continuously in the background.
- **Locked-down picture engine:** Amlogic's `amvecm` hardware Local Contrast, Black Extension, RGB Contrast, and Sharpness pipelines were disabled in `pq_default.ini`.
- **1 GB free storage wall:** Playing 21 GB+ high-bitrate Stremio movies locally choked both flash storage and the quad-core Cortex-A53 CPU.

**Monolith Cinema OS** reverse-engineers and fixes every single one of those bottlenecks **non-destructively** (via Android overlayfs + reversible `pm disable-user`), while replacing the UI with a bespoke, Bang & Olufsen / Leica-inspired **33 MB** launcher and always-on multi-platform web controller.

---

## Measured Before vs. After (Amlogic T950S · 1 GB RAM)

| Metric | Stock Firmware | Monolith Cinema OS |
| :--- | :--- | :--- |
| **Native UI Resolution** | Clamped `1280×720` (blurry upscale) | **True `1920×1080 @ 320 dpi`** (`screencap` verified) |
| **Free RAM at Idle** | `~31 MB` (constant OOM kills) | **`310 – 369 MB` free** (`+640 MB` ZRAM `zstd`) |
| **Launcher Footprint** | Heavy ad-driven OEM launcher | **`33.5 MB` Total PSS** (zero icon bitmap bloat) |
| **Thermal Profile** | `~65 °C` idle | **`47 – 58 °C`** (`schedutil` governor) |
| **Hardware Picture Engine** | `amvecm` LC / BlackExt disabled | **Live `amvecm` PQ profiles & sliders** via web UI |
| **21 GB+ Movies & Gaming** | Unplayable on 1 GB free flash | **1-tap PC Offload** (Stremio `:11470` + Moonlight 1080p60) |
| **Privacy & Telemetry** | Plaintext HTTP OTA + analytics | **Reversibly disabled** + AdGuard Private DNS |

---

## Visual Showcase

<table>
  <tr>
    <td width="50%" align="center">
      <img src="docs/assets/launcher-leica.png" alt="Leica Noir 1080p Launcher" />
      <br/><sub><b>Leica Noir</b> — Top-axis monospace controls, Syne + IBM Plex Mono, Double-Bezel monoliths</sub>
    </td>
    <td width="50%" align="center">
      <img src="docs/assets/launcher-sage.png" alt="Studio Sage 1080p Launcher" />
      <br/><sub><b>Studio Sage (Row 2 Focus)</b> — Seamless <code>01 / 10</code> focal stage across all destinations</sub>
    </td>
  </tr>
  <tr>
    <td width="50%" align="center">
      <img src="docs/assets/pwa-ecosystem.png" alt="Companion PWA Desktop and iPhone Remote" />
      <br/><sub><b>Multi-Platform Companion PWA</b> — Always-on <code>:8080</code> remote for desktop, laptop &amp; iPhone</sub>
    </td>
    <td width="50%" align="center">
      <img src="docs/assets/pwa-calibration.png" alt="Hardware PQ Calibration and Studio Palettes" />
      <br/><sub><b>Live Hardware Calibration</b> — <code>amvecm</code> PQ sliders, motorized focus, 4-corner keystone &amp; 5 studio palettes</sub>
    </td>
  </tr>
</table>

---

## Architecture & Hardware Discoveries

```mermaid
flowchart LR
    Phone["iPhone / Laptop / Spare Android\n(Offline PWA · Syne + IBM Plex Mono)"] -->|HTTP + mDNS :8080| Srv["AleixRemoteService\n(Foreground Service · oom_adj=200)"]
    Srv -->|Localhost UUID-Auth TCP :8089| Cmd["/vendor/bin/aleix_cmd.sh\n(toybox nc -L root bridge)"]
    Cmd -->|sysfs| HW["Amlogic T950S Hardware\n• amvecm PQ & SurfaceFlinger\n• jixin-motor Electronic Focus\n• jixin-misc Backlight (active-low!)\n• 4-Corner HWC Keystone"]
    Proj["Projector Apps\n(Stremio · Moonlight · Nova)"] -->|Wi-Fi 6 LAN| PC["Linux / Windows PC\n• Sunshine NVENC 1080p60\n• Stremio Server :11470 (auto-clean cache)"]
```

### Key Reverse-Engineering Findings (T950S / `NK-TV350009`)
1. **The 4-Layer 720p Lock:** Unlocking real `1920×1080` required removing `/product/overlay/LowRamOverlay.apk` (`config_maxUiWidth=1280`), patching `max_graphics_width/height` in `/vendor/build.prop`, updating `/vendor/etc/mesondisplay.cfg` to `1080p`, and clearing `display_size_forced`.
2. **Active-Low Backlight (`/sys/class/jixin-misc/lcd_bl_en`):** Writing `0` turns the LED lamp **ON**; writing `1` turns it **OFF** (Audio-Only Mode).
3. **IR Remote Dependency:** `com.jixin.dispatcher` (`JXSystemEventService`) must remain enabled—disabling it kills both the physical remote Power button and motorized `F+`/`F-` Electronic Focus keys.
4. **No-Deadlock Root IPC:** Replaced POSIX FIFOs with a token-authenticated `toybox nc -4 -s 127.0.0.1 -p 8089 -L /vendor/bin/aleix_cmd.sh` bridge + `500 ms` socket timeout.
5. **Un-Killable Web Remote on 1 GB RAM:** Promoting the embedded `:8080` HTTP server into a `deviceidle`-whitelisted Foreground Service (`oom_score_adj=200`) keeps the PWA alive even during heavy Stremio / Moonlight playback.
6. **Zero-Storage 21 GB+ Stremio Offload:** The companion PWA toggles Stremio TV's `streamingServerUrl` in 1 tap between local mode and a PC running headless `stremio-service` (`:11470` with auto-purging cache), offloading all torrent I/O and RAM to the PC while keeping hardware HEVC decode on the projector.

---

## Quick Start

> **Important:** Back up your projector's partitions before touching `/vendor` or `/product`. All package changes in `scripts/debloat.sh` are 100% reversible via `scripts/restore.sh`.

```bash
# 1. Reversible debloat & AdGuard Private DNS
./scripts/debloat.sh <PROJECTOR_IP:ADB_PORT>

# 2. Deploy boot persistence & authenticated localhost hardware bridge
adb -s <PROJECTOR_IP:ADB_PORT> push system-overlay/* /data/local/tmp/
# Install aleix_cinema.rc -> /vendor/etc/init/ and aleix_boot.sh + aleix_cmd.sh -> /vendor/bin/

# 3. Build & install the 1080p launcher + always-on PWA server (:8080)
cd aleix-cinema
ANDROID_HOME=/path/to/android-sdk ./gradlew assembleRelease --no-daemon
adb -s <PROJECTOR_IP:ADB_PORT> install -r -g app/build/outputs/apk/release/app-release.apk

# 4. Open the companion remote from any phone or computer on the same Wi-Fi
open http://Android-2.local:8080
```

- **Hardware Deep Dive:** see [`docs/HARDWARE.md`](docs/HARDWARE.md) for verified `sysfs` nodes, `pq_default.ini` flags, and Amlogic T950S reverse-engineering notes.
- **Windows PC Companion (Gaming + Remote Stremio Server):** run [`scripts/windows_cinema_setup.ps1`](scripts/windows_cinema_setup.ps1) in an elevated PowerShell prompt to install Sunshine + Stremio Service + private LAN firewall rules automatically.
- **Dedicated Spare Android Remote:** run [`scripts/setup_android_remote.sh`](scripts/setup_android_remote.sh) to turn any old Android phone into a fullscreen kiosk controller.
- **Contributing & AI Agents:** see [`CONTRIBUTING.md`](CONTRIBUTING.md) and [`AGENTS.md`](AGENTS.md) for architecture guardrails, design rules, and build/verification commands.

---

## Credits & Attribution

- Launcher core forked from the lightweight open-source [`Gathin23/cleanyourtv`](https://github.com/Gathin23/cleanyourtv) project.
- Typography powered by open-source SIL OFL [`Syne`](https://github.com/google/fonts/tree/main/ofl/syne) (Bonjour Monde) & [`IBM Plex Mono`](https://github.com/IBM/plex).
- Desktop streaming powered by [`Sunshine`](https://github.com/LizardByte/Sunshine) + [`Moonlight`](https://github.com/moonlight-stream/moonlight-android).
