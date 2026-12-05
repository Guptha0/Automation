# Third-Party Notices & Attribution

## Upstream Project

This repository is a fork of **Automation** (`com.jens.automation2`), created by **Jens Schröder**.

- **Original Copyright:** Copyright (C) Jens Schröder
- **Upstream Homepage:** https://server47.de/automation/
- **Upstream Repository:** https://git.server47.de/jens/Automation.git
- **License:** GNU General Public License v3.0 or later (`GPL-3.0-or-later`)

## Fork Maintainer Attribution

- **Modifications Copyright:** Copyright (C) 2026 C V PRAJWAL GUPTHA
- **Fork Name:** Automation Call Screener (`com.jens.automation2`)
- **License:** GNU General Public License v3.0 or later (`GPL-3.0-or-later`)

---

## Bundled In-Tree Source Components

| Component | Package / Source | License / Attribution |
| :--- | :--- | :--- |
| `libsuperuser` | `eu.chainfire.libsuperuser` | Copyright (C) 2012-2019 Jorrit "Chainfire" Jongma — Apache License 2.0 |
| `AESCrypt` | `com.jens.automation2.AESCrypt` | Copyright (C) 2014 Scott Alexander-Bown (`scottyab/AESCrypt-Android`) — Apache License 2.0 |
| `MyOreoWifiManager` | `com.jens.automation2.actions.wifi_router` | Adapted from `aegis1980/WifiHotSpot` (upstream dependency) |

---

## Runtime Dependencies (`apkFlavorReleaseRuntimeClasspath`)

| Artifact | Version | License |
| :--- | :--- | :--- |
| `androidx.core:core` | `1.13.1` | Apache License 2.0 |
| `androidx.appcompat:appcompat` | `1.7.0` | Apache License 2.0 |
| `com.google.android.material:material` | `1.12.0` | Apache License 2.0 |
| `androidx.constraintlayout:constraintlayout` | `2.1.4` | Apache License 2.0 |
| `androidx.recyclerview:recyclerview` | `1.3.2` | Apache License 2.0 |
| `androidx.swiperefreshlayout:swiperefreshlayout` | `1.1.0` | Apache License 2.0 |
| `androidx.security:security-crypto` | `1.1.0-alpha06` | Apache License 2.0 |
| `androidx.biometric:biometric` | `1.1.0` | Apache License 2.0 |
| `androidx.work:work-runtime` | `2.9.1` | Apache License 2.0 |
| `org.apache.commons:commons-lang3` | `3.20.0` | Apache License 2.0 |
| `com.linkedin.dexmaker:dexmaker` | `2.28.6` | Apache License 2.0 |
| `org.jetbrains:annotations` | `26.1.0` | Apache License 2.0 |

### Proprietary Play / APK Flavor Dependencies (Excluded from `fdroidFlavor`)

| Artifact | Version | License |
| :--- | :--- | :--- |
| `com.google.android.gms:play-services-location` | `20.0.0` | Android Software Development Kit License (`googlePlayFlavor` & `apkFlavor` only) |
| `com.google.firebase:firebase-appindexing` | `20.0.0` | Apache License 2.0 (`googlePlayFlavor` & `apkFlavor` only) |

---

## Development & Test Dependencies Only

| Artifact | Version | License |
| :--- | :--- | :--- |
| `junit:junit` | `4.13.2` | Eclipse Public License 1.0 (test scope only) |
| `org.json:json` | `20231013` | JSON License (unit test scope only) |
| `androidx.test.ext:junit` | `1.2.1` | Apache License 2.0 (androidTest scope only) |
| `androidx.test.espresso:espresso-core` | `3.4.0` | Apache License 2.0 (androidTest scope only) |

---

## Companion Bridge & External Apps (`call_screener/`)

- **Termux** is an independent third-party project (`https://termux.dev`, GPLv3). **Automation Call Screener** bundles no Termux code and only sends explicit `com.termux.RUN_COMMAND` intents when explicitly enabled by the user.
- Companion reference bridge (`call_screener/`) is implemented using **Python 3 Standard Library only** (`0` third-party pip packages required), licensed under `GPL-3.0-or-later`.
- UI icons and badges inside the Ops Console are original project vector drawables (`GPL-3.0-or-later`); monospace terminal typography uses Android platform `monospace`.
- Bundled offline mirror matches `app/src/main/assets/NOTICE.txt`.
