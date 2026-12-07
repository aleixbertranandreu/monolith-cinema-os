#!/usr/bin/env bash
set -euo pipefail

ADB_TARGET="${1:-192.168.1.141:33289}"
ADB="adb -s $ADB_TARGET"

echo "=== Applying CPU, ZRAM (zstd), VM, and animation tuning ==="
$ADB shell 'su 0 sh -c '\''
# 1. CPU governor: schedutil (lower idle heat/noise, instant boost to 1.464GHz)
for gov in /sys/devices/system/cpu/cpu*/cpufreq/scaling_governor; do
  echo schedutil > "$gov" 2>/dev/null || true
done

# 2. Reconfigure ZRAM to zstd (~640MB) for far better effective RAM on 1GB device
if ! grep -q "\[zstd\]" /sys/block/zram0/comp_algorithm 2>/dev/null; then
  swapoff /dev/block/zram0 2>/dev/null || true
  echo 1 > /sys/block/zram0/reset 2>/dev/null || true
  echo zstd > /sys/block/zram0/comp_algorithm 2>/dev/null || true
  echo 671088640 > /sys/block/zram0/disksize 2>/dev/null || true
  mkswap /dev/block/zram0 >/dev/null 2>&1 || true
  swapon -p 100 /dev/block/zram0 2>/dev/null || true
fi

# 3. VM tuning for zstd ZRAM on 1GB RAM
echo 100 > /proc/sys/vm/swappiness
echo 60 > /proc/sys/vm/vfs_cache_pressure
echo 0 > /proc/sys/vm/page-cluster

# 4. Snappy cinema animations & low background process overhead
settings put global window_animation_scale 0.25
settings put global transition_animation_scale 0.25
settings put global animator_duration_scale 0.25
device_config put activity_manager max_cached_processes 6 2>/dev/null || true

# 5. Expose amvecm & video PQ sysfs nodes for Aleix Cinema live picture studio
chmod 0666 /sys/class/amvecm/brightness /sys/class/amvecm/contrast /sys/class/amvecm/saturation_hue /sys/class/amvecm/lc /sys/class/amvecm/pq_user_set /sys/class/amvecm/pc_mode /sys/class/amvecm/hdr_tmo /sys/class/video/aisr_en 2>/dev/null || true

echo "--- Verified State ---"
echo "CPU governor: $(cat /sys/devices/system/cpu/cpu0/cpufreq/scaling_governor)"
echo "CPU temp: $(cat /sys/class/thermal/thermal_zone0/temp)"
echo "ZRAM alg: $(cat /sys/block/zram0/comp_algorithm)"
echo "ZRAM size: $(cat /sys/block/zram0/disksize)"
free -h
'\'''
