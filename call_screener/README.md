# Termux AI Call Screening Bridge (Protocol v2)

Reference loopback server for **Automation** (`io.github.guptha0.automation`), written in Python 3 stdlib only (`0` external pip packages required).

## 1. Install in Termux

```bash
pkg update && pkg install -y python
mkdir -p ~/call_screener ~/.termux/boot
# Copy call_screener/* into ~/call_screener/
chmod +x ~/call_screener/start_bridge.sh ~/call_screener/handler.sh ~/call_screener/boot_bridge.sh
cp ~/call_screener/boot_bridge.sh ~/.termux/boot/start_call_screener.sh
```

Enable external command execution in Termux:

```bash
mkdir -p ~/.termux
echo "allow-external-apps = true" >> ~/.termux/termux.properties
termux-reload-settings
```

## 2. Configure the Shared Token (HMAC-SHA256 Auth)

1. Open **Automation -> Security Posture -> Bridge Token**.
2. Authenticate via Android BiometricPrompt / device credential and tap **Copy Token**.
3. Save the token securely inside Termux with owner-only permissions:

```bash
printf '%s' '<PASTED_TOKEN>' > ~/.call_screener_token
chmod 600 ~/.call_screener_token
```

## 3. Starting & Keeping Alive (Android 14/15)

Run manually or automatically at boot via Termux:Boot:

```bash
~/call_screener/start_bridge.sh
```

- **Battery Optimization (Android 14/15):** Set **Automation**, **Termux**, and **Termux:Boot** to **Unrestricted** battery usage under Android App Info -> Battery so Doze does not suspend loopback sockets during sleep.
- **Pluggable AI Providers:** Implement `BaseAiProvider` in `providers/` and pass `--provider <name>`. The included `mock` provider allows full end-to-end screening tests offline.
- **Run Automated Tests (Dev Machine):** `python -m unittest discover -s call_screener/tests -v`
