# Building & Verifying Automation

This project requires **no API keys, no `google-services.json`, and no signing keystore** to compile, run all unit tests, run Android Lint, or assemble unsigned release APKs.

---

## 1. Environment Requirements

- **Java Development Kit:** JDK 17 (`compileSdk 36`, `targetSdk 35`, `minSdk 29`, Java 8 bytecode target)
- **Android SDK:** Platforms `android-36`, Build-Tools `36.0.0`
- **Python:** Python 3.10+ (stdlib only — zero pip dependencies needed for `call_screener/` or `attacker_probe/loopback_fuzzer.py`)

---

## 2. Building on Linux / macOS

```bash
export JAVA_HOME=/path/to/jdk-17
./gradlew testApkFlavorDebugUnitTest testFdroidFlavorDebugUnitTest testGooglePlayFlavorDebugUnitTest testLiteFlavorDebugUnitTest --no-daemon
./gradlew lintApkFlavorRelease assembleApkFlavorRelease assembleFdroidFlavorRelease assembleGooglePlayFlavorRelease assembleLiteFlavorRelease --no-daemon
bash tools/security_audit.sh
python3 -m unittest discover -s call_screener/tests -v
python3 attacker_probe/loopback_fuzzer.py
```

---

## 3. Building on Windows (PowerShell)

```powershell
$env:JAVA_HOME = "<PATH_TO_JDK_17>"
$env:JAVA_TOOL_OPTIONS = "-Djava.net.preferIPv4Stack=true"

.\gradlew.bat testApkFlavorDebugUnitTest testFdroidFlavorDebugUnitTest testGooglePlayFlavorDebugUnitTest testLiteFlavorDebugUnitTest --no-daemon
.\gradlew.bat lintApkFlavorRelease assembleApkFlavorRelease assembleFdroidFlavorRelease assembleGooglePlayFlavorRelease assembleLiteFlavorRelease --no-daemon
powershell -ExecutionPolicy Bypass -File tools/security_audit.ps1
python -m unittest discover -s call_screener/tests -v
python attacker_probe/loopback_fuzzer.py
```

---

## 4. Product Flavors Comparison

| Flavor | Play Services / Location | Privileged Extras (`SEND_SMS`, Device Admin, Accessibility, `WRITE_SECURE_SETTINGS`) | Best For |
| :--- | :--- | :--- | :--- |
| **`apkFlavor`** | Included (`20.0.0`) | Included | Direct APK installs & full device automation |
| **`fdroidFlavor`** | **Excluded (100% FOSS)** | Included | F-Droid & strictly FOSS setups |
| **`googlePlayFlavor`** | Included (`20.0.0`) | Stripped in manifest | Future Play policy review *(not Play-submitted until owner completes policy review)* |
| **`liteFlavor`** | **Excluded (100% FOSS)** | **Minimal Call Screening + Loopback Bridge only** | Users wanting minimal attack surface |

Outputs are generated under `app/build/outputs/apk/<flavor>/<buildType>/`.

---

## 5. Signing Release Builds & In-Place Updates

When no signing credentials exist, Gradle logs:
`Release signing credentials not configured; release builds will be emitted unsigned.`

To produce signed v2/v3/v4 APKs locally without storing secrets in git:
1. Copy [`keystore.properties.example`](../keystore.properties.example) to `keystore.properties` (gitignored) and fill in your local keystore path/alias/passwords, **or**
2. Set `AUTOMATION_KEYSTORE_PATH`, `AUTOMATION_KEYSTORE_PASS`, `AUTOMATION_KEY_ALIAS`, `AUTOMATION_KEY_PASS` environment variables in your shell before invoking Gradle (or sign interactively using `apksigner sign`).

### Mandatory In-Place Update Rule
Every future bug-fix or feature release **MUST**:
1. Increment `versionCode` by `+1` in [`app/build.gradle`](../app/build.gradle) (never lower or reuse an older `versionCode`) and keep `applicationId "io.github.guptha0.automation"` unchanged (`v2.1.2+`).
2. Sign every release build with the **exact same** maintainer keystore **`my-release-key.jks`** (`alias: automation_release`).

Because `allowBackup="false"` and Keystore keys/rules stay inside app-private storage, keeping `applicationId`, a strictly increasing `versionCode`, and the same signing key lets users tap the new APK to update directly over their installed app without uninstalling or wiping rules, VIP/block lists, or bridge tokens.

---

## 6. Verifying Downloaded Release APKs

Before installing any release APK, verify its SHA-256 checksum and signing certificate digest:

```bash
sha256sum -c SHA256SUMS.txt
apksigner verify --print-certs app-liteFlavor-release.apk
apksigner verify --print-certs app-apkFlavor-release.apk
```

Compare the printed `certificate SHA-256 digest` against the fingerprint in the release notes.
