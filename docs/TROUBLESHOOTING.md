# Troubleshooting

## 1. Bridge Shows `OFFLINE` on Overview

- **Verify Termux process is running:** Inside Termux run `pgrep -af bridge_server.py`. Start it with `~/call_screener/start_bridge.sh`.
- **Check token match:** Re-copy the token from **Security Posture -> Bridge Token** and store it in `~/.call_screener_token` (`chmod 600`) with no trailing spaces/newlines (`printf '%s' ...`).
- **Disable Battery Optimization / Doze:** Set **Automation Call Screener**, **Termux**, and **Termux:Boot** to **Unrestricted** battery usage under Android **App Info -> Battery**.
- **Check port conflict:** Default is `127.0.0.1:5001`. If changed, update **Bridge URL** in Settings to `http://127.0.0.1:<port>` (must remain loopback).

---

## 2. `com.termux.permission.RUN_COMMAND` Denied

- On Android 14+, grant **Run commands in Termux environment** under Android **App Info -> Permissions -> Additional permissions**.
- Confirm `~/.termux/termux.properties` contains `allow-external-apps = true` and run `termux-reload-settings`.
- Confirm script path sits strictly inside `/data/data/com.termux/files/home/call_screener/` and ends in `.sh` with executable permissions (`chmod +x ~/call_screener/handler.sh`).

---

## 3. Incoming Calls Ring Normally Instead of Screening

By design, Automation **fails open**. Check:
1. **Panic Kill Switch** is OFF (`Overview` red Panic banner inactive).
2. **Legal Consent & Disclosure** was accepted during onboarding.
3. **Rule Engine** constraints: check if caller is in Contacts while **Unknown Callers Only** is enabled, outside **Schedule** hours, or **Daily Cap** reached. Use **Smart Screening Settings -> Rule Simulator** to dry-run any number!

---

## 4. Builds Fail on Windows With IPv6 Gradle Error or Wrong JDK

Ensure JDK 17 is selected and force IPv4 for Gradle:
```powershell
$env:JAVA_HOME = "C:\Program Files\Microsoft\jdk-17.0.18.8-hotspot"
$env:JAVA_TOOL_OPTIONS = "-Djava.net.preferIPv4Stack=true"
```
