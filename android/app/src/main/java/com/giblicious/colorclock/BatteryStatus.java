package com.giblicious.colorclock;

import android.content.Intent;
import android.os.BatteryManager;
import java.text.NumberFormat;

/** Combines the power connection and charge information without inferring one from the other. */
final class BatteryStatus {
    private static final String SEPARATOR = " · ";
    private final String summary;
    private final String warnings;

    private BatteryStatus(String summary, String warnings) {
        this.summary = summary;
        this.warnings = warnings;
    }

    static BatteryStatus from(Intent battery, boolean usbConnected, boolean plugReadingMayBeMasked,
            int chargeLimit, int restartLevel) {
        if (battery == null) return new BatteryStatus("Battery unavailable", "");
        if (!battery.getBooleanExtra(BatteryManager.EXTRA_PRESENT, true)) {
            return new BatteryStatus("No battery detected", "");
        }

        int level = battery.getIntExtra(BatteryManager.EXTRA_LEVEL, -1);
        int scale = battery.getIntExtra(BatteryManager.EXTRA_SCALE, 0);
        double percent = scale > 0 && level >= 0 && level <= scale ? 100.0 * level / scale : -1;
        int status = battery.getIntExtra(BatteryManager.EXTRA_STATUS, BatteryManager.BATTERY_STATUS_UNKNOWN);
        int power = battery.getIntExtra(BatteryManager.EXTRA_PLUGGED, -1);
        boolean plugged = usbConnected || power > 0;
        String connection = plugged ? "Plugged in"
                : power == 0 && !plugReadingMayBeMasked ? "Not plugged in" : "Plug status unknown";
        if (!usbConnected && power == BatteryManager.BATTERY_PLUGGED_WIRELESS) connection = "Wireless power";
        StringBuilder summary = new StringBuilder(connection);
        if (percent >= 0) append(summary, NumberFormat.getPercentInstance().format(percent / 100));
        if (status == BatteryManager.BATTERY_STATUS_CHARGING) append(summary, "Charging");
        else if (plugged && status == BatteryManager.BATTERY_STATUS_FULL) append(summary, "Fully charged");

        StringBuilder warnings = new StringBuilder();
        switch (battery.getIntExtra(BatteryManager.EXTRA_HEALTH, BatteryManager.BATTERY_HEALTH_UNKNOWN)) {
            case BatteryManager.BATTERY_HEALTH_OVERHEAT: append(warnings, "Battery too hot"); break;
            case BatteryManager.BATTERY_HEALTH_COLD: append(warnings, "Battery too cold"); break;
            case BatteryManager.BATTERY_HEALTH_OVER_VOLTAGE:
            case BatteryManager.BATTERY_HEALTH_DEAD:
            case BatteryManager.BATTERY_HEALTH_UNSPECIFIED_FAILURE: append(warnings, "Battery fault"); break;
            default: break;
        }
        if (chargeLimit > 0 && percent > chargeLimit) append(warnings, "Above charge limit");
        boolean stopped = status == BatteryManager.BATTERY_STATUS_NOT_CHARGING
                || status == BatteryManager.BATTERY_STATUS_DISCHARGING;
        boolean shouldCharge = restartLevel >= 0 ? percent >= 0 && percent < restartLevel : !plugReadingMayBeMasked;
        if (plugged && stopped && shouldCharge) {
            append(warnings, "Not charging");
        }
        if (percent >= 0 && percent < 20) append(warnings, "Low battery");
        return new BatteryStatus(summary.toString(), warnings.toString());
    }

    private static void append(StringBuilder text, String part) {
        if (text.length() > 0) text.append(SEPARATOR);
        text.append(part);
    }

    String label() { return warnings.isEmpty() ? summary : summary + SEPARATOR + warnings; }
    int warningStart() { return warnings.isEmpty() ? -1 : summary.length() + SEPARATOR.length(); }
}
