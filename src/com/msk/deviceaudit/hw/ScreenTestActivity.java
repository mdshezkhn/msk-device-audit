package com.msk.deviceaudit.hw;

import android.app.Activity;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.os.Bundle;
import android.view.MotionEvent;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.Toast;
import java.util.Locale;

/**
 * Screen + touch hardware test, two phases:
 *  1) full-screen color cycle (black/white/red/green/blue/gray) - spot dead/stuck pixels
 *  2) touch grid - every cell must light up (dead zones), tracks max simultaneous touches
 */
public class ScreenTestActivity extends Activity {

    private static final int[] COLORS = {0xFF000000, 0xFFFFFFFF, 0xFFFF0000, 0xFF00C853, 0xFF2962FF, 0xFF808080};
    private static final String[] NAMES = {"black", "white", "red", "green", "blue", "gray"};

    private int colorIdx = 0;
    private int phase = 0; // 0 = colors, 1 = grid
    private boolean gridDone = false;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        setTheme(android.R.style.Theme_Material_NoActionBar);
        getWindow().addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        applyImmersive();
        Toast.makeText(this, "Tap to cycle 6 full-screen colors - look for dots that stay wrong. "
                + "Then the touch grid: light up EVERY cell.", Toast.LENGTH_LONG).show();
        setContentView(new ColorView());
    }

    @Override
    public void onWindowFocusChanged(boolean has) {
        super.onWindowFocusChanged(has);
        if (has) applyImmersive();
    }

    private void applyImmersive() {
        View d = getWindow().getDecorView();
        d.setSystemUiVisibility(View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                | View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                | View.SYSTEM_UI_FLAG_LAYOUT_STABLE | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);
    }

    @Override
    public void onBackPressed() {
        if (phase == 0) record(Math.min(colorIdx + 1, NAMES.length), 0, 0); // partial colors, grid not run
        super.onBackPressed();
    }

    private void record(int colorsViewed, float coveragePct, int maxTouches) {
        StringBuilder sb = new StringBuilder();
        sb.append(String.format(Locale.US, "colors %d/6 viewed \u00b7 touch grid %.0f%% \u00b7 max simultaneous touches %d",
                colorsViewed, coveragePct, maxTouches));
        if (coveragePct >= 99.5f) sb.append("\nPASS - full touch coverage; multitouch up to ").append(maxTouches).append(" fingers.");
        else if (phase == 1 || coveragePct > 0) sb.append("\nATTENTION: ").append(String.format(Locale.US, "%.0f%%", 100f - coveragePct))
                .append("% of the grid never responded - possible dead touch zone(s).");
        else sb.append("\n(colors only; grid not run)");
        HwStore.put(this, HwStore.SCREEN, sb.toString());
        HwStore.putNum(this, HwStore.N_COV, coveragePct);
    }

    // ------------------------------------------------------------ phase 1

    private class ColorView extends View {
        private final Paint fill = new Paint();
        private final Paint tag = new Paint(1);

        ColorView() {
            super(ScreenTestActivity.this);
            tag.setColor(0xAA000000);
            tag.setTextSize(HwKit.dp(ScreenTestActivity.this, 12));
        }

        @Override protected void onDraw(Canvas cv) {
            cv.drawColor(COLORS[colorIdx]);
            String s = (colorIdx + 1) + "/6 " + NAMES[colorIdx] + " - tap for next";
            float w = tag.measureText(s) + 24;
            cv.drawRect(8, 8, 8 + w, 8 + tag.getTextSize() + 16, tag);
            Paint fg = new Paint(1);
            fg.setColor(0xFFFFFFFF);
            fg.setTextSize(tag.getTextSize());
            cv.drawText(s, 20, 8 + tag.getTextSize() + 8, fg);
        }

        @Override public boolean onTouchEvent(MotionEvent e) {
            if (e.getAction() == MotionEvent.ACTION_DOWN) {
                if (colorIdx < COLORS.length - 1) {
                    colorIdx++;
                    postInvalidate();
                } else {
                    phase = 1;
                    setContentView(new GridView());
                }
                return true;
            }
            return false;
        }
    }

    // ------------------------------------------------------------ phase 2

    private class GridView extends View {
        private int cell = HwKit.dp(ScreenTestActivity.this, 48);
        private int cols, rows;
        private boolean[] touched;
        private int touchedCount, maxPointers = 1;

        GridView() {
            super(ScreenTestActivity.this);
        }

        @Override protected void onSizeChanged(int w, int h, int ow, int oh) {
            cols = Math.max(1, (w + cell - 1) / cell);
            rows = Math.max(1, (h + cell - 1) / cell);
            touched = new boolean[cols * rows];
        }

        @Override protected void onDraw(Canvas cv) {
            cv.drawColor(0xFF101218);
            Paint cellFill = new Paint(1);
            Paint cellLine = new Paint(1);
            cellLine.setColor(0x33FFFFFF);
            cellLine.setStrokeWidth(1f);
            for (int r = 0; r < rows; r++) {
                for (int c = 0; c < cols; c++) {
                    float x = c * cell, y = r * cell;
                    if (touched[r * cols + c]) {
                        cellFill.setColor(0xFF9C86CE);
                        cv.drawRect(x + 2, y + 2, x + cell - 2, y + cell - 2, cellFill);
                    }
                    cv.drawRect(x, y, x + cell, y + cell, cellLine);
                }
            }
            Paint txt = new Paint(1);
            txt.setColor(0xFFE8E8E8);
            txt.setTextSize(HwKit.dp(getContext(), 12));
            int total = cols * rows;
            String line = gridDone
                    ? "ALL " + total + " CELLS PASS \u00b7 max touches " + maxPointers + " \u00b7 tap to finish"
                    : "touch EVERY cell \u00b7 " + touchedCount + "/" + total + " (" + (total > 0 ? touchedCount * 100 / total : 0) + "%) \u00b7 max fingers " + maxPointers;
            float tw = txt.measureText(line) + 24;
            cv.drawRect(8, 8, 8 + tw, 8 + txt.getTextSize() + 16, new Paint(1) {{ setColor(0xCC000000); }});
            cv.drawText(line, 20, 8 + txt.getTextSize() + 8, txt);
        }

        @Override public boolean onTouchEvent(MotionEvent e) {
            if (gridDone) {
                if (e.getAction() == MotionEvent.ACTION_DOWN) {
                    float cov = touched != null && touched.length > 0 ? 100f * touchedCount / touched.length : 0;
                    record(NAMES.length, cov, maxPointers);
                    finish();
                }
                return true;
            }
            int pc = e.getPointerCount();
            if (pc > maxPointers) maxPointers = pc;
            if (touched != null) {
                for (int i = 0; i < pc; i++) {
                    int c = (int) (e.getX(i) / cell), r = (int) (e.getY(i) / cell);
                    if (c >= 0 && c < cols && r >= 0 && r < rows) {
                        int idx = r * cols + c;
                        if (!touched[idx]) { touched[idx] = true; touchedCount++; }
                    }
                }
                if (touchedCount >= touched.length) gridDone = true;
            }
            postInvalidate();
            return true;
        }
    }
}
