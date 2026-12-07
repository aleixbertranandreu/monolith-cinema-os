package com.gathin.tvhome.remote;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/**
 * Starts AleixRemoteService automatically on boot so the multiplatform PWA (:8080) is always live.
 */
public class AleixBootReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        if (intent != null && Intent.ACTION_BOOT_COMPLETED.equals(intent.getAction())) {
            AleixRemoteService.ensureStarted(context);
        }
    }
}
