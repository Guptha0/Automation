# Bridge Protocol v3 & v2 Compatibility Specification

The local Termux bridge (`call_screener/bridge_server.py`) communicates over **strict loopback HTTP (`127.0.0.1` / `localhost` / `::1`)** on an unprivileged high pairing port (`49152–65000`, randomized during setup).

---

## 1. Mutual Authentication & Key Separation (Protocol v3)

Protocol v3 derives directionally isolated 256-bit keys from the shared 256-bit master secret using RFC 5869 `HKDF-SHA256` (zero salt):

```text
request_key  = HKDF-SHA256(salt=0x00*32, ikm=UTF8(token), info="automation-bridge-v3-request",  len=32)
response_key = HKDF-SHA256(salt=0x00*32, ikm=UTF8(token), info="automation-bridge-v3-response", len=32)
```

### Request Headers (Android App -> Bridge)

| Header | Description |
| :--- | :--- |
| `X-Bridge-Timestamp` | Unix epoch seconds (must be within `±60` seconds of server clock) |
| `X-Bridge-Nonce` | 32–128 char hex nonce (`16` random bytes), single-use within replay window |
| `X-Bridge-Signature` | Lowercase hex `HMAC-SHA256(request_key, request_canonical_string)` (v3 paths `/v3/*`; legacy `/v2/*` uses master secret) |

**Request Canonical String:**
```text
METHOD + "\n" +
PATH_AND_QUERY + "\n" +
TIMESTAMP + "\n" +
NONCE + "\n" +
SHA256_HEX(RAW_REQUEST_BODY_BYTES)
```

### Mutual Response Headers (Bridge -> Android App on `/v3/*`)

| Header | Description |
| :--- | :--- |
| `X-Bridge-Timestamp` | Server Unix epoch seconds when response was signed |
| `X-Bridge-Signature` | Lowercase hex `HMAC-SHA256(response_key, response_canonical_string)` verified in constant time via `MessageDigest.isEqual()` |

**Response Canonical String:**
```text
"RESP\n" +
REQUEST_NONCE + "\n" +
HTTP_STATUS + "\n" +
RESPONSE_TIMESTAMP + "\n" +
SHA256_HEX(RAW_RESPONSE_BODY_BYTES)
```

If response HMAC verification fails, the Android client marks the bridge **UNTRUSTED**, logs a high-severity `SecurityEventStore` alert, and lets incoming calls fail **open**. Legacy static `X-Bridge-Token` headers remain **disabled by default**.

---

## 2. Verified Test Vector (Protocol v3 `/v3/handshake`)

**Inputs:**
- Master token: `test-shared-secret-32bytes-minimum`
- Method / Path: `POST` `/v3/handshake`
- Request timestamp / nonce: `1700000000` / `aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa`
- Request body: `{"challenge":"0123456789abcdef0123456789abcdef"}`

**Derived Keys & Digests (verified against `BridgeSigner.java` and `call_screener/bridge_server.py`):**
```text
request_key     = 4061f3a7115a1c86b21164e55eb41bf58a0c67b66cf9b73a6f7af9ca5bcd8286
response_key    = ef63846beb1cbbc62f9d1c7d271b725a905653a77a1a899b04c919e779eb49f4
req_body_sha256 = e14396d34cf0d948fd4d814660c536491826eb4ca76231daec39e2c2b7fd2314
X-Bridge-Signature (Request) =
  b45ddc28c72715ea24465e8e181644b0da458eec039c85e0507836dcda49bb1a
```

**Response Signing Vector (`HTTP 200`, `X-Bridge-Timestamp: 1700000001`):**
- Response body: `{"status":"trusted","challenge":"0123456789abcdef0123456789abcdef","version":"3.0.0-hardened"}`
```text
resp_body_sha256 = 188060892e4b8c990431854504412b29ca01e3a532be1106b2ad30f1ad39cbe6
X-Bridge-Signature (Response) =
  eaebc6942ceaf4e31e0e91349fd72ea32570cee64d773d93c7301f78b80ff554
```

---

## 3. Endpoints

- `POST /v3/handshake` — Challenge-response mutual trust check (`{"challenge": "<hex>"}` -> `{"status": "trusted", "challenge": "<hex>", "version": "3.0.0-hardened"}`).
- `GET /v3/status` (v2 compat `/v2/status`) — Health, provider name, and screening toggle state.
- `POST /v3/call-screening` (v2 compat `/v2/call-screening`) — Synchronizes master call screening toggle (`{"enabled": true|false}`).
- `POST /v3/sessions` (v2 compat `/v2/sessions`) — Creates an AI call screening session (`caller`, `language`, `greeting`, `disclosure`, `persona`, `voice_speed`, `max_seconds`).
- `GET /v3/sessions/{id}` — Polled by `BridgeSessionManager` / `ActivityLiveTranscript` (`1.5s` interval) for transcript, intent, urgency, summary.
- `POST /v3/sessions/{id}/handoff` — Stops AI interaction and hands audio/call control to user ("Take Over Call").
- `POST /v3/sessions/{id}/end` — Terminates session cleanly.

---

## 4. Guardrails & Limits

- **Max Request Body Size:** `65,536` bytes (`413 Payload Too Large`)
- **Max Response Body Read:** `65,536` bytes (`NetGuard.MAX_RESPONSE_BYTES`)
- **Rate Limit:** `120` requests / minute (`429 Too Many Requests`)
- **Strict JSON Schema:** Unknown/extra keys rejected (`400 Bad Request`)
- **Session ID Syntax:** `^[a-zA-Z0-9_-]{1,64}$` (traversal rejected `400 Bad Request`)
