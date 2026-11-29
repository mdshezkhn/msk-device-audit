package com.msk.deviceaudit.hw;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.hardware.camera2.CameraCharacteristics;
import android.hardware.camera2.CameraManager;
import android.media.AudioFormat;
import android.media.AudioManager;
import android.media.AudioTrack;
import android.nfc.NfcAdapter;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import java.io.File;
import java.io.FileOutputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Full Diagnostic — one-click guided sequence through EVERY hardware part,
 * Dell SupportAssist style. User picks QUICK TEST (~4 min) or DEEP ANALYSIS
 * (~15 min). The runner walks the parts in order; interactive parts show a
 * PASS / FAIL / SKIP prompt (your judgment: did it buzz / light up / sound),
 * measured parts run automatically with the same safety gates as standalone.
 * Results are stored with the same HwStore keys as the individual tests, so
 * the hub summary, heat verdict and TXT report all include them.
 */
public class FullDiagnosticsActivity extends Activity {

    private static final long THROTTLE_MS_QUICK = 120_000L;
    private static final long THROTTLE_MS_DEEP = 480_000L;
    private static final long IDLE_MS_DEEP = 180_000L;
    private static final long CHARGE_MS_DEEP = 60_000L;

    private static final int P_PASS = 0, P_FAIL = 1, P_SKIP = 2, P_WARN = 3;

    // run configuration
    private boolean deep = false;
    private boolean started = false;
    private int stepIndex = -1;
    private final List<Object[]> steps = new ArrayList<Object[]>(); // {title(String), instruction(String), mode(Integer)}

    // run results: part -> {verdict, summary}
    private final Map<String, String[]> results = new LinkedHashMap<String, String[]>();

    private LinearLayout root, body, nav;
    private TextView progressTv, stepTitle, log;
    private final Handler ui = new Handler(Looper.getMainLooper());

    // throttle engine
    private volatile boolean thrRunning = false;
    private volatile int sink = 0;
    private Thread[] workers;
    private AtomicLong[] counts;
    private long thrT0, thrLastUnits, thrLastTickAt, thrCapMs;
    private float thrPeak, thrMaxTemp;
    private int thrMaxThermal;
    private TextView thrLive;
    private String thrResult;

    // idle engine
    private volatile boolean idleRunning = false;
    private long idleT0, idleLastTick, idleStartCounter, idleEndCounter;
    private int idleStartLevel, idleEndLevel, idleNowSum, idleNowN, idleMinNow, idleMaxNow;
    private TextView idleLive;
    private String idleResult;

    // charging engine
    private volatile boolean chgRunning = false;
    private long chgT0;
    private float chgTemp0;
    private long chgNowSum, chgNowN;
    private TextView chgLive;
    private String chgResult;

    // tone
    private AudioTrack track;

    // torch
    private String torchId;
    private boolean torchOn = false;

    // color cycle
    private volatile boolean colorsRunning = false;
    private TextView colorLabel;

    // touch grid
    private boolean[][] grid;
    private Button gridPassBtn;
    private TextView gridTv;
    private final int GRID_R = 6, GRID_C = 8;

    private SensorManager sm;
    private SensorEventListener seL;
    private TextView sensLive;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        setTheme(android.R.style.Theme_Material_NoActionBar);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        sm = (SensorManager) getSystemService(Context.SENSOR_SERVICE);

        ScrollView sv = new ScrollView(this);
        root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        int pd = HwKit.dp(this, 12);
        root.setPadding(pd, pd, pd, HwKit.dp(this, 24));
        HwKit.header(this, root, "FULL DIAGNOSTIC",
                "one-click test of every part \u00b7 Dell-style guided run");

        progressTv = HwKit.tv(this, "", 12f, HwKit.APRICOT);
        progressTv.setPadding(0, HwKit.dp(this, 4), 0, 0);
        root.addView(progressTv);

        stepTitle = HwKit.tv(this, "", 15f, 0xFFEDEDED);
        stepTitle.setPadding(0, HwKit.dp(this, 8), 0, HwKit.dp(this, 4));
        root.addView(stepTitle);

        body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(HwKit.dp(this, 4), HwKit.dp(this, 4), HwKit.dp(this, 4), HwKit.dp(this, 4));
        root.addView(body);

        nav = new LinearLayout(this);
        nav.setOrientation(LinearLayout.HORIZONTAL);
        root.addView(nav);

        log = HwKit.tv(this, "", 12f, HwKit.GRAY);
        log.setTypeface(android.graphics.Typeface.MONOSPACE);
        log.setPadding(0, HwKit.dp(this, 10), 0, 0);
        root.addView(log);

        sv.addView(root);
        setContentView(sv);
        buildIntro();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        stopRunners();
    }

    private void stopRunners() {
        thrRunning = false;
        idleRunning = false;
        chgRunning = false;
        colorsRunning = false;
        torchOff();
        stopTone();
        if (workers != null) for (Thread t : workers) if (t != null) t.interrupt();
    }

    // =============================================================== INTRO

    private void buildIntro() {
        progressTv.setText("Choose a mode");
        stepTitle.setText("Test everything in one go");
        body.removeAllViews();
        nav.removeAllViews();
        log.setText("Tip: interactive parts will ask you PASS / FAIL (did the phone buzz, light up, make sound?). "
                + "Measured parts run themselves. Keep the phone on a table, not in your pocket.\n");

        Button quick = HwKit.wideBtn(this, "\u25b6  QUICK TEST  (~4 min)");
        quick.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { startRun(false); }
        });
        body.addView(quick);

        Button dp = HwKit.wideBtn(this, "\u25b6  DEEP ANALYSIS  (~15 min, on battery)");
        dp.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { startRun(true); }
        });
        body.addView(dp);

        body.addView(HwKit.tv(this,
                "QUICK = every part with a short 2-min performance check.\n"
                + "DEEP = everything + 8-min cooling check + 3-min idle-drain + charger check. "
                + "DEEP must run on battery (it refuses while charging).\n\n"
                + "Prefer testing just one part? Close this screen and use the buttons on the hub.", 12f, HwKit.GRAY));
    }

    private void startRun(boolean isDeep) {
        deep = isDeep;
        started = true;
        steps.clear();
        results.clear();
        log.setText("");
        addStep("Battery & device snapshot", "Reading battery health, temperatures, RAM, storage, SoC.", 0);
        addStep("Vibration motor", "The phone will buzz twice.", 1);
        addStep("LED torch", "The rear light will turn on.", 1);
        addStep("Speaker", "A rising tone will play for 4 seconds.", 1);
        addStep("Sensors", "Auto-check of accelerometer, gyro, proximity, light.", 0);
        addStep("NFC", "Auto-check of the NFC reader.", 0);
        addStep("Screen pixels", "Full-colour flash - look for dead pixels or bright spots.", 1);
        addStep("Touch grid", "Drag your finger across every square.", 1);
        addStep("CPU cooling check", deep ? "8-minute sustained load (this warms the phone)." : "2-minute sustained load (this warms the phone).", 0);
        if (deep) {
            addStep("Idle drain", "3-minute hands-off drain measurement.", 0);
            addStep("Charger check", "Charging current + temperature rise (if plugged in).", 0);
        }
        stepIndex = -1;
        nextStep();
    }

    private void addStep(String title, String how, int mode) {
        steps.add(new Object[]{title, how, Integer.valueOf(mode)});
    }

    // ============================================================ SEQUENCER

    private void nextStep() {
        torchOff();
        stopTone();
        nav.removeAllViews();
        body.removeAllViews();
        body.setBackgroundColor(0x00000000);
        stepIndex++;
        if (stepIndex >= steps.size()) { showSummary(); return; }
        String title = (String) steps.get(stepIndex)[0];
        String how = (String) steps.get(stepIndex)[1];
        progressTv.setText("Step " + (stepIndex + 1) + " of " + steps.size() + " \u00b7 " + (deep ? "DEEP" : "QUICK"));
        stepTitle.setText(L.t(this, title));
        if (title.startsWith("Battery")) buildSnapshot();
        else if (title.startsWith("Vibration")) buildVib(how);
        else if (title.startsWith("LED torch")) buildTorch(how);
        else if (title.startsWith("Speaker")) buildTone(how);
        else if (title.startsWith("Sensors")) buildSensors(how);
        else if (title.startsWith("NFC")) buildNfc(how);
        else if (title.startsWith("Screen pixels")) buildColors(how);
        else if (title.startsWith("Touch grid")) buildGrid(how);
        else if (title.startsWith("CPU cooling")) buildThrottle(how);
        else if (title.startsWith("Idle drain")) buildIdle(how);
        else if (title.startsWith("Charger")) buildCharging(how);
        else showSummary();
    }

    private void record(String part, int verdict, String summary) {
        String v = verdict == P_PASS ? "PASS" : verdict == P_FAIL ? "FAIL" : verdict == P_WARN ? "WARN" : "SKIP";
        results.put(part, new String[]{v, summary});
        String line = "[" + v + "] " + part + (summary == null || summary.length() == 0 ? "" : " \u2014 " + summary);
        log.append(line + "\n");
        // persist under the SAME keys the standalone tests use, so hub/report/verdict see them
        String key = storeKey(part);
        if (key != null) {
            String prev = HwStore.get(this, key);
            String detail = prev != null ? summary + "\n" + prev : summary;
            HwStore.put(this, key, v + " (full diagnostic " + HwKit.now() + ")\n" + detail);
        }
    }

    private String storeKey(String part) {
        if (part.startsWith("Battery")) return HwStore.SNAPSHOT;
        if (part.startsWith("Vibration")) return HwStore.VIBRATE;
        if (part.startsWith("LED")) return HwStore.TORCH;
        if (part.startsWith("Speaker")) return HwStore.TONE;
        if (part.startsWith("Sensors")) return HwStore.SENSORS;
        if (part.startsWith("NFC")) return HwStore.NFC;
        if (part.startsWith("Screen") || part.startsWith("Touch")) return HwStore.SCREEN;
        if (part.startsWith("CPU")) return HwStore.THROTTLE;
        if (part.startsWith("Idle")) return HwStore.IDLE;
        if (part.startsWith("Charger")) return HwStore.CHARGING;
        return null;
    }

    private Button navBtn(String label, final int verdict) {
        Button b = HwKit.btn(this, label);
        b.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                String part = (String) steps.get(stepIndex)[0];
                record(part, verdict, pendingSummary());
                nextStep();
            }
        });
        return b;
    }

    private String pendingSummary() { return pending; }
    private String pending = "";

    private Button skipBtn() { return navBtn("SKIP", P_SKIP); }

    // ================================================== 1 · SNAPSHOT (auto)

    private void buildSnapshot() {
        pending = "";
        TextView tv = HwKit.tv(this, "reading...", 12f, 0xFFE8E8E8);
        tv.setTypeface(android.graphics.Typeface.MONOSPACE);
        tv.setBackgroundColor(0xFF14161C);
        tv.setPadding(HwKit.dp(this, 8), HwKit.dp(this, 8), HwKit.dp(this, 8), HwKit.dp(this, 8));
        body.addView(tv);
        ui.postDelayed(new Runnable() { @Override public void run() {
            // let the first frame paint, then fill
        }}, 1);
        // real work (fast, main thread is fine for the reads used here)
        android.content.Intent bi = HwKit.batt(this);
        float temp = HwKit.battTemp(bi);
        int lvl = HwKit.level(bi);
        int h = HwKit.health(bi);
        int cyc = HwKit.cycles(bi);
        String mfg = HwKit.mfgDate(bi);
        int now = HwKit.prop(this, android.os.BatteryManager.BATTERY_PROPERTY_CURRENT_NOW);
        int therm = HwKit.thermalStatus(this);
        StringBuilder sb = new StringBuilder();
        sb.append("BATTERY  ").append(lvl).append("% \u00b7 ")
          .append(String.format(Locale.US, "%.1f%s", temp, HwKit.DEG)).append(" \u00b7 ")
          .append(HwKit.healthName(h)).append(" \u00b7 ").append(String.format(Locale.US, "%.3f V", HwKit.volts(bi)))
          .append(" \u00b7 ").append(HwKit.fmtA(now)).append("\n");
        if (cyc >= 0) sb.append("CYCLES   ").append(cyc);
        if (mfg != null) sb.append(" \u00b7 mfg ").append(mfg);
        sb.append("\nTHERMAL  ").append(HwKit.thermalName(therm)).append("\n");
        String z = HwKit.zones(this);
        sb.append("ZONES    ").append(z != null ? z : "kernel zones not readable (normal)").append("\n");
        sb.append("RAM      ").append(HwKit.ramLine(this)).append("\n");
        sb.append("STORAGE  ").append(HwKit.storageLine()).append("\n");
        sb.append("SOC      ").append(HwKit.socLine()).append("\n");
        sb.append("SCREEN   ").append(HwKit.screenLine(this)).append("\n");
        sb.append("DEVICE   ").append(android.os.Build.MANUFACTURER).append(" ").append(android.os.Build.MODEL)
          .append(" \u00b7 Android ").append(android.os.Build.VERSION.RELEASE);
        tv.setText(sb.toString());
        HwStore.put(this, HwStore.SNAPSHOT, "snapshot (full diagnostic " + HwKit.now() + ")\n" + sb);
        if (!Float.isNaN(temp)) HwStore.putNum(this, HwStore.N_BATT_TEMP, temp);
        if (h != -1) HwStore.putNum(this, HwStore.N_BATT_HEALTH, h);
        if (cyc >= 0) HwStore.putNum(this, HwStore.N_CYCLES, cyc);
        String summ = lvl + "% \u00b7 " + String.format(Locale.US, "%.1f%s", temp, HwKit.DEG) + " \u00b7 " + HwKit.healthName(h);
        record("Battery & device snapshot", P_PASS, summ);
        ui.postDelayed(new Runnable() { @Override public void run() { nextStep(); } }, 1400);
    }

    // =================================================== 2 · VIBRATION

    private void buildVib(String how) {
        instruction(how);
        final TextView tv = HwKit.tv(this, "press the button, then answer below", 12f, HwKit.GRAY);
        Button go = HwKit.wideBtn(this, "VIBRATE NOW");
        go.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                try {
                    Vibrator vib = (Vibrator) getSystemService(Context.VIBRATOR_SERVICE);
                    if (vib == null || !vib.hasVibrator()) { tv.setText("no vibrator hardware reported"); return; }
                    vib.vibrate(VibrationEffect.createWaveform(new long[]{0, 600, 250, 600}, -1));
                    tv.setText("pattern sent \u2014 did you feel it?");
                } catch (Throwable t) { tv.setText("vibrator error: " + t); }
            }
        });
        body.addView(go);
        body.addView(tv);
        pending = "";
        nav.addView(navBtn("PASS \u2014 it buzzed", P_PASS));
        nav.addView(navBtn("FAIL \u2014 nothing", P_FAIL));
        nav.addView(skipBtn());
    }

    // =================================================== 3 · TORCH

    private void buildTorch(String how) {
        instruction(how);
        final TextView tv = HwKit.tv(this, "", 12f, HwKit.GRAY);
        torchId = findFlash();
        if (torchId == null) {
            tv.setText("no flash unit on this device \u2014 marked N/A");
            nav.addView(skipBtn());
            ui.postDelayed(new Runnable() { @Override public void run() {
                record("LED torch", P_SKIP, "no flash unit");
                nextStep();
            }}, 800);
            return;
        }
        Button on = HwKit.btn(this, "TORCH ON");
        on.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { torchOn(); }
        });
        Button off = HwKit.btn(this, "TORCH OFF");
        off.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { torchOff(); }
        });
        LinearLayout r = new LinearLayout(this);
        r.setOrientation(LinearLayout.HORIZONTAL);
        r.addView(on); r.addView(off);
        body.addView(r);
        body.addView(tv);
        pending = "";
        nav.addView(navBtn("PASS \u2014 it lit", P_PASS));
        nav.addView(navBtn("FAIL \u2014 dark", P_FAIL));
        nav.addView(skipBtn());
    }

    private String findFlash() {
        try {
            CameraManager cm = (CameraManager) getSystemService(Context.CAMERA_SERVICE);
            for (String id : cm.getCameraIdList()) {
                Boolean flash = cm.getCameraCharacteristics(id).get(CameraCharacteristics.FLASH_INFO_AVAILABLE);
                if (flash != null && flash) return id;
            }
        } catch (Throwable ignored) { }
        return null;
    }

    private void torchOn() {
        try {
            if (torchId == null) return;
            CameraManager cm = (CameraManager) getSystemService(Context.CAMERA_SERVICE);
            cm.setTorchMode(torchId, true);
            torchOn = true;
        } catch (Throwable t) { Toast.makeText(this, "torch: " + t, Toast.LENGTH_SHORT).show(); }
    }

    private void torchOff() {
        if (!torchOn || torchId == null) return;
        try {
            CameraManager cm = (CameraManager) getSystemService(Context.CAMERA_SERVICE);
            cm.setTorchMode(torchId, false);
        } catch (Throwable ignored) { }
        torchOn = false;
    }

    // =================================================== 4 · SPEAKER

    private void buildTone(String how) {
        instruction(how);
        final TextView tv = HwKit.tv(this, "volume up first!", 12f, HwKit.GRAY);
        Button go = HwKit.wideBtn(this, "PLAY 4s TONE (200 \u2192 8000 Hz)");
        go.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { playSweep(tv); }
        });
        body.addView(go);
        body.addView(tv);
        pending = "";
        nav.addView(navBtn("PASS \u2014 audible", P_PASS));
        nav.addView(navBtn("FAIL \u2014 silent/crackling", P_FAIL));
        nav.addView(skipBtn());
    }

    private void playSweep(final TextView tv) {
        stopTone();
        try {
            setVolumeControlStream(AudioManager.STREAM_MUSIC);
            final int rate = 44100, secs = 4;
            final int n = rate * secs;
            final short[] buf = new short[n];
            new Thread(new Runnable() { @Override public void run() {
                double phase = 0;
                for (int i = 0; i < n; i++) {
                    double f = 200 + (8000 - 200) * ((double) i / n);
                    phase += 2 * Math.PI * f / rate;
                    buf[i] = (short) (Math.sin(phase) * 12000);
                }
                try {
                    track = new AudioTrack(AudioManager.STREAM_MUSIC, rate, AudioFormat.CHANNEL_OUT_MONO,
                            AudioFormat.ENCODING_PCM_16BIT, n * 2, AudioTrack.MODE_STATIC);
                    track.write(buf, 0, n);
                    track.play();
                    ui.post(new Runnable() { @Override public void run() { if (tv != null) tv.setText("playing... listen"); } });
                    Thread.sleep(secs * 1000L);
                    stopTone();
                    ui.post(new Runnable() { @Override public void run() { if (tv != null) tv.setText("finished \u2014 did you hear it clearly?"); } });
                } catch (Throwable t) {
                    ui.post(new Runnable() { @Override public void run() { if (tv != null) tv.setText("audio error: " + t); } });
                }
            }}).start();
        } catch (Throwable t) { tv.setText("audio error: " + t); }
    }

    private void stopTone() {
        try { if (track != null) { track.stop(); track.release(); track = null; } } catch (Throwable ignored) { }
    }

    // =================================================== 5 · SENSORS (auto)

    private void buildSensors(String how) {
        instruction(how);
        sensLive = HwKit.tv(this, "sampling...", 12f, 0xFFE8E8E8);
        sensLive.setTypeface(android.graphics.Typeface.MONOSPACE);
        sensLive.setBackgroundColor(0xFF14161C);
        sensLive.setPadding(HwKit.dp(this, 8), HwKit.dp(this, 8), HwKit.dp(this, 8), HwKit.dp(this, 8));
        body.addView(sensLive);

        StringBuilder sb = new StringBuilder();
        int must = 0;
        String[][] want = {
                {Sensor.STRING_TYPE_ACCELEROMETER, "accelerometer"},
                {Sensor.STRING_TYPE_GYROSCOPE, "gyroscope"},
                {Sensor.STRING_TYPE_PROXIMITY, "proximity"},
                {Sensor.STRING_TYPE_LIGHT, "light"},
                {Sensor.STRING_TYPE_MAGNETIC_FIELD, "compass"},
                {Sensor.STRING_TYPE_STEP_COUNTER, "step counter"},
        };
        for (String[] w : want) {
            Sensor s = sm.getDefaultSensor(sensorType(w[0]));
            sb.append(String.format(Locale.US, "%-14s %s%n", w[1], s == null ? "MISSING" : s.getName() == null ? "ok" : s.getName().length() > 26 ? s.getName().substring(0, 26) : s.getName()));
            if (s != null && (w[1].equals("accelerometer") || w[1].equals("gyroscope"))) must++;
        }
        int total = sm.getSensorList(Sensor.TYPE_ALL).size();
        final String summ = total + " sensors \u00b7 accel+gyro " + (must == 2 ? "present" : "INCOMPLETE");
        sb.append("total reported: ").append(total);
        sensLive.setText(sb.toString());

        seL = new SensorEventListener() {
            @Override public void onSensorChanged(SensorEvent e) {
                if (sensLive == null) return;
                sensLive.append(String.format(Locale.US, "%nlive accel  x%.2f y%.2f z%.2f m/s\u00b2",
                        e.values[0], e.values[1], e.values[2]));
                sm.unregisterListener(seL);
                seL = null;
            }
            @Override public void onAccuracyChanged(Sensor s, int a) { }
        };
        Sensor acc = sm.getDefaultSensor(Sensor.TYPE_ACCELEROMETER);
        if (acc != null) sm.registerListener(seL, acc, SensorManager.SENSOR_DELAY_UI);

        HwStore.put(this, HwStore.SENSORS, "PASS? (full diagnostic " + HwKit.now() + ")\n" + sb);
        HwStore.putNum(this, HwStore.N_SENSORS, total);
        pending = summ;
        nav.addView(navBtn(must == 2 ? "CONTINUE" : "CONTINUE (missing motion sensors)", must == 2 ? P_PASS : P_WARN));
    }

    private int sensorType(String s) {
        if (Sensor.STRING_TYPE_ACCELEROMETER.equals(s)) return Sensor.TYPE_ACCELEROMETER;
        if (Sensor.STRING_TYPE_GYROSCOPE.equals(s)) return Sensor.TYPE_GYROSCOPE;
        if (Sensor.STRING_TYPE_PROXIMITY.equals(s)) return Sensor.TYPE_PROXIMITY;
        if (Sensor.STRING_TYPE_LIGHT.equals(s)) return Sensor.TYPE_LIGHT;
        if (Sensor.STRING_TYPE_MAGNETIC_FIELD.equals(s)) return Sensor.TYPE_MAGNETIC_FIELD;
        if (Sensor.STRING_TYPE_STEP_COUNTER.equals(s)) return Sensor.TYPE_STEP_COUNTER;
        return Sensor.TYPE_ALL;
    }

    // =================================================== 6 · NFC (auto)

    private void buildNfc(String how) {
        instruction(how);
        NfcAdapter nfc = null;
        try { nfc = NfcAdapter.getDefaultAdapter(this); } catch (Throwable ignored) { }
        if (nfc == null) {
            record("NFC", P_SKIP, "no NFC hardware");
            body.addView(HwKit.tv(this, "no NFC hardware on this device \u2014 continuing...", 12f, HwKit.GRAY));
            ui.postDelayed(new Runnable() { @Override public void run() { nextStep(); } }, 900);
        } else {
            record("NFC", nfc.isEnabled() ? P_PASS : P_WARN, nfc.isEnabled() ? "present + enabled" : "present but DISABLED (Settings > NFC)");
            body.addView(HwKit.tv(this, nfc.isEnabled() ? "NFC present + enabled \u2014 continuing..." : "NFC present but turned OFF \u2014 continuing...", 12f, HwKit.GRAY));
            ui.postDelayed(new Runnable() { @Override public void run() { nextStep(); } }, 900);
        }
    }

    // =================================================== 7 · SCREEN COLORS

    private void buildColors(String how) {
        instruction(how);
        body.setBackgroundColor(0xFF14161C);
        colorLabel = HwKit.tv(this, "watch the panel...", 12f, 0xFFFFFFFF);
        colorLabel.setGravity(Gravity.CENTER);
        body.addView(colorLabel, new LinearLayout.LayoutParams(-1, HwKit.dp(this, 220)));
        pending = "";
        final int[] cols = {0xFFFF0000, 0xFF00FF00, 0xFF0000FF, 0xFFFFFFFF, 0xFF000000};
        final String[] names = {"RED", "GREEN", "BLUE", "WHITE", "BLACK"};
        colorsRunning = true;
        final long[] idx = {0};
        Runnable cyc = new Runnable() { @Override public void run() {
            if (!colorsRunning) { body.setBackgroundColor(0x00000000); return; }
            int i = (int) (idx[0]++);
            if (i >= cols.length) { colorsRunning = false; body.setBackgroundColor(0xFF14161C); colorLabel.setText("done \u2014 any dead pixels or bright spots?"); return; }
            body.setBackgroundColor(cols[i]);
            colorLabel.setTextColor((cols[i] == 0xFFFFFFFF || cols[i] == 0xFF00FF00) ? 0xFF222222 : 0xFFCCCCCC);
            colorLabel.setText(names[i] + " \u00b7 " + ((int) (cols.length - i)) + " colours left");
            ui.postDelayed(this, 1300);
        }};
        ui.postDelayed(cyc, 300);
        nav.addView(navBtn("PASS \u2014 screen looks clean", P_PASS));
        nav.addView(navBtn("FAIL \u2014 dead pixels/bright spots", P_FAIL));
        nav.addView(skipBtn());
    }

    // =================================================== 8 · TOUCH GRID

    private void buildGrid(String how) {
        instruction(how);
        gridTv = HwKit.tv(this, "0%", 12f, HwKit.APRICOT);
        body.addView(gridTv);
        LinearLayout gridHost = new LinearLayout(this);
        gridHost.setOrientation(LinearLayout.VERTICAL);
        grid = new boolean[GRID_R][GRID_C];
        for (int r = 0; r < GRID_R; r++) {
            LinearLayout row = new LinearLayout(this);
            for (int c = 0; c < GRID_C; c++) {
                final int rr = r, cc = c;
                TextView cell = new TextView(this);
                cell.setGravity(Gravity.CENTER);
                cell.setTextSize(9);
                cell.setBackgroundColor(0xFF20242E);
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, HwKit.dp(this, 44), 1f);
                int m = HwKit.dp(this, 1);
                lp.setMargins(m, m, m, m);
                cell.setLayoutParams(lp);
                cell.setOnClickListener(new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        grid[rr][cc] = true;
                        v.setBackgroundColor(0xFF3FA65C);
                        gridUpdate();
                    }
                });
                row.addView(cell);
            }
            gridHost.addView(row);
        }
        body.addView(gridHost);
        gridPassBtn = HwKit.btn(this, "PASS");
        gridPassBtn.setEnabled(false);
        gridPassBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                float cov = gridCoverage();
                record("Touch grid", cov >= 99.5f ? P_PASS : P_WARN, String.format(Locale.US, "%.0f%% of grid responded", cov));
                HwStore.putNum(FullDiagnosticsActivity.this, HwStore.N_COV, cov);
                nextStep();
            }
        });
        Button skip = skipBtn();
        LinearLayout r = new LinearLayout(this);
        r.setOrientation(LinearLayout.HORIZONTAL);
        r.addView(gridPassBtn); r.addView(skip);
        nav.addView(r);
    }

    private float gridCoverage() {
        int hit = 0;
        for (int r = 0; r < GRID_R; r++) for (int c = 0; c < GRID_C; c++) if (grid[r][c]) hit++;
        return 100f * hit / (GRID_R * GRID_C);
    }

    private void gridUpdate() {
        float cov = gridCoverage();
        gridTv.setText(String.format(Locale.US, "grid coverage %.0f%% \u2014 keep dragging until 100%%", cov));
        gridPassBtn.setEnabled(cov >= 90f);
        gridPassBtn.setText(cov >= 99.5f ? "PASS (full)" : String.format(Locale.US, "PASS (%.0f%%)", cov));
    }

    // =================================================== 9 · CPU COOLING (auto)

    private void buildThrottle(String how) {
        instruction(how);
        thrLive = HwKit.tv(this, "", 12f, 0xFFE8E8E8);
        thrLive.setTypeface(android.graphics.Typeface.MONOSPACE);
        thrLive.setBackgroundColor(0xFF14161C);
        thrLive.setPadding(HwKit.dp(this, 8), HwKit.dp(this, 8), HwKit.dp(this, 8), HwKit.dp(this, 8));
        body.addView(thrLive);

        android.content.Intent bi = HwKit.batt(this);
        if (bi != null && HwKit.plugged(bi) != 0) {
            body.addView(HwKit.tv(this, "Charger is plugged in \u2014 the cooling test must run on battery. Unplug, then tap RETRY, or skip this part.", 12f, HwKit.RED));
            Button retry = HwKit.wideBtn(this, "RETRY (unplugged)");
            retry.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { nextStepSame(); } });
            body.addView(retry);
            nav.addView(skipBtn());
            pending = "skipped (charger plugged)";
            return;
        }
        int lvl = HwKit.level(bi);
        if (lvl >= 0 && lvl < 15) {
            body.addView(HwKit.tv(this, "Battery too low (" + lvl + "%) for a cooling test \u2014 charge above 15% first, or skip.", 12f, HwKit.RED));
            Button retry = HwKit.wideBtn(this, "RETRY (charged)");
            retry.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { nextStepSame(); } });
            body.addView(retry);
            nav.addView(skipBtn());
            pending = "skipped (battery " + lvl + "%)";
            return;
        }
        pending = "";
        thrCapMs = deep ? THROTTLE_MS_DEEP : THROTTLE_MS_QUICK;
        thrPeak = 0f; thrMaxTemp = 0f; thrMaxThermal = -1;
        thrResult = null;
        int threads = Math.min(Runtime.getRuntime().availableProcessors(), 8);
        counts = new AtomicLong[threads];
        workers = new Thread[threads];
        for (int i = 0; i < threads; i++) {
            final int id = i;
            counts[id] = new AtomicLong(0);
            workers[id] = new Thread(new Runnable() { @Override public void run() {
                long x = (int) (0x9E3779B9L ^ (id * 2654435761L));
                while (!Thread.currentThread().isInterrupted()) {
                    for (int k = 0; k < 200000; k++) x = x ^ (x << 13);
                    sink += (int) (x & 1);
                    counts[id].addAndGet(200000L);
                }
            }});
            workers[id].start();
        }
        thrRunning = true;
        thrT0 = System.currentTimeMillis();
        thrLastUnits = 0; thrLastTickAt = thrT0;
        thrLive.setText("warming up " + threads + " cores...\n");
        ui.post(thrTick);
    }

    private void nextStepSame() {
        stepIndex--; // re-run same step
        nextStep();
    }

    private final Runnable thrTick = new Runnable() { @Override public void run() {
        if (!thrRunning) return;
        long now = System.currentTimeMillis();
        long dt = (now - thrLastTickAt) / 1000f < 1 ? 1000 : (now - thrLastTickAt);
        long units = 0;
        for (AtomicLong c : counts) units += c.get();
        float gops = (units - thrLastUnits) / ((now - thrLastTickAt) / 1000f) / 1e9f;
        thrLastUnits = units; thrLastTickAt = now;
        if (gops > thrPeak && now - thrT0 > 8000) thrPeak = gops;
        android.content.Intent bi = HwKit.batt(FullDiagnosticsActivity.this);
        float bt = HwKit.battTemp(bi);
        int th = HwKit.thermalStatus(FullDiagnosticsActivity.this);
        if (bt > thrMaxTemp) thrMaxTemp = bt;
        if (th > thrMaxThermal) thrMaxThermal = th;
        float pct = thrPeak > 0 ? 100f * gops / thrPeak : 0f;
        long el = now - thrT0;
        String line = String.format(Locale.US, "%02d:%02d elapsed \u00b7 %.2f GOPS \u00b7 %.0f%% of peak \u00b7 batt %.1f%s \u00b7 thermal %s",
                el / 60000, (el / 1000) % 60, gops, pct, bt, HwKit.DEG, HwKit.thermalName(th));
        thrLive.append(line + "\n");
        int scroll = thrLive.getLayout() != null ? thrLive.getLayout().getLineTop(thrLive.getLineCount()) - thrLive.getHeight() : 0;
        if (scroll > 0) thrLive.scrollTo(0, scroll);
        // safety gates
        boolean severe = th >= 7; // THERMAL_STATUS_SEVERE
        if (severe || bt >= 45f || el >= thrCapMs || HwKit.level(bi) >= 0 && HwKit.level(bi) < 10) {
            finishThrottle(severe ? "thermal SEVERE" : bt >= 45f ? "battery 45\u00b0C" : el >= thrCapMs ? "time up" : "battery low");
            return;
        }
        ui.postDelayed(this, 2500);
    }};

    private void finishThrottle(String why) {
        thrRunning = false;
        if (workers != null) for (Thread t : workers) if (t != null) t.interrupt();
        long units = 0;
        for (AtomicLong c : counts) units += c.get();
        float avgGops = (System.currentTimeMillis() - thrT0) > 0 ? units / ((System.currentTimeMillis() - thrT0) / 1000f) / 1e9f : 0;
        float drop = thrPeak > 0 ? 100f - (100f * avgGops / thrPeak) : 0f;
        int verdict = drop < 15 ? P_PASS : drop <= 30 ? P_WARN : P_FAIL;
        String summ = String.format(Locale.US, "%.0f%% drop from peak \u00b7 peak %.2f GOPS \u00b7 max batt %.1f%s \u00b7 stopped: %s", drop, thrPeak, thrMaxTemp, HwKit.DEG, why);
        HwStore.put(this, HwStore.THROTTLE, summ + " (full diagnostic " + HwKit.now() + ")");
        HwStore.putNum(this, HwStore.N_THR_DROP, drop);
        HwStore.putNum(this, HwStore.N_THR_MINPCT, 100f - drop);
        HwStore.putNum(this, HwStore.N_THR_BTEMP, thrMaxTemp);
        record("CPU cooling check", verdict, summ);
        nextStep();
    }

    // =================================================== 10 · IDLE DRAIN (deep, auto)

    private void buildIdle(String how) {
        instruction(how);
        idleLive = HwKit.tv(this, "", 12f, 0xFFE8E8E8);
        idleLive.setTypeface(android.graphics.Typeface.MONOSPACE);
        idleLive.setBackgroundColor(0xFF14161C);
        idleLive.setPadding(HwKit.dp(this, 8), HwKit.dp(this, 8), HwKit.dp(this, 8), HwKit.dp(this, 8));
        body.addView(idleLive);
        android.content.Intent bi = HwKit.batt(this);
        if (bi != null && HwKit.plugged(bi) != 0) {
            body.addView(HwKit.tv(this, "Charger plugged \u2014 drain test needs battery. Unplug and RETRY, or skip.", 12f, HwKit.RED));
            Button retry = HwKit.wideBtn(this, "RETRY (unplugged)");
            retry.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { nextStepSame(); } });
            body.addView(retry);
            nav.addView(skipBtn());
            pending = "skipped (charger plugged)";
            return;
        }
        pending = "";
        idleRunning = true;
        idleT0 = idleLastTick = System.currentTimeMillis();
        idleStartLevel = idleEndLevel = HwKit.level(bi);
        idleStartCounter = idleEndCounter = HwKit.prop(this, android.os.BatteryManager.BATTERY_PROPERTY_CHARGE_COUNTER);
        idleNowSum = idleNowN = 0; idleMinNow = Integer.MAX_VALUE; idleMaxNow = Integer.MIN_VALUE;
        idleLive.setText("hands off the phone for " + (IDLE_MS_DEEP / 60000) + " minutes...\n");
        ui.post(idleTick);
    }

    private final Runnable idleTick = new Runnable() { @Override public void run() {
        if (!idleRunning) return;
        int now = HwKit.prop(FullDiagnosticsActivity.this, android.os.BatteryManager.BATTERY_PROPERTY_CURRENT_NOW);
        if (now != 0) {
            idleNowSum += now; idleNowN++;
            if (now < idleMinNow) idleMinNow = now;
            if (now > idleMaxNow) idleMaxNow = now;
        }
        long el = System.currentTimeMillis() - idleT0;
        idleEndLevel = HwKit.level(HwKit.batt(FullDiagnosticsActivity.this));
        idleEndCounter = HwKit.prop(FullDiagnosticsActivity.this, android.os.BatteryManager.BATTERY_PROPERTY_CHARGE_COUNTER);
        String line = String.format(Locale.US, "%02d:%02d \u00b7 level %d%% \u00b7 counter %s uAh",
                el / 60000, (el / 1000) % 60, idleEndLevel, idleEndCounter > Integer.MIN_VALUE ? String.valueOf(idleEndCounter) : "n/a");
        idleLive.append(line + "\n");
        if (el >= IDLE_MS_DEEP) { finishIdle(); return; }
        ui.postDelayed(this, 15000);
    }};

    private void finishIdle() {
        idleRunning = false;
        float mins = (System.currentTimeMillis() - idleT0) / 60000f;
        float uAhPerMin = mins > 0 ? (idleEndCounter - idleStartCounter) / mins : 0;
        float mA = idleNowN > 0 ? Math.abs(idleNowSum / (float) idleNowN) : -1;
        int verdict; String band;
        if (mA < 0) { verdict = P_WARN; band = "no current readings (device reports none)"; }
        else if (mA < 250) { verdict = P_PASS; band = "normal idle draw"; }
        else if (mA < 500) { verdict = P_WARN; band = "elevated \u2014 background apps active"; }
        else { verdict = P_FAIL; band = "high \u2014 likely a runaway app"; }
        String summ = String.format(Locale.US, "%.0f mA avg idle \u00b7 %.0f uAh/min \u00b7 %d%%\u2192%d%% \u00b7 %s", mA, uAhPerMin, idleStartLevel, idleEndLevel, band);
        HwStore.put(this, HwStore.IDLE, summ + " (full diagnostic " + HwKit.now() + ")");
        if (mA >= 0) HwStore.putNum(this, HwStore.N_IDLE_MA, mA);
        record("Idle drain", verdict, summ);
        nextStep();
    }

    // =================================================== 11 · CHARGER CHECK (deep)

    private void buildCharging(String how) {
        instruction(how);
        chgLive = HwKit.tv(this, "", 12f, 0xFFE8E8E8);
        chgLive.setTypeface(android.graphics.Typeface.MONOSPACE);
        chgLive.setBackgroundColor(0xFF14161C);
        chgLive.setPadding(HwKit.dp(this, 8), HwKit.dp(this, 8), HwKit.dp(this, 8), HwKit.dp(this, 8));
        body.addView(chgLive);
        android.content.Intent bi = HwKit.batt(this);
        if (bi == null || HwKit.plugged(bi) == 0) {
            record("Charger check", P_SKIP, "not plugged during deep analysis");
            body.addView(HwKit.tv(this, "Not charging \u2014 plug the charger and tap RETRY to test it, or skip.", 12f, HwKit.GRAY));
            Button retry = HwKit.wideBtn(this, "RETRY (plugged in)");
            retry.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { nextStepSame(); } });
            body.addView(retry);
            nav.addView(skipBtn());
            pending = "skipped (not plugged)";
            return;
        }
        pending = "";
        chgRunning = true;
        chgT0 = System.currentTimeMillis();
        chgTemp0 = HwKit.battTemp(bi);
        chgNowSum = chgNowN = 0;
        chgLive.setText("charging \u2014 measuring " + (CHARGE_MS_DEEP / 1000) + " s...\n");
        ui.post(chgTick);
    }

    private final Runnable chgTick = new Runnable() { @Override public void run() {
        if (!chgRunning) return;
        int now = HwKit.prop(FullDiagnosticsActivity.this, android.os.BatteryManager.BATTERY_PROPERTY_CURRENT_NOW);
        if (now != 0) { chgNowSum += now; chgNowN++; }
        long el = System.currentTimeMillis() - chgT0;
        android.content.Intent bi = HwKit.batt(FullDiagnosticsActivity.this);
        chgLive.append(String.format(Locale.US, "%02ds \u00b7 %.3f V \u00b7 %.1f%s%n", el / 1000, HwKit.volts(bi), HwKit.battTemp(bi), HwKit.DEG));
        if (el >= CHARGE_MS_DEEP) { finishCharging(); return; }
        ui.postDelayed(this, 5000);
    }};

    private void finishCharging() {
        chgRunning = false;
        android.content.Intent bi = HwKit.batt(this);
        float mA = chgNowN > 0 ? Math.abs(chgNowSum / (float) chgNowN) : -1;
        float tri = HwKit.battTemp(bi) - chgTemp0;
        int verdict; String band;
        if (mA < 0) { verdict = P_WARN; band = "no current readings"; }
        else if (mA < 300) { verdict = P_WARN; band = "LOW current \u2014 weak charger/cable, or nearly full"; }
        else if (tri > 8f) { verdict = P_WARN; band = "charger warms the battery fast"; }
        else { verdict = P_PASS; band = "charging normally"; }
        String summ = String.format(Locale.US, "%.0f mA avg \u00b7 temp rise %.1f%s \u00b7 %s", mA, tri, HwKit.DEG, band);
        HwStore.put(this, HwStore.CHARGING, summ + " (full diagnostic " + HwKit.now() + ")");
        if (mA >= 0) HwStore.putNum(this, HwStore.N_CHG_MA, mA);
        HwStore.putNum(this, HwStore.N_CHG_TRISE, tri);
        record("Charger check", verdict, summ);
        nextStep();
    }

    // =================================================== SUMMARY

    private void buildInstruction(String how) { }
    private void instruction(String how) {
        body.addView(HwKit.tv(this, how, 12f, HwKit.APRICOT));
        pending = "";
    }

    private void showSummary() {
        progressTv.setText("DONE \u00b7 " + (deep ? "DEEP" : "QUICK") + " diagnostic");
        stepTitle.setText("Results");
        body.removeAllViews();
        nav.removeAllViews();
        int pass = 0, fail = 0, warn = 0, skip = 0;
        StringBuilder sb = new StringBuilder();
        for (Map.Entry<String, String[]> e : results.entrySet()) {
            String v = e.getValue()[0];
            if (v.equals("PASS")) pass++;
            else if (v.equals("FAIL")) fail++;
            else if (v.equals("WARN")) warn++;
            else skip++;
            sb.append(v.equals("PASS") ? "\u2714 " : v.equals("FAIL") ? "\u2718 " : v.equals("WARN") ? "\u26a0 " : "\u2013 ")
              .append(e.getKey()).append("  \u2014  ").append(e.getValue()[1]).append("\n");
        }
        TextView tv = HwKit.tv(this, sb.toString(), 12f, 0xFFE8E8E8);
        tv.setTypeface(android.graphics.Typeface.MONOSPACE);
        tv.setBackgroundColor(0xFF14161C);
        tv.setPadding(HwKit.dp(this, 8), HwKit.dp(this, 8), HwKit.dp(this, 8), HwKit.dp(this, 8));
        body.addView(tv);

        String overall;
        int color;
        if (fail > 0) { overall = "PROBLEMS FOUND \u2014 " + fail + " part(s) failed. See the lines marked \u2718."; color = HwKit.RED; }
        else if (warn > 0) { overall = "MINOR ISSUES \u2014 " + warn + " part(s) worth watching. Nothing critical."; color = HwKit.APRICOT; }
        else { overall = "ALL CHECKED PARTS HEALTHY \u2014 " + pass + " passed" + (skip > 0 ? ", " + skip + " skipped (not present)" : "") + "."; color = HwKit.GREEN; }
        TextView ov = HwKit.tv(this, overall, 14f, color);
        ov.setPadding(0, HwKit.dp(this, 10), 0, 0);
        body.addView(ov);
        HwStore.put(this, HwStore.VERDICT, "full diagnostic " + (deep ? "DEEP" : "QUICK") + " run " + HwKit.now() + " \u2014 " + overall);

        body.addView(HwKit.tv(this, fail + warn > 0
                ? "Tip: run HEAT VERDICT on the hub for a combined heat diagnosis, and SHARE HW REPORT to keep the evidence."
                : "Tip: DEEP ANALYSIS gives the fullest picture (cooling + drain + charger). Results are also in the hub summary.", 12f, HwKit.GRAY));

        Button share = HwKit.wideBtn(this, "SHARE FULL TEST REPORT (TXT)");
        share.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { shareRun(); } });
        body.addView(share);

        Button again = HwKit.wideBtn(this, "RUN AGAIN");
        again.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { buildIntro(); } });
        body.addView(again);

        Button pv = HwKit.wideBtn(this, "\ud83c\udfe0 WHAT THIS MEANS \u2014 PLAIN ENGLISH REPORT");
        pv.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) {
            startActivity(new Intent(FullDiagnosticsActivity.this, VerdictActivity.class));
        } });
        body.addView(pv);
    }

    private void shareRun() {
        try {
            StringBuilder sb = new StringBuilder();
            sb.append("MSK FULL DIAGNOSTIC REPORT \u00b7 ").append(deep ? "DEEP" : "QUICK").append("\n")
              .append(HwKit.now()).append(" \u00b7 app v").append(ver()).append(" \u00b7 device ")
              .append(android.os.Build.MANUFACTURER).append(" ").append(android.os.Build.MODEL)
              .append(" \u00b7 Android ").append(android.os.Build.VERSION.RELEASE).append("\n\n");
            for (Map.Entry<String, String[]> e : results.entrySet())
                sb.append("[").append(e.getValue()[0]).append("] ").append(e.getKey()).append("\n    ").append(e.getValue()[1]).append("\n");
            sb.append("\n(stored hardware results + heat verdict: hub \u2192 HEAT VERDICT / SHARE HW REPORT)\n--\nMSK Device Audit by Mohammed Shehzad. Stress tests auto-stop at thermal SEVERE, 45")
              .append(HwKit.DEG).append(" battery or their time cap.\n");
            File dir = HwKit.hwDir(this);
            File f = new File(dir, "msk_full_test_" + HwKit.stamp() + ".txt");
            FileOutputStream fo = new FileOutputStream(f);
            fo.write(sb.toString().getBytes("UTF-8"));
            fo.close();
            Intent i = new Intent(Intent.ACTION_SEND);
            i.setType("text/plain");
            i.putExtra(Intent.EXTRA_SUBJECT, "MSK full diagnostic report");
            i.putExtra(Intent.EXTRA_STREAM, HwKit.hwUri(f.getName()));
            i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            startActivity(Intent.createChooser(i, "Share report via"));
            saveDownloads(f);
        } catch (Throwable t) {
            Toast.makeText(this, "report failed: " + t, Toast.LENGTH_LONG).show();
        }
    }

    private void saveDownloads(File f) {
        if (android.os.Build.VERSION.SDK_INT < 29) return;
        try {
            android.content.ContentValues cv = new android.content.ContentValues();
            cv.put("_display_name", f.getName());
            cv.put("mime_type", "text/plain");
            android.net.Uri uri = getContentResolver().insert(android.provider.MediaStore.Downloads.EXTERNAL_CONTENT_URI, cv);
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

    private String ver() {
        try {
            android.content.pm.PackageInfo pi = getPackageManager().getPackageInfo(getPackageName(), 0);
            return pi.versionName;
        } catch (Throwable t) { return "?"; }
    }

    @Override
    public void onBackPressed() {
        if (!started || stepIndex >= steps.size()) { super.onBackPressed(); return; }
        new android.app.AlertDialog.Builder(this)
                .setTitle("End the diagnostic?")
                .setMessage("Results collected so far are kept.")
                .setPositiveButton("END & SHOW RESULTS", new android.content.DialogInterface.OnClickListener() {
                    @Override public void onClick(android.content.DialogInterface d, int w) {
                        stopRunners();
                        String part = stepIndex >= 0 && stepIndex < steps.size() ? (String) steps.get(stepIndex)[0] : null;
                        if (part != null && !results.containsKey(part)) record(part, P_SKIP, "interrupted");
                        // jump sequencer to end
                        stepIndex = steps.size();
                        showSummary();
                    }
                })
                .setNegativeButton("CONTINUE TEST", null)
                .show();
    }
}
