#!/usr/bin/env bash
set -euo pipefail

ADB_TARGET="${1:-192.168.1.141:33289}"
ADB="adb -s $ADB_TARGET"

# Reversible debloat list for NK-TV350009 (Amlogic T950S, Android 13, 1GB RAM)
# NOTE: com.jixin.launcher5 is disabled only AFTER Aleix Cinema Launcher is installed & set as HOME.
PACKAGES=(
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

echo "=== Disabling bloatware & telemetry on $ADB_TARGET ==="
for pkg in "${PACKAGES[@]}"; do
  out=$($ADB shell "pm disable-user --user 0 $pkg" 2>&1 || true)
  echo "  $pkg -> $out"
done

echo "=== Enabling AdGuard Private DNS ==="
$ADB shell "settings put global private_dns_mode hostname"
$ADB shell "settings put global private_dns_specifier dns.adguard-dns.com"

echo "=== Stopping any lingering disabled processes ==="
for pkg in "${PACKAGES[@]}"; do
  $ADB shell "am force-stop $pkg" 2>/dev/null || true
done

echo "Done."
