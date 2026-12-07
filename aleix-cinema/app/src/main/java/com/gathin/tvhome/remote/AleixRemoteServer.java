package com.gathin.tvhome.remote;

import android.content.Context;
import android.content.res.AssetManager;
import android.net.nsd.NsdManager;
import android.net.nsd.NsdServiceInfo;
import android.util.Log;

import org.json.JSONObject;

import java.io.BufferedInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Ultra-lightweight zero-dependency embedded HTTP server for the Aleix Cinema multiplatform PWA.
 * Serves iPhone, Laptop, and dedicated Android remote on port 8080 with minimal RAM overhead.
 */
public final class AleixRemoteServer {
    private static final String TAG = "AleixRemote";
    public static final int PORT = 8080;

    private final Context appCtx;
    private volatile boolean running;
    private ServerSocket serverSocket;
    private ExecutorService pool;
    private NsdManager nsdManager;
    private NsdManager.RegistrationListener nsdListener;

    public AleixRemoteServer(Context context) {
        this.appCtx = context.getApplicationContext();
    }

    public synchronized void start() {
        if (running) return;
        running = true;
        pool = Executors.newFixedThreadPool(4);
        Thread acceptThread = new Thread(this::acceptLoop, "AleixHttpAccept");
        acceptThread.setDaemon(true);
        acceptThread.start();
        registerMdns();
    }

    public synchronized void stop() {
        running = false;
        unregisterMdns();
        if (serverSocket != null) {
            try { serverSocket.close(); } catch (Exception ignored) {}
            serverSocket = null;
        }
        if (pool != null) {
            pool.shutdownNow();
            pool = null;
        }
    }

    private void registerMdns() {
        try {
            nsdManager = (NsdManager) appCtx.getSystemService(Context.NSD_SERVICE);
            if (nsdManager == null) return;
            NsdServiceInfo info = new NsdServiceInfo();
            info.setServiceName("AleixCinema");
            info.setServiceType("_http._tcp.");
            info.setPort(PORT);
            nsdListener = new NsdManager.RegistrationListener() {
                @Override public void onServiceRegistered(NsdServiceInfo s) { Log.i(TAG, "mDNS registered: " + s.getServiceName()); }
                @Override public void onRegistrationFailed(NsdServiceInfo s, int err) { Log.w(TAG, "mDNS reg failed: " + err); }
                @Override public void onServiceUnregistered(NsdServiceInfo s) {}
                @Override public void onUnregistrationFailed(NsdServiceInfo s, int err) {}
            };
            nsdManager.registerService(info, NsdManager.PROTOCOL_DNS_SD, nsdListener);
        } catch (Exception e) {
            Log.w(TAG, "mDNS unavailable", e);
        }
    }

    private void unregisterMdns() {
        try {
            if (nsdManager != null && nsdListener != null) {
                nsdManager.unregisterService(nsdListener);
            }
        } catch (Exception ignored) {}
    }

    private void acceptLoop() {
        try {
            serverSocket = new ServerSocket();
            serverSocket.setReuseAddress(true);
            serverSocket.bind(new InetSocketAddress(PORT));
            Log.i(TAG, "Aleix Cinema Remote listening on port " + PORT);
            while (running) {
                Socket client = serverSocket.accept();
                if (pool != null && !pool.isShutdown()) {
                    pool.execute(() -> handleClient(client));
                } else {
                    try { client.close(); } catch (Exception ignored) {}
                }
            }
        } catch (Exception e) {
            if (running) Log.e(TAG, "HTTP accept error", e);
        }
    }

    private void handleClient(Socket socket) {
        try (Socket s = socket) {
            s.setSoTimeout(15000);
            BufferedInputStream in = new BufferedInputStream(s.getInputStream(), 16384);
            OutputStream out = s.getOutputStream();

            String requestLine = readLine(in);
            if (requestLine == null || requestLine.isEmpty()) return;
            String[] parts = requestLine.split(" ");
            if (parts.length < 2) return;
            String method = parts[0].toUpperCase(Locale.US);
            String fullTarget = parts[1];

            String path = fullTarget;
            String query = "";
            int qIdx = fullTarget.indexOf('?');
            if (qIdx >= 0) {
                path = fullTarget.substring(0, qIdx);
                query = fullTarget.substring(qIdx + 1);
            }

            Map<String, String> headers = new HashMap<>();
            String hLine;
            while ((hLine = readLine(in)) != null && !hLine.isEmpty()) {
                int c = hLine.indexOf(':');
                if (c > 0) {
                    headers.put(hLine.substring(0, c).trim().toLowerCase(Locale.US),
                            hLine.substring(c + 1).trim());
                }
            }

            if ("OPTIONS".equals(method)) {
                sendResponse(out, 204, "No Content", "text/plain", new byte[0]);
                return;
            }

            long contentLength = 0;
            String cl = headers.get("content-length");
            if (cl != null) {
                try { contentLength = Long.parseLong(cl); } catch (Exception ignored) {}
            }

            // Streaming binary upload endpoints (handles large APKs/videos/wallpapers with <20KB RAM)
            if ("POST".equals(method) && "/api/upload".equals(path)) {
                handleUpload(in, out, query, contentLength);
                return;
            }
            if ("POST".equals(method) && "/api/wallpaper".equals(path)) {
                boolean ok = AleixStudioTheme.saveCustomWallpaper(appCtx, in, contentLength);
                sendJson(out, ok ? 200 : 400, "{\"ok\":" + ok + "}");
                return;
            }

            byte[] bodyBytes = new byte[0];
            if (contentLength > 0 && contentLength < 1024 * 512) {
                bodyBytes = readExact(in, (int) contentLength);
            }
            String bodyStr = new String(bodyBytes, StandardCharsets.UTF_8);

            if (path.startsWith("/api/")) {
                handleApi(method, path, bodyStr, out);
            } else {
                serveAsset(path, out);
            }
        } catch (Exception ignored) {
        }
    }

    private void handleUpload(InputStream in, OutputStream out, String query, long contentLength) throws IOException {
        String fileName = "upload.bin";
        for (String kv : query.split("&")) {
            if (kv.startsWith("name=")) {
                fileName = URLDecoder.decode(kv.substring(5), "UTF-8");
            }
        }
        // Sanitize filename strictly
        fileName = new File(fileName).getName().replaceAll("[^a-zA-Z0-9._-]", "_");
        if (fileName.isEmpty()) fileName = "upload_" + System.currentTimeMillis() + ".bin";

        File dest = new File(AleixBridge.getDownloadsDir(), fileName);
        long remaining = contentLength;
        byte[] buf = new byte[16384];
        try (FileOutputStream fos = new FileOutputStream(dest)) {
            while (remaining > 0) {
                int toRead = (int) Math.min(buf.length, remaining);
                int n = in.read(buf, 0, toRead);
                if (n < 0) break;
                fos.write(buf, 0, n);
                remaining -= n;
            }
        }
        JSONObject res = new JSONObject();
        try {
            res.put("ok", true);
            res.put("name", dest.getName());
            res.put("path", dest.getAbsolutePath());
            res.put("size", dest.length());
        } catch (Exception ignored) {}
        sendJson(out, 200, res.toString());
    }

    private void handleApi(String method, String path, String body, OutputStream out) throws IOException {
        try {
            JSONObject req = (body != null && body.trim().startsWith("{")) ? new JSONObject(body) : new JSONObject();
            JSONObject res = new JSONObject();

            if ("GET".equals(method) && "/api/stats".equals(path)) {
                sendJson(out, 200, AleixBridge.getStats(appCtx).toString());
                return;
            }
            if ("GET".equals(method) && "/api/apps".equals(path)) {
                res.put("apps", AleixBridge.getInstalledApps(appCtx));
                sendJson(out, 200, res.toString());
                return;
            }
            if ("GET".equals(method) && "/api/files".equals(path)) {
                res.put("files", AleixBridge.listUserFiles());
                sendJson(out, 200, res.toString());
                return;
            }
            if ("POST".equals(method)) {
                switch (path) {
                    case "/api/key":
                        AleixBridge.sendKey(req.optInt("code", 0));
                        res.put("ok", true);
                        break;
                    case "/api/text":
                        AleixBridge.sendText(req.optString("text", ""), req.optBoolean("submit", false));
                        res.put("ok", true);
                        break;
                    case "/api/touch": {
                        String action = req.optString("action", "tap");
                        if ("swipe".equals(action)) {
                            AleixBridge.sendSwipe(req.optInt("x1"), req.optInt("y1"),
                                    req.optInt("x2"), req.optInt("y2"), req.optInt("ms", 120));
                        } else {
                            AleixBridge.sendTap(req.optInt("x", 960), req.optInt("y", 540));
                        }
                        res.put("ok", true);
                        break;
                    }
                    case "/api/launch":
                        res.put("ok", AleixBridge.launchApp(appCtx, req.optString("pkg", "")));
                        break;
                    case "/api/open-url":
                        res.put("ok", AleixBridge.openUrl(appCtx, req.optString("url", "")));
                        break;
                    case "/api/pq":
                        if (req.has("profile")) {
                            AleixBridge.applyPqProfile(req.optString("profile"));
                        } else {
                            AleixBridge.applyPqCustom(
                                    req.optInt("brightness", 0),
                                    req.optInt("contrast", 0),
                                    req.optDouble("saturation", 1.08),
                                    req.optBoolean("lc", true),
                                    req.optBoolean("blk", true),
                                    req.optBoolean("aisr", true));
                        }
                        res.put("ok", true);
                        break;
                    case "/api/lamp":
                        AleixBridge.setLampMode(req.optString("mode", "standard"));
                        res.put("ok", true);
                        break;
                    case "/api/focus":
                        AleixBridge.adjustFocus(req.optString("dir", "stop"));
                        res.put("ok", true);
                        break;
                    case "/api/keystone":
                        if (req.has("coords")) {
                            AleixBridge.setKeystoneCoords(req.optString("coords", ""));
                        } else {
                            AleixBridge.setKeystone(req.optString("mode", "saved"));
                        }
                        res.put("ok", true);
                        break;
                    case "/api/ambient":
                        AleixBridge.openAmbient(appCtx, req.optBoolean("enable", true));
                        res.put("ok", true);
                        break;
                    case "/api/airplay":
                        AleixBridge.setAirplay(req.optBoolean("enable", true));
                        res.put("ok", true);
                        break;
                    case "/api/theme":
                        if (req.optBoolean("clearWallpaper", false)) {
                            AleixStudioTheme.clearCustomWallpaper(appCtx);
                        }
                        if (req.has("theme")) {
                            AleixStudioTheme.setThemeId(appCtx, req.optString("theme", "leica"));
                        }
                        res.put("ok", true);
                        res.put("theme", AleixStudioTheme.getThemeId(appCtx));
                        res.put("hasWallpaper", AleixStudioTheme.hasCustomWallpaper(appCtx));
                        break;
                    case "/api/identity":
                        AleixStudioTheme.setIdentity(appCtx,
                                req.has("brand") ? req.optString("brand", "") : null,
                                req.has("owner") ? req.optString("owner", "") : null,
                                req.has("lang") ? req.optString("lang", "") : null);
                        res.put("ok", true);
                        res.put("brand", AleixStudioTheme.getBrandName(appCtx));
                        res.put("owner", AleixStudioTheme.getOwnerName(appCtx));
                        res.put("lang", AleixStudioTheme.getLang(appCtx));
                        break;
                    case "/api/stremio-server":
                        AleixBridge.setStremioServer(appCtx,
                                req.optString("mode", "local"),
                                req.optString("host", ""));
                        res.put("ok", true);
                        res.put("mode", AleixStudioTheme.getStremioMode(appCtx));
                        res.put("host", AleixStudioTheme.getPcHost(appCtx));
                        break;
                    case "/api/freeram":
                        AleixBridge.freeRam();
                        res.put("ok", true);
                        break;
                    case "/api/sleep":
                        AleixBridge.sleepDevice();
                        res.put("ok", true);
                        break;
                    case "/api/reboot":
                        AleixBridge.reboot();
                        res.put("ok", true);
                        break;
                    case "/api/file-action": {
                        String act = req.optString("action", "");
                        String fp = req.optString("path", "");
                        boolean ok = false;
                        if ("install".equals(act)) ok = AleixBridge.installApk(fp);
                        else if ("play".equals(act)) ok = AleixBridge.playLocalFile(appCtx, fp);
                        else if ("delete".equals(act)) ok = AleixBridge.deleteUserFile(fp);
                        res.put("ok", ok);
                        break;
                    }
                    default:
                        sendJson(out, 404, "{\"error\":\"unknown endpoint\"}");
                        return;
                }
                sendJson(out, 200, res.toString());
                return;
            }
            sendJson(out, 405, "{\"error\":\"method not allowed\"}");
        } catch (Exception e) {
            sendJson(out, 500, "{\"error\":\"" + e.getMessage() + "\"}");
        }
    }

    private void serveAsset(String path, OutputStream out) throws IOException {
        String rel = "/".equals(path) ? "index.html" : path.replaceFirst("^/+", "");
        if (rel.contains("..")) {
            sendResponse(out, 403, "Forbidden", "text/plain", "Forbidden".getBytes(StandardCharsets.UTF_8));
            return;
        }
        AssetManager am = appCtx.getAssets();
        try (InputStream is = am.open("pwa/" + rel)) {
            ByteArrayOutputStream bos = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n;
            while ((n = is.read(buf)) > 0) bos.write(buf, 0, n);
            sendResponse(out, 200, "OK", guessMime(rel), bos.toByteArray());
        } catch (IOException e) {
            sendResponse(out, 404, "Not Found", "text/plain", "Not Found".getBytes(StandardCharsets.UTF_8));
        }
    }

    private static String guessMime(String name) {
        if (name.endsWith(".html")) return "text/html; charset=utf-8";
        if (name.endsWith(".json") || name.endsWith(".webmanifest")) return "application/manifest+json; charset=utf-8";
        if (name.endsWith(".svg")) return "image/svg+xml";
        if (name.endsWith(".woff2")) return "font/woff2";
        if (name.endsWith(".js")) return "application/javascript; charset=utf-8";
        if (name.endsWith(".css")) return "text/css; charset=utf-8";
        return "application/octet-stream";
    }

    private static void sendJson(OutputStream out, int code, String json) throws IOException {
        sendResponse(out, code, code == 200 ? "OK" : "Error",
                "application/json; charset=utf-8", json.getBytes(StandardCharsets.UTF_8));
    }

    private static void sendResponse(OutputStream out, int code, String status, String mime, byte[] body) throws IOException {
        String hdr = "HTTP/1.1 " + code + " " + status + "\r\n"
                + "Content-Type: " + mime + "\r\n"
                + "Content-Length: " + body.length + "\r\n"
                + "Access-Control-Allow-Origin: *\r\n"
                + "Access-Control-Allow-Methods: GET, POST, OPTIONS\r\n"
                + "Access-Control-Allow-Headers: Content-Type\r\n"
                + "Cache-Control: no-cache\r\n"
                + "Connection: close\r\n\r\n";
        out.write(hdr.getBytes(StandardCharsets.US_ASCII));
        if (body.length > 0) out.write(body);
        out.flush();
    }

    private static String readLine(InputStream in) throws IOException {
        ByteArrayOutputStream bos = new ByteArrayOutputStream(64);
        int b;
        while ((b = in.read()) != -1) {
            if (b == '\r') continue;
            if (b == '\n') break;
            bos.write(b);
            if (bos.size() > 8192) break;
        }
        if (b == -1 && bos.size() == 0) return null;
        return bos.toString("UTF-8");
    }

    private static byte[] readExact(InputStream in, int length) throws IOException {
        byte[] buf = new byte[length];
        int off = 0;
        while (off < length) {
            int n = in.read(buf, off, length - off);
            if (n < 0) break;
            off += n;
        }
        return buf;
    }
}
