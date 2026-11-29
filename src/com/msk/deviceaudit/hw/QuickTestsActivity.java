package com.msk.deviceaudit.hw;

import android.app.Activity;
import android.content.Context;
import android.hardware.camera2.CameraManager;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.AudioTrack;
import android.nfc.NfcAdapter;
import android.os.Bundle;
import android.os.Build;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.util.List;
import java.util.Locale;

/**
 * Quick interactive hardware tests: vibration motor, LED torch, speaker sweep,
 * sensor inventory + live shake test, NFC. Each records a PASS/FAIL the user confirms.
 */
public class QuickTestsActivity extends Activity {

    private TextView vibRes, torchRes, toneRes, sensRes, nfcRes, liveSens;
    private AudioTrack track;
    private Vibrator vib;
    private SensorManager sm;
    private String torchId;
    private boolean torchOn = false;
    private float peakShake = 0f;
    private final SensorEventListener sensListener = new SensorEventListener() {
        @Override public void onAccuracyChanged(Sensor s, int a) { }
        @Override public void onSensorChanged(SensorEvent e) {
            float x = e.values[0], y = e.values[1], z = e.values[2];
            float mag = (float) Math.sqrt(x * x + y * y + z * z);
            if (Math.abs(mag - 9.81f) > peakShake) peakShake = Math.abs(mag - 9.81f);
            liveSens.setText(String.format(Locale.US, "accel  x %.2f  y %.2f  z %.2f  (|g| %.2f)\nshake peak %.2f m/s\u00b2 off gravity %s",
                    x, y, z, mag, peakShake, peakShake > 3f ? "- LIVE" : "(shake the phone)"));
        }
    };

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        setTheme(android.R.style.Theme_Material_NoActionBar);
        sm = (SensorManager) getSystemService(Context.SENSOR_SERVICE);

        ScrollView sv = new ScrollView(this);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        int pd = HwKit.dp(this, 12);
        root.setPadding(pd, pd, pd, pd);
        HwKit.header(this, root, "Quick Hardware Tests",
                "vibration \u00b7 torch \u00b7 speaker \u00b7 sensors \u00b7 nfc");

        // ---------------- vibration
        root.addView(section("1. VIBRATION MOTOR"));
        LinearLayout r1 = new LinearLayout(this); r1.setOrientation(LinearLayout.HORIZONTAL);
        Button buzz = HwKit.btn(this, "VIBRATE");
        buzz.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                try {
                    vib = (Vibrator) getSystemService(Context.VIBRATOR_SERVICE);
                    if (vib == null || !vib.hasVibrator()) { vibRes.setText("no vibrator hardware reported"); return; }
                    vib.vibrate(VibrationEffect.createWaveform(new long[]{0, 600, 200, 600}, -1));
                    vibRes.setText("pattern sent - did the phone buzz?");
                } catch (Throwable t) { vibRes.setText("vibrator error: " + t); }
            }
        });
        r1.addView(buzz);
        r1.addView(yesNo(HwStore.VIBRATE, "buzzed", vibRes));
        root.addView(r1);
        vibRes = resultTv(root);

        // ---------------- torch
        root.addView(section("2. LED TORCH (flash)"));
        LinearLayout r2 = new LinearLayout(this); r2.setOrientation(LinearLayout.HORIZONTAL);
        Button tOn = HwKit.btn(this, "TORCH ON");
        tOn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { setTorch(true); }
        });
        Button tOff = HwKit.btn(this, "TORCH OFF");
        tOff.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { setTorch(false); }
        });
        r2.addView(tOn); r2.addView(tOff);
        root.addView(r2);
        LinearLayout r2b = new LinearLayout(this); r2b.setOrientation(LinearLayout.HORIZONTAL);
        r2b.addView(yesNo(HwStore.TORCH, "lit", torchRes));
        root.addView(r2b);
        torchRes = resultTv(root);

        // ---------------- speaker
        root.addView(section("3. SPEAKER (rising tone 200-8000 Hz, 10 s)"));
        LinearLayout r3 = new LinearLayout(this); r3.setOrientation(LinearLayout.HORIZONTAL);
        Button play = HwKit.btn(this, "PLAY TONE");
        play.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { playSweep(); }
        });
        Button stop = HwKit.btn(this, "STOP TONE");
        stop.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { stopTone(); }
        });
        r3.addView(play); r3.addView(stop);
        root.addView(r3);
        LinearLayout r3b = new LinearLayout(this); r3b.setOrientation(LinearLayout.HORIZONTAL);
        r3b.addView(yesNo(HwStore.TONE, "heard", toneRes));
        root.addView(r3b);
        toneRes = resultTv(root);

        // ---------------- sensors
        root.addView(section("4. SENSORS + SHAKE TEST"));
        Button shake = HwKit.btn(this, "START LIVE ACCEL");
        shake.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { registerSensors(); }
        });
        root.addView(shake, new LinearLayout.LayoutParams(-1, -2));
        sensRes = resultTv(root);
        liveSens = HwKit.tv(this, "(tap START, then shake the phone)", 12f, 0xFFE8E8E8);
        liveSens.setTypeface(android.graphics.Typeface.MONOSPACE);
        liveSens.setBackgroundColor(0xFF14161C);
        liveSens.setPadding(HwKit.dp(this, 8), HwKit.dp(this, 8), HwKit.dp(this, 8), HwKit.dp(this, 8));
        root.addView(liveSens);

        // ---------------- nfc
        root.addView(section("5. NFC"));
        nfcRes = resultTv(root);
        checkNfc();

        sv.addView(root);
        setContentView(sv);
    }

    @Override
    protected void onPause() {
        super.onPause();
        try { if (sm != null) sm.unregisterListener(sensListener); } catch (Throwable ignored) { }
        stopTone();
        setTorch(false);
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        setTorch(false);
        stopTone();
    }

    // ---------------------------------------------------------------- helpers

    private TextView section(String s) {
        TextView t = HwKit.tv(this, s, 14f, HwKit.APRICOT);
        t.setTypeface(null, 1);
        t.setPadding(0, HwKit.dp(this, 12), 0, HwKit.dp(this, 4));
        return t;
    }

    private TextView resultTv(LinearLayout root) {
        TextView t = HwKit.tv(this, "-", 12f, HwKit.GRAY);
        t.setPadding(0, HwKit.dp(this, 2), 0, 0);
        root.addView(t);
        return t;
    }

    /** YES/NO buttons that store PASS/FAIL for the given test. */
    private LinearLayout yesNo(final String key, final String verb, final TextView target) {
        LinearLayout wrap = new LinearLayout(this);
        wrap.setOrientation(LinearLayout.HORIZONTAL);
        Button yes = HwKit.btn(this, "YES");
        yes.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                HwStore.put(QuickTestsActivity.this, key, "PASS - " + verb);
                target.setText("PASS - user confirmed it " + verb);
            }
        });
        Button no = HwKit.btn(this, "NO");
        no.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                HwStore.put(QuickTestsActivity.this, key, "FAIL - did NOT " + verb);
                target.setText("FAIL - did NOT " + verb + " (hardware fault suspected)");
            }
        });
        wrap.addView(yes); wrap.addView(no);
        return wrap;
    }

    // ---------------------------------------------------------------- torch

    private void setTorch(boolean on) {
        try {
            CameraManager cm = (CameraManager) getSystemService(Context.CAMERA_SERVICE);
            if (torchId == null) {
                for (String id : cm.getCameraIdList()) {
                    Boolean flash = cm.getCameraCharacteristics(id).get(android.hardware.camera2.CameraCharacteristics.FLASH_INFO_AVAILABLE);
                    if (flash != null && flash) { torchId = id; break; }
                }
            }
            if (torchId == null) { torchRes.setText("no camera with flash reported"); return; }
            cm.setTorchMode(torchId, on);
            torchOn = on;
            if (torchRes != null) torchRes.setText(on ? "torch ON - did the LED light?" : "torch off");
        } catch (Throwable t) {
            if (torchRes != null) torchRes.setText("torch error: " + t);
        }
    }

    // ---------------------------------------------------------------- tone

    private void playSweep() {
        stopTone();
        toneRes.setText("generating sweep...");
        new Thread(new Runnable() {
            @Override public void run() {
                try {
                    final int sr = 44100;
                    final int n = sr * 10;
                    short[] buf = new short[n];
                    double ph = 0;
                    for (int i = 0; i < n; i++) {
                        double t = i / (double) sr;
                        double f = 200.0 * Math.pow(40.0, t / 10.0); // 200 Hz -> 8000 Hz log sweep
                        ph += 2 * Math.PI * f / sr;
                        double env = Math.min(1.0, Math.min(i / (sr * 0.05), (n - 1 - i) / (sr * 0.05)));
                        buf[i] = (short) (0.35 * env * 32767 * Math.sin(ph));
                    }
                    AudioTrack at = new AudioTrack.Builder()
                            .setAudioAttributes(new AudioAttributes.Builder()
                                    .setUsage(AudioAttributes.USAGE_MEDIA)
                                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                                    .build())
                            .setAudioFormat(new AudioFormat.Builder()
                                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                                    .setSampleRate(sr)
                                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                                    .build())
                            .setTransferMode(AudioTrack.MODE_STATIC)
                            .setBufferSizeInBytes(n * 2)
                            .build();
                    at.write(buf, 0, n);
                    at.setVolume(1.0f);
                    at.play();
                    track = at;
                    runOnUiThread(new Runnable() {
                        @Override public void run() { toneRes.setText("playing 10 s rising tone - did you hear it?"); }
                    });
                } catch (final Throwable t) {
                    runOnUiThread(new Runnable() {
                        @Override public void run() { toneRes.setText("audio error: " + t); }
                    });
                }
            }
        }, "hw-tone").start();
    }

    private void stopTone() {
        try {
            if (track != null) { track.pause(); track.flush(); track.release(); track = null; }
        } catch (Throwable ignored) { }
    }

    // ---------------------------------------------------------------- sensors

    private void registerSensors() {
        try {
            List<Sensor> all = sm.getSensorList(Sensor.TYPE_ALL);
            int accel = all.isEmpty() ? 0 : (sm.getDefaultSensor(Sensor.TYPE_ACCELEROMETER) != null ? 1 : 0);
            int gyro = sm.getDefaultSensor(Sensor.TYPE_GYROSCOPE) != null ? 1 : 0;
            int mag = sm.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD) != null ? 1 : 0;
            int prox = sm.getDefaultSensor(Sensor.TYPE_PROXIMITY) != null ? 1 : 0;
            int light = sm.getDefaultSensor(Sensor.TYPE_LIGHT) != null ? 1 : 0;
            StringBuilder sb = new StringBuilder();
            sb.append(all.size()).append(" sensors: accel ").append(accel == 1 ? "yes" : "NO")
              .append(" \u00b7 gyro ").append(gyro == 1 ? "yes" : "NO")
              .append(" \u00b7 mag ").append(mag == 1 ? "yes" : "NO")
              .append(" \u00b7 prox ").append(prox == 1 ? "yes" : "NO")
              .append(" \u00b7 light ").append(light == 1 ? "yes" : "NO");
            sensRes.setText(sb.toString());
            HwStore.put(this, HwStore.SENSORS, sb.toString());
            HwStore.putNum(this, HwStore.N_SENSORS, all.size());
            Sensor a = sm.getDefaultSensor(Sensor.TYPE_ACCELEROMETER);
            if (a != null) sm.registerListener(sensListener, a, SensorManager.SENSOR_DELAY_UI);
        } catch (Throwable t) {
            sensRes.setText("sensor error: " + t);
        }
    }

    private void checkNfc() {
        try {
            NfcAdapter na = NfcAdapter.getDefaultAdapter(this);
            String s = na == null ? "no NFC hardware" : (na.isEnabled() ? "present \u00b7 enabled" : "present \u00b7 disabled (or radio off)");
            nfcRes.setText(s);
            HwStore.put(this, HwStore.NFC, s);
        } catch (Throwable t) {
            nfcRes.setText("nfc check error: " + t);
        }
    }
}
