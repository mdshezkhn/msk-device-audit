package com.msk.deviceaudit;

import android.content.Context;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

/**
 * Sorted, packed offline intel pack (assets/threat_intel.bin, built by vt/build_intel_pack.py).
 * Layout: magic "MSKTI\x01" | u32 nSha | u32 nMd5 | u32 nPkg | u32 nCert
 *         | sha256[32B each sorted] | md5[16B each sorted] | pkg names (u16 len + utf8, sorted)
 *         | cert sha1[20B each sorted]. All lookups are binary search — no allocations.
 */
public final class ThreatIntel {
    private static byte[] blob; private static int nSha, nMd5, nPkg, nCert;
    private static int offSha, offMd5, offPkg, offCert;

    public static synchronized void load(Context c) {
        if (blob != null) return;
        try (InputStream in = c.getAssets().open("threat_intel.bin")) {
            ByteArrayOutputStream b = new ByteArrayOutputStream();
            byte[] buf = new byte[8192]; int r;
            while ((r = in.read(buf)) > 0) b.write(buf, 0, r);
            blob = b.toByteArray();
            java.nio.ByteBuffer bb = java.nio.ByteBuffer.wrap(blob);
            bb.order(java.nio.ByteOrder.LITTLE_ENDIAN);   // packer writes <IIII
            bb.position(6);
            nSha = bb.getInt(); nMd5 = bb.getInt(); nPkg = bb.getInt(); nCert = bb.getInt();
            offSha = 22; offMd5 = offSha + 32 * nSha;
            offPkg = offMd5 + 16 * nMd5; offCert = offPkg;
            for (int i = 0; i < nPkg; i++) { int L = (blob[offCert] & 0xff) | ((blob[offCert + 1] & 0xff) << 8); offCert += 2 + L; }
        } catch (Throwable t) { blob = new byte[22]; nSha = nMd5 = nPkg = nCert = 0; }
    }

    private static boolean binHash(byte[] arr, int off, int n, int width, byte[] key) {
        int lo = 0, hi = n - 1;
        while (lo <= hi) {
            int mid = (lo + hi) >>> 1, p = off + mid * width;
            int cmp = 0;
            for (int i = 0; i < width && cmp == 0; i++) cmp = (arr[p + i] & 0xff) - (key[i] & 0xff);
            if (cmp == 0) return true;
            if (cmp < 0) lo = mid + 1; else hi = mid - 1;
        }
        return false;
    }

    public static boolean hasSha256(String hexLower) {
        if (nSha == 0 || hexLower == null || hexLower.length() != 64) return false;
        return binHash(blob, offSha, nSha, 32, hex(hexLower));
    }
    public static boolean hasMd5(String hexLower) {
        if (nMd5 == 0 || hexLower == null || hexLower.length() != 32) return false;
        return binHash(blob, offMd5, nMd5, 16, hex(hexLower));
    }
    public static boolean hasPackage(String pkg) {
        if (nPkg == 0 || pkg == null) return false;
        String want = pkg.toLowerCase(); byte[] w = want.getBytes(StandardCharsets.UTF_8);
        int lo = 0, hi = nPkg - 1;
        while (lo <= hi) {
            int mid = (lo + hi) >>> 1;
            // walk to entry mid (names are len-prefixed, variable length; <H little-endian)
            int q = offPkg;
            for (int i = 0; i < mid; i++) { int L = (blob[q] & 0xff) | ((blob[q + 1] & 0xff) << 8); q += 2 + L; }
            int L = (blob[q] & 0xff) | ((blob[q + 1] & 0xff) << 8);
            String s = new String(blob, q + 2, L, StandardCharsets.UTF_8);
            int cmp = s.compareTo(want);
            if (cmp == 0) return true;
            if (cmp < 0) lo = mid + 1; else hi = mid - 1;
        }
        return false;
    }
    public static boolean hasCertSha1(String hexLower) {
        if (nCert == 0 || hexLower == null || hexLower.length() != 40) return false;
        return binHash(blob, offCert, nCert, 20, hex(hexLower));
    }
    private static byte[] hex(String s) {
        int n = s.length() / 2; byte[] o = new byte[n];
        for (int i = 0; i < n; i++) o[i] = (byte) Integer.parseInt(s.substring(i * 2, i * 2 + 2), 16);
        return o;
    }
    public static String counts() { return nSha + " sha256 / " + nMd5 + " md5 / " + nPkg + " pkgs / " + nCert + " certs"; }
}
