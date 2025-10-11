"""Utilities for resolving NFC payloads into media assets."""
from __future__ import annotations

from dataclasses import dataclass
from typing import Optional, Tuple
from urllib.parse import urlparse

try:  # pragma: no cover - optional dependency import
    import requests  # type: ignore
except ModuleNotFoundError:  # pragma: no cover
    requests = None  # type: ignore


@dataclass
class NFCContent:
    """Represents downloadable assets resolved from an NFC tag."""

    audio_bytes: bytes
    stroke_csv: bytes
    audio_mime: str
    stroke_mime: str


class NFCContentResolver:
    """Resolve NFC payloads into audio and stroke data."""

    def __init__(self, *, session: Optional[object] = None, timeout: float = 10.0) -> None:
        if session is None:
            if requests is None:
                raise RuntimeError("The 'requests' package is required to download NFC content")
            session = requests.Session()
        self._session = session
        self._timeout = timeout

    def _download(self, url: str) -> Tuple[bytes, str]:
        response = self._session.get(url, timeout=self._timeout)
        response.raise_for_status()
        return response.content, response.headers.get("Content-Type", "application/octet-stream")

    def resolve(self, nfc_payload: str) -> NFCContent:
        """Resolve the given NFC payload into audio and stroke files."""

        parsed = urlparse(nfc_payload)
        if parsed.scheme not in {"http", "https"}:
            raise ValueError("NFC payload must be an HTTP(S) URL")

        response = self._session.get(nfc_payload, timeout=self._timeout)
        response.raise_for_status()
        payload = response.json()

        audio_url = payload.get("audio_url")
        stroke_url = payload.get("stroke_url")
        if not audio_url or not stroke_url:
            raise ValueError("NFC payload must provide 'audio_url' and 'stroke_url'")

        audio_bytes, audio_mime = self._download(audio_url)
        stroke_bytes, stroke_mime = self._download(stroke_url)
        return NFCContent(
            audio_bytes=audio_bytes,
            stroke_csv=stroke_bytes,
            audio_mime=audio_mime,
            stroke_mime=stroke_mime,
        )
