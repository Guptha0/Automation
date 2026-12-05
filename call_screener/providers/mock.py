# SPDX-License-Identifier: GPL-3.0-or-later
"""Working zero-dependency Mock AI provider for local & CI end-to-end testing."""

import os
import threading
import time
import uuid
from typing import Any, Dict, Optional

from .base import BaseAiProvider


class MockAiProvider(BaseAiProvider):
    """
    Deterministic mock provider requiring zero external API accounts.

    TODO hooks for production backends:
      - Audio capture / playback hook: bridge local telephony/Termux audio stream (read
        optional device env overrides via os.environ.get("BRIDGE_AUDIO_DEVICE")).
      - STT hook: stream PCM chunks to local whisper.cpp or configured STT endpoint
        using os.environ.get("STT_API_KEY") when enabled.
      - LLM intent/reply hook: classify caller intent/urgency and craft response using
        os.environ.get("LLM_API_KEY") or local Ollama (127.0.0.1:11434).
      - TTS hook: synthesize spoken reply using termux-tts-speak or configured TTS key
        from os.environ.get("TTS_API_KEY").
    """

    name = "mock"

    def __init__(self) -> None:
        self._lock = threading.Lock()
        self._sessions: Dict[str, Dict[str, Any]] = {}

    def start_session(
        self,
        caller: str,
        language: str,
        greeting: str,
        disclosure: str,
        persona: str,
        voice_speed: float,
        max_seconds: int,
    ) -> str:
        session_id = "sess-" + uuid.uuid4().hex[:12]
        now = time.time()

        # Heuristic mock scenario based on caller suffix for repeatable testing
        clean_caller = "".join(ch for ch in (caller or "") if ch.isdigit())
        if clean_caller.endswith("911") or clean_caller.endswith("999"):
            intent, urgency = "urgent", 3
            caller_line = "Urgent medical family update, please connect me immediately."
            summary = "Urgent caller requesting immediate connection."
        elif clean_caller.endswith("140"):
            intent, urgency = "spam", 0
            caller_line = "Special promotional loan offer, press 1 now."
            summary = "Automated telemarketing loan pitch detected."
        else:
            intent, urgency = "delivery", 1
            caller_line = "Hi, I am at the main gate with a parcel delivery."
            summary = "Courier at main gate with a parcel delivery."

        intro_text = " ".join(part for part in (disclosure.strip(), greeting.strip()) if part)
        transcript = [
            {"t": 0.5, "who": "ai", "text": intro_text or f"Hello, this is {persona}."},
            {"t": 2.0, "who": "caller", "text": caller_line},
            {"t": 3.5, "who": "ai", "text": f"Got it, I will notify the recipient ({intent})."},
        ]

        # Ensure optional real provider env hook pattern does not leak or crash if unset
        _ = os.environ.get("LLM_API_KEY", "")

        with self._lock:
            self._sessions[session_id] = {
                "created_at": now,
                "state": "done",
                "intent": intent,
                "urgency": urgency,
                "summary": summary,
                "transcript": transcript,
                "language": language or "en",
                "voice_speed": voice_speed,
                "max_seconds": max_seconds,
            }
        return session_id

    def get_session(self, session_id: str) -> Optional[Dict[str, Any]]:
        with self._lock:
            data = self._sessions.get(session_id)
            if not data:
                return None
            return {
                "state": data["state"],
                "intent": data["intent"],
                "urgency": data["urgency"],
                "summary": data["summary"],
                "transcript": list(data["transcript"]),
            }

    def handoff_session(self, session_id: str) -> bool:
        with self._lock:
            data = self._sessions.get(session_id)
            if not data:
                return False
            data["state"] = "done"
            data["summary"] = (data.get("summary") or "") + " [Handed off to user]"
            return True

    def end_session(self, session_id: str) -> bool:
        with self._lock:
            data = self._sessions.get(session_id)
            if not data:
                return False
            data["state"] = "done"
            return True
