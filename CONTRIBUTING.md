# Contributing to Automation Call Screener

Thank you for helping improve **Automation Call Screener**! Please read these guidelines carefully before opening an issue or pull request.

## Code of Conduct

All contributors and maintainers agree to follow our [Code of Conduct](CODE_OF_CONDUCT.md).

## Licensing & Attribution Rules (GPL-3.0-or-later)

1. This project is a GPL-3.0-or-later fork of Jens Schröder's **Automation** (`com.jens.automation2`).
2. **Never delete or modify existing upstream copyright headers or attributions** (`Jens Schröder`, `libsuperuser`, `AESCrypt`, etc.).
3. Add `// SPDX-License-Identifier: GPL-3.0-or-later` (or `# SPDX-License-Identifier: GPL-3.0-or-later` for Python/Shell) to newly created source files.
4. Any new Gradle dependency requires clear license compatibility with GPL-3.0 and an entry in [`NOTICE.md`](NOTICE.md) + `values/strings.xml` (`aboutThirdPartyText`).

## Development Workflow

1. Fork the repository and create a topic branch from `master`:
   - `feat/<short-name>` for features
   - `fix/<short-name>` for bug fixes
   - `docs/<short-name>` for documentation
   - `sec/<short-name>` for security hardening
2. Keep pull requests focused and minimal in diff scope.
3. Preserve fail-open call behavior and loopback-only network guarantees (`LocalBridgeAction.isLoopbackUrl()`, `network_security_config.xml`).
4. Never commit keystores (`*.jks`, `*.keystore`), real tokens, phone numbers, `local.properties`, `keystore.properties`, or personal file paths.

## Pre-Submission Verification Checklist

Run these checks locally before submitting a PR:

```bash
# 1. Android JUnit tests + Debug build
./gradlew testApkFlavorDebugUnitTest assembleApkFlavorDebug

# 2. Android Lint (Release)
./gradlew lintApkFlavorRelease

# 3. Companion Bridge Python tests
python3 -m unittest discover -s call_screener/tests -v

# 4. Verify all three flavors compile
./gradlew assembleApkFlavorRelease assembleFdroidFlavorRelease assembleGooglePlayFlavorRelease
```

On Windows PowerShell, use `.\gradlew.bat` with `JAVA_HOME` set to JDK 17. See [docs/BUILDING.md](docs/BUILDING.md) for full details.

## Reporting Security Issues

**Do not open public GitHub issues for security vulnerabilities.** Follow [SECURITY.md](SECURITY.md) for coordinated private disclosure.
