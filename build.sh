#!/bin/bash
# MSK Device Audit v1.5.0 build — home laptop (D:) edition
# Fail-loud rules learned on the office machine: clean obj/ first, verify javac
# actually produced classes before packaging (stale-dex bug cost us a shipped APK).
set -e
cd /d/phone-audit

JDK=$(ls -d /d/android-tools/jdk/jdk-*/ | head -1)
BT=$(ls -d /d/android-tools/build-tools/*/ | grep -E "android-1[0-9]" | tail -1)
PLAT=$(ls /d/android-tools/platforms/android-34/android.jar 2>/dev/null)
[ -x "$JDK/bin/javac.exe" ] || { echo "NO_JDK"; exit 1; }
[ -x "$BT/aapt2.exe" ] || { echo "NO_BUILDTOOLS"; exit 1; }
[ -f "$PLAT" ] || { echo "NO_PLATFORM"; exit 1; }
echo "using jdk=$JDK bt=$BT plat=$PLAT"
export JAVA_HOME="$(cygpath -w "${JDK%/}")"

rm -rf obj build
mkdir -p obj build

# 0) keystore (one-time; new machine => new key => phones need uninstall/reinstall once)
if [ ! -f msk.jks ]; then
  "$JDK/bin/keytool.exe" -genkeypair -keystore msk.jks -alias msk -keyalg RSA -keysize 2048 \
    -validity 10000 -storepass mskaudit2026 -keypass mskaudit2026 \
    -dname "CN=MSK Device Audit,O=Mohammed Shehzad,C=IN" >/dev/null 2>&1
  echo "created new keystore msk.jks"
fi

# 1) javac (JDK9+ rule: -source/-target 8 with android.jar bootclasspath)
"$JDK/bin/javac.exe" -source 8 -target 8 -encoding UTF-8 \
  -bootclasspath "$PLAT" -classpath "$PLAT" \
  -d obj src/com/msk/deviceaudit/*.java src/com/msk/deviceaudit/hw/*.java 2> build/javac.log
RC=$?
if [ $RC -ne 0 ]; then echo "JAVAC_FAIL"; tail -40 build/javac.log; exit 1; fi
N=$(find obj -name "*.class" | wc -l)
[ "$N" -ge 5 ] || { echo "NO_CLASSES ($N)"; exit 1; }
echo "javac OK: $N classes"

# 2) d8 -> classes.dex (v1.6.4: jar the classes first — 155+ inline paths blew the 32K Windows limit)
"$JDK/bin/jar.exe" cf build/classes-obj.jar -C obj .
"$BT/d8.bat" --release --lib "$PLAT" --min-api 26 --output build build/classes-obj.jar
[ -f build/classes.dex ] || { echo "D8_FAIL"; exit 1; }

# 3) resources
"$BT/aapt2.exe" compile --dir res -o build/res.zip
"$BT/aapt2.exe" link -o build/base.apk -I "$PLAT" --manifest AndroidManifest.xml \
  -A assets build/res.zip --auto-add-overlay

# 4) inject dex (python zipfile: preserves per-entry compression; arsc stays stored) + zipalign + sign
python - <<'PYZIP'
import zipfile
src = zipfile.ZipFile(r"D:\phone-audit\build\base.apk")
out = zipfile.ZipFile(r"D:\phone-audit\build\withdex.apk", "w")
for info in src.infolist():
    out.writestr(info, src.read(info.filename), compress_type=info.compress_type)
out.write(r"D:\phone-audit\build\classes.dex", "classes.dex", compress_type=zipfile.ZIP_DEFLATED)
out.close(); src.close()
print("dex injected")
PYZIP
"$BT/zipalign.exe" -f 4 build/withdex.apk build/aligned.apk
"$BT/apksigner.bat" sign --ks msk.jks --ks-key-alias msk \
  --ks-pass pass:mskaudit2026 --key-pass pass:mskaudit2026 \
  --v1-signing-enabled true --v2-signing-enabled true --v3-signing-enabled true \
  --out MSK-DeviceAudit.apk build/aligned.apk

echo "BUILD_OK $(stat -c %s MSK-DeviceAudit.apk) bytes"
"$BT/apksigner.bat" verify --print-certs MSK-DeviceAudit.apk 2>/dev/null | head -3
