# Termux Bridge Setup Guide

Follow this guide to run the local loopback bridge server in **Termux** on your Android device.

---

## 1. Install Termux & Python

1. Install **Termux** (and optionally **Termux:Boot**) from F-Droid or official GitHub Releases (avoid outdated Play Store builds).
2. Inside Termux, update packages and install Python 3:

```bash
pkg update && pkg upgrade -y
pkg install -y python
```

---

## 2. Install `call_screener/` Scripts

Create the fixed allowlisted directory `~/call_screener/` and copy the `call_screener/` files from this repository:

```bash
mkdir -p ~/call_screener/providers ~/.termux ~/.termux/boot
# Copy call_screener/* into ~/call_screener/ (via adb push, Termux storage, or git clone)
chmod +x ~/call_screener/handler.sh ~/call_screener/start_bridge.sh ~/call_screener/boot_bridge.sh
```

Enable external `RUN_COMMAND` execution in `~/.termux/termux.properties`:

```bash
echo "allow-external-apps = true" >> ~/.termux/termux.properties
termux-reload-settings
```

> **Note:** On Android 14+, you also need to grant **Automation Call Screener** the `com.termux.permission.RUN_COMMAND` runtime permission inside **App Info -> Permissions -> Additional permissions** (or via **Onboarding / Security Posture**).

---

## 3. Pair the Shared HMAC Token

1. In **Automation Call Screener**, open **Security Posture -> Bridge Token**.
2. Authenticate using biometrics / device PIN and tap **Copy Token** (auto-clears clipboard after 30s).
3. Inside Termux, store the token owner-only:

```bash
printf '%s' '<PASTE_YOUR_TOKEN_HERE>' > ~/.call_screener_token
chmod 600 ~/.call_screener_token
```

---

## 4. Launch & Keep Alive Across Doze

Start manually:
```bash
~/call_screener/start_bridge.sh
```

Optional auto-start on phone reboot (requires **Termux:Boot**):
```bash
cp ~/call_screener/boot_bridge.sh ~/.termux/boot/start_call_screener.sh
chmod +x ~/.termux/boot/start_call_screener.sh
```

**Important Power Settings:** Under Android **Settings -> Apps -> App battery usage**, set **Automation Call Screener**, **Termux**, and **Termux:Boot** to **Unrestricted** so Android Doze does not suspend local loopback sockets.

---

## 5. Verify Connection

1. Open **Automation Call Screener -> Overview** (or **System Doctor** -> **Test Bridge**).
2. Pull down to refresh — Protocol v3 executes a `/v3/handshake` mutual HMAC verification and updates the status indicator to **BRIDGE ONLINE** (`3.0.0-hardened`, `mock` provider).
