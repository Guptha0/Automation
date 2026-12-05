#!/data/data/com.termux/files/usr/bin/bash
set -euo pipefail

# Termux:Boot autostart script (~/.termux/boot/start_call_screener.sh)
if command -v termux-wake-lock >/dev/null 2>&1; then
  termux-wake-lock || true
fi

BRIDGE_DIR="$HOME/call_screener"
LOG_DIR="$HOME/.cache/call_screener"
mkdir -p "$LOG_DIR"

if [[ -f "$HOME/.call_screener_token" ]]; then
  export BRIDGE_TOKEN="$(tr -d '\r\n' < "$HOME/.call_screener_token")"
fi

nohup python3 "$BRIDGE_DIR/bridge_server.py" --host 127.0.0.1 --port 5001 >> "$LOG_DIR/bridge.log" 2>&1 &
