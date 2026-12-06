# SPDX-License-Identifier: GPL-3.0-or-later
$ErrorActionPreference = "Stop"
$RepoRoot = Resolve-Path (Join-Path $PSScriptRoot "..")
Set-Location $RepoRoot

Write-Host "=== Running Standalone Loopback Bridge Fuzzer ===" -ForegroundColor Yellow
python attacker_probe/loopback_fuzzer.py
if ($LASTEXITCODE -ne 0) {
    exit $LASTEXITCODE
}

$Adb = Get-Command adb -ErrorAction SilentlyContinue
if ($Adb) {
    $Devices = (& adb devices | Select-String "\tdevice$")
    if ($Devices) {
        Write-Host "=== Connected Android Device Detected: Running Component Probe ===" -ForegroundColor Yellow
        & adb shell am start -n io.github.guptha0.automation/com.jens.automation2.ActivityBridgeToken 2>&1 | Out-String | Write-Host
    } else {
        Write-Host "[INFO] No attached adb device; skipping live Android instrumentation probe." -ForegroundColor Cyan
    }
} else {
    Write-Host "[INFO] adb not found on PATH; skipping live Android instrumentation probe." -ForegroundColor Cyan
}
