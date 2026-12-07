# AGENTS.md — Engineering Guide for AI Coding Agents

This repository transforms a budget **Amlogic T950S (`txhd2`) Android 13 LCD projector** (1 GB RAM / 8 GB eMMC / native 1920×1080 LVDS panel) into a bespoke, ultra-lightweight home-cinema appliance (**Monolith Cinema OS** / **Aleix Cinema OS**) with an embedded HTTP server (`:8080`) and companion multi-platform PWA remote.

---

## 1. Repository Layout

- `aleix-cinema/` — Android TV launcher & always-on remote control daemon (Java 17, Gradle 8.9, Android SDK 34, forked from `Gathin23/cleanyourtv`).
  - `app/src/main/java/com/gathin/tvhome/MainActivity.java` — Main 1080p TV UI, architectural header, monospace telemetry strip, live studio theme listener.
  - `app/src/main/java/com/gathin/tvhome/AppAdapter.java` — Pure typographic Double-Bezel monolith tiles (no third-party APK logos).
  - `app/src/main/java/com/gathin/tvhome/DockDecoration.java` — Double-Bezel architectural tray framing the primary row.
  - `app/src/main/java/com/gathin/tvhome/remote/AleixRemoteService.java` — Un-killable `START_STICKY` Foreground Service (`isForeground=true`, `oom_score_adj=200`).
  - `app/src/main/java/com/gathin/tvhome/remote/AleixRemoteServer.java` — Zero-dependency embedded HTTP + mDNS (`AleixCinema`) server on `:8080`, streaming binary uploads (<20 KB RAM).
  - `app/src/main/java/com/gathin/tvhome/remote/AleixBridge.java` — Hardware/sysfs/ADB-free IPC bridge to localhost root daemon (`127.0.0.1:8089`).
  - `app/src/main/java/com/gathin/tvhome/remote/AleixStudioTheme.java` — 5 zero-RAM GPU studio palettes (`leica`, `platinum`, `sage`, `sand`, `monochrome`), `RGB_565` custom wallpaper processor (<=1 MB RAM), PC/Stremio TCP prober.
  - `app/src/main/assets/pwa/` — Offline-first companion PWA (`index.html`, `manifest.json`, `icon.svg`, self-hosted `Geist` + `Geist Mono` `.woff2`).
- `system-overlay/` — Non-destructive Android overlayfs boot scripts deployed to `/vendor/etc/init/` and `/vendor/bin/`:
  - `aleix_cinema.rc` — Init trigger (`sys.boot_completed=1`) starting boot tuning and the authenticated `toybox nc -L` bridge (`127.0.0.1:8089`).
  - `aleix_boot.sh` — CPU `schedutil`, 640 MB ZRAM `zstd`, true `1920x1080 @ 320 dpi`, `amvecm` hardware PQ restoration, custom keystone restore, `deviceidle whitelist`, and `AleixRemoteService` launch.
  - `aleix_cmd.sh` — Token-authenticated per-connection root command handler (`key`, `tap`, `swipe`, `text`, `pq_profile`, `pq_custom`, `lamp`, `focus`, `keystone`, `stremio_server`, `freeram`, `install_apk`, `airplay`, `sleep`, `reboot`).
- `scripts/` — Operational scripts:
  - `debloat.sh` — Reversible `pm disable-user` debloat (telemetry, plaintext HTTP OTA, ad bloat).
  - `restore.sh` — Full reversible rollback to factory packages/settings.
  - `tune_projector.sh` — Interactive/ADB display & PQ tuning helper.
  - `setup_android_remote.sh` — Turns any spare Android phone into a dedicated fullscreen remote kiosk.
  - `windows_cinema_setup.ps1` — 1-click Windows companion installer (Sunshine 1080p60 NVENC + Stremio Service `:11470` + Firewall rules).
- `docs/assets/` — Live screenshots and animated showcase assets for `README.md`.

---

## 2. Critical Hardware Guardrails (DO NOT VIOLATE)

1. **NEVER disable `com.jixin.dispatcher`** (`JXSystemEventService`): disabling it breaks the physical IR remote's Power button and Motorized Electronic Focus (`F+`/`F-`) buttons.
2. **Backlight polarity is ACTIVE-LOW** on `/sys/class/jixin-misc/lcd_bl_en`:
   - `0` = LED lamp **ON**
   - `1` = LED lamp **OFF** (audio-only mode)
   Never write `1` expecting the screen to turn on!
3. **1 GB RAM ceiling**:
   - Launcher `TOTAL PSS` MUST stay **<= 38 MB** (`dumpsys meminfo com.gathin.tvhome`).
   - Never enable full-screen `ARGB_8888` blur layers, animated shaders, or heavy `cinematic_home` / `ambient_glow` / `sky` overlays in 1080p.
   - Custom wallpapers MUST be downsampled to `<= 960x540` in `Bitmap.Config.RGB_565` (~1 MB RAM).
   - Keep third-party apps on `appops RUN_IN_BACKGROUND ignore` where possible so idle background RAM stays near 0 MB.
4. **Native 1920×1080 unlock requirements** (all 4 must hold):
   - Remove static RRO `/product/overlay/LowRamOverlay.apk` (which clamps `config_maxUiWidth=1280`).
   - `/vendor/build.prop`: `ro.surface_flinger.max_graphics_width=1920`, `max_graphics_height=1080`, `ro.sf.lcd_density=320`.
   - `/vendor/etc/mesondisplay.cfg`: `TV meson8 1080p`.
   - `settings delete global display_size_forced`.
5. **No FIFO IPC**: Never replace the `127.0.0.1:8089` `toybox nc -L` bridge with a POSIX FIFO (`mkfifo`); FIFOs deadlock Java's executor if the reader restarts.
6. **Hardware Video Codecs**: T950S supports HW H.264, HEVC (H.265), VP9, AC3/EAC3/DTS. **No AV1 HW decoder** — always keep Sunshine/Moonlight on `HEVC` (`hevc_mode=2`, `av1_mode=0`).
7. **mDNS over hardcoded IP**: The AIC8800 Wi-Fi driver randomizes MAC bytes on boot; prefer `http://Android-2.local:8080` over hardcoded IPs in docs/UI.

---

## 3. Build, Deploy & Verify Workflow

```bash
# 1. Build release APK (OpenJDK 17/21 + Android SDK API 34)
cd aleix-cinema
ANDROID_HOME=/path/to/android-sdk ./gradlew assembleRelease --no-daemon

# 2. Deploy over wireless ADB
adb -s <DEVICE_IP:PORT> install -r -g app/build/outputs/apk/release/app-release.apk
adb -s <DEVICE_IP:PORT> shell "su 0 sh -c 'dumpsys deviceidle whitelist +com.gathin.tvhome; am start-foreground-service -n com.gathin.tvhome/.remote.AleixRemoteService; am start -n com.gathin.tvhome/.MainActivity'"

# 3. Verify live HTTP API, foreground service protection, and RAM footprint
curl -sf http://Android-2.local:8080/api/stats
adb -s <DEVICE_IP:PORT> shell "dumpsys meminfo com.gathin.tvhome | grep 'TOTAL PSS'"
adb -s <DEVICE_IP:PORT> shell "dumpsys activity services com.gathin.tvhome | grep isForeground"
```

---

## 4. Design System Rules

Both the **1080p TV Launcher** and the **Companion PWA (`:8080`)** strictly adhere to a single **Cold Luxury / Machined Architectural** aesthetic:
- **Typography**: Self-hosted `Geist` (Light/Regular/Medium/SemiBold) + `Geist Mono` for tabular indices (`01`–`10`), telemetry, and timestamps.
- **No third-party APK icons** on the TV home screen: pure Double-Bezel architectural monolith tiles with inverted Platinum focus (`#F4F4F5` core + `#09090B` ink + single accent numeral).
- **Zero emojis** anywhere in Launcher UI, PWA markup, or JS toast messages; use monochrome `1.5px` SVG geometric primitives in the PWA.
- **No generic AI neon blue/purple glows**: matte obsidian `#09090B` canvas + restrained studio luminance + one disciplined accent per palette (`leica`, `platinum`, `sage`, `sand`, `monochrome`).

---

## 5. Privacy & Repository Hygiene

- **Never commit** `backup/`, `*.img`, `apks/`, `android-sdk/`, personal photos (`/*.jpeg`), tokens, or private Stremio credentials.
- All user-specific network IPs in scripts/config should remain easily overridable at runtime from the PWA (`:8080`).
