# STRIDE Threat Model — Automation (`io.github.guptha0.automation`)

This threat model analyzes assets, trust boundaries, attackers, threats (STRIDE), mitigations, and explicit out-of-scope assumptions across the Android application and its local Termux companion bridge (`call_screener/`).

---

## 1. Protected Assets

1. **Bridge Shared Secret (`256`-bit random master key)** — authenticates `/v2/*` & `/v3/*` loopback RPCs.
2. **Call Logs, Caller PII, Audio Metadata & AI Transcripts (`call_screening_log.db`)** — encrypted at rest.
3. **Automation Rules & Triggers Store (`Automation_settings.xml` -> encrypted/MAC-protected rule store)** — governs SMS, Termux script launch, URL triggers, and call handling.
4. **Device Telephony & Messaging Capabilities** — `ANSWER_PHONE_CALLS`, `SEND_SMS`, `com.termux.permission.RUN_COMMAND`, `BIND_ACCESSIBILITY_SERVICE`.

---

## 2. Explicit Attacker Profiles & Out-of-Scope Boundaries

| Attacker Profile | Capabilities | Covered? |
| :--- | :--- | :--- |
| **(a) Malicious App on Same Device** | Standard unprivileged third-party app with `INTERNET` permission, ability to bind unprivileged loopback ports, send intents/broadcasts, launch activities, or draw overlays (`SYSTEM_ALERT_WINDOW`). | **YES** |
| **(b) Physical Access (Locked / Unlocked)** | Opportunistic attacker with brief possession of a locked or temporarily unlocked phone; reads notifications, recents thumbnails, clipboard, or attempts destructive rule edits. | **YES** |
| **(c) Malicious Imported Rules / Configs** | Crafted JSON/XML automation rule bundle containing shell injection, remote URL exfiltration, hidden SMS auto-replies, or unsafe triggers. | **YES** |
| **(d) Loopback Port Squatting / Impersonation** | Same-device rogue process binding `127.0.0.1:5001` before Termux starts and returning spoofed AI transcripts / "urgent" escalation responses to trick Automation into hanging up or handing off calls. | **YES** |
| **(e) Supply Chain** | Compromised Gradle dependency, unpinned GitHub Action tag, tampered Termux pip package, or unsigned/tampered APK distribution. | **YES** |
| **(f) Reverse Engineering** | Static/dynamic inspection of open-source APK (`io.github.guptha0.automation`). Source code is public GPL-3.0; **obfuscation is NOT relied on as a security control.** Secrets live exclusively in hardware Keystore / user runtime config. | **YES** |
| **Root / Kernel / Malicious OEM (Out of Scope)** | Compromised `root` UID, malicious Xposed/Frida kernel hooks, or compromised Android OS / hardware vendor firmware can bypass any user-space Android sandbox or Keystore boundary. | **OUT OF SCOPE** |

---

## 3. STRIDE Threat Matrix

| STRIDE Category | Threat Example | Attacker | Mitigation Control |
| :--- | :--- | :--- | :--- |
| **S — Spoofing** | Rogue local process impersonates Termux bridge on `127.0.0.1` returning forged JSON responses. | (a), (d) | Mutual auth (v3): signed responses (`HMAC-SHA256` with derived `response_key` via HKDF-SHA256), random high pairing port, periodic `/v3/handshake` challenge, constant-time compare (`MessageDigest.isEqual`), immediate `UNTRUSTED` state + fail-open ring + `SECURITY EVENT`. |
| **S — Spoofing** | External app triggers `AutomationService` / rule broadcast / `FileShareProvider` / internal activity. | (a) | `android:exported="false"` + `taskAffinity=""` on all non-launcher/system components; `BroadcastListener` off by default requiring per-install random secret + allowlisted package when enabled; explicit `Intent` targeting only. |
| **T — Tampering** | Rule file modified externally in storage or crafted rule imported to run arbitrary scripts/SMS. | (a), (c) | Keystore AES-256-GCM encryption + integrity MAC over stored rules (MAC mismatch disables all rules & logs high-severity `SECURITY EVENT`); JSON import schema validation + mandatory review dialog + imported rules created disabled; single fixed Termux root (`~/call_screener/`). |
| **T — Tampering** | APK repackaging / tampered runtime environment. | (e), (f) | Build-time signing cert SHA-256 verification, `debuggable=false`, installer & root informational posture check + `SECURITY EVENT` logging; user verification via `apksigner` / `sha256sum`. |
| **R — Repudiation** | Silent execution of SMS, Termux scripts, or sensitive setting changes without audit trail. | (a), (b) | Append-only encrypted `SECURITY EVENTS` log + per-action encrypted execution traces; biometric gate on creating/enabling sensitive actions, token reveal/rotation, and rule import. |
| **I — Information Disclosure** | Caller number, transcript, or token leaked via lock screen, recents thumbnail, overlays, clipboard, backups, or debug logs. | (a), (b) | `VISIBILITY_PRIVATE` notifications + redacted widgets, `FLAG_SECURE`, `setRecentsScreenshotEnabled(false)` (API 33+), `filterTouchesWhenObscured` + `setHideOverlayWindows(true)` (API 31+), `EXTRA_IS_SENSITIVE` + 30s clipboard wipe, `allowBackup="false"`, R8 stripping `Log.v/d/i`, optional Paranoid hybrid RSA/AES Keystore unlock-required log encryption. |
| **D — Denial of Service** | Offline bridge, stuck socket, overlay trap, or Android 15 FGS crash drops incoming calls. | (a), (d) | Fail-open `RuleEngine` (bridge offline/untrusted/error -> `RING_THROUGH` / `SKIP`), 3s HTTP timeouts, max `64 KB` body cap, `ActionSequencer` single-call mutex + guaranteed `finally` speaker/audio restore + hard caps (50 actions / 10 min), `specialUse` FGS + `onTimeout()` + exception-safe `startForeground`. |
| **E — Elevation of Privilege** | Caller input triggers shell injection (`$()`, `;`), path traversal (`..`), SMS abuse, or external network SSRF/exfiltration. | (a), (c) | Fixed allowlist script dir (`call_screener/*.sh`), `String[]` args + strict metacharacter sanitizer, `NetGuard` loopback-only default + domain allowlist HTTPS-only for opt-in URL actions, SMS rate limiter (3/hr per number, 10/day, short-code block), Hardening Modes (`Standard` / `Hardened` / `Paranoid`) + instant **Lockdown**. |

---

## 4. Residual Risks & Honest Limitations

- **Root / Compromised ADB / Termux UID:** Same-UID Termux compromises or root tools can inspect loopback traffic or `~/.call_screener_token` (`chmod 600`).
- **Termux Global `allow-external-apps = true`:** Termux uses a single global property; users **must** grant `com.termux.permission.RUN_COMMAND` **only** to `io.github.guptha0.automation`.
- **Anti-Tamper Checks Are Defense-in-Depth Only:** Signing cert / root / debuggable checks run in user space and can be patched out on a rooted device; they are paired with Keystore hardware binding and fail-safe defaults rather than treated as standalone protection.
- **Pre-API 30 Carrier Spoofing & API 34+ Special Permissions:** Devices below Android 11 lack STIR/SHAKEN status; sideloaded APKs on Android 13+ require manual *Allow restricted settings* unlock for Accessibility/SMS if enabled by the user.
