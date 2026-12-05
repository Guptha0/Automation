#!/data/data/com.termux/files/usr/bin/bash
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
if [[ -f "$HOME/.call_screener_token" && -z "${BRIDGE_TOKEN:-}" ]]; then
  export BRIDGE_TOKEN="$(tr -d '\r\n' < "$HOME/.call_screener_token")"
fi

if [[ -z "${BRIDGE_TOKEN:-}" ]]; then
  echo "Error: set BRIDGE_TOKEN env var or create ~/.call_screener_token (chmod 600)." >&2
  exit 1
fi

termux-wake-lock || true
exec python3 "$SCRIPT_DIR/bridge_server.py" --host 127.0.0.1 --port "${BRIDGE_PORT:-5001}" "$@"
