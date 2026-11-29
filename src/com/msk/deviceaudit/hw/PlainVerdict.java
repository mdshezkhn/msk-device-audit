package com.msk.deviceaudit.hw;

import android.content.Context;
import android.content.Intent;
import android.os.BatteryManager;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.Locale;

/**
 * Plain-English health verdict (v1.6.4): turns every stored test result into a
 * doctor-style summary a non-technical user can read and act on.
 * One-stop: hardware + signal + security-audit counts (if that audit has run).
 * All wording is non-technical; each attention item can carry a one-tap action.
 */
public final class PlainVerdict {

    public static final class Item {
        public final String text;
        public final boolean bad;      // true = needs attention; false = good news
        public final String btn;       // optional action label (null = none)
        public final Class<?> target;  // optional activity to open (null = none)

        public Item(String text, boolean bad, String btn, Class<?> target) {
            this.text = text;
            this.bad = bad;
            this.btn = btn;
            this.target = target;
        }
    }

    public static final class Report {
        public int score;
        public String grade;
        public int gradeColor;
        public String headline;
        public final ArrayList<Item> good = new ArrayList<Item>();
        public final ArrayList<Item> attention = new ArrayList<Item>();

        /** shareable / report-embedded text version */
        public String plainText() {
            StringBuilder sb = new StringBuilder();
            sb.append("MY PHONE'S HEALTH REPORT - ").append(HwKit.now()).append("\n");
            sb.append("Overall: ").append(score).append("/100 (").append(grade).append(")\n\n");
            if (headline != null) sb.append(headline).append("\n\n");
            sb.append("WHAT IS WORKING WELL:\n");
            if (good.isEmpty()) sb.append("- (run FULL DIAGNOSTIC to fill this in)\n");
            for (Item g : good) sb.append("- ").append(g.text).append("\n");
            sb.append("\nWHAT NEEDS ATTENTION:\n");
            if (attention.isEmpty()) sb.append("- Nothing. All checked parts look healthy.\n");
            int i = 1;
            for (Item a : attention) sb.append(i++).append(". ").append(a.text).append("\n");
            sb.append("\nAll checks ran on the phone itself. Re-run the tests after a fix to refresh this report.\n");
            sb.append("Made with MSK Device Audit.\n");
            return sb.toString();
        }
    }

    private PlainVerdict() { }

    public static Report build(Context c) {
        Report r = new Report();
        int penalty = 0;

        // ---------- battery basics (live) ----------
        Intent b = HwKit.batt(c);
        float t = HwKit.battTemp(b);
        int h = HwKit.health(b);
        int cyc = HwKit.cycles(b);
        int lvl = HwKit.level(b), scl = HwKit.scale(b);
        int pct = (scl > 0 && lvl >= 0) ? Math.round(lvl * 100f / scl) : -1;
        boolean tKnown = !Float.isNaN(t);

        if (pct >= 0 && tKnown) {
            r.good.add(new Item(String.format(Locale.US,
                    "Right now the battery is at %d%% and a comfortable %.1f%s.", pct, t, HwKit.DEG),
                    false, null, null));
        } else if (pct >= 0) {
            r.good.add(new Item(String.format(Locale.US, "Right now the battery is at %d%%.", pct),
                    false, null, null));
        }

        if (h == BatteryManager.BATTERY_HEALTH_DEAD
                || h == BatteryManager.BATTERY_HEALTH_OVERHEAT
                || h == BatteryManager.BATTERY_HEALTH_OVER_VOLTAGE
                || h == BatteryManager.BATTERY_HEALTH_UNSPECIFIED_FAILURE) {
            r.attention.add(new Item("The battery is reporting a hardware fault ("
                    + HwKit.healthName(h) + "). This is not caused by an app - have the battery checked or replaced.",
                    true, null, null));
            penalty += 25;
        } else {
            r.good.add(new Item("The battery hardware reports healthy"
                    + (cyc > 0 ? " (" + cyc + " charge cycles so far)" : "") + ".", false, null, null));
        }

        if (tKnown && t >= 43f) {
            r.attention.add(new Item(String.format(Locale.US,
                    "The battery is very hot (%.1f%s) even while the phone sits idle. Stop charging, take the case off, "
                            + "let it cool. If this repeats, the battery needs checking.", t, HwKit.DEG),
                    true, null, null));
            penalty += 20;
        } else if (tKnown && t >= 38f) {
            r.attention.add(new Item(String.format(Locale.US,
                    "The battery is running warm (%.1f%s) with no apps in use. Keep an eye on it; avoid charging "
                            + "under a blanket or in the sun.", t, HwKit.DEG),
                    true, null, null));
            penalty += 8;
        }

        if (cyc > 700) {
            r.attention.add(new Item("The battery has done " + cyc + " charge cycles - a lot of work done. "
                    + "Expect shorter time per charge than when it was new; replacement is optional, not urgent.",
                    true, null, null));
            penalty += 8;
        }

        // ---------- CPU cooling test ----------
        if (HwStore.has(c, HwStore.THROTTLE)) {
            float drop = HwStore.getNum(c, HwStore.N_THR_DROP, -1);
            float btemp = HwStore.getNum(c, HwStore.N_THR_BTEMP, -1);
            if (drop >= 30f) {
                r.attention.add(new Item(String.format(Locale.US,
                        "When working hard, the phone slows down a lot (loses about %.0f%% of its speed). "
                                + "Cooling is struggling: try a thinner case, keep it out of direct sun, and clean dust "
                                + "from the charging port and speaker grills. If it stays this bad, the cooling hardware "
                                + "may need service.", drop),
                        true, "RE-RUN COOLING TEST", CpuStressActivity.class));
                penalty += 18;
            } else if (drop >= 15f) {
                r.good.add(new Item(String.format(Locale.US,
                        "Under heavy use the phone warms up and slows down a little (about %.0f%% after minutes of "
                                + "full power) - normal for slim phones.", drop),
                        false, null, null));
            } else if (drop >= 0f) {
                r.good.add(new Item(String.format(Locale.US,
                        "Under heavy use the phone stays fast (keeps about %.0f%% of its top speed) - the cooling "
                                + "system works well.", 100f - drop),
                        false, null, null));
            }
            if (btemp >= 41f) {
                r.attention.add(new Item(String.format(Locale.US,
                        "During the heavy test the battery reached %.1f%s. Fine once in a while - just avoid heavy "
                                + "gaming while charging.", btemp, HwKit.DEG),
                        true, null, null));
                penalty += 5;
            }
        }

        // ---------- idle battery drain ----------
        if (HwStore.has(c, HwStore.IDLE)) {
            float ma = HwStore.getNum(c, HwStore.N_IDLE_MA, -1);
            if (ma > 500f) {
                r.attention.add(new Item("Something is draining the battery even when the phone is not being used "
                        + "(a lot per hour). A misbehaving app is the usual cause.",
                        true, "FIND THE APP (BATTERY TEST)", IdleDrainActivity.class));
                penalty += 20;
            } else if (ma > 300f) {
                r.attention.add(new Item("Battery drain while idle is higher than it should be - worth finding out "
                        + "which app is active in the background.",
                        true, "FIND THE APP (BATTERY TEST)", IdleDrainActivity.class));
                penalty += 10;
            } else if (ma > 0f) {
                r.good.add(new Item("When you are not using it, the phone barely drains - nothing is secretly "
                        + "eating the battery.", false, null, null));
            }
        }

        // ---------- charging ----------
        if (HwStore.has(c, HwStore.CHARGING)) {
            float ma = HwStore.getNum(c, HwStore.N_CHG_MA, -1);
            float trise = HwStore.getNum(c, HwStore.N_CHG_TRISE, -1);
            String chgText = HwStore.get(c, HwStore.CHARGING);
            if (ma > 0f && ma < 500f) {
                r.attention.add(new Item("Charging is very slow - the charger or cable can barely keep up. "
                        + "Cables wear out far more often than chargers: try a different cable first, then a different plug.",
                        true, "RE-TEST CHARGER", ChargingTestActivity.class));
                penalty += 15;
            } else if (ma >= 500f) {
                r.good.add(new Item(ma >= 1500f
                        ? "Fast charging is working properly."
                        : "Charging works at a normal, healthy speed.",
                        false, null, null));
            }
            if (chgText != null && chgText.contains("DISCHARGING while plugged")) {
                r.attention.add(new Item("The phone lost charge while plugged in - the charger could not keep up. "
                        + "Use the original charger and avoid heavy use while charging.",
                        true, "RE-TEST CHARGER", ChargingTestActivity.class));
                penalty += 12;
            }
            if (trise >= 8f) {
                r.attention.add(new Item(String.format(Locale.US,
                        "The battery heats up a lot while charging (+%.1f%s). Try another charger and take the case "
                                + "off while charging; if it repeats, have the battery checked.", trise, HwKit.DEG),
                        true, "RE-TEST CHARGER", ChargingTestActivity.class));
                penalty += 12;
            }
        }

        // ---------- screen & touch ----------
        if (HwStore.has(c, HwStore.SCREEN)) {
            String scr = HwStore.get(c, HwStore.SCREEN);
            float cov = HwStore.getNum(c, HwStore.N_COV, -1);
            if (cov >= 0f && cov < 99.5f) {
                r.attention.add(new Item(String.format(Locale.US,
                        "Some parts of the touchscreen do not respond (%.0f%% of the test grid). A worn screen "
                                + "protector or tight case edge often causes this - remove them and re-test before "
                                + "assuming a repair.", cov),
                        true, "RE-TEST SCREEN", ScreenTestActivity.class));
                penalty += 15;
            }
            if (scr != null && scr.contains("FAIL")) {
                r.attention.add(new Item("The screen shows dead pixels (tiny spots that stay dark or stuck). "
                        + "They do not spread on their own, but the screen would need replacement to fix.",
                        true, "RE-TEST SCREEN", ScreenTestActivity.class));
                penalty += 8;
            }
            if (cov >= 99.5f && (scr == null || !scr.contains("FAIL"))) {
                r.good.add(new Item("The whole touchscreen responds and there are no dead pixels.", false, null, null));
            }
        }

        // ---------- quick parts ----------
        String[][] parts = {
                {HwStore.VIBRATE, "Vibration"},
                {HwStore.TORCH,   "Flashlight"},
                {HwStore.TONE,    "Sound and speaker"},
                {HwStore.SENSORS, "Motion sensors"},
                {HwStore.NFC,     "NFC"},
        };
        for (String[] p : parts) {
            String v = HwStore.get(c, p[0]);
            if (v == null) continue;
            if (v.contains("FAIL")) {
                r.attention.add(new Item(p[1] + " did not work during the test. Re-test it; if it still fails, "
                        + "that part likely needs repair.", true, "QUICK RE-TESTS", QuickTestsActivity.class));
                penalty += 6;
            } else if (v.contains("PASS") || v.contains("OK")) {
                r.good.add(new Item(p[1] + " works fine.", false, null, null));
            }
        }
        int sensors = Math.round(HwStore.getNum(c, HwStore.N_SENSORS, -1));
        if (sensors > 0) {
            r.good.add(new Item("All " + sensors + " motion and position sensors are present and responding.",
                    false, null, null));
        }

        // ---------- signal / radiation ----------
        String rad = HwStore.getStr(c, HwStore.N_RAD);
        if (HwStore.has(c, HwStore.SIGNAL)) {
            if ("HIGH".equals(rad)) {
                r.attention.add(new Item("Network signal is very weak where you tested. The phone transmits near "
                        + "maximum power there - expect faster battery drain, extra warmth and possible dropped calls. "
                        + "Use Wi-Fi calling, or move closer to a window.", true,
                        "RE-CHECK SIGNAL", SignalActivity.class));
                penalty += 10;
            } else if ("ELEVATED".equals(rad)) {
                r.attention.add(new Item("Network signal is below average where you tested - the phone works a bit "
                        + "harder than it should. Wi-Fi calling helps in these spots.", true,
                        "RE-CHECK SIGNAL", SignalActivity.class));
                penalty += 5;
            } else {
                r.good.add(new Item("Network signal is good - calls and mobile data work reliably without extra "
                        + "battery drain.", false, null, null));
            }
        }

        // ---------- security audit tie-in (one-stop) ----------
        float secCrit = HwStore.getNum(c, "n_sec_crit", -1);
        float secHigh = HwStore.getNum(c, "n_sec_high", -1);
        if (secCrit > 0) {
            r.attention.add(new Item(String.format(Locale.US,
                    "The security audit found %d app(s) with serious risk signs. Open the security audit and use "
                            + "FIX ISSUES to review them.", Math.round(secCrit)),
                    true, "OPEN SECURITY AUDIT", com.msk.deviceaudit.MainActivity.class));
            penalty += Math.min(30, 15 * Math.round(secCrit));
        }
        if (secHigh > 0) {
            r.attention.add(new Item(String.format(Locale.US,
                    "%d app(s) carry high-risk warnings (dangerous permissions or bad reputation). Review them in "
                            + "FIX ISSUES.", Math.round(secHigh)),
                    true, "OPEN SECURITY AUDIT", com.msk.deviceaudit.MainActivity.class));
            penalty += Math.min(15, 6 * Math.round(secHigh));
        }
        if (secCrit < 0 && secHigh < 0) {
            r.attention.add(new Item("You have not run the security audit yet - it checks installed apps for "
                            + "spyware and risky permissions.", true,
                    "OPEN SECURITY AUDIT", com.msk.deviceaudit.MainActivity.class));
            penalty += 3;
        }

        // ---------- grade ----------
        r.score = Math.max(5, Math.min(100, 100 - penalty));
        if (r.score >= 90) {
            r.grade = "HEALTHY";
            r.gradeColor = 0xFF5AC26A;
            r.headline = "Good news: everything we tested looks healthy. Your phone is in solid shape - "
                    + "nothing needs fixing right now.";
        } else if (r.score >= 75) {
            r.grade = "MOSTLY HEALTHY";
            r.gradeColor = 0xFFB9CE6B;
            r.headline = "Your phone works well overall. There " + (r.attention.size() == 1
                    ? "is one thing" : "are a few small things")
                    + " worth tidying up - none of them is urgent.";
        } else if (r.score >= 55) {
            r.grade = "NEEDS ATTENTION";
            r.gradeColor = 0xFFFFB74D;
            r.headline = "Your phone works, but " + r.attention.size()
                    + " thing(s) deserve attention. Start with number 1 below - each item has a button to help.";
        } else {
            r.grade = "PROBLEMS FOUND";
            r.gradeColor = 0xFFEF5350;
            r.headline = "Several checks did not pass. Your phone still works, but it will feel better and last "
                    + "longer once these are fixed - start with number 1 below.";
        }

        // headline detail: lead with the worst item's first sentence
        if (!r.attention.isEmpty()) {
            String first = r.attention.get(0).text;
            int cut = first.indexOf(". ");
            if (cut > 0) first = first.substring(0, cut + 1);
            r.headline = r.headline + " Most important: " + first;
        }
        return r;
    }

    /** small helper for README-grade dates in reports */
    public static String dateLine() {
        return new java.text.SimpleDateFormat("yyyy-MM-dd", Locale.US)
                .format(Calendar.getInstance().getTime());
    }
}
