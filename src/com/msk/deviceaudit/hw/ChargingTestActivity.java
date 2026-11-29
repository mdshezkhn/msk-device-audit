package com.msk.deviceaudit.hw;

import android.app.Activity;
import android.content.Intent;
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
import java.util.List;
import java.util.Locale;

/**
 * Charging test (heat diagnosis step 4): monitor current, voltage and battery
 * temperature while plugged in. Detects weak charger/cable (< 500 mA),
 * discharging-while-plugged, and thermal rise while charging (>= 8 C).
 */
public class ChargingTestActivity extends Activity {

    private static final int SAMPLE_MS = 5000;

    private Button btn3, btn5, btn10, startBtn;
    private TextView live, note;
    private int durMin = 5;
    private boolean running = false;
    private long t0;
    private int startLevel, endLevel;
    private float minTemp = Float.MAX_VALUE, maxTemp = Float.MIN_VALUE;
    private long nowSum; private int nowN;
    private int dischargingSamples = 0;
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
        HwKit.header(this, root, "Charging Test",
                "charger + cable + charging-circuit health");

        TextView warn = HwKit.tv(this, "Plug in the SAME charger + cable you normally use, then START. "
                + "Keep the phone idle (screen can stay on). <500 mA = weak charger/cable \u00b7 500-1500 normal \u00b7 "
                + ">1500 fast \u00b7 battery rising >8" + HwKit.DEG + " while charging is a red flag.", 12f, HwKit.APRICOT);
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

        startBtn = HwKit.btn(this, "START (PLUGGED IN)");
        startBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { startTest(); }
        });
        root.addView(startBtn, new LinearLayout.LayoutParams(-1, -2));

        live = HwKit.tv(this, "idle", 12f, 0xFFE8E8E8);
        live.setTypeface(android.graphics.Typeface.MONOSPACE);
        live.setBackgroundColor(0xFF14161C);
        live.setPadding(HwKit.dp(this, 8), HwKit.dp(this, 8), HwKit.dp(this, 8), HwKit.dp(this, 8));
        root.addView(live);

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

    private void startTest() {
        if (running) return;
        Intent batt = HwKit.batt(this);
        if (HwKit.plugged(batt) == 0) {
            Toast.makeText(this, "Plug the charger in first, then tap START.", Toast.LENGTH_LONG).show();
            return;
        }
        running = true;
        startBtn.setEnabled(false);
        lines.clear();
        nowSum = 0; nowN = 0; dischargingSamples = 0;
        minTemp = Float.MAX_VALUE; maxTemp = Float.MIN_VALUE;
        startLevel = HwKit.level(batt);
        endLevel = startLevel;
        t0 = System.currentTimeMillis();
        lines.add("start level " + startLevel + "% \u00b7 " + HwKit.statusName(HwKit.status(batt)));
        live.setText(joinLines());
        ui.removeCallbacks(tick);
        ui.postDelayed(tick, SAMPLE_MS);
    }

    private String joinLines() {
        StringBuilder sb = new StringBuilder();
        int from = Math.max(0, lines.size() - 14);
        for (int i = from; i < lines.size(); i++) sb.append(lines.get(i)).append('\n');
        return sb.toString();
    }

    private final Runnable tick = new Runnable() {
        @Override public void run() {
            if (!running) return;
            long elapsed = (System.currentTimeMillis() - t0) / 1000;
            Intent batt = HwKit.batt(ChargingTestActivity.this);
            int nowA = HwKit.prop(ChargingTestActivity.this, android.os.BatteryManager.BATTERY_PROPERTY_CURRENT_NOW);
            float temp = HwKit.battTemp(batt);
            float v = HwKit.volts(batt);
            int status = HwKit.status(batt);
            endLevel = HwKit.level(batt);
            nowSum += Math.abs(nowA); nowN++;
            if (temp < minTemp) minTemp = temp;
            if (temp > maxTemp) maxTemp = temp;
            if (status == android.os.BatteryManager.BATTERY_STATUS_DISCHARGING) dischargingSamples++;

            lines.add(String.format(Locale.US, "t=%s lvl %d%% \u00b7 %s \u00b7 %s \u00b7 %.3fV \u00b7 %.1f%s",
                    HwKit.mmss(elapsed), endLevel, HwKit.statusName(status), HwKit.fmtA(nowA), v, temp, HwKit.DEG));
            live.setText(String.format(Locale.US, "running %s / %d:00\n", HwKit.mmss(elapsed), durMin) + joinLines());

            if (elapsed >= durMin * 60L) { finishTest(); return; }
            if (HwKit.plugged(batt) == 0) { cancelTest(); return; }
            ui.postDelayed(this, SAMPLE_MS);
        }
    };

    private void cancelTest() {
        running = false;
        ui.removeCallbacks(tick);
        startBtn.setEnabled(true);
        live.setText("cancelled (unplugged or left the screen) - restart for a clean run");
    }

    private void finishTest() {
        running = false;
        ui.removeCallbacks(tick);
        startBtn.setEnabled(true);
        long elapsed = Math.max(1, (System.currentTimeMillis() - t0) / 1000);

        float avgMa = nowN > 0 ? (nowSum / nowN) / 1000f : -1;
        float trise = (minTemp < Float.MAX_VALUE && maxTemp > Float.MIN_VALUE) ? maxTemp - minTemp : -1;
        int lvlGain = endLevel - startLevel;

        StringBuilder sb = new StringBuilder();
        sb.append(String.format(Locale.US, "avg current %.0f mA over %s (level %d%% -> %d%%)", avgMa, HwKit.mmss(elapsed), startLevel, endLevel));
        if (avgMa > 0 && avgMa < 500) sb.append("\nWEAK: under 500 mA - try a different charger AND cable (cables fail far more often than bricks).");
        else if (avgMa >= 1500) sb.append("\nFast charging appears active.");
        else if (avgMa >= 500) sb.append("\nCharging current normal.");
        if (dischargingSamples > 2) sb.append("\nDISCHARGING while plugged in (").append(dischargingSamples)
                .append(" samples) - charger underpowered for the load, or bad cable/port.");
        if (trise >= 0) sb.append(String.format(Locale.US, "\nbattery temp %.1f -> %.1f%s (+%.1f%s)%s",
                minTemp, maxTemp, HwKit.DEG, trise, HwKit.DEG, trise >= 8 ? " - RED FLAG: battery/charging-circuit concern" : ""));
        if (lvlGain > 0) sb.append("\n").append(lvlGain).append("% gained in ").append(durMin).append(" min");
        sb.append("\nUse the same charger for repeat runs; wireless pads run ~5" + HwKit.DEG + " hotter by design.");

        HwStore.put(this, HwStore.CHARGING, sb.toString());
        HwStore.putNum(this, HwStore.N_CHG_MA, avgMa);
        HwStore.putNum(this, HwStore.N_CHG_TRISE, trise);
        note.setText(sb.toString());
    }
}
