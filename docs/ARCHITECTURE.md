# Architecture Overview

**Automation** (`io.github.guptha0.automation`) combines Jens Schröder's rule/trigger/action automation engine (forked from `com.jens.automation2`) with a hardened AI Call Screening subsystem and a decoupled local Termux bridge.

---

## 1. High-Level Data Flow (Incoming Call)

```
Incoming Call
   │
   ├──▶ [Android API 29+ CallScreeningService Role Held]
   │        └─ AutomationCallScreeningService.onScreenCall(details)
   │              • Captures STIR/SHAKEN verification status (API 30+)
   │              • Instant reject / silent ring if Blocklist or Reject-on-Spoof triggers
   │              • Otherwise fail-open respondToCall(allow) and pass context to RuleEngine
   │
   └──▶ PhoneStatusListener (Broadcast / Telephony state)
            └─ CallScreeningConfigStore.buildInput(...)
                  └─ RuleEngine.evaluate(input)
                        ├─ VIP Allowlist / Contacts (Unknown Only) ──▶ RING_THROUGH
                        ├─ Blocklist / Local Spam Regex / Spoof      ──▶ REJECT
                        ├─ Schedule / Calendar Busy / DND / Daily Cap ──▶ RING_THROUGH
                        ├─ Panic Switch / Missing Consent / Offline   ──▶ SKIP (Fail-Open)
                        └─ Eligible + Bridge Online                   ──▶ ANSWER_AND_SCREEN
                                 │
                                 ▼
                        CallScreeningManager + BridgeSessionManager
                           • Arms failsafe timer (15-60s)
                           • Dispatches HMAC-signed POST /v2/sessions (127.0.0.1:5001)
                           • Optionally triggers allowlisted ~/call_screener/handler.sh
                           • Polls /v2/sessions/{id} every 1.5s for live transcript UI
                           • Encrypts final summary & transcript in CallScreeningLogDb
```

---

## 2. Core Modules

| Component | Package / File | Responsibility |
| :--- | :--- | :--- |
| **Rule Engine** | `RuleEngine.java` | Pure-Java deterministic decision matrix (`ANSWER_AND_SCREEN`, `RING_THROUGH`, `REJECT`, `SKIP`) |
| **OS Call Screening** | `AutomationCallScreeningService.java` | Android `CallScreeningService` for STIR/SHAKEN status & pre-ring spam rejection |
| **Session Lifecycle** | `CallScreeningManager.java`, `BridgeSessionManager.java` | Failsafe timer, concurrent session cap (`1`), `/v2/sessions` polling, post-call actions |
| **Loopback Transport** | `LocalBridgeAction.java`, `BridgeSigner.java` | Strict loopback validation (`isLoopbackUrl`), HMAC-SHA256 signing, `HttpURLConnection` (no external HTTP libs) |
| **Keystore Secrets** | `BridgeSecurityStore.java` | Direct Keystore `AES-256-GCM` token storage (`StrongBox` preferred, TEE fallback) |
| **Encrypted Logs** | `CallScreeningLogDb.java`, `LogCryptoHelper.java`, `LogRetentionWorker.java` | Field-level AES-256-GCM SQLite storage + automatic retention pruning |
| **Termux Action** | `TermuxCommandAction.java` | Allowlisted `com.termux.RUN_COMMAND` dispatch under `/data/data/com.termux/files/home/call_screener/` |
| **Ops Console UI** | `ui/*`, `ActivityMainScreen`, `ActivitySecurityPosture`, `ActivitySmartScreeningSettings`, `ActivityCallScreeningLog` | Custom Canvas metrics/sparklines/rings, diffed log explorer, posture audit, onboarding |

---

## 3. Fail-Open & Availability Guarantees

- **Foreground Service Compliance:** `AutomationService` drops Android 15 `dataSync` quotas and implements `Service.onTimeout()` graceful shutdown.
- **Zero-Hang Watchdogs:** Bridge `/v2/status` probes enforce a 3-second timeout (`BridgeWatchdogWorker`); unavailable bridges immediately degrade to `RING_THROUGH` / `SKIPPED` so emergency calls are never lost.
