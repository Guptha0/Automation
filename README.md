<img src="fastlane/metadata/android/en-US/images/icon.png" width="76" align="right" alt="Automation app icon" />

# Automation (AI Call Screening & Rule Engine)

[![License: GPL v3](https://img.shields.io/badge/License-GPLv3-blue.svg)](LICENSE)
[![Release](https://img.shields.io/github/v/release/Guptha0/Automation?label=Release)](https://github.com/Guptha0/Automation/releases/latest)
[![Android API](https://img.shields.io/badge/API-29--36%20%7C%20Target%2035-3DDC84.svg)](app/build.gradle)
[![CI](https://github.com/Guptha0/Automation/actions/workflows/ci.yml/badge.svg?branch=main)](https://github.com/Guptha0/Automation/actions/workflows/ci.yml)
[![Security Posture](https://img.shields.io/badge/OWASP%20MASVS%20L2-Aligned-0A7EA4.svg)](docs/MASVS_CHECKLIST.md)

**Automation** (`io.github.guptha0.automation`) is a privacy-first, fail-open Android **AI Call Screening Controller & Rule Automation Engine** paired with a zero-dependency local **Termux Loopback Bridge** (`127.0.0.1`), designed so sensitive call data stays on your device.

> **Fork Status (`GPL-3.0-or-later`):** Based on [**Automation**](https://server47.de/automation/) by **Jens Schröder** (`com.jens.automation2`). Upstream copyright notices, license terms, and core rule engine architecture remain intact. Because this fork uses its own application ID (`io.github.guptha0.automation`), it installs cleanly **side-by-side** with upstream Automation without overwriting it. Fork extensions are Copyright (C) 2026 **C V PRAJWAL GUPTHA**.

---

## Features at a Glance

- **Fail-Open Smart Call Screening (`RuleEngine` + `CallScreeningService`):**
  - Unknown-callers-only mode, VIP allowlist, local blocklist, regex/prefix spam matching, STIR/SHAKEN checks (`API 30+`), 7-day weekday/hour schedule grid, Calendar-Busy awareness, DND awareness, repeat-caller escalation, and daily caps.
  - **Fail-Open Guarantee:** If the loopback bridge is offline, times out, fails mutual authentication, or **Lockdown** / **Panic** is enabled, incoming calls ring normally.
  - **Reliable Action Execution (`ActionSequencer`):** Single-call screening mutex, cancellable waits on hangup (`CALL_STATE_IDLE`) / Lockdown, hard action & runtime caps, single-pass data-only placeholders, and guaranteed `finally` audio cleanup.
- **Security Controls Aligned with OWASP MASVS L2:**
  - **Loopback-Only Bridge Protocol v3:** Strict `127.0.0.1` / `localhost` / `::1` isolation (`LocalBridgeAction`, `NetGuard`, `network_security_config.xml`), RFC 5869 `HKDF-SHA256` request/response key separation, mutual `HMAC-SHA256` signatures, `±60s` timestamp skew, anti-replay nonces, `/v3/handshake` verification, and randomized high pairing ports.
  - **Hardware Keystore & Encrypted Rest:** `AES-256-GCM` bridge token (`StrongBox`/`TEE`), encrypted + MAC-authenticated rule store (`RULEENC1:`) with tamper quarantine, field-encrypted call logs (`call_screening_log.db`) + **Paranoid** unlock-required hybrid RSA-2048 OAEP sealing (`HYB1:`), SQLite `secure_delete` + `VACUUM`, `allowBackup="false"`, `FLAG_SECURE`, and R8 log stripping.
  - **Access & Guardrails:** `BiometricPrompt` gate + tapjacking defense (`setHideOverlayWindows(true)`, `filterTouchesWhenObscured`) for sensitive rules/imports/tokens/Lockdown lift, fixed `~/call_screener/*.sh` Termux allowlist, SMS rate caps, and one-tap **Lockdown**.
- **Ops Console UI & Offline Help/About:**
  - Dark (`#0B0F14`) & Light themes, custom Canvas telemetry views, Call Screening Log Explorer, Live Transcript monitor, System Doctor diagnostics & Call Simulator, 7 Rule Templates, and offline About / Help & Support / Contact Us screens.

---

## Architecture Overview

```text
┌─────────────────────────────────────────────┐     Protocol v3 Mutual HMAC (Loopback Only)    ┌──────────────────────────────────────┐
│  Android App (io.github.guptha0.automation) │ ──── 127.0.0.1:<high-port> /v3/* ───────────▶  │    Termux Bridge (call_screener/)    │
│                                             │ ◀─── Signed JSON transcript / intent / status  │                                      │
│  • AutomationCallScreeningService + Engine  │                                                │  • bridge_server.py (Python stdlib)  │
│  • ActionSequencer (Mutex + Safe Cleanup)   │     Termux RUN_COMMAND (Allowlist Root Only)   │  • handler.sh (allowlisted root)     │
│  • RuleStoreCrypto + HybridLogCrypto        │ ──── ~/call_screener/*.sh ──────────────────▶  │  • providers/mock.py or plugins      │
│  • Security Center + Biometric / Lockdown   │                                                │  • ~/.call_screener_token (600)      │
└─────────────────────────────────────────────┘                                                └──────────────────────────────────────┘
```

For architectural details, threat modeling, and MASVS mapping, see [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md), [docs/BRIDGE_PROTOCOL.md](docs/BRIDGE_PROTOCOL.md), [docs/THREAT_MODEL.md](docs/THREAT_MODEL.md), and [docs/MASVS_CHECKLIST.md](docs/MASVS_CHECKLIST.md).

---

## Screenshots

> Add anonymized captures to [`docs/screenshots/`](docs/screenshots/README.md) (`overview_dark.png`, `security_posture.png`, `live_transcript.png`, `smart_rules.png`).

| Mission Control Overview | Security Posture Center | Live Session Transcript | Smart Rules & Schedule |
| :---: | :---: | :---: | :---: |
| *Placeholder — `overview_dark.png`* | *Placeholder — `security_posture.png`* | *Placeholder — `live_transcript.png`* | *Placeholder — `smart_rules.png`* |

---

## Installation

Download signed APKs from [**GitHub Releases**](https://github.com/Guptha0/Automation/releases/latest) or subscribe to our [self-hosted F-Droid repository](#f-droid-repository). **Most users should start with `liteFlavor`.**

| Edition | Release Asset Filename | Who it is for | Play Protect & Dependency Profile |
| :--- | :--- | :--- | :--- |
| **Lite (Recommended Default)** | `app-liteFlavor-release-signed.apk` | Users who want **AI Call Screening, audio routing, and the local loopback bridge** with minimal Android permissions. | Installs cleanly without `SEND_SMS`, Accessibility, or Notification Listener permissions. |
| **F-Droid (`fdroidFlavor`)** | `app-fdroidFlavor-release-signed.apk` | Users wanting **100% FOSS dependencies** (no proprietary Play Services SDKs) via GitHub Releases or our F-Droid repo. | Declares full automation permissions without Google Play Services blobs. |
| **Full (`apkFlavor`)** | `app-apkFlavor-release-signed.apk` | Advanced automation users who need full classic automation rules (SMS send action, UI automation, notification triggers, Play Services fused location). | Often **hard-blocked by Google Play Protect** on Android 14/15 (especially in India) when sideloaded from a file manager because it combines SMS and Accessibility permissions. |

Each GitHub Release also attaches `SHA256SUMS.txt`, the Termux bridge bundle `call_screener-<tag>.tar.gz`, and a CycloneDX SBOM (`sbom-cyclonedx.json`).

### Option A: Install Lite Edition (Recommended Default)
1. Download `app-liteFlavor-release-signed.apk` and `SHA256SUMS.txt` from the [latest GitHub Release](https://github.com/Guptha0/Automation/releases/latest).
2. Verify the SHA-256 checksum and signing certificate (see [Verify your download](#verify-your-download)).
3. Open the APK to install and approve **"Install unknown apps"** for your browser or file manager if prompted.

### Option B: Install Full Edition (`apkFlavor`) — Play Protect Workaround
> **Warning — Read Before Proceeding:** Turning off Play Protect temporarily reduces your device's app-scanning protection during installation. Only use this workaround if you trust this release—**Automation** is open source under GPLv3 so anyone can inspect the code or build APKs directly from source. If you do not need SMS, Accessibility, or Notification triggers, install **`app-liteFlavor-release-signed.apk`** instead.

1. **Download and verify first:** Download `app-apkFlavor-release-signed.apk` and `SHA256SUMS.txt`, and confirm the SHA-256 hash matches (see [Verify your download](#verify-your-download)).
2. **Pause Play Protect scanning:** Open **Google Play Store** → tap your **profile icon** (top-right) → **Play Protect** → **Settings gear** → turn **OFF** **"Scan apps with Play Protect"**.
3. **Install the APK:** Install `app-apkFlavor-release-signed.apk` from your Downloads / file manager.
4. **Re-enable Play Protect immediately:** Return to **Play Store → Play Protect → Settings** and turn **ON** **"Scan apps with Play Protect"**.
5. **Allow restricted settings (Android 13+):** Before Android lets you toggle Accessibility or Notification Listener, open **Settings → Apps → Automation** → tap the **⋮ menu** (top-right) → **"Allow restricted settings"**, then confirm with your PIN or biometrics.

**Additional Warnings & Fallbacks:**
- **Future Play Protect rescans:** Play Protect may flag the full APK again on periodic background scans; choose **"Keep"** / **"Don't uninstall"** if you intentionally installed the verified release.
- **OEM extra blockers:** **Samsung Auto Blocker** (*Settings → Security and privacy → Auto Blocker*) and **Xiaomi / HyperOS / MIUI** security scanners may apply a second block or warning prompt. Behavior is not identical across every OEM ROM or MDM-managed device.
- **ADB fallback (USB):** If you prefer installing from a computer over ADB:
  ```bash
  adb install app-apkFlavor-release-signed.apk
  ```

### F-Droid Repository
Add our automated GitHub Pages F-Droid repository (built and published by [`.github/workflows/fdroid-repo.yml`](.github/workflows/fdroid-repo.yml)) for signed updates of both `fdroidFlavor` and `liteFlavor` builds:

- **Repository URL:** `https://guptha0.github.io/Automation/fdroid/repo`
- **Upstream `fdroiddata` recipe:** [`tools/fdroid/io.github.guptha0.automation.yml`](tools/fdroid/io.github.guptha0.automation.yml)

**How to add it:**
- **F-Droid:** *Settings → Repositories → `+` (Add repository)* → paste `https://guptha0.github.io/Automation/fdroid/repo` → tap **Add**, then pull down to refresh the index and install **Automation**.
- **Droid-ify:** *Settings → Repositories → `+`* → enter **Repository URL** `https://guptha0.github.io/Automation/fdroid/repo` → tap **Save**, refresh repositories, and search for **Automation**.
- **Neo Store:** *Settings → Repositories → `+` (Add repo)* → paste `https://guptha0.github.io/Automation/fdroid/repo` → enable the repository and sync.

---

## Why these permissions?

All processing runs locally on your phone (`127.0.0.1` loopback bridge only; zero analytics or tracking). The sensitive permissions below exist **only in the Full (`apkFlavor`) build** and are excluded from `liteFlavor`:

| Permission / Service | In `liteFlavor`? | In `apkFlavor`? | Why the Full build needs it | Manifest Truth (`AndroidManifest.xml`) |
| :--- | :---: | :---: | :--- | :--- |
| **SMS (`SEND_SMS`)** | No | Yes | Sends optional, rate-limited auto-reply texts after a screened call (strictly **OFF by default**, 3/hr per number, 10/day cap). | `SEND_SMS` is declared in `apkFlavor`. `READ_SMS` and `RECEIVE_SMS` are **not** declared in `app/src/apkFlavor/AndroidManifest.xml`. |
| **Accessibility Service (`BIND_ACCESSIBILITY_SERVICE`)** | No | Yes | Drives classic UI/screen automation triggers and device actions inherited from *Automation*. Off until manually enabled. | Declared via `MyAccessibilityService` (`exported="false"`). |
| **Notification Listener (`BIND_NOTIFICATION_LISTENER_SERVICE`)** | No | Yes | Lets classic rules trigger on incoming notifications or dismiss/manage notifications. Off until manually enabled. | Declared via `NotificationListenerService`. |

---

## Verify your download

Verify both the file hash (`SHA256SUMS.txt`) and the signing certificate before installing:

1. **Check SHA-256 Checksum:**
   - **Linux / macOS:**
     ```bash
     sha256sum -c SHA256SUMS.txt
     ```
   - **Windows (PowerShell):**
     ```powershell
     Get-FileHash .\app-liteFlavor-release-signed.apk -Algorithm SHA256
     Get-FileHash .\app-fdroidFlavor-release-signed.apk -Algorithm SHA256
     Get-FileHash .\app-apkFlavor-release-signed.apk -Algorithm SHA256
     ```
2. **Verify Signing Certificate (`apksigner`):**
   ```bash
   apksigner verify --print-certs app-liteFlavor-release-signed.apk
   apksigner verify --print-certs app-fdroidFlavor-release-signed.apk
   apksigner verify --print-certs app-apkFlavor-release-signed.apk
   ```
   Confirm `Signer #1 certificate SHA-256 digest` matches the official release signing certificate below (and matches the digest published in the GitHub Release notes):
   ```text
   2065535d66375ff7ab4348ac1cb022fb00704a0e36ad0c4c9565417381cbd5f9
   ```
   *(All future releases increment `versionCode` under `io.github.guptha0.automation` and use this same signing key so updates install **in-place** without wiping rules, Keystore secrets, or `EncryptedSharedPreferences`. Switching signing keys requires uninstalling first, which deletes app-private encrypted data because `allowBackup="false"`.)*

---

## Quick Start

1. **Install (`liteFlavor` recommended) or build from source** — note `googlePlayFlavor` is not intended for Google Play submission until owner completes Play policy review.
2. **Complete Onboarding (`Overview -> Setup Wizard`):** Accept call-screening consent, grant core permissions + **Call Screening Role** (`Android 10+`), and copy the 256-bit Bridge Token (`BiometricPrompt` protected).
3. **Optional Termux Bridge Setup:** Follow [docs/TERMUX_SETUP.md](docs/TERMUX_SETUP.md) to run `call_screener/` inside `~/call_screener/` and set battery optimization to **Unrestricted** for both **Automation** and **Termux**.

---

## Build from Source

No API keys, no `google-services.json`, and no keystore are needed to build, run all unit tests, lint, or emit unsigned release APKs.

### Linux / macOS
```bash
export JAVA_HOME=/path/to/jdk-17
./gradlew testApkFlavorDebugUnitTest testFdroidFlavorDebugUnitTest testGooglePlayFlavorDebugUnitTest testLiteFlavorDebugUnitTest --no-daemon
./gradlew lintApkFlavorRelease assembleApkFlavorRelease assembleFdroidFlavorRelease assembleGooglePlayFlavorRelease assembleLiteFlavorRelease --no-daemon
bash tools/security_audit.sh
python3 -m unittest discover -s call_screener/tests -v
python3 attacker_probe/loopback_fuzzer.py
```

### Windows (PowerShell)
```powershell
$env:JAVA_HOME = "<PATH_TO_JDK_17>"
$env:JAVA_TOOL_OPTIONS = "-Djava.net.preferIPv4Stack=true"
.\gradlew.bat testApkFlavorDebugUnitTest testFdroidFlavorDebugUnitTest testGooglePlayFlavorDebugUnitTest testLiteFlavorDebugUnitTest --no-daemon
.\gradlew.bat lintApkFlavorRelease assembleApkFlavorRelease assembleFdroidFlavorRelease assembleGooglePlayFlavorRelease assembleLiteFlavorRelease --no-daemon
powershell -ExecutionPolicy Bypass -File tools/security_audit.ps1
python -m unittest discover -s call_screener/tests -v
python attacker_probe/loopback_fuzzer.py
```

See [docs/BUILDING.md](docs/BUILDING.md) for optional release keystore configuration and `apksigner` certificate verification.

---

## Security Summary & Limitations

- **Aligned with OWASP MASVS L2 controls** across storage encryption, HKDF/HMAC authentication, loopback isolation, minimal exported surfaces, tapjacking defense, and audit logging — not a guarantee against every possible compromise ([docs/MASVS_CHECKLIST.md](docs/MASVS_CHECKLIST.md)).
- **Explicit Out-of-Scope Boundaries:** Devices with `root` access, kernel/Xposed/Frida hooks, or compromised system/vendor firmware can bypass user-space Android sandbox and Keystore protections ([SECURITY.md](SECURITY.md), [docs/THREAT_MODEL.md](docs/THREAT_MODEL.md)).
- **Zero Telemetry:** Zero analytics, crash trackers, or developer-run cloud endpoints ([PRIVACY.md](PRIVACY.md)).

---

## Fork Status & Roadmap

- **Preserved from Upstream (`Automation`):** Complete trigger/action engine, profiles, location/Wi-Fi/Bluetooth/NFC/time/calendar triggers, rule persistence model, and multi-language base strings.
- **Added / Hardened in This Fork:** Fail-open `RuleEngine` + `CallScreeningService`, `ActionSequencer`, Protocol v3 mutual HMAC loopback bridge (`call_screener/`), `RuleStoreCrypto` + `HybridLogCrypto`, `liteFlavor`, Hardening Modes, `LockdownManager`, `SensitiveActionGate`, System Doctor + Call Simulator, Ops Console UI, custom adaptive launcher branding, `AppUpdateManager` in-place upgrade schema tracking, automated GitHub Releases + self-hosted GitHub Pages F-Droid repository, and offline About / Help / Contact Us screens.
- **Planned Improvements (to remove the Play Protect workaround):**
  1. **Optional Companion APK Split:** Keep `liteFlavor` as the clean main APK and split SMS, Accessibility, and Notification Listener into an optional companion plugin authenticated with `signature` protection using the same signing certificate.
  2. **Official F-Droid Inclusion:** Publish `fdroidFlavor` on the main F-Droid catalog using [`tools/fdroid/io.github.guptha0.automation.yml`](tools/fdroid/io.github.guptha0.automation.yml) (`io.github.guptha0.automation`).
  3. **Google Developer Verification Readiness (2026–2027):** Align with Google's sideloading verification rollout (including the `$0` 50-device Limited Distribution account and upcoming open-source / Advanced Flow options — [developer.android.com/developer-verification](https://developer.android.com/developer-verification), [support.google.com/android-developer-console/answer/16561738](https://support.google.com/android-developer-console/answer/16561738)).
  4. **Unpromised Appeal Experiment & Hardware Matrix:** Test Play Protect behavior and optional appeals ([warning-dev-guidance](https://developers.google.com/android/play-protect/warning-dev-guidance)) only after publishing stable signed releases, and validate every installation step on physical Android 14/15 devices in India.

---

## FAQ

- **Does it require root?** No — Call Screening, Loopback Bridge, Biometrics, and Termux `RUN_COMMAND` run on stock unrooted Android 10–15 (`minSdk 29`).
- **Which flavor should I pick?** Use `liteFlavor` for call screening + loopback bridge with minimal OS permissions; use `fdroidFlavor` for 100% FOSS dependencies; use `apkFlavor` for full upstream triggers + Play Services fused location.
- **Will installing this overwrite upstream Automation?** No — starting with `v2.1.2-hardened`, this fork uses `io.github.guptha0.automation`, so it installs side-by-side with `com.jens.automation2`.
- **What happens if Termux stops?** `BridgeWatchdogWorker` alerts you and incoming calls fail **open** to ring normally.
- **Upgrade note (`call_screener` migration):** Rules pointing to pre-release Termux bridge paths migrate once automatically on startup to `/data/data/com.termux/files/home/call_screener/handler.sh`.

See [docs/TROUBLESHOOTING.md](docs/TROUBLESHOOTING.md) for Doze, restricted-settings, and socket debugging.

---

## Credits, Contact & Responsible-Use Notice

- **Upstream Author:** Jens Schröder — [**Automation**](https://server47.de/automation/) (`https://git.server47.de/jens/Automation.git`)
- **Fork Maintainer:** **C V PRAJWAL GUPTHA** (Modifications Copyright (C) 2026 C V PRAJWAL GUPTHA)
- **License:** [GNU General Public License v3.0 or later (`GPL-3.0-or-later`)](LICENSE) — see [NOTICE.md](NOTICE.md).
- **Contact & Security Disclosure:** Use [GitHub Private Vulnerability Reporting](https://github.com/Guptha0/Automation/security/advisories/new) for security issues, [GitHub Issues](https://github.com/Guptha0/Automation/issues) for bugs/questions, or email `cluieii@proton.me` (or via in-app **About -> Contact us**; use subject `[Security]` for vulnerabilities, and never send tokens or private call data).
- **Responsible Use:** Call screening, answering, and recording consent laws vary by jurisdiction. Automated caller disclosure is **enabled by default** (`"Hello, this call is being answered by an automated assistant on behalf of the phone's owner."`). You are solely responsible for complying with applicable telecommunications and consent laws. Software is provided AS IS with no warranty.
