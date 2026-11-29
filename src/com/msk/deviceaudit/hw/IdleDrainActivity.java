package com.msk.deviceaudit.hw;

import android.app.Activity;
import android.app.AppOpsManager;
import android.app.usage.UsageEvents;
import android.app.usage.UsageStatsManager;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Idle drain baseline (heat diagnosis step 2): phone on battery, screen on, no interaction.
 * Measures average discharge current + charge-counter drain over 3/5/10 minutes,
 * plus which apps held the foreground (UsageStats, if granted).
 * > 500 mA average at idle = runaway app territory.
 */
public class IdleDrainActivity extends Activity {

    private static final int SAMPLE_MS = 5000;

    private Button btn3, btn5, btn10, startBtn;
    private TextView live, note;
    private int durMin = 5;
    private boolean running = false;
    private long t0, lastTickAt;
    private int startLevel, startCounter, endLevel, endCounter;
    private long nowSum; private int nowN;
    private final List<String> lines = new ArrayList<String>();
    private Handler ui = new Handler(Looper.getMainLooper());

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        setTheme(android.R.style.Theme_Material_NoActionBar);
        getWindow().addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);

        ScrollView sv = new ScrollView(this);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        int pd = HwKit.dp(this, 12);
        root.setPadding(pd, pd, pd, pd);
        HwKit.header(this, root, "Idle Drain Test",
                "screen-on idle discharge rate - finds runaway apps");

        TextView warn = HwKit.tv(this, "Leave the phone alone with this screen on, on battery. "
                + "Do not touch it until the test ends. <100 mA excellent \u00b7 <250 normal \u00b7 "
                + "250-500 elevated \u00b7 >500 runaway app territory.", 12f, HwKit.APRICOT);
        warn.setPadding(0, 0, 0, HwKit.dp(this, 8));
        root.addView(warn);

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        View.OnClickListener pickDur = new View.OnClickListener() {
            @Override public void onClick(View v) {
                btn3.setEnabled(true); btn5.setEnabled(true); btn10.setEnabled(true);
                v.setEnabled(false);
                durMin = Integer.parseInt(((Button) v).getText().toString().replace(" MIN", ""));
            }
        };
        btn3 = HwKit.btn(this, "3 MIN"); btn3.setOnClickListener(pickDur);
        btn5 = HwKit.btn(this, "5 MIN"); btn5.setOnClickListener(pickDur); btn5.setEnabled(false);
        btn10 = HwKit.btn(this, "10 MIN"); btn10.setOnClickListener(pickDur);
        row.addView(btn3); row.addView(btn5); row.addView(btn10);
        root.addView(row);

        startBtn = HwKit.btn(this, "START (ON BATTERY)");
        startBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { startTest(); }
        });
        root.addView(startBtn, new LinearLayout.LayoutParams(-1, -2));

        live = HwKit.tv(this, "idle", 12f, 0xFFE8E8E8);
        live.setTypeface(android.graphics.Typeface.MONOSPACE);
        live.setBackgroundColor(0xFF14161C);
        live.setPadding(HwKit.dp(this, 8), HwKit.dp(this, 8), HwKit.dp(this, 8), HwKit.dp(this, 8));
        root.addView(live);

        Button grant = HwKit.btn(this, "GRANT USAGE ACCESS (optional)");
        grant.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                try {
                    startActivity(new Intent("android.settings.USAGE_ACCESS_SETTINGS"));
                } catch (Throwable t) {
                    Toast.makeText(IdleDrainActivity.this, "No usage-access settings on this device", Toast.LENGTH_SHORT).show();
                }
            }
        });
        root.addView(grant, new LinearLayout.LayoutParams(-1, -2));
        TextView why = HwKit.tv(this, "Usage access lets the test name the apps that held the screen. "
                + "The app already asks for it for the security audit; it is a special Settings grant, not a popup permission.", 12f, HwKit.GRAY);
        why.setPadding(0, HwKit.dp(this, 4), 0, 0);
        root.addView(why);

        note = HwKit.tv(this, "", 12f, HwKit.GRAY);
        note.setPadding(0, HwKit.dp(this, 8), 0, 0);
        root.addView(note);

        sv.addView(root);
        setContentView(sv);
    }

    @Override
    protected void onPause() {
        super.onPause();
        if (running) cancelTest();
    }

    private boolean usageGranted() {
        try {
            AppOpsManager aom = (AppOpsManager) getSystemService(Context.APP_OPS_SERVICE);
            int mode = aom.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS,
                    android.os.Process.myUid(), getPackageName());
            return mode == AppOpsManager.MODE_ALLOWED;
        } catch (Throwable t) {
            return false;
        }
    }

    private void startTest() {
        if (running) return;
        Intent batt = HwKit.batt(this);
        if (HwKit.plugged(batt) != 0) {
            Toast.makeText(this, "Unplug first - this measures battery drain.", Toast.LENGTH_LONG).show();
            return;
        }
        int lvl = HwKit.level(batt);
        if (lvl >= 0 && lvl < 10) {
            Toast.makeText(this, "Battery too low for a drain test.", Toast.LENGTH_LONG).show();
            return;
        }
        running = true;
        startBtn.setEnabled(false);
        lines.clear();
        nowSum = 0; nowN = 0;
        startLevel = lvl;
        endLevel = lvl;
        startCounter = HwKit.prop(this, android.os.BatteryManager.BATTERY_PROPERTY_CHARGE_COUNTER);
        endCounter = startCounter;
        t0 = System.currentTimeMillis();
        lastTickAt = t0;
        lines.add("start level " + lvl + "% \u00b7 counter " + (startCounter > Integer.MIN_VALUE ? startCounter + " uAh" : "n/a"));
        live.setText(joinLines());
        ui.removeCallbacks(tick);
        ui.postDelayed(tick, SAMPLE_MS);
    }

    private String joinLines() {
        StringBuilder sb = new StringBuilder();
        int from = Math.max(0, lines.size() - 14); // keep view bounded
        for (int i = from; i < lines.size(); i++) sb.append(lines.get(i)).append('\n');
        return sb.toString();
    }

    private final Runnable tick = new Runnable() {
        @Override public void run() {
            if (!running) return;
            long now = System.currentTimeMillis();
            long elapsed = (now - t0) / 1000;
            Intent batt = HwKit.batt(IdleDrainActivity.this);
            endLevel = HwKit.level(batt);
            endCounter = HwKit.prop(IdleDrainActivity.this, android.os.BatteryManager.BATTERY_PROPERTY_CHARGE_COUNTER);
            int nowA = HwKit.prop(IdleDrainActivity.this, android.os.BatteryManager.BATTERY_PROPERTY_CURRENT_NOW);
            float temp = HwKit.battTemp(batt);
            nowSum += Math.abs(nowA); nowN++;
            lines.add(String.format(Locale.US, "t=%s lvl %d%% \u00b7 now %s \u00b7 %.1f%s",
                    HwKit.mmss(elapsed), endLevel, HwKit.fmtA(nowA), temp, HwKit.DEG));
            live.setText(String.format(Locale.US, "running %s / %d:00\n", HwKit.mmss(elapsed), durMin) + joinLines());

            if (elapsed >= durMin * 60L) { finishTest(); return; }
            if (HwKit.plugged(batt) != 0) { cancelTest(); return; }
            ui.postDelayed(this, SAMPLE_MS);
        }
    };

    private void cancelTest() {
        running = false;
        ui.removeCallbacks(tick);
        startBtn.setEnabled(true);
        live.setText("cancelled (left screen or plugged in) - restart to get a clean baseline");
    }

    private void finishTest() {
        running = false;
        ui.removeCallbacks(tick);
        startBtn.setEnabled(true);
        long elapsed = Math.max(1, (System.currentTimeMillis() - t0) / 1000);
        float hours = elapsed / 3600f;

        float counterMa = -1;
        if (startCounter > Integer.MIN_VALUE && endCounter > Integer.MIN_VALUE && startCounter > endCounter && startCounter - endCounter > 500) {
            counterMa = (startCounter - endCounter) / 1000f / hours; // uAh/h = mA
        }
        float avgNowMa = nowN > 0 ? (nowSum / nowN) / 1000f : -1;
        float chosen = counterMa > 0 ? counterMa : avgNowMa;
        int lvlDrop = startLevel - endLevel;

        String top = usageGranted() ? topApps(t0 - 1000, System.currentTimeMillis() + 1000) : null;

        String rate;
        if (chosen < 0) rate = "unknown (device reports no current)";
        else if (chosen < 100) rate = "excellent";
        else if (chosen < 250) rate = "normal";
        else if (chosen < 500) rate = "elevated - check background sync";
        else rate = "HIGH - runaway app territory";

        StringBuilder sb = new StringBuilder();
        sb.append(String.format(Locale.US, "avg drain %s (%s) over %s", chosen < 0 ? "?" : String.format(Locale.US, "%.0f mA", chosen), rate, HwKit.mmss(elapsed)))
          .append("\ncharge-counter: ").append(startCounter > Integer.MIN_VALUE && endCounter > Integer.MIN_VALUE
                ? String.format(Locale.US, "%d -> %d uAh (%.0f mA avg)", startCounter, endCounter, counterMa)
                : "not reported")
          .append("\nCURRENT_NOW avg: ").append(String.format(Locale.US, "%.0f mA", avgNowMa))
          .append(" (vendor sign varies; magnitude shown)")
          .append("\nlevel: ").append(startLevel).append("% -> ").append(endLevel).append("% (").append(lvlDrop)
          .append("% dropped in ").append(durMin).append(" min)");
        if (top != null && top.length() > 0) sb.append("\ntop screen-time apps: ").append(top);
        if (!usageGranted()) sb.append("\n(usage access not granted - app attribution skipped; grant it and re-run to see suspects)");
        sb.append("\nrepeat after force-stopping a suspect to confirm it was the drain source.");

        HwStore.put(this, HwStore.IDLE, sb.toString());
        HwStore.putNum(this, HwStore.N_IDLE_MA, chosen < 0 ? -1 : chosen);
        if (top != null) HwStore.putNumStr(this, HwStore.N_IDLE_TOP, top);
        note.setText(sb.toString());
    }

    /** Foreground seconds per package during the window (UsageEvents MOVE_TO_* transitions). */
    private String topApps(long from, long to) {
        try {
            UsageStatsManager usm = (UsageStatsManager) getSystemService(Context.USAGE_STATS_SERVICE);
            UsageEvents events = usm.queryEvents(from, to);
            UsageEvents.Event e = new UsageEvents.Event();
            Map<String, Long> fg = new HashMap<String, Long>();
            String cur = null;
            long opened = 0;
            while (events.hasNextEvent()) {
                events.getNextEvent(e);
                int type = e.getEventType();
                if (type == UsageEvents.Event.MOVE_TO_FOREGROUND) {
                    cur = e.getPackageName();
                    opened = e.getTimeStamp();
                } else if (cur != null && (type == UsageEvents.Event.MOVE_TO_BACKGROUND
                        || type == UsageEvents.Event.ACTIVITY_STOPPED)) {
                    long d = e.getTimeStamp() - opened;
                    if (d > 0) fg.put(cur, (fg.containsKey(cur) ? fg.get(cur) : 0L) + d);
                    cur = null;
                }
            }
            if (fg.isEmpty()) return "";
            List<Map.Entry<String, Long>> list = new ArrayList<Map.Entry<String, Long>>(fg.entrySet());
            Collections.sort(list, new Comparator<Map.Entry<String, Long>>() {
                @Override public int compare(Map.Entry<String, Long> a, Map.Entry<String, Long> b) {
                    return b.getValue().compareTo(a.getValue());
                }
            });
            long total = 0;
            for (Map.Entry<String, Long> en : list) total += en.getValue();
            StringBuilder sb = new StringBuilder();
            PackageManager pm = getPackageManager();
            int shown = 0;
            for (Map.Entry<String, Long> en : list) {
                if (shown >= 5 || en.getValue() < 2000) break;
                String label = en.getKey();
                try {
                    ApplicationInfo ai = pm.getApplicationInfo(en.getKey(), 0);
                    label = String.valueOf(pm.getApplicationLabel(ai));
                } catch (Throwable ignored) { }
                if (sb.length() > 0) sb.append(" \u00b7 ");
                sb.append(label).append(" ").append(HwKit.mmss(en.getValue() / 1000));
                if (total > 0) sb.append(" (").append((int) (en.getValue() * 100 / total)).append("%)");
                shown++;
            }
            return sb.toString();
        } catch (Throwable t) {
            return "";
        }
    }
}
