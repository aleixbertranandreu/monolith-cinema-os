#!/system/bin/sh
export PATH=/system/bin:/vendor/bin:/system/xbin
# Aleix Cinema OS — Per-connection authenticated root command handler (invoked by toybox nc -L on 127.0.0.1:8089)

TOKEN_FILE=/data/local/tmp/aleix_bridge/token
PQ_CONF=/data/local/tmp/aleix_pq.conf
SAVED_KEYSTONE="56.17901,31.60074,1863.8209,31.60074,1849.4208,1048.3993,70.57902,1048.3993"

EXPECTED_TOKEN=$(cat "$TOKEN_FILE" 2>/dev/null)
[ -z "$EXPECTED_TOKEN" ] && exit 1

IFS= read -r raw || exit 0
# Strip trailing CR
raw="${raw%}"
tok="${raw%% *}"
rest="${raw#* }"
[ "$tok" != "$EXPECTED_TOKEN" ] && exit 1

cmd="${rest%% *}"
arg="${rest#* }"
[ "$cmd" = "$rest" ] && arg=""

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
  chmod 0666 "$PQ_CONF" 2>/dev/null || true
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

case "$cmd" in
  key)
    case "$arg" in
      ''|*[!0-9]*) ;;
      *) input keyevent "$arg" >/dev/null 2>&1 ;;
    esac
    ;;
  tap)
    set -- $arg
    input tap "$1" "$2" >/dev/null 2>&1
    ;;
  swipe)
    set -- $arg
    input swipe "$1" "$2" "$3" "$4" "${5:-120}" >/dev/null 2>&1
    ;;
  text)
    input text "$arg" >/dev/null 2>&1
    ;;
  pq_profile)
    case "$arg" in
      cinema)  apply_pq cinema -6 14 1.12 1 1 1 0 ;;
      night)   apply_pq night -14 6 0.96 1 1 1 0 ;;
      vivid)   apply_pq vivid 2 20 1.22 1 1 1 1 ;;
      neutral) apply_pq neutral 0 0 1.00 0 0 0 0 ;;
    esac
    ;;
  pq_custom)
    set -- $arg
    apply_pq custom "${1:-0}" "${2:-0}" "${3:-1.0}" "${4:-1}" "${5:-1}" "${6:-1}" 0
    ;;
  lamp)
    # Active-low on NK-TV350009: 0 = backlight ON, 1 = backlight OFF
    case "$arg" in
      off) echo 1 > /sys/class/jixin-misc/lcd_bl_en 2>/dev/null || true ;;
      on|standard|highlight|eco) echo 0 > /sys/class/jixin-misc/lcd_bl_en 2>/dev/null || true ;;
    esac
    ;;
  focus)
    case "$arg" in
      in)
        echo 1 > /sys/class/jixin-motor/len_goforward 2>/dev/null || true
        sleep 0.15
        echo 1 > /sys/class/jixin-motor/motor_stop 2>/dev/null || true
        ;;
      out)
        echo 1 > /sys/class/jixin-motor/len_goback 2>/dev/null || true
        sleep 0.15
        echo 1 > /sys/class/jixin-motor/motor_stop 2>/dev/null || true
        ;;
      fast_in)
        echo 1 > /sys/class/jixin-motor/len_goforward 2>/dev/null || true
        sleep 0.45
        echo 1 > /sys/class/jixin-motor/motor_stop 2>/dev/null || true
        ;;
      fast_out)
        echo 1 > /sys/class/jixin-motor/len_goback 2>/dev/null || true
        sleep 0.45
        echo 1 > /sys/class/jixin-motor/motor_stop 2>/dev/null || true
        ;;
      stop)
        echo 1 > /sys/class/jixin-motor/motor_stop 2>/dev/null || true
        ;;
    esac
    ;;
  keystone)
    KS_CONF=/data/local/tmp/aleix_keystone.conf
    case "$arg" in
      saved)
        if [ -f "$KS_CONF" ]; then
          setprop persist.vendor.hwc.keystone "$(cat "$KS_CONF")"
        else
          setprop persist.vendor.hwc.keystone "$SAVED_KEYSTONE"
        fi
        ;;
      zero)  setprop persist.vendor.hwc.keystone "0,0,1920,0,1920,1080,0,1080" ;;
      *,*,*,*,*,*,*,*)
        setprop persist.vendor.hwc.keystone "$arg"
        echo "$arg" > "$KS_CONF"
        chmod 0666 "$KS_CONF" 2>/dev/null || true
        ;;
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
        pm install -r "$arg" >/data/local/tmp/aleix_bridge/last_install.txt 2>&1 &
        ;;
    esac
    ;;
  airplay)
    case "$arg" in
      start) monkey -p io.github.jqssun.airplay -c android.intent.category.LAUNCHER 1 >/dev/null 2>&1 || true ;;
      stop)  am force-stop io.github.jqssun.airplay >/dev/null 2>&1 || true ;;
    esac
    ;;
  stremio_server)
    case "$arg" in
      http://[0-9a-zA-Z.-]*:11470/)
        STREMIO_PREF=/data/data/com.stremio.one/shared_prefs/core.xml
        if [ -f "$STREMIO_PREF" ]; then
          am force-stop com.stremio.one >/dev/null 2>&1 || true
          sleep 0.4
          OWNER=$(stat -c '%u:%g' "$STREMIO_PREF" 2>/dev/null)
          TMP_XML=/data/local/tmp/stremio_core.xml.tmp
          sed "s|streamingServerUrl&quot;:&quot;[^&]*&quot;|streamingServerUrl\&quot;:\&quot;${arg}\&quot;|g" "$STREMIO_PREF" > "$TMP_XML"
          if [ -s "$TMP_XML" ]; then
            cat "$TMP_XML" > "$STREMIO_PREF"
            [ -n "$OWNER" ] && chown "$OWNER" "$STREMIO_PREF" 2>/dev/null || true
            chmod 0660 "$STREMIO_PREF" 2>/dev/null || true
          fi
          rm -f "$TMP_XML"
          echo "$arg" > /data/local/tmp/aleix_stremio_server.conf
          chmod 0666 /data/local/tmp/aleix_stremio_server.conf 2>/dev/null || true
        fi
        ;;
    esac
    ;;
  reboot)
    svc power reboot >/dev/null 2>&1 || reboot
    ;;
  sleep)
    input keyevent 223 >/dev/null 2>&1 || true
    ;;
esac
echo "OK"
