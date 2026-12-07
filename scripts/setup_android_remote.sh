#!/usr/bin/env bash
set -euo pipefail

# Configure a spare Android phone as a permanent fullscreen remote for Aleix Cinema OS
# Usage: ./scripts/setup_android_remote.sh <PROJECTOR_IP> [PHONE_ADB_SERIAL]

PROJECTOR_IP="${1:-192.168.1.141}"
PHONE_SERIAL="${2:-}"
ADB_CMD="adb"
if [ -n "$PHONE_SERIAL" ]; then
  ADB_CMD="adb -s $PHONE_SERIAL"
fi

URL="http://${PROJECTOR_IP}:8080"
echo "=== Configuring spare Android phone as Aleix Cinema Remote ($URL) ==="
$ADB_CMD wait-for-device

# Keep screen awake while plugged in on bedside charger + dim gracefully
$ADB_CMD shell "svc power stayon usb"
$ADB_CMD shell "settings put system screen_off_timeout 1800000"

# Open Aleix Cinema PWA directly in Chrome/default browser
$ADB_CMD shell "am start -a android.intent.action.VIEW -d '$URL'"

echo ""
echo "Listo! En el móvil Android:"
echo "  1. Pulsa menú (⋮) en Chrome -> 'Añadir a pantalla de inicio' -> 'Instalar'."
echo "  2. Abre el icono 'Aleix Cinema' desde el escritorio (se abrirá a pantalla completa sin barra del navegador)."
echo "  3. Opcional: fija la pantalla (App Pinning) para dejarlo como mando permanente."
