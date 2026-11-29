# MSK Device Audit

**Offline, privacy-first Android app: security audit + hardware diagnostics.** No analytics, no tracking, no data collection — every check runs on the device.

By Mohammed Shehzad (MSK) · current release: **v1.7.0** (HARDWARE TEST module)

## Download & install (no build needed)

1. Go to [**Releases**](https://github.com/mdshezkhn/msk-device-audit/releases/latest)
2. Tap **`MSK-DeviceAudit-v1.7.0.apk`** to download it
3. Open the downloaded file; when Android asks, allow **"Install unknown apps"** for your browser/files app (one-time)
4. Open **MSK Device Audit** → read the privacy pledge → tap **AGREE**

Requires **Android 8.0+** (no Google account, no internet needed to run).

Upgrading from an earlier version? Just install over it — no uninstall needed (same signing key).

## What it does

### Languages (new in v1.7.0)
In-app language picker: English, Hindi, Urdu, Marathi, Chinese, Spanish.
Tap the LANGUAGE button on the main screen or Hardware Check hub. Urdu is RTL-aware.
All buttons, labels, headings, test screens, grades and verdict sections translate;
long diagnostic paragraphs remain English in this release (phase 2).

### My Phone's Health Report - plain English (new in v1.7.0)
One-stop verdict card anyone can read: big score /100 + grade (HEALTHY / MOSTLY HEALTHY /
NEEDS ATTENTION / PROBLEMS FOUND), "what's working well", numbered "what needs attention"
items each with a one-tap fix button (find battery app, re-test charger/signal/screen,
open security audit), shareable text version. Combines hardware + signal + security-audit
results. Also embedded at the top of the shared TXT report.
- Fixed in v1.7.0: the v1.6.3 SIGNAL & RF button crashed because the activity was missing
  from the manifest (dex had the class; the manifest never declared it). Now registered.

### Signal & RF Analysis (new in v1.7.0)
Live cellular + Wi-Fi signal quality (dBm, bars, network type, link speed), a 30-second
sampling run, COMPARATIVE reference scales, and a physics-based RADIATION EMISSION LEVEL
estimate (LOW / NORMAL / ELEVATED / HIGH) with practical tips. Honest limits stated in-app:
apps cannot read real transmit power and SAR is a fixed certification value.

### Full Diagnostic (new in v1.7.0)
One-click guided test of EVERY part, Dell SupportAssist style:
- **QUICK TEST (~4 min)** - every part + 2-min cooling check
- **DEEP ANALYSIS (~15 min)** - everything + 8-min cooling + idle drain + charger check
Auto-advances step by step; interactive parts (vibration / torch / speaker / screen / touch) ask PASS / FAIL / SKIP. Ends with a per-part verdict table + shareable TXT report.

### Hardware Check (new in v1.7.0)

Answers real questions about a phone's condition:

- **"Why is my phone heating up?"** — the **HEAT VERDICT** matrix combines a CPU throttling test (live performance graph, the same method as dedicated throttling-test apps), idle drain measurement, charging behaviour and battery health to name the actual cause: degraded battery, runaway background app, cooling problem, charger/cable fault — or "no fault found".
- **Live dashboard** — battery %, temperature, health, voltage, current, cycle count + manufacturing date (Android 14+), thermal status, RAM, storage, SoC, screen.
- **CPU throttle test** — worker threads push the SoC; the graph shows performance over time. Safety gates auto-stop the test at thermal limits — the test never harms the phone.
- **Idle drain test** — measures real screen-on battery drain and names the top foreground apps (needs the Usage Access grant).
- **Charging test** — charger/cable health: average current, temperature rise, discharge-while-plugged detection.
- **Screen + touch test** — full-screen colour cycle for dead pixels, touch grid (every zone must respond), multitouch count.
- **Quick tests** — vibration, LED torch, speaker sweep, sensor inventory + shake test, NFC presence.
- **Report** — one tap produces a text report you can share or copy.

### Security audit (v1.5.x)

Read-only checks against stalkerware indicators (Coalition Against Stalkerware), risky permissions, hidden admin/accessibility services, and more. Optional VirusTotal hash lookups (opt-in, your own API key, hashes only — never file contents or personal data).

## Privacy

- Offline by default; the only networking is the **optional** VirusTotal module (disabled until you paste your own key).
- Metadata only: package names, installers, permissions, settings. Never messages, photos, contacts, passwords or files.
- Read-only: changes nothing, deletes nothing.
- Uninstalling removes every trace.

## Build from source

Requirements: JDK 17, Android build-tools 34, Android platform 34 (android.jar), Git Bash on Windows (or adapt paths).

```bash
bash build.sh
```

Produces `MSK-DeviceAudit.apk`, signed with your local `msk.jks` (auto-generated on first build; a new key means phones must uninstall/reinstall once).

## Credits & license

- Stalkerware indicators: [Coalition Against Stalkerware](https://github.com/AssoEchap/stalkerware-indicators) (© their authors, redistributed offline with attribution)
- Detection heuristics: ported from [Mobile Verification Toolkit (MVT)](https://mvt.re) © The MVT Authors / Amnesty International (MVT License 1.1; MVT itself is not bundled)
- Optional VirusTotal lookups: VirusTotal public API v3 (hash-only); VirusTotal is a trademark of Google LLC
- Android platform © The Android Open Source Project (Apache-2.0)

App design, code and branding **© 2026 Mohammed Shehzad (MSK)**. All rights reserved. Free to install and run on devices you own or are authorised to audit, for personal, family and defensive-security purposes. Not to be sold or rebranded. Provided "AS IS" without warranty; results are advisory, not forensic proof.
