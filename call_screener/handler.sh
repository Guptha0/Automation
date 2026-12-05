#!/data/data/com.termux/files/usr/bin/bash
set -euo pipefail

# Triggered by Automation Call Screener via com.termux.RUN_COMMAND
# Allowed path: /data/data/com.termux/files/home/call_screener/handler.sh
# Usage: handler.sh <caller_number> [language]

CALLER="${1:-unknown}"
LANG_CODE="${2:-en}"
PORT="${BRIDGE_PORT:-5001}"
BRIDGE_URL="http://127.0.0.1:${PORT}/v3/sessions"

if [[ -n "${BRIDGE_TOKEN:-}" ]]; then
  TOKEN="$BRIDGE_TOKEN"
elif [[ -f "$HOME/.call_screener_token" ]]; then
  TOKEN="$(tr -d '\r\n' < "$HOME/.call_screener_token")"
else
  echo "BRIDGE_TOKEN env var or ~/.call_screener_token not found." >&2
  exit 1
fi

export SCREEN_CALLER="$CALLER"
export SCREEN_LANG="$LANG_CODE"
export BRIDGE_TOKEN="$TOKEN"

python3 - "$BRIDGE_URL" <<'PY'
import hashlib, hmac, json, os, sys, time, urllib.request

def hkdf_sha256(ikm: bytes, info: bytes) -> bytes:
    prk = hmac.new(b"\x00" * 32, ikm, hashlib.sha256).digest()
    return hmac.new(prk, info + b"\x01", hashlib.sha256).digest()

url = sys.argv[1]
token = os.environ["BRIDGE_TOKEN"]
caller = os.environ["SCREEN_CALLER"]
lang = os.environ["SCREEN_LANG"]
body = json.dumps({"caller": caller, "language": lang}).encode("utf-8")
ts = str(int(time.time()))
nonce = os.urandom(16).hex()
canonical = f"POST\n/v3/sessions\n{ts}\n{nonce}\n{hashlib.sha256(body).hexdigest()}".encode("utf-8")
sig = hmac.new(hkdf_sha256(token.encode("utf-8"), b"automation-bridge-v3-request"), canonical, hashlib.sha256).hexdigest()

req = urllib.request.Request(
    url,
    data=body,
    method="POST",
    headers={
        "Content-Type": "application/json",
        "X-Bridge-Timestamp": ts,
        "X-Bridge-Nonce": nonce,
        "X-Bridge-Signature": sig,
    },
)
opener = urllib.request.build_opener(urllib.request.ProxyHandler({}))
with opener.open(req, timeout=5) as resp:
    print(resp.read().decode("utf-8"))
PY
