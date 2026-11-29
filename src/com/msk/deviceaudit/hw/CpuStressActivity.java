package com.msk.deviceaudit.hw;

import android.app.Activity;
import android.graphics.Canvas;
import android.graphics.DashPathEffect;
import android.graphics.Paint;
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
import java.util.concurrent.atomic.AtomicLong;

/**
 * CPU throttling / cooling test (the "CPU Throttling Test" method):
 * N worker threads run a fixed serial integer workload; a sampler measures
 * aggregate throughput every 5 s and plots the performance-over-time curve.
 * Drop from peak = how badly the cooling can't sustain the load.
 *
 * SAFETY: refuses to start while charging; auto-stops at thermal SEVERE,
 * battery 45 C, 15-minute cap, or battery level <= 10%.
 */
public class CpuStressActivity extends Activity {

    private static final long CAP_MS = 15 * 60 * 1000;
    private static final int SAMPLE_MS = 5000;

    private volatile boolean running = false;
    private volatile int sink = 0; // volatile write of derived work defeats dead-code elimination
    private Thread[] workers;
    private AtomicLong[] counts;
    private long t0, lastUnits, lastTickAt;
    private int threads;
    private float peak = 0f, maxBattTemp = 0f;
    private int maxThermal = -1;
    private final List<float[]> samples = new ArrayList<float[]>(); // {t_s, gops, battTemp}

    private TextView stats;
    private ThrottleGraphView graph;
    private Button startBtn, stopBtn;
    private TextView note;
    private Handler ui = new Handler(Looper.getMainLooper());
    private String stopReason = "";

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
        HwKit.header(this, root, "CPU Throttle Test",
                "measures cooling: sustained performance over time (15 min max)");

        TextView warn = HwKit.tv(this,
                "The phone WILL get warm - that is the point. Runs " + Math.min(Runtime.getRuntime().availableProcessors(), 8)
                + " worker threads on battery. Auto-stops at thermal SEVERE, battery 45" + HwKit.DEG
                + ", 15 min, or battery < 10%. Do not put the phone in direct sunlight.", 12f, HwKit.APRICOT);
        warn.setPadding(0, 0, 0, HwKit.dp(this, 8));
        root.addView(warn);

        stats = HwKit.tv(this, "idle - not running", 12f, 0xFFE8E8E8);
        stats.setTypeface(android.graphics.Typeface.MONOSPACE);
        stats.setBackgroundColor(0xFF14161C);
        stats.setPadding(HwKit.dp(this, 8), HwKit.dp(this, 8), HwKit.dp(this, 8), HwKit.dp(this, 8));
        root.addView(stats);

        graph = new ThrottleGraphView(this);
        graph.setBackgroundColor(0xFF14161C);
        root.addView(graph, new LinearLayout.LayoutParams(-1, HwKit.dp(this, 200)));

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        startBtn = HwKit.btn(this, "START (ON BATTERY)");
        startBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { startTest(); }
        });
        stopBtn = HwKit.btn(this, "STOP");
        stopBtn.setEnabled(false);
        stopBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { stop("stopped manually"); }
        });
        row.addView(startBtn); row.addView(stopBtn);
        root.addView(row);

        note = HwKit.tv(this, "Verdict guide: <15% drop = healthy cooling \u00b7 15-30% = moderate (normal on thin phones after ~10 min) \u00b7 "
                + ">30% = cooling degraded - check case thickness, dust, blocked vents. Sawtooth curve = aggressive thermal governor cycling.", 12f, HwKit.GRAY);
        note.setPadding(0, HwKit.dp(this, 8), 0, 0);
        root.addView(note);

        sv.addView(root);
        setContentView(sv);
    }

    @Override
    protected void onPause() {
        super.onPause();
        if (running) stop("left the screen");
    }

    // ------------------------------------------------------------------ engine

    private void startTest() {
        if (running) return;
        android.content.Intent batt = HwKit.batt(this);
        if (batt != null && HwKit.plugged(batt) != 0) {
            Toast.makeText(this, "Unplug the charger first - the throttle test must run on battery.", Toast.LENGTH_LONG).show();
            return;
        }
        int lvl = HwKit.level(batt);
        if (lvl >= 0 && lvl < 15) {
            Toast.makeText(this, "Battery too low (" + lvl + "%) - charge above 15% first.", Toast.LENGTH_LONG).show();
            return;
        }
        samples.clear();
        peak = 0f; maxBattTemp = 0f; maxThermal = -1; stopReason = "";
        threads = Math.min(Runtime.getRuntime().availableProcessors(), 8);
        counts = new AtomicLong[threads];
        workers = new Thread[threads];
        for (int i = 0; i < threads; i++) {
            final AtomicLong cnt = new AtomicLong(0);
            counts[i] = cnt;
            final int seed = (int) (0x9E3779B9L ^ (i * 2654435761L));
            final int idx = i;
            Thread t = new Thread(new Runnable() {
                @Override public void run() {
                    int h = seed;
                    long pub = 0;
                    while (running) {
                        for (int k = 0; k < 64; k++) {
                            h ^= h << 13; h ^= h >>> 7; h ^= h << 17;
                        }
                        pub += 64;
                        if (pub >= 0x100000L) { // publish every ~1M units: no cross-thread contention
                            cnt.addAndGet(pub);
                            sink = h;
                            pub = 0;
                        }
                    }
                    cnt.addAndGet(pub);
                }
            }, "hw-burn-" + idx);
            t.setPriority(Thread.NORM_PRIORITY + 1);
            workers[i] = t;
        }
        running = true;
        t0 = System.currentTimeMillis();
        lastUnits = 0;
        lastTickAt = t0;
        for (Thread t : workers) t.start();
        startBtn.setEnabled(false);
        stopBtn.setEnabled(true);
        ui.removeCallbacks(tick);
        ui.postDelayed(tick, SAMPLE_MS);
        stats.setText("running... first sample in 5 s");
    }

    private final Runnable tick = new Runnable() {
        @Override public void run() {
            if (!running) return;
            long now = System.currentTimeMillis();
            long elapsed = (now - t0) / 1000;
            long dtMs = now - lastTickAt;
            lastTickAt = now;

            long total = 0;
            for (AtomicLong c : counts) total += c.get();
            long delta = total - lastUnits;
            lastUnits = total;
            float gops = dtMs > 0 ? (delta / (dtMs / 1000f)) / 1e9f : 0f;

            android.content.Intent batt = HwKit.batt(CpuStressActivity.this);
            float temp = HwKit.battTemp(batt);
            if (Float.isNaN(temp)) temp = 0;
            int therm = HwKit.thermalStatus(CpuStressActivity.this);
            if (therm > maxThermal) maxThermal = therm;
            if (temp > maxBattTemp) maxBattTemp = temp;
            samples.add(new float[]{elapsed, gops, temp});
            if (gops > peak) peak = gops;

            // ---- auto-stop safety gates
            if (HwKit.plugged(batt) != 0) { stop("charger was plugged in mid-test"); return; }
            if (therm >= android.os.PowerManager.THERMAL_STATUS_SEVERE) { stop("thermal status " + HwKit.thermalName(therm) + " reached"); return; }
            if (temp >= 45f) { stop(String.format(Locale.US, "battery hit %.1f%s", temp, HwKit.DEG)); return; }
            if (elapsed * 1000 >= CAP_MS) { stop("15-minute cap reached"); return; }
            int lvl = HwKit.level(batt);
            if (lvl >= 0 && lvl <= 10) { stop("battery low"); return; }

            stats.setText(statsLine(elapsed, gops, temp, therm));
            graph.postInvalidate();
            ui.postDelayed(this, SAMPLE_MS);
        }
    };

    private String statsLine(long elapsed, float gops, float temp, int therm) {
        float minLate = minSince(60);
        float pct = peak > 0 ? 100f * gops / peak : 0f;
        float minPct = peak > 0 && minLate > 0 ? 100f * minLate / peak : 100f;
        return String.format(Locale.US,
                "t %s / 15:00 \u00b7 %d threads\nthroughput %.2f GOPS (%.0f%% of peak)\nmin sustained %.0f%% \u00b7 battery %.1f%s \u00b7 thermal %s",
                HwKit.mmss(elapsed), threads, gops, pct, minPct, temp, HwKit.DEG, HwKit.thermalName(therm));
    }

    private float minSince(int sinceSec) {
        float m = Float.MAX_VALUE;
        for (float[] s : samples) if (s[0] >= sinceSec && s[1] > 0 && s[1] < m) m = s[1];
        return m == Float.MAX_VALUE ? 0 : m;
    }

    private void stop(String reason) {
        if (!running) return;
        running = false;
        stopReason = reason;
        ui.removeCallbacks(tick);
        for (Thread t : workers) t.interrupt();
        ui.postDelayed(new Runnable() {
            @Override public void run() { finalizeResults(); }
        }, 600);
    }

    private void finalizeResults() {
        startBtn.setEnabled(true);
        stopBtn.setEnabled(false);
        long elapsed = (System.currentTimeMillis() - t0) / 1000;
        float minLate = minSince(60);
        float drop = (peak > 0 && minLate > 0) ? (1f - minLate / peak) * 100f : 0f;
        if (elapsed < 120 || samples.size() < 6) {
            stats.setText("run too short (" + HwKit.mmss(elapsed) + ") - no verdict; run at least 2-3 min");
            return;
        }
        stats.setText(statsLine(elapsed, minLate, maxBattTemp, maxThermal)
                + "\nstopped: " + stopReason);

        String verdict = drop < 15 ? "healthy cooling" : drop < 30 ? "moderate throttling (typical thin phone)" : "cooling degraded - check case/dust/vents";
        String txt = String.format(Locale.US, "drop %.0f%% in %.0f min (%d threads) - %s", drop, elapsed / 60f, threads, verdict)
                + "\npeak throughput: " + String.format(Locale.US, "%.2f GOPS", peak)
                + "\nmin sustained (after 60 s): " + String.format(Locale.US, "%.2f GOPS (%.0f%% of peak)", minLate, 100f * minLate / peak)
                + "\nbattery temp: " + String.format(Locale.US, "%.1f%s", HwKit.battTemp(HwKit.batt(this)), HwKit.DEG)
                + " \u00b7 max " + String.format(Locale.US, "%.1f%s", maxBattTemp, HwKit.DEG)
                + "\nthermal governor max: " + HwKit.thermalName(maxThermal)
                + "\nstopped: " + stopReason
                + "\nsamples: " + samples.size() + " (one per " + (SAMPLE_MS / 1000) + " s)";
        HwStore.put(this, HwStore.THROTTLE, txt);
        HwStore.putNum(this, HwStore.N_THR_DROP, drop);
        HwStore.putNum(this, HwStore.N_THR_MINPCT, peak > 0 ? 100f * minLate / peak : 100f);
        HwStore.putNum(this, HwStore.N_THR_BTEMP, maxBattTemp);
        note.setText(txt);
    }

    // ------------------------------------------------------------------ graph

    /** Performance-over-time + battery-temp curve. Green >= 85% of peak, amber >= 70%, red below. */
    private class ThrottleGraphView extends View {
        private final Paint grid = new Paint(1);
        private final Paint axis = new Paint(1);
        private final Paint tempP = new Paint(1);
        private final Paint base = new Paint(1);
        private final Paint label = new Paint(1);

        ThrottleGraphView(android.content.Context c) {
            super(c);
            grid.setColor(0xFF2A2E38);
            grid.setStrokeWidth(1f);
            axis.setColor(0xFF5A6070);
            axis.setTextSize(HwKit.dp(c, 9));
            tempP.setColor(0xFF4DD0E1);
            tempP.setStrokeWidth(1.5f);
            tempP.setPathEffect(new DashPathEffect(new float[]{6, 5}, 0));
            base.setColor(0xFF9C86CE);
            base.setStrokeWidth(1f);
            base.setPathEffect(new DashPathEffect(new float[]{8, 6}, 0));
            label.setColor(0xFF8A90A0);
            label.setTextSize(HwKit.dp(c, 10));
        }

        @Override protected void onDraw(Canvas cv) {
            int w = getWidth(), h = getHeight();
            cv.drawColor(0xFF14161C);
            int pl = HwKit.dp(getContext(), 34), pb = HwKit.dp(getContext(), 16), pt = HwKit.dp(getContext(), 6);
            float gw = w - pl - 4, gh = h - pb - pt;

            for (int i = 0; i <= 4; i++) {
                float y = pt + gh * i / 4f;
                cv.drawLine(pl, y, w - 4, y, grid);
                cv.drawText(String.valueOf(100 - i * 25) + "%", 2, y + 4, axis);
            }
            if (samples.isEmpty()) {
                cv.drawText("no samples yet", pl + HwKit.dp(getContext(), 8), h / 2, label);
                return;
            }
            float dur = Math.max(60f, samples.get(samples.size() - 1)[0]);
            float localPeak = 0;
            for (float[] s : samples) if (s[1] > localPeak) localPeak = s[1];
            if (localPeak <= 0) return;
            float scale = localPeak * 1.1f;

            // baseline (peak) dashed line
            float yb = pt + gh - (localPeak / scale) * gh;
            cv.drawLine(pl, yb, w - 4, yb, base);

            // perf polyline, segment-wise color
            for (int i = 1; i < samples.size(); i++) {
                float[] a = samples.get(i - 1), b2 = samples.get(i);
                float x1 = pl + a[0] / dur * gw, y1 = pt + gh - (a[1] / scale) * gh;
                float x2 = pl + b2[0] / dur * gw, y2 = pt + gh - (b2[1] / scale) * gh;
                float pct = b2[1] / localPeak;
                Paint p = new Paint(1);
                p.setColor(pct >= 0.85f ? 0xFF66BB6A : pct >= 0.70f ? 0xFFFFB74D : 0xFFEF5350);
                p.setStrokeWidth(HwKit.dp(getContext(), 2));
                cv.drawLine(x1, y1, x2, y2, p);
            }

            // battery temp (right scale 20..50 C) dashed cyan
            float prevX = -1, prevY = -1;
            for (float[] s : samples) {
                if (s[2] <= 0) continue;
                float x = pl + s[0] / dur * gw;
                float y = pt + gh - Math.max(0f, Math.min(1f, (s[2] - 20f) / 30f)) * gh;
                if (prevX >= 0) cv.drawLine(prevX, prevY, x, y, tempP);
                prevX = x; prevY = y;
            }

            cv.drawText("t=0", pl, h - 3, axis);
            String end = HwKit.mmss((long) dur);
            cv.drawText(end, w - 8 - label.measureText(end), h - 3, axis);
            String cyan = "temp 20-50" + HwKit.DEG;
            cv.drawText(cyan, w - 4 - label.measureText(cyan), pt + 10, tempP);
        }
    }
}
