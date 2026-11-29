package com.msk.deviceaudit;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.AppOpsManager;
import android.app.admin.DevicePolicyManager;
import android.app.usage.UsageEvents;
import android.app.usage.UsageStats;
import android.app.usage.UsageStatsManager;
import android.content.ComponentName;
import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Context;
import android.widget.CheckBox;
import android.widget.EditText;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.content.pm.Signature;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.pdf.PdfDocument;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.Uri;
import android.os.BatteryManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.os.Process;
import android.provider.MediaStore;
import android.provider.Settings;
import android.provider.Telephony;
import android.telecom.TelecomManager;
import android.view.View;
import android.webkit.WebView;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TimeZone;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/* loaded from: classes.dex */
public class MainActivity extends Activity {
    private static final String AUTHORITY = "com.msk.deviceaudit.files";
    private static final SimpleDateFormat TS = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US);
    static String VER = "1.5.0";
    static Engine lastEngine;
    private Button agreeBtn;
    private Button fixBtn;
    private Button vtBtn;
    private Button pdfBtn;
    private Button runBtn;
    private Button shareBtn;
    private TextView status;
    private Button usageBtn;
    private Button hwBtn;
    private WebView web;
    private String lastReportHtml = null;
    private File lastReportFile = null;
    private File lastJsonFile = null;
    private final Handler ui = new Handler(Looper.getMainLooper());

    static class Engine {
        static final Set<String> BROWSER_INSTALLERS;
        static final Set<String> DANGEROUS_PERMS;
        static final String[] ROOT_BINARY_PATHS;
        static final Set<String> ROOT_PACKAGES;
        static final Set<String> SECURITY_PACKAGES;
        static final Set<String> STORES;
        static final Set<String> SYSTEM_UPDATE_PACKAGES;
        static final Set<String> THIRD_PARTY_STORE_INSTALLERS;
        Context ctx;
        PackageManager pm;
        Progress prog;
        int findingCount = 0;
        List<Finding> findings = new ArrayList();
        List<String[]> sideList = new ArrayList();
        List<String> auditTrail = new ArrayList();
        List<App> lastApps = null;

        static class App {
            String codePath;
            boolean debuggable;
            boolean enabled;
            long firstInstall;
            int flags;
            String installer;
            String label;
            long lastUpdate;
            boolean launchable;
            String pkg;
            boolean system;
            int targetSdk;
            int uid;
            boolean updatedSystem;
            String ver;
            List<String> reqPerms = new ArrayList();
            List<String> certSha1 = new ArrayList();
            String certNote = "";
            String sha256 = null;
            long apkSize = 0;
            String md5 = null;
            String verdict = null;
            String verdictRatio = "";
            String signals = "";
            int dangerCount = 0;
            int vtMal = -1;
            int vtTotal = -1;
            String vtLabel = null;
            String vtErr = null;

            App() {
            }
        }

        static class Finding {
            String actPkg;
            String actType;
            boolean acted = false;
            String action;
            String evidence;
            String label;
            String sev;
            String why;

            Finding(String str, String str2, String str3, String str4, String str5) {
                this.sev = str;
                this.label = str2;
                this.evidence = str3;
                this.why = str4;
                this.action = str5;
            }
        }

        static class Ioc {
            List<String> aliases = new ArrayList();
            String name;
            String type;

            Ioc() {
            }
        }

        interface Progress {
            void update(String str);
        }

        static {
            HashSet hashSet = new HashSet();
            STORES = hashSet;
            hashSet.add("com.android.vending");
            hashSet.add("com.sec.android.app.samsungapps");
            ROOT_PACKAGES = new HashSet();
            String[] strArr = {"com.noshufou.android.su", "com.noshufou.android.su.elite", "eu.chainfire.supersu", "com.koushikdutta.superuser", "com.thirdparty.superuser", "com.yellowes.su", "com.koushikdutta.rommanager", "com.koushikdutta.rommanager.license", "com.dimonvideo.luckypatcher", "com.chelpus.lackypatch", "com.ramdroid.appquarantine", "com.ramdroid.appquarantinepro", "com.devadvance.rootcloak", "com.devadvance.rootcloakplus", "de.robv.android.xposed.installer", "com.saurik.substrate", "com.zachspong.temprootremovejb", "com.amphoras.hidemyroot", "com.amphoras.hidemyrootadfree", "com.formyhm.hiderootPremium", "com.formyhm.hideroot", "me.phh.superuser", "eu.chainfire.supersu.pro", "com.kingouser.com", "com.topjohnwu.magisk"};
            for (int i = 0; i < 25; i++) {
                ROOT_PACKAGES.add(strArr[i]);
            }
            SECURITY_PACKAGES = new HashSet();
            String[] strArr2 = {"com.policydm", "com.samsung.android.app.omcagent", "com.samsung.android.securitylogagent", "com.sec.android.soagent"};
            for (int i2 = 0; i2 < 4; i2++) {
                SECURITY_PACKAGES.add(strArr2[i2]);
            }
            SYSTEM_UPDATE_PACKAGES = new HashSet();
            String[] strArr3 = {"com.android.updater", "com.google.android.gms", "com.huawei.android.hwouc", "com.lge.lgdmsclient", "com.motorola.ccc.ota", "com.oneplus.opbackup", "com.oppo.ota", "com.transsion.systemupdate", "com.wssyncmldm"};
            for (int i3 = 0; i3 < 9; i3++) {
                SYSTEM_UPDATE_PACKAGES.add(strArr3[i3]);
            }
            HashSet hashSet2 = new HashSet();
            BROWSER_INSTALLERS = hashSet2;
            hashSet2.add("com.google.android.packageinstaller");
            hashSet2.add("com.android.packageinstaller");
            HashSet hashSet3 = new HashSet();
            THIRD_PARTY_STORE_INSTALLERS = hashSet3;
            hashSet3.add("com.aurora.store");
            hashSet3.add("org.fdroid.fdroid");
            DANGEROUS_PERMS = new HashSet();
            String[] strArr4 = {"android.permission.ACCESS_COARSE_LOCATION", "android.permission.ACCESS_FINE_LOCATION", "android.permission.AUTHENTICATE_ACCOUNTS", "android.permission.CAMERA", "android.permission.DISABLE_KEYGUARD", "android.permission.PROCESS_OUTGOING_CALLS", "android.permission.READ_CALENDAR", "android.permission.READ_CALL_LOG", "android.permission.READ_CONTACTS", "android.permission.READ_PHONE_STATE", "android.permission.READ_SMS", "android.permission.RECEIVE_MMS", "android.permission.RECEIVE_SMS", "android.permission.RECEIVE_WAP_PUSH", "android.permission.RECORD_AUDIO", "android.permission.SEND_SMS", "android.permission.SYSTEM_ALERT_WINDOW", "android.permission.USE_CREDENTIALS", "android.permission.USE_SIP", "com.android.browser.permission.READ_HISTORY_BOOKMARKS"};
            for (int i4 = 0; i4 < 20; i4++) {
                DANGEROUS_PERMS.add(strArr4[i4]);
            }
            ROOT_BINARY_PATHS = new String[]{"/system/bin/su", "/system/xbin/su", "/sbin/su", "/system/sd/xbin/su", "/vendor/bin/su", "/su/bin/su", "/system/bin/failsafe/su", "/system/app/Superuser.apk", "/system/xbin/busybox", "/data/adb/magisk", "/cache/magisk.log", "/data/magisk.log"};
        }

        Engine(Context context) {
            this.ctx = context;
            this.pm = context.getPackageManager();
        }

        static boolean empty(String str) {
            return str == null || str.trim().isEmpty();
        }

        static String extractPkg(String str) {
            if (str == null) {
                return null;
            }
            Matcher matcher = Pattern.compile("[a-z][a-z0-9_]*(?:\\.[a-z0-9_]+)+").matcher(str);
            if (matcher.find()) {
                return matcher.group();
            }
            return null;
        }

        static String hex(byte[] bArr) {
            StringBuilder sb = new StringBuilder();
            for (byte b : bArr) {
                sb.append(String.format("%02x", Byte.valueOf(b)));
            }
            return sb.toString();
        }

        static String join(List<String> list, String str) {
            if (list == null || list.isEmpty()) {
                return "";
            }
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < list.size(); i++) {
                if (i > 0) {
                    sb.append(str);
                }
                sb.append(list.get(i));
            }
            return sb.toString();
        }

        static String safe(String str) {
            return str == null ? "" : str;
        }

        void addFinding(String str, String str2, String str3, String str4, String str5) {
            this.findings.add(new Finding(str, str2, str3, str4, str5));
        }

        /* JADX WARN: Removed duplicated region for block: B:91:0x03f2  */
        /* JADX WARN: Removed duplicated region for block: B:92:0x044f  */
        /*
            Code decompiled incorrectly, please refer to instructions dump.
        */
        String analyseApps(List<App> list, Map<String, Ioc> map, Map<String, Ioc> map2) {
            StringBuilder sb;
            int i;
            Iterator<App> it;
            int i2;
            String string;
            StringBuilder sb2;
            StringBuilder sb3;
            int i3;
            int i4;
            App app;
            StringBuilder sb4;
            int i5;
            String str;
            int i6;
            long j;
            StringBuilder sb5;
            String str2;
            String str3;
            String str4;
            StringBuilder sb6 = null;
            int i7;
            String str5;
            StringBuilder sb7 = new StringBuilder();
            StringBuilder sb8 = new StringBuilder();
            StringBuilder sb9 = new StringBuilder();
            StringBuilder sb10 = new StringBuilder();
            StringBuilder sb11 = new StringBuilder();
            long time = new Date().getTime();
            StringBuilder sb12 = new StringBuilder();
            Iterator<App> it2 = list.iterator();
            int i8 = 0;
            int i9 = 0;
            while (it2.hasNext()) {
                App next = it2.next();
                Ioc ioc = map.get(next.pkg);
                Iterator<String> it3 = next.certSha1.iterator();
                while (true) {
                    if (!it3.hasNext()) {
                        i = i8;
                        it = it2;
                        i2 = 0;
                        string = null;
                        break;
                    }
                    String next2 = it3.next();
                    it = it2;
                    i = i8;
                    Ioc ioc2 = map2.get(next2);
                    if (ioc2 != null) {
                        StringBuilder sb13 = new StringBuilder();
                        sb13.append(ioc2.name);
                        sb13.append(" (cert ");
                        i2 = 0;
                        sb13.append(next2.substring(0, 8));
                        sb13.append("…)");
                        string = sb13.toString();
                        break;
                    }
                    it2 = it;
                    i8 = i;
                }
                boolean z = !next.system;
                if (ioc != null) {
                    String str6 = "CONFIRMED stalkerware indicator: " + ioc.name;
                    String str7 = "installed package " + next.pkg + " matches the Coalition Against Stalkerware list";
                    StringBuilder sb14 = new StringBuilder();
                    sb14.append(ioc.name);
                    sb14.append(" is commercial spyware/stalkerware (");
                    sb14.append(ioc.type);
                    sb14.append(").");
                    if (ioc.aliases.isEmpty()) {
                        str5 = "";
                        i7 = i9;
                    } else {
                        i7 = i9;
                        str5 = " Also known as: " + join(ioc.aliases, ", ") + ".";
                    }
                    sb14.append(str5);
                    sb14.append(" It typically captures location, messages or microphone audio for a remote 'operator' account.");
                    sb2 = sb7;
                    app = next;
                    sb3 = sb12;
                    i4 = i;
                    sb4 = sb11;
                    i3 = 0;
                    i5 = i7;
                    addFinding("CRITICAL", str6, str7, sb14.toString(), "Do NOT open the app. Contain: enable airplane mode, from a CLEAN device change the passwords of the Google/Samsung accounts on this phone, then back up essentials and factory-reset this phone (Settings → General management → Reset). Reconsider who had physical access — stalkerware is almost always installed by someone known.");
                } else {
                    sb2 = sb7;
                    sb3 = sb12;
                    i3 = i2;
                    i4 = i;
                    app = next;
                    sb4 = sb11;
                    i5 = i9;
                    if (string != null) {
                        addFinding("CRITICAL", "CONFIRMED stalkerware signing certificate: " + string, "app " + app.pkg + " is signed with a certificate on the stalkerware indicator list", "The package was renamed/repackaged but it is signed by the same key as a known stalkerware product — a deliberate disguise technique.", "Same containment steps as an exact package match.");
                    }
                }
                if (ROOT_PACKAGES.contains(app.pkg)) {
                    String str8 = app.system ? "MEDIUM" : "HIGH";
                    StringBuilder sb15 = new StringBuilder();
                    sb15.append(app.pkg);
                    sb15.append(app.enabled ? " (enabled)" : " (disabled)");
                    addFinding(str8, "Root-related package installed (MVT list)", sb15.toString(), "Package associated with rooting (Magisk/SuperSU/Xposed/LuckyPatcher…) or root hiding. Root frameworks weaken app sandboxing and are themselves a common vector for hidden surveillance payloads.", "If you did not deliberately root this phone, investigate and remove; check the root-binary paths in section 3.");
                }
                Set<String> set = SECURITY_PACKAGES;
                if ((set.contains(app.pkg) || SYSTEM_UPDATE_PACKAGES.contains(app.pkg)) && !app.enabled) {
                    addFinding("HIGH", (set.contains(app.pkg) ? "Security package disabled" : "System-update package disabled").concat(" (MVT list)"), app.pkg + " is present but DISABLED", "Disabling vendor security/update agents is a known attacker move to keep a device unpatched and block security telemetry. Rare as a user action.", "Settings → Apps → " + app.pkg + " → re-enable, then run a system update check.");
                }
                if (BROWSER_INSTALLERS.contains(app.installer)) {
                    addFinding("MEDIUM", "APK installed via browser/package-installer (MVT list)", app.pkg + " installer=" + app.installer, "This app was sideloaded from a downloaded file (not any app store). Sideloaded apps bypass store review — the most common malware installation route.", "Confirm you personally installed it; otherwise uninstall and reinstall from Play Store.");
                }
                if (z) {
                    Iterator<String> it4 = app.reqPerms.iterator();
                    int i10 = i3;
                    while (it4.hasNext()) {
                        if (DANGEROUS_PERMS.contains(it4.next())) {
                            i10++;
                        }
                    }
                    if (i10 >= 10) {
                        addFinding("SUSPICIOUS", "Excessive dangerous-permission requests (MVT threshold)", app.pkg + " requests " + i10 + " MVT-listed dangerous permissions", "Ten or more dangerous permissions (location, SMS, camera, mic, contacts…) in one app is characteristic of surveillance suites, not normal apps.", "Review whether this app is expected; check its Play Store listing and developer.");
                    }
                }
                if (z && !app.launchable) {
                    sb8.append("<tr><td class='mono'>" + MainActivity.esc(app.pkg) + "</td><td>" + MainActivity.esc(app.label) + "</td><td class='mono'>" + MainActivity.esc(app.installer) + "</td></tr>");
                    i5++;
                }
                boolean zContains = STORES.contains(app.installer);
                if (!z || zContains || app.updatedSystem) {
                    str = "</td><td class='mono'>";
                } else {
                    this.sideList.add(new String[]{app.pkg, app.label});
                    StringBuilder sb16 = new StringBuilder("<tr><td class='mono'>");
                    sb16.append(MainActivity.esc(app.pkg));
                    sb16.append("</td><td>");
                    sb16.append(MainActivity.esc(app.label));
                    sb16.append("</td><td class='mono'>");
                    sb16.append(MainActivity.esc(app.installer));
                    sb16.append("</td><td>");
                    str = "</td><td class='mono'>";
                    sb16.append(MainActivity.esc(date(app.lastUpdate)));
                    sb16.append("</td></tr>");
                    sb9.append(sb16.toString());
                    i4++;
                }
                if (time - app.lastUpdate < 1209600000 || time - app.firstInstall < 1209600000) {
                    StringBuilder sb17 = new StringBuilder("<tr><td class='mono'>");
                    sb17.append(MainActivity.esc(app.pkg));
                    sb17.append("</td><td>");
                    sb17.append(app.system ? "system" : "user");
                    sb17.append("</td><td>");
                    sb17.append(MainActivity.esc(date(app.firstInstall)));
                    sb17.append("</td><td>");
                    sb17.append(MainActivity.esc(date(app.lastUpdate)));
                    sb17.append("</td></tr>");
                    sb10.append(sb17.toString());
                }
                if (z) {
                    String strPermCombo = permCombo(app);
                    if (strPermCombo != null) {
                        sb5 = sb4;
                        sb5.append("<tr><td class='mono'>" + MainActivity.esc(app.pkg) + "</td><td>");
                        sb5.append(strPermCombo);
                        sb5.append("</td></tr>");
                    } else {
                        sb5 = sb4;
                    }
                    if (app.debuggable) {
                        i6 = i5;
                        str2 = "</td><td>";
                        j = time;
                        str3 = "<tr><td class='mono'>";
                        str4 = "</td></tr>";
                        addFinding("INFORMATIONAL", "Debuggable user app", app.pkg + " has android:debuggable set", "Debuggable apps can be inspected/injected via ADB by anyone with USB access.", "Remove if not a development build you trust.");
                        if (z) {
                            sb6 = sb3;
                        } else {
                            sb6 = sb3;
                            sb6.append(str3 + MainActivity.esc(app.pkg) + str2 + MainActivity.esc(app.label) + str + MainActivity.esc(app.installer) + str2 + MainActivity.esc(date(app.firstInstall)) + str2 + MainActivity.esc(date(app.lastUpdate)) + str2 + app.targetSdk + str4);
                        }
                        i8 = i4;
                        sb11 = sb5;
                        it2 = it;
                        i9 = i6;
                        time = j;
                        sb12 = sb6;
                        sb7 = sb2;
                    } else {
                        i6 = i5;
                        j = time;
                    }
                } else {
                    i6 = i5;
                    j = time;
                    sb5 = sb4;
                }
                str2 = "</td><td>";
                str3 = "<tr><td class='mono'>";
                str4 = "</td></tr>";
                if (z) {
                }
                i8 = i4;
                sb11 = sb5;
                it2 = it;
                i9 = i6;
                time = j;
                sb12 = sb6;
                sb7 = sb2;
            }
            StringBuilder sb18 = sb7;
            StringBuilder sb19 = sb11;
            StringBuilder sb20 = sb12;
            int i11 = i8;
            int i12 = i9;
            if (i12 > 0) {
                addFinding("SUSPICIOUS", i12 + " user app(s) with no launcher icon", "hidden apps: see table (metadata only)", "Legitimate user apps almost always show an icon; hiding from the launcher is a hallmark of stalkerware and trojans.", "Inspect each package below; uninstall anything you cannot account for.");
                sb = sb18;
                sb.append("<h3>User apps with NO launcher icon</h3><table><tr><th>package</th><th>label</th><th>installer</th></tr>");
                sb.append((CharSequence) sb8);
                sb.append("</table>");
            } else {
                sb = sb18;
            }
            if (i11 > 0) {
                addFinding("INFORMATIONAL", i11 + " sideloaded app(s) (not from Play / Galaxy Store)", "see table", "Sideloaded apps bypass store review — the single biggest malware entry route on Android.", "Open each, confirm you installed it deliberately.");
                sb.append("<h3>Sideloaded apps</h3><table><tr><th>package</th><th>label</th><th>installer</th><th>updated</th></tr>");
                sb.append((CharSequence) sb9);
                sb.append("</table>");
            }
            if (sb19.length() > 0) {
                sb.append("<h3>Dangerous permission combinations (user apps)</h3><table><tr><th>package</th><th>combination</th></tr>");
                sb.append((CharSequence) sb19);
                sb.append("</table>");
            }
            if (sb10.length() > 0) {
                sb.append("<h3>Installed / updated in the last 14 days</h3><table><tr><th>package</th><th>type</th><th>first install</th><th>last update</th></tr>");
                sb.append((CharSequence) sb10);
                sb.append("</table>");
            }
            sb.append("<h3>All user-installed apps</h3><table><tr><th>package</th><th>label</th><th>installer</th><th>installed</th><th>updated</th><th>targetSdk</th></tr>");
            sb.append((CharSequence) sb20);
            sb.append("</table>");
            StringBuilder sb21 = new StringBuilder();
            int i13 = 0;
            for (App app2 : list) {
                if (!app2.system && app2.sha256 != null) {
                    i13++;
                    sb21.append(app2.sha256);
                    sb21.append("  ");
                    sb21.append(app2.pkg);
                    sb21.append("\n");
                }
            }
            sb.append("<h3>SHA-256 hash manifest (MVT-style evidence)</h3><p style='font-size:12px;color:#9aa7b4'>");
            sb.append(i13);
            sb.append(" user APKs hashed on-device. This app cannot go online (by design). To complete the MVT evidence flow, paste each hash at <b>virustotal.com → Search</b> from a computer (hash LOOKUP only — nothing is uploaded). The same hashes are in the exported JSON file. Detection ratio &gt; 0 on a non-store app = treat as SUSPICIOUS.</p><pre class='mono' style='white-space:pre-wrap;background:#0b1017;padding:8px;border-radius:4px'>");
            sb.append(MainActivity.esc(sb21.toString().trim()));
            sb.append("</pre>");
            return sb.toString();
        }

        String assistant() {
            try {
                String string = Settings.Secure.getString(this.ctx.getContentResolver(), "assistant");
                return empty(string) ? "(none set)" : string;
            } catch (Exception unused) {
                return "?";
            }
        }

        String batteryAndUsage(List<App> list) {
 try {
            Long l;
            StringBuilder sb = new StringBuilder();
            BatteryManager batteryManager = (BatteryManager) this.ctx.getSystemService("batterymanager");
            char c = 0;
            int i = 2;
            if (batteryManager != null) {
                int intProperty = batteryManager.getIntProperty(4);
                StringBuilder sb2 = new StringBuilder("<table>");
                sb2.append(row("Battery level", intProperty + "%"));
                Intent intentRegisterReceiver = this.ctx.registerReceiver(null, new IntentFilter("android.intent.action.BATTERY_CHANGED"));
                if (intentRegisterReceiver != null) {
                    int intExtra = intentRegisterReceiver.getIntExtra("status", -1);
                    sb2.append(row("Status", intExtra == 2 || intExtra == 5 ? "charging/full" : "discharging"));
                    int intExtra2 = intentRegisterReceiver.getIntExtra("health", -1);
                    String strValueOf = "GOOD";
                    if (intExtra2 != 2) {
                        if (intExtra2 == 3) {
                            strValueOf = "OVERHEAT";
                        } else if (intExtra2 != 2) {
                            strValueOf = String.valueOf(intExtra2);
                        }
                    }
                    sb2.append(row("Battery health (reported)", strValueOf));
                    int intExtra3 = intentRegisterReceiver.getIntExtra("temperature", -1);
                    if (intExtra3 > 0) {
                        sb2.append(row("Temperature", (intExtra3 / 10.0d) + " °C"));
                    }
                    int intExtra4 = intentRegisterReceiver.getIntExtra("voltage", -1);
                    if (intExtra4 > 0) {
                        sb2.append(row("Voltage", (intExtra4 / 1000.0d) + " V"));
                    }
                }
                long longProperty = batteryManager.getLongProperty(2);
                try {
                    Thread.sleep(2000L);
                } catch (InterruptedException unused) {
                }
                long longProperty2 = batteryManager.getLongProperty(2);
                try {
                    Thread.sleep(2000L);
                } catch (InterruptedException unused2) {
                }
                long longProperty3 = ((longProperty + longProperty2) + batteryManager.getLongProperty(2)) / 3;
                long jAbs = Math.abs(longProperty3) / 1000;
                StringBuilder sb3 = new StringBuilder();
                sb3.append(jAbs);
                sb3.append(" mA (");
                sb3.append(Math.abs(longProperty3) > 0 ? "magnitude; sign convention varies by vendor" : "n/a");
                sb3.append(")");
                sb2.append(row("Average current draw (sampled)", sb3.toString()));
                if (jAbs > 700) {
                    addFinding("INFORMATIONAL", "High idle/standby current: ~" + jAbs + " mA", "BatteryManager CURRENT_NOW samples", "Roughly " + (jAbs / 300.0d) + "× a healthy idle draw (<300 mA typical). Consistent high drain with the screen off points at a rogue background app, weak signal, or a worn battery (this model is 5+ years old).", "Check the usage table below, then Settings → Device care → Battery → battery usage graph over 24 h. If no app stands out on a 5-year-old device, suspect battery wear (Samsung service can test capacity).");
                }
                sb2.append("</table>");
                sb.append("<h3>Battery snapshot</h3>");
                sb.append((CharSequence) sb2);
            }
            App app = new App();
            app.pkg = this.ctx.getPackageName();
            app.uid = Process.myUid();
            AppOpsManager appOpsManager = (AppOpsManager) this.ctx.getSystemService("appops");
            if (!(appOpsManager != null && appOpsManager.checkOpNoThrow("android:get_usage_stats", app.uid, app.pkg) == 0)) {
                sb.append("<p class='m' style='padding:8px;border-radius:4px'>Usage Access not granted. Tap <b>USAGE ACCESS</b>, pick <i>Device Audit</i>, allow, then run the audit again — this adds per-app screen-time and background-activity ranking (the best on-device battery-drain clue).</p>");
                return sb.toString();
            }
            UsageStatsManager usageStatsManager = (UsageStatsManager) this.ctx.getSystemService("usagestats");
            if (usageStatsManager == null) {
                return sb.toString();
            }
            long jCurrentTimeMillis = System.currentTimeMillis();
            HashMap map = new HashMap();
            try {
                UsageEvents usageEventsQueryEvents = usageStatsManager.queryEvents(jCurrentTimeMillis - 172800000, jCurrentTimeMillis);
                UsageEvents.Event event = new UsageEvents.Event();
                HashMap map2 = new HashMap();
                while (usageEventsQueryEvents.hasNextEvent()) {
                    usageEventsQueryEvents.getNextEvent(event);
                    String packageName = event.getPackageName();
                    if (packageName != null) {
                        long[] jArr = (long[]) map.get(packageName);
                        if (jArr == null) {
                            long[] jArr2 = new long[i];
                            map.put(packageName, jArr2);
                            jArr = jArr2;
                        }
                        jArr[1] = jArr[1] + 1;
                        int eventType = event.getEventType();
                        if (eventType == 1) {
                            map2.put(packageName, Long.valueOf(event.getTimeStamp()));
                        } else if ((eventType == i || eventType == 23) && (l = (Long) map2.remove(packageName)) != null) {
                            jArr[0] = jArr[0] + Math.max(0L, event.getTimeStamp() - l.longValue());
                        }
                        i = 2;
                    }
                }
                for (Object _e0 : map2.entrySet()) {
                    Map.Entry entry = (Map.Entry) _e0;
                    long[] jArr3 = (long[]) map.get(entry.getKey());
                    if (jArr3 != null) {
                        jArr3[0] = jArr3[c] + Math.max(0L, jCurrentTimeMillis - ((Long) entry.getValue()).longValue());
                    }
                    c = 0;
                }
            } catch (Exception e) {
                sb.append("<p style='color:#f88'>Usage query failed: ");
                sb.append(MainActivity.esc(e.toString()));
                sb.append("</p>");
            }
            ArrayList<Map.Entry<String, long[]>> arrayList = new ArrayList<>(map.entrySet());
            Collections.sort(arrayList, new Comparator<Map.Entry<String, long[]>>() { // from class: com.msk.deviceaudit.MainActivity.Engine.2
                @Override // java.util.Comparator
                public int compare(Map.Entry<String, long[]> entry2, Map.Entry<String, long[]> entry3) {
                    return Long.compare(entry3.getValue()[0], entry2.getValue()[0]);
                }
            });
            Map<String, Long> mapLastUsedMap = lastUsedMap(usageStatsManager, jCurrentTimeMillis);
            sb.append("<h3>Per-app usage — last 48 h (top 20 by screen time)</h3><table><tr><th>package</th><th>screen time</th><th>events</th><th>last used (24h)</th></tr>");
            StringBuilder sb4 = new StringBuilder();
            int i2 = 0;
            for (Map.Entry<String, long[]> entry2 : arrayList) {
                int i3 = i2 + 1;
                if (i2 >= 20) {
                    break;
                }
                String str = (String) entry2.getKey();
                long j = ((long[]) entry2.getValue())[0];
                long j2 = ((long[]) entry2.getValue())[1];
                String strLastUsedStr = lastUsedStr(mapLastUsedMap.get(str));
                sb.append("<tr><td class='mono'>");
                sb.append(MainActivity.esc(str));
                sb.append("</td><td>");
                sb.append(fmtDur(j));
                sb.append("</td><td>");
                sb.append(j2);
                sb.append("</td><td>");
                sb.append(MainActivity.esc(strLastUsedStr));
                sb.append("</td></tr>");
                if (j == 0 && j2 > 400) {
                    if (!isSystemPkg(list, str)) {
                        sb4.append(MainActivity.esc(str));
                        sb4.append(" (");
                        sb4.append(j2);
                        sb4.append(" events, no screen time) ");
                    }
                }
                i2 = i3;
            }
            sb.append("</table>");
            if (sb4.length() > 0) {
                addFinding("SUSPICIOUS", "Heavy background activity without user interaction", sb4.toString(), "These user apps generated large event churn in 48 h with ZERO screen time — classic fingerprint of an app that never sleeps (spyware beaconing, runaway sync, or ad SDK).", "Settings → Apps → (app) → Battery → restrict/remove; re-check after a day.");
            }
            return sb.toString();
        } catch (Throwable t) { return ""; }
}

        String buildJson() throws JSONException {
            try {
                JSONObject jSONObject = new JSONObject();
                jSONObject.put("generated", MainActivity.TS.format(new Date()));
                jSONObject.put("tool", "MSK Device Audit v" + MainActivity.ver());
                jSONObject.put("author", "Mohammed Shehzad (MSK)");
                jSONObject.put("license", "(c) 2026 Mohammed Shehzad - personal & defensive use, no warranty. Attributions: stalkerware indicators (c) Coalition Against Stalkerware (AssoEchap/stalkerware-indicators); heuristics ported from MVT (c) The MVT Authors / Amnesty International (MVT License 1.1); knowledge base Vyber07/cyber-security (Apache-2.0).");
                JSONObject jSONObject2 = new JSONObject();
                jSONObject2.put("model", Build.MANUFACTURER + " " + Build.MODEL);
                jSONObject2.put("device", Build.DEVICE);
                jSONObject2.put("android", Build.VERSION.RELEASE);
                jSONObject2.put("sdk", Build.VERSION.SDK_INT);
                jSONObject2.put("securityPatch", Build.VERSION.SECURITY_PATCH);
                jSONObject2.put("fingerprint", Build.FINGERPRINT);
                jSONObject2.put("buildTags", Build.TAGS);
                jSONObject.put("device", jSONObject2);
                jSONObject.put("intelPack", com.msk.deviceaudit.ThreatIntel.counts());
                jSONObject.put("vtScan", VTClient.key(ctx) != null && VTClient.vtAuto(ctx) ? "opt-in hash lookups" : "disabled");
                JSONArray jSONArray = new JSONArray();
                List<App> list = this.lastApps;
                if (list != null) {
                    for (App app : list) {
                        if (!app.system) {
                            JSONObject jSONObject3 = new JSONObject();
                            jSONObject3.put("package", app.pkg);
                            jSONObject3.put("label", app.label);
                            jSONObject3.put("version", app.ver);
                            jSONObject3.put("installer", app.installer);
                            jSONObject3.put("firstInstall", app.firstInstall);
                            jSONObject3.put("lastUpdate", app.lastUpdate);
                            jSONObject3.put("targetSdk", app.targetSdk);
                            jSONObject3.put("launchable", app.launchable);
                            jSONObject3.put("enabled", app.enabled);
                            if (app.sha256 != null) {
                                jSONObject3.put("apkSha256", app.sha256);
                                jSONObject3.put("apkSize", app.apkSize);
                            } else {
                                jSONObject3.put("apkSha256", JSONObject.NULL);
                            }
                            jSONObject3.put("verdict", app.verdict == null ? JSONObject.NULL : app.verdict);
                            jSONObject3.put("verdictSignals", app.signals == null ? "" : app.signals);
                            if (app.vtTotal >= 0) {
                                jSONObject3.put("vtMalicious", app.vtMal);
                                jSONObject3.put("vtEngines", app.vtTotal);
                                jSONObject3.put("vtLabel", app.vtLabel == null ? JSONObject.NULL : app.vtLabel);
                            }
                            if (app.vtErr != null) jSONObject3.put("vtError", app.vtErr);
                            JSONArray jSONArray2 = new JSONArray();
                            Iterator<String> it = app.certSha1.iterator();
                            while (it.hasNext()) {
                                jSONArray2.put(it.next());
                            }
                            if (app.certSha1.isEmpty()) {
                                jSONObject3.put("certSha1", app.certNote);
                            } else {
                                jSONObject3.put("certSha1", jSONArray2);
                            }
                            JSONArray jSONArray3 = new JSONArray();
                            Iterator<String> it2 = app.reqPerms.iterator();
                            while (it2.hasNext()) {
                                jSONArray3.put(it2.next());
                            }
                            jSONObject3.put("requestedPermissions", jSONArray3);
                            jSONArray.put(jSONObject3);
                        }
                    }
                }
                jSONObject.put("userApps", jSONArray);
                JSONArray jSONArray4 = new JSONArray();
                for (Finding finding : this.findings) {
                    JSONObject jSONObject4 = new JSONObject();
                    jSONObject4.put("severity", finding.sev);
                    jSONObject4.put("finding", finding.label);
                    jSONObject4.put("evidence", finding.evidence);
                    jSONObject4.put("action", finding.action);
                    if (finding.actType != null) {
                        jSONObject4.put("actionType", finding.actType);
                        if (finding.actPkg != null) {
                            jSONObject4.put("actionTarget", finding.actPkg);
                        }
                        jSONObject4.put("actionRequested", finding.acted);
                    }
                    jSONArray4.put(jSONObject4);
                }
                jSONObject.put("findings", jSONArray4);
                return jSONObject.toString(2);
            } catch (Exception e) {
                return "{\"error\": \"" + e + "\"}";
            }
        }

        String checklist() {
            return "<ol style='line-height:1.7'><li><b>Google Play Protect:</b> Play Store → profile icon → Play Protect → <i>Scan</i>. Note the result and last scan date.</li><li><b>Samsung Device Care scan:</b> Settings → Device care → Security scan (or Security and privacy → Security status).</li><li><b>Auto Blocker</b> (blocks sideloaded installs by default): Settings → Security and privacy → Auto Blocker → ON.</li><li><b>Knox / hardware state:</b> Settings → About phone → Status information → check Device status (Official). Also dial <span class='mono'>*#*#7378423#*#*</span> service-menu checks if available, and Settings → Device care → Diagnostics → Hardware check for the battery.</li><li><b>Battery health:</b> Samsung Members app → Get help → Phone diagnostics → Battery diagnostics; or *#0228# service menu (capacity vs design).</li><li><b>User-installed CA certificates</b> (traffic interception): Settings → Security and privacy → Other security settings → View security certificates → User tab. Should normally be EMPTY.</li><li><b>Accounts:</b> Settings → Accounts — remove anything unrecognized.</li><li><b>Google Account:</b> myaccount.google.com/security-checkup on another device: review signed-in devices, third-party app access, recent security events; then haveibeenpwned.com for the account email.</li><li><b>Samsung account:</b> account.samsung.com → sign-in history; findmymobile.samsung.com → check no unknown devices.</li><li><b>Wi-Fi & Bluetooth:</b> Settings → Connections: forget unknown saved networks; unpair unknown Bluetooth devices.</li><li><b>Physical-tamper symptoms:</b> unexpected green dot (mic/camera in use), screen waking alone, odd SMS codes, Settings showing 'managed by organization'.</li><li><b>When finished:</b> Developer options → USB debugging OFF (and revoke USB debugging authorizations); uninstall this audit app if no longer needed.</li></ol>";
        }

        int count(List<App> list, boolean z) {
            Iterator<App> it = list.iterator();
            int i = 0;
            while (it.hasNext()) {
                if (it.next().system == z) {
                    i++;
                }
            }
            return i;
        }

        String date(long j) {
            return j <= 0 ? "?" : new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(new Date(j));
        }

        String defInput() {
            String strSecure = secure("default_input_method");
            return empty(strSecure) ? "(none)" : strSecure.contains("/") ? strSecure.split("/")[0] : strSecure;
        }

        String deviceBaseline() {
            StringBuilder sb = new StringBuilder("<table>");
            sb.append(row("Manufacturer / model", Build.MANUFACTURER + " " + Build.MODEL + " (" + Build.DEVICE + ")"));
            StringBuilder sb2 = new StringBuilder();
            sb2.append(Build.VERSION.RELEASE);
            sb2.append(" (SDK ");
            sb2.append(Build.VERSION.SDK_INT);
            sb2.append(")");
            sb.append(row("Android version", sb2.toString()));
            sb.append(row("Security patch level", Build.VERSION.SECURITY_PATCH));
            sb.append(row("Build fingerprint", Build.FINGERPRINT));
            StringBuilder sb3 = new StringBuilder();
            sb3.append(Build.TAGS);
            sb3.append((Build.TAGS == null || !Build.TAGS.contains("test-keys")) ? "" : "  ← test-keys = custom/unsigned build!");
            sb.append(row("Build tags", sb3.toString()));
            sb.append(row("Bootloader string", Build.BOOTLOADER + " (lock state not readable without ADB)"));
            sb.append(row("One UI / Samsung build", Build.VERSION.SECURITY_PATCH.isEmpty() ? "?" : Build.DISPLAY));
            sb.append(row("Google Play services version", pkgVersion("com.google.android.gms")));
            sb.append(row("OS build date", MainActivity.TS.format(new Date(Build.TIME))));
            sb.append(row("Device language / timezone", Locale.getDefault().toLanguageTag() + " / " + TimeZone.getDefault().getID().replaceAll("_", " ")));
            if (Build.VERSION.SDK_INT >= 30) {
                sb.append(row("Play system update (Mainline)", pkgVersion("com.google.android.gms").isEmpty() ? "check Settings → About phone → Google Play system update" : "see gms version above; verify MCU in Settings"));
            }
            sb.append("</table>");
            try {
                String str = Build.VERSION.SECURITY_PATCH;
                if (str != null && str.length() >= 7) {
                    long time = (new Date().getTime() - new SimpleDateFormat("yyyy-MM", Locale.US).parse(str).getTime()) / 86400000;
                    String str2 = time > 365 ? "c" : time > 180 ? "h" : "i";
                    StringBuilder sb4 = new StringBuilder("<p class='");
                    sb4.append(str2);
                    sb4.append("' style='padding:6px;border-radius:4px'>Security patch is <b>");
                    sb4.append(time);
                    sb4.append(" days old</b>");
                    sb4.append(time > 365 ? " — over a year. The Note20 series has likely exited Samsung's monthly security-update window; unpatched known vulnerabilities accumulate. Plan a device upgrade or at minimum check Settings → Software update." : time > 180 ? " — half a year. Run Settings → Software update and install anything pending." : " — reasonably current.");
                    sb4.append("</p>");
                    sb.append(sb4.toString());
                    if (time > 180) {
                        addFinding(time > 365 ? "HIGH" : "MEDIUM", "Outdated security patch", "patch level " + str + " (" + time + " days old)", "Known CVEs for Samsung/Android Exynos components are fixed in newer patches; an unmaintained device slowly accumulates exploitable bugs.", "Settings → Software update → Download and install. If the device is past its support window, weigh replacing it.");
                    }
                }
            } catch (Exception unused) {
            }
            return sb.toString();
        }

        String findingsTable() {
            if (this.findings.isEmpty()) {
                return "<p class='i' style='padding:8px;border-radius:4px'>No flagged findings from what this app can read. That is NOT a clean bill of health — see the limits section and run the manual checklist.</p>";
            }
            Collections.sort(this.findings, new Comparator<Finding>() { // from class: com.msk.deviceaudit.MainActivity.Engine.3
                @Override // java.util.Comparator
                public int compare(Finding finding, Finding finding2) {
                    return Engine.this.rank(finding.sev) - Engine.this.rank(finding2.sev);
                }
            });
            StringBuilder sb = new StringBuilder("<table><tr><th>severity</th><th>finding</th><th>evidence</th><th>why it matters</th><th>recommended action</th></tr>");
            for (Finding finding : this.findings) {
                String str = finding.sev.equals("CRITICAL") ? "c" : finding.sev.equals("HIGH") ? "h" : finding.sev.equals("MEDIUM") ? "m" : "i";
                sb.append("<tr><td class='");
                sb.append(str);
                sb.append("'><b>");
                sb.append(finding.sev);
                sb.append("</b></td><td>");
                sb.append(MainActivity.esc(finding.label));
                sb.append("</td><td class='mono'>");
                sb.append(MainActivity.esc(finding.evidence));
                sb.append("</td><td>");
                sb.append(MainActivity.esc(finding.why));
                sb.append("</td><td>");
                sb.append(MainActivity.esc(finding.action));
                sb.append("</td></tr>");
            }
            sb.append("</table>");
            return sb.toString();
        }

        String fmtDur(long j) {
            return (j / 3600000) + "h " + ((j % 3600000) / 60000) + "m";
        }

        String foot() {
            return "<p style='color:#5c6773;font-size:11px;margin-top:24px'>MSK Device Audit v" + MainActivity.ver() + " · © 2026 Mohammed Shehzad (MSK) · personal &amp; defensive use · no warranty · absence of findings is never proof a device is clean.</p><p style='color:#9aa7b4;font-size:11px'>Attributions: stalkerware indicators © Coalition Against Stalkerware (AssoEchap/stalkerware-indicators, 2026-11 snapshot, bundled offline with attribution). Root/security-agent heuristics ported from Mobile Verification Toolkit (MVT) © The MVT Authors / Amnesty International (mvt.re, MVT License 1.1) — not bundled. Knowledge base: Vyber07/cyber-security (Apache-2.0). Android © AOSP.</p></body></html>";
        }

        String global(String str) {
            try {
                String string = Settings.Global.getString(this.ctx.getContentResolver(), str);
                return string == null ? "" : string;
            } catch (Exception unused) {
                return "";
            }
        }

        int globalI(String str, int i) {
            try {
                return Settings.Global.getInt(this.ctx.getContentResolver(), str, i);
            } catch (Exception unused) {
                return i;
            }
        }

        String head() {
            return "<html><head><meta name='viewport' content='width=device-width,initial-scale=1'><style>body{background:#0a0d12;color:#dfe7f1;font-family:sans-serif;padding:12px;line-height:1.45;font-size:14px}h2{color:#FBBC94;border-bottom:1px solid #2c3a4d;padding-bottom:4px;margin:22px 0 8px}.msk{color:#9C86CE;font-weight:bold;letter-spacing:2px;font-size:13px}table{border-collapse:collapse;width:100%;margin:6px 0;font-size:12.5px}td,th{border:1px solid #2c3a4d;padding:4px 6px;text-align:left;vertical-align:top}th{background:#161c26;color:#cfe0f3}.c{background:#5f1d1d;color:#ffd6d6}.h{background:#4a3410;color:#ffe9c2}.m{background:#1f3a5f;color:#cfe4ff}.i{background:#20301f;color:#d3f0cf}.mono{font-family:monospace;font-size:12px;color:#b9c7d6}</style></head><body><div class='msk'>MSK</div><h1 style='color:#fff;font-size:20px;margin:2px 0 4px 0'>MSK Device Audit report</h1><p style='color:#9aa7b4;font-size:12px;margin-top:0'>by Mohammed Shehzad · v" + MainActivity.ver() + "· read-only · offline · metadata only · generated " + MainActivity.esc(MainActivity.TS.format(new Date())) + "</p>";
        }

        List<App> inventory() throws NoSuchAlgorithmException, IOException {
            List<PackageInfo> arrayList;
            step("enumerating packages");
            ArrayList arrayList2 = new ArrayList();
            try {
                arrayList = this.pm.getInstalledPackages(4224);
            } catch (Exception unused) {
                arrayList = new ArrayList<>();
            }
            HashSet hashSet = new HashSet();
            try {
                Intent intent = new Intent("android.intent.action.MAIN");
                intent.addCategory("android.intent.category.LAUNCHER");
                Iterator<ResolveInfo> it = this.pm.queryIntentActivities(intent, 0).iterator();
                while (it.hasNext()) {
                    hashSet.add(it.next().activityInfo.packageName);
                }
            } catch (Exception unused2) {
            }
            long j = 0;
            int i = 0;
            for (PackageInfo packageInfo : arrayList) {
                App app = new App();
                app.pkg = packageInfo.packageName;
                ApplicationInfo applicationInfo = packageInfo.applicationInfo;
                if (applicationInfo != null) {
                    app.uid = applicationInfo.uid;
                    app.targetSdk = applicationInfo.targetSdkVersion;
                    app.flags = applicationInfo.flags;
                    app.system = (applicationInfo.flags & 1) != 0;
                    app.updatedSystem = (applicationInfo.flags & 128) != 0;
                    app.debuggable = (applicationInfo.flags & 2) != 0;
                    app.enabled = applicationInfo.enabled;
                    try {
                        app.label = String.valueOf(applicationInfo.loadLabel(this.pm));
                    } catch (Exception unused3) {
                        app.label = app.pkg;
                    }
                    app.codePath = applicationInfo.sourceDir;
                }
                app.ver = packageInfo.versionName == null ? "?" : packageInfo.versionName;
                app.firstInstall = packageInfo.firstInstallTime;
                app.lastUpdate = packageInfo.lastUpdateTime;
                app.launchable = hashSet.contains(app.pkg);
                try {
                    String str = "none/preinstalled";
                    if (Build.VERSION.SDK_INT >= 30) {
                        String installingPackageName = this.pm.getInstallSourceInfo(app.pkg).getInstallingPackageName();
                        if (installingPackageName != null) {
                            str = installingPackageName;
                        }
                        app.installer = str;
                    } else {
                        String installerPackageName = this.pm.getInstallerPackageName(app.pkg);
                        if (installerPackageName != null) {
                            str = installerPackageName;
                        }
                        app.installer = str;
                    }
                } catch (Exception unused4) {
                    app.installer = "unknown";
                }
                if (packageInfo.requestedPermissions != null) {
                    for (String str2 : packageInfo.requestedPermissions) {
                        app.reqPerms.add(str2);
                    }
                }
                try {
                    if (Build.VERSION.SDK_INT < 28 || packageInfo.signingInfo == null || !packageInfo.signingInfo.hasMultipleSigners()) {
                        Signature[] apkContentsSigners = (Build.VERSION.SDK_INT < 28 || packageInfo.signingInfo == null) ? (packageInfo.signatures == null || packageInfo.signatures.length <= 0) ? null : packageInfo.signatures : packageInfo.signingInfo.getApkContentsSigners();
                        if (apkContentsSigners != null) {
                            MessageDigest messageDigest = MessageDigest.getInstance("SHA-1");
                            for (Signature signature : apkContentsSigners) {
                                app.certSha1.add(hex(messageDigest.digest(signature.toByteArray())).toUpperCase(Locale.US));
                            }
                        }
                    } else {
                        app.certNote = "multiple signers";
                    }
                } catch (Exception unused5) {
                    app.certNote = "unreadable";
                }
                if (!app.system && app.codePath != null) {
                    try {
                        Progress progress = this.prog;
                        StringBuilder sb = new StringBuilder();
                        sb.append("hashing APK ");
                        i++;
                        sb.append(i);
                        sb.append(" (");
                        sb.append(j / 1048576);
                        sb.append(" MB) - ");
                        sb.append(app.label != null ? app.label : app.pkg);
                        progress.update(sb.toString());
                    } catch (Exception unused6) {
                    }
                    try {
                        MessageDigest messageDigest2 = MessageDigest.getInstance("SHA-256");
                        MessageDigest md5Digest = MessageDigest.getInstance("MD5");
                        File file = new File(app.codePath);
                        FileInputStream fileInputStream = new FileInputStream(file);
                        app.apkSize = file.length();
                        byte[] bArr = new byte[65536];
                        while (true) {
                            int i2 = fileInputStream.read(bArr);
                            if (i2 <= 0) {
                                break;
                            }
                            messageDigest2.update(bArr, 0, i2);
                            md5Digest.update(bArr, 0, i2);
                            j += i2;
                        }
                        fileInputStream.close();
                        app.sha256 = hex(messageDigest2.digest());
                        app.md5 = hex(md5Digest.digest());
                    } catch (Exception unused7) {
                        app.sha256 = null;
                        app.md5 = null;
                    }
                }
                arrayList2.add(app);
            }
            Collections.sort(arrayList2, new Comparator<App>() { // from class: com.msk.deviceaudit.MainActivity.Engine.1
                @Override // java.util.Comparator
                public int compare(App app2, App app3) {
                    int iCompare = Boolean.compare(app3.system, app2.system);
                    return iCompare != 0 ? iCompare : app2.pkg.compareTo(app3.pkg);
                }
            });
            return arrayList2;
        }

        boolean isSystemPkg(List<App> list, String str) {
            for (App app : list) {
                if (app.pkg.equals(str)) {
                    return app.system || app.updatedSystem;
                }
            }
            return str.startsWith("com.google.android") || str.startsWith("com.samsung") || str.startsWith("com.sec.android") || str.startsWith("android") || str.startsWith("com.android");
        }

        Map<String, Long> lastUsedMap(UsageStatsManager usageStatsManager, long j) {
            HashMap map = new HashMap();
            try {
                List<UsageStats> listQueryUsageStats = usageStatsManager.queryUsageStats(0, j - 86400000, j);
                if (listQueryUsageStats != null) {
                    for (UsageStats usageStats : listQueryUsageStats) {
                        map.put(usageStats.getPackageName(), Long.valueOf(usageStats.getLastTimeStamp()));
                    }
                }
            } catch (Exception unused) {
            }
            return map;
        }

        String lastUsedStr(Long l) {
            return (l == null || l.longValue() <= 0) ? "—" : new SimpleDateFormat("MM-dd HH:mm", Locale.US).format(new Date(l.longValue()));
        }

        String limits() {
            return "<ul style='line-height:1.6'><li>Without ADB/root this app cannot read: other apps' <b>granted</b> runtime-permission state (only <i>requested</i> permissions), per-app network usage, wakelock stats, logcat, SELinux/Verified-Boot/Knox state, bootloader lock, user CA store contents.</li><li>A deeper audit is possible over ADB from a trusted PC (<span class='mono'>adb shell dumpsys device_policy</span>, <span class='mono'>dumpsys batterystats</span>, <span class='mono'>appops get</span>, or Amnesty's MVT) — say the word and it can be prepared.</li><li>Certificate/package matching covers the bundled indicator snapshot (2026-11); newer stalkerware is not in it.</li><li>This report never proves absence of compromise. Treat 'no findings' as 'nothing found by these checks'.</li></ul>";
        }

        Object[] loadIoc() throws JSONException {
            HashMap map = new HashMap();
            HashMap map2 = new HashMap();
            try {
                JSONArray jSONArray = new JSONObject(readAsset("stalkerware_ioc.json")).getJSONArray("products");
                for (int i = 0; i < jSONArray.length(); i++) {
                    JSONObject jSONObject = jSONArray.getJSONObject(i);
                    Ioc ioc = new Ioc();
                    ioc.name = jSONObject.getString("n");
                    ioc.type = jSONObject.optString("t", "");
                    JSONArray jSONArrayOptJSONArray = jSONObject.optJSONArray("a");
                    if (jSONArrayOptJSONArray != null) {
                        for (int i2 = 0; i2 < jSONArrayOptJSONArray.length(); i2++) {
                            ioc.aliases.add(jSONArrayOptJSONArray.getString(i2));
                        }
                    }
                    JSONArray jSONArrayOptJSONArray2 = jSONObject.optJSONArray("p");
                    if (jSONArrayOptJSONArray2 != null) {
                        for (int i3 = 0; i3 < jSONArrayOptJSONArray2.length(); i3++) {
                            map.put(jSONArrayOptJSONArray2.getString(i3), ioc);
                        }
                    }
                    JSONArray jSONArrayOptJSONArray3 = jSONObject.optJSONArray("c");
                    if (jSONArrayOptJSONArray3 != null) {
                        for (int i4 = 0; i4 < jSONArrayOptJSONArray3.length(); i4++) {
                            map2.put(jSONArrayOptJSONArray3.getString(i4), ioc);
                        }
                    }
                }
            } catch (Exception e) {
                this.auditTrail.add("IOC load failed: " + e);
            }
            return new Object[]{map, map2};
        }

        String networkChecks() {
            String str;
            ConnectivityManager connectivityManager = null;
            Network activeNetwork;
            NetworkCapabilities networkCapabilities;
            String string = "";
            StringBuilder sb = new StringBuilder("<table>");
            String strGlobal = global("private_dns_mode");
            String strGlobal2 = global("private_dns_specifier");
            if ("strict".equals(strGlobal)) {
                str = "strict (" + MainActivity.esc(safe(strGlobal2)) + ")";
            } else {
                str = "auto".equals(strGlobal) ? "automatic (DoT)" : "off";
            }
            sb.append(row("Private DNS", str));
            try {
                String string2 = Settings.Global.getString(this.ctx.getContentResolver(), "http_proxy");
                if (string2 != null) {
                    string = string2.toString();
                }
            } catch (Exception unused) {
            }
            sb.append(row("Global HTTP proxy", empty(string) ? "none" : MainActivity.esc(string)));
            try {
                connectivityManager = (ConnectivityManager) this.ctx.getSystemService("connectivity");
            } catch (Exception unused2) {
            }
            boolean zHasTransport = (connectivityManager == null || (activeNetwork = connectivityManager.getActiveNetwork()) == null || (networkCapabilities = connectivityManager.getNetworkCapabilities(activeNetwork)) == null) ? false : networkCapabilities.hasTransport(4);
            sb.append(row("VPN currently active", zHasTransport ? "YES" : "no"));
            sb.append(row("USB debugging (ADB)", globalI("adb_enabled", 0) == 1 ? "ENABLED — turn off when not needed" : "off"));
            if (Build.VERSION.SDK_INT >= 30) {
                sb.append(row("Wireless debugging", globalI("adb_wifi_enabled", 0) == 1 ? "ENABLED" : "off"));
            }
            sb.append(row("Developer options", globalI("development_settings_enabled", 0) == 1 ? "enabled" : "off"));
            if (globalI("adb_enabled", 0) == 1) {
                addFinding("INFORMATIONAL", "USB debugging is on", "Settings.Global adb_enabled=1", "ADB lets a connected computer install apps and read logs. Fine while auditing from a trusted PC; should be off day-to-day.", "Developer options → USB debugging → off when audit finished.");
            }
            sb.append("</table><p style='font-size:12px;color:#9aa7b4'>Not readable without ADB/root: user-installed CA certificates, saved Wi-Fi networks, paired Bluetooth devices, per-app network usage. See the manual checklist.</p>");
            return sb.toString();
        }

        List<String> nonSystem(List<App> list, List<String> list2) {
            ArrayList arrayList = new ArrayList();
            for (String str : list2) {
                if (!isSystemPkg(list, str)) {
                    arrayList.add(str);
                }
            }
            Collections.sort(arrayList);
            return arrayList;
        }

        boolean opAllowed(AppOpsManager appOpsManager, String str, App app) {
            try {
                int iCheckOpNoThrow = appOpsManager.checkOpNoThrow(str, app.uid, app.pkg);
                if (iCheckOpNoThrow != 0) {
                    if (iCheckOpNoThrow != 3 || !"android:system_alert_window".equals(str)) {
                        return false;
                    }
                    if (app.targetSdk >= 23) {
                        return false;
                    }
                }
                return true;
            } catch (Exception unused) {
                return false;
            }
        }

        String permCombo(App app) {
            HashSet hashSet = new HashSet(app.reqPerms);
            ArrayList<String> arrayList = new ArrayList();
            if (hashSet.contains("android.permission.BIND_ACCESSIBILITY_SERVICE")) {
                arrayList.add("declares an accessibility service");
            }
            if (hashSet.contains("android.permission.RECEIVE_SMS") || hashSet.contains("android.permission.SEND_SMS")) {
                arrayList.add("SMS");
            }
            if (hashSet.contains("android.permission.READ_CALL_LOG")) {
                arrayList.add("call log");
            }
            if (hashSet.contains("android.permission.RECORD_AUDIO")) {
                arrayList.add("microphone");
            }
            if (hashSet.contains("android.permission.CAMERA")) {
                arrayList.add("camera");
            }
            if (hashSet.contains("android.permission.ACCESS_FINE_LOCATION")) {
                arrayList.add("precise location");
            }
            if (hashSet.contains("android.permission.ACCESS_BACKGROUND_LOCATION")) {
                arrayList.add("background location");
            }
            if (hashSet.contains("android.permission.RECEIVE_BOOT_COMPLETED")) {
                arrayList.add("starts at boot");
            }
            if (hashSet.contains("android.permission.SYSTEM_ALERT_WINDOW")) {
                arrayList.add("overlay windows");
            }
            if (hashSet.contains("android.permission.REQUEST_INSTALL_PACKAGES")) {
                arrayList.add("can install APKs");
            }
            if (hashSet.contains("android.permission.BIND_DEVICE_ADMIN")) {
                arrayList.add("device-admin capable");
            }
            if (hashSet.contains("android.permission.QUERY_ALL_PACKAGES")) {
                arrayList.add("inventories all apps");
            }
            if (hashSet.contains("android.permission.READ_PHONE_STATE")) {
                arrayList.add("phone state/IMEI");
            }
            int i = 0;
            for (String str : arrayList) {
                if (!str.startsWith("declares") && !str.equals("phone state/IMEI") && !str.equals("inventories all apps")) {
                    i++;
                }
            }
            if (arrayList.size() < 2 || i < 2) {
                return null;
            }
            return String.join(" + ", arrayList);
        }

        String pkgVersion(String str) {
 try {
            try {
                PackageInfo packageInfo = this.pm.getPackageInfo(str, 0);
                return packageInfo.versionName == null ? "?" : packageInfo.versionName;
            } catch (Exception unused) {
                return "(not readable)";
            }
        } catch (Throwable t) { return ""; }
}

        int rank(String str) {
            if (str.equals("CRITICAL")) {
                return 0;
            }
            if (str.equals("HIGH")) {
                return 1;
            }
            return str.equals("MEDIUM") ? 2 : 3;
        }

        String readAsset(String str) throws Exception {
            InputStream inputStreamOpen = this.ctx.getAssets().open(str);
            ByteArrayOutputStream byteArrayOutputStream = new ByteArrayOutputStream();
            byte[] bArr = new byte[8192];
            while (true) {
                int i = inputStreamOpen.read(bArr);
                if (i <= 0) {
                    inputStreamOpen.close();
                    return new String(byteArrayOutputStream.toByteArray(), "UTF-8");
                }
                byteArrayOutputStream.write(bArr, 0, i);
            }
        }

        String row(String str, String str2) {
            return "<tr><th style='width:38%'>" + MainActivity.esc(str) + "</th><td>" + MainActivity.esc(str2) + "</td></tr>";
        }

        String runAll(Progress progress) throws JSONException, NoSuchAlgorithmException, IOException {
            this.prog = progress;
            StringBuilder sb = new StringBuilder();
            sb.append(head());
            sb.append(section("1 · Device baseline & patch status"));
            sb.append(safeSection("Device baseline", new java.util.concurrent.Callable<String>() { public String call() { return deviceBaseline(); } }));
            step("device baseline collected");
            sb.append(section("2 · App inventory & stalkerware indicators"));
            List<App> listInventory = inventory();
            this.lastApps = listInventory;
            sb.append("<p>" + listInventory.size() + " packages visible (" + count(listInventory, false) + " user-installed, " + count(listInventory, true) + " system).</p>");
            Object[] objArrLoadIoc = loadIoc();
            Map<String, Ioc> map = (Map) objArrLoadIoc[0];
            Map<String, Ioc> map2 = (Map) objArrLoadIoc[1];
            step("indicator DB loaded: " + map.size() + " packages, " + map2.size() + " certificates");
            sb.append(safeSection("App analysis", new java.util.concurrent.Callable<String>() { public String call() { return analyseApps(listInventory, map, map2); } }));
            sb.append(safeSection("Threat verdicts", new java.util.concurrent.Callable<String>() { public String call() {
                ThreatIntel.load(ctx);
                step("threat verdicts (offline intel pack: " + ThreatIntel.counts() + ")");
                computeVerdicts();
                return verdictSection();
            } }));
            if (VTClient.key(ctx) != null && VTClient.vtAuto(ctx)) {
                step("VirusTotal scan (opt-in, hash lookups only)");
                sb.append(safeSection("VirusTotal scan", new java.util.concurrent.Callable<String>() { public String call() {
                    vtScan();
                    return vtSection();
                } }));
            }
            step("app analysis done");
            sb.append(section("3 · Privileged access & special settings"));
            sb.append(safeSection("Special checks", new java.util.concurrent.Callable<String>() { public String call() { return specialChecks(listInventory); } }));
            step("special checks done");
            sb.append(section("4 · Network-relevant settings"));
            sb.append(safeSection("Network settings", new java.util.concurrent.Callable<String>() { public String call() { return networkChecks(); } }));
            step("network settings checked");
            sb.append(section("5 · Battery & usage"));
            sb.append(safeSection("Battery & usage", new java.util.concurrent.Callable<String>() { public String call() { return batteryAndUsage(listInventory); } }));
            step("battery/usage analysis done");
            sb.append(section("6 · Findings"));
            sb.append(findingsTable());
            sb.append(section("7 · Manual checklist (One UI — what this app cannot read)"));
            sb.append(checklist());
            sb.append(section("8 · Limits of this audit"));
            sb.append(limits());
            sb.append(section("Audit trail"));
            sb.append("<p style='font-size:12px;color:#9aa7b4'>" + MainActivity.esc(join(this.auditTrail, " → ")) + "</p>");
            sb.append(foot());
            this.findingCount = this.findings.size();
            // persist risk counts for the plain-English health report (hw module reads these)
            int critN = 0, highN = 0;
            for (Engine.Finding f : this.findings) {
                if ("CRITICAL".equals(f.sev)) critN++;
                else if ("HIGH".equals(f.sev)) highN++;
            }
            try {
                com.msk.deviceaudit.hw.HwStore.putNum(this.ctx, "n_sec_crit", critN);
                com.msk.deviceaudit.hw.HwStore.putNum(this.ctx, "n_sec_high", highN);
            } catch (Throwable ignored) { }
            return sb.toString();
        }

        String section(String str) {
            return "<h2>" + MainActivity.esc(str) + "</h2>";
        }

        String secure(String str) {
            try {
                String string = Settings.Secure.getString(this.ctx.getContentResolver(), str);
                return string == null ? "" : string;
            } catch (Exception unused) {
                return "";
            }
        }

        /* JADX WARN: Removed duplicated region for block: B:35:0x0101  */
        /*
            Code decompiled incorrectly, please refer to instructions dump.
        */
        String specialChecks(List<App> list) {
            int i;
            StringBuilder sb = new StringBuilder("<table>");
            ArrayList<String> arrayList = new ArrayList();
            try {
                DevicePolicyManager devicePolicyManager = (DevicePolicyManager) this.ctx.getSystemService("device_policy");
                List<ComponentName> activeAdmins = devicePolicyManager != null ? devicePolicyManager.getActiveAdmins() : null;
                if (activeAdmins != null) {
                    Iterator<ComponentName> it = activeAdmins.iterator();
                    while (it.hasNext()) {
                        arrayList.add(it.next().getPackageName());
                    }
                }
            } catch (Exception e) {
                sb.append(row("Device admins", "check failed: " + MainActivity.esc(e.toString())));
            }
            if (arrayList.isEmpty()) {
                sb.append(row("Active device admins", "none"));
            } else {
                sb.append(row("Active device admins", join(arrayList, ", ")));
                for (String str : arrayList) {
                    if (isSystemPkg(list, str)) {
                        addFinding("INFORMATIONAL", "Device administrator active", "admin: " + str, "System admin (e.g. Find My Mobile). Expected on Samsung devices.", "None.");
                    } else {
                        addFinding("HIGH", "Device administrator from a non-system app", "admin: " + str, "Device-admin rights let an app lock/wipe the phone, enforce password policies and resist uninstall. Stalkerware (e.g. Cerberus, some MDM spyware) abuses this for persistence.", "Settings → Security and privacy → Other security settings → Device admin apps → deactivate anything unrecognized BEFORE uninstalling it.");
                    }
                }
            }
            String strSecure = secure("enabled_accessibility_services");
            sb.append(row("Enabled accessibility services", empty(strSecure) ? "none" : strSecure));
            if (!empty(strSecure)) {
                String[] strArrSplit = strSecure.split(":");
                int length = strArrSplit.length;
                int i2 = 0;
                while (i2 < length) {
                    String str2 = strArrSplit[i2];
                    if (!str2.isEmpty()) {
                        if (isSystemPkg(list, str2.contains("/") ? str2.split("/")[0] : str2)) {
                        } else {
                            addFinding("HIGH", "Accessibility service from a non-system app", str2, "Accessibility lets an app read the screen, intercept text typed and shown (incl. passwords and 2FA codes), and perform clicks — the #1 modern spyware capability on Android.", "Settings → Accessibility → Installed apps → turn off anything you don't actively use, then uninstall the app.");
                        }
                    }
                    i2++;
                }
            }
            String strSecure2 = secure("enabled_notification_listeners");
            sb.append(row("Notification listeners", empty(strSecure2) ? "none" : strSecure2));
            if (!empty(strSecure2)) {
                for (String str3 : strSecure2.split(":")) {
                    if (!str3.isEmpty()) {
                        if (!isSystemPkg(list, str3.contains("/") ? str3.split("/")[0] : str3)) {
                            addFinding("MEDIUM", "Notification listener from a non-system app", str3, "Can read every notification (messages, 2FA codes).", "Settings → Special access → Notification access → revoke if unexpected.");
                        }
                    }
                }
            }
            try {
                String defaultSmsPackage = Telephony.Sms.getDefaultSmsPackage(this.ctx);
                if (defaultSmsPackage == null) {
                    defaultSmsPackage = "(none)";
                }
                sb.append(row("Default SMS app", defaultSmsPackage));
            } catch (Exception unused) {
            }
            try {
                TelecomManager telecomManager = (TelecomManager) this.ctx.getSystemService("telecom");
                if (telecomManager != null) {
                    sb.append(row("Default dialer", String.valueOf(telecomManager.getDefaultDialerPackage())));
                }
            } catch (Exception unused2) {
            }
            sb.append(row("Default keyboard (IME)", defInput()));
            sb.append(row("Assistant", assistant()));
            ArrayList arrayList2 = new ArrayList();
            ArrayList arrayList3 = new ArrayList();
            ArrayList arrayList4 = new ArrayList();
            AppOpsManager appOpsManager = (AppOpsManager) this.ctx.getSystemService("appops");
            for (App app : list) {
                if (appOpsManager == null) {
                    break;
                }
                if (opAllowed(appOpsManager, "android:system_alert_window", app)) {
                    arrayList2.add(app.pkg);
                }
                if (opAllowed(appOpsManager, "android:request_install_packages", app)) {
                    arrayList3.add(app.pkg);
                }
                if (opAllowed(appOpsManager, "android:get_usage_stats", app)) {
                    arrayList4.add(app.pkg);
                }
            }
            List<String> listNonSystem = nonSystem(list, arrayList2);
            sb.append(row("Apps allowed to draw over other apps", listNonSystem.isEmpty() ? "none (non-system)" : join(listNonSystem, ", ")));
            if (listNonSystem.size() > 5) {
                addFinding("MEDIUM", listNonSystem.size() + " non-system apps can draw overlays", join(listNonSystem, ", "), "Overlays enable phishing over login screens and tapjacking.", "Settings → Special access → Apps that can appear on top → prune.");
            }
            List<String> listNonSystem2 = nonSystem(list, arrayList3);
            sb.append(row("Apps allowed to install unknown apps", listNonSystem2.isEmpty() ? "none (non-system)" : join(listNonSystem2, ", ")));
            List<String> listNonSystem3 = nonSystem(list, arrayList4);
            sb.append(row("Apps with Usage access", listNonSystem3.isEmpty() ? "none (non-system)" : join(listNonSystem3, ", ")));
            PowerManager powerManager = (PowerManager) this.ctx.getSystemService("power");
            ArrayList arrayList5 = new ArrayList();
            if (powerManager != null) {
                for (App app2 : list) {
                    try {
                        if (!app2.system && powerManager.isIgnoringBatteryOptimizations(app2.pkg)) {
                            arrayList5.add(app2.pkg);
                        }
                    } catch (Exception unused3) {
                    }
                }
            }
            sb.append(row("Battery-optimization exemptions (user apps)", arrayList5.isEmpty() ? "none" : join(arrayList5, ", ")));
            if (!arrayList5.isEmpty()) {
                addFinding("INFORMATIONAL", arrayList5.size() + " user app(s) exempt from battery optimization", join(arrayList5, ", "), "Exemption keeps an app awake in background — legitimate for messengers/music, but also the classic persistence trick of spyware and a common battery-drain cause.", "Settings → Apps → (app) → Battery → Optimize for anything that doesn't need it.");
            }
            ArrayList arrayList6 = new ArrayList();
            try {
                Iterator<ResolveInfo> it2 = this.pm.queryIntentServices(new Intent("android.net.VpnService"), 0).iterator();
                while (it2.hasNext()) {
                    arrayList6.add(it2.next().serviceInfo.packageName);
                }
            } catch (Exception unused4) {
            }
            sb.append(row("Apps providing a VPN service", arrayList6.isEmpty() ? "none" : join(arrayList6, ", ")));
            String strSecure3 = secure("always_on_vpn_app");
            if (empty(strSecure3)) {
                strSecure3 = "not set";
            }
            sb.append(row("Always-on VPN app", strSecure3));
            List<String> listNonSystem4 = nonSystem(list, arrayList6);
            if (!listNonSystem4.isEmpty()) {
                addFinding("INFORMATIONAL", "VPN app(s) installed", join(listNonSystem4, ", "), "A VPN routes ALL traffic through one app — if it's not one you chose (work, trusted provider), it can intercept everything.", "Settings → Connections → More connection settings → VPN; remove unknown profiles.");
            }
            StringBuilder sb2 = new StringBuilder();
            for (String str4 : ROOT_BINARY_PATHS) {
                try {
                    if (new File(str4).exists()) {
                        sb2.append(str4);
                        sb2.append("  ");
                    }
                } catch (Exception unused5) {
                }
            }
            sb.append(row("Root binaries found on disk", sb2.length() == 0 ? "none visible" : MainActivity.esc(sb2.toString().trim())));
            if (sb2.length() > 0) {
                addFinding("HIGH", "Root binary/marker present on disk (MVT heuristic)", sb2.toString().trim(), "A su/magisk/busybox path exists. Either this phone is rooted (weakens the sandbox and Knox-style attestation) or a root exploit left traces. Note: file visibility is restricted — absence of a hit here proves nothing.", "Establish whether the phone was deliberately rooted. If not: treat as compromised, back up essentials and factory-reset.");
            }
            sb.append("</table>");
            return sb.toString();
        }

        void step(String str) {
            this.prog.update(str);
            this.auditTrail.add(str);
        }

        static final String[] SIGS = {"sha256 intel blacklist", "md5 intel blacklist", "package IOC",
                "signing-cert IOC", "sideloaded", "dangerous permission suite", "hidden icon", "risky genre"};

        static final java.util.Set<String> DANGEROUS = new java.util.HashSet<>(java.util.Arrays.asList(
                "READ_SMS", "SEND_SMS", "RECEIVE_SMS", "RECEIVE_MMS", "READ_CALL_LOG", "WRITE_CALL_LOG",
                "PROCESS_OUTGOING_CALLS", "READ_CONTACTS", "RECORD_AUDIO", "CAMERA", "ACCESS_FINE_LOCATION",
                "ACCESS_BACKGROUND_LOCATION", "SYSTEM_ALERT_WINDOW", "BIND_ACCESSIBILITY_SERVICE",
                "PACKAGE_USAGE_STATS", "QUERY_ALL_PACKAGES", "READ_PHONE_STATE", "REQUEST_INSTALL_PACKAGES"));

        int dangerCount(App a) {
            int d = 0;
            for (String p : a.reqPerms) {
                int s = p.lastIndexOf('.');
                String leaf = s >= 0 ? p.substring(s + 1) : p;
                if (DANGEROUS.contains(leaf)) d++;
            }
            return d;
        }

        boolean storeGenre(App a) {
            String p = (a.pkg + " " + (a.label == null ? "" : a.label)).toLowerCase();
            return p.contains("vpn") || p.contains("cleaner") || p.contains("booster")
                    || p.contains("antispy") || p.contains("track") || p.contains("spy")
                    || p.contains("monitor") || p.contains("mobile guard");
        }

        /** VirusTotal-style multi-signal verdict (offline intel pack). */
        String[] verdictFor(App a) {
            java.util.List<String> hit = new ArrayList<>();
            if (ThreatIntel.hasSha256(a.sha256)) hit.add(SIGS[0]);
            if (a.md5 != null && ThreatIntel.hasMd5(a.md5)) hit.add(SIGS[1]);
            if (ThreatIntel.hasPackage(a.pkg)) hit.add(SIGS[2]);
            for (String c : a.certSha1) if (ThreatIntel.hasCertSha1(c)) { hit.add(SIGS[3]); break; }
            if (a.installer != null && a.installer.contains("packageinstaller")) hit.add(SIGS[4]);
            if (dangerCount(a) >= 10) hit.add(SIGS[5]);
            if (!a.launchable && !a.system) hit.add(SIGS[6]);
            if (storeGenre(a)) hit.add(SIGS[7]);
            boolean intel = hit.contains(SIGS[0]) || hit.contains(SIGS[1]) || hit.contains(SIGS[2]) || hit.contains(SIGS[3]);
            String chip = intel ? "MALICIOUS" : hit.size() >= 3 ? "SUSPICIOUS" : hit.size() >= 1 ? "ATTENTION" : "NO KNOWN MATCHES";
            return new String[]{chip, hit.size() + "/" + SIGS.length, android.text.TextUtils.join(", ", hit)};
        }

        void computeVerdicts() {
            if (lastApps == null) return;
            for (App a : lastApps) {
                if (a.system) continue;
                String[] v = verdictFor(a);
                a.verdict = v[0];
                a.verdictRatio = v[1];
                a.signals = v[2];
                a.dangerCount = dangerCount(a);
                if ("MALICIOUS".equals(v[0])) {
                    addFinding("CRITICAL", "Threat-intel verdict: MALICIOUS (" + v[1] + " signals)", a.pkg,
                            "The app matches the offline threat-intel pack (signals fired: " + v[2] + "). This is the strongest on-device signal short of a full scan.",
                            "Uninstall immediately; if it reappears, someone with device access is reinstalling it.");
                    Finding f = findings.get(findings.size() - 1);
                    f.actType = "uninstall"; f.actPkg = a.pkg;
                } else if ("SUSPICIOUS".equals(v[0])) {
                    addFinding("HIGH", "Threat-intel verdict: SUSPICIOUS (" + v[1] + " signals)", a.pkg,
                            "Multiple independent risk signals fired (" + v[2] + ").",
                            "Review the app; uninstall if you do not actively need it.");
                    Finding f2 = findings.get(findings.size() - 1);
                    f2.actType = "uninstall"; f2.actPkg = a.pkg;
                }
            }
        }

        String escJson(String s) { return s == null ? "" : s.replace("\\", "\\\\").replace("\"", "\\\""); }

        String verdictSection() {
            StringBuilder sb = new StringBuilder();
            sb.append("<h3>Threat verdicts (offline intel pack — VirusTotal-style multi-signal)</h3>");
            sb.append("<p style='color:#9aa7b4;font-size:12px'>Intel pack: " + ThreatIntel.counts()
                    + ". Every user app scored on " + SIGS.length + " independent signals; "
                    + "MALICIOUS = intel-listed, SUSPICIOUS = 3+ signals, ATTENTION = 1-2 signals. "
                    + "<b>NO KNOWN MATCHES is not a clean bill of health</b> — it means the offline pack has nothing on it.</p>");
            int shown = 0;
            sb.append("<table><tr><th>package</th><th>verdict</th><th>signals fired</th></tr>");
            for (App a : lastApps) {
                if (a.system || a.verdict == null || "NO KNOWN MATCHES".equals(a.verdict)) continue;
                String cls = "MALICIOUS".equals(a.verdict) ? "c" : "SUSPICIOUS".equals(a.verdict) ? "h" : "m";
                sb.append("<tr><td class='mono'>" + MainActivity.esc(a.pkg) + "</td><td class='" + cls + "'>"
                        + a.verdict + " (" + (a.verdictRatio == null ? "" : a.verdictRatio) + ")</td><td>"
                        + MainActivity.esc(a.signals) + "</td></tr>");
                shown++;
            }
            sb.append("</table>");
            if (shown == 0) sb.append("<p style='color:#d3f0cf'>No app matched the offline intel pack or raised 1+ signals.</p>");
            return sb.toString();
        }

        String vtSection() {
            if (lastApps == null) return "";
            int scanned = 0, flagged = 0, unknown = 0;
            StringBuilder rows = new StringBuilder();
            for (App a : lastApps) {
                if (a.system || a.vtTotal < 0) continue;
                scanned++;
                if (a.vtMal >= 2) flagged++;
                if (a.vtTotal == 0) unknown++;
                String cls = a.vtMal >= 4 ? "c" : a.vtMal >= 2 ? "h" : a.vtMal == 1 ? "m" : "i";
                rows.append("<tr><td class='mono'>" + MainActivity.esc(a.pkg) + "</td><td class='" + cls + "'>"
                        + a.vtMal + "/" + a.vtTotal + " engines</td><td>"
                        + (a.vtLabel == null ? "—" : MainActivity.esc(a.vtLabel)) + "</td><td><a href='https://www.virustotal.com/gui/file/"
                        + (a.sha256 == null ? "" : a.sha256) + "'>open report</a></td></tr>");
            }
            if (scanned == 0) return "";
            StringBuilder sb = new StringBuilder();
            sb.append("<h3>VirusTotal reputation (opt-in scan: " + scanned + " apps, " + flagged + " flagged by 2+ engines, "
                    + unknown + " unknown to VirusTotal)</h3>");
            sb.append("<p style='color:#9aa7b4;font-size:12px'>Hash lookups only — no file was uploaded. "
                    + "Free-tier API: 4 requests/min, 500/day; results cached 7 days on-device.</p>");
            sb.append("<table><tr><th>package</th><th>detection ratio</th><th>suggested label</th><th>permalink</th></tr>");
            sb.append(rows);
            sb.append("</table>");
            sb.append("<p style='color:#9aa7b4;font-size:12px'>Low ratios (1-3 engines) are often heuristics/false positives on legitimate apps — "
                    + "read the VT engine list via the permalink. Unknown (0 engines, never seen) is how brand-new malware looks; treat unknown sideloads with care.</p>");
            return sb.toString();
        }

        void status(String s) {
            if (prog != null) try { prog.update(s); } catch (Throwable ignored) {}
        }

        boolean highRisk(App a) {
            return (a.installer != null && a.installer.contains("packageinstaller"))
                    || (a.verdict != null && !"NO KNOWN MATCHES".equals(a.verdict))
                    || dangerCount(a) >= 6;
        }

        /** Opt-in VirusTotal scan (Tier B). Blocking — run on a background thread. */
        /** v1.6.1 fail-safe wrapper: a crashing section is skipped + reported, the audit still completes. */
        String safeSection(String tag, java.util.concurrent.Callable<String> c) {
            try {
                return c.call();
            } catch (Throwable t) {
                step(tag + " FAILED: " + t);
                return "<p style='color:#ffb84d'>Section \"" + esc(tag) + "\" could not run on this phone and was skipped: "
                        + esc(t.toString()) + ". Everything else was audited normally. (Fail-safe added in v1.6.1.)</p>";
            }
        }

        void vtScan() {
            if (VTClient.key(ctx) == null || lastApps == null) return;
            int done = 0, flagged = 0, errs = 0;
            long deadline = System.currentTimeMillis() + 120000L;
            for (App a : lastApps) {
                if (a.system) continue;
                if (!highRisk(a)) continue;
                String h = a.sha256 != null ? a.sha256 : a.md5;
                if (h == null) continue;
                if (System.currentTimeMillis() > deadline) {
                    status("VirusTotal: time budget reached — " + done + " checked; the rest use cache next run");
                    break;
                }
                VTClient.Result r = VTClient.lookup(ctx, h);
                if (r.error != null) {
                    a.vtErr = r.error; errs++;
                    if (errs >= 3 && done == 0) {
                        status("VirusTotal unreachable (" + r.error + ") — scan skipped; your other checks are unaffected");
                        break;
                    }
                    status("VirusTotal: " + a.pkg + " → " + r.error);
                    continue;
                }
                errs = 0;
                a.vtMal = r.malicious; a.vtTotal = r.total(); a.vtLabel = r.label; a.vtErr = null;
                done++;
                if (r.flagged()) flagged++;
                status("VirusTotal: " + done + " checked · " + flagged + " flagged · last: " + a.pkg + " (" + r.ratio() + ")");
            }
        }

        void tagActions() {
            for (Finding finding : this.findings) {
                String strExtractPkg = extractPkg(finding.evidence);
                String str = finding.label;
                if (str.startsWith("CONFIRMED stalkerware")) {
                    finding.actType = strExtractPkg != null ? "uninstall" : null;
                } else if (str.startsWith("APK installed via browser")) {
                    finding.actType = strExtractPkg != null ? "uninstall" : null;
                } else if (str.contains("package disabled") && str.contains("MVT")) {
                    finding.actType = strExtractPkg != null ? "details" : null;
                } else if (str.contains("Excessive dangerous-permission")) {
                    finding.actType = strExtractPkg != null ? "details" : null;
                } else if (str.contains("no launcher icon")) {
                    finding.actType = "hidden";
                } else if (str.contains("sideloaded app")) {
                    finding.actType = "sideloaded";
                } else if (str.contains("Device administrator")) {
                    finding.actType = "admin";
                } else if (str.contains("Accessibility service")) {
                    finding.actType = "accessibility";
                } else if (str.contains("Notification listener")) {
                    finding.actType = "notif";
                } else if (str.contains("VPN app")) {
                    finding.actType = "vpn";
                } else if (str.contains("USB debugging")) {
                    finding.actType = "dev";
                } else if (str.contains("Heavy background activity")) {
                    finding.actType = strExtractPkg != null ? "details" : null;
                }
                if ("uninstall".equals(finding.actType) || "details".equals(finding.actType)) {
                    finding.actPkg = strExtractPkg;
                }
            }
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void acceptLicense() throws IOException {
        prefs().edit().putBoolean("license_v1_accepted", true).putString("license_v1_at", TS.format(new Date())).apply();
        logLine("license accepted");
        toast("Thank you. The audit is read-only and offline.");
        applyLicenseState();
    }

    private void applyLicenseState() {
        boolean zLicensed = licensed();
        this.runBtn.setEnabled(zLicensed);
        this.usageBtn.setEnabled(zLicensed);
        this.hwBtn.setEnabled(zLicensed);
        this.agreeBtn.setVisibility(zLicensed ? 8 : 0);
        this.status.setText(zLicensed ? "Tap RUN AUDIT. For battery/usage analysis, also grant Usage Access first." : "First launch: please read the privacy pledge & license, then tap AGREE.");
        this.web.loadDataWithBaseURL(null, zLicensed ? intro() : licensePage(), "text/html", "utf-8", null);
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void copyToDownloads(File file) throws IOException {
        if (Build.VERSION.SDK_INT < 29) {
            return;
        }
        try {
            ContentResolver contentResolver = getContentResolver();
            ContentValues contentValues = new ContentValues();
            contentValues.put("_display_name", file.getName());
            contentValues.put("mime_type", file.getName().endsWith(".pdf") ? "application/pdf" : "text/plain");
            Uri uriInsert = contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, contentValues);
            if (uriInsert == null) {
                return;
            }
            OutputStream outputStreamOpenOutputStream = contentResolver.openOutputStream(uriInsert);
            FileInputStream fileInputStream = new FileInputStream(file);
            byte[] bArr = new byte[65536];
            while (true) {
                int i = fileInputStream.read(bArr);
                if (i <= 0) {
                    fileInputStream.close();
                    outputStreamOpenOutputStream.close();
                    logLine("copy saved to Downloads: " + file.getName());
                    this.ui.post(new Runnable() { // from class: com.msk.deviceaudit.MainActivity.21
                        @Override // java.lang.Runnable
                        public void run() {
                            MainActivity.this.toast("Also saved a copy in your Downloads folder");
                        }
                    });
                    return;
                }
                outputStreamOpenOutputStream.write(bArr, 0, i);
            }
        } catch (Throwable th) {
            logLine("downloads copy failed: " + th);
        }
    }

    private static String fullTrace(Throwable th) {
        try {
            java.io.StringWriter sw = new java.io.StringWriter();
            th.printStackTrace(new java.io.PrintWriter(sw));
            return sw.toString();
        } catch (Throwable ignored) {
            return th.toString();
        }
    }

    private void saveTraceFile(Throwable th) {
        try {
            File dir = getExternalFilesDir(null);
            if (dir == null) dir = getFilesDir();
            File f = new File(dir, "error_trace_" + new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(new Date()) + ".txt");
            FileOutputStream fo = new FileOutputStream(f);
            fo.write(fullTrace(th).getBytes("UTF-8"));
            fo.close();
            logLine("trace saved: " + f.getAbsolutePath());
        } catch (Throwable ignored) {
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void doAudit() throws IOException {
        String strRunTmp = "";
        final Engine engine = new Engine(this);
        try {
            strRunTmp = engine.runAll(new Engine.Progress() { // from class: com.msk.deviceaudit.MainActivity.11
                @Override // com.msk.deviceaudit.MainActivity.Engine.Progress
                public void update(String str) {
                    MainActivity.this.setStat(str);
                }
            });
        } catch (Throwable th) {
            logLine("FATAL: " + th);
            String trace = fullTrace(th);
            saveTraceFile(th);
            String hint = th.toString().contains("SecurityException")
                    ? "<p style='color:#ffb84d'>A protected phone API refused access mid-audit (vendor restriction). Sections are now fail-safe: re-run the audit — it will skip the failing section and still complete. The full trace has been saved (see below).</p>"
                    : "<p style='color:#ffb84d'>Unexpected error — full trace saved in the app folder (Android/data/com.msk.deviceaudit/files). Please share it with the developer.</p>";
            strRunTmp = "<h2>Audit failed (bug, not a verdict)</h2>" + hint
                    + "<pre style='white-space:pre-wrap'>" + esc(trace) + "</pre>";
        }
        final String strRunAll = strRunTmp;
        engine.tagActions();
        this.ui.post(new Runnable() { // from class: com.msk.deviceaudit.MainActivity.12
            @Override // java.lang.Runnable
            public void run() {
                String str;
                MainActivity.this.lastReportHtml = strRunAll;
                Engine unused = MainActivity.lastEngine = engine;
                MainActivity.this.web.loadDataWithBaseURL(null, strRunAll, "text/html", "utf-8", null);
                boolean failed = strRunAll.contains("Audit failed");
                MainActivity.this.setStat(failed
                        ? "AUDIT FAILED — a section crashed (vendor API refused). Trace saved; sections are now fail-safe, so try RUN AUDIT again."
                        : "Audit complete. " + engine.findingCount + " finding(s). See report below.");
                MainActivity.this.shareBtn.setEnabled(true);
                MainActivity.this.pdfBtn.setEnabled(true);
                MainActivity.this.fixBtn.setEnabled(true ^ engine.findings.isEmpty());
                MainActivity.this.vtBtn.setEnabled(true);
                Button button = MainActivity.this.fixBtn;
                if (engine.findings.isEmpty()) {
                    str = "FIX ISSUES";
                } else {
                    str = "FIX ISSUES (" + engine.findings.size() + ")";
                }
                button.setText(str);
                MainActivity.this.toast("Audit complete: " + engine.findingCount + " finding(s)");
            }
        });
        try {
            File externalFilesDir = getExternalFilesDir(null);
            if (externalFilesDir == null) {
                externalFilesDir = getFilesDir();
            }
            File file = new File(externalFilesDir, "audit_report_" + new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(new Date()) + ".html");
            FileOutputStream fileOutputStream = new FileOutputStream(file);
            fileOutputStream.write(strRunAll.getBytes("UTF-8"));
            fileOutputStream.close();
            this.lastReportFile = file;
            logLine("report saved: " + file.getAbsolutePath());
            File file2 = new File(externalFilesDir, "audit_data_" + new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(new Date()) + ".json");
            FileOutputStream fileOutputStream2 = new FileOutputStream(file2);
            fileOutputStream2.write(engine.buildJson().getBytes("UTF-8"));
            fileOutputStream2.close();
            this.lastJsonFile = file2;
            logLine("json evidence saved: " + file2.getAbsolutePath());
            Intent intent = getIntent();
            if (intent != null && intent.hasExtra("fixui")) {
                this.ui.post(new Runnable() { // from class: com.msk.deviceaudit.MainActivity.13
                    @Override // java.lang.Runnable
                    public void run() {
                        MainActivity.this.showFixer();
                    }
                });
            }
            if (intent != null && intent.hasExtra("fixact")) {
                final String stringExtra = intent.getStringExtra("fixact");
                new Thread(new Runnable() { // from class: com.msk.deviceaudit.MainActivity.14
                    @Override // java.lang.Runnable
                    public void run() {
                        try {
                            Thread.sleep(1500L);
                        } catch (InterruptedException unused) {
                        }
                        final Engine.Finding finding = new Engine.Finding("HIGH", "probe", "", "", "");
                        if (stringExtra.indexOf(58) >= 0) {
                            String str = stringExtra;
                            finding.actType = str.substring(0, str.indexOf(58));
                            String str2 = stringExtra;
                            finding.actPkg = str2.substring(str2.indexOf(58) + 1);
                        } else {
                            finding.actType = stringExtra;
                        }
                        MainActivity.this.ui.post(new Runnable() { // from class: com.msk.deviceaudit.MainActivity.14.1
                            @Override // java.lang.Runnable
                            public void run() {
                                 try { MainActivity.this.runAction(finding); } catch (Exception ex) { }
                            }
                        });
                    }
                }).start();
            }
            String stringExtraVtBase = getIntent() != null ? getIntent().getStringExtra("vtbase") : null;
            if (stringExtraVtBase != null) VTClient.setBase(this, stringExtraVtBase);
            String stringExtraVtKey = getIntent() != null ? getIntent().getStringExtra("vtkey") : null;
            if (stringExtraVtKey != null) VTClient.setKey(this, stringExtraVtKey);
            String stringExtraVtAuto = getIntent() != null ? getIntent().getStringExtra("vtauto") : null;
            String vtBaseOverride = getIntent() != null ? getIntent().getStringExtra("base") : null;
            if (vtBaseOverride != null) VTClient.setBase(this, vtBaseOverride);
            if (stringExtraVtAuto != null) VTClient.setVtAuto(this, "1".equals(stringExtraVtAuto));
            String stringExtra2 = getIntent() != null ? getIntent().getStringExtra("fmt") : null;
            if (stringExtra2 != null) {
                File fileMakeReportFile; try { fileMakeReportFile = makeReportFile(stringExtra2, strRunAll); } catch (IOException ioex) { fileMakeReportFile = null; }
                logLine("test-hook generated: " + fileMakeReportFile.getName() + " (" + fileMakeReportFile.length() + " bytes)");
            }
        } catch (Exception e) {
            logLine("report save failed: " + e);
        }
        logLine("=== AUDIT END ===");
    }

    private int dp(int i) {
        return Math.round(i * getResources().getDisplayMetrics().density);
    }

    static String esc(String str) {
        return str == null ? "" : str.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void fireShare(File file, String str) throws IOException {
        try {
            Uri uriBuild = new Uri.Builder().scheme("content").authority(AUTHORITY).appendPath("report").appendPath(file.getName()).build();
            Intent intent = new Intent("android.intent.action.SEND");
            intent.setType(str);
            intent.putExtra("android.intent.extra.SUBJECT", "MSK Device Audit report (metadata only)");
            intent.putExtra("android.intent.extra.STREAM", uriBuild);
            intent.addFlags(1);
            Intent intentCreateChooser = Intent.createChooser(intent, "Send report via");
            intentCreateChooser.addFlags(1);
            startActivity(intentCreateChooser);
            logLine("share sheet opened for: " + uriBuild);
        } catch (Throwable th) {
            toast("Share failed: " + th);
            logLine("share failed: " + th);
        }
    }

    private static String fixLabel(String str) {
        if (str == null) {
            return null;
        }
        if ("uninstall".equals(str)) {
            return "UNINSTALL APP";
        }
        if ("details".equals(str)) {
            return "OPEN APP INFO";
        }
        if ("hidden".equals(str)) {
            return "OPEN LIST";
        }
        if ("sideloaded".equals(str)) {
            return "REVIEW / CLEAN UP";
        }
        if ("accessibility".equals(str)) {
            return "OPEN ACCESSIBILITY SETTINGS";
        }
        if ("notif".equals(str)) {
            return "OPEN NOTIFICATION ACCESS";
        }
        if ("vpn".equals(str)) {
            return "OPEN VPN SETTINGS";
        }
        if ("dev".equals(str)) {
            return "OPEN DEVELOPER OPTIONS";
        }
        if ("admin".equals(str)) {
            return "OPEN DEVICE ADMIN SETTINGS";
        }
        return null;
    }

    private String htmlToText(String str) {
        String strReplace = str.replaceAll("(?is)<style[^>]*>.*?</style>", "").replaceAll("(?is)<script[^>]*>.*?</script>", "").replaceAll("(?i)<div class='msk'>[^<]*</div>", "").replaceAll("(?i)<h1[^>]*>", "\n").replaceAll("(?i)<h2[^>]*>", "\n\n=== ").replaceAll("(?i)<h3[^>]*>", "\n\n-- ").replaceAll("(?i)</(h1|h2|h3)>", "\n").replaceAll("(?i)<p class='c'[^>]*>", "\n[CRITICAL] ").replaceAll("(?i)<p class='h'[^>]*>", "\n[HIGH] ").replaceAll("(?i)<p class='m'[^>]*>", "\n[MEDIUM] ").replaceAll("(?i)<p class='i'[^>]*>", "\n[INFO] ").replaceAll("(?i)</p>", "\n").replaceAll("(?i)<tr[^>]*>", "\n").replaceAll("(?i)</t[dh]>", " |").replaceAll("(?i)<table[^>]*>", "\n").replaceAll("(?i)</table>", "\n").replaceAll("(?i)<br[^>]*>", "\n").replaceAll("(?i)<[^>]+>", "").replace("&amp;", "&").replace("&lt;", "<").replace("&gt;", ">").replace("&#39;", "'").replace("&quot;", "\"").replace("&nbsp;", " ");
        StringBuilder sb = new StringBuilder();
        for (String str2 : strReplace.split("\n", -1)) {
            String strReplaceAll = str2.replaceAll("\\s+$", "");
            while (strReplaceAll.endsWith("|")) {
                strReplaceAll = strReplaceAll.substring(0, strReplaceAll.length() - 1);
            }
            String strReplaceAll2 = strReplaceAll.replaceAll("\\s+$", "");
            if (!strReplaceAll2.isEmpty() || sb.length() <= 0 || sb.charAt(sb.length() - 1) != '\n') {
                sb.append(strReplaceAll2);
                sb.append('\n');
            }
        }
        return sb.toString();
    }

    private String intro() {
        return "<html><body style='background:#0a0d12;color:#dfe7f1;font-family:sans-serif;padding:14px;line-height:1.5'><div style='color:#9C86CE;font-weight:bold;font-size:15px;letter-spacing:2px'>MSK</div><h2 style='color:#FBBC94;margin:2px 0 8px 0'>MSK Device Audit <span style='font-size:11px;color:#9C86CE'>v" + ver() + "</span></h2><p style='color:#9aa7b4;font-size:12px;margin-top:0'>by Mohammed Shehzad</p><p>This is a <b>read-only, offline</b> diagnostic. It works <b>fully offline by default</b>. The optional VirusTotal module is the ONLY network feature — off until you enable it, and even then it sends only app SHA-256 identifiers (never files, never personal data). It reports <b>metadata only</b>: package names, installers, times, permissions, settings — never message/photo/contact content.</p><p><b>RUN AUDIT</b> checks: stalkerware indicator matches (package + signing-certificate), root-related packages &amp; binaries and disabled security/update agents (heuristics ported from Amnesty's MVT), device admins, accessibility services, notification listeners, overlay apps, hidden (launcherless) apps, sideloaded apps, dangerous permission combos, default SMS/dialer/keyboard, battery-optimization exemptions, VPN apps, developer-options state, battery health snapshot, plus an SHA-256 hash manifest of every user APK for off-device VirusTotal lookups.</p><p><b>USAGE ACCESS</b> (optional) unlocks per-app usage and standby-bucket analysis — the best on-device clue for battery drain.</p><p style='color:#9aa7b4;font-size:12px'>Checks that need ADB or vendor menus (Knox, bootloader, SELinux, network capture) are listed as a manual checklist at the end of the report. Indicators: Coalition Against Stalkerware (stalkerware-indicators, 2026-11 snapshot). This tool reports findings; it never claims a device is 'clean'.</p><p style='color:#5c6773;font-size:11px;margin-top:18px'>© 2026 Mohammed Shehzad (MSK) · Privacy pledge &amp; license shown at first launch · see report footer for attributions.</p></body></html>";
    }

    private String licensePage() {
        return "<html><body style='background:#0a0d12;color:#dfe7f1;font-family:sans-serif;padding:14px;line-height:1.5'><div style='color:#9C86CE;font-weight:bold;font-size:15px;letter-spacing:2px'>MSK</div><h2 style='color:#FBBC94;margin:2px 0 8px 0'>Privacy Pledge &amp; License</h2><p style='color:#9aa7b4;font-size:12px;margin-top:0'>MSK Device Audit v" + ver() + "· by Mohammed Shehzad · first-launch agreement</p><h3 style='color:#9C86CE'>1 · Privacy pledge (my promises to you)</h3><p>• <b>Offline by default.</b> Every core check runs on-device. The <b>optional</b> VirusTotal module (disabled until you paste your own free API key) is the only networking: it sends nothing but app SHA-256 identifiers to virustotal.com over HTTPS — never files, never personal data.<br>• <b>Metadata only.</b> It reads package names, installers, timestamps, permissions and system settings. It never reads your messages, photos, contacts, passwords or files.<br>• <b>Read-only.</b> It changes nothing, deletes nothing, installs nothing. Every check is written to an on-device audit log you can review.<br>• <b>Your data stays on the device.</b> The report is stored locally and only leaves the phone if YOU tap SHARE REPORT.<br>• <b>Uninstall = gone.</b> Removing the app deletes its report, log and every trace of it.</p><h3 style='color:#9C86CE'>2 · Copyright &amp; license</h3><p>App design, code and branding © 2026 <b>Mohammed Shehzad (MSK)</b>. All rights reserved. Permission is granted, free of charge, to install and run this app on devices you own or are authorised to audit, for personal, family and defensive-security purposes. It may not be sold or rebranded. THE SOFTWARE IS PROVIDED \"AS IS\", WITHOUT WARRANTY OF ANY KIND. Audit results are indicative, not forensic proof; absence of findings is never proof that a device is clean.</p><h3 style='color:#9C86CE'>3 · Open-source components &amp; attributions</h3><p style='font-size:12.5px'>• Stalkerware indicators: <b>Coalition Against Stalkerware</b> — github.com/AssoEchap/stalkerware-indicators (2026-11 snapshot), © their authors; redistributed offline with attribution.<br>• Detection heuristics (root packages, security-agent tamper signs, browser installers): ported from <b>Mobile Verification Toolkit (MVT)</b> © The MVT Authors / Amnesty International — mvt.re (MVT License 1.1). MVT itself is NOT bundled; the full PC-side toolkit is used separately.<br>• Knowledge base informing the checks: Vyber07/cyber-security dataset (Apache-2.0).<br>• Android platform APIs © The Android Open Source Project (Apache-2.0).<br>• Optional VirusTotal reputation lookups use the public VirusTotal API v3 (free tier, hash lookups only). VirusTotal is a trademark of Google LLC; results © their respective engines.<br>• Offline intel pack: abuse.ch MalwareBazaar feeds (CC0, when present) + Coalition Against Stalkerware indicators.</p><h3 style='color:#9C86CE'>4 · Your agreement</h3><p>By tapping <b>I AGREE</b> you confirm: (a) you accept this pledge and license, (b) you own or are authorised to audit this device, (c) you understand results are advisory. Tap <b>I AGREE</b> below to unlock the audit.</p><p style='color:#5c6773;font-size:11px'>MSK Device Audit · built with care · report footers carry this notice too</p></body></html>";
    }

    private boolean licensed() {
        return prefs().getBoolean("license_v1_accepted", false);
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void logLine(String str) {
 try {
        try {
            FileOutputStream fileOutputStream = new FileOutputStream(new File(getFilesDir(), "audit_log.txt"), true);
            fileOutputStream.write((TS.format(new Date()) + "  " + str + "\n").getBytes("UTF-8"));
            fileOutputStream.close();
        } catch (Exception unused) {
        }
    } catch (Throwable ignored) { }
}

    private File makeReportFile(String str) throws Exception {
        return makeReportFile(str, this.lastReportHtml);
    }

    /* JADX INFO: Access modifiers changed from: private */
    public File makeReportFile(String str, String str2) throws Exception {
        if (str2 == null) {
            throw new IllegalStateException("no report generated yet");
        }
        if ("html".equals(str)) {
            return this.lastReportFile;
        }
        File file = null;
        if ("json".equals(str)) {
            File file2 = this.lastJsonFile;
            if (file2 != null) {
                return file2;
            }
            File externalFilesDir = getExternalFilesDir(null);
            File[] fileArrListFiles = externalFilesDir == null ? new File[0] : externalFilesDir.listFiles();
            if (fileArrListFiles != null) {
                for (File file3 : fileArrListFiles) {
                    if (file3.getName().startsWith("audit_data_") && file3.getName().endsWith(".json") && (file == null || file3.lastModified() > file.lastModified())) {
                        file = file3;
                    }
                }
            }
            if (file != null) {
                return file;
            }
            throw new IllegalStateException("no JSON export yet");
        }
        String strHtmlToText = htmlToText(str2);
        File externalFilesDir2 = getExternalFilesDir(null);
        if (externalFilesDir2 == null) {
            externalFilesDir2 = getFilesDir();
        }
        File file4 = new File(externalFilesDir2, "audit_report_" + new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(new Date()) + "." + str);
        if ("txt".equals(str)) {
            FileOutputStream fileOutputStream = new FileOutputStream(file4);
            fileOutputStream.write(strHtmlToText.getBytes("UTF-8"));
            fileOutputStream.close();
        } else {
            writePdf(strHtmlToText, file4);
        }
        logLine("report generated: " + file4.getName() + " (" + file4.length() + " bytes)");
        return file4;
    }

    private Button mkBtn(String str) {
        Button button = new Button(this);
        button.setText(com.msk.deviceaudit.hw.L.t(this, str));
        button.setTextSize(12.0f);
        LinearLayout.LayoutParams layoutParams = new LinearLayout.LayoutParams(0, -2, 1.0f);
        layoutParams.setMargins(dp(3), 0, dp(3), 0);
        button.setLayoutParams(layoutParams);
        return button;
    }

    private Paint mkPaint(float f, int i, boolean z) {
        Paint paint = new Paint(1);
        paint.setTextSize(f);
        paint.setColor(i);
        paint.setFakeBoldText(z);
        return paint;
    }

    private Paint paintFor(String str, Paint paint, Paint paint2, Paint paint3, Paint paint4, Paint paint5, Paint paint6, Paint paint7, Paint paint8) {
        return str.startsWith("=== ") ? paint2 : str.startsWith("-- ") ? paint3 : str.startsWith("[CRITICAL]") ? paint5 : str.startsWith("[HIGH]") ? paint6 : str.startsWith("[MEDIUM]") ? paint7 : str.startsWith("[INFO]") ? paint8 : (!str.contains("Device Audit report") || str.length() >= 40) ? paint4 : paint;
    }

    private SharedPreferences prefs() {
        return getSharedPreferences("msk_device_audit", 0);
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void runAction(Engine.Finding finding) throws IOException {
        String str;
        String str2 = finding.actType;
        try {
            if ("uninstall".equals(str2)) {
                startActivity(new Intent("android.intent.action.DELETE", Uri.parse("package:" + finding.actPkg)));
            } else if ("details".equals(str2)) {
                startActivity(new Intent("android.settings.APPLICATION_DETAILS_SETTINGS", Uri.parse("package:" + finding.actPkg)));
            } else if ("accessibility".equals(str2)) {
                startActivity(new Intent("android.settings.ACCESSIBILITY_SETTINGS"));
            } else if ("notif".equals(str2)) {
                startActivity(new Intent("android.settings.NOTIFICATION_LISTENER_SETTINGS"));
            } else if ("vpn".equals(str2)) {
                try {
                    startActivity(new Intent("android.settings.VPN_SETTINGS"));
                } catch (Throwable unused) {
                    startActivity(new Intent("android.settings.WIRELESS_SETTINGS"));
                }
            } else if ("dev".equals(str2)) {
                try {
                    startActivity(new Intent("android.settings.APPLICATION_DEVELOPMENT_SETTINGS"));
                } catch (Throwable unused2) {
                    startActivity(new Intent("android.settings.APPLICATION_SETTINGS"));
                }
            } else if ("admin".equals(str2)) {
                try {
                    startActivity(new Intent("android.settings.SECURITY_SETTINGS"));
                } catch (Throwable unused3) {
                    startActivity(new Intent("android.settings.APPLICATION_SETTINGS"));
                }
            } else if ("sideloaded".equals(str2)) {
                showSideloadList();
            } else if (!"hidden".equals(str2)) {
                return;
            } else {
                startActivity(new Intent("android.settings.APPLICATION_SETTINGS"));
            }
            finding.acted = true;
            StringBuilder sb = new StringBuilder("REMEDIATION: ");
            sb.append(str2);
            if (finding.actPkg != null) {
                str = " " + finding.actPkg;
            } else {
                str = "";
            }
            sb.append(str);
            logLine(sb.toString());
            toast("Confirm in the system screen that just opened");
        } catch (Throwable th) {
            logLine("remediation failed: " + th);
            toast("Could not open: " + th.getMessage());
        }
    }

    private void saveAndShare(String str) throws IOException {
        try {
            File fileMakeReportFile = makeReportFile(str);
            String str2 = "txt".equals(str) ? "text/plain" : "pdf".equals(str) ? "application/pdf" : "json".equals(str) ? "application/json" : "text/html";
            Uri uriBuild = new Uri.Builder().scheme("content").authority(AUTHORITY).appendPath("report").appendPath(fileMakeReportFile.getName()).build();
            Intent intent = new Intent("android.intent.action.SEND");
            intent.setType(str2);
            intent.putExtra("android.intent.extra.SUBJECT", "MSK Device Audit report (metadata only)");
            intent.putExtra("android.intent.extra.TEXT", "MSK Device Audit v" + ver() + " audit report - read-only, offline, metadata only. Generated " + TS.format(new Date()) + ".");
            intent.putExtra("android.intent.extra.STREAM", uriBuild);
            intent.addFlags(1);
            Intent intentCreateChooser = Intent.createChooser(intent, "Share audit report");
            intentCreateChooser.addFlags(1);
            startActivity(intentCreateChooser);
            toast("Saved " + fileMakeReportFile.getName() + " - pick an app to send it");
            StringBuilder sb = new StringBuilder("report shared via provider URI: ");
            sb.append(uriBuild);
            logLine(sb.toString());
        } catch (Throwable th) {
            toast("Share failed: " + th);
            logLine("share failed: " + th);
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void setStat(final String str) {
        this.ui.post(new Runnable() { // from class: com.msk.deviceaudit.MainActivity.9
            @Override // java.lang.Runnable
            public void run() {
                MainActivity.this.status.setText(str);
            }
        });
    }

    private static int sevColor(String str) {
        if ("CRITICAL".equals(str)) {
            return -30080;
        }
        if ("HIGH".equals(str)) {
            return -18611;
        }
        if ("SUSPICIOUS".equals(str)) {
            return -3238952;
        }
        return "MEDIUM".equals(str) ? -7288071 : -5908825;
    }

    /* JADX INFO: Access modifiers changed from: private */
    public static int sevRank(String str) {
        if ("CRITICAL".equals(str)) {
            return 0;
        }
        if ("HIGH".equals(str)) {
            return 1;
        }
        if ("SUSPICIOUS".equals(str)) {
            return 2;
        }
        return "MEDIUM".equals(str) ? 3 : 4;
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void shareReport(final String str) {
        if (this.lastReportHtml == null) {
            toast("Run the audit first");
            return;
        }
        this.shareBtn.setEnabled(false);
        this.pdfBtn.setEnabled(false);
        StringBuilder sb = new StringBuilder("Preparing ");
        sb.append("pdf".equals(str) ? "PDF" : "TXT");
        sb.append(" file — a few seconds on large reports, please wait...");
        setStat(sb.toString());
        final String str2 = this.lastReportHtml;
        new Thread(new Runnable() { // from class: com.msk.deviceaudit.MainActivity.20
            @Override // java.lang.Runnable
            public void run() {
                try {
                    final File fileMakeReportFile = MainActivity.this.makeReportFile(str, str2);
                    MainActivity.this.copyToDownloads(fileMakeReportFile);
                    MainActivity.this.ui.post(new Runnable() { // from class: com.msk.deviceaudit.MainActivity.20.1
                        @Override // java.lang.Runnable
                        public void run() {
                            MainActivity.this.shareBtn.setEnabled(true);
                            MainActivity.this.pdfBtn.setEnabled(true);
                            MainActivity.this.setStat("Report ready — pick an app below to send it.");
                            try { MainActivity.this.fireShare(fileMakeReportFile, "pdf".equals(str) ? "application/pdf" : "text/plain"); } catch (Exception ex) { }
                        }
                    });
                } catch (Throwable th) {
                    MainActivity.this.logLine("share failed: " + th);
                    MainActivity.this.ui.post(new Runnable() { // from class: com.msk.deviceaudit.MainActivity.20.2
                        @Override // java.lang.Runnable
                        public void run() {
                            MainActivity.this.shareBtn.setEnabled(true);
                            MainActivity.this.pdfBtn.setEnabled(true);
                            MainActivity.this.setStat("Share failed: " + th);
                        }
                    });
                }
            }
        }, "report-export").start();
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void showFixer() {
        AppAccessFixer.show(this);
    }

    /* ==== v1.6.1 guided fix queue: open each selected app's settings page in sequence;
       BACK from one app auto-opens the next (Android does not allow silent revocation) ==== */
    java.util.List<String> fixQueue = null;
    int fixQueueIdx = 0;
    boolean fixQueueActive = false;

    public void startFixQueue(java.util.List<String> pkgs) {
        if (pkgs == null || pkgs.isEmpty()) {
            toast("Tick at least one app first");
            return;
        }
        this.fixQueue = pkgs;
        this.fixQueueIdx = 0;
        this.fixQueueActive = true;
        openQueueCurrent();
    }

    private void openQueueCurrent() {
        String pkg = fixQueue.get(fixQueueIdx);
        boolean last = fixQueueIdx == fixQueue.size() - 1;
        toast("App " + (fixQueueIdx + 1) + " of " + fixQueue.size() + ": " + pkg
                + (last ? " (last one)" : " — when done press BACK for the next"));
        try {
            startActivity(new Intent("android.settings.APPLICATION_DETAILS_SETTINGS", Uri.parse("package:" + pkg)));
        } catch (Throwable t) {
            toast("Cannot open app settings: " + t);
            fixQueueActive = false;
        }
    }

    @Override
    public void onResume() {
        super.onResume();
        if (fixQueueActive && fixQueue != null) {
            fixQueueIdx++;
            if (fixQueueIdx >= fixQueue.size()) {
                fixQueueActive = false;
                toast("Fix queue finished — RUN AUDIT again to confirm the changes");
            } else {
                openQueueCurrent();
            }
        }
    }

    private void showSideloadList() {
        Engine engine = lastEngine;
        List<String[]> list = engine != null ? engine.sideList : null;
        if (list == null || list.isEmpty()) {
            toast("No sideloaded app list available - re-run audit");
            return;
        }
        ScrollView scrollView = new ScrollView(this);
        LinearLayout linearLayout = new LinearLayout(this);
        linearLayout.setOrientation(1);
        int i = (int) (getResources().getDisplayMetrics().density * 10.0f);
        linearLayout.setPadding(i, i, i, i);
        linearLayout.setBackgroundColor(-16118510);
        for (final String[] strArr : list) {
            LinearLayout linearLayout2 = new LinearLayout(this);
            linearLayout2.setOrientation(0);
            linearLayout2.setPadding(0, i / 2, 0, 0);
            TextView textView = new TextView(this);
            StringBuilder sb = new StringBuilder();
            String str = strArr[1];
            if (str == null) {
                str = strArr[0];
            }
            sb.append(str);
            sb.append("\n");
            sb.append(strArr[0]);
            textView.setText(sb.toString());
            textView.setTextColor(-2103311);
            textView.setTextSize(13.0f);
            textView.setLayoutParams(new LinearLayout.LayoutParams(0, -2, 1.0f));
            linearLayout2.addView(textView);
            Button button = new Button(this);
            button.setText("UNINSTALL");
            button.setOnClickListener(new View.OnClickListener() { // from class: com.msk.deviceaudit.MainActivity.18
                @Override // android.view.View.OnClickListener
                public void onClick(View view) {
                    try {
                        MainActivity.this.startActivity(new Intent("android.intent.action.DELETE", Uri.parse("package:" + strArr[0])));
                        MainActivity.this.logLine("REMEDIATION: uninstall requested: " + strArr[0]);
                    } catch (Throwable th) {
                        MainActivity.this.toast("Failed: " + th.getMessage());
                    }
                }
            });
            linearLayout2.addView(button);
            linearLayout.addView(linearLayout2);
        }
        scrollView.addView(linearLayout);
        new AlertDialog.Builder(this).setTitle("Sideloaded apps - uninstall anything you don't recognise").setView(scrollView).setPositiveButton("Close", new DialogInterface.OnClickListener() { // from class: com.msk.deviceaudit.MainActivity.19
            @Override // android.content.DialogInterface.OnClickListener
            public void onClick(DialogInterface dialogInterface, int i2) {
                dialogInterface.dismiss();
            }
        }).show();
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void startAudit() throws IOException {
        setStat("Running audit…");
        this.shareBtn.setEnabled(false);
        this.pdfBtn.setEnabled(false);
        logLine("=== AUDIT RUN " + TS.format(new Date()) + " ===");
        new Thread(new Runnable() { // from class: com.msk.deviceaudit.MainActivity.10
            @Override // java.lang.Runnable
            public void run() {
                 try { MainActivity.this.doAudit(); } catch (Exception ex) { }
            }
        }).start();
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void toast(final String str) {
        this.ui.post(new Runnable() { // from class: com.msk.deviceaudit.MainActivity.8
            @Override // java.lang.Runnable
            public void run() {
                Toast.makeText(MainActivity.this, str, 1).show();
            }
        });
    }

    static String ver() {
        return VER;
    }

    /* JADX WARN: Removed duplicated region for block: B:17:0x00ed  */
    /*
        Code decompiled incorrectly, please refer to instructions dump.
    */
    private void writePdf(String str, File file) throws Exception {
        boolean z;
        PdfDocument.Page page;
        int i;
        float f;
        int i2;
        int i3;
        String[] strArr;
        ArrayList arrayList;
        Paint paint;
        Paint paint2;
        int i4;
        PdfDocument pdfDocument = new PdfDocument();
        Paint paintMkPaint = mkPaint(15.0f, -15460321, true);
        Paint paintMkPaint2 = mkPaint(12.0f, -9809976, true);
        Paint paintMkPaint3 = mkPaint(10.0f, -13156017, true);
        int i5 = 0;
        Paint paintMkPaint4 = mkPaint(8.6f, -14473168, false);
        Paint paintMkPaint5 = mkPaint(8.6f, -5036514, true);
        Paint paintMkPaint6 = mkPaint(8.6f, -6657536, true);
        Paint paintMkPaint7 = mkPaint(8.6f, -16033840, true);
        Paint paintMkPaint8 = mkPaint(8.6f, -15438802, true);
        Paint paintMkPaint9 = mkPaint(7.5f, -6642771, false);
        ArrayList arrayList2 = new ArrayList();
        String[] strArrSplit = str.split("\n", -1);
        int length = strArrSplit.length;
        int i6 = 0;
        while (i6 < length) {
            String str2 = strArrSplit[i6];
            if (str2.isEmpty()) {
                arrayList2.add(str2);
                i2 = i6;
                i3 = length;
                strArr = strArrSplit;
                arrayList = arrayList2;
                i4 = i5;
                paint = paintMkPaint2;
                paint2 = paintMkPaint9;
            } else {
                Paint paint3 = paintMkPaint2;
                i2 = i6;
                i3 = length;
                strArr = strArrSplit;
                arrayList = arrayList2;
                paint = paintMkPaint2;
                paint2 = paintMkPaint9;
                i4 = i5;
                Paint paintPaintFor = paintFor(str2, paintMkPaint, paint3, paintMkPaint3, paintMkPaint4, paintMkPaint5, paintMkPaint6, paintMkPaint7, paintMkPaint8);
                if (paintPaintFor.measureText(str2) <= 511.0f) {
                    arrayList.add(str2);
                } else {
                    String[] strArrSplit2 = str2.split(" ");
                    StringBuilder sb = new StringBuilder();
                    int length2 = strArrSplit2.length;
                    for (int i7 = i4; i7 < length2; i7++) {
                        String str3 = strArrSplit2[i7];
                        if (sb.length() > 0) {
                            if (paintPaintFor.measureText(((Object) sb) + " " + str3) > 511.0f) {
                                arrayList.add(sb.toString());
                                sb = new StringBuilder(str3);
                            } else if (sb.length() > 0) {
                                sb.append(' ');
                                sb.append(str3);
                            } else {
                                sb.append(str3);
                            }
                        }
                    }
                    if (sb.length() > 0) {
                        arrayList.add(sb.toString());
                    }
                }
            }
            i6 = i2 + 1;
            arrayList2 = arrayList;
            paintMkPaint9 = paint2;
            length = i3;
            strArrSplit = strArr;
            paintMkPaint2 = paint;
            i5 = i4;
        }
        Paint paint4 = paintMkPaint2;
        Paint paint5 = paintMkPaint9;
        Iterator it = arrayList2.iterator();
        PdfDocument.Page page2 = null;
        float textSize = 0.0f;
        Canvas canvas = null;
        while (it.hasNext()) {
            String str4 = (String) it.next();
            if (page2 == null || textSize > 782.0f) {
                if (page2 != null) {
                    canvas.drawText("MSK Device Audit · by Mohammed Shehzad · page " + i5, 42.0f, 821.0f, paint5);
                    pdfDocument.finishPage(page2);
                }
                int i8 = i5 + 1;
                PdfDocument.Page pageStartPage = pdfDocument.startPage(new PdfDocument.PageInfo.Builder(595, 842, i8).create());
                canvas = pageStartPage.getCanvas();
                z = true;
                if (i8 > 1) {
                    canvas.drawText("MSK Device Audit (continued)", 42.0f, 42.0f, paintMkPaint3);
                    page = pageStartPage;
                    f = 57.0f;
                    i = i8;
                } else {
                    page = pageStartPage;
                    i = i8;
                    f = 42.0f;
                }
            } else {
                page = page2;
                f = textSize;
                i = i5;
                z = true;
            }
            Canvas canvas2 = canvas;
            if (str4.isEmpty()) {
                textSize = f + 5.0f;
                canvas = canvas2;
                page2 = page;
                i5 = i;
            } else {
                Paint paintPaintFor2 = paintFor(str4, paintMkPaint, paint4, paintMkPaint3, paintMkPaint4, paintMkPaint5, paintMkPaint6, paintMkPaint7, paintMkPaint8);
                canvas2.drawText(str4, 42.0f, f + paintPaintFor2.getTextSize(), paintPaintFor2);
                textSize = f + (paintPaintFor2.getTextSize() * 1.38f);
                it = it;
                canvas = canvas2;
                page2 = page;
                i5 = i;
                paintMkPaint = paintMkPaint;
            }
        }
        if (page2 != null) {
            canvas.drawText("MSK Device Audit · by Mohammed Shehzad · page " + i5, 42.0f, 821.0f, paint5);
            pdfDocument.finishPage(page2);
        }
        FileOutputStream fileOutputStream = new FileOutputStream(file);
        pdfDocument.writeTo(fileOutputStream);
        fileOutputStream.close();
        pdfDocument.close();
    }

    @Override // android.app.Activity
    protected void onCreate(Bundle bundle) {
        super.onCreate(bundle);
        setTheme(android.R.style.Theme_Material_NoActionBar);
        LinearLayout linearLayout = new LinearLayout(this);
        linearLayout.setOrientation(1);
        int iDp = dp(10);
        linearLayout.setPadding(iDp, iDp * 2, iDp, iDp);
        TextView textView = new TextView(this);
        textView.setText("MSK Device Audit");
        textView.setTextSize(21.0f);
        textView.setTypeface(null, 1);
        textView.setTextColor(-6519090);
        linearLayout.addView(textView);
        TextView textView2 = new TextView(this);
        textView2.setText("by Mohammed Shehzad · offline · metadata only · no network permission");
        textView2.setTextSize(12.0f);
        textView2.setTextColor(-6641740);
        linearLayout.addView(textView2);
        TextView textView3 = new TextView(this);
        this.status = textView3;
        textView3.setText("First launch: please read the privacy pledge & license, then tap AGREE.");
        this.status.setTextSize(13.0f);
        this.status.setTextColor(-279404);
        this.status.setPadding(0, iDp, 0, iDp);
        linearLayout.addView(this.status);
        LinearLayout linearLayout2 = new LinearLayout(this);
        linearLayout2.setOrientation(0);
        Button buttonMkBtn = mkBtn("RUN AUDIT");
        this.runBtn = buttonMkBtn;
        buttonMkBtn.setOnClickListener(new View.OnClickListener() { // from class: com.msk.deviceaudit.MainActivity.1
            @Override // android.view.View.OnClickListener
            public void onClick(View view) {
                 try { MainActivity.this.startAudit(); } catch (Exception ex) { }
            }
        });
        Button buttonMkBtn2 = mkBtn("USAGE ACCESS");
        this.usageBtn = buttonMkBtn2;
        buttonMkBtn2.setOnClickListener(new View.OnClickListener() { // from class: com.msk.deviceaudit.MainActivity.2
            @Override // android.view.View.OnClickListener
            public void onClick(View view) {
                try {
                    MainActivity.this.startActivity(new Intent("android.settings.USAGE_ACCESS_SETTINGS"));
                } catch (Exception unused) {
                    MainActivity.this.toast("Cannot open usage-access settings on this device");
                }
            }
        });
        Button buttonMkBtn3 = mkBtn("FIX ISSUES");
        this.fixBtn = buttonMkBtn3;
        buttonMkBtn3.setEnabled(false);
        this.fixBtn.setOnClickListener(new View.OnClickListener() { // from class: com.msk.deviceaudit.MainActivity.3
            @Override // android.view.View.OnClickListener
            public void onClick(View view) {
                MainActivity.this.showFixer();
            }
        });
        this.shareBtn = mkBtn("SHARE REPORT");
        Button buttonMkBtn4 = mkBtn("SAVE AS PDF");
        this.pdfBtn = buttonMkBtn4;
        buttonMkBtn4.setEnabled(false);
        this.shareBtn.setEnabled(false);
        this.shareBtn.setOnClickListener(new View.OnClickListener() { // from class: com.msk.deviceaudit.MainActivity.4
            @Override // android.view.View.OnClickListener
            public void onClick(View view) {
                MainActivity.this.shareReport("txt");
            }
        });
        this.pdfBtn.setOnClickListener(new View.OnClickListener() { // from class: com.msk.deviceaudit.MainActivity.5
            @Override // android.view.View.OnClickListener
            public void onClick(View view) {
                MainActivity.this.shareReport("pdf");
            }
        });
        Button buttonMkBtn5 = mkBtn("I AGREE");
        this.agreeBtn = buttonMkBtn5;
        buttonMkBtn5.setOnClickListener(new View.OnClickListener() { // from class: com.msk.deviceaudit.MainActivity.6
            @Override // android.view.View.OnClickListener
            public void onClick(View view) {
                 try { MainActivity.this.acceptLicense(); } catch (Exception ex) { }
            }
        });
        linearLayout2.addView(this.runBtn);
        linearLayout2.addView(this.usageBtn);
        linearLayout2.addView(this.fixBtn);
        Button buttonVt = mkBtn("VIRUSTOTAL");
        this.vtBtn = buttonVt;
        buttonVt.setEnabled(false);
        buttonVt.setOnClickListener(new View.OnClickListener() { // from class: com.msk.deviceaudit.MainActivity.VT
            @Override // android.view.View.OnClickListener
            public void onClick(View view) {
                MainActivity.this.showVtDialog();
            }
        });
        linearLayout2.addView(buttonVt);
        linearLayout2.addView(this.shareBtn);
        linearLayout2.addView(this.pdfBtn);
        linearLayout2.addView(this.agreeBtn);
        linearLayout.addView(linearLayout2);
        Button buttonHw = mkBtn("HARDWARE TEST");
        this.hwBtn = buttonHw;
        buttonHw.setEnabled(false);
        Button buttonLang = mkBtn("\ud83c\udf10 LANGUAGE / \u092d\u093e\u0937\u093e / \u0632\u0628\u0627\u0646 / \u8bed\u8a00");
        buttonLang.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View view) {
                com.msk.deviceaudit.hw.L.showPicker(MainActivity.this);
            }
        });
        LinearLayout.LayoutParams lpLang = new LinearLayout.LayoutParams(-1, -2);
        lpLang.setMargins(dp(3), dp(6), dp(3), 0);
        buttonLang.setLayoutParams(lpLang);
        linearLayout.addView(buttonLang);
        buttonHw.setOnClickListener(new View.OnClickListener() { // from class: com.msk.deviceaudit.MainActivity.HW
            @Override // android.view.View.OnClickListener
            public void onClick(View view) {
                MainActivity.this.startActivity(new Intent(MainActivity.this, com.msk.deviceaudit.hw.HardwareTestActivity.class));
            }
        });
        LinearLayout.LayoutParams lpHw = new LinearLayout.LayoutParams(-1, -2);
        lpHw.setMargins(dp(3), dp(6), dp(3), 0);
        buttonHw.setLayoutParams(lpHw);
        linearLayout.addView(buttonHw);
        WebView webView = new WebView(this);
        this.web = webView;
        webView.setBackgroundColor(-16118510);
        linearLayout.addView(this.web, new LinearLayout.LayoutParams(-1, 0, 1.0f));
        setContentView(linearLayout);
        refreshVer();
        applyLicenseState();
        logLine("app opened (v" + ver() + ")");
        if ("1".equals(getIntent().getStringExtra("auto")) && licensed()) {
            this.ui.post(new Runnable() { // from class: com.msk.deviceaudit.MainActivity.7
                @Override // java.lang.Runnable
                public void run() {
                     try { MainActivity.this.startAudit(); } catch (Exception ex) { }
                }
            });
        }
    }

    void showVtDialog() {
        android.app.AlertDialog.Builder b = new android.app.AlertDialog.Builder(this);
        b.setTitle("VirusTotal (optional)");
        ScrollView sv = new ScrollView(this);
        LinearLayout ll = new LinearLayout(this);
        ll.setOrientation(LinearLayout.VERTICAL);
        int pd = dp(12);
        ll.setPadding(pd, pd, pd, pd);
        TextView tv = new TextView(this);
        boolean hasKey = VTClient.key(this) != null;
        tv.setText(hasKey
                ? "API key saved. Daily lookups used: " + VTClient.todayCount(this) + "/500.\n\nAuto-scan during audit checks sideloaded, flagged and permission-heavy apps (1 app per ~16 s on the free tier; results cached 7 days)."
                : "Optional: query virustotal.com for every installed app's detection ratio (the famous \u201cn/70 engines\u201d verdict). FREE API key: register at virustotal.com → profile → API key, then paste it here.\n\nPRIVACY: only app SHA-256 identifiers are sent over HTTPS — never files, never personal data. Without a key the app stays 100% offline.");
        tv.setTextSize(13.0f);
        ll.addView(tv);
        final EditText et = new EditText(this);
        et.setHint(hasKey ? "API key saved (paste to replace)" : "Paste VirusTotal API key");
        et.setTextSize(12.0f);
        ll.addView(et);
        // v1.6.1: save as you type (VT keys are 64 hex chars; shorter edits don't clobber a saved key)
        et.addTextChangedListener(new android.text.TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) { }
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) { }
            @Override public void afterTextChanged(android.text.Editable s) {
                String k = s.toString().trim();
                if (k.length() >= 20) VTClient.setKey(MainActivity.this, k);
            }
        });
        final CheckBox cb = new CheckBox(this);
        cb.setText("Auto-scan high-risk apps during audit");
        cb.setChecked(VTClient.vtAuto(this));
        ll.addView(cb);
        Button save = mkBtn("SAVE KEY + SETTINGS");
        save.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View view) {
                String k = et.getText().toString().trim();
                if (k.length() > 0) VTClient.setKey(MainActivity.this, k);
                VTClient.setVtAuto(MainActivity.this, cb.isChecked());
                setStat(cb.isChecked() ? "VirusTotal auto-scan ON — next RUN AUDIT includes reputation." : "VirusTotal auto-scan off.");
                toast(cb.isChecked() ? "Saved. VirusTotal is now ACTIVE for the next audit." : "Saved.");
            }
        });
        ll.addView(save);
        Button testKey = mkBtn("TEST KEY (1 FREE LOOKUP)");
        testKey.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View view) {
                String k = et.getText().toString().trim();
                if (k.length() >= 20) VTClient.setKey(MainActivity.this, k);
                else if (VTClient.key(MainActivity.this) == null) { toast("Paste a key first (free at virustotal.com)"); return; }
                toast("Testing key… (up to ~20 s)");
                new Thread(new Runnable() { @Override public void run() {
                    // EICAR test file SHA-256 — VirusTotal has it; 1 lookup proves key + network
                    VTClient.Result r = VTClient.lookup(MainActivity.this,
                            "275a021bbfb6489e54d471899f7db9d1663fc695ec2fe2a2c4538aabf651fd0f");
                    String msg;
                    if (r.error != null) {
                        msg = "KEY PROBLEM: " + r.error;
                        if (r.error.startsWith("network")) msg += " — virustotal.com may be blocked on this network; try another Wi-Fi/VPN";
                    } else {
                        msg = "KEY WORKS — VirusTotal answered normally. Auto-scan is ready.";
                    }
                    final String m = msg;
                    MainActivity.this.ui.post(new Runnable() { @Override public void run() { toast(m); setStat(m); } });
                }}, "vt-keytest").start();
            }
        });
        ll.addView(testKey);
        Button scanNow = mkBtn("SCAN NOW (HIGH-RISK APPS)");
        scanNow.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View view) {
                if (VTClient.key(MainActivity.this) == null) { setStat("Paste a VirusTotal API key first (free at virustotal.com)."); return; }
                VTClient.setVtAuto(MainActivity.this, cb.isChecked());
                setStat("VirusTotal scan running… (1 app / 16 s, free tier)");
                new Thread(new Runnable() { @Override public void run() {
                    try { if (lastEngine != null) { lastEngine.computeVerdicts(); lastEngine.vtScan(); } } catch (Throwable t) { }
                    MainActivity.this.ui.post(new Runnable() { @Override public void run() {
                        setStat("VirusTotal scan finished — RUN AUDIT again to include it in the report.");
                    }});
                }}, "vt-scan").start();
            }
        });
        ll.addView(scanNow);
        sv.addView(ll);
        b.setView(sv);
        b.setNegativeButton("CLOSE", null);
        b.show();
    }

    void refreshVer() {
        try {
            VER = getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
        } catch (Exception unused) {
        }
    }
}
