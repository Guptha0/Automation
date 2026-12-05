#!/usr/bin/env bash
# SPDX-License-Identifier: GPL-3.0-or-later
set -euo pipefail
REPO_ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
cd "$REPO_ROOT"

echo "=== Running Standalone Loopback Bridge Fuzzer ==="
python3 attacker_probe/loopback_fuzzer.py

if command -v adb >/dev/null 2>&1 && adb devices | grep -q $'\tdevice$'; then
    echo "=== Connected Android Device Detected ==="
    echo "To run full APK component instrumentation probe, execute connectedCheck inside attacker_probe/."
else
    echo "[INFO] No attached adb device; skipped live Android instrumentation probe."
fi
