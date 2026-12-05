# SPDX-License-Identifier: GPL-3.0-or-later
"""Pluggable provider interface for Termux AI Call Screening bridge."""

from abc import ABC, abstractmethod
from typing import Dict, Any, Optional


class BaseAiProvider(ABC):
    """
    Base class for STT / LLM / TTS call screening backends.

    To implement a real provider:
      1. Subclass BaseAiProvider (e.g., providers/custom_llm.py).
      2. Read any third-party credentials exclusively from os.environ.get("..."),
         never hardcoding API keys in source or shell scripts.
      3. Register the provider name in bridge_server.build_provider().
    """

    name: str = "base"

    @abstractmethod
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
        """Initialize an AI screening session and return a session_id."""

    @abstractmethod
    def get_session(self, session_id: str) -> Optional[Dict[str, Any]]:
        """
        Return session snapshot dict or None if unknown:
          {
            "state": "active|done|failed",
            "intent": "delivery|otp|sales|spam|urgent|personal|unknown",
            "urgency": 0..3,
            "summary": str,
            "transcript": [{"t": float, "who": "ai|caller", "text": str}]
          }
        """

    @abstractmethod
    def handoff_session(self, session_id: str) -> bool:
        """Stop AI playback/capture so the human user can take over the call."""

    @abstractmethod
    def end_session(self, session_id: str) -> bool:
        """Terminate an active session and clean up audio/model resources."""
