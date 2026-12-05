# Security Architecture & Vulnerability Disclosure Policy

## Reporting a Vulnerability

If you discover a security vulnerability in **Automation Call Screener** (`com.jens.automation2`) or the companion `call_screener/` bridge:

1. **Do NOT open a public GitHub issue or pull request** containing exploit details or PoCs.
2. **Preferred once hosted on GitHub:** Report privately via **GitHub Private Vulnerability Reporting** (*Security -> Advisories -> Report a vulnerability* in this repository).
3. **Direct fallback / pre-publish email:** Send encrypted or plain-text details to **`cluieii@proton.me`** with subject starting **`[Security]`**. Never send personal tokens, secrets, or real call recordings.
4. Include affected flavor/version (`VERSION_NAME`, commit SHA), reproduction steps, security impact, and any suggested patch.
5. **Response expectations (best effort):** As an independent community-maintained fork, vulnerability triage, fixes, and disclosure timelines are handled on a best-effort basis without commercial SLA.

### Supported Versions

| Version | Supported |
| :--- | :--- |
| `2.1.x-hardened` (`versionCode >= 210`) | Yes (Active) |
| `< 2.1.0` | Upgrade recommended |

---

## Security Architecture Summary (`minSdk 29` – `targetSdk 35`)

### 1. Trust Boundaries & Network Isolation

- **Loopback Isolation (`LocalBridgeAction` + `NetGuard`):** All bridge RPCs strictly accept literal loopback addresses (`127.0.0.1`, `localhost`, `::1`) with HTTP `3xx` redirects disabled, IPv4-mapped IPv6 / octal / hex obfuscation rejected, and DNS bypass avoided. Global `android:usesCleartextTraffic="false"` and `network_security_config.xml` block cleartext HTTP externally.
- **Bridge Protocol v3 (Mutual Authentication & Replay Protection):** Derives separate `request_key` and `response_key` via `HKDF-SHA256` from the 256-bit shared master secret, authenticates both HTTP requests and HTTP responses with constant-time `HMAC-SHA256`, validates `X-Bridge-Timestamp` (`±60s`), rejects reused 128-bit `X-Bridge-Nonce` values, and challenges `/v3/handshake` before trusting randomized high pairing ports. Legacy static `X-Bridge-Token` headers are **OFF by default**.
- **Fail-Open Reliability:** Any bridge timeout (`> 3s`), unreachable socket, or response HMAC mismatch transitions session state safely and lets incoming calls ring normally.

### 2. Untrusted Caller Input, Termux & Sensitive Action Guards

- **Termux Allowlist (`TermuxCommandAction`):** Scripts are restricted exclusively to `/data/data/com.termux/files/home/call_screener/**/*.sh` (`^[a-zA-Z0-9._-]+\\.sh$`). Arguments pass via bounded `String[]` (`MAX_ARGS_COUNT = 8`, `MAX_ARG_LENGTH = 256`) stripped of shell metacharacters, never via `sh -c`.
- **Single-Pass Placeholder Substitution (`ActionSequencer`):** Data-only placeholders (`{caller}`, `{caller_name}`, `{time}`, `{date}`, `{rule_name}`, `{intent}`, `{urgency}`, `{summary}`, `{outcome}`) substitute in a single pass so caller text containing `{...}` cannot trigger recursive expansion.
- **Action Guardrails & Caps:** `SmsGuardHelper` enforces short-code blocking (`< 7` digits), premium-rate prefix blocking, `3/hr` per destination, and `10/day` global caps. `AudioAndDeviceActions` restricts opt-in URL opening strictly to `https://`. `ActionSequencer` enforces a single-call screening mutex, max 50 actions / 10 min runtime, and guaranteed `finally` audio restore.
- **Biometric Gate & Emergency Lockdown (`SensitiveActionGate` + `LockdownManager`):** Creating/enabling high-risk rules, JSON rule imports (`active=false` forced), token reveal/rotation, and lifting **Lockdown** require hardware `BiometricPrompt` / device credential verification behind tapjacking-hardened UI (`FLAG_SECURE`, `filterTouchesWhenObscured`, `setHideOverlayWindows(true)`).

### 3. Data at Rest, Integrity Telemetry & Privacy

- **Encrypted Rule Store (`RuleStoreCrypto`):** `Automation_settings.xml` is encrypted and authenticated with Keystore `AES-256-GCM` + `HMAC-SHA256` (`RULEENC1:`). Integrity/MAC tampering automatically disables rules fail-safely and records a `HIGH` `SecurityEventStore` alert.
- **Encrypted Call Logs (`CallScreeningLogDb`):** `caller_number`, `details`, `summary`, and `transcript` fields use Keystore `AES-256-GCM` (`LogCryptoHelper`), plus optional **Paranoid** RSA-2048 OAEP unlock-required hybrid encryption (`HybridLogCrypto` `HYB1:`), SQLite `PRAGMA secure_delete = ON`, `VACUUM` on purge, `allowBackup="false"`, R8 debug log stripping, and `VISIBILITY_PRIVATE` notifications.

---

## Known Limitations & Honest Out-of-Scope Boundaries

- **Rooted Device / Kernel Hooks / Compromised OS:** A device with `root` access, malicious Xposed/Frida instrumentation, or modified Android system/vendor firmware can bypass any user-space sandbox or hardware Keystore boundary and is **explicitly out of scope**.
- **Anti-Tamper Telemetry:** Signing certificate (`SHA-256`), debuggable, and `PermissionMonitorWorker` checks provide defense-in-depth detection and logging, not standalone invulnerability against a privileged local attacker.
- **Pre-Android 11 STIR/SHAKEN & Termux Global Config:** Devices on API 29 lack OS carrier verification metadata (`API 30+`), and Termux `allow-external-apps = true` relies on the user restricting `RUN_COMMAND` permission solely to `com.jens.automation2`.

See [docs/THREAT_MODEL.md](docs/THREAT_MODEL.md), [docs/MASVS_CHECKLIST.md](docs/MASVS_CHECKLIST.md), and [docs/HARDENING_GUIDE.md](docs/HARDENING_GUIDE.md) for detailed references.
