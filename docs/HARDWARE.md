# Hardware Reverse-Engineering Notes — Amlogic T950S (`txhd2` / NK-TV350009)

This document records the exact kernel nodes, overlay quirks, and hardware behaviors discovered while building **Monolith Cinema OS** on an `NK-TV350009` budget Android 13 LCD projector.

---

## 1. Platform Summary

| Component | Specification |
| :--- | :--- |
| **SoC** | Amlogic T950S (`txhd2`, `t950s_be311`, Quad-core ARMv7l Cortex-A53 @ 1.464 GHz) |
| **Memory** | 1 GB DDR (`958 MB` usable) + `640 MB` `zstd` ZRAM |
| **Storage** | 8 GB eMMC (`~4.0 GB` `/data`, `~1.0 GB` free user space) |
| **Display Panel** | Native `1920×1080` dual-port 8-bit LVDS LCD (`180 ANSI lm`) |
| **Optics** | Motorized electronic focus stepper (`/sys/class/jixin-motor/`) |
| **Wireless** | AIC8800 Wi-Fi 6 (5 GHz) + Bluetooth |
| **Android Build** | Android 13 (`API 33`), `userdebug`, unlocked bootloader, SELinux `Disabled` |
| **Hardware Codecs** | HW H.264, HEVC (H.265), VP9, AC3, EAC3, DTS, DTS-HD (**No HW AV1**) |

---

## 2. Breaking the 4-Layer 720p UI Clamp

Out of the box, `wm size` reported `Physical size: 1920x1080` with `Override size: 1280x720`, and `wm size reset` snapped back to 720p on reboot. Four independent layers enforced the clamp:

1. **Static RRO APK**: `/product/overlay/LowRamOverlay.apk` overrode `integer/config_maxUiWidth` to `1280`. Removing it via `/product` overlayfs (backed up locally first) lifted the framework cap.
2. **SurfaceFlinger vendor properties** (`/vendor/build.prop`):
   ```ini
   ro.surface_flinger.max_graphics_width=1920
   ro.surface_flinger.max_graphics_height=1080
   ro.sf.lcd_density=320
   ```
3. **Meson display config** (`/vendor/etc/mesondisplay.cfg`): changed from `TV meson8 720p` to `TV meson8 1080p`.
4. **Global settings override**: `settings delete global display_size_forced`.

At `1920×1080 @ 320 dpi`, Android computes an exact `2.0×` integer pixel scale (`960×540 dp`), eliminating sub-pixel font blurring at a 3-meter viewing distance.

---

## 3. Verified `sysfs` Control Nodes

### Motorized Electronic Focus (`/sys/class/jixin-motor/`)
- `len_goforward` (`echo 1`) — move lens forward
- `len_goback` (`echo 1`) — move lens backward
- `motor_stop` (`echo 1`) — halt stepper motor
- `motor_position` (read-only) — current integer step position

### LED Lamp / Backlight (`/sys/class/jixin-misc/`)
> **WARNING — ACTIVE-LOW POLARITY:**
> - `echo 0 > /sys/class/jixin-misc/lcd_bl_en` → **LED Lamp ON**
> - `echo 1 > /sys/class/jixin-misc/lcd_bl_en` → **LED Lamp OFF** (Audio-only mode)

### Amlogic Hardware PQ Engine (`/sys/class/amvecm/` & `/mnt/vendor/odm_ext/etc/tvconfig/pq/pq_default.ini`)
Factory firmware disabled key hardware PQ blocks in `pq_default.ini`. Enabling:
- `pq.sharpness1.en=1`
- `pq.amvecm.basic.withOSD.en=1`
- `pq.contrast.rgb.en=1`
- `pq.contrast.rgb.withOSD.en=1`
- `pq.BlackExtension.en=1`
- `pq.gamma.en=1`

unlocks real-time control via:
- `/sys/class/amvecm/brightness` (`-30` to `+30`)
- `/sys/class/amvecm/contrast` (`-30` to `+30`)
- `/sys/class/amvecm/lc` (`lc enable` / `lc disable`)
- `/sys/class/amvecm/pq_user_set` (`blk_ext_en` / `blk_ext_dis`)
- `/sys/class/video/aisr_en` (`1` / `0`)
- SurfaceFlinger saturation: `service call SurfaceFlinger 1022 f <float>`

### 4-Corner Hardware Keystone
Controlled live via vendor HWC property:
```sh
setprop persist.vendor.hwc.keystone "x1,y1,x2,y2,x3,y3,x4,y4"
# Native zero distortion (maximum optical sharpness):
setprop persist.vendor.hwc.keystone "0,0,1920,0,1920,1080,0,1080"
```

---

## 4. Pitfalls & Gotchas

- **IR Remote Power & Focus Dependency:** `com.jixin.dispatcher` (`JXSystemEventService`) intercepts the IR remote's Power and Focus (`F+`/`F-`) scancodes. Disabling it disables both physical keys.
- **AIC8800 MAC Randomization:** The Wi-Fi driver regenerates the last two MAC octets (`88:00:33:77:XX:XX`) on cold boot regardless of Android `MacRandomizationSetting`. Use mDNS (`http://Android-2.local:8080`) rather than static DHCP leases.
- **Plaintext Factory OTA:** `com.jixin.ota` periodically polls a hardcoded Chinese IP over unencrypted HTTP (`:80`). Disabled reversibly in `scripts/debloat.sh`.
- **No FIFO IPC:** POSIX FIFOs deadlock Java's worker pool if the root shell daemon restarts. The system uses a per-connection `toybox nc -4 -s 127.0.0.1 -p 8089 -L /vendor/bin/aleix_cmd.sh` TCP bridge authenticated by a `0600` UUID token owned by the launcher UID.
