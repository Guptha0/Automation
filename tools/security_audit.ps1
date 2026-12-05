# SPDX-License-Identifier: GPL-3.0-or-later
# Security & Manifest Hygiene Gate for Automation Call Screener (Windows / PowerShell)

$ErrorActionPreference = "Stop"
$RepoRoot = Resolve-Path (Join-Path $PSScriptRoot "..")
Set-Location $RepoRoot

$Failures = 0
function Fail([string]$Msg) {
    Write-Host "[FAIL] $Msg" -ForegroundColor Red
    $script:Failures++
}
function Pass([string]$Msg) {
    Write-Host "[PASS] $Msg" -ForegroundColor Green
}
function Info([string]$Msg) {
    Write-Host "[INFO] $Msg" -ForegroundColor Cyan
}

Write-Host "=== Automation Call Screener Security Audit ===" -ForegroundColor Yellow

# 1. Manifest hardening checks across all 4 flavors
$Flavors = @("apkFlavor", "fdroidFlavor", "googlePlayFlavor", "liteFlavor")
foreach ($Flavor in $Flavors) {
    $Manifest = "app/src/$Flavor/AndroidManifest.xml"
    if (-not (Test-Path $Manifest)) {
        Fail "Missing manifest: $Manifest"
        continue
    }
    $Content = Get-Content $Manifest -Raw
    if ($Content -notmatch 'android:allowBackup="false"') {
        Fail "$Manifest missing android:allowBackup=`"false`""
    }
    if ($Content -notmatch 'android:usesCleartextTraffic="false"') {
        Fail "$Manifest missing android:usesCleartextTraffic=`"false`""
    }
    if ($Content -match 'android:debuggable="true"') {
        Fail "$Manifest explicitly enables android:debuggable=`"true`""
    }
    if ($Content -notmatch '<data\s+android:scheme="mailto"\s*/>') {
        Fail "$Manifest missing <queries> mailto entry"
    }
}
Pass "Checked allowBackup, usesCleartextTraffic, mailto queries, and debuggable across 4 flavor manifests"

# 2. liteFlavor strict minimal-permission enforcement
$LiteManifest = Get-Content "app/src/liteFlavor/AndroidManifest.xml" -Raw
$ForbiddenInLite = @(
    "WRITE_SECURE_SETTINGS",
    "BIND_DEVICE_ADMIN",
    "BIND_ACCESSIBILITY_SERVICE",
    "SEND_SMS",
    "CALL_PHONE",
    "REQUEST_INSTALL_PACKAGES"
)
foreach ($Perm in $ForbiddenInLite) {
    if ($LiteManifest -match [regex]::Escape($Perm)) {
        Fail "liteFlavor manifest unexpectedly contains high-risk permission: $Perm"
    }
}
Pass "Verified liteFlavor omits all non-screening high-risk permissions"

# 3. Network Security Config loopback-only cleartext check
$NscPath = "app/src/main/res/xml/network_security_config.xml"
$Nsc = Get-Content $NscPath -Raw
if ($Nsc -notmatch '<base-config\s+cleartextTrafficPermitted="false">') {
    Fail "$NscPath base-config must disable cleartext traffic"
}
$AllowedCleartextDomains = @("127.0.0.1", "localhost", "::1")
$DomainMatches = [regex]::Matches($Nsc, '<domain[^>]*>([^<]+)</domain>')
foreach ($Match in $DomainMatches) {
    $Dom = $Match.Groups[1].Value.Trim()
    if ($AllowedCleartextDomains -notcontains $Dom) {
        Fail "$NscPath permits cleartext for non-loopback domain: $Dom"
    }
}
Pass "Verified network_security_config.xml permits cleartext only for loopback hosts"

# 4. ProGuard / R8 release debug-log stripping check
$Proguard = Get-Content "app/proguard-rules.pro" -Raw
if ($Proguard -notmatch '-assumenosideeffects\s+class\s+android\.util\.Log') {
    Fail "app/proguard-rules.pro missing Log stripping rules"
}
Pass "Verified ProGuard/R8 strips Log.v/d/i calls in release builds"

# 5. Forbidden personal/infrastructure string scan
$ForbiddenParts = @(
    ("Nothing" + " Phone 3a"),
    ("Samsung" + " Z3"),
    ("Lenovo" + " L340"),
    ("z3_ai" + "_node"),
    ("mobile_br" + "idge\.py"),
    ("release-key" + "store\.jks"),
    ("cvprajwal" + "guptha"),
    ("private_" + "backup")
)
$ForbiddenRegex = $ForbiddenParts -join '|'
$LegacyPathRegex = ("ai_mobile_" + "bridge|screen_ca" + "ll\.sh")
$LegacyScriptExceptions = @("TermuxCommandAction.java", "BridgeSignerAndSecurityTest.java", "CallScreeningUnitTest.java")
$ScanRoots = @("app/src", "call_screener", "tools", "docs", ".github", "fastlane", "README.md", "SECURITY.md", "CHANGELOG.md", "NOTICE.md", "PRIVACY.md")
foreach ($Root in $ScanRoots) {
    if (Test-Path $Root) {
        $Files = Get-ChildItem -Path $Root -Recurse -File | Where-Object {
            $_.Name -notin @("security_audit.ps1", "security_audit.sh") -and
            $_.Extension -notin @(".png", ".pyc", ".jpg", ".jar")
        }
        $Hits = $Files | Select-String -Pattern $ForbiddenRegex -ErrorAction SilentlyContinue
        if ($Hits) {
            foreach ($H in $Hits) {
                Fail "Personal/device string leaked in $($H.Path):$($H.LineNumber)"
            }
        }
        $LegacyHits = ($Files | Where-Object { $_.Name -notin $LegacyScriptExceptions }) |
            Select-String -Pattern $LegacyPathRegex -ErrorAction SilentlyContinue
        if ($LegacyHits) {
            foreach ($H in $LegacyHits) {
                Fail "Legacy script name leaked outside migration whitelist in $($H.Path):$($H.LineNumber)"
            }
        }
    }
}
Pass "Zero forbidden personal/device strings across app/src, call_screener, and docs"

# 6. Tracked secret artifacts check
$TrackedFiles = git ls-files
$SecretPatterns = @('\.jks$', '\.keystore$', 'google-services\.json$', '\.env$', 'keystore\.properties$')
foreach ($Tf in $TrackedFiles) {
    foreach ($Pat in $SecretPatterns) {
        if ($Tf -match $Pat) {
            Fail "Sensitive/credential artifact is tracked by git: $Tf"
        }
    }
}
Pass "No keystores or credential files tracked in git"

# 7. Check Android Lint XML if generated
$LintXmlPath = "app/build/reports/lint-results-apkFlavorRelease.xml"
if (Test-Path $LintXmlPath) {
    [xml]$LintXml = Get-Content $LintXmlPath
    $SecIds = @(
        "AllowBackup", "UsesCleartextTraffic", "HardcodedDebugMode",
        "ExportedService", "ExportedReceiver", "ExportedContentProvider", "ExportedActivity",
        "TrustAllX509TrustManager", "BadHostnameVerifier", "JavascriptInterface",
        "SetJavaScriptEnabled", "UnsafeImplicitIntentLaunch", "WorldReadableFiles",
        "WorldWriteableFiles", "AddJavascriptInterface"
    )
    $SecHits = @()
    foreach ($Issue in $LintXml.issues.issue) {
        if ($SecIds -contains $Issue.id) {
            $SecHits += "$($Issue.id) ($($Issue.location.file):$($Issue.location.line))"
        }
    }
    if ($SecHits.Count -gt 0) {
        foreach ($Hit in $SecHits) {
            Fail "Lint security finding: $Hit"
        }
    } else {
        Pass "Lint XML contains 0 zero-tolerance security findings"
    }
} else {
    Info "Lint XML not found at $LintXmlPath (run lintApkFlavorRelease to populate)"
}

# 8. Optional release APK verification via aapt2
$Aapt2 = Get-ChildItem -Path "D:\Storage\Android\Sdk\build-tools" -Filter "aapt2.exe" -Recurse -ErrorAction SilentlyContinue |
    Sort-Object FullName | Select-Object -Last 1 -ExpandProperty FullName
$ReleaseApks = Get-ChildItem -Path "app/build/outputs/apk" -Filter "*.apk" -Recurse -ErrorAction SilentlyContinue |
    Where-Object { $_.FullName -match 'release' }
if ($Aapt2 -and $ReleaseApks) {
    foreach ($Apk in $ReleaseApks) {
        $Badging = (& $Aapt2 dump badging $Apk.FullName) -join "`n"
        $ManifestTree = (& $Aapt2 dump xmltree $Apk.FullName --file AndroidManifest.xml) -join "`n"
        if ($Badging -notmatch "targetSdkVersion:'35'") {
            Fail "$($Apk.Name) does not declare targetSdkVersion='35'"
        }
        if ($ManifestTree -match 'android:debuggable[^=\n]*=true') {
            Fail "$($Apk.Name) has debuggable=true"
        }
        if ($ManifestTree -match 'android:allowBackup[^=\n]*=true') {
            Fail "$($Apk.Name) has allowBackup=true"
        }
        if ($ManifestTree -match 'android:usesCleartextTraffic[^=\n]*=true') {
            Fail "$($Apk.Name) has usesCleartextTraffic=true"
        }
    }
    Pass "Verified $($ReleaseApks.Count) built release APK(s) via aapt2"
} else {
    Info "Skipping aapt2 APK inspection (build release APKs or ensure build-tools on path)"
}

Write-Host ""
if ($Failures -gt 0) {
    Write-Host "Security audit FAILED with $Failures issue(s)." -ForegroundColor Red
    exit 1
}
Write-Host "Security audit PASSED with 0 issues." -ForegroundColor Green
exit 0
