# Pluggable Bridge Providers (`call_screener/providers/`)

`call_screener/bridge_server.py` separates HTTP transport & HMAC authentication from speech/LLM inference via [`BaseAiProvider`](../call_screener/providers/base.py).

---

## 1. Built-In Provider: `mock`

The default `--provider mock` (`call_screener/providers/mock.py`) runs **100% offline** with zero external network calls or API keys. It returns a simulated delivery transcript (`intent="delivery"`, `urgency=1`) so you can verify permissions, end-to-end HMAC signing, live transcript polling, and encrypted log storage before connecting any model.

---

## 2. Implementing a Custom Provider

1. Subclass `BaseAiProvider` in `call_screener/providers/my_provider.py`:
   - `start_session(caller, language, greeting, disclosure, persona, voice_speed, max_seconds) -> str`
   - `get_session(session_id) -> Optional[Dict[str, Any]]`
   - `handoff_session(session_id) -> bool`
   - `end_session(session_id) -> bool`
2. Return snapshots in the expected schema:
   ```python
   {
       "state": "active",  # or "done" / "failed"
       "intent": "delivery",  # delivery|otp|sales|spam|urgent|personal|unknown
       "urgency": 1,  # 0 (low) .. 3 (urgent)
       "summary": "Courier at gate asking for gate code.",
       "transcript": [
           {"t": 1.2, "who": "ai", "text": "Hello, this call is being answered by an automated assistant..."},
           {"t": 3.8, "who": "caller", "text": "Package delivery at the front door."}
       ],
   }
   ```
3. **Never hardcode API keys.** Read model credentials via `os.environ.get("...")`.
4. Register your provider inside `build_provider()` in `call_screener/bridge_server.py` and start with `--provider my_provider`.
