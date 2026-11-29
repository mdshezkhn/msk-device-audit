package com.msk.deviceaudit;

import android.content.Context;
import android.content.SharedPreferences;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import org.json.JSONObject;

/**
 * Tier B — OPT-IN VirusTotal API v3 client (real VirusTotal, in-app).
 * Dormant by default: no network call happens until the user saves an API key
 * AND starts a scan. Sends ONLY SHA-256/MD5 file identifiers to virustotal.com —
 * never file bytes, never device or personal data (rule #4 of the audit).
 * Free-tier discipline: 4 req/min (paced >=16 s) and 500 req/day (persistent
 * counter). Results cached locally for 7 days so re-runs don't burn quota.
 * The API key lives in app-private storage, is never logged and is only sent
 * to virustotal.com over HTTPS.
 */
public final class VTClient {
    public static final String DEFAULT_BASE = "https://www.virustotal.com/api/v3";

    public static final class Result {
        public boolean known;      // false = VT has never seen this hash (404)
        public int malicious, suspicious, undetected, harmless;
        public String label;       // suggested_threat_label, may be null
        public String error;       // non-null on failure (bad key, network...)
        public String cached;      // "cache" | "live" | null
        public boolean flagged() { return malicious >= 2; }
        public int total() { return malicious + suspicious + undetected + harmless; }
        public String ratio() {
            if (!known) return "unknown";
            return malicious + "/" + total() + " flagged";
        }
    }

    private static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences("msk_vt", Context.MODE_PRIVATE);
    }
    public static String base(Context c) {
        String b = prefs(c).getString("base", DEFAULT_BASE);
        return (b == null || b.length() < 8) ? DEFAULT_BASE : b;
    }
    public static String key(Context c)  { return prefs(c).getString("key", null); }
    public static void setKey(Context c, String k) {
        prefs(c).edit().putString("key", (k == null || k.trim().length() == 0) ? null : k.trim()).apply();
    }
    public static void setBase(Context c, String b) {  // testing hook / mirror override
        prefs(c).edit().putString("base", (b == null || b.trim().length() == 0) ? null : b.trim()).apply();
    }
    /** Auto-scan preference (scan high-risk apps during audit). */
    public static boolean vtAuto(Context c) {
        return prefs(c).getBoolean("auto", false);
    }
    public static void setVtAuto(Context c, boolean v) {
        prefs(c).edit().putBoolean("auto", v).apply();
    }

    /** -1 = disabled/error, else lookups used today. */
    public static int todayCount(Context c) {
        String today = String.valueOf(System.currentTimeMillis() / 86400000L);
        SharedPreferences p = prefs(c);
        if (!today.equals(p.getString("day", ""))) return 0;
        return p.getInt("count", 0);
    }
    private static void bump(Context c) {
        String today = String.valueOf(System.currentTimeMillis() / 86400000L);
        SharedPreferences p = prefs(c);
        int n = today.equals(p.getString("day", "")) ? p.getInt("count", 0) : 0;
        p.edit().putString("day", today).putInt("count", n + 1).apply();
    }

    private static long lastReq = 0;
    private static void pace() {
        long now = System.currentTimeMillis();
        long wait = 16000 - (now - lastReq);
        if (wait > 0) try { Thread.sleep(wait); } catch (InterruptedException ignored) {}
        lastReq = System.currentTimeMillis();
    }

    private static final java.util.regex.Pattern HEX = java.util.regex.Pattern.compile("^[0-9a-fA-F]{32,64}$");

    /** Cache helpers — one prefs entry per hash, 7-day TTL. */
    private static Result cacheGet(Context c, String hash) {
        try {
            String raw = prefs(c).getString("cache_" + hash, null);
            if (raw == null) return null;
            JSONObject j = new JSONObject(raw);
            if (System.currentTimeMillis() - j.getLong("t") > 7L * 86400000L) return null;
            Result r = new Result();
            r.known = j.getBoolean("k");
            r.malicious = j.optInt("m"); r.suspicious = j.optInt("s");
            r.undetected = j.optInt("u"); r.harmless = j.optInt("h");
            r.label = j.optString("l", null); r.cached = "cache";
            return r;
        } catch (Throwable t) { return null; }
    }
    private static void cachePut(Context c, String hash, Result r) {
        try {
            JSONObject j = new JSONObject();
            j.put("t", System.currentTimeMillis()); j.put("k", r.known);
            j.put("m", r.malicious); j.put("s", r.suspicious);
            j.put("u", r.undetected); j.put("h", r.harmless);
            if (r.label != null) j.put("l", r.label);
            prefs(c).edit().putString("cache_" + hash, j.toString()).apply();
        } catch (Throwable ignored) {}
    }

    /** Lookup one hash. Blocking + paced — call from a background thread only. */
    public static Result lookup(Context c, String hash) {
        if (hash == null || !HEX.matcher(hash).matches()) {
            Result r = new Result(); r.error = "bad hash"; return r;
        }
        Result cached = cacheGet(c, hash);
        if (cached != null) return cached;
        if (todayCount(c) >= 500) {
            Result r = new Result(); r.error = "daily quota (500) used — continue tomorrow"; return r;
        }
        String k = key(c);
        if (k == null) { Result r = new Result(); r.error = "no API key"; return r; }
        pace();
        HttpURLConnection con = null;
        try {
            con = (HttpURLConnection) new URL(base(c) + "/files/" + hash).openConnection();
            con.setRequestProperty("x-apikey", k);
            con.setConnectTimeout(15000); con.setReadTimeout(20000);
            int code = con.getResponseCode();
            bump(c);
            if (code == 404) {
                Result r = new Result(); r.known = false; r.cached = "live"; cachePut(c, hash, r); return r;
            }
            if (code == 401) { Result r = new Result(); r.error = "invalid API key"; return r; }
            if (code == 429) { Result r = new Result(); r.error = "rate limited — try again later"; return r; }
            if (code != 200) { Result r = new Result(); r.error = "HTTP " + code; return r; }
            InputStream in = con.getInputStream();
            ByteArrayOutputStream b = new ByteArrayOutputStream();
            byte[] buf = new byte[8192]; int n;
            while ((n = in.read(buf)) > 0) b.write(buf, 0, n);
            JSONObject data = new JSONObject(b.toString("UTF-8")).getJSONObject("data")
                    .getJSONObject("attributes");
            JSONObject stats = data.getJSONObject("last_analysis_stats");
            Result r = new Result();
            r.known = true;
            r.malicious   = stats.optInt("malicious");
            r.suspicious  = stats.optInt("suspicious");
            r.undetected  = stats.optInt("undetected");
            r.harmless    = stats.optInt("harmless");
            JSONObject ptc = data.optJSONObject("popular_threat_classification");
            r.label = ptc == null ? null : ptc.optString("suggested_threat_label", null);
            r.cached = "live";
            cachePut(c, hash, r);
            return r;
        } catch (Exception e) {
            Result r = new Result(); r.error = "network: " + e.getClass().getSimpleName(); return r;
        } finally {
            if (con != null) try { con.disconnect(); } catch (Throwable ignored) {}
        }
    }
}
