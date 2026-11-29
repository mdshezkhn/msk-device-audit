package com.msk.deviceaudit.hw;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.os.Bundle;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.provider.MediaStore;
import android.text.TextUtils;
import android.graphics.Typeface;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import java.io.File;
import java.io.FileOutputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.List;

/**
 * MSK Hardware Check hub (Device Audit v1.6.0).
 * Live passive dashboard (battery / thermal / RAM / storage / SoC / screen, refresh 2 s)
 * + launch point for all hardware tests + heat verdict matrix + report export.
 * Everything runs locally; no permission is requested by this screen itself.
 */
public class HardwareTestActivity extends Activity {

    private TextView live;
    private TextView results;
    private Handler ui = new Handler(Looper.getMainLooper());
    private final Runnable ticker = new Runnable() {
        @Override public void run() {
            try {
                String s = dashboard();
                live.setText(s);
                HwStore.put(HardwareTestActivity.this, HwStore.SNAPSHOT, s);
            } catch (Throwable t) { }
            ui.postDelayed(this, 2000);
        }
    };

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        setTheme(android.R.style.Theme_Material_NoActionBar);
        ScrollView sv = new ScrollView(this);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        int pd = HwKit.dp(this, 12);
        root.setPadding(pd, pd, pd, pd);

        HwKit.header(this, root, "MSK Hardware Check",
                "hardware diagnostics \u00b7 all local \u00b7 v" + ver());

        TextView hint = HwKit.tv(this, "Dashboard refreshes every 2 s. Run the heat-flow tests "
                + "(CPU throttle -> idle drain -> charging), then HEAT VERDICT and SHARE HW REPORT.", 12f, HwKit.APRICOT);
        hint.setPadding(0, 0, 0, HwKit.dp(this, 8));
        root.addView(hint);

        Button bFull = HwKit.wideBtn(this, "\u25b6 FULL DIAGNOSTIC \u2014 ONE CLICK (QUICK / DEEP)");
        bFull.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { startActivity(new Intent(HardwareTestActivity.this, FullDiagnosticsActivity.class)); }
        });
        root.addView(bFull);

        Button bSig = HwKit.wideBtn(this, "\ud83d\udcf6 SIGNAL & RF ANALYSIS (30s)");
        bSig.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { startActivity(new Intent(HardwareTestActivity.this, SignalActivity.class)); }
        });
        root.addView(bSig);

        Button bVerdict = HwKit.wideBtn(this, "\ud83c\udfe0 MY PHONE'S HEALTH REPORT (PLAIN ENGLISH)");
        bVerdict.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { startActivity(new Intent(HardwareTestActivity.this, VerdictActivity.class)); }
        });
        root.addView(bVerdict);

        Button bLang = HwKit.wideBtn(this, "\ud83c\udf10 LANGUAGE / \u092d\u093e\u0937\u093e / \u0632\u0628\u0627\u0646 / \u8bed\u8a00");
        bLang.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { L.showPicker(HardwareTestActivity.this); }
        });
        root.addView(bLang);

        live = HwKit.tv(this, "reading sensors...", 12f, 0xFFE8E8E8);
        live.setTypeface(Typeface.MONOSPACE);
        live.setPadding(HwKit.dp(this, 8), HwKit.dp(this, 8), HwKit.dp(this, 8), HwKit.dp(this, 8));
        live.setBackgroundColor(0xFF14161C);
        root.addView(live);

        LinearLayout row1 = new LinearLayout(this); row1.setOrientation(LinearLayout.HORIZONTAL);
        Button bThr = HwKit.btn(this, "CPU THROTTLE TEST");
        bThr.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { startActivity(new Intent(HardwareTestActivity.this, CpuStressActivity.class)); }
        });
        Button bIdle = HwKit.btn(this, "IDLE DRAIN TEST");
        bIdle.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { startActivity(new Intent(HardwareTestActivity.this, IdleDrainActivity.class)); }
        });
        row1.addView(bThr); row1.addView(bIdle);
        root.addView(row1);

        LinearLayout row2 = new LinearLayout(this); row2.setOrientation(LinearLayout.HORIZONTAL);
        Button bChg = HwKit.btn(this, "CHARGING TEST");
        bChg.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { startActivity(new Intent(HardwareTestActivity.this, ChargingTestActivity.class)); }
        });
        Button bScr = HwKit.btn(this, "SCREEN + TOUCH");
        bScr.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { startActivity(new Intent(HardwareTestActivity.this, ScreenTestActivity.class)); }
        });
        row2.addView(bChg); row2.addView(bScr);
        root.addView(row2);

        LinearLayout row3 = new LinearLayout(this); row3.setOrientation(LinearLayout.HORIZONTAL);
        Button bQuick = HwKit.btn(this, "QUICK TESTS");
        bQuick.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { startActivity(new Intent(HardwareTestActivity.this, QuickTestsActivity.class)); }
        });
        Button bVerd = HwKit.btn(this, "HEAT VERDICT");
        bVerd.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { showVerdict(); }
        });
        row3.addView(bQuick); row3.addView(bVerd);
        root.addView(row3);

        Button bRep = HwKit.wideBtn(this, "SHARE HW REPORT (TXT)");
        bRep.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { shareReport(); }
        });
        root.addView(bRep);

        Button bReset = HwKit.wideBtn(this, "RESET STORED RESULTS");
        bReset.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                HwStore.clear(HardwareTestActivity.this);
                refreshResults();
                Toast.makeText(HardwareTestActivity.this, "Stored hardware results cleared", Toast.LENGTH_SHORT).show();
            }
        });
        root.addView(bReset);

        results = HwKit.tv(this, "", 12f, HwKit.GRAY);
        results.setPadding(0, HwKit.dp(this, 8), 0, 0);
        root.addView(results);

        sv.addView(root);
        setContentView(sv);
        refreshResults();
    }

    @Override
    protected void onResume() {
        super.onResume();
        ui.post(ticker);
        refreshResults();
    }

    @Override
    protected void onPause() {
        super.onPause();
        ui.removeCallbacks(ticker);
    }

    private String ver() {
        try {
            PackageInfo pi = getPackageManager().getPackageInfo(getPackageName(), 0);
            return pi.versionName;
        } catch (Throwable t) {
            return "?";
        }
    }

    // ------------------------------------------------------------- dashboard

    private String dashboard() {
        Context c = this;
        Intent batt = HwKit.batt(c);
        float temp = HwKit.battTemp(batt);
        int now = HwKit.prop(c, android.os.BatteryManager.BATTERY_PROPERTY_CURRENT_NOW);
        int cyc = HwKit.cycles(batt);
        String mfg = HwKit.mfgDate(batt);
        int therm = HwKit.thermalStatus(c);
        String z = HwKit.zones(c);

        StringBuilder sb = new StringBuilder();
        sb.append("BATTERY   ").append(HwKit.level(batt)).append("% \u00b7 ").append(HwKit.statusName(HwKit.status(batt)))
                .append(" \u00b7 ").append(String.format(java.util.Locale.US, "%.1f%s", temp, HwKit.DEG))
                .append(" \u00b7 ").append(String.format(java.util.Locale.US, "%.3f V", HwKit.volts(batt)))
                .append(" \u00b7 ").append(HwKit.healthName(HwKit.health(batt)))
                .append("\n          current ").append(HwKit.fmtA(now));
        if (cyc >= 0) sb.append(" \u00b7 cycles ").append(cyc);
        if (mfg != null) sb.append(" \u00b7 mfg ").append(mfg);
        sb.append("\nTHERMAL   ").append(HwKit.thermalName(therm));
        sb.append("\nZONES     ").append(z != null ? z : "kernel zones not readable (normal on locked devices)");
        sb.append("\nRAM       ").append(HwKit.ramLine(c));
        sb.append("\nSTORAGE   ").append(HwKit.storageLine());
        sb.append("\nSOC       ").append(HwKit.socLine());
        sb.append("\nSCREEN    ").append(HwKit.screenLine(c));
        sb.append("\nANDROID   ").append(android.os.Build.VERSION.RELEASE).append(" (API ")
                .append(android.os.Build.VERSION.SDK_INT).append(") \u00b7 ").append(android.os.Build.MODEL);
        return sb.toString();
    }

    private void refreshResults() {
        StringBuilder sb = new StringBuilder("STORED RESULTS\n");
        int n = 0;
        String[][] keys = {
                {HwStore.THROTTLE, "CPU throttle"},
                {HwStore.IDLE, "Idle drain"},
                {HwStore.CHARGING, "Charging"},
                {HwStore.SCREEN, "Screen/touch"},
                {HwStore.VIBRATE, "Vibration"},
                {HwStore.TORCH, "Torch/LED"},
                {HwStore.TONE, "Speaker"},
                {HwStore.SENSORS, "Sensors"},
                {HwStore.NFC, "NFC"},
                {HwStore.SIGNAL, "Signal/RF"},
        };
        for (String[] k : keys) {
            String line = HwStore.shortLine(this, k[0]);
            if (line != null) {
                sb.append(k[1]).append(":   ").append(line).append("  [").append(HwStore.age(this, k[0])).append("]\n");
                n++;
            }
        }
        if (n == 0) sb.append("(no tests run yet)");
        results.setText(sb.toString());
    }

    // ------------------------------------------------------------- verdict

    /** Heat diagnosis: combines live battery state + stored test numbers into a verdict matrix. */
    List<String[]> verdictLines() {
        List<String[]> out = new ArrayList<String[]>(); // {severity, text}
        Context c = this;
        Intent batt = HwKit.batt(c);
        int h = HwKit.health(batt);
        float t = HwKit.battTemp(batt);
        int cyc = HwKit.cycles(batt);
        String mfg = HwKit.mfgDate(batt);

        if (h == android.os.BatteryManager.BATTERY_HEALTH_DEAD)
            out.add(new String[]{"CRITICAL", "Battery health reports DEAD - replace the battery."});
        if (h == android.os.BatteryManager.BATTERY_HEALTH_OVERHEAT)
            out.add(new String[]{"CRITICAL", "Battery health reports OVERHEAT - hardware fault; stop charging, let it cool."});
        if (h == android.os.BatteryManager.BATTERY_HEALTH_OVER_VOLTAGE || h == android.os.BatteryManager.BATTERY_HEALTH_UNSPECIFIED_FAILURE)
            out.add(new String[]{"HIGH", "Battery health abnormal (" + HwKit.healthName(h) + ") - have it serviced."});
        if (!Float.isNaN(t) && t >= 43f)
            out.add(new String[]{"HIGH", String.format(java.util.Locale.US, "Battery is %.1f%s right now - too hot at rest. Fault or heavy charging.", t, HwKit.DEG)});
        if (!Float.isNaN(t) && t >= 38f && t < 43f)
            out.add(new String[]{"MEDIUM", String.format(java.util.Locale.US, "Battery warm at rest (%.1f%s) with no load - keep watching.", t, HwKit.DEG)});
        if (cyc > 700)
            out.add(new String[]{"MEDIUM", "Battery cycle count " + cyc + " - significant wear; extra heat + shorter runtime expected."});
        if (mfg != null && mfg.length() >= 4) {
            try {
                int year = Integer.parseInt(mfg.substring(0, 4));
                if (year <= java.util.Calendar.getInstance().get(java.util.Calendar.YEAR) - 3)
                    out.add(new String[]{"MEDIUM", "Battery manufactured " + mfg + " (>3 years old)."});
            } catch (NumberFormatException ignored) { }
        }

        if (HwStore.has(c, HwStore.IDLE)) {
            float ma = HwStore.getNum(c, HwStore.N_IDLE_MA, -1);
            String top = HwStore.getStr(c, HwStore.N_IDLE_TOP);
            if (ma > 500)
                out.add(new String[]{"HIGH", String.format(java.util.Locale.US, "Idle drain ~%.0f mA - a runaway app is the likely heat source. Force-stop suspects and repeat the test.", ma)});
            else if (ma > 300)
                out.add(new String[]{"MEDIUM", String.format(java.util.Locale.US, "Idle drain elevated (%.0f mA) - check top apps / background sync.", ma)});
            else if (ma > 0)
                out.add(new String[]{"INFO", String.format(java.util.Locale.US, "Idle drain %.0f mA - normal.", ma)});
            if (top != null && top.length() > 0)
                out.add(new String[]{"INFO", "Top foreground app during idle test: " + top + " (foreground != CPU; background apps need the ADB companion)."});
        }

        if (HwStore.has(c, HwStore.THROTTLE)) {
            float drop = HwStore.getNum(c, HwStore.N_THR_DROP, -1);
            float btemp = HwStore.getNum(c, HwStore.N_THR_BTEMP, -1);
            float minpct = HwStore.getNum(c, HwStore.N_THR_MINPCT, -1);
            if (drop >= 30)
                out.add(new String[]{"HIGH", String.format(java.util.Locale.US, "CPU throughput fell %.0f%% under load - cooling degraded (dust / thick case / dried paste) or blocked vents.", drop)});
            else if (drop >= 15)
                out.add(new String[]{"MEDIUM", String.format(java.util.Locale.US, "Moderate CPU throttling (%.0f%% drop; lowest sustained %.0f%% of peak) - typical for thin phones after ~10 min.", drop, minpct)});
            else if (drop >= 0)
                out.add(new String[]{"INFO", String.format(java.util.Locale.US, "Sustained CPU performance healthy (%.0f%% drop).", drop)});
            if (btemp >= 41)
                out.add(new String[]{"MEDIUM", String.format(java.util.Locale.US, "Battery reached %.1f%s under CPU load.", btemp, HwKit.DEG)});
            String thrText = HwStore.get(c, HwStore.THROTTLE);
            if (thrText != null && (thrText.contains("SEVERE") || thrText.contains("CRITICAL") || thrText.contains("EMERGENCY")))
                out.add(new String[]{"INFO", "Thermal governor reached SEVERE+ during the stress run (expected near limits; auto-stopped)."});
        }

        if (HwStore.has(c, HwStore.CHARGING)) {
            float ma = HwStore.getNum(c, HwStore.N_CHG_MA, -1);
            float trise = HwStore.getNum(c, HwStore.N_CHG_TRISE, -1);
            String chgText = HwStore.get(c, HwStore.CHARGING);
            if (ma > 0 && ma < 500)
                out.add(new String[]{"HIGH", String.format(java.util.Locale.US, "Charging drew only ~%.0f mA - charger/cable fault. Try a different charger + cable.", ma)});
            else if (ma >= 500)
                out.add(new String[]{"INFO", String.format(java.util.Locale.US, "Charging current ~%.0f mA - %s.", ma, ma >= 1500 ? "fast charging working" : "normal charging")});
            if (trise >= 8)
                out.add(new String[]{"HIGH", String.format(java.util.Locale.US, "Battery rose %.1f%s while charging - battery / charging-circuit concern.", trise, HwKit.DEG)});
            if (chgText != null && chgText.contains("DISCHARGING while plugged"))
                out.add(new String[]{"HIGH", "Phone DISCHARGED while plugged in - underpowered charger, bad cable, or heavy load while charging."});
        }

        String[][] quick = {
                {HwStore.VIBRATE, "Vibration motor did not buzz"},
                {HwStore.TORCH, "LED torch did not light"},
                {HwStore.TONE, "Speaker produced no tone"},
        };
        for (String[] q : quick) {
            String v = HwStore.get(c, q[0]);
            if (v != null && v.contains("FAIL")) out.add(new String[]{"MEDIUM", q[1] + "."});
        }
        if (HwStore.has(c, HwStore.SCREEN)) {
            float cov = HwStore.getNum(c, HwStore.N_COV, -1);
            if (cov >= 0 && cov < 99.5f)
                out.add(new String[]{"HIGH", String.format(java.util.Locale.US, "Touch grid coverage only %.0f%% - unresponsive touch zone(s) detected.", cov)});
        }

        // signal/radiation tie-in (v1.6.3): weak coverage = modem at high power = drain + warmth
        String rad = HwStore.get(this, HwStore.N_RAD);
        if ("HIGH".equals(rad))
            out.add(new String[]{"MEDIUM", "Signal/RF: modem transmits near maximum (very weak coverage). Expect extra battery drain and warmth near the top edge - move near a window or enable Wi-Fi calling."});
        else if ("ELEVATED".equals(rad))
            out.add(new String[]{"LOW", "Signal/RF: weak coverage raises transmit power above normal - faster battery drain in those spots."});

        // live snapshot numbers, refreshed for the report
        if (!Float.isNaN(t)) HwStore.putNum(c, HwStore.N_BATT_TEMP, t);
        if (h != -1) HwStore.putNum(c, HwStore.N_BATT_HEALTH, h);
        if (cyc >= 0) HwStore.putNum(c, HwStore.N_CYCLES, cyc);
        return out;
    }

    String verdictText() {
        List<String[]> lines = verdictLines();
        if (lines.isEmpty()) {
            return "HEAT VERDICT: NO FAULT FOUND\n\nAll measured values sit inside the normal envelope for this device class. "
                    + "Occasional warmth during gaming/charging is normal throttling, not a fault.\n\n"
                    + "Note: verdict quality depends on which tests have run. CPU throttle + idle drain + charging "
                    + "together cover the 6 most common heat causes.";
        }
        StringBuilder sb = new StringBuilder("HEAT VERDICT\n\n");
        String[] order = {"CRITICAL", "HIGH", "MEDIUM", "INFO"};
        for (String sev : order) {
            for (String[] l : lines) {
                if (sev.equals(l[0])) sb.append("[").append(l[0]).append("] ").append(l[1]).append("\n");
            }
        }
        sb.append("\nEvidence is in the stored test results above; re-run a test after any fix to confirm.");
        return sb.toString();
    }

    void showVerdict() {
        String txt = verdictText();
        HwStore.put(this, HwStore.VERDICT, "verdict computed " + HwKit.now() + (txt.startsWith("HEAT VERDICT: NO FAULT") ? " - no fault found" : " - see report"));
        TextView tv = HwKit.tv(this, txt, 13f, txt.contains("CRITICAL") || txt.contains("[HIGH]") ? 0xFFEF5350 : HwKit.GREEN);
        tv.setPadding(HwKit.dp(this, 8), HwKit.dp(this, 4), HwKit.dp(this, 8), 0);
        new AlertDialog.Builder(this)
                .setTitle("Heat diagnosis")
                .setView(new ScrollView(this) {{ addView(tv); }})
                .setPositiveButton("OK", null)
                .show();
    }

    // ------------------------------------------------------------- report

    void shareReport() {
        try {
            StringBuilder sb = new StringBuilder();
            sb.append("MSK HARDWARE CHECK REPORT\n")
              .append("generated ").append(HwKit.now()).append(" \u00b7 app v").append(ver()).append(" \u00b7 all measurements local\n")
              .append("device: ").append(android.os.Build.MANUFACTURER).append(" ").append(android.os.Build.MODEL)
              .append(" \u00b7 Android ").append(android.os.Build.VERSION.RELEASE).append(" (API ")
              .append(android.os.Build.VERSION.SDK_INT).append(")\n\n");
            sb.append("== LIVE SNAPSHOT ==\n").append(dashboard()).append("\n\n");
            sb.append("== PLAIN-ENGLISH SUMMARY (FOR ANYONE) ==\n")
              .append(PlainVerdict.build(this).plainText()).append("\n\n");

            String[][] keys = {
                    {HwStore.THROTTLE, "CPU THROTTLE TEST"},
                    {HwStore.IDLE, "IDLE DRAIN TEST"},
                    {HwStore.CHARGING, "CHARGING TEST"},
                    {HwStore.SCREEN, "SCREEN + TOUCH TEST"},
                    {HwStore.VIBRATE, "VIBRATION"},
                    {HwStore.TORCH, "TORCH / LED"},
                    {HwStore.TONE, "SPEAKER"},
                    {HwStore.SENSORS, "SENSORS"},
                    {HwStore.NFC, "NFC"},
            };
            for (String[] k : keys) {
                String v = HwStore.get(this, k[0]);
                if (v != null) sb.append("== ").append(k[1]).append(" (").append(HwStore.age(this, k[0])).append(") ==\n")
                        .append(v).append("\n\n");
            }
            sb.append(verdictText()).append("\n\n");
            sb.append("--\nMSK Hardware Check is part of MSK Device Audit (by Mohammed Shehzad). Stress tests "
                    + "auto-stop at thermal SEVERE, 45").append(HwKit.DEG).append(" battery or 15 min. "
                    + "Thresholds are field heuristics, not lab measurements.\n");

            File dir = HwKit.hwDir(this);
            File f = new File(dir, "msk_hw_report_" + HwKit.stamp() + ".txt");
            FileOutputStream fo = new FileOutputStream(f);
            fo.write(sb.toString().getBytes("UTF-8"));
            fo.close();

            Intent i = new Intent(Intent.ACTION_SEND);
            i.setType("text/plain");
            i.putExtra(Intent.EXTRA_SUBJECT, "MSK Hardware Check report");
            i.putExtra(Intent.EXTRA_STREAM, HwKit.hwUri(f.getName()));
            i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            Intent chooser = Intent.createChooser(i, "Share hardware report via");
            chooser.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            startActivity(chooser);
            saveToDownloads(f);
            Toast.makeText(this, "Report: " + f.getName(), Toast.LENGTH_LONG).show();
        } catch (Throwable t) {
            Toast.makeText(this, "Report failed: " + t, Toast.LENGTH_LONG).show();
        }
    }

    private void saveToDownloads(File f) {
        if (android.os.Build.VERSION.SDK_INT < 29) return;
        try {
            android.content.ContentValues cv = new android.content.ContentValues();
            cv.put("_display_name", f.getName());
            cv.put("mime_type", "text/plain");
            android.net.Uri uri = getContentResolver().insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, cv);
            if (uri == null) return;
            OutputStream os = getContentResolver().openOutputStream(uri);
            java.io.FileInputStream fi = new java.io.FileInputStream(f);
            byte[] buf = new byte[65536];
            int n;
            while ((n = fi.read(buf)) > 0) os.write(buf, 0, n);
            fi.close();
            os.close();
        } catch (Throwable ignored) { }
    }
}
