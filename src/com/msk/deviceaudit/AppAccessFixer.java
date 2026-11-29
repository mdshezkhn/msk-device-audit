package com.msk.deviceaudit;

import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.CompoundButton;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * v1.6.1 "Fix issues" v2.
 * What changed vs v1.5.0 (user feedback 2026-11-29):
 *  1) Apps are grouped BY TYPE (Finance/Banking, Social & Chat, Games...) and each app
 *     shows exactly WHAT IT CAN ACCESS right now (Camera / Mic / SMS / Location chips).
 *  2) Tapping a chip opens the EXACT system toggle for that permission of that app
 *     (Android 11+ deep link) - one tap from list to the switch.
 *  3) Tick-boxes + one button: opens each selected app's settings page in sequence;
 *     BACK from one app automatically opens the next (guided queue).
 *  4) One-tap UNINSTALL per app.
 * Honest limit (Android security design): a normal app CANNOT silently revoke another
 * app's permissions - this UI is simply the fastest possible route to every toggle.
 */
final class AppAccessFixer {

    private AppAccessFixer() {
    }

    /** permission suffix -> human chip label. Order = display order. */
    private static final String[][] CHIP_PERMS = {
            {"CAMERA", "Camera"},
            {"RECORD_AUDIO", "Microphone"},
            {"ACCESS_FINE_LOCATION", "Precise location"},
            {"ACCESS_COARSE_LOCATION", "Approx location"},
            {"ACCESS_BACKGROUND_LOCATION", "Background location"},
            {"READ_SMS", "Read SMS"},
            {"RECEIVE_SMS", "Get SMS"},
            {"SEND_SMS", "Send SMS"},
            {"READ_CONTACTS", "Contacts"},
            {"READ_CALL_LOG", "Call log"},
            {"CALL_PHONE", "Dial calls"},
            {"ANSWER_PHONE_CALLS", "Answer calls"},
            {"READ_PHONE_STATE", "Phone status"},
            {"READ_EXTERNAL_STORAGE", "Read files"},
            {"WRITE_EXTERNAL_STORAGE", "Write files"},
            {"MANAGE_EXTERNAL_STORAGE", "All files"},
            {"READ_MEDIA_IMAGES", "Photos"},
            {"READ_MEDIA_VIDEO", "Videos"},
            {"READ_MEDIA_AUDIO", "Music files"},
            {"READ_CALENDAR", "Calendar"},
            {"BODY_SENSORS", "Body sensors"},
            {"ACTIVITY_RECOGNITION", "Activity recognition"},
            {"BLUETOOTH_SCAN", "Nearby scan"},
            {"BLUETOOTH_CONNECT", "Nearby connect"},
            {"POST_NOTIFICATIONS", "Notifications"},
            {"QUERY_ALL_PACKAGES", "Sees all your apps"},
            {"REQUEST_INSTALL_PACKAGES", "Can install APKs"},
            {"BIND_ACCESSIBILITY_SERVICE", "Reads screen (accessibility)"},
            {"BIND_DEVICE_ADMIN", "Device-admin capable"},
    };

    /** keyword (matched in pkg+label) -> category, checked in order. */
    private static final String[][] CAT_KEYS = {
            {"bank", "Finance / Banking"},
            {"pay", "Finance / Banking"},
            {"wallet", "Finance / Banking"},
            {"invest", "Finance / Banking"},
            {"loan", "Finance / Banking"},
            {"credit", "Finance / Banking"},
            {"insurance", "Finance / Banking"},
            {"fin", "Finance / Banking"},
            {"whatsapp", "Social & Chat"},
            {"instagram", "Social & Chat"},
            {"facebook", "Social & Chat"},
            {"messenger", "Social & Chat"},
            {"tiktok", "Social & Chat"},
            {"snapchat", "Social & Chat"},
            {"telegram", "Social & Chat"},
            {"wechat", "Social & Chat"},
            {"twitter", "Social & Chat"},
            {"discord", "Social & Chat"},
            {"reddit", "Social & Chat"},
            {"linkedin", "Social & Chat"},
            {"viber", "Social & Chat"},
            {"imo", "Social & Chat"},
            {"chat", "Social & Chat"},
            {"shop", "Shopping"},
            {"store", "Shopping"},
            {"amazon", "Shopping"},
            {"aliexpress", "Shopping"},
            {"daraz", "Shopping"},
            {"game", "Games"},
            {"youtube", "Video & Music"},
            {"netflix", "Video & Music"},
            {"music", "Video & Music"},
            {"spotify", "Video & Music"},
            {"video", "Video & Music"},
            {"player", "Video & Music"},
            {"photo", "Photos"},
            {"camera", "Photos"},
            {"gallery", "Photos"},
            {"news", "News & Magazines"},
            {"maps", "Maps & Travel"},
            {"ride", "Maps & Travel"},
            {"flight", "Maps & Travel"},
            {"hotel", "Maps & Travel"},
            {"vpn", "Tools & Utilities"},
            {"cleaner", "Tools & Utilities"},
            {"scanner", "Tools & Utilities"},
            {"launcher", "Tools & Utilities"},
            {"file", "Tools & Utilities"},
            {"keyboard", "Tools & Utilities"},
            {"weather", "Tools & Utilities"},
    };

    private static final int BG = -16118510;
    private static final int CARD = -15328218;
    private static final int TXT = -2103311;
    private static final int MUT = -14998478;

    private static int dp(MainActivity act, int v) {
        return Math.round(act.getResources().getDisplayMetrics().density * v);
    }

    private static int sevRank(String sev) {
        if ("CRITICAL".equals(sev)) return 0;
        if ("HIGH".equals(sev)) return 1;
        if ("MEDIUM".equals(sev)) return 2;
        if ("SUSPICIOUS".equals(sev)) return 3;
        return 4;
    }

    private static String chipLabel(String perm) {
        for (String[] pc : CHIP_PERMS) {
            if (perm.endsWith("." + pc[0])) return pc[1];
        }
        return null;
    }

    /** granted (or install-time declared) sensitive permissions of a package -> chip labels */
    private static List<String> accessChips(MainActivity act, MainActivity.Engine.App app) {
        PackageManager pm = act.getPackageManager();
        List<String> out = new ArrayList();
        if (app == null || app.reqPerms == null) return out;
        for (String p : app.reqPerms) {
            String lbl = chipLabel(p);
            if (lbl == null) continue;
            try {
                if (pm.checkPermission(p, app.pkg) == PackageManager.PERMISSION_GRANTED) out.add(lbl);
            } catch (Throwable ignored) {
            }
        }
        return out;
    }

    private static String safe(String s) {
        return s == null ? "" : s;
    }

    /** full category resolution (needs context for ApplicationInfo.category) */
    private static String catOf(Context c, MainActivity.Engine.App app) {
        if (app == null) return "Other user apps";
        if (app.system) return "System apps";
        try {
            ApplicationInfo ai = c.getPackageManager().getApplicationInfo(app.pkg, 0);
            if (ai != null && ai.category != ApplicationInfo.CATEGORY_UNDEFINED) {
                switch (ai.category) {
                    case ApplicationInfo.CATEGORY_GAME: return "Games";
                    case ApplicationInfo.CATEGORY_AUDIO: return "Video & Music";
                    case ApplicationInfo.CATEGORY_VIDEO: return "Video & Music";
                    case ApplicationInfo.CATEGORY_IMAGE: return "Photos";
                    case ApplicationInfo.CATEGORY_SOCIAL: return "Social & Chat";
                    case ApplicationInfo.CATEGORY_NEWS: return "News & Magazines";
                    case ApplicationInfo.CATEGORY_MAPS: return "Maps & Travel";
                    case ApplicationInfo.CATEGORY_PRODUCTIVITY: return "Productivity";
                    default: break;
                }
            }
        } catch (Throwable ignored) {
        }
        String hay = (safe(app.pkg) + " " + safe(app.label)).toLowerCase(java.util.Locale.US);
        for (String[] ck : CAT_KEYS) {
            if (hay.contains(ck[0])) return ck[1];
        }
        return "Other user apps";
    }

    private static final String[] CAT_ORDER = {
            "Finance / Banking", "Social & Chat", "Shopping", "Games", "Video & Music",
            "Photos", "News & Magazines", "Maps & Travel", "Productivity",
            "Tools & Utilities", "Other user apps", "System apps"
    };

    private static TextView txt(MainActivity act, String s, float size, int color, boolean bold) {
        TextView t = new TextView(act);
        t.setText(s);
        t.setTextColor(color);
        t.setTextSize(size);
        if (bold) t.setTypeface(null, Typeface.BOLD);
        return t;
    }

    private static Button btn(MainActivity act, String label) {
        Button b = new Button(act);
        b.setText(label);
        b.setTextSize(12.0f);
        return b;
    }

    private static TextView chip(MainActivity act, final String pkg, final String perm, String label) {
        final TextView t = new TextView(act);
        t.setText(label);
        t.setTextSize(11.5f);
        t.setTextColor(-1);
        GradientDrawable g = new GradientDrawable();
        g.setColor(-13948226);
        g.setCornerRadius(dp(act, 8));
        t.setBackgroundDrawable(g);
        t.setPadding(dp(act, 8), dp(act, 3), dp(act, 8), dp(act, 3));
        t.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                openPermToggle(act, pkg, perm);
            }
        });
        return t;
    }

    /** opens the exact system toggle for one permission of one app (Android 11+), falls back to app page */
    private static void openPermToggle(final MainActivity act, String pkg, String perm) {
        try {
            Intent i = new Intent("android.settings.MANAGE_APP_PERMISSION");
            i.putExtra("android.intent.extra.PACKAGE_NAME", pkg);
            i.putExtra("android.permission.extra.PERMISSION_NAME", perm);
            i.addFlags(268435456);
            act.startActivity(i);
        } catch (Throwable t) {
            try {
                act.startActivity(new Intent("android.settings.APPLICATION_DETAILS_SETTINGS", Uri.parse("package:" + pkg)));
            } catch (Throwable ignored) {
            }
        }
    }

    private static MainActivity.Engine.Finding finding(String type, String pkg) {
        MainActivity.Engine.Finding f = new MainActivity.Engine.Finding("HIGH", "manual fix", pkg, "manual fix", "Confirm in the system screen that just opened.");
        f.actType = type;
        f.actPkg = pkg;
        return f;
    }

    static void show(final MainActivity act) {
        MainActivity.Engine e = MainActivity.lastEngine;
        if (e == null) {
            Toast.makeText(act, "Run the audit first", Toast.LENGTH_SHORT).show();
            return;
        }
        final PackageManager pm = act.getPackageManager();
        final Map<String, MainActivity.Engine.App> byPkg = new LinkedHashMap();
        if (e.lastApps != null) {
            for (MainActivity.Engine.App a : e.lastApps) byPkg.put(a.pkg, a);
        }

        // ---- flagged apps (from findings with a package action) ----
        final List<String> flagged = new ArrayList();
        final Map<String, String> sevOf = new LinkedHashMap();
        final Map<String, String> evOf = new LinkedHashMap();
        for (MainActivity.Engine.Finding f : e.findings) {
            if (f.actPkg == null) continue;
            if (!sevOf.containsKey(f.actPkg)) {
                flagged.add(f.actPkg);
                sevOf.put(f.actPkg, f.sev);
                evOf.put(f.actPkg, f.evidence == null ? "" : f.evidence);
            } else if (sevRank(f.sev) < sevRank(sevOf.get(f.actPkg))) {
                sevOf.put(f.actPkg, f.sev);
                evOf.put(f.actPkg, f.evidence == null ? "" : f.evidence);
            }
        }

        // ---- all user apps grouped by category ----
        final Map<String, List<MainActivity.Engine.App>> cats = new LinkedHashMap();
        for (String cn : CAT_ORDER) cats.put(cn, new ArrayList<MainActivity.Engine.App>());
        if (e.lastApps != null) {
            for (MainActivity.Engine.App a : e.lastApps) {
                if (a.system) continue;
                cats.get(catOf(act, a)).add(a);
            }
        }

        // ---- UI ----
        final int d8 = dp(act, 8);
        final int d4 = dp(act, 4);
        ScrollView sv = new ScrollView(act);
        LinearLayout root = new LinearLayout(act);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(d8, d8, d8, d8);
        root.setBackgroundColor(BG);
        sv.addView(root);

        root.addView(txt(act, "HOW TO FIX: tick apps below, tap the bottom button - each app's settings page opens one after another (BACK = next app). Or tap a permission chip to jump to that exact switch. Uninstall = one tap.", 12.5f, -6519090, false));
        root.addView(txt(act, " ", 4f, MUT, false));

        // section 1: flagged
        root.addView(txt(act, "1 \u00b7 FLAGGED BY THE AUDIT (" + flagged.size() + " apps)", 14f, -1, true));
        final Set<String> checked = new HashSet();
        final List<CheckBox> boxes = new ArrayList();
        List<String> fl = new ArrayList(flagged);
        Collections.sort(fl, new Comparator<String>() {
            @Override
            public int compare(String a, String b) {
                return sevRank(sevOf.get(a)) - sevRank(sevOf.get(b));
            }
        });
        for (final String pkg : fl) {
            MainActivity.Engine.App app = byPkg.get(pkg);
            String label = app != null && app.label != null ? app.label : pkg;
            List<String> chips = accessChips(act, app);

            LinearLayout card = new LinearLayout(act);
            card.setOrientation(LinearLayout.VERTICAL);
            int p = d4 + d4;
            card.setPadding(p, p, p, p);
            card.setBackgroundColor(CARD);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
            lp.setMargins(0, d4, 0, d4);
            card.setLayoutParams(lp);

            LinearLayout head = new LinearLayout(act);
            head.setOrientation(LinearLayout.HORIZONTAL);
            head.setGravity(Gravity.CENTER_VERTICAL);
            CheckBox cb = new CheckBox(act);
            cb.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
                @Override
                public void onCheckedChanged(CompoundButton b, boolean on) {
                    if (on) checked.add(pkg); else checked.remove(pkg);
                }
            });
            boxes.add(cb);
            head.addView(cb);
            TextView name = txt(act, label + "   [" + sevOf.get(pkg) + "]", 14f, -1, true);
            head.addView(name);
            card.addView(head);

            TextView cat = txt(act, categoryLabel(act, app) + " \u00b7 " + pkg, 11f, MUT, false);
            cat.setPadding(dp(act, 34), 0, 0, 0);
            card.addView(cat);

            LinearLayout chipRow = new LinearLayout(act);
            chipRow.setOrientation(LinearLayout.HORIZONTAL);
            chipRow.setPadding(dp(act, 34), d4, 0, 0);
            if (chips.isEmpty()) {
                chipRow.addView(txt(act, "no sensitive access granted right now", 11.5f, -11119082, false));
            } else {
                for (final String cl : chips) {
                    String full = fullPerm(cl);
                    chipRow.addView(chip(act, pkg, full, cl + " \u25b8"));
                    chipRow.addView(txt(act, " ", 11f, MUT, false));
                }
                chipRow.addView(txt(act, "  (tap a chip = open its switch)", 10.5f, MUT, false));
            }
            card.addView(chipRow);

            String ev = evOf.get(pkg);
            if (ev != null && ev.length() > 0) {
                TextView evv = txt(act, ev, 11f, MUT, false);
                evv.setPadding(dp(act, 34), d4, 0, 0);
                card.addView(evv);
            }

            LinearLayout row = new LinearLayout(act);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setPadding(dp(act, 34), d4, 0, 0);
            Button bPerms = btn(act, "PERMISSIONS");
            bPerms.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    try {
                        act.runAction(finding("details", pkg));
                    } catch (Exception ignored) {
                    }
                }
            });
            row.addView(bPerms);
            Button bUn = btn(act, "UNINSTALL");
            bUn.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    try {
                        act.runAction(finding("uninstall", pkg));
                    } catch (Exception ignored) {
                    }
                }
            });
            row.addView(bUn);
            card.addView(row);
            root.addView(card);
        }
        if (flagged.isEmpty()) {
            root.addView(txt(act, "Nothing app-specific was flagged. Check the report for device-level advice.", 12f, MUT, false));
        }

        root.addView(txt(act, " ", 4f, MUT, false));
        root.addView(txt(act, "2 \u00b7 ALL YOUR APPS BY TYPE (what each can access NOW \u00b7 tap chip = its switch)", 14f, -1, true));
        for (String cn : CAT_ORDER) {
            List<MainActivity.Engine.App> list = cats.get(cn);
            if (list.isEmpty()) continue;
            Collections.sort(list, new Comparator<MainActivity.Engine.App>() {
                @Override
                public int compare(MainActivity.Engine.App a, MainActivity.Engine.App b) {
                    return safe(a.label).compareToIgnoreCase(safe(b.label));
                }
            });
            root.addView(txt(act, cn + " (" + list.size() + ")", 13f, -3355444, true));
            for (final MainActivity.Engine.App a : list) {
                LinearLayout row2 = new LinearLayout(act);
                row2.setOrientation(LinearLayout.VERTICAL);
                row2.setPadding(dp(act, 10), d4, 0, d4);
                List<String> chips = accessChips(act, a);
                StringBuilder sb = new StringBuilder(safe(a.label).length() == 0 ? a.pkg : a.label);
                sb.append("  \u2014  ");
                if (chips.isEmpty()) sb.append("nothing sensitive");
                else {
                    for (int i = 0; i < chips.size(); i++) {
                        if (i > 0) sb.append(" \u00b7 ");
                        sb.append(chips.get(i));
                    }
                }
                row2.addView(txt(act, sb.toString(), 12f, TXT, false));
                if (!chips.isEmpty()) {
                    LinearLayout cr = new LinearLayout(act);
                    cr.setOrientation(LinearLayout.HORIZONTAL);
                    for (final String cl : chips) {
                        cr.addView(chip(act, a.pkg, fullPerm(cl), cl + " \u25b8"));
                        cr.addView(txt(act, " ", 11f, MUT, false));
                    }
                    row2.addView(cr);
                }
                root.addView(row2);
            }
        }

        LinearLayout outer = new LinearLayout(act);
        outer.setOrientation(LinearLayout.VERTICAL);
        outer.addView(sv);
        final Button fixSel = btn(act, "OPEN PERMISSIONS FOR CHECKED (0)");
        fixSel.setTextSize(14f);
        fixSel.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                List<String> sel = new ArrayList();
                for (String pkg : flagged) if (checked.contains(pkg)) sel.add(pkg);
                if (sel.isEmpty()) {
                    Toast.makeText(act, "Tick at least one app above", Toast.LENGTH_SHORT).show();
                    return;
                }
                act.startFixQueue(sel);
            }
        });
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(-1, -2);
        blp.setMargins(d8, d4, d8, d8);
        fixSel.setLayoutParams(blp);
        outer.addView(fixSel);

        new AlertDialog.Builder(act)
                .setTitle("Fix issues \u2014 app access")
                .setView(outer)
                .setPositiveButton("Close", null)
                .show();
    }

    private static String categoryLabel(MainActivity act, MainActivity.Engine.App app) {
        return catOf(act, app);
    }

    /** chip label -> full permission string (best effort; used for the deep link) */
    private static String fullPerm(String label) {
        for (String[] pc : CHIP_PERMS) {
            if (pc[1].equals(label)) return "android.permission." + pc[0];
        }
        return "android.permission.CAMERA";
    }
}
