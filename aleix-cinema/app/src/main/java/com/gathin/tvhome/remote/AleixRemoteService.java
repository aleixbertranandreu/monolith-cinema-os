package com.gathin.tvhome.remote;

import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.os.IBinder;

/**
 * Lightweight background service keeping AleixRemoteServer alive across app switches.
 */
public class AleixRemoteService extends Service {
    private static AleixRemoteServer server;

    public static void ensureStarted(Context ctx) {
        try {
            ctx.getApplicationContext().startService(new Intent(ctx.getApplicationContext(), AleixRemoteService.class));
        } catch (Exception ignored) {
        }
    }

    @Override
    public void onCreate() {
        super.onCreate();
        if (server == null) {
            server = new AleixRemoteServer(this);
        }
        server.start();
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (server == null) {
            server = new AleixRemoteServer(this);
        }
        server.start();
        return START_STICKY;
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
