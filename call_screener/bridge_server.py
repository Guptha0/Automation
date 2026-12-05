#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-or-later
"""
Hardened Termux AI Call Screening Local Bridge Server (Protocol v3 + v2 compat).
Python 3 stdlib only. Binds strictly to 127.0.0.1/::1, verifies peer loopback,
enforces HKDF-SHA256 separated request/response keys, signs every v3 response,
validates strict JSON schemas/size caps, and suppresses transcript disk persistence
by default.
"""

from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
import argparse
import collections
import hashlib
import hmac
import json
import logging
import os
import re
import signal
import stat
import sys
import threading
import time
from typing import Any, Deque, Dict, Optional, Set, Tuple

from providers.base import BaseAiProvider
from providers.mock import MockAiProvider

BRIDGE_VERSION = "3.0.0-hardened"
MAX_BODY_BYTES = 65536
MAX_STRING_LEN = 1024
TIMESTAMP_WINDOW_SEC = 60
RATE_LIMIT_PER_MIN = 120
ALLOWED_BIND_HOSTS = {"127.0.0.1", "localhost", "::1"}
LOOPBACK_PEER_IPS = {"127.0.0.1", "::1"}
SESSION_ID_RE = re.compile(r"^[a-zA-Z0-9_-]{1,64}$")
NONCE_RE = re.compile(r"^[0-9a-fA-F]{16,128}$")
V3_REQUEST_INFO = b"automation-bridge-v3-request"
V3_RESPONSE_INFO = b"automation-bridge-v3-response"

logging.basicConfig(
    level=logging.INFO,
    format="%(asctime)s [%(levelname)s] %(message)s",
)
LOGGER = logging.getLogger("call_screener")


def mask_phone(number: str) -> str:
    digits = "".join(ch for ch in (number or "") if ch.isdigit())
    if len(digits) <= 4:
        return "***"
    return "***" + digits[-4:]


def mask_token(token: str) -> str:
    if not token or len(token) < 8:
        return "***"
    return token[:4] + "..." + token[-4:]


def hkdf_sha256(salt: bytes, ikm: bytes, info: bytes, length: int = 32) -> bytes:
    effective_salt = salt if salt else (b"\x00" * 32)
    prk = hmac.new(effective_salt, ikm, hashlib.sha256).digest()
    out = bytearray()
    t_prev = b""
    counter = 1
    while len(out) < length:
        t_prev = hmac.new(prk, t_prev + info + bytes([counter]), hashlib.sha256).digest()
        out.extend(t_prev)
        counter += 1
    return bytes(out[:length])


def derive_request_key(token: str) -> bytes:
    return hkdf_sha256(b"", token.encode("utf-8"), V3_REQUEST_INFO, 32)


def derive_response_key(token: str) -> bytes:
    return hkdf_sha256(b"", token.encode("utf-8"), V3_RESPONSE_INFO, 32)


def compute_hmac_hex(secret: str, method: str, path: str, timestamp: str, nonce: str, body: bytes) -> str:
    body_hash = hashlib.sha256(body or b"").hexdigest()
    canonical = f"{method.upper()}\n{path}\n{timestamp}\n{nonce}\n{body_hash}".encode("utf-8")
    return hmac.new(secret.encode("utf-8"), canonical, hashlib.sha256).hexdigest()


def compute_hmac_bytes_hex(key: bytes, canonical: bytes) -> str:
    return hmac.new(key, canonical, hashlib.sha256).hexdigest()


def compute_v3_request_hex(token: str, method: str, path: str, timestamp: str, nonce: str, body: bytes) -> str:
    body_hash = hashlib.sha256(body or b"").hexdigest()
    canonical = f"{method.upper()}\n{path}\n{timestamp}\n{nonce}\n{body_hash}".encode("utf-8")
    return compute_hmac_bytes_hex(derive_request_key(token), canonical)


def compute_v3_response_hex(token: str, request_nonce: str, status: int, timestamp: str, body: bytes) -> str:
    body_hash = hashlib.sha256(body or b"").hexdigest()
    canonical = f"RESP\n{request_nonce}\n{status}\n{timestamp}\n{body_hash}".encode("utf-8")
    return compute_hmac_bytes_hex(derive_response_key(token), canonical)


def validate_strict_json_keys(data: Dict[str, Any], allowed_keys: Set[str]) -> Optional[str]:
    unknown = set(data.keys()) - allowed_keys
    if unknown:
        return f"Unknown JSON field(s): {', '.join(sorted(unknown))}"
    for k, v in data.items():
        if isinstance(v, str) and len(v) > MAX_STRING_LEN:
            return f"Field '{k}' exceeds max length ({MAX_STRING_LEN})"
    return None


class BridgeState:
    def __init__(
        self,
        token: str,
        previous_token: str = "",
        previous_grace_until: float = 0.0,
        provider: Optional[BaseAiProvider] = None,
        allow_legacy_token: bool = False,
        rate_limit_per_min: int = RATE_LIMIT_PER_MIN,
        max_body_bytes: int = MAX_BODY_BYTES,
        persist_transcripts: bool = False,
    ) -> None:
        self.token = token
        self.previous_token = previous_token
        self.previous_grace_until = previous_grace_until
        self.provider: BaseAiProvider = provider or MockAiProvider()
        self.allow_legacy_token = allow_legacy_token
        self.rate_limit_per_min = rate_limit_per_min
        self.max_body_bytes = max_body_bytes
        self.persist_transcripts = persist_transcripts
        self.call_screening_enabled = True
        self._lock = threading.Lock()
        self._seen_nonces: Dict[str, float] = {}
        self._request_times: Deque[float] = collections.deque()

    def active_tokens(self, now: Optional[float] = None) -> Tuple[str, ...]:
        cur = now if now is not None else time.time()
        if self.previous_token and cur <= self.previous_grace_until:
            return (self.token, self.previous_token)
        return (self.token,)

    def check_rate_limit(self, now: Optional[float] = None) -> bool:
        ts = now if now is not None else time.time()
        with self._lock:
            cutoff = ts - 60.0
            while self._request_times and self._request_times[0] < cutoff:
                self._request_times.popleft()
            if len(self._request_times) >= self.rate_limit_per_min:
                return False
            self._request_times.append(ts)
            return True

    def verify_request(
        self,
        method: str,
        path: str,
        headers: Dict[str, str],
        body: bytes,
        now: Optional[float] = None,
    ) -> Tuple[bool, str, str, str]:
        """Returns (ok, reason, request_nonce, matched_token)."""
        if not self.token:
            return False, "Bridge token not configured", "", ""

        lower = {k.lower(): v for k, v in headers.items()}
        ts_str = (lower.get("x-bridge-timestamp") or "").strip()
        nonce = (lower.get("x-bridge-nonce") or "").strip()
        sig = (lower.get("x-bridge-signature") or "").strip().lower()
        is_v3 = path.startswith("/v3/")

        if ts_str and nonce and sig:
            try:
                ts_val = int(ts_str)
            except ValueError:
                return False, "Invalid timestamp", "", ""

            cur = int(now if now is not None else time.time())
            if abs(cur - ts_val) > TIMESTAMP_WINDOW_SEC:
                return False, "Timestamp outside +/-60s window", "", ""

            if not NONCE_RE.match(nonce):
                return False, "Invalid nonce format", "", ""

            matched_tok = ""
            for tok in self.active_tokens(float(cur)):
                expected = (
                    compute_v3_request_hex(tok, method, path, ts_str, nonce, body)
                    if is_v3
                    else compute_hmac_hex(tok, method, path, ts_str, nonce, body)
                )
                if hmac.compare_digest(expected, sig):
                    matched_tok = tok
                    break

            if not matched_tok:
                return False, "Invalid HMAC signature", nonce, ""

            now_f = float(cur)
            with self._lock:
                expired = [k for k, exp in self._seen_nonces.items() if exp < now_f]
                for k in expired:
                    del self._seen_nonces[k]
                if nonce in self._seen_nonces:
                    return False, "Replayed nonce rejected", nonce, ""
                self._seen_nonces[nonce] = now_f + (TIMESTAMP_WINDOW_SEC * 2)
            return True, "ok", nonce, matched_tok

        if self.allow_legacy_token and not is_v3:
            legacy = (lower.get("x-bridge-token") or "").strip()
            if legacy and hmac.compare_digest(self.token, legacy):
                return True, "legacy_ok", "", self.token

        return False, "Missing or invalid authentication headers", nonce, ""


def make_handler_class(state: BridgeState):
    class BridgeHandler(BaseHTTPRequestHandler):
        protocol_version = "HTTP/1.1"

        def log_message(self, format: str, *args: Any) -> None:
            pass

        def _send_json(self, code: int, payload: Dict[str, Any], req_nonce: str = "", sign_token: str = "", sign_v3: bool = False) -> None:
            raw = json.dumps(payload, separators=(",", ":")).encode("utf-8")
            self.send_response(code)
            self.send_header("Content-Type", "application/json; charset=utf-8")
            self.send_header("Content-Length", str(len(raw)))
            self.send_header("Cache-Control", "no-store")
            if sign_v3 and sign_token:
                resp_ts = str(int(time.time()))
                resp_sig = compute_v3_response_hex(sign_token, req_nonce, code, resp_ts, raw)
                self.send_header("X-Bridge-Timestamp", resp_ts)
                self.send_header("X-Bridge-Signature", resp_sig)
            self.end_headers()
            self.wfile.write(raw)

        def _read_body_checked(self) -> Tuple[Optional[bytes], Optional[int]]:
            cl_header = self.headers.get("Content-Length")
            if cl_header is None:
                return b"", None
            try:
                length = int(cl_header)
            except ValueError:
                return None, 400
            if length < 0:
                return None, 400
            if length > state.max_body_bytes:
                return None, 413
            if length == 0:
                return b"", None
            data = self.rfile.read(length)
            if len(data) > state.max_body_bytes:
                return None, 413
            return data, None

        def _handle(self, method: str) -> None:
            peer_ip = self.client_address[0] if self.client_address else ""
            if peer_ip not in LOOPBACK_PEER_IPS and not peer_ip.startswith("127."):
                LOGGER.warning("rejected_non_loopback_peer ip=%s", peer_ip)
                self._send_json(403, {"error": "Forbidden non-loopback peer"})
                return

            if not state.check_rate_limit():
                self._send_json(429, {"error": "Rate limit exceeded"})
                return

            body, err_code = self._read_body_checked()
            if err_code is not None:
                self._send_json(err_code, {"error": "Payload too large" if err_code == 413 else "Bad Content-Length"})
                return

            path_only = self.path.split("?", 1)[0]
            is_v3 = path_only.startswith("/v3/")

            headers_dict = {k: v for k, v in self.headers.items()}
            ok, reason, req_nonce, matched_tok = state.verify_request(method, self.path, headers_dict, body or b"")
            if not ok:
                LOGGER.warning("auth_rejected method=%s path=%s reason=%s", method, self.path, reason)
                self._send_json(401, {"error": reason})
                return

            if method == "GET" and path_only in ("/v3/status", "/v2/status", "/status"):
                self._send_json(200, {
                    "call_screening": state.call_screening_enabled,
                    "version": BRIDGE_VERSION,
                    "provider": state.provider.name,
                }, req_nonce, matched_tok, is_v3)
                return

            session_prefix = "/v3/sessions/" if path_only.startswith("/v3/sessions/") else "/v2/sessions/"
            if method == "GET" and (path_only.startswith("/v3/sessions/") or path_only.startswith("/v2/sessions/")):
                sid = path_only[len(session_prefix):]
                if not SESSION_ID_RE.match(sid):
                    self._send_json(400, {"error": "Invalid session_id"}, req_nonce, matched_tok, is_v3)
                    return
                sess = state.provider.get_session(sid)
                if sess is None:
                    self._send_json(404, {"error": "Session not found"}, req_nonce, matched_tok, is_v3)
                    return
                self._send_json(200, sess, req_nonce, matched_tok, is_v3)
                return

            if method == "POST":
                try:
                    data = json.loads((body or b"{}").decode("utf-8"))
                    if not isinstance(data, dict):
                        raise ValueError("JSON root must be object")
                except Exception:
                    self._send_json(400, {"error": "Malformed JSON body"}, req_nonce, matched_tok, is_v3)
                    return

                if path_only == "/v3/handshake":
                    err = validate_strict_json_keys(data, {"challenge"})
                    challenge = data.get("challenge", "")
                    if err or not isinstance(challenge, str) or not NONCE_RE.match(challenge):
                        self._send_json(400, {"error": err or "Invalid challenge"}, req_nonce, matched_tok, True)
                        return
                    self._send_json(200, {"status": "trusted", "challenge": challenge, "version": BRIDGE_VERSION}, req_nonce, matched_tok, True)
                    return

                if path_only in ("/v3/call-screening", "/v2/call-screening", "/call-screening"):
                    err = validate_strict_json_keys(data, {"enabled"})
                    if err or "enabled" not in data or not isinstance(data["enabled"], bool):
                        self._send_json(400, {"error": err or "Missing boolean 'enabled'"}, req_nonce, matched_tok, is_v3)
                        return
                    state.call_screening_enabled = data["enabled"]
                    LOGGER.info("screening_toggle enabled=%s", state.call_screening_enabled)
                    self._send_json(200, {"call_screening": state.call_screening_enabled, "version": BRIDGE_VERSION}, req_nonce, matched_tok, is_v3)
                    return

                if path_only in ("/v3/sessions", "/v2/sessions"):
                    err = validate_strict_json_keys(data, {"caller", "language", "greeting", "disclosure", "persona", "voice_speed", "max_seconds"})
                    if err:
                        self._send_json(400, {"error": err}, req_nonce, matched_tok, is_v3)
                        return
                    caller = str(data.get("caller", ""))
                    language = str(data.get("language", "en"))
                    greeting = str(data.get("greeting", ""))
                    disclosure = str(data.get("disclosure", ""))
                    persona = str(data.get("persona", "Assistant"))
                    try:
                        voice_speed = float(data.get("voice_speed", 1.0))
                        max_seconds = int(data.get("max_seconds", 30))
                    except (TypeError, ValueError):
                        self._send_json(400, {"error": "Invalid numeric session parameter"}, req_nonce, matched_tok, is_v3)
                        return

                    sid = state.provider.start_session(caller, language, greeting, disclosure, persona, voice_speed, max_seconds)
                    LOGGER.info("session_started id=%s caller=%s lang=%s persist=%s", sid, mask_phone(caller), language, state.persist_transcripts)
                    self._send_json(200, {"session_id": sid, "state": "active"}, req_nonce, matched_tok, is_v3)
                    return

                if (path_only.startswith("/v3/sessions/") or path_only.startswith("/v2/sessions/")) and path_only.endswith("/handoff"):
                    err = validate_strict_json_keys(data, set())
                    if err:
                        self._send_json(400, {"error": err}, req_nonce, matched_tok, is_v3)
                        return
                    sid = path_only[len(session_prefix):-len("/handoff")]
                    if not SESSION_ID_RE.match(sid):
                        self._send_json(400, {"error": "Invalid session_id"}, req_nonce, matched_tok, is_v3)
                        return
                    if not state.provider.handoff_session(sid):
                        self._send_json(404, {"error": "Session not found"}, req_nonce, matched_tok, is_v3)
                        return
                    LOGGER.info("session_handoff id=%s", sid)
                    self._send_json(200, {"ok": True, "state": "done"}, req_nonce, matched_tok, is_v3)
                    return

                if (path_only.startswith("/v3/sessions/") or path_only.startswith("/v2/sessions/")) and path_only.endswith("/end"):
                    err = validate_strict_json_keys(data, set())
                    if err:
                        self._send_json(400, {"error": err}, req_nonce, matched_tok, is_v3)
                        return
                    sid = path_only[len(session_prefix):-len("/end")]
                    if not SESSION_ID_RE.match(sid):
                        self._send_json(400, {"error": "Invalid session_id"}, req_nonce, matched_tok, is_v3)
                        return
                    if not state.provider.end_session(sid):
                        self._send_json(404, {"error": "Session not found"}, req_nonce, matched_tok, is_v3)
                        return
                    LOGGER.info("session_ended id=%s", sid)
                    self._send_json(200, {"ok": True, "state": "done"}, req_nonce, matched_tok, is_v3)
                    return

            self._send_json(404, {"error": "Not found"}, req_nonce, matched_tok, is_v3)

        def do_GET(self) -> None:
            self._handle("GET")

        def do_POST(self) -> None:
            self._handle("POST")

    return BridgeHandler


def build_provider(name: str) -> BaseAiProvider:
    if (name or "mock").lower() == "mock":
        return MockAiProvider()
    raise ValueError(f"Unsupported provider: {name}. Implement in providers/ and register in build_provider().")


def load_bridge_token() -> str:
    env_tok = os.environ.get("BRIDGE_TOKEN", "").strip()
    if env_tok:
        return env_tok
    token_file = os.path.expanduser("~/.call_screener_token")
    if os.path.isfile(token_file):
        if os.name == "posix":
            mode = stat.S_IMODE(os.stat(token_file).st_mode)
            if mode & 0o077:
                LOGGER.warning("Token file %s has overly permissive mode %o; tightening to 0600.", token_file, mode)
                os.chmod(token_file, 0o600)
        with open(token_file, "r", encoding="utf-8") as fh:
            return fh.read().strip()
    return ""


def main() -> int:
    if os.name == "posix":
        os.umask(0o077)
        cache_dir = os.path.expanduser("~/.cache/call_screener")
        os.makedirs(cache_dir, mode=0o700, exist_ok=True)

    parser = argparse.ArgumentParser(description="Hardened Termux AI Call Screening Bridge v3")
    parser.add_argument("--host", default="127.0.0.1", help="Bind host (loopback only)")
    parser.add_argument("--port", type=int, default=int(os.environ.get("BRIDGE_PORT", "5001")), help="Bind port")
    parser.add_argument("--provider", default=os.environ.get("BRIDGE_PROVIDER", "mock"))
    parser.add_argument("--persist-transcripts", action="store_true", help="Opt-in disk persistence (default OFF)")
    args = parser.parse_args()

    if args.host not in ALLOWED_BIND_HOSTS:
        LOGGER.error("Refusing to bind non-loopback host: %s", args.host)
        return 2

    token = load_bridge_token()
    if not token:
        LOGGER.error("BRIDGE_TOKEN env var or ~/.call_screener_token must be set before starting server.")
        return 3

    prev_tok = os.environ.get("BRIDGE_PREVIOUS_TOKEN", "").strip()
    grace_until = time.time() + 300.0 if prev_tok else 0.0
    allow_legacy = os.environ.get("ALLOW_LEGACY_TOKEN", "0") == "1"
    state = BridgeState(
        token=token,
        previous_token=prev_tok,
        previous_grace_until=grace_until,
        provider=build_provider(args.provider),
        allow_legacy_token=allow_legacy,
        persist_transcripts=args.persist_transcripts,
    )
    server = ThreadingHTTPServer((args.host, args.port), make_handler_class(state))

    def shutdown_handler(signum: int, _frame: Any) -> None:
        LOGGER.info("Shutting down bridge gracefully (signal=%s)...", signum)
        threading.Thread(target=server.shutdown, daemon=True).start()

    signal.signal(signal.SIGINT, shutdown_handler)
    signal.signal(signal.SIGTERM, shutdown_handler)

    LOGGER.info("Bridge v%s listening on %s:%d (provider=%s, token=%s, persist=%s, legacy_hdr=%s)",
                BRIDGE_VERSION, args.host, args.port, state.provider.name, mask_token(token),
                args.persist_transcripts, allow_legacy)
    try:
        server.serve_forever()
    finally:
        server.server_close()
    return 0


if __name__ == "__main__":
    sys.exit(main())
