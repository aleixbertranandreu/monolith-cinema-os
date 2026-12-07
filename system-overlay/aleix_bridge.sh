#!/system/bin/sh
export PATH=/system/bin:/vendor/bin:/system/xbin
# Aleix Cinema OS — Ultra-lightweight (<500KB RAM) allow-listed root command bridge
# Listens on private FIFO owned by com.gathin.tvhome so ONLY Aleix Cinema Launcher can send commands.

CMD_DIR=/data/local/tmp/aleix_bridge
CMD_IN="$CMD_DIR/cmd.in"
PQ_CONF=/data/local/tmp/aleix_pq.conf
SAVED_KEYSTONE="56.17901,31.60074,1863.8209,31.60074,1849.4208,1048.3993,70.57902,1048.3993"

mkdir -p "$CMD_DIR"
chmod 0755 /data/local/tmp 2>/dev/null || true
rm -f "$CMD_IN"
mkfifo "$CMD_IN"
chmod 0777 "$CMD_DIR"
chmod 0666 "$CMD_IN"

sync_perms() {
  UID_NUM=$(dumpsys package com.gathin.tvhome 2>/dev/null | grep -m1 "userId=" | sed 's/.*userId=\([0-9]*\).*/\1/')
  if [ -n "$UID_NUM" ]; then
    chown "$UID_NUM:$UID_NUM" "$CMD_DIR" "$CMD_IN" 2>/dev/null || true
    chmod 0700 "$CMD_DIR" 2>/dev/null || true
    chmod 0600 "$CMD_IN" 2>/dev/null || true
  fi
}

save_pq() {
  cat << EOF > "$PQ_CONF"
PROFILE=$1
BRIGHTNESS=$2
CONTRAST=$3
SATURATION=$4
LC=$5
BLK_EXT=$6
AISR=$7
PC_MODE=$8
EOF
  chmod 0666 "$PQ_CONF"
}

apply_pq() {
  echo "$2" > /sys/class/amvecm/brightness 2>/dev/null || true
  echo "$3" > /sys/class/amvecm/contrast 2>/dev/null || true
  if [ "$5" = "1" ]; then echo lc enable > /sys/class/amvecm/lc 2>/dev/null || true; else echo lc disable > /sys/class/amvecm/lc 2>/dev/null || true; fi
  if [ "$6" = "1" ]; then echo blk_ext_en > /sys/class/amvecm/pq_user_set 2>/dev/null || true; else echo blk_ext_dis > /sys/class/amvecm/pq_user_set 2>/dev/null || true; fi
  echo "$7" > /sys/class/video/aisr_en 2>/dev/null || true
  setprop persist.sys.sf.color_saturation "$4" 2>/dev/null || true
  service call SurfaceFlinger 1022 f "$4" >/dev/null 2>&1 || true
  save_pq "$1" "$2" "$3" "$4" "$5" "$6" "$7" "$8"
}

sync_perms
(sleep 12; sync_perms) &

while true; do
  while IFS= read -r line; do
    [ -z "$line" ] && continue
    cmd="${line%% *}"
    arg="${line#* }"
    [ "$cmd" = "$line" ] && arg=""
    case "$cmd" in
      key)
        case "$arg" in
          ''|*[!0-9]*) ;;
          *) input keyevent "$arg" >/dev/null 2>&1 & ;;
        esac
        ;;
      tap)
        set -- $arg
        input tap "$1" "$2" >/dev/null 2>&1 &
        ;;
      swipe)
        set -- $arg
        input swipe "$1" "$2" "$3" "$4" "${5:-120}" >/dev/null 2>&1 &
        ;;
      text)
        input text "$arg" >/dev/null 2>&1 &
        ;;
      pq_profile)
        case "$arg" in
          cinema)
            apply_pq cinema -4 8 1.08 1 1 1 0
            echo 1 > /sys/class/jixin-misc/standard_mode 2>/dev/null || true
            ;;
          night)
            apply_pq night -12 4 0.96 1 1 1 0
            echo 1 > /sys/class/jixin-misc/energy_saving_mode 2>/dev/null || true
            ;;
          vivid)
            apply_pq vivid 4 14 1.18 1 1 1 1
            echo 1 > /sys/class/jixin-misc/highlight_mode 2>/dev/null || true
            ;;
          neutral)
            apply_pq neutral 0 0 1.00 0 0 0 0
            echo 1 > /sys/class/jixin-misc/standard_mode 2>/dev/null || true
            ;;
        esac
        ;;
      pq_custom)
        set -- $arg
        apply_pq custom "${1:-0}" "${2:-0}" "${3:-1.0}" "${4:-1}" "${5:-1}" "${6:-1}" 0
        ;;
      lamp)
        case "$arg" in
          standard) echo 0 > /sys/class/jixin-misc/music_mode 2>/dev/null || true; echo 1 > /sys/class/jixin-misc/standard_mode 2>/dev/null || true; echo 1 > /sys/class/jixin-misc/lcd_bl_en 2>/dev/null || true ;;
          highlight) echo 0 > /sys/class/jixin-misc/music_mode 2>/dev/null || true; echo 1 > /sys/class/jixin-misc/highlight_mode 2>/dev/null || true; echo 1 > /sys/class/jixin-misc/lcd_bl_en 2>/dev/null || true ;;
          eco) echo 0 > /sys/class/jixin-misc/music_mode 2>/dev/null || true; echo 1 > /sys/class/jixin-misc/energy_saving_mode 2>/dev/null || true; echo 1 > /sys/class/jixin-misc/lcd_bl_en 2>/dev/null || true ;;
          off) echo 1 > /sys/class/jixin-misc/music_mode 2>/dev/null || true; echo 0 > /sys/class/jixin-misc/lcd_bl_en 2>/dev/null || true ;;
          on) echo 0 > /sys/class/jixin-misc/music_mode 2>/dev/null || true; echo 1 > /sys/class/jixin-misc/lcd_bl_en 2>/dev/null || true ;;
        esac
        ;;
      focus)
        case "$arg" in
          in)
            echo 1 > /sys/class/jixin-motor/len_goforward 2>/dev/null || true
            sleep 0.18
            echo 1 > /sys/class/jixin-motor/motor_stop 2>/dev/null || true
            ;;
          out)
            echo 1 > /sys/class/jixin-motor/len_goback 2>/dev/null || true
            sleep 0.18
            echo 1 > /sys/class/jixin-motor/motor_stop 2>/dev/null || true
            ;;
          stop)
            echo 1 > /sys/class/jixin-motor/motor_stop 2>/dev/null || true
            ;;
        esac
        ;;
      keystone)
        case "$arg" in
          saved) setprop persist.vendor.hwc.keystone "$SAVED_KEYSTONE" ;;
          zero)  setprop persist.vendor.hwc.keystone "0,0,1920,0,1920,1080,0,1080" ;;
        esac
        ;;
      freeram)
        am kill-all >/dev/null 2>&1 || true
        sync
        echo 3 > /proc/sys/vm/drop_caches 2>/dev/null || true
        ;;
      install_apk)
        case "$arg" in
          /sdcard/Download/*.apk|/storage/emulated/0/Download/*.apk|/data/local/tmp/*.apk)
            pm install -r "$arg" > "$CMD_DIR/last_install.txt" 2>&1 &
            ;;
        esac
        ;;
      airplay)
        case "$arg" in
          start) monkey -p io.github.jqssun.airplay -c android.intent.category.LAUNCHER 1 >/dev/null 2>&1 || true ;;
          stop)  am force-stop io.github.jqssun.airplay >/dev/null 2>&1 || true ;;
        esac
        ;;
      reboot)
        svc power reboot >/dev/null 2>&1 || reboot
        ;;
      sleep)
        input keyevent 223 >/dev/null 2>&1 || true
        ;;
      sync_perms)
        sync_perms
        ;;
    esac
  done < "$CMD_IN"
done
