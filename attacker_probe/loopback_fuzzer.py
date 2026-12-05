#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-or-later
"""
Adversarial loopback fuzzer & protocol security harness for call_screener/bridge_server.py.
Runs standalone without an Android device to verify v3 mutual auth, anti-replay,
DoS body limits, strict schema validation, and path traversal resistance.
"""

from http.server import ThreadingHTTPServer
from pathlib import Path
import json
import os
import secrets
import sys
import threading
import time
import urllib.error
import urllib.request

ROOT = Path(__file__).resolve().parents[1]
BRIDGE_DIR = ROOT / "call_screener"
if str(BRIDGE_DIR) not in sys.path:
    sys.path.insert(0, str(BRIDGE_DIR))

import bridge_server as bs  # noqa: E402


def request(port: int, method: str, path: str, headers: dict, body: bytes = b""):
    req = urllib.request.Request(
        f"http://127.0.0.1:{port}{path}",
        data=(body if method == "POST" else None),
        method=method,
        headers=headers,
    )
    opener = urllib.request.build_opener(urllib.request.ProxyHandler({}))
    try:
        with opener.open(req, timeout=3) as resp:
            return resp.status, {k.lower(): v for k, v in resp.headers.items()}, resp.read()
    except urllib.error.HTTPError as e:
        return e.code, {k.lower(): v for k, v in e.headers.items()} if e.headers else {}, e.read() or b"{}"


def run_probe() -> int:
    token = secrets.token_hex(32)
    state = bs.BridgeState(token=token, rate_limit_per_min=100, max_body_bytes=65536)
    httpd = ThreadingHTTPServer(("127.0.0.1", 0), bs.make_handler_class(state))
    port = httpd.server_address[1]
    thread = threading.Thread(target=httpd.serve_forever, daemon=True)
    thread.start()

    try:
        # 1. Unauthenticated request blocked
        code, _, _ = request(port, "GET", "/v3/status", {})
        assert code == 401, f"Expected 401 for unauthenticated GET, got {code}"

        # 2. Forged signature blocked
        ts = str(int(time.time()))
        nonce = secrets.token_hex(16)
        code, _, _ = request(port, "GET", "/v3/status", {
            "X-Bridge-Timestamp": ts,
            "X-Bridge-Nonce": nonce,
            "X-Bridge-Signature": "f" * 64,
        })
        assert code == 401, f"Expected 401 for forged signature, got {code}"

        # 3. Authentic v3 handshake + mutual response signature check
        challenge = secrets.token_hex(16)
        body = json.dumps({"challenge": challenge}).encode("utf-8")
        nonce_ok = secrets.token_hex(16)
        sig_ok = bs.compute_v3_request_hex(token, "POST", "/v3/handshake", ts, nonce_ok, body)
        code, resp_hdrs, resp_body = request(port, "POST", "/v3/handshake", {
            "Content-Type": "application/json",
            "X-Bridge-Timestamp": ts,
            "X-Bridge-Nonce": nonce_ok,
            "X-Bridge-Signature": sig_ok,
        }, body)
        assert code == 200, f"Expected 200 for valid handshake, got {code}"
        resp_ts = resp_hdrs.get("x-bridge-timestamp", "")
        assert resp_ts, "Missing X-Bridge-Timestamp response header!"
        expected_resp_sig = bs.compute_v3_response_hex(token, nonce_ok, 200, resp_ts, resp_body)
        assert resp_hdrs.get("x-bridge-signature") == expected_resp_sig, "Response HMAC mismatch!"

        # 4. Replay attack reusing nonce rejected
        code, _, _ = request(port, "POST", "/v3/handshake", {
            "Content-Type": "application/json",
            "X-Bridge-Timestamp": ts,
            "X-Bridge-Nonce": nonce_ok,
            "X-Bridge-Signature": sig_ok,
        }, body)
        assert code == 401, f"Expected 401 for replay nonce reuse, got {code}"

        # 5. Stale timestamp (> 60s skew) rejected
        stale_ts = str(int(time.time()) - 300)
        stale_nonce = secrets.token_hex(16)
        stale_sig = bs.compute_v3_request_hex(token, "GET", "/v3/status", stale_ts, stale_nonce, b"")
        code, _, _ = request(port, "GET", "/v3/status", {
            "X-Bridge-Timestamp": stale_ts,
            "X-Bridge-Nonce": stale_nonce,
            "X-Bridge-Signature": stale_sig,
        })
        assert code == 401, f"Expected 401 for stale timestamp, got {code}"

        # 6. Oversized DoS body (> 64KB) rejected
        oversized = b'{"challenge":"' + (b"a" * 70000) + b'"}'
        big_nonce = secrets.token_hex(16)
        big_sig = bs.compute_v3_request_hex(token, "POST", "/v3/handshake", ts, big_nonce, oversized)
        code, _, _ = request(port, "POST", "/v3/handshake", {
            "Content-Type": "application/json",
            "X-Bridge-Timestamp": ts,
            "X-Bridge-Nonce": big_nonce,
            "X-Bridge-Signature": big_sig,
        }, oversized)
        assert code == 413, f"Expected 413 for >64KB DoS body, got {code}"

        # 7. Strict JSON schema rejects extra injected keys
        bad_schema = json.dumps({"challenge": challenge, "__proto__": {"admin": True}}).encode("utf-8")
        sc_nonce = secrets.token_hex(16)
        sc_sig = bs.compute_v3_request_hex(token, "POST", "/v3/handshake", ts, sc_nonce, bad_schema)
        code, _, _ = request(port, "POST", "/v3/handshake", {
            "Content-Type": "application/json",
            "X-Bridge-Timestamp": ts,
            "X-Bridge-Nonce": sc_nonce,
            "X-Bridge-Signature": sc_sig,
        }, bad_schema)
        assert code == 400, f"Expected 400 for extra JSON key injection, got {code}"

        # 8. Session ID path traversal rejected
        trav_path = "/v3/sessions/..%2F..%2Fetc%2Fpasswd"
        tr_nonce = secrets.token_hex(16)
        tr_sig = bs.compute_v3_request_hex(token, "GET", trav_path, ts, tr_nonce, b"")
        code, _, _ = request(port, "GET", trav_path, {
            "X-Bridge-Timestamp": ts,
            "X-Bridge-Nonce": tr_nonce,
            "X-Bridge-Signature": tr_sig,
        })
        assert code == 400, f"Expected 400 for session traversal, got {code}"

        print("[PASS] All 8 adversarial loopback bridge probes behaved securely.")
        return 0
    finally:
        httpd.shutdown()
        httpd.server_close()


if __name__ == "__main__":
    sys.exit(run_probe())
