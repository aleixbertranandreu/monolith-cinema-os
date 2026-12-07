package com.gathin.tvhome.remote;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.os.Handler;
import android.os.Looper;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.lang.ref.WeakReference;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/**
 * Zero-overhead visual studio themes, RGB_565 custom wallpaper (<=1 MB RAM),
 * and PC/Stremio-Server state for Aleix Cinema OS v8.
 */
public final class AleixStudioTheme {
    private static final String PREFS = "aleix_cinema_ui";
    private static final String KEY_THEME = "theme";
    private static final String KEY_PC_HOST = "pc_host";
    private static final String KEY_STREMIO_MODE = "stremio_mode";
    private static final String WALLPAPER_NAME = "aleix_wallpaper.jpg";

    public static final String DEFAULT_THEME = "sapphire";
    public static final String DEFAULT_PC_HOST = "192.168.1.137";

    private static final List<WeakReference<Runnable>> LISTENERS = new ArrayList<>();
    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    public static final class Palette {
        public final String id;
        public final String label;
        public final int bgTop;
        public final int bgBottom;
        public final int glowPrimary;
        public final int glowSecondary;
        public final int accent;
        public final int accentText;
        public final int badgeBg;
        public final int badgeStroke;

        Palette(String id, String label, int bgTop, int bgBottom, int glowPrimary,
                int glowSecondary, int accent, int accentText, int badgeBg, int badgeStroke) {
            this.id = id;
            this.label = label;
            this.bgTop = bgTop;
            this.bgBottom = bgBottom;
            this.glowPrimary = glowPrimary;
            this.glowSecondary = glowSecondary;
            this.accent = accent;
            this.accentText = accentText;
            this.badgeBg = badgeBg;
            this.badgeStroke = badgeStroke;
        }
    }

    public static Palette paletteFor(String id) {
        if ("amber".equals(id)) {
            return new Palette("amber", "Sala IMAX Ámbar",
                    0xFF0B0805, 0xFF040302, 0x4A92400E, 0x24D97706,
                    0xFFF59E0B, 0xFFFCD34D, 0x2DF59E0B, 0x77F59E0B);
        }
        if ("crimson".equals(id)) {
            return new Palette("crimson", "Noir Carmesí",
                    0xFF0D0507, 0xFF040203, 0x48991B1B, 0x22E11D48,
                    0xFFEF4444, 0xFFFCA5A5, 0x2DEF4444, 0x77EF4444);
        }
        if ("emerald".equals(id)) {
            return new Palette("emerald", "Bosque Nocturno",
                    0xFF040C0A, 0xFF020605, 0x45065F46, 0x2414B8A6,
                    0xFF10B981, 0xFF6EE7B7, 0x2D10B981, 0x7710B981);
        }
        if ("oled".equals(id)) {
            return new Palette("oled", "Negro Puro",
                    0xFF030406, 0xFF000000, 0x1A1E293B, 0x00000000,
                    0xFF38BDF8, 0xFFBAE6FD, 0x2838BDF8, 0x6638BDF8);
        }
        // Default: sapphire — Signature Aleix Cinema Midnight Studio
        return new Palette("sapphire", "Zafiro Cinema",
                0xFF060B16, 0xFF020409, 0x4A1D4ED8, 0x260EA5E9,
                0xFF3B82F6, 0xFF93C5FD, 0x2E3B82F6, 0x773B82F6);
    }

    private static SharedPreferences prefs(Context ctx) {
        return ctx.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    public static String getThemeId(Context ctx) {
        return prefs(ctx).getString(KEY_THEME, DEFAULT_THEME);
    }

    public static Palette getPalette(Context ctx) {
        return paletteFor(getThemeId(ctx));
    }

    public static void setThemeId(Context ctx, String themeId) {
        Palette p = paletteFor(themeId);
        prefs(ctx).edit().putString(KEY_THEME, p.id).apply();
        notifyChanged();
    }

    public static String getPcHost(Context ctx) {
        String h = prefs(ctx).getString(KEY_PC_HOST, DEFAULT_PC_HOST);
        return (h == null || h.trim().isEmpty()) ? DEFAULT_PC_HOST : h.trim();
    }

    public static void setPcHost(Context ctx, String host) {
        if (host == null) return;
        String clean = host.trim().replaceAll("[^a-zA-Z0-9.-]", "");
        if (clean.isEmpty()) return;
        prefs(ctx).edit().putString(KEY_PC_HOST, clean).apply();
        notifyChanged();
    }

    public static String getStremioMode(Context ctx) {
        return prefs(ctx).getString(KEY_STREMIO_MODE, "local");
    }

    public static void setStremioMode(Context ctx, String mode) {
        String m = "pc".equals(mode) ? "pc" : "local";
        prefs(ctx).edit().putString(KEY_STREMIO_MODE, m).apply();
        notifyChanged();
    }

    public static File getWallpaperFile(Context ctx) {
        return new File(ctx.getApplicationContext().getFilesDir(), WALLPAPER_NAME);
    }

    public static boolean hasCustomWallpaper(Context ctx) {
        File f = getWallpaperFile(ctx);
        return f.exists() && f.length() > 100;
    }

    /**
     * Streams an uploaded image to temp file, downscales to <=960x540 RGB_565 (~1 MB RAM max),
     * center-crops to 16:9 and persists as compact JPEG.
     */
    public static boolean saveCustomWallpaper(Context ctx, InputStream in, long contentLength) {
        File tmp = new File(ctx.getApplicationContext().getCacheDir(), "wp_upload.tmp");
        try {
            long maxBytes = 12L * 1024L * 1024L;
            long remaining = contentLength > 0 ? Math.min(contentLength, maxBytes) : maxBytes;
            byte[] buf = new byte[16384];
            try (FileOutputStream fos = new FileOutputStream(tmp)) {
                while (remaining > 0) {
                    int n = in.read(buf, 0, (int) Math.min(buf.length, remaining));
                    if (n < 0) break;
                    fos.write(buf, 0, n);
                    remaining -= n;
                }
            }

            BitmapFactory.Options bounds = new BitmapFactory.Options();
            bounds.inJustDecodeBounds = true;
            BitmapFactory.decodeFile(tmp.getAbsolutePath(), bounds);
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
                tmp.delete();
                return false;
            }

            int targetW = 960;
            int targetH = 540;
            int sample = 1;
            while ((bounds.outWidth / (sample * 2)) >= targetW && (bounds.outHeight / (sample * 2)) >= targetH) {
                sample *= 2;
            }

            BitmapFactory.Options decode = new BitmapFactory.Options();
            decode.inSampleSize = sample;
            decode.inPreferredConfig = Bitmap.Config.RGB_565;
            Bitmap raw = BitmapFactory.decodeFile(tmp.getAbsolutePath(), decode);
            tmp.delete();
            if (raw == null) return false;

            // Center-crop to 16:9 at max 960x540 in RGB_565 (1.03 MB RAM total!)
            int outW = Math.min(targetW, raw.getWidth());
            int outH = Math.round(outW * 9f / 16f);
            if (outH > raw.getHeight()) {
                outH = raw.getHeight();
                outW = Math.round(outH * 16f / 9f);
            }
            Bitmap out = Bitmap.createBitmap(targetW, targetH, Bitmap.Config.RGB_565);
            Canvas canvas = new Canvas(out);
            float scale = Math.max((float) targetW / raw.getWidth(), (float) targetH / raw.getHeight());
            float dx = (targetW - raw.getWidth() * scale) * 0.5f;
            float dy = (targetH - raw.getHeight() * scale) * 0.5f;
            android.graphics.Matrix m = new android.graphics.Matrix();
            m.postScale(scale, scale);
            m.postTranslate(dx, dy);
            android.graphics.Paint p = new android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG);
            canvas.drawBitmap(raw, m, p);
            raw.recycle();

            File dest = getWallpaperFile(ctx);
            try (FileOutputStream fos = new FileOutputStream(dest)) {
                out.compress(Bitmap.CompressFormat.JPEG, 88, fos);
            }
            out.recycle();
            notifyChanged();
            return true;
        } catch (Exception e) {
            tmp.delete();
            return false;
        }
    }

    public static void clearCustomWallpaper(Context ctx) {
        File f = getWallpaperFile(ctx);
        if (f.exists()) f.delete();
        notifyChanged();
    }

    /**
     * Builds the launcher's backdrop:
     * - If user uploaded a custom wallpaper: 960x540 RGB_565 (~1 MB RAM) + dark cinema legibility scrim.
     * - Otherwise: pure GPU LayerDrawable with radial studio lighting (0 MB bitmap RAM, 0% CPU!).
     */
    public static Drawable buildBackdropDrawable(Context ctx) {
        Palette pal = getPalette(ctx);
        File wp = getWallpaperFile(ctx);
        if (wp.exists() && wp.length() > 100) {
            try {
                BitmapFactory.Options opts = new BitmapFactory.Options();
                opts.inPreferredConfig = Bitmap.Config.RGB_565;
                Bitmap bmp = BitmapFactory.decodeFile(wp.getAbsolutePath(), opts);
                if (bmp != null) {
                    BitmapDrawable bd = new BitmapDrawable(ctx.getResources(), bmp);
                    GradientDrawable scrim = new GradientDrawable(
                            GradientDrawable.Orientation.TOP_BOTTOM,
                            new int[]{0x8A03060D, 0x4C040710, 0xCC03050A});
                    return new LayerDrawable(new Drawable[]{bd, scrim});
                }
            } catch (Exception ignored) {}
        }

        GradientDrawable base = new GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{pal.bgTop, pal.bgBottom});

        GradientDrawable topGlow = new GradientDrawable();
        topGlow.setGradientType(GradientDrawable.RADIAL_GRADIENT);
        topGlow.setGradientCenter(0.18f, 0.06f);
        topGlow.setGradientRadius(980f);
        topGlow.setColors(new int[]{pal.glowPrimary, Color.TRANSPARENT});

        GradientDrawable bottomGlow = new GradientDrawable();
        bottomGlow.setGradientType(GradientDrawable.RADIAL_GRADIENT);
        bottomGlow.setGradientCenter(0.86f, 0.94f);
        bottomGlow.setGradientRadius(760f);
        bottomGlow.setColors(new int[]{pal.glowSecondary, Color.TRANSPARENT});

        return new LayerDrawable(new Drawable[]{base, topGlow, bottomGlow});
    }

    public static GradientDrawable buildBadgeDrawable(Palette pal, float density) {
        GradientDrawable d = new GradientDrawable();
        d.setShape(GradientDrawable.RECTANGLE);
        d.setCornerRadius(999f);
        d.setColor(pal.badgeBg);
        d.setStroke(Math.max(1, Math.round(1.2f * density)), pal.badgeStroke);
        return d;
    }

    /** Fast non-blocking LAN probe (<=250 ms) to detect if Aleix's PC is awake (Sunshine or Stremio Server). */
    public static boolean probePort(String host, int port, int timeoutMs) {
        if (host == null || host.isEmpty()) return false;
        try (Socket s = new Socket()) {
            s.connect(new InetSocketAddress(host, port), timeoutMs);
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    public static synchronized void registerListener(Runnable r) {
        LISTENERS.add(new WeakReference<>(r));
    }

    public static void notifyChanged() {
        MAIN.post(() -> {
            synchronized (AleixStudioTheme.class) {
                Iterator<WeakReference<Runnable>> it = LISTENERS.iterator();
                while (it.hasNext()) {
                    Runnable r = it.next().get();
                    if (r == null) it.remove();
                    else r.run();
                }
            }
        });
    }
}
