#!/usr/bin/env bash
set -euo pipefail

ADB_TARGET="${1:-192.168.1.141:33289}"
ADB="adb -s $ADB_TARGET"

PACKAGES=(
  com.jixin.launcher5
  com.jixin.ota
  com.jixin.analytics
  com.jixin.dispatcher
  com.jixin.factorytest
  com.jixin.guide
  com.jixin.music
  com.jixin.filebrowser
  com.jixin.btspeaker
  com.eshare.receiver.tv
  com.eshare.sdk.server
  com.google.android.tvrecommendations
  com.google.android.tvlauncher
  com.google.android.youtube.tv
  com.android.vending
  com.google.android.gms
  com.google.android.gsf
  com.android.adservices.api
  com.android.ondevicepersonalization.services
  com.android.printspooler
  com.android.dreams.basic
  com.droidlogic.exoplayer2.demo
  com.droidlogic.imageplayer
  com.droidlogic.mediacenter
  com.android.mgstv
)

echo "=== Restoring stock packages on $ADB_TARGET ==="
for pkg in "${PACKAGES[@]}"; do
  $ADB shell "pm enable $pkg" 2>&1 || true
done

echo "=== Restoring stock display, animations, DNS & Home ==="
$ADB shell "wm size 1280x720"
$ADB shell "wm density 200"
$ADB shell "settings put global private_dns_mode off"
$ADB shell "settings put global window_animation_scale 1.0"
$ADB shell "settings put global transition_animation_scale 1.0"
$ADB shell "settings put global animator_duration_scale 1.0"
$ADB shell "cmd package set-home-activity com.jixin.launcher5/.MainActivity" || true

echo "=== Restoring original keystone & removing /vendor overlay customizations ==="
$ADB shell 'su 0 setprop persist.vendor.hwc.keystone "56.17901,31.60074,1863.8209,31.60074,1849.4208,1048.3993,70.57902,1048.3993"'
$ADB shell 'su 0 sh -c "
rm -f /vendor/bin/aleix_boot.sh /vendor/bin/aleix_bridge.sh /vendor/bin/aleix_cmd.sh /vendor/etc/init/aleix_cinema.rc /data/local/tmp/aleix_pq.conf
sed -i \"s/^ro\\.surface_flinger\\.max_graphics_width=1920/ro.surface_flinger.max_graphics_width=1280/\" /vendor/build.prop 2>/dev/null || true
sed -i \"s/^ro\\.surface_flinger\\.max_graphics_height=1080/ro.surface_flinger.max_graphics_height=720/\" /vendor/build.prop 2>/dev/null || true
sed -i \"s/^ro\\.sf\\.lcd_density=.*/ro.sf.lcd_density=240/\" /vendor/build.prop 2>/dev/null || true
sed -i \"s/TV meson8 1080p/TV meson8 720p/\" /vendor/etc/mesondisplay.cfg 2>/dev/null || true
# Note: LowRamOverlay.apk backup is in backup/state/LowRamOverlay.apk (a factory reset also clears /product overlay)
"'

echo "Stock state restored. Reboot the projector to finish restoring stock 720p."
