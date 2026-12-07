package com.gathin.tvhome.remote;

import android.app.ActivityManager;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.net.Uri;
import android.os.Environment;
import android.os.StatFs;
import android.util.DisplayMetrics;
import android.view.WindowManager;

import com.gathin.tvhome.ClockActivity;
import com.gathin.tvhome.MainActivity;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.FileReader;
import java.io.OutputStream;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.NetworkInterface;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.Enumeration;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Hardware, system, storage, and input bridge for Aleix Cinema OS (NK-TV350009 / Amlogic T950S).
 */
public final class AleixBridge {
    private static final String TOKEN_PATH = "/data/local/tmp/aleix_bridge/token";
    private static final String PQ_CONF_PATH = "/data/local/tmp/aleix_pq.conf";
    private static final int BRIDGE_PORT = 8089;
    private static final ExecutorService CMD_EXEC = Executors.newFixedThreadPool(2);

    private static final List<String> PRIORITY_APPS = Arrays.asList(
            "com.stremio.one",
            "org.smarttube.stable",
            "com.limelight",
            "com.maxrave.simpmusic",
            "com.netflix.mediaclient",
            "org.courville.nova",
            "org.jellyfin.androidtv",
            "io.github.jqssun.airplay",
            "com.swordfish.lemuroid",
            "com.jixin.settings5",
            "com.android.tv.settings"
    );

    private static volatile String currentKeystoneMode = "saved";
    private static volatile String currentLampMode = "standard";

    private AleixBridge() {}

    public static void sendCommand(final String line) {
        if (line == null || line.trim().isEmpty()) return;
        CMD_EXEC.execute(() -> {
            String token = readFirstLine(TOKEN_PATH);
            if (token.isEmpty()) return;
            try (Socket s = new Socket()) {
                s.connect(new InetSocketAddress("127.0.0.1", BRIDGE_PORT), 500);
                s.setSoTimeout(1500);
                OutputStream out = s.getOutputStream();
                out.write((token + " " + line + "\n").getBytes(StandardCharsets.UTF_8));
                out.flush();
                try { s.getInputStream().read(); } catch (Exception ignored) {}
            } catch (Exception ignored) {
            }
        });
    }

    public static void sendKey(int keycode) {
        if (keycode > 0 && keycode < 1000) {
            sendCommand("key " + keycode);
        }
    }

    public static void sendText(String rawText, boolean submit) {
        if (rawText == null || rawText.isEmpty()) return;
        // Android `input text` treats %s as space; strip characters that could break shell quoting
        StringBuilder safe = new StringBuilder();
        for (int i = 0; i < rawText.length(); i++) {
            char c = rawText.charAt(i);
            if (c == ' ') {
                safe.append("%s");
            } else if ((c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z')
                    || (c >= '0' && c <= '9') || c == '.' || c == '-' || c == '_'
                    || c == ':' || c == '/' || c == '?' || c == '=' || c == '@'
                    || c == '+' || c == ',') {
                safe.append(c);
            }
        }
        if (safe.length() > 0) {
            sendCommand("text " + safe);
        }
        if (submit) {
            sendCommand("key 66");
        }
    }

    public static void sendTap(int x, int y) {
        sendCommand("tap " + clamp(x, 0, 1920) + " " + clamp(y, 0, 1080));
    }

    public static void sendSwipe(int x1, int y1, int x2, int y2, int durationMs) {
        sendCommand("swipe " + clamp(x1, 0, 1920) + " " + clamp(y1, 0, 1080)
                + " " + clamp(x2, 0, 1920) + " " + clamp(y2, 0, 1080)
                + " " + clamp(durationMs, 40, 1000));
    }

    public static void applyPqProfile(String profile) {
        if (profile == null) return;
        switch (profile) {
            case "cinema":
                applyPqDirect("cinema", -6, 14, 1.12, true, true, true);
                sendCommand("pq_profile cinema");
                break;
            case "night":
                applyPqDirect("night", -14, 6, 0.96, true, true, true);
                sendCommand("pq_profile night");
                break;
            case "vivid":
                applyPqDirect("vivid", 2, 20, 1.22, true, true, true);
                sendCommand("pq_profile vivid");
                break;
            case "neutral":
                applyPqDirect("neutral", 0, 0, 1.00, false, false, false);
                sendCommand("pq_profile neutral");
                break;
        }
    }

    public static void applyPqCustom(int bright, int contrast, double sat, boolean lc, boolean blk, boolean aisr) {
        int b = clamp(bright, -50, 50);
        int c = clamp(contrast, -50, 50);
        double s = Math.max(0.5, Math.min(1.6, sat));
        applyPqDirect("custom", b, c, s, lc, blk, aisr);
        String line = String.format(Locale.US, "pq_custom %d %d %.2f %d %d %d",
                b, c, s, lc ? 1 : 0, blk ? 1 : 0, aisr ? 1 : 0);
        sendCommand(line);
    }

    private static void applyPqDirect(String profile, int b, int c, double s, boolean lc, boolean blk, boolean aisr) {
        writeSysfs("/sys/class/amvecm/brightness", String.valueOf(b));
        writeSysfs("/sys/class/amvecm/contrast", String.valueOf(c));
        writeSysfs("/sys/class/amvecm/lc", lc ? "lc enable" : "lc disable");
        writeSysfs("/sys/class/amvecm/pq_user_set", blk ? "blk_ext_en" : "blk_ext_dis");
        writeSysfs("/sys/class/video/aisr_en", aisr ? "1" : "0");
        String conf = String.format(Locale.US,
                "PROFILE=%s\nBRIGHTNESS=%d\nCONTRAST=%d\nSATURATION=%.2f\nLC=%d\nBLK_EXT=%d\nAISR=%d\nPC_MODE=%d\n",
                profile, b, c, s, lc ? 1 : 0, blk ? 1 : 0, aisr ? 1 : 0, "vivid".equals(profile) ? 1 : 0);
        writeSysfs(PQ_CONF_PATH, conf);
    }

    public static void setLampMode(String mode) {
        if (mode == null) return;
        // NOTE: On NK-TV350009 (jixin-misc), lcd_bl_en is active-low: 0 = backlight ON, 1 = backlight OFF!
        switch (mode) {
            case "standard":
                currentLampMode = "standard";
                writeSysfs("/sys/class/jixin-misc/music_mode", "0");
                writeSysfs("/sys/class/jixin-misc/lcd_bl_en", "0");
                writeSysfs("/sys/class/jixin-misc/standard_mode", "1");
                sendCommand("lamp standard");
                break;
            case "highlight":
                currentLampMode = "highlight";
                writeSysfs("/sys/class/jixin-misc/music_mode", "0");
                writeSysfs("/sys/class/jixin-misc/lcd_bl_en", "0");
                writeSysfs("/sys/class/jixin-misc/highlight_mode", "1");
                sendCommand("lamp highlight");
                break;
            case "eco":
                currentLampMode = "eco";
                writeSysfs("/sys/class/jixin-misc/music_mode", "0");
                writeSysfs("/sys/class/jixin-misc/lcd_bl_en", "0");
                writeSysfs("/sys/class/jixin-misc/energy_saving_mode", "1");
                sendCommand("lamp eco");
                break;
            case "off":
                currentLampMode = "off";
                writeSysfs("/sys/class/jixin-misc/lcd_bl_en", "1");
                sendCommand("lamp off");
                break;
            case "on":
                currentLampMode = "standard";
                writeSysfs("/sys/class/jixin-misc/music_mode", "0");
                writeSysfs("/sys/class/jixin-misc/lcd_bl_en", "0");
                sendCommand("lamp on");
                break;
        }
    }

    public static void adjustFocus(final String dir) {
        if ("in".equals(dir) || "out".equals(dir) || "fast_in".equals(dir) || "fast_out".equals(dir)) {
            final boolean forward = dir.endsWith("in");
            final int ms = dir.startsWith("fast_") ? 450 : 150;
            CMD_EXEC.execute(() -> {
                writeSysfs("/sys/class/jixin-motor/" + (forward ? "len_goforward" : "len_goback"), "1");
                try { Thread.sleep(ms); } catch (InterruptedException ignored) {}
                writeSysfs("/sys/class/jixin-motor/motor_stop", "1");
            });
        } else if ("stop".equals(dir)) {
            writeSysfs("/sys/class/jixin-motor/motor_stop", "1");
        }
    }

    public static void setKeystone(String mode) {
        if ("saved".equals(mode) || "zero".equals(mode)) {
            currentKeystoneMode = mode;
            sendCommand("keystone " + mode);
        }
    }

    public static void setKeystoneCoords(String coords) {
        if (coords != null && coords.matches("^[0-9.,]+$") && coords.split(",").length == 8) {
            currentKeystoneMode = "saved";
            sendCommand("keystone " + coords);
        }
    }

    public static void setAirplay(boolean enable) {
        sendCommand("airplay " + (enable ? "start" : "stop"));
    }

    public static void setStremioServer(Context ctx, String mode, String pcHost) {
        if (pcHost != null && !pcHost.trim().isEmpty()) {
            AleixStudioTheme.setPcHost(ctx, pcHost);
        }
        String host = AleixStudioTheme.getPcHost(ctx);
        boolean usePc = "pc".equals(mode);
        AleixStudioTheme.setStremioMode(ctx, usePc ? "pc" : "local");
        String url = usePc ? ("http://" + host + ":11470/") : "http://127.0.0.1:11470/";
        sendCommand("stremio_server " + url);
    }

    public static void freeRam() {
        sendCommand("freeram");
    }

    public static void reboot() {
        sendCommand("reboot");
    }

    public static void sleepDevice() {
        sendCommand("sleep");
    }

    public static void openAmbient(Context ctx, boolean enable) {
        Intent intent = new Intent(ctx, enable ? ClockActivity.class : MainActivity.class);
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        ctx.startActivity(intent);
    }

    public static boolean launchApp(Context ctx, String pkg) {
        if (pkg == null || pkg.trim().isEmpty()) return false;
        if ("com.android.tv.settings".equals(pkg)) {
            Intent i = new Intent().setComponent(new android.content.ComponentName(
                    "com.android.tv.settings", "com.android.tv.settings.MainSettings"));
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            try { ctx.startActivity(i); return true; } catch (Exception ignored) {}
        }
        if ("dev_settings".equals(pkg)) {
            Intent i = new Intent(android.provider.Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS);
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            try { ctx.startActivity(i); return true; } catch (Exception ignored) {}
        }
        if ("proj_focus".equals(pkg)) {
            Intent i = new Intent().setComponent(new android.content.ComponentName(
                    "com.jixin.settings5", "com.jixin.settings5.FocusSettingsActivity"));
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            try { ctx.startActivity(i); return true; } catch (Exception ignored) {}
        }
        if ("proj_brightness".equals(pkg)) {
            Intent i = new Intent().setComponent(new android.content.ComponentName(
                    "com.jixin.settings5", "com.jixin.settings5.BrightnessControlActivity"));
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            try { ctx.startActivity(i); return true; } catch (Exception ignored) {}
        }
        if ("proj_zoom".equals(pkg)) {
            Intent i = new Intent().setComponent(new android.content.ComponentName(
                    "com.jixin.settings5", "com.jixin.settings5.AspectRatioCaleActivity"));
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            try { ctx.startActivity(i); return true; } catch (Exception ignored) {}
        }
        if ("proj_keystone".equals(pkg)) {
            Intent i = new Intent().setComponent(new android.content.ComponentName(
                    "com.jixin.settings5", "com.jixin.settings5.ProjectionTypeActivity"));
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            try { ctx.startActivity(i); return true; } catch (Exception ignored) {}
        }
        if ("focus_pattern".equals(pkg)) {
            Intent i = new Intent(ctx, FocusPatternActivity.class);
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            try { ctx.startActivity(i); return true; } catch (Exception ignored) {}
        }
        PackageManager pm = ctx.getPackageManager();
        Intent intent = pm.getLeanbackLaunchIntentForPackage(pkg);
        if (intent == null) intent = pm.getLaunchIntentForPackage(pkg);
        if (intent == null) return false;
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        ctx.startActivity(intent);
        return true;
    }

    public static boolean openUrl(Context ctx, String url) {
        if (url == null || url.trim().isEmpty()) return false;
        String u = url.trim();
        if (!u.contains("://")) u = "https://" + u;
        String lower = u.toLowerCase(Locale.US);
        Uri uri = Uri.parse(u);

        // 1. Smart routing: YouTube links -> SmartTube directly
        if (lower.contains("youtube.com/") || lower.contains("youtu.be/")) {
            if (tryStart(ctx, new Intent(Intent.ACTION_VIEW, uri).setPackage("org.smarttube.stable"))) return true;
        }
        // 2. Direct streams / video files -> Nova Video Player
        if (lower.endsWith(".mp4") || lower.endsWith(".mkv") || lower.endsWith(".m3u8")
                || lower.endsWith(".webm") || lower.endsWith(".avi") || lower.endsWith(".mov")) {
            Intent vi = new Intent(Intent.ACTION_VIEW);
            vi.setDataAndType(uri, "video/*");
            vi.setPackage("org.courville.nova");
            if (tryStart(ctx, vi)) return true;
        }
        // 3. Stremio / magnet links -> Stremio
        if (lower.startsWith("stremio://") || lower.startsWith("magnet:")) {
            if (tryStart(ctx, new Intent(Intent.ACTION_VIEW, uri).setPackage("com.stremio.one"))) return true;
        }
        // 4. Generic web links -> TV Bro browser (or any system handler)
        if (tryStart(ctx, new Intent(Intent.ACTION_VIEW, uri).setPackage("com.phlox.tvwebbrowser"))) return true;
        return tryStart(ctx, new Intent(Intent.ACTION_VIEW, uri));
    }

    private static boolean tryStart(Context ctx, Intent intent) {
        try {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            ctx.startActivity(intent);
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    public static boolean playLocalFile(Context ctx, String path) {
        File f = validateUserFile(path);
        if (f == null || !f.exists()) return false;
        String lower = f.getName().toLowerCase(Locale.US);
        String mime = "video/*";
        if (lower.endsWith(".mp3") || lower.endsWith(".flac") || lower.endsWith(".wav") || lower.endsWith(".m4a")) {
            mime = "audio/*";
        } else if (lower.endsWith(".jpg") || lower.endsWith(".jpeg") || lower.endsWith(".png") || lower.endsWith(".webp")) {
            mime = "image/*";
        }
        Intent intent = new Intent(Intent.ACTION_VIEW);
        intent.setDataAndType(Uri.fromFile(f), mime);
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_GRANT_READ_URI_PERMISSION);
        try {
            ctx.startActivity(intent);
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    public static boolean installApk(String path) {
        File f = validateUserFile(path);
        if (f == null || !f.exists() || !f.getName().toLowerCase(Locale.US).endsWith(".apk")) {
            return false;
        }
        sendCommand("install_apk " + f.getAbsolutePath());
        return true;
    }

    public static boolean deleteUserFile(String path) {
        File f = validateUserFile(path);
        return f != null && f.exists() && f.isFile() && f.delete();
    }

    public static File getDownloadsDir() {
        File dir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS);
        if (!dir.exists()) dir.mkdirs();
        return dir;
    }

    public static File validateUserFile(String rawPath) {
        if (rawPath == null || rawPath.trim().isEmpty()) return null;
        try {
            File f = new File(rawPath).getCanonicalFile();
            String p = f.getAbsolutePath();
            String dl = getDownloadsDir().getCanonicalPath();
            if (p.startsWith(dl + "/") || p.startsWith("/storage/")) {
                if (p.contains("/Android/") || p.equals(dl)) return null;
                return f;
            }
        } catch (Exception ignored) {
        }
        return null;
    }

    public static JSONArray listUserFiles() {
        JSONArray arr = new JSONArray();
        addFilesFromDir(arr, getDownloadsDir(), "Interno");
        File storageRoot = new File("/storage");
        File[] mounts = storageRoot.listFiles();
        if (mounts != null) {
            for (File m : mounts) {
                String n = m.getName();
                if ("emulated".equals(n) || "self".equals(n) || !m.isDirectory() || !m.canRead()) continue;
                addFilesFromDir(arr, m, "USB (" + n + ")");
            }
        }
        return arr;
    }

    private static void addFilesFromDir(JSONArray arr, File dir, String location) {
        if (dir == null || !dir.exists() || !dir.isDirectory()) return;
        File[] files = dir.listFiles();
        if (files == null) return;
        Arrays.sort(files, (a, b) -> Long.compare(b.lastModified(), a.lastModified()));
        int count = 0;
        for (File f : files) {
            if (!f.isFile() || f.getName().startsWith(".")) continue;
            if (++count > 80) break;
            try {
                String lower = f.getName().toLowerCase(Locale.US);
                JSONObject o = new JSONObject();
                o.put("name", f.getName());
                o.put("path", f.getAbsolutePath());
                o.put("size", f.length());
                o.put("location", location);
                o.put("isApk", lower.endsWith(".apk"));
                o.put("isMedia", lower.endsWith(".mp4") || lower.endsWith(".mkv") || lower.endsWith(".avi")
                        || lower.endsWith(".mov") || lower.endsWith(".webm") || lower.endsWith(".mp3")
                        || lower.endsWith(".flac") || lower.endsWith(".jpg") || lower.endsWith(".png"));
                arr.put(o);
            } catch (Exception ignored) {
            }
        }
    }

    public static JSONArray getInstalledApps(Context ctx) {
        PackageManager pm = ctx.getPackageManager();
        Map<String, JSONObject> map = new HashMap<>();
        collectApps(pm, new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LEANBACK_LAUNCHER), map);
        collectApps(pm, new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), map);

        List<JSONObject> list = new ArrayList<>(map.values());
        Collections.sort(list, (a, b) -> {
            String pa = a.optString("pkg");
            String pb = b.optString("pkg");
            int ia = PRIORITY_APPS.indexOf(pa);
            int ib = PRIORITY_APPS.indexOf(pb);
            if (ia >= 0 && ib >= 0) return Integer.compare(ia, ib);
            if (ia >= 0) return -1;
            if (ib >= 0) return 1;
            return a.optString("name").compareToIgnoreCase(b.optString("name"));
        });

        JSONArray arr = new JSONArray();
        for (JSONObject o : list) arr.put(o);
        return arr;
    }

    private static void collectApps(PackageManager pm, Intent query, Map<String, JSONObject> map) {
        List<ResolveInfo> infos = pm.queryIntentActivities(query, 0);
        if (infos == null) return;
        for (ResolveInfo ri : infos) {
            String pkg = ri.activityInfo.packageName;
            if ("com.gathin.tvhome".equals(pkg) || map.containsKey(pkg)) continue;
            try {
                JSONObject o = new JSONObject();
                CharSequence label = ri.loadLabel(pm);
                o.put("pkg", pkg);
                o.put("name", label != null ? label.toString() : pkg);
                o.put("featured", PRIORITY_APPS.contains(pkg));
                map.put(pkg, o);
            } catch (Exception ignored) {
            }
        }
    }

    public static JSONObject getStats(Context ctx) {
        JSONObject root = new JSONObject();
        try {
            root.put("name", "Aleix Cinema");
            root.put("model", "NK-TV350009 · Amlogic T950S");
            root.put("ip", getLocalIp());

            // Memory & ZRAM
            Map<String, Long> mem = readMemInfo();
            long totalMb = mem.getOrDefault("MemTotal", 0L) / 1024L;
            long availMb = mem.getOrDefault("MemAvailable", 0L) / 1024L;
            long swapTotalMb = mem.getOrDefault("SwapTotal", 0L) / 1024L;
            long swapFreeMb = mem.getOrDefault("SwapFree", 0L) / 1024L;
            root.put("ramTotalMb", totalMb);
            root.put("ramFreeMb", availMb);
            root.put("ramUsedMb", Math.max(0, totalMb - availMb));
            root.put("zramTotalMb", swapTotalMb);
            root.put("zramUsedMb", Math.max(0, swapTotalMb - swapFreeMb));

            // CPU temp & governor
            String tempRaw = readFirstLine("/sys/class/thermal/thermal_zone0/temp");
            double tempC = 0;
            try {
                tempC = Integer.parseInt(tempRaw.trim()) / 1000.0;
            } catch (Exception ignored) {}
            root.put("cpuTempC", Math.round(tempC * 10.0) / 10.0);
            root.put("cpuGov", readFirstLine("/sys/devices/system/cpu/cpu0/cpufreq/scaling_governor"));

            // Display metrics
            WindowManager wm = (WindowManager) ctx.getSystemService(Context.WINDOW_SERVICE);
            DisplayMetrics dm = new DisplayMetrics();
            if (wm != null && wm.getDefaultDisplay() != null) {
                wm.getDefaultDisplay().getRealMetrics(dm);
            }
            root.put("width", dm.widthPixels);
            root.put("height", dm.heightPixels);
            root.put("dpi", dm.densityDpi);

            // Internal storage
            StatFs dataStat = new StatFs(Environment.getDataDirectory().getPath());
            root.put("storageFreeMb", dataStat.getAvailableBytes() / (1024L * 1024L));
            root.put("storageTotalMb", dataStat.getTotalBytes() / (1024L * 1024L));

            // External USB drives
            JSONArray usbArr = new JSONArray();
            File[] mounts = new File("/storage").listFiles();
            if (mounts != null) {
                for (File m : mounts) {
                    String n = m.getName();
                    if ("emulated".equals(n) || "self".equals(n) || !m.isDirectory() || !m.canRead()) continue;
                    try {
                        StatFs us = new StatFs(m.getAbsolutePath());
                        JSONObject uo = new JSONObject();
                        uo.put("name", n);
                        uo.put("path", m.getAbsolutePath());
                        uo.put("freeMb", us.getAvailableBytes() / (1024L * 1024L));
                        uo.put("totalMb", us.getTotalBytes() / (1024L * 1024L));
                        usbArr.put(uo);
                    } catch (Exception ignored) {}
                }
            }
            root.put("usb", usbArr);

            // PQ state
            Map<String, String> pq = readKeyValueFile(PQ_CONF_PATH);
            JSONObject pqObj = new JSONObject();
            pqObj.put("profile", pq.getOrDefault("PROFILE", "cinema"));
            pqObj.put("brightness", parseIntSafe(readFirstLine("/sys/class/amvecm/brightness"), parseIntSafe(pq.get("BRIGHTNESS"), -4)));
            pqObj.put("contrast", parseIntSafe(readFirstLine("/sys/class/amvecm/contrast"), parseIntSafe(pq.get("CONTRAST"), 8)));
            pqObj.put("saturation", parseDoubleSafe(pq.get("SATURATION"), 1.08));
            pqObj.put("lc", "1".equals(pq.getOrDefault("LC", "1")));
            pqObj.put("blk", "1".equals(pq.getOrDefault("BLK_EXT", "1")));
            pqObj.put("aisr", "1".equals(pq.getOrDefault("AISR", "1")));
            root.put("pq", pqObj);

            // Hardware projector controls
            root.put("focusPos", parseIntSafe(readFirstLine("/sys/class/jixin-motor/motor_position"), 0));
            root.put("keystoneMode", currentKeystoneMode);
            String ksSaved = readFirstLine("/data/local/tmp/aleix_keystone.conf");
            if (ksSaved.isEmpty()) ksSaved = "56,32,1864,32,1849,1048,71,1048";
            root.put("keystoneCoords", ksSaved);
            root.put("lampMode", currentLampMode);
            root.put("airplayRunning", isProcessRunning(ctx, "io.github.jqssun.airplay"));

            // Studio Theme, Wallpaper & PC/Stremio Server state
            String pcHost = AleixStudioTheme.getPcHost(ctx);
            boolean stremioServerUp = AleixStudioTheme.probePort(pcHost, 11470, 220);
            boolean sunshineUp = AleixStudioTheme.probePort(pcHost, 47989, 220);
            root.put("theme", AleixStudioTheme.getThemeId(ctx));
            root.put("hasWallpaper", AleixStudioTheme.hasCustomWallpaper(ctx));
            root.put("brand", AleixStudioTheme.getBrandName(ctx));
            root.put("owner", AleixStudioTheme.getOwnerName(ctx));
            root.put("lang", AleixStudioTheme.getLang(ctx));
            root.put("pcHost", pcHost);
            root.put("pcOnline", stremioServerUp || sunshineUp);
            root.put("sunshineOnline", sunshineUp);
            root.put("stremioServerOnline", stremioServerUp);
            root.put("stremioMode", AleixStudioTheme.getStremioMode(ctx));
            root.put("stremioUrl", "pc".equals(AleixStudioTheme.getStremioMode(ctx))
                    ? ("http://" + pcHost + ":11470/") : "http://127.0.0.1:11470/");
        } catch (Exception ignored) {
        }
        return root;
    }

    private static boolean isProcessRunning(Context ctx, String pkg) {
        try {
            ActivityManager am = (ActivityManager) ctx.getSystemService(Context.ACTIVITY_SERVICE);
            if (am == null) return false;
            List<ActivityManager.RunningAppProcessInfo> procs = am.getRunningAppProcesses();
            if (procs == null) return false;
            for (ActivityManager.RunningAppProcessInfo p : procs) {
                if (pkg.equals(p.processName)) return true;
            }
        } catch (Exception ignored) {}
        return false;
    }

    public static String getLocalIp() {
        try {
            Enumeration<NetworkInterface> ifaces = NetworkInterface.getNetworkInterfaces();
            while (ifaces != null && ifaces.hasMoreElements()) {
                NetworkInterface iface = ifaces.nextElement();
                if (!iface.isUp() || iface.isLoopback()) continue;
                Enumeration<InetAddress> addrs = iface.getInetAddresses();
                while (addrs.hasMoreElements()) {
                    InetAddress addr = addrs.nextElement();
                    if (addr instanceof Inet4Address && !addr.isLoopbackAddress()) {
                        return addr.getHostAddress();
                    }
                }
            }
        } catch (Exception ignored) {}
        return "127.0.0.1";
    }

    private static Map<String, Long> readMemInfo() {
        Map<String, Long> map = new HashMap<>();
        try (BufferedReader br = new BufferedReader(new FileReader("/proc/meminfo"))) {
            String line;
            while ((line = br.readLine()) != null) {
                int idx = line.indexOf(':');
                if (idx <= 0) continue;
                String key = line.substring(0, idx).trim();
                String[] parts = line.substring(idx + 1).trim().split("\\s+");
                if (parts.length > 0) {
                    try {
                        map.put(key, Long.parseLong(parts[0]));
                    } catch (Exception ignored) {}
                }
            }
        } catch (Exception ignored) {}
        return map;
    }

    private static Map<String, String> readKeyValueFile(String path) {
        Map<String, String> map = new HashMap<>();
        try (BufferedReader br = new BufferedReader(new FileReader(path))) {
            String line;
            while ((line = br.readLine()) != null) {
                int idx = line.indexOf('=');
                if (idx > 0) {
                    map.put(line.substring(0, idx).trim(), line.substring(idx + 1).trim());
                }
            }
        } catch (Exception ignored) {}
        return map;
    }

    private static String readFirstLine(String path) {
        try (BufferedReader br = new BufferedReader(new FileReader(path))) {
            String l = br.readLine();
            return l != null ? l.trim() : "";
        } catch (Exception e) {
            return "";
        }
    }

    private static void writeSysfs(String path, String value) {
        try (FileOutputStream fos = new FileOutputStream(path)) {
            fos.write(value.getBytes(StandardCharsets.UTF_8));
        } catch (Exception ignored) {}
    }

    private static int clamp(int v, int min, int max) {
        return Math.max(min, Math.min(max, v));
    }

    private static int parseIntSafe(String s, int fallback) {
        try {
            return Integer.parseInt(s.trim());
        } catch (Exception e) {
            return fallback;
        }
    }

    private static double parseDoubleSafe(String s, double fallback) {
        try {
            return Double.parseDouble(s.trim());
        } catch (Exception e) {
            return fallback;
        }
    }
}
