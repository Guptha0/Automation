# Privacy Policy — Automation Call Screener

**Effective Date:** 2026-04-01  
**Application ID:** `io.github.guptha0.automation` (GPL-3.0-or-later fork of Jens Schröder's *Automation*, `com.jens.automation2`)

---

## 1. Zero Telemetry & Zero Cloud Collection

**Automation Call Screener** contains **no analytics SDKs, no crash-reporting trackers, no advertising libraries, and no developer-operated backend servers**.

We do not collect, transmit, sell, or share any personal data.

---

## 2. Data Processed Strictly On-Device

Depending on the features you choose to enable, the app processes the following data **exclusively on your Android device**:

1. **Incoming Call Metadata (`READ_PHONE_STATE`, `READ_CALL_LOG`, `RoleManager.ROLE_CALL_SCREENING`):**
   - Incoming phone numbers and STIR/SHAKEN verification status (`API 30+`) are evaluated locally by `RuleEngine` against your allowlist, blocklist, schedule, DND status, and repeat-caller window.
2. **Contacts Lookup (`READ_CONTACTS`, optional):**
   - Used strictly on-device when **Unknown Callers Only** mode is active so saved contacts ring normally without screening.
3. **Call Screening Logs, Session Traces & Security Events (`call_screening_log.db`, `SecurityEventStore`):**
   - Stored in app-private storage (`Context.getFilesDir()` / SQLite database) with caller numbers and transcript/summary payloads **encrypted at rest** using Android Keystore `AES-256-GCM` (`LogCryptoHelper`).
   - In **Paranoid** mode, call screening log fields additionally use unlock-required `RSA-2048 OAEP` + `AES-256-GCM` hybrid sealing (`HybridLogCrypto`, `HYB1:`).
   - Automatic retention pruning (`default: 30 days`) and one-tap clear (SQLite `PRAGMA secure_delete = ON` + `VACUUM`) are built into **Call Screening Logs**.
   - **Screenshot Shield (`FLAG_SECURE`) & Recents Privacy:** Enabled by default (`setRecentsScreenshotEnabled(false)` on API 33+) on sensitive screens; system backups are disabled (`android:allowBackup="false"`).
4. **Encrypted Automation Rules (`RuleStoreCrypto`):**
   - Rules XML is encrypted and integrity-protected with Keystore `AES-256-GCM` + `HMAC-SHA256` (`RULEENC1:`). Integrity/MAC tampering fails closed and records a high-severity security event.
5. **Local Termux Loopback Bridge (`127.0.0.1`):**
   - Disabled unless explicitly configured and paired.
   - Network Security Config permits cleartext HTTP **only** on loopback (`127.0.0.1` / `localhost` / `::1`) and enforces TLS 1.2+ everywhere else (`NetGuard` further enforces strict HTTPS domain allowlists for opt-in external actions, disabled in Paranoid mode).
   - Requests and responses use Bridge Protocol v3 (`HKDF-SHA256` key separation + `HMAC-SHA256` + `±60s` timestamp/nonce replay checks) backed by Android Keystore (`StrongBox` / `TEE`).
   - If you configure a third-party AI provider inside your own Termux script (`~/call_screener/providers/`), audio or prompt data sent by your Termux script is governed by that provider's policy — by default, only the local `mock` provider is active.
6. **Optional SMS Auto-Reply (`apkFlavor` / `fdroidFlavor` only):**
   - Strictly **OFF by default**, absent from `liteFlavor` and `googlePlayFlavor`, rate-limited (`3/hr` per destination, `10/day` global), and blocked for short codes/premium prefixes.

---

## 3. Permissions Justification

| Permission | Purpose |
| :--- | :--- |
| `READ_PHONE_STATE` / `READ_CALL_LOG` / `ANSWER_PHONE_CALLS` | Detect incoming calls and execute fail-open screening actions |
| `READ_CONTACTS` | Bypass screening for saved contacts when *Unknown Callers Only* is enabled |
| `READ_CALENDAR` | Optional *Calendar Busy Only* schedule trigger |
| `SEND_SMS` | Optional, disabled-by-default follow-up SMS (`apkFlavor` / `fdroidFlavor` only; omitted in `googlePlayFlavor` and `liteFlavor`) |
| `FOREGROUND_SERVICE` + `FOREGROUND_SERVICE_SPECIAL_USE` | Maintain reliable local automation service on Android 14/15 (`specialUse` subtype) |
| `USE_BIOMETRIC` + `HIDE_OVERLAY_WINDOWS` | Gate sensitive rules, token access, Quarantine lift, and App Lock with overlay protection |
| `com.termux.permission.RUN_COMMAND` | Dispatch allowlisted scripts strictly inside `/data/data/com.termux/files/home/call_screener/*.sh` |
| `INTERNET` | Strictly loopback bridge (`127.0.0.1`) + opt-in HTTPS allowlisted actions |

---

## 4. Your Controls & Data Deletion

- **Panic Kill Switch & One-Tap Lockdown:** Instantly disables automated call screening (`RING_THROUGH`), cancels active sequences, and (in Lockdown) blocks sensitive actions until biometric verification.
- **Complete Removal:** Clearing Android app storage or uninstalling permanently destroys Keystore keys, encrypted rules, SQLite logs, security events, and bridge secrets.

---

## 5. Contact

For privacy or support inquiries, email **`cluieii@proton.me`** (also available via the in-app **Contact us** screen; zero device diagnostics or telemetry are included unless you explicitly opt in and preview them).
