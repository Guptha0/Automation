# Changelog

All notable changes to this project will be documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.1.0/), and this fork adheres to Android `versionCode` + semantic-style versioning.

## [Unreleased]

### Added
- **Phases 1–12 Hardening (`minSdk 29` – `targetSdk 35`):**
  - Minimal `liteFlavor` (Call Screening + Loopback Bridge permissions only) alongside `apkFlavor`, `fdroidFlavor`, and `googlePlayFlavor`.
  - `HardeningMode` (`Standard`, `Hardened`, `Paranoid`) and `NetGuard` strict loopback egress policy + HTTPS allowlists.
  - Bridge Protocol v3 mutual `HMAC-SHA256` authentication using `HKDF-SHA256` request/response key separation, `/v3/handshake` trust check, and randomized high ports.
  - `RuleStoreCrypto` (`RULEENC1:` Keystore `AES-256-GCM` + `HMAC-SHA256` with tamper quarantine) and `HybridLogCrypto` (`HYB1:` unlock-required RSA-2048 OAEP + AES-GCM logs).
  - `ActionSequencer` with single-call mutex, cancellable waits on call end / Panic / Lockdown, action/runtime caps, guaranteed `finally` audio cleanup, and single-pass placeholder substitution.
  - `SensitiveActionGate`, `LockdownManager`, `RuleJsonPortability` (schema-validated imports forced disabled), `SmsGuardHelper` rate limits, `PermissionMonitorWorker`, `DoctorDiagnosticsHelper`, `RuleTemplatesLibrary`, and unified **Security Center**.
  - Standalone `attacker_probe/` harness (`loopback_fuzzer.py` + `AttackerProbeTest.java`), `app/lint.xml` security rules, `tools/security_audit.{ps1,sh}`, and compliance docs (`THREAT_MODEL.md`, `MASVS_CHECKLIST.md`, `HARDENING_GUIDE.md`).
- **Offline About / Help & Support / Contact Us (Phase B):**
  - Bundled `assets/` legal & changelog notices (`LICENSE.txt`, `NOTICE.txt`, `PRIVACY.txt`, `CHANGELOG_HIGHLIGHTS.txt`) + searchable `ActivityTextDocViewer`.
  - Upgradable `ActivityAbout` and `ActivityHelp` (getting-started cards, 8 expandable FAQs, troubleshooting actions).
  - `ContactUsHelper` mailto: chooser with opt-in redacted diagnostics preview (`cluieii@proton.me`), `<queries>` `mailto` visibility across all flavors, and no-email-app clipboard fallback.

### Changed
- Renamed launcher/app display name to **Automation Call Screener** (`com.jens.automation2` package ID retained for upgrade compatibility).
- Replaced pre-release Termux bridge paths with generic `call_screener/` reference implementation (`handler.sh`, `~/.call_screener_token`) and automatic one-time rule migration + masked caller numbers in operational logs (`Trigger`, `PhoneStatusListener`).
- Prepared `git filter-repo` history cleanup commands in internal release documentation (awaiting explicit maintainer review before any history rewrite).

## [2.1.2-hardened] (`versionCode 212`)

### Changed
- **Unique Fork `applicationId` (`io.github.guptha0.automation`):** Switched `applicationId` from upstream `com.jens.automation2` to `io.github.guptha0.automation` (preserving Java/Kotlin namespace `com.jens.automation2`) for collision-free Official F-Droid distribution and side-by-side installs.
- **Side-by-Side Isolation:** Scoped `FileShareProvider` authority (`${applicationId}.fileprovider`), default `SharedPreferences` backup exclusions, wake locks, notification channel IDs, `PackageManager` self-lookup, and internal broadcast action prefixes per `BuildConfig.APPLICATION_ID`.
- **F-Droid Repository & Metadata Alignment:** Updated `tools/fdroid/io.github.guptha0.automation.yml` and `.github/workflows/fdroid-repo.yml` to `io.github.guptha0.automation` (`2.1.2-hardened-fdroid`, `versionCode 212`).

## [2.1.1-hardened] (`versionCode 211`)

### Added & Improved
- **Custom Adaptive & Legacy Launcher Branding:** Replaced default Android Studio launcher art with cleaned metallic gear + cyan circuit-shield icons on `#0D131A` dark slate across `mipmap-{mdpi,hdpi,xhdpi,xxhdpi,xxxhdpi}`, adaptive `mipmap-anydpi-v26` + API 33+ monochrome layer, `fastlane/.../images/icon.png`, and monochrome status-bar vector icon `ic_stat_automation.xml`.
- **In-Place Upgrade Architecture:** Added `AppUpdateManager` startup/package-replaced schema tracking so `EncryptedSharedPreferences`, Android Keystore bridge tokens, VIP/block lists, and rules persist cleanly across upgrades without resetting settings; added **Check for updates** guidance row in `ActivityAbout` (`0` extra network permissions).
- **UI, Location & Rule Picker Fixes:** Restored `Automation` display name, fixed single-line Overview version pill, upgraded Location capture (`FUSED_PROVIDER` / GNSS / Network active fixes + live accuracy readout), and restored all built-in + Phase 6/7 Rule Editor triggers and actions.

## [2.1.0-hardened] (`versionCode 210`)

### Added
- Restored upstream `LICENSE` and attribution to Jens Schröder (`com.jens.automation2`, GPL-3.0-or-later) alongside fork maintainer attribution (`C V PRAJWAL GUPTHA`).
- **Ops Console UI/UX Redesign:** Dark & Light themes, Canvas telemetry views, Log Explorer, Live Transcript monitor, 7-day screening schedule grid, Call Simulator, Onboarding wizard, adaptive widget, and QS tile.

## [2.0.0-hardened] (`versionCode 200`)

### Security & Reliability
- Tightened foreground service types to `specialUse` on Android 14/15 with `Service.onTimeout()` graceful shutdown.
- Initialized loopback `HMAC-SHA256` Bridge Protocol v2 with Keystore AES-GCM secret storage, field-encrypted SQLite call logs, `FLAG_SECURE`, and `BiometricPrompt` gating.
