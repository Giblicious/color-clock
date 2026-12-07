package com.giblicious.colorclock;

import android.content.Intent;
import android.os.BatteryManager;
import java.text.NumberFormat;

/** The battery state reported by Android, independent of any charge limiter. */
final class BatteryStatus {
    private final String level;
    private final String state;
    private final String warning;

    private BatteryStatus(String level, String state, String warning) {
        this.level = level;
        this.state = state;
        this.warning = warning;
    }

    static BatteryStatus from(Intent battery) {
        if (battery == null) return new BatteryStatus(null, "Battery unavailable", null);
        if (!battery.getBooleanExtra(BatteryManager.EXTRA_PRESENT, true)) {
            return new BatteryStatus(null, "No battery detected", null);
        }

        int level = battery.getIntExtra(BatteryManager.EXTRA_LEVEL, -1);
        int scale = battery.getIntExtra(BatteryManager.EXTRA_SCALE, 0);
        double fraction = scale > 0 && level >= 0 && level <= scale ? (double) level / scale : -1;
        String percent = fraction < 0 ? null : NumberFormat.getPercentInstance().format(fraction);
        int status = battery.getIntExtra(BatteryManager.EXTRA_STATUS, BatteryManager.BATTERY_STATUS_UNKNOWN);
        int power = battery.getIntExtra(BatteryManager.EXTRA_PLUGGED, -1);
        String state;
        if (status == BatteryManager.BATTERY_STATUS_CHARGING) state = "Charging";
        else if (power > 0) state = status == BatteryManager.BATTERY_STATUS_FULL ? "Fully charged" : "Plugged in, not charging";
        else if (power == 0 || status == BatteryManager.BATTERY_STATUS_DISCHARGING) state = "On battery";
        else state = "Battery";

        String warning;
        switch (battery.getIntExtra(BatteryManager.EXTRA_HEALTH, BatteryManager.BATTERY_HEALTH_UNKNOWN)) {
            case BatteryManager.BATTERY_HEALTH_OVERHEAT: warning = "Battery too hot"; break;
            case BatteryManager.BATTERY_HEALTH_COLD: warning = "Battery too cold"; break;
            case BatteryManager.BATTERY_HEALTH_OVER_VOLTAGE:
            case BatteryManager.BATTERY_HEALTH_DEAD:
            case BatteryManager.BATTERY_HEALTH_UNSPECIFIED_FAILURE: warning = "Battery fault"; break;
            default:
                warning = fraction < 0 || status == BatteryManager.BATTERY_STATUS_CHARGING ? null
                        : fraction <= 0.05 ? "Battery very low" : fraction <= 0.15 ? "Low battery" : null;
        }
        return new BatteryStatus(percent, state, warning);
    }

    boolean hasWarning() { return warning != null; }

    String label() {
        String message = hasWarning() ? warning : state;
        return level == null ? message : message + " · " + level;
    }
}
