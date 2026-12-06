# Operational Hardening Guide — Automation Call Screener

This guide covers choosing a flavor, configuring Hardening Modes, securing Termux integration, verifying releases, and using emergency **Lockdown**.

---

## 1. Flavor Selection

| Flavor | Attack Surface & Permissions | Recommended For |
| :--- | :--- | :--- |
| **`liteFlavor`** | Call Screening + Loopback Bridge only (omits `WRITE_SECURE_SETTINGS`, Device Admin, Accessibility Service, `SEND_SMS`, `CALL_PHONE`) | Users who only want AI/automated call screening with minimal OS exposure |
| **`fdroidFlavor`** | Full automation engine minus proprietary Google Play Services / Firebase AppIndexing | F-Droid / FOSS-only setups |
| **`apkFlavor`** / **`googlePlayFlavor`** | Full automation suite (Location/Activity triggers in `apkFlavor`/`googlePlayFlavor`; Play flavor omits Accessibility/SMS/DeviceAdmin where restricted) | Advanced full-device automation users |

---

## 2. Choosing a Hardening Mode (`Settings -> Hardening Mode`)

1. **`STANDARD`** — Preserves classic automation flexibility (explicit opt-in triggers allowed, standard Keystore encrypted logs).
2. **`HARDENED` (Recommended Default)** — Enforces Protocol v3 mutual auth on the bridge, loopback-only network policy (`NetGuard`), strict Termux allowlist (`~/call_screener/*.sh`), SMS rate caps (3/hr per caller, 10/day, short-code blocking), external broadcast/activity package allowlists, and `BiometricPrompt` confirmation on sensitive rule actions.
3. **`PARANOID`** — Adds Keystore RSA-2048 OAEP (`setUnlockedDeviceRequired(true)`) + AES-256-GCM hybrid encryption for call screening logs, disables JSON rule import, redacts sensitive numbers in exports and diagnostics, and blocks external HTTP URLs and unallowlisted external intents.

---

## 3. Termux Bridge Hygiene (`call_screener/`)

- Store scripts strictly under `/data/data/com.termux/files/home/call_screener/*.sh` (`handler.sh`, `start_bridge.sh`).
- Restrict permissions on `~/.call_screener_token` (`chmod 600`) and avoid printing tokens into shell history (`cat` / `history -c`).
- Bind `bridge_server.py` strictly to `127.0.0.1` on an unprivileged high port (`> 32768`, randomized during pairing in Protocol v3).
- When enabling `allow-external-apps = true` in `~/.termux/termux.properties`, confirm in Android **Settings -> Apps -> Termux -> Permissions** that `RUN_COMMAND` is granted only to `io.github.guptha0.automation`.

---

## 4. Instant Emergency Controls

- **Global Pause / Panic Disable (`Overview` / Quick Tile / Widget):** Immediately stops active call-screening sequences and lets all incoming calls ring normally (`RING_THROUGH`).
- **Security Lockdown (`Security Center -> Activate Lockdown`):** Persistently cancels active sequences, blocks all high-risk/sensitive actions (`SEND_SMS`, `TERMUX_COMMAND`, external intents/broadcasts, Wi-Fi/settings toggles), forces call screening fail-open, and requires biometric/device-credential verification (`ActivitySensitiveConfirm`) to lift.

---

## 5. Verifying Release Binaries & Diagnostics

Before sideloading or updating an APK, verify the APK signature matches your trusted release certificate:
```bash
apksigner verify --print-certs AutomationCallScreener-apkFlavor-release.apk
```
To troubleshoot issues safely before sharing logs, use **Overview -> System Doctor & Templates -> System Doctor**: sensitive bearer tokens, phone numbers, and filesystem paths are redacted automatically (`DoctorDiagnosticsHelper`), while signing status, permission state, and bridge v3 health remain visible.

> **Important Security Boundary:** Devices with `root` access, custom kernel hooks (Xposed/Frida), or unlocked/tampered OS images break Android sandbox and Keystore guarantees and are outside the threat model of any user-space Android app.
