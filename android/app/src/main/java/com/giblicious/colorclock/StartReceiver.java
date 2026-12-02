package com.giblicious.colorclock;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/**
 * Brings the display back after a reboot or an over-the-air update, while the kiosk is on.
 * With it off the phone is in normal use, so the clock waits to be opened.
 */
public class StartReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        if (!new Prefs(context).kioskWanted() || !Kiosk.isDeviceOwner(context)) return;
        context.startActivity(new Intent(context, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
    }
}
