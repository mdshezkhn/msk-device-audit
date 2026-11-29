package com.msk.deviceaudit.hw;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.telephony.ServiceState;
import android.telephony.SignalStrength;
import android.telephony.TelephonyManager;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Signal & RF Analysis (v1.6.3).
 * - Live cellular signal (bars, dBm, network type) and Wi-Fi (RSSI, link speed).
 * - 30-second sampling -> avg/min/max + stability for both radios.
 * - COMPARATIVE analysis tables (what each dBm range means) and a
 *   RADIATION EMISSION LEVEL estimate: LOW / NORMAL / ELEVATED / HIGH.
 *
 * Honesty note (shown in-app): apps cannot read the modem's actual transmit power,
 * and SAR is a fixed certification value of the hardware, not live data. But signal
 * strength is the main physical driver of transmit power (weak coverage -> modem
 * transmits harder), so this comparative level is a legitimate engineering estimate.
 * No new permissions: signal polling and Wi-Fi state are permission-free/normal.
 */
public class SignalActivity extends Activity {

    // ---- verdicts ----
    private static final int R_LOW = 0, R_NORMAL = 1, R_ELEVATED = 2, R_HIGH = 3, R_NONE = -1;
    private static final String[] RAD_NAME = {"LOW", "NORMAL", "ELEVATED", "HIGH"};
    private static final int[] RAD_COLOR = {0xFF5AC26A, 0xFF9CC86A, 0xFFF0A93B, 0xFFF0563B};

    private LinearLayout root, liveBox, analBox;
    private TextView tvCell, tvWifi, tvAir, tvSamples, tvAnal, tvRad, tvRadNote;
    private Button btnRun, btnClear;
    private final Handler ui = new Handler(Looper.getMainLooper());
    private boolean running = false;

    // ---- sampled data ----
    private final List<Integer> cellDbm = new ArrayList<Integer>();
    private final List<Integer> wifiDbm = new ArrayList<Integer>();
    private int cellLevelNow = -1, netType = 0, callState = -1;
    private String operator = "", netTypeName = "", svcState = "";

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        ScrollView sc = new ScrollView(this);
        sc.setBackgroundColor(0xFF14151B);
        root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        int pd = HwKit.dp(this, 14);
        root.setPadding(pd, pd, pd, HwKit.dp(this, 24));
        sc.addView(root);
        setContentView(sc);

        HwKit.header(this, root, "SIGNAL & RF ANALYSIS",
                "Cellular + Wi-Fi signal quality and a comparative radiation-emission level.");

        // ---- live box ----
        liveBox = new LinearLayout(this);
        liveBox.setOrientation(LinearLayout.VERTICAL);
        liveBox.setBackground(ROUNDED);
        int p = HwKit.dp(this, 12);
        liveBox.setPadding(p, p, p, p);
        root.addView(liveBox);

        tvCell = HwKit.tv(this, "cellular: ...", 13f, 0xFFEDEDF2);
        tvCell.setTypeface(Typeface.MONOSPACE);
        liveBox.addView(tvCell);
        tvWifi = HwKit.tv(this, "wi-fi: ...", 13f, 0xFFEDEDF2);
        tvWifi.setTypeface(Typeface.MONOSPACE);
        liveBox.addView(tvWifi);
        tvAir = HwKit.tv(this, "", 12f, 0xFFF0A93B);
        tvAir.setTypeface(Typeface.MONOSPACE);
        liveBox.addView(tvAir);

        tvSamples = HwKit.tv(this, " ", 12f, HwKit.GRAY);
        tvSamples.setTypeface(Typeface.MONOSPACE);
        root.addView(tvSamples);

        // ---- buttons ----
        LinearLayout rowBtn = new LinearLayout(this);
        rowBtn.setOrientation(LinearLayout.HORIZONTAL);
        root.addView(rowBtn);
        btnRun = HwKit.btn(this, "\u25b6 SAMPLE 30s + ANALYZE");
        btnRun.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { startSampling(); }
        });
        rowBtn.addView(btnRun, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        btnClear = HwKit.btn(this, "CLEAR");
        btnClear.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { clearAnalysis(); }
        });
        rowBtn.addView(btnClear, new LinearLayout.LayoutParams(HwKit.dp(this, 96), LinearLayout.LayoutParams.WRAP_CONTENT));

        // ---- analysis box ----
        analBox = new LinearLayout(this);
        analBox.setOrientation(LinearLayout.VERTICAL);
        analBox.setBackground(ROUNDED);
        analBox.setPadding(p, p, p, p);
        root.addView(analBox);

        tvAnal = HwKit.tv(this, "Run SAMPLE to produce the comparative analysis.", 12.5f, HwKit.GRAY);
        tvAnal.setTypeface(Typeface.MONOSPACE);
        analBox.addView(tvAnal);

        tvRad = HwKit.tv(this, "", 22f, 0xFFEDEDF2);
        tvRad.setTypeface(Typeface.DEFAULT_BOLD);
        tvRad.setGravity(Gravity.CENTER);
        tvRad.setPadding(0, HwKit.dp(this, 10), 0, HwKit.dp(this, 2));
        analBox.addView(tvRad);
        tvRadNote = HwKit.tv(this, "", 12f, 0xFFEDEDF2);
        tvRadNote.setPadding(0, 0, 0, 0);
        analBox.addView(tvRadNote);

        TextView legal = HwKit.tv(this,
                "How the emission level works: an app cannot read the modem's real transmit power, and SAR is a fixed certification value burned into the hardware, not live data. But radio physics is deterministic: the weaker the received signal, the harder the modem transmits to be heard. This panel rates that driver comparatively (LOW / NORMAL / ELEVATED / HIGH).",
                11f, HwKit.GRAY);
        legal.setPadding(0, HwKit.dp(this, 12), 0, 0);
        root.addView(legal);

        tick();
    }

    private static final GradientDrawable ROUNDED = rounded();
    private static GradientDrawable rounded() {
        GradientDrawable g = new GradientDrawable();
        g.setColor(0xFF1D1F27);
        g.setCornerRadius(14f);
        return g;
    }

    @Override
    protected void onResume() { super.onResume(); tick(); }

    @Override
    protected void onDestroy() { super.onDestroy(); ui.removeCallbacksAndMessages(null); }

    // ============================ live reading ============================

    private void tick() {
        try {
            TelephonyManager tm = (TelephonyManager) getSystemService(TELEPHONY_SERVICE);
            if (tm == null) {
                tvCell.setText("cellular: unavailable on this device");
            } else {
                SignalStrength ss = tm.getSignalStrength();          // permission-free
                cellLevelNow = ss == null ? -1 : ss.getLevel();      // 0..4
                int dbm = ssDbm(ss);
                netType = safeNetType(tm);
                netTypeName = netName(netType);
                operator = safeOpName(tm);
                callState = safeCallState(tm);
                boolean out = safeServiceState(tm);
                svcState = out ? "NO SERVICE (searching)" : "in service";

                String line = "CELLULAR  ";
                line += dbm == Integer.MAX_VALUE ? "dBm n/a" : dbm + " dBm";
                line += "  bars " + (cellLevelNow < 0 ? "?" : String.valueOf(cellLevelNow) + "/4");
                line += "\n          " + netTypeName + " \u00b7 " + svcState;
                if (operator != null && operator.length() > 0) line += " \u00b7 " + operator;
                if (callState == TelephonyManager.CALL_STATE_OFFHOOK || callState == TelephonyManager.CALL_STATE_RINGING)
                    line += " \u00b7 CALL ACTIVE";
                tvCell.setText(line);
            }
        } catch (Throwable t) {
            tvCell.setText("cellular: blocked by device (" + t.getClass().getSimpleName() + ")");
        }

        try {
            android.net.wifi.WifiManager wm = (android.net.wifi.WifiManager) getApplicationContext()
                    .getSystemService(android.content.Context.WIFI_SERVICE);
            android.net.wifi.WifiInfo wi = wm == null ? null : wm.getConnectionInfo();
            if (wm == null || wi == null || wi.getNetworkId() == -1) {
                tvWifi.setText("wi-fi: not connected");
            } else {
                int r = wi.getRssi();
                int mb = wi.getLinkSpeed();
                String ssid = "?";
                try { ssid = wi.getSSID(); } catch (Throwable ignored) {}
                if (ssid == null || ssid.equals("<unknown ssid>")) ssid = "(hidden - needs location perm)";
                tvWifi.setText("WI-FI      " + r + " dBm  \u00b7  " + rssiName(r) + "  \u00b7  "
                        + (mb > 0 ? mb + " Mbps" : "link n/a") + "\n          " + ssid);
            }
        } catch (Throwable t) {
            tvWifi.setText("wi-fi: blocked by device (" + t.getClass().getSimpleName() + ")");
        }

        try {
            android.telephony.TelephonyManager tm2 = (TelephonyManager) getSystemService(TELEPHONY_SERVICE);
            boolean air = tm2 != null && tm2.isNetworkRoaming();
            tvAir.setText(air ? "ROAMING active - registration power can be higher" : "");
        } catch (Throwable ignored) { tvAir.setText(""); }

        if (running) {
            int dbm = currentCellDbm();
            if (dbm != Integer.MAX_VALUE) cellDbm.add(dbm);
            int r = currentWifiDbm();
            if (r != Integer.MAX_VALUE) wifiDbm.add(r);
            int done = Math.max(cellDbm.size(), wifiDbm.size());
            tvSamples.setText("sampling... " + done + "/15  (cell " + cellDbm.size() + ", wifi " + wifiDbm.size() + ")");
            if (done >= 15) { running = false; analyze(); }
            else ui.postDelayed(new Runnable() { @Override public void run() { tick(); } }, 2000);
        }
    }

    private static int ssDbm(SignalStrength ss) {
        if (ss == null) return Integer.MAX_VALUE;
        try {
            for (android.telephony.CellSignalStrength css : ss.getCellSignalStrengths()) {
                int d = css.getDbm();
                if (d != Integer.MAX_VALUE && d < -20 && d > -160) return d;
            }
        } catch (Throwable ignored) {}
        return Integer.MAX_VALUE;
    }

    private int currentCellDbm() {
        try {
            TelephonyManager tm = (TelephonyManager) getSystemService(TELEPHONY_SERVICE);
            SignalStrength ss = tm == null ? null : tm.getSignalStrength();
            return ssDbm(ss);
        } catch (Throwable t) { return Integer.MAX_VALUE; }
    }

    private int currentWifiDbm() {
        try {
            android.net.wifi.WifiManager wm = (android.net.wifi.WifiManager) getApplicationContext()
                    .getSystemService(android.content.Context.WIFI_SERVICE);
            android.net.wifi.WifiInfo wi = wm == null ? null : wm.getConnectionInfo();
            if (wm == null || wi == null || wi.getNetworkId() == -1) return Integer.MAX_VALUE;
            return wi.getRssi();
        } catch (Throwable t) { return Integer.MAX_VALUE; }
    }

    private int safeNetType(TelephonyManager tm) {
        try { return tm.getNetworkType(); } catch (Throwable t) { return 0; }
    }
    private String safeOpName(TelephonyManager tm) {
        try { return tm.getNetworkOperatorName(); } catch (Throwable t) { return ""; }
    }
    private int safeCallState(TelephonyManager tm) {
        try { return tm.getCallState(); } catch (Throwable t) { return -1; }
    }
    private boolean safeServiceState(TelephonyManager tm) {
        try {
            ServiceState st = tm.getServiceState();
            return st != null && st.getState() != ServiceState.STATE_IN_SERVICE;
        } catch (Throwable t) { return false; }
    }

    private static String netName(int t) {
        switch (t) {
            case 20: return "5G (NR)";
            case 19: return "LTE-A (4G+)";
            case 18: return "IWLAN";
            case 17: return "TD-SCDMA";
            case 16: return "GSM";
            case 15: return "HSPA+ (3G)";
            case 14: return "eHRPD";
            case 13: return "LTE (4G)";
            case 12: case 11: case 10: return "3G / EVDO";
            case 9: case 8: return "HSPA (3G)";
            case 7: return "1xRTT";
            case 6: case 5: case 4: case 3: return "EVDO (3G)";
            case 2: return "GPRS/EDGE (2G)";
            case 1: return "GSM (2G)";
            default: return "mobile network";
        }
    }

    // ============================ sampling ============================

    private void startSampling() {
        if (running) return;
        cellDbm.clear(); wifiDbm.clear();
        running = true;
        tvRad.setText(""); tvRadNote.setText("");
        tvAnal.setText("Sampling every 2 seconds... keep the phone where it is.");
        btnRun.setEnabled(false);
        btnRun.setText("SAMPLING...");
        tick();
    }

    private void clearAnalysis() {
        cellDbm.clear(); wifiDbm.clear();
        running = false;
        tvAnal.setText("Run SAMPLE to produce the comparative analysis.");
        tvRad.setText(""); tvRadNote.setText("");
        tvSamples.setText(" ");
        btnRun.setEnabled(true); btnRun.setText("\u25b6 SAMPLE 30s + ANALYZE");
    }

    private void analyze() {
        btnRun.setEnabled(true);
        btnRun.setText("\u25b6 SAMPLE 30s + ANALYZE");
        if (cellDbm.size() == 0 && wifiDbm.size() == 0) {
            tvAnal.setText("No readable samples (airplane mode? not on Wi-Fi?).");
            return;
        }
        StringBuilder sb = new StringBuilder();
        sb.append("COMPARATIVE ANALYSIS (").append(HwKit.stamp()).append(")\n\n");

        // ---- cellular table ----
        if (cellDbm.size() > 0) {
            Stat s = stat(cellDbm);
            int rad = cellRadLevel(s.avg);
            sb.append("CELLULAR ").append(netTypeName).append("\n");
            sb.append(String.format(Locale.US,
                    "  avg %d dBm \u00b7 best %d \u00b7 worst %d \u00b7 bars %d/4\n",
                    s.avg, s.best, s.worst, cellLevelNow));
            sb.append("  ").append(cellRating(s.avg)).append("\n");
            sb.append("  stability: ").append(s.stable ? "STEADY (healthy antenna/area)" : "FLAPPING (roaming between towers/moving)").append("\n\n");

            // store + radiation verdict
            HwStore.putNum(this, HwStore.N_CELL_DBM, s.avg);
            int mod = radiationMod();
            int radFinal = clampRad(rad + mod);
            HwStore.putNumStr(this, HwStore.N_RAD, RAD_NAME[radFinal]);

            tvRad.setTextColor(RAD_COLOR[radFinal]);
            tvRad.setText("RADIATION EMISSION LEVEL: " + RAD_NAME[radFinal]);
            tvRadNote.setText(radNote(radFinal, s.avg));
            sb.append(radNote(radFinal, s.avg)).append("\n");
        }

        // ---- wifi table ----
        if (wifiDbm.size() > 0) {
            Stat w = stat(wifiDbm);
            HwStore.putNum(this, HwStore.N_WIFI_RSSI, w.avg);
            sb.append("\nWI-FI\n");
            sb.append(String.format(Locale.US, "  avg %d dBm \u00b7 best %d \u00b7 worst %d\n", w.avg, w.best, w.worst));
            sb.append("  ").append(rssiName(w.avg)).append("\n");
            sb.append("  stability: ").append(w.stable ? "STEADY" : "FLAPPING (distance/interference)").append("\n");
        }

        sb.append("\nREFERENCE SCALE (cellular dBm)\n");
        sb.append("  \u2265 -75   EXCELLENT - strong, modem idles\n");
        sb.append("  -75..-85 GOOD - normal conditions\n");
        sb.append("  -85..-95 FAIR - usable, power rises\n");
        sb.append("  -95..-105 WEAK - modem works hard\n");
        sb.append("  < -105  VERY POOR - near max TX power\n\n");
        sb.append("REFERENCE SCALE (wi-fi RSSI)\n");
        sb.append("  \u2265 -55 EXCELLENT \u00b7 -55..-67 GOOD \u00b7 -67..-75 FAIR\n");
        sb.append("  -75..-85 WEAK \u00b7 < -85 VERY POOR\n");
        tvAnal.setText(sb.toString());

        String snap = "SIGNAL cell avg " + (cellDbm.size() > 0 ? String.valueOf(stat(cellDbm).avg) + " dBm" : "n/a")
                + " \u00b7 wifi avg " + (wifiDbm.size() > 0 ? String.valueOf(stat(wifiDbm).avg) + " dBm" : "n/a")
                + " \u00b7 emission " + HwStore.get(this, HwStore.N_RAD);
        HwStore.put(this, HwStore.SIGNAL, snap);
        Toast.makeText(this, "Analysis complete - result saved to report", Toast.LENGTH_SHORT).show();
    }

    // ============================ rating math ============================

    private static class Stat {
        int avg, best, worst; boolean stable;
    }

    private static Stat stat(List<Integer> v) {
        Stat s = new Stat();
        long sum = 0; int min = -200, max = -20;
        int flips = 0;
        Integer prev = null;
        for (Integer x : v) {
            sum += x;
            if (x < min) min = x;
            if (x > max) max = x;
            if (prev != null && Math.abs(x - prev) > 6) flips++;
            prev = x;
        }
        s.avg = (int) (sum / Math.max(1, v.size()));
        s.best = max; s.worst = min;
        s.stable = flips <= Math.max(1, v.size() / 4);
        return s;
    }

    /** modem TX-power estimate purely from received signal */
    private static int cellRadLevel(int dbm) {
        if (dbm <= -105) return R_HIGH;
        if (dbm <= -95) return R_ELEVATED;
        if (dbm <= -85) return R_NORMAL;
        return R_LOW;
    }

    /** state modifiers: airplane/searching/call/wifi shift the comparative level */
    private int radiationMod() {
        int m = 0;
        TelephonyManager tm = (TelephonyManager) getSystemService(TELEPHONY_SERVICE);
        if (tm == null) return 0;
        try {
            if (tm.getServiceState() != null && tm.getServiceState().getState() == ServiceState.STATE_EMERGENCY_ONLY)
                m = R_HIGH; // searching hard
        } catch (Throwable ignored) {}
        if (callState == TelephonyManager.CALL_STATE_OFFHOOK) m += 0; // noted in text, not double-counted
        try {
            android.net.wifi.WifiManager wm = (android.net.wifi.WifiManager) getApplicationContext()
                    .getSystemService(android.content.Context.WIFI_SERVICE);
            if (wm != null && wm.isWifiEnabled()) m -= 1; // wifi traffic lets the modem downshift
        } catch (Throwable ignored) {}
        return m;
    }

    private static int clampRad(int v) { return v < R_LOW ? R_LOW : (v > R_HIGH ? R_HIGH : v); }

    private static String cellRating(int dbm) {
        if (dbm >= -75) return "rating: EXCELLENT";
        if (dbm >= -85) return "rating: GOOD";
        if (dbm >= -95) return "rating: FAIR";
        if (dbm >= -105) return "rating: WEAK";
        return "rating: VERY POOR (edge of coverage)";
    }

    private static String rssiName(int r) {
        if (r >= -55) return "rating: EXCELLENT";
        if (r >= -67) return "rating: GOOD";
        if (r >= -75) return "rating: FAIR (video may stutter)";
        if (r >= -85) return "rating: WEAK (VoIP risky)";
        return "rating: VERY POOR (unusable zones)";
    }

    private String radNote(int rad, int dbm) {
        StringBuilder n = new StringBuilder();
        switch (rad) {
            case R_LOW:
                n.append("Modem is transmitting BELOW its normal output - strong coverage gives it an easy uplink. Comparative level: lower than typical daily use.");
                break;
            case R_NORMAL:
                n.append("Typical certified operating range - comparable to any phone in good coverage. This is the 'normal' the SAR limit is engineered for.");
                break;
            case R_ELEVATED:
                n.append("Weak coverage - the modem is raising transmit power to hold the link. Comparative level: higher than normal. Move toward a window/outside.");
                break;
            case R_HIGH:
                n.append("Very weak coverage - uplink near maximum power. Comparative level: HIGH. Also expect faster battery drain and more warmth near the top edge.");
                break;
        }
        if (callState == TelephonyManager.CALL_STATE_OFFHOOK)
            n.append("\n\u2022 Call in progress: voice duty-cycle raises average output - speakerphone/earbuds add distance from the head.");
        try {
            android.net.wifi.WifiManager wm = (android.net.wifi.WifiManager) getApplicationContext()
                    .getSystemService(android.content.Context.WIFI_SERVICE);
            if (wm != null && wm.isWifiEnabled())
                n.append("\n\u2022 Wi-Fi connected: heavy data can ride Wi-Fi instead of cellular (and Wi-Fi calling keeps calls on it) - modem can downshift.");
        } catch (Throwable ignored) {}
        n.append("\n\u2022 Tips: hold phone by the bottom edge (antennas sit at the ends), avoid gripping the top band during calls in weak spots.");
        return n.toString();
    }
}
