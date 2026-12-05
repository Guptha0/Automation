## Summary

Describe the change and reference any related issue (`Closes #<id>`).

## Type of Change

- [ ] Bug fix
- [ ] Security hardening / dependency update
- [ ] New feature (with safe fail-open default)
- [ ] Documentation / CI maintenance

## Checklist

- [ ] Upstream copyright headers (`Jens Schröder`, `libsuperuser`, `AESCrypt`, etc.) were kept completely intact.
- [ ] Added `SPDX-License-Identifier: GPL-3.0-or-later` to any newly added source files.
- [ ] Ran `./gradlew testApkFlavorDebugUnitTest assembleApkFlavorDebug lintApkFlavorRelease`.
- [ ] Ran `python3 -m unittest discover -s call_screener/tests -v`.
- [ ] Verified no personal paths, tokens, keystores, or phone numbers are included in the diff.
- [ ] Updated `README.md` / `docs/` / `CHANGELOG.md` / `NOTICE.md` if behavior or dependencies changed.
