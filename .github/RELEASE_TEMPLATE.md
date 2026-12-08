## Automation `<VERSION>` (`versionCode <CODE>`)

### Which APK should I download?
- **`app-liteFlavor-release-signed.apk` (Recommended Default):** Call screening, audio routing, and local Termux loopback bridge (`127.0.0.1`) only. Omits SMS, Accessibility, and Notification Listener permissions (`21` permissions total).
- **`app-fdroidFlavor-release-signed.apk` (FOSS Full Edition):** Full upstream automation rules + AI Call Screening using 100% open-source dependencies (zero proprietary Google Play Services libraries).
- **`app-apkFlavor-release-signed.apk` (Full Edition + Play Services Location):** Adds full upstream automation rules (`SEND_SMS`, `BIND_ACCESSIBILITY_SERVICE`, `BIND_NOTIFICATION_LISTENER_SERVICE`, location/Play Services; `43` permissions total). Sideloading on Android 14/15 may require the temporary Play Protect workaround documented in [README.md](../README.md#option-b-install-full-edition-apkflavor--play-protect-workaround).

### Signing Certificate & In-Place Updates
Every release increments `versionCode` (`+1`) with `applicationId "io.github.guptha0.automation"` and is signed with the exact same **`my-release-key.jks`** (`alias: automation_release`). Users upgrading from an earlier matching-flavor release (`v2.1.2+`) can tap the new APK to update directly in place without uninstalling — all rules, VIP/block lists, encrypted call logs, and Android Keystore bridge tokens remain preserved automatically.

Verify downloaded APKs with `apksigner verify --print-certs <apk>` before installing:
- **Signer #1 Certificate SHA-256 Digest:**
  `<PASTE_64_HEX_SHA256_FROM_WORKFLOW_LOG>`

### SHA-256 Checksums (`SHA256SUMS.txt`)
```text
<SHA256_FULL>    app-apkFlavor-release-signed.apk
<SHA256_LITE>    app-liteFlavor-release-signed.apk
<SHA256_FDROID>  app-fdroidFlavor-release-signed.apk
```
Run `sha256sum -c SHA256SUMS.txt` (or `Get-FileHash` on Windows) before installing.

### Upstream Credit & License
Fork of **Automation** (`com.jens.automation2`) by Jens Schröder — licensed under **GNU GPL-3.0-or-later**. Modifications Copyright (C) 2026 **C V PRAJWAL GUPTHA**.
