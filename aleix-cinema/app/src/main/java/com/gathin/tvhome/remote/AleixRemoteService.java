package com.gathin.tvhome.remote;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.os.IBinder;

/**
 * Un-killable silent Foreground Service keeping AleixRemoteServer (:8080) alive permanently,
 * even during fullscreen video playback in SmartTube, Stremio, or Moonlight on 1GB RAM.
 */
public class AleixRemoteService extends Service {
    private static final String CHANNEL_ID = "aleix_remote_srv";
    private static final int NOTIF_ID = 1080;
    private static AleixRemoteServer server;

    public static void ensureStarted(Context ctx) {
        try {
            Context app = ctx.getApplicationContext();
            Intent i = new Intent(app, AleixRemoteService.class);
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                app.startForegroundService(i);
            } else {
                app.startService(i);
            }
        } catch (Exception ignored) {
        }
    }

    @Override
    public void onCreate() {
        super.onCreate();
        promoteForeground();
        if (server == null) {
            server = new AleixRemoteServer(this);
        }
        server.start();
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        promoteForeground();
        if (server == null) {
            server = new AleixRemoteServer(this);
        }
        server.start();
        return START_STICKY;
    }

    private void promoteForeground() {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
                if (nm != null && nm.getNotificationChannel(CHANNEL_ID) == null) {
                    NotificationChannel ch = new NotificationChannel(
                            CHANNEL_ID, "Aleix Cinema Remote", NotificationManager.IMPORTANCE_MIN);
                    ch.setShowBadge(false);
                    nm.createNotificationChannel(ch);
                }
                Notification notif = new Notification.Builder(this, CHANNEL_ID)
                        .setContentTitle("Aleix Cinema Remote")
                        .setContentText("Control web activo en :8080")
                        .setSmallIcon(android.R.drawable.stat_sys_data_bluetooth)
                        .setOngoing(true)
                        .build();
                startForeground(NOTIF_ID, notif);
            }
        } catch (Exception ignored) {
        }
    }

    @Override
    public void onDestroy() {
        if (server != null) {
            server.stop();
            server = null;
        }
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }
}
