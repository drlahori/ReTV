package com.gillani.retv.launcher;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.Handler;
import android.os.Looper;

/**
 * CVTE boards jump straight into the TV/HDMI player after boot.
 * A few seconds after boot we bring the ReTV home screen to the front instead.
 */
public class BootReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context c, Intent intent) {
        if (!c.getSharedPreferences("retv", 0).getBoolean("boot_to_home", true)) return;
        PendingResult pr = goAsync();
        Context app = c.getApplicationContext();
        new Handler(Looper.getMainLooper()).postDelayed(() -> {
            try {
                Intent home = new Intent(app, HomeActivity.class);
                home.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_REORDER_TO_FRONT);
                app.startActivity(home);
            } catch (Exception ignored) {}
            pr.finish();
        }, 4000);
    }
}
