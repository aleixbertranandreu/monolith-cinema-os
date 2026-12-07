# Aleix Cinema OS (NK-TV350009 · Amlogic T950S)

Custom ultra-lightweight cinema operating environment, hardware image calibration, and multiplatform PWA remote built for the **NK-TV350009** Android 13 LCD projector (**Amlogic T950S**, real **1920×1080 LVDS** panel, **1 GB RAM / 8 GB ROM**, Wi-Fi 6 5 GHz).

## What's Inside

- **[`aleix-cinema/`](aleix-cinema/)** — Fork of [`Gathin23/cleanyourtv`](https://github.com/Gathin23/cleanyourtv) (MIT, pure Java, ~30 MB RAM total) customized as **Aleix Cinema** for 3 m viewing distance, with:
  - Apple TV-style dark cinematic home, personalized header (`Aleix · Cinema`), 5-column crisp 1080p grid, built-in Ambient Clock screensaver, and Bluetooth gamepad passthrough.
  - Embedded zero-dependency HTTP server (`:8080` + mDNS `AleixCinema._http._tcp`) serving the multiplatform **Aleix Remote PWA** (`assets/pwa/`) for **iPhone**, **Laptop**, and a **dedicated spare Android phone**.
  - Live hardware control bridge (`AleixBridge.java` → `aleix_bridge.sh`) for D-Pad/trackpad/keyboard input, **Amlogic `amvecm`** picture profiles (Cine / Noche / Vivo / Neutro + live sliders), **motorized optical focus** (`jixin-motor`), **lamp modes** (including lamp-off Music Mode), **Keystone toggle** (saved angled geometry vs flat `0`), **AirPlay 2 on-demand**, RAM cleaner, and APK/media upload & deletion.
- **[`system-overlay/`](system-overlay/)** — Non-destructive `/vendor` overlayfs customizations:
  - Unlocks native **`1920×1080 @ 320 dpi`** SurfaceFlinger graphics (fixing the factory 720p clamp on a 1080p panel).
  - Persistent boot tuning (`aleix_cinema.rc`, `aleix_boot.sh`, `aleix_bridge.sh`): CPU `schedutil`, **ZRAM `zstd`** (640 MB), `amvecm` Cinema profile restoration, and `< 500 KB` allow-listed root command FIFO.
- **[`scripts/`](scripts/)** — Fully reversible management scripts:
  - `debloat.sh` — Disables Chinese OTA/telemetry (`com.jixin.ota`, `analytics`, `dispatcher`), EShare bloat, and heavy Google background services + enables AdGuard Private DNS.
  - `tune_projector.sh` — Applies `schedutil`, `zstd` ZRAM, VM tuning, and fast animations on demand.
  - `restore.sh` — Reverts every package, setting, keystone, and `/vendor` overlay tweak back to stock.
  - `setup_android_remote.sh` — Turns a spare Android phone into a dedicated fullscreen remote for the PWA.

## Quick Access

- **PWA Remote (iPhone / Laptop / Android):** `http://<PROJECTOR_IP>:8080`
- **Laptop Gaming & Screen Mirroring:** Launch **Sunshine** (`~/.local/bin/sunshine` or *"Sunshine (Aleix Cinema Stream)"* in your app menu) and open **Moonlight** on the projector (or tap **Jugar / Portátil** in the PWA).
- **Backup:** Raw partition dumps (`backup/`, 325 MB) are strictly gitignored and kept locally only.
