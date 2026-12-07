# Contributing to Monolith Cinema OS

Thank you for helping improve open-source software for budget Amlogic Android projectors.

## Development Principles

1. **Respect the 1 GB RAM envelope**: Keep the launcher's `TOTAL PSS` under `38 MB` (`dumpsys meminfo com.gathin.tvhome`). Avoid full-screen blur passes, `ARGB_8888` wallpaper bitmaps, or background services that leak memory.
2. **Non-destructive by default**: All vendor/product modifications should be reversible (`pm disable-user`, Android overlayfs) and documented in `scripts/restore.sh`.
3. **Never break physical hardware controls**: Test physical IR remote keys (Power, Volume, Electronic Focus `F+`/`F-`) before submitting package debloat changes.
4. **Cohesive architectural design**: Follow the design rules in [`AGENTS.md`](AGENTS.md) — self-hosted `Geist` + `Geist Mono`, Double-Bezel machined surfaces, zero third-party APK logos on the home grid, and zero emojis.

## Reporting a New Projector Board

Have another Amlogic T950S / T950D4 / Allwinner H713 projector? Open a **Device Compatibility Report** issue with:
- `getprop ro.product.board`, `ro.build.version.release`, `ro.sf.lcd_density`
- `wm size` and `ls /sys/class/` (especially motor, backlight, and `amvecm` nodes)
- Output of `ls /product/overlay/`

## Pull Requests

1. Fork the repository and create a descriptive feature branch.
2. Build and verify locally:
   ```bash
   cd aleix-cinema
   ./gradlew assembleRelease --no-daemon
   ```
3. Verify shell syntax on any modified scripts (`sh -n system-overlay/*.sh scripts/*.sh`).
4. Include before/after screenshots (`adb exec-out screencap -p`) for UI changes.
