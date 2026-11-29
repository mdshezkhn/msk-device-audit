package com.msk.deviceaudit.hw;

import android.app.ActivityManager;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.BatteryManager;
import android.os.Build;
import android.os.Environment;
import android.os.PowerManager;
import android.os.StatFs;
import android.util.DisplayMetrics;
import android.view.Display;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.io.BufferedReader;
import java.io.File;
import java.io.FileReader;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/** Shared helpers for the MSK Hardware Check module (Device Audit v1.6.0). All static, stateless. */
public final class HwKit {

    // MSK palette (matches MainActivity)
    public static final int VIOLET = -6519090;   // 0xFF9C86CE
    public static final int APRICOT = -279404;   // 0xFFFBBC94
    public static final int GRAY = -6641740;
    public static final int GREEN = -10814785;   // 0xFF5AC26A-ish
    public static final int RED = -43288;        // 0xFFFF5600-ish

    public static final String AUTHORITY = "com.msk.deviceaudit.files";
    public static final String DEG = "\u00b0C";

    private HwKit() {}

    public static int dp(Context c, int v) {
        return Math.round(v * c.getResources().getDisplayMetrics().density);
    }

    /** Row button (weight 1) like MainActivity.mkBtn */
    public static Button btn(Context c, String label) {
        Button b = new Button(c);
        b.setText(label);
        b.setTextSize(12f);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 1f);
        lp.setMargins(dp(c, 3), 0, dp(c, 3), 0);
        b.setLayoutParams(lp);
        return b;
    }

    /** Full-width button */
    public static Button wideBtn(Context c, String label) {
        Button b = new Button(c);
        b.setText(L.t(c, label));
        b.setTextSize(12f);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.setMargins(dp(c, 3), dp(c, 3), dp(c, 3), dp(c, 3));
        b.setLayoutParams(lp);
        return b;
    }

    public static TextView tv(Context c, String text, float size, int color) {
        TextView t = new TextView(c);
        t.setText(L.t(c, text));
        t.setTextSize(size);
        t.setTextColor(color);
        return t;
    }

    public static void header(Context c, LinearLayout root, String title, String sub) {
        TextView t = tv(c, title, 21f, VIOLET);
        t.setTypeface(null, 1);
        root.addView(t);
        if (sub != null) {
            TextView s = tv(c, sub, 12f, GRAY);
            s.setPadding(0, dp(c, 2), 0, dp(c, 8));
            root.addView(s);
        }
    }

    // ---------------------------------------------------------------- battery

    /** Sticky ACTION_BATTERY_CHANGED read (no receiver needed, no permission). */
    public static Intent batt(Context c) {
        try {
            return c.registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
        } catch (Throwable t) {
            return null;
        }
    }

    public static int level(Intent b) { return b == null ? -1 : b.getIntExtra(BatteryManager.EXTRA_LEVEL, -1); }
    public static int scale(Intent b) { return b == null ? 100 : b.getIntExtra(BatteryManager.EXTRA_SCALE, 100); }
    public static int status(Intent b) { return b == null ? -1 : b.getIntExtra(BatteryManager.EXTRA_STATUS, -1); }
    public static int plugged(Intent b) { return b == null ? 0 : b.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0); }
    public static int health(Intent b) { return b == null ? -1 : b.getIntExtra(BatteryManager.EXTRA_HEALTH, -1); }
    public static int cycles(Intent b) { return b == null ? -1 : b.getIntExtra(BatteryManager.EXTRA_CYCLE_COUNT, -1); }
    public static String mfgDate(Intent b) { return b == null ? null : b.getStringExtra("manufacturing_date"); } // hidden extra (no public constant in API 34)

    /** Battery temperature in degrees Celsius (EXTRA_TEMPERATURE is tenths). */
    public static float battTemp(Intent b) {
        return b == null ? Float.NaN : b.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, Integer.MIN_VALUE) / 10f;
    }

    public static float volts(Intent b) {
        return b == null ? Float.NaN : b.getIntExtra(BatteryManager.EXTRA_VOLTAGE, -1) / 1000f;
    }

    public static int prop(Context c, int id) {
        try {
            BatteryManager bm = (BatteryManager) c.getSystemService(Context.BATTERY_SERVICE);
            return bm == null ? Integer.MIN_VALUE : bm.getIntProperty(id);
        } catch (Throwable t) {
            return Integer.MIN_VALUE;
        }
    }

    public static String statusName(int s) {
        switch (s) {
            case BatteryManager.BATTERY_STATUS_CHARGING: return "charging";
            case BatteryManager.BATTERY_STATUS_DISCHARGING: return "discharging";
            case BatteryManager.BATTERY_STATUS_FULL: return "full";
            case BatteryManager.BATTERY_STATUS_NOT_CHARGING: return "not charging";
            default: return "unknown";
        }
    }

    public static String healthName(int h) {
        switch (h) {
            case BatteryManager.BATTERY_HEALTH_GOOD: return "GOOD";
            case BatteryManager.BATTERY_HEALTH_OVERHEAT: return "OVERHEAT";
            case BatteryManager.BATTERY_HEALTH_DEAD: return "DEAD";
            case BatteryManager.BATTERY_HEALTH_OVER_VOLTAGE: return "OVER-VOLTAGE";
            case BatteryManager.BATTERY_HEALTH_UNSPECIFIED_FAILURE: return "FAILURE";
            case BatteryManager.BATTERY_HEALTH_COLD: return "COLD";
            default: return "unknown";
        }
    }

    // ---------------------------------------------------------------- thermal

    /** Thermal status code, -1 if API < 29 or unavailable. */
    public static int thermalStatus(Context c) {
        if (Build.VERSION.SDK_INT < 29) return -1;
        try {
            PowerManager pm = (PowerManager) c.getSystemService(Context.POWER_SERVICE);
            return pm == null ? -1 : pm.getCurrentThermalStatus();
        } catch (Throwable t) {
            return -1;
        }
    }

    public static String thermalName(int s) {
        if (s < 0) return "n/a";
        switch (s) {
            case PowerManager.THERMAL_STATUS_NONE: return "NONE";
            case PowerManager.THERMAL_STATUS_LIGHT: return "LIGHT";
            case PowerManager.THERMAL_STATUS_MODERATE: return "MODERATE";
            case PowerManager.THERMAL_STATUS_SEVERE: return "SEVERE";
            case PowerManager.THERMAL_STATUS_CRITICAL: return "CRITICAL";
            case PowerManager.THERMAL_STATUS_EMERGENCY: return "EMERGENCY";
            case PowerManager.THERMAL_STATUS_SHUTDOWN: return "SHUTDOWN";
            default: return "?" + s;
        }
    }

    /** Try-read kernel thermal zones (millidegrees). Many devices deny app reads - returns null then. */
    public static String zones(Context c) {
        try {
            StringBuilder sb = new StringBuilder();
            int found = 0;
            for (int i = 0; i < 12 && found < 4; i++) {
                String base = "/sys/class/thermal/thermal_zone" + i + "/";
                String type = readOneLine(base + "type");
                String raw = readOneLine(base + "temp");
                if (raw == null) break; // first unreadable zone => whole tree blocked
                try {
                    float t = Integer.parseInt(raw.trim()) / 1000f;
                    if (t < -20f || t > 150f) continue;
                    if (sb.length() > 0) sb.append(" \u00b7 ");
                    sb.append(type == null ? ("z" + i) : type).append(" ").append(String.format(Locale.US, "%.1f", t)).append(DEG);
                    found++;
                } catch (NumberFormatException ignored) { }
            }
            return sb.length() > 0 ? sb.toString() : null;
        } catch (Throwable t) {
            return null;
        }
    }

    private static String readOneLine(String path) {
        try {
            BufferedReader r = new BufferedReader(new FileReader(path));
            String line = r.readLine();
            r.close();
            return line;
        } catch (Throwable t) {
            return null;
        }
    }

    // ---------------------------------------------------------------- device

    public static String ramLine(Context c) {
        try {
            ActivityManager.MemoryInfo mi = new ActivityManager.MemoryInfo();
            ActivityManager am = (ActivityManager) c.getSystemService(Context.ACTIVITY_SERVICE);
            am.getMemoryInfo(mi);
            return String.format(Locale.US, "%.1f GB total \u00b7 %.1f GB free",
                    mi.totalMem / 1073741824.0, mi.availMem / 1073741824.0);
        } catch (Throwable t) {
            return "?";
        }
    }

    public static String storageLine() {
        try {
            File dir = Environment.getExternalStorageDirectory();
            StatFs st = new StatFs(dir.getAbsolutePath());
            long total = st.getTotalBytes(), free = st.getAvailableBytes();
            return String.format(Locale.US, "%.0f GB free of %.0f GB (%d%% free)",
                    free / 1073741824.0, total / 1073741824.0, (int) (total <= 0 ? 0 : free * 100 / total));
        } catch (Throwable t) {
            return "?";
        }
    }

    public static String socLine() {
        String soc = Build.VERSION.SDK_INT >= 31 ? (Build.SOC_MANUFACTURER + " " + Build.SOC_MODEL) : Build.HARDWARE;
        return soc + " (" + Runtime.getRuntime().availableProcessors() + " cores)";
    }

    public static String screenLine(Context c) {
        try {
            DisplayMetrics dm = new DisplayMetrics();
            Display d = ((android.view.WindowManager) c.getSystemService(Context.WINDOW_SERVICE)).getDefaultDisplay();
            d.getRealMetrics(dm);
            return String.format(Locale.US, "%dx%d \u00b7 %.0f Hz \u00b7 %.2fx",
                    dm.widthPixels, dm.heightPixels, d.getRefreshRate(), dm.density);
        } catch (Throwable t) {
            return "?";
        }
    }

    // ---------------------------------------------------------------- misc

    public static String now() {
        return new SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(new Date());
    }

    public static String stamp() {
        return new SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(new Date());
    }

    public static String fmtA(int microAmps) {
        if (microAmps == Integer.MIN_VALUE) return "?";
        if (Math.abs(microAmps) >= 1000000) return String.format(Locale.US, "%.2f A", microAmps / 1000000.0);
        return String.format(Locale.US, "%.0f mA", microAmps / 1000.0);
    }

    public static String mmss(long sec) {
        return String.format(Locale.US, "%d:%02d", sec / 60, sec % 60);
    }

    /** Files served by AuditProvider must sit directly in getExternalFilesDir(null) (fallback filesDir). */
    public static File hwDir(Context c) {
        File f = c.getExternalFilesDir(null);
        return f != null ? f : c.getFilesDir();
    }

    /** Content URI shaped exactly like MainActivity.fireShare (last segment = filename). */
    public static android.net.Uri hwUri(String fileName) {
        return new android.net.Uri.Builder().scheme("content").authority(AUTHORITY)
                .appendPath("hw").appendPath(fileName).build();
    }
}
