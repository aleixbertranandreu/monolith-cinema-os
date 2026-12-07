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
 * Cold Luxury / Machined Architectural palettes, RGB_565 custom wallpaper (<=1 MB RAM),
 * and PC/Stremio-Server state for Aleix Cinema OS v9.
 */
public final class AleixStudioTheme {
    private static final String PREFS = "aleix_cinema_ui";
    private static final String KEY_THEME = "theme";
    private static final String KEY_PC_HOST = "pc_host";
    private static final String KEY_STREMIO_MODE = "stremio_mode";
    private static final String KEY_BRAND = "brand_name";
    private static final String KEY_OWNER = "owner_name";
    private static final String KEY_LANG = "ui_lang";
    private static final String WALLPAPER_NAME = "aleix_wallpaper.jpg";

    public static final String DEFAULT_THEME = "leica";
    public static final String DEFAULT_PC_HOST = "192.168.1.137";
    public static final String DEFAULT_BRAND = "MONOLITH CINEMA";
    public static final String DEFAULT_LANG = "en";

    private static final List<WeakReference<Runnable>> LISTENERS = new ArrayList<>();
    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    public static final class Palette {
        public final String id;
        public final String label;
        public final int bgTop;
        public final int bgBottom;
        public final int studioSpot;
        public final int accent;
        public final int accentSoft;

        Palette(String id, String label, int bgTop, int bgBottom, int studioSpot,
                int accent, int accentSoft) {
            this.id = id;
            this.label = label;
            this.bgTop = bgTop;
            this.bgBottom = bgBottom;
            this.studioSpot = studioSpot;
            this.accent = accent;
            this.accentSoft = accentSoft;
        }
    }

    public static Palette paletteFor(String id) {
        if ("platinum".equals(id)) {
            return new Palette("platinum", "Aluminio Frío",
                    0xFF0C0E12, 0xFF08090C, 0x2494A3B8,
                    0xFF94A3B8, 0xFFCBD5E1);
        }
        if ("sage".equals(id)) {
            return new Palette("sage", "Estudio Salvia",
                    0xFF090C0B, 0xFF060807, 0x204D7C68,
                    0xFF5FA387, 0xFFA7D7C2);
        }
        if ("sand".equals(id)) {
            return new Palette("sand", "Carbono y Arena",
                    0xFF0D0C0B, 0xFF080706, 0x229A8363,
                    0xFFC8A87A, 0xFFE5D2B5);
        }
        if ("monochrome".equals(id)) {
            return new Palette("monochrome", "Monocromo Suizo",
                    0xFF090909, 0xFF060606, 0x14FFFFFF,
                    0xFFF4F4F5, 0xFFD4D4D8);
        }
        // Default: leica — Matte Obsidian + Architectural Studio Light + Leica Signal Vermilion
        return new Palette("leica", "Leica Noir",
                0xFF0B0B0D, 0xFF070709, 0x1DFFFFFF,
                0xFFE5484D, 0xFFF4F4F5);
    }

    private static SharedPreferences prefs(Context ctx) {
        return ctx.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    public static String getThemeId(Context ctx) {
        String saved = prefs(ctx).getString(KEY_THEME, DEFAULT_THEME);
        // Migrate legacy v8 AI themes cleanly to Leica Noir
        if ("sapphire".equals(saved) || "amber".equals(saved) || "crimson".equals(saved)
                || "emerald".equals(saved) || "oled".equals(saved)) {
            return DEFAULT_THEME;
        }
        return saved;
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

    public static String getBrandName(Context ctx) {
        String b = prefs(ctx).getString(KEY_BRAND, DEFAULT_BRAND);
        return (b == null || b.trim().isEmpty()) ? DEFAULT_BRAND : b.trim();
    }

    public static String getOwnerName(Context ctx) {
        String o = prefs(ctx).getString(KEY_OWNER, "");
        return o == null ? "" : o.trim();
    }

    public static String getLang(Context ctx) {
        String l = prefs(ctx).getString(KEY_LANG, DEFAULT_LANG);
        return "es".equalsIgnoreCase(l) ? "es" : "en";
    }

    public static boolean isSpanish(Context ctx) {
        return "es".equals(getLang(ctx));
    }

    public static void setIdentity(Context ctx, String brand, String owner, String lang) {
        SharedPreferences.Editor ed = prefs(ctx).edit();
        if (brand != null) {
            String clean = brand.trim();
            ed.putString(KEY_BRAND, clean.isEmpty() ? DEFAULT_BRAND : clean.substring(0, Math.min(28, clean.length())));
        }
        if (owner != null) {
            String clean = owner.trim();
            ed.putString(KEY_OWNER, clean.substring(0, Math.min(24, clean.length())));
        }
        if (lang != null) {
            ed.putString(KEY_LANG, "es".equalsIgnoreCase(lang.trim()) ? "es" : "en");
        }
        ed.apply();
        notifyChanged();
    }

    public static File getWallpaperFile(Context ctx) {
        return new File(ctx.getApplicationContext().getFilesDir(), WALLPAPER_NAME);
    }

    public static boolean hasCustomWallpaper(Context ctx) {
        File f = getWallpaperFile(ctx);
        return f.exists() && f.length() > 100;
    }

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
     * Builds the architectural studio backdrop:
     * - Custom wallpaper: 960x540 RGB_565 (~1 MB RAM) + deep architectural matte scrim.
     * - Studio default: pure GPU matte obsidian + subtle overhead architectural diffuser (0 MB RAM).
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
                            new int[]{0x9909090B, 0x5909090B, 0xD909090B});
                    return new LayerDrawable(new Drawable[]{bd, scrim});
                }
            } catch (Exception ignored) {}
        }

        GradientDrawable base = new GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{pal.bgTop, pal.bgBottom});

        GradientDrawable overhead = new GradientDrawable();
        overhead.setGradientType(GradientDrawable.RADIAL_GRADIENT);
        overhead.setGradientCenter(0.22f, 0.0f);
        overhead.setGradientRadius(1050f);
        overhead.setColors(new int[]{pal.studioSpot, Color.TRANSPARENT});

        return new LayerDrawable(new Drawable[]{base, overhead});
    }

    public static GradientDrawable buildSignalDot(int color) {
        GradientDrawable d = new GradientDrawable();
        d.setShape(GradientDrawable.OVAL);
        d.setColor(color);
        return d;
    }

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
