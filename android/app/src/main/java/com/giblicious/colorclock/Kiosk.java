package com.giblicious.colorclock;

import android.app.Activity;
import android.app.ActivityManager;
import android.app.admin.DevicePolicyManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.UserManager;
import android.provider.Settings;

/**
 * Device-owner policies that turn the phone into a dedicated display. With the kiosk off, every
 * one of them is undone, so the phone works like any other: its own home screen, lock screen,
 * status bar, and a screen that sleeps.
 */
final class Kiosk {
    private Kiosk() {}

    static ComponentName admin(Context context) { return new ComponentName(context, AdminReceiver.class); }

    /** The clock's entry as a home screen; switched on only while the kiosk is. */
    static ComponentName home(Context context) { return new ComponentName(context, "com.giblicious.colorclock.Home"); }

    private static DevicePolicyManager dpm(Context context) {
        return (DevicePolicyManager) context.getSystemService(Context.DEVICE_POLICY_SERVICE);
    }

    static boolean supportsLockTask() { return Build.VERSION.SDK_INT >= 23; }

    static boolean isDeviceOwner(Context context) {
        return Build.VERSION.SDK_INT >= 23
                && dpm(context).isDeviceOwnerApp(context.getPackageName());
    }

    static boolean isLocked(Context context) {
        return Build.VERSION.SDK_INT >= 23
                && context.getSystemService(ActivityManager.class).getLockTaskModeState() == ActivityManager.LOCK_TASK_MODE_LOCKED;
    }

    /** Applies the standing device-owner policies. Safe to call repeatedly. */
    static void applyPolicies(Context context) {
        if (Build.VERSION.SDK_INT < 23 || !isDeviceOwner(context)) return;
        DevicePolicyManager dpm = dpm(context);
        ComponentName admin = admin(context);
        Prefs prefs = new Prefs(context);
        // Only an allowed app can pin itself, and the manifest has the clock pin itself whenever it
        // opens while allowed. So with the kiosk off it must not be allowed, or opening it locks it.
        dpm.setLockTaskPackages(admin, prefs.kioskWanted() ? new String[] {context.getPackageName()} : new String[0]);
        // Keep the power menu so the phone can be restarted by hand, except under child lock.
        if (Build.VERSION.SDK_INT >= 28) {
            dpm.setLockTaskFeatures(admin, prefs.childLock() ? DevicePolicyManager.LOCK_TASK_FEATURE_NONE : DevicePolicyManager.LOCK_TASK_FEATURE_GLOBAL_ACTIONS);
        }
        if (prefs.kioskWanted()) {
            String stayOn = String.valueOf(android.os.BatteryManager.BATTERY_PLUGGED_AC
                    | android.os.BatteryManager.BATTERY_PLUGGED_USB
                    | android.os.BatteryManager.BATTERY_PLUGGED_WIRELESS);
            dpm.setGlobalSetting(admin, Settings.Global.STAY_ON_WHILE_PLUGGED_IN, stayOn);
        }
        if (BuildConfig.KITKAT_BUILD) setLegacyRestrictions(dpm, admin, prefs.kioskWanted());
        LegacyPowerButton.setBlocked(prefs.kioskWanted() && prefs.childLock());
    }

    static void lock(Activity activity) {
        if (Build.VERSION.SDK_INT < 23 || !isDeviceOwner(activity)) return;
        DevicePolicyManager dpm = dpm(activity);
        ComponentName admin = admin(activity);
        applyPolicies(activity);
        setHome(activity, true);
        IntentFilter home = new IntentFilter(Intent.ACTION_MAIN);
        home.addCategory(Intent.CATEGORY_HOME);
        home.addCategory(Intent.CATEGORY_DEFAULT);
        // Older versions pointed this at the activity itself; start clean, then point at the entry.
        dpm.clearPackagePersistentPreferredActivities(admin, activity.getPackageName());
        dpm.addPersistentPreferredActivity(admin, home, home(activity));
        dpm.setKeyguardDisabled(admin, true);
        dpm.setStatusBarDisabled(admin, true);
        if (!isLocked(activity)) activity.startLockTask();
    }

    static void unlock(Activity activity) {
        LegacyPowerButton.setBlocked(false);
        if (Build.VERSION.SDK_INT >= 23 && isLocked(activity)) activity.stopLockTask();
        setHome(activity, false);
        if (Build.VERSION.SDK_INT < 23 || !isDeviceOwner(activity)) return;
        DevicePolicyManager dpm = dpm(activity);
        ComponentName admin = admin(activity);
        dpm.clearPackagePersistentPreferredActivities(admin, activity.getPackageName());
        dpm.setKeyguardDisabled(admin, false);
        dpm.setStatusBarDisabled(admin, false);
        dpm.setLockTaskPackages(admin, new String[0]);
        dpm.setGlobalSetting(admin, Settings.Global.STAY_ON_WHILE_PLUGGED_IN, "0");
        if (BuildConfig.KITKAT_BUILD) setLegacyRestrictions(dpm, admin, false);
    }

    // Android 7 cannot hide the power menu through the device-owner policy.
    @android.annotation.TargetApi(23)
    private static void setLegacyRestrictions(DevicePolicyManager dpm, ComponentName admin, boolean locked) {
        if (locked) {
            dpm.addUserRestriction(admin, UserManager.DISALLOW_SAFE_BOOT);
            dpm.addUserRestriction(admin, UserManager.DISALLOW_CREATE_WINDOWS);
        } else {
            dpm.clearUserRestriction(admin, UserManager.DISALLOW_SAFE_BOOT);
            dpm.clearUserRestriction(admin, UserManager.DISALLOW_CREATE_WINDOWS);
        }
    }

    /** Offers the clock as a home screen, or takes it off the list so the phone's own launcher is home. */
    private static void setHome(Context context, boolean on) {
        int state = on ? PackageManager.COMPONENT_ENABLED_STATE_ENABLED : PackageManager.COMPONENT_ENABLED_STATE_DISABLED;
        PackageManager pm = context.getPackageManager();
        if (pm.getComponentEnabledSetting(home(context)) == state) return;
        pm.setComponentEnabledSetting(home(context), state, PackageManager.DONT_KILL_APP);
    }

    /** Hands the phone back to normal Android so the app can be uninstalled. */
    static void releaseDeviceOwner(Activity activity) {
        unlock(activity);
        if (isDeviceOwner(activity)) dpm(activity).clearDeviceOwnerApp(activity.getPackageName());
    }
}
