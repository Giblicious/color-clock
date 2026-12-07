package com.giblicious.colorclock;

import android.os.Build;
import android.util.Log;
import java.io.IOException;
import java.util.concurrent.Executor;
import java.util.concurrent.Executors;

/** The Sprint S3 has a separate kernel driver for its physical power key. */
final class LegacyPowerButton {
    private static final String DRIVER = "/sys/bus/platform/drivers/pm8xxx-pwrkey";
    private static final String DEVICE = "pm8xxx-pwrkey";
    private static final Executor worker = Executors.newSingleThreadExecutor();

    private static Boolean requested;
    private static volatile boolean blocked;

    private LegacyPowerButton() {}

    static boolean supported() {
        return BuildConfig.KITKAT_BUILD && Build.VERSION.SDK_INT == 25 && "d2spr".equals(Build.DEVICE);
    }

    static boolean isBlocked() { return blocked; }

    static synchronized void setBlocked(boolean block) {
        if (!supported() || Boolean.valueOf(block).equals(requested)) return;
        requested = block;
        worker.execute(() -> {
            try {
                // This affects the power key alone; the driver also comes back after a reboot.
                String test = (block ? "! " : "") + "test -L " + DRIVER + "/" + DEVICE;
                String change = "echo " + DEVICE + " > " + DRIVER + (block ? "/unbind" : "/bind");
                Process root = new ProcessBuilder("/system/bin/su", "0", "sh", "-c",
                        test + " || { " + change + " && " + test + "; }").start();
                if (root.waitFor() == 0) {
                    blocked = block;
                } else {
                    Log.w("ColorClock", "Could not change Galaxy S III power key state");
                }
            } catch (IOException e) {
                Log.w("ColorClock", "Power key control needs root access", e);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        });
    }
}
