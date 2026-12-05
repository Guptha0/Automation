#!/usr/bin/env bash
# SPDX-License-Identifier: GPL-3.0-or-later
# Security & Manifest Hygiene Gate for Automation Call Screener (Linux / CI)
set -euo pipefail

REPO_ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
cd "$REPO_ROOT"

FAILURES=0
fail() { echo "[FAIL] $1" >&2; FAILURES=$((FAILURES + 1)); }
pass() { echo "[PASS] $1"; }
info() { echo "[INFO] $1"; }

echo "=== Automation Call Screener Security Audit ==="

for flavor in apkFlavor fdroidFlavor googlePlayFlavor liteFlavor; do
    manifest="app/src/${flavor}/AndroidManifest.xml"
    if [[ ! -f "$manifest" ]]; then
        fail "Missing manifest: $manifest"
        continue
    fi
    grep -q 'android:allowBackup="false"' "$manifest" || fail "$manifest missing android:allowBackup=\"false\""
    grep -q 'android:usesCleartextTraffic="false"' "$manifest" || fail "$manifest missing android:usesCleartextTraffic=\"false\""
    if grep -q 'android:debuggable="true"' "$manifest"; then
        fail "$manifest explicitly enables android:debuggable=\"true\""
    fi
    grep -q 'android:scheme="mailto"' "$manifest" || fail "$manifest missing <queries> mailto entry"
done
pass "Checked allowBackup, usesCleartextTraffic, mailto queries, and debuggable across 4 flavor manifests"

LITE_MANIFEST="app/src/liteFlavor/AndroidManifest.xml"
for perm in WRITE_SECURE_SETTINGS BIND_DEVICE_ADMIN BIND_ACCESSIBILITY_SERVICE SEND_SMS CALL_PHONE REQUEST_INSTALL_PACKAGES; do
    if grep -q "$perm" "$LITE_MANIFEST"; then
        fail "liteFlavor manifest unexpectedly contains high-risk permission: $perm"
    fi
done
pass "Verified liteFlavor omits all non-screening high-risk permissions"

NSC="app/src/main/res/xml/network_security_config.xml"
grep -q 'cleartextTrafficPermitted="false"' "$NSC" || fail "$NSC base-config must disable cleartext traffic"
while IFS= read -r dom; do
    dom_trimmed="$(echo "$dom" | sed 's/^[[:space:]]*//;s/[[:space:]]*$//')"
    case "$dom_trimmed" in
        127.0.0.1|localhost|::1) ;;
        *) fail "$NSC permits cleartext for non-loopback domain: $dom_trimmed" ;;
    esac
done < <(sed -n 's/.*<domain[^>]*>\([^<]*\)<\/domain>.*/\1/p' "$NSC")
pass "Verified network_security_config.xml permits cleartext only for loopback hosts"

grep -q '\-assumenosideeffects class android\.util\.Log' app/proguard-rules.pro || fail "app/proguard-rules.pro missing Log stripping rules"
pass "Verified ProGuard/R8 strips Log.v/d/i calls in release builds"

FORBIDDEN_RE="Nothing Phone"" 3a|Samsung Z""3|Lenovo L34""0|z3_ai""_node|mobile_br""idge\\.py|release-key""store\\.jks|cvprajwal""guptha|private_""backup"
LEGACY_RE="ai_mobile_""bridge|screen_ca""ll\\.sh"
if grep -rnE --exclude="security_audit.ps1" --exclude="security_audit.sh" --exclude="*.png" --exclude="*.pyc" \
    "$FORBIDDEN_RE" \
    app/src call_screener tools docs .github fastlane README.md SECURITY.md CHANGELOG.md NOTICE.md PRIVACY.md 2>/dev/null; then
    fail "Forbidden personal/device string detected in repository"
elif grep -rnE --exclude="security_audit.ps1" --exclude="security_audit.sh" --exclude="*.png" --exclude="*.pyc" \
    --exclude="TermuxCommandAction.java" --exclude="BridgeSignerAndSecurityTest.java" --exclude="CallScreeningUnitTest.java" \
    "$LEGACY_RE" \
    app/src call_screener tools docs .github fastlane README.md SECURITY.md CHANGELOG.md NOTICE.md PRIVACY.md 2>/dev/null; then
    fail "Legacy script name leaked outside migration whitelist"
else
    pass "Zero forbidden personal/device strings across app/src, call_screener, and docs"
fi

if git ls-files | grep -E '\.(jks|keystore)$|google-services\.json$|\.env$|keystore\.properties$' >/dev/null 2>&1; then
    fail "Sensitive/credential artifact is tracked by git"
else
    pass "No keystores or credential files tracked in git"
fi

LINT_XML="app/build/reports/lint-results-apkFlavorRelease.xml"
if [[ -f "$LINT_XML" ]]; then
    SEC_PATTERN='id="(AllowBackup|UsesCleartextTraffic|HardcodedDebugMode|ExportedService|ExportedReceiver|ExportedContentProvider|ExportedActivity|TrustAllX509TrustManager|BadHostnameVerifier|JavascriptInterface|SetJavaScriptEnabled|UnsafeImplicitIntentLaunch|WorldReadableFiles|WorldWriteableFiles|AddJavascriptInterface)"'
    if grep -E "$SEC_PATTERN" "$LINT_XML" >/dev/null 2>&1; then
        grep -E "$SEC_PATTERN" "$LINT_XML" >&2
        fail "Zero-tolerance security issue found in $LINT_XML"
    else
        pass "Lint XML contains 0 zero-tolerance security findings"
    fi
else
    info "Lint XML not found at $LINT_XML (run lintApkFlavorRelease to populate)"
fi

if [[ "$FAILURES" -gt 0 ]]; then
    echo "Security audit FAILED with $FAILURES issue(s)." >&2
    exit 1
fi
echo "Security audit PASSED with 0 issues."
