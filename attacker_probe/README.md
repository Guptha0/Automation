# Standalone Attacker Probe (`attacker_probe/`)

An isolated, third-party-app adversarial harness kept **strictly outside** all `io.github.guptha0.automation` APK build flavors.

## What It Tests

1. **`loopback_fuzzer.py` (Host / CI / Offline Bridge Fuzzer):**
   - Spins up the real Python `call_screener.bridge_server` on an ephemeral `127.0.0.1:0` port and verifies:
     - Unauthenticated requests (`401`)
     - Forged `X-Bridge-Signature` (`401`)
     - Replay attack reusing `X-Bridge-Nonce` (`401`)
     - Expired `X-Bridge-Timestamp` outside ±60s (`401`)
     - Oversized `> 64 KB` payload (`413`)
     - Unexpected JSON keys / schema injection (`400`)
     - Session path traversal (`../secret`, `400`)
     - Authentic `/v3/handshake` challenge & HKDF-separated response `X-Bridge-Signature` (`200` + signature verified)

2. **`AttackerProbeTest.java` (Android Instrumentation Probe via `adb`):**
   - Launches from a separate third-party UID (`com.example.probe`) against a device/emulator running `io.github.guptha0.automation`:
     - Direct launch of unexported `ActivityBridgeToken`, `ActivityManageRule`, `ActivitySecurityEvents`, `ActivitySensitiveConfirm` -> expects `SecurityException`
     - Direct `startService` of `AutomationService` -> expects `SecurityException`
     - Forged implicit/explicit broadcast delivery to `BroadcastListener` -> expects silent drop / blocked
     - `FileShareProvider` path traversal query (`content://io.github.guptha0.automation.fileprovider/../shared_prefs/...`) -> expects `SecurityException`

## Usage

- Localhost bridge fuzzing (no device needed):
  ```bash
  python3 attacker_probe/loopback_fuzzer.py
  ```
- Full runner (bridge fuzzer + optional connected `adb` instrumentation run):
  - Windows PowerShell: `.\tools\run_attacker_probe.ps1`
  - Linux/macOS: `bash tools/run_attacker_probe.sh`
