package com.msk.deviceaudit.hw;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.io.FileOutputStream;
import java.io.OutputStream;

/**
 * MY PHONE'S HEALTH REPORT (v1.6.4): full-screen plain-English verdict card.
 * Big score + grade, "what's working well", numbered attention items each with
 * a one-tap action button, shareable plain-text version. Zero jargon.
 */
public class VerdictActivity extends Activity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setTitle("My Phone's Health Report");

        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(0xFF12100F);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        int pad = HwKit.dp(this, 14);
        root.setPadding(pad, pad, pad, HwKit.dp(this, 20));
        scroll.addView(root);
        setContentView(scroll);

        PlainVerdict.Report r = PlainVerdict.build(this);

        HwKit.header(this, root, "MY PHONE'S HEALTH REPORT",
                "in plain English \u00b7 all checks ran on this phone \u00b7 " + HwKit.now());

        // ---------- big score card ----------
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setGravity(Gravity.CENTER);
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(HwKit.dp(this, 14));
        bg.setColor(0xFF1E1917);
        bg.setStroke(HwKit.dp(this, 2), r.gradeColor);
        card.setBackground(bg);
        int cpad = HwKit.dp(this, 14);
        card.setPadding(cpad, cpad, cpad, cpad);

        TextView score = new TextView(this);
        score.setText(r.score + " / 100");
        score.setTextSize(44f);
        score.setTypeface(Typeface.DEFAULT_BOLD);
        score.setTextColor(r.gradeColor);
        score.setGravity(Gravity.CENTER);
        card.addView(score);

        TextView grade = new TextView(this);
        grade.setText(L.t(this, r.grade));
        grade.setTextSize(20f);
        grade.setTypeface(Typeface.DEFAULT_BOLD);
        grade.setTextColor(r.gradeColor);
        grade.setGravity(Gravity.CENTER);
        grade.setPadding(0, HwKit.dp(this, 2), 0, HwKit.dp(this, 8));
        card.addView(grade);

        TextView head = HwKit.tv(this, r.headline, 13.5f, 0xFFEDEDED);
        head.setPadding(0, HwKit.dp(this, 4), 0, 0);
        card.addView(head);
        root.addView(card);

        // ---------- what's working well ----------
        TextView gTitle = HwKit.tv(this, "WHAT IS WORKING WELL", 14f, HwKit.GREEN);
        gTitle.setTypeface(Typeface.DEFAULT_BOLD);
        gTitle.setPadding(0, HwKit.dp(this, 16), 0, HwKit.dp(this, 4));
        root.addView(gTitle);

        if (r.good.isEmpty()) {
            root.addView(HwKit.tv(this, "Run FULL DIAGNOSTIC once to fill this in.", 13f, HwKit.GRAY));
        }
        for (PlainVerdict.Item g : r.good) {
            TextView t = HwKit.tv(this, "\u2714  " + g.text, 13f, 0xFFCFE8CF);
            t.setPadding(HwKit.dp(this, 6), HwKit.dp(this, 2), 0, HwKit.dp(this, 2));
            root.addView(t);
        }

        // ---------- what needs attention ----------
        TextView aTitle = HwKit.tv(this, "WHAT NEEDS ATTENTION", 14f, HwKit.APRICOT);
        aTitle.setTypeface(Typeface.DEFAULT_BOLD);
        aTitle.setPadding(0, HwKit.dp(this, 16), 0, HwKit.dp(this, 4));
        root.addView(aTitle);

        if (r.attention.isEmpty()) {
            TextView none = HwKit.tv(this,
                    "Nothing. All checked parts look healthy - keep using your phone with confidence.",
                    13f, 0xFFCFE8CF);
            none.setPadding(HwKit.dp(this, 6), 0, 0, HwKit.dp(this, 2));
            root.addView(none);
        } else {
            int i = 1;
            for (final PlainVerdict.Item a : r.attention) {
                TextView t = HwKit.tv(this, i + ".  " + a.text, 13f, 0xFFF3E2D6);
                t.setPadding(HwKit.dp(this, 6), HwKit.dp(this, 2), 0, HwKit.dp(this, 2));
                root.addView(t);
                if (a.btn != null && a.target != null) {
                    Button act = HwKit.btn(this, a.btn);
                    LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
                    lp.leftMargin = HwKit.dp(this, 18);
                    lp.bottomMargin = HwKit.dp(this, 4);
                    act.setLayoutParams(lp);
                    act.setOnClickListener(new View.OnClickListener() {
                        @Override public void onClick(View v) {
                            try {
                                startActivity(new Intent(VerdictActivity.this, a.target));
                            } catch (Throwable ex) {
                                Toast.makeText(VerdictActivity.this, "Could not open that screen", Toast.LENGTH_SHORT).show();
                            }
                        }
                    });
                    root.addView(act);
                }
                i++;
            }
        }

        // ---------- share ----------
        Button share = HwKit.wideBtn(this, "SHARE THIS REPORT (TEXT)");
        share.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { sharePlain(); }
        });
        share.setPadding(share.getPaddingLeft(), HwKit.dp(this, 10), share.getPaddingRight(), HwKit.dp(this, 10));
        root.addView(share);

        root.addView(HwKit.tv(this,
                "This report reflects the tests you ran, at the time you ran them. After fixing something, "
                        + "re-run the matching test (or FULL DIAGNOSTIC) and this page updates automatically.",
                11f, HwKit.GRAY));
    }

    private void sharePlain() {
        try {
            File f = new File(HwKit.hwDir(this), "msk_plain_health_report.txt");
            OutputStream os = new FileOutputStream(f);
            os.write(PlainVerdict.build(this).plainText().getBytes("UTF-8"));
            os.close();
            Intent s = new Intent(Intent.ACTION_SEND);
            s.setType("text/plain");
            s.putExtra(Intent.EXTRA_SUBJECT, "My phone's health report");
            s.putExtra(Intent.EXTRA_TEXT, "");
            s.putExtra(Intent.EXTRA_STREAM, HwKit.hwUri("msk_plain_health_report.txt"));
            s.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            startActivity(Intent.createChooser(s, "Share health report"));
        } catch (Throwable ex) {
            // fallback: share inline text
            Intent s = new Intent(Intent.ACTION_SEND);
            s.setType("text/plain");
            s.putExtra(Intent.EXTRA_TEXT, PlainVerdict.build(this).plainText());
            startActivity(Intent.createChooser(s, "Share health report"));
        }
    }
}
