# SPDX-License-Identifier: GPL-3.0-or-later
"""Tests for Termux AI Call Screening Bridge v3 & v2 compat (pytest and unittest)."""

import hashlib
import hmac
import json
import secrets
import sys
import threading
import time
import unittest
import urllib.error
import urllib.request
from pathlib import Path

BRIDGE_DIR = Path(__file__).resolve().parents[1]
if str(BRIDGE_DIR) not in sys.path:
    sys.path.insert(0, str(BRIDGE_DIR))

import bridge_server as bs  # noqa: E402
from http.server import ThreadingHTTPServer  # noqa: E402


class BridgeServerTests(unittest.TestCase):
    TOKEN = secrets.token_hex(24)

    def setUp(self) -> None:
        self.state = bs.BridgeState(token=self.TOKEN, rate_limit_per_min=15, max_body_bytes=512)
        self.httpd = ThreadingHTTPServer(("127.0.0.1", 0), bs.make_handler_class(self.state))
        self.port = self.httpd.server_address[1]
        self.thread = threading.Thread(target=self.httpd.serve_forever, daemon=True)
        self.thread.start()

    def tearDown(self) -> None:
        self.httpd.shutdown()
        self.httpd.server_close()

    def _signed_request(self, method: str, path: str, body: bytes = b"", ts_offset: int = 0, nonce: str = None, bad_sig: bool = False, token_override: str = None):
        ts = str(int(time.time()) + ts_offset)
        nonce_val = nonce or ("aa" * 16)
        tok = token_override or self.TOKEN
        sig = (
            bs.compute_v3_request_hex(tok, method, path, ts, nonce_val, body)
            if path.startswith("/v3/")
            else bs.compute_hmac_hex(tok, method, path, ts, nonce_val, body)
        )
        if bad_sig:
            sig = "0" * 64
        req = urllib.request.Request(
            f"http://127.0.0.1:{self.port}{path}",
            data=(body if method == "POST" else None),
            method=method,
            headers={
                "Content-Type": "application/json",
                "X-Bridge-Timestamp": ts,
                "X-Bridge-Nonce": nonce_val,
                "X-Bridge-Signature": sig,
            },
        )
        opener = urllib.request.build_opener(urllib.request.ProxyHandler({}))
        try:
            with opener.open(req, timeout=3) as resp:
                raw_bytes = resp.read()
                resp_headers = {k.lower(): v for k, v in resp.headers.items()}
                return resp.status, json.loads(raw_bytes.decode("utf-8")), raw_bytes, resp_headers, nonce_val
        except urllib.error.HTTPError as e:
            raw_bytes = e.read() or b"{}"
            resp_headers = {k.lower(): v for k, v in e.headers.items()} if e.headers else {}
            return e.code, json.loads(raw_bytes.decode("utf-8")), raw_bytes, resp_headers, nonce_val

    def test_v3_handshake_and_mutual_response_signature(self) -> None:
        challenge = "ab" * 16
        body = json.dumps({"challenge": challenge}).encode("utf-8")
        code, data, raw_bytes, hdrs, req_nonce = self._signed_request("POST", "/v3/handshake", body, nonce="01" * 16)
        self.assertEqual(200, code)
        self.assertEqual("trusted", data["status"])
        self.assertEqual(challenge, data["challenge"])
        resp_ts = hdrs["x-bridge-timestamp"]
        resp_sig = hdrs["x-bridge-signature"]
        expected = bs.compute_v3_response_hex(self.TOKEN, req_nonce, 200, resp_ts, raw_bytes)
        self.assertTrue(hmac.compare_digest(expected, resp_sig))

        # Forged response body fails verification
        tampered = bs.compute_v3_response_hex(self.TOKEN, req_nonce, 200, resp_ts, raw_bytes + b" ")
        self.assertFalse(hmac.compare_digest(tampered, resp_sig))

    def test_v3_status_and_end_to_end_session_flow(self) -> None:
        code, data, raw, hdrs, n = self._signed_request("GET", "/v3/status", nonce="11" * 16)
        self.assertEqual(200, code)
        self.assertTrue(data["call_screening"])
        self.assertEqual(
            bs.compute_v3_response_hex(self.TOKEN, n, 200, hdrs["x-bridge-timestamp"], raw),
            hdrs["x-bridge-signature"],
        )

        create_body = json.dumps({"caller": "+15550101234", "language": "en"}).encode()
        code, sess, _, _, _ = self._signed_request("POST", "/v3/sessions", create_body, nonce="22" * 16)
        self.assertEqual(200, code)
        sid = sess["session_id"]

        code, snap, _, _, _ = self._signed_request("GET", f"/v3/sessions/{sid}", nonce="33" * 16)
        self.assertEqual(200, code)
        self.assertEqual("delivery", snap["intent"])

        code, handoff, _, _, _ = self._signed_request("POST", f"/v3/sessions/{sid}/handoff", b"{}", nonce="44" * 16)
        self.assertEqual(200, code)
        self.assertTrue(handoff["ok"])

        code, end_resp, _, _, _ = self._signed_request("POST", f"/v3/sessions/{sid}/end", b"{}", nonce="55" * 16)
        self.assertEqual(200, code)
        self.assertTrue(end_resp["ok"])

    def test_grace_window_accepts_previous_token(self) -> None:
        old_tok = secrets.token_hex(24)
        self.state.previous_token = old_tok
        self.state.previous_grace_until = time.time() + 60
        code, _, raw, hdrs, n = self._signed_request("GET", "/v3/status", nonce="66" * 16, token_override=old_tok)
        self.assertEqual(200, code)
        self.assertEqual(
            bs.compute_v3_response_hex(old_tok, n, 200, hdrs["x-bridge-timestamp"], raw),
            hdrs["x-bridge-signature"],
        )

    def test_invalid_signature_rejected(self) -> None:
        code, _, _, _, _ = self._signed_request("GET", "/v3/status", nonce="aa" * 16, bad_sig=True)
        self.assertEqual(401, code)

    def test_expired_and_future_timestamps_rejected(self) -> None:
        code_old, _, _, _, _ = self._signed_request("GET", "/v3/status", ts_offset=-120, nonce="ab" * 16)
        self.assertEqual(401, code_old)
        code_future, _, _, _, _ = self._signed_request("GET", "/v3/status", ts_offset=120, nonce="ac" * 16)
        self.assertEqual(401, code_future)

    def test_replayed_nonce_rejected(self) -> None:
        code1, _, _, _, _ = self._signed_request("GET", "/v3/status", nonce="deadbeef" * 4)
        code2, data2, _, _, _ = self._signed_request("GET", "/v3/status", nonce="deadbeef" * 4)
        self.assertEqual(200, code1)
        self.assertEqual(401, code2)
        self.assertIn("nonce", data2["error"].lower())

    def test_unknown_json_fields_rejected(self) -> None:
        bad = json.dumps({"enabled": True, "exec_cmd": "rm -rf /"}).encode("utf-8")
        code, _, _, _, _ = self._signed_request("POST", "/v3/call-screening", bad, nonce="77" * 16)
        self.assertEqual(400, code)

    def test_malformed_json_returns_400(self) -> None:
        code, _, _, _, _ = self._signed_request("POST", "/v3/call-screening", b"{not-json", nonce="ad" * 16)
        self.assertEqual(400, code)

    def test_oversized_body_returns_413(self) -> None:
        huge = b'{"enabled":true,"pad":"' + (b"x" * 1024) + b'"}'
        code, _, _, _, _ = self._signed_request("POST", "/v3/call-screening", huge, nonce="ae" * 16)
        self.assertEqual(413, code)

    def test_rate_limit_returns_429(self) -> None:
        last_code = 200
        for i in range(18):
            last_code, _, _, _, _ = self._signed_request("GET", "/v3/status", nonce=f"{i:032x}")
            if last_code == 429:
                break
        self.assertEqual(429, last_code)


if __name__ == "__main__":
    unittest.main()
