package com.giblicious.colorclock;

import android.os.Build;
import android.util.Xml;
import java.io.InputStream;
import org.xmlpull.v1.XmlPullParser;

/** Reads the installed limiter's percentage limits without changing its settings. */
final class S3ChargeLimit {
    private static final String SETTINGS =
            "/data/data/com.slash.batterychargelimit/shared_prefs/Settings.xml";
    static final S3ChargeLimit UNKNOWN = new S3ChargeLimit(-1, -1);

    final int limit;
    final int restart;

    private S3ChargeLimit(int limit, int restart) {
        this.limit = limit;
        this.restart = restart;
    }

    static boolean supported() {
        return BuildConfig.KITKAT_BUILD && Build.VERSION.SDK_INT == 25 && "d2spr".equals(Build.DEVICE);
    }

    static S3ChargeLimit read() {
        Process process = null;
        try {
            process = new ProcessBuilder("/system/bin/su", "0", "cat", SETTINGS).start();
            try (InputStream input = process.getInputStream()) {
                return parse(input);
            }
        } catch (Exception ignored) {
            return UNKNOWN;
        } finally {
            if (process != null) process.destroy();
        }
    }

    static S3ChargeLimit parse(InputStream input) throws Exception {
        XmlPullParser xml = Xml.newPullParser();
        xml.setInput(input, null);
        boolean enabled = false;
        boolean voltageMode = false;
        int limit = -1;
        int restart = -1;
        for (int event = xml.next(); event != XmlPullParser.END_DOCUMENT; event = xml.next()) {
            if (event != XmlPullParser.START_TAG || xml.getDepth() != 2) continue;
            String name = xml.getAttributeValue(null, "name");
            String value = xml.getAttributeValue(null, "value");
            if ("boolean".equals(xml.getName())) {
                if ("enable".equals(name)) enabled = "true".equals(value);
                if ("limit_by_voltage".equals(name)) voltageMode = "true".equals(value);
            } else if ("int".equals(xml.getName())) {
                if ("limit".equals(name)) limit = Integer.parseInt(value);
                if ("min".equals(name)) restart = Integer.parseInt(value);
            }
        }
        return enabled && !voltageMode && limit > 0 && limit <= 100 && restart >= 0 && restart <= limit
                ? new S3ChargeLimit(limit, restart) : UNKNOWN;
    }
}
