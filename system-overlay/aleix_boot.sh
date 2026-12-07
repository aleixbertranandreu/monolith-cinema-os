#!/system/bin/sh
export PATH=/system/bin:/vendor/bin:/system/xbin
# Aleix Cinema OS — Boot-time tuning, PQ restoration & lightweight root command bridge
# Runs as root on sys.boot_completed=1 via /vendor/etc/init/aleix_cinema.rc

LOG=/data/local/tmp/aleix_boot.log
echo "=== Aleix Cinema Boot $(date) ===" > "$LOG"

# 1. CPU governor: schedutil (cool idle, instant 1.464GHz burst)
for gov in /sys/devices/system/cpu/cpu*/cpufreq/scaling_governor; do
  echo schedutil > "$gov" 2>/dev/null || true
done

# 2. ZRAM zstd (640MB) for maximum usable RAM on 1GB hardware
if ! grep -q "\[zstd\]" /sys/block/zram0/comp_algorithm 2>/dev/null; then
  swapoff /dev/block/zram0 2>/dev/null || true
  echo 1 > /sys/block/zram0/reset 2>/dev/null || true
  echo zstd > /sys/block/zram0/comp_algorithm 2>/dev/null || true
  echo 671088640 > /sys/block/zram0/disksize 2>/dev/null || true
  mkswap /dev/block/zram0 >/dev/null 2>&1 || true
  swapon -p 100 /dev/block/zram0 2>/dev/null || true
fi

# 3. VM & animation tuning
echo 100 > /proc/sys/vm/swappiness
echo 60 > /proc/sys/vm/vfs_cache_pressure
echo 0 > /proc/sys/vm/page-cluster
settings put global window_animation_scale 0.25 2>/dev/null || true
settings put global transition_animation_scale 0.25 2>/dev/null || true
settings put global animator_duration_scale 0.25 2>/dev/null || true
device_config put activity_manager max_cached_processes 6 2>/dev/null || true

# 3b. Enforce TRUE native 1920x1080 @ 320dpi (exact 2.0x integer pixel scale = 960x540dp for 3m!)
settings delete global display_size_forced 2>/dev/null || true
wm size reset 2>/dev/null || true
wm density 320 2>/dev/null || true

# 4. World-writable hardware PQ nodes, bridge auth token & config for live Aleix Cinema Picture Studio
chmod 0755 /data/local/tmp 2>/dev/null || true
mkdir -p /data/local/tmp/aleix_bridge
if [ ! -f /data/local/tmp/aleix_bridge/token ]; then
  cat /proc/sys/kernel/random/uuid > /data/local/tmp/aleix_bridge/token
fi
UID_NUM=$(dumpsys package com.gathin.tvhome 2>/dev/null | grep -m1 "userId=" | sed 's/.*userId=\([0-9]*\).*/\1/')
if [ -n "$UID_NUM" ]; then
  chown "$UID_NUM:$UID_NUM" /data/local/tmp/aleix_bridge /data/local/tmp/aleix_bridge/token 2>/dev/null || true
  chmod 0700 /data/local/tmp/aleix_bridge 2>/dev/null || true
  chmod 0600 /data/local/tmp/aleix_bridge/token 2>/dev/null || true
fi
chmod 0666 /sys/class/amvecm/brightness /sys/class/amvecm/contrast /sys/class/amvecm/saturation_hue \
  /sys/class/amvecm/lc /sys/class/amvecm/pq_user_set /sys/class/amvecm/pc_mode \
  /sys/class/amvecm/hdr_tmo /sys/class/video/aisr_en 2>/dev/null || true
# Ensure backlight is ON on boot (active-low 0 = ON)
echo 0 > /sys/class/jixin-misc/lcd_bl_en 2>/dev/null || true

# 5. Apply saved Aleix PQ profile (defaults to Cinema 3m calibrated profile)
PQ_CONF=/data/local/tmp/aleix_pq.conf
if [ ! -f "$PQ_CONF" ]; then
  cat << 'EOF' > "$PQ_CONF"
PROFILE=cinema
BRIGHTNESS=-6
CONTRAST=14
SATURATION=1.12
LC=1
BLK_EXT=1
AISR=1
PC_MODE=0
EOF
fi
chmod 0666 "$PQ_CONF" 2>/dev/null || true
. "$PQ_CONF"
echo "${BRIGHTNESS:-0}" > /sys/class/amvecm/brightness 2>/dev/null || true
echo "${CONTRAST:-0}" > /sys/class/amvecm/contrast 2>/dev/null || true
if [ "${LC:-1}" = "1" ]; then
  echo lc enable > /sys/class/amvecm/lc 2>/dev/null || true
else
  echo lc disable > /sys/class/amvecm/lc 2>/dev/null || true
fi
if [ "${BLK_EXT:-1}" = "1" ]; then
  echo blk_ext_en > /sys/class/amvecm/pq_user_set 2>/dev/null || true
else
  echo blk_ext_dis > /sys/class/amvecm/pq_user_set 2>/dev/null || true
fi
echo "${AISR:-1}" > /sys/class/video/aisr_en 2>/dev/null || true
setprop persist.vendor.sys.aipq true 2>/dev/null || true
setprop persist.sys.sf.color_saturation "${SATURATION:-1.08}" 2>/dev/null || true
service call SurfaceFlinger 1022 f "${SATURATION:-1.08}" >/dev/null 2>&1 || true

# 6. Restore custom 4-corner keystone if saved, keep PWA foreground service un-killable & ADB ready
if [ -f /data/local/tmp/aleix_keystone.conf ]; then
  setprop persist.vendor.hwc.keystone "$(cat /data/local/tmp/aleix_keystone.conf)" 2>/dev/null || true
fi
dumpsys deviceidle whitelist +com.gathin.tvhome >/dev/null 2>&1 || true
am start-foreground-service -n com.gathin.tvhome/.remote.AleixRemoteService >/dev/null 2>&1 || true
setprop persist.adb.tls_server.enable 1 2>/dev/null || true

echo "Boot tuning complete: profile=$PROFILE bright=$BRIGHTNESS contrast=$CONTRAST sat=$SATURATION" >> "$LOG"
