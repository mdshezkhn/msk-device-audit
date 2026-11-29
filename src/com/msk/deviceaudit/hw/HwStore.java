package com.msk.deviceaudit.hw;

import android.content.Context;
import android.content.SharedPreferences;

/**
 * Result store for hardware tests. SharedPreferences "msk_hw_results".
 * Text keys hold a short first line (used for the hub summary) + detail lines.
 * Numeric "n_*" keys feed the heat verdict matrix.
 */
public final class HwStore {

    public static final String SNAPSHOT = "snapshot";
    public static final String THROTTLE = "throttle";
    public static final String IDLE = "idle";
    public static final String CHARGING = "charging";
    public static final String SCREEN = "screen";
    public static final String VIBRATE = "vibrate";
    public static final String TORCH = "torch";
    public static final String TONE = "tone";
    public static final String SENSORS = "sensors";
    public static final String NFC = "nfc";
    public static final String SIGNAL = "signal";
    public static final String VERDICT = "verdict";

    public static final String N_IDLE_MA = "n_idle_ma";
    public static final String N_IDLE_TOP = "n_idle_top";
    public static final String N_THR_DROP = "n_thr_drop";
    public static final String N_THR_MINPCT = "n_thr_minpct";
    public static final String N_THR_BTEMP = "n_thr_btemp";
    public static final String N_CHG_MA = "n_chg_ma";
    public static final String N_CHG_TRISE = "n_chg_trise";
    public static final String N_COV = "n_cov";
    public static final String N_BATT_TEMP = "n_batt_temp";
    public static final String N_BATT_HEALTH = "n_batt_health";
    public static final String N_CYCLES = "n_cycles";
    public static final String N_SENSORS = "n_sensors";
    public static final String N_CELL_DBM = "n_cell_dbm";
    public static final String N_WIFI_RSSI = "n_wifi_rssi";
    public static final String N_RAD = "n_rad";

    private HwStore() {}

    private static SharedPreferences p(Context c) {
        return c.getSharedPreferences("msk_hw_results", 0);
    }

    public static void put(Context c, String key, String val) {
        p(c).edit().putString(key, val).putLong(key + "|t", System.currentTimeMillis()).apply();
    }

    public static void putNum(Context c, String key, float val) {
        p(c).edit().putFloat(key, val).putLong(key + "|t", System.currentTimeMillis()).apply();
    }

    public static void putNumStr(Context c, String key, String val) {
        p(c).edit().putString(key, val).putLong(key + "|t", System.currentTimeMillis()).apply();
    }

    public static String get(Context c, String key) {
        return p(c).getString(key, null);
    }

    public static String getStr(Context c, String key) {
        return p(c).getString(key, null);
    }

    public static float getNum(Context c, String key, float def) {
        try {
            return p(c).getFloat(key, def);
        } catch (Throwable t) {
            return def;
        }
    }

    public static boolean has(Context c, String key) {
        return p(c).contains(key);
    }

    public static String age(Context c, String key) {
        long t = p(c).getLong(key + "|t", 0);
        if (t == 0) return "";
        long m = (System.currentTimeMillis() - t) / 60000L;
        if (m < 1) return "just now";
        if (m < 60) return m + " min ago";
        if (m < 1440) return (m / 60) + " h " + (m % 60) + " m ago";
        return (m / 1440) + " d ago";
    }

    /** First line of a stored result (the short summary). */
    public static String shortLine(Context c, String key) {
        String v = get(c, key);
        if (v == null) return null;
        int i = v.indexOf('\n');
        return i > 0 ? v.substring(0, i) : v;
    }

    public static void clear(Context c) {
        p(c).edit().clear().apply();
    }
}
