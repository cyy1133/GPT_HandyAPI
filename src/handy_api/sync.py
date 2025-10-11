"""Synchronisation helpers tying together audio and stroke sequences."""
from __future__ import annotations

import hashlib
import io
import wave
from dataclasses import dataclass
from typing import Dict, Iterable

try:  # pragma: no cover - optional dependency import
    from mutagen import File  # type: ignore
except ModuleNotFoundError:  # pragma: no cover
    File = None  # type: ignore

from .strokes import StrokePoint, StrokeSequence


@dataclass
class MediaSyncPlan:
    """Represents the assets needed for a synchronized playback session."""

    audio_bytes: bytes
    audio_mime: str
    stroke_sequence: StrokeSequence
    stroke_csv: bytes
    stroke_sha256: str
    duration_ms: int

    def script_metadata(self, *, url: str) -> Dict[str, object]:
        """Build the payload required by ``syncPrepare`` for this script."""

        return {
            "url": url,
            "size": len(self.stroke_csv),
            "type": "csv",
            "sha256": self.stroke_sha256,
        }


class StrokeSynchronizer:
    """Utility for validating and preparing synchronized stroke playback."""

    def __init__(self, *, max_deviation_ms: int = 30) -> None:
        self._max_deviation_ms = max_deviation_ms

    def _duration_from_wav(self, data: bytes) -> float:
        with wave.open(io.BytesIO(data)) as wav:
            frames = wav.getnframes()
            framerate = wav.getframerate()
            if framerate == 0:
                raise ValueError("Invalid WAV file: zero frame rate")
            return frames / float(framerate)

    def _duration_from_mutagen(self, data: bytes) -> float:
        if File is None:
            raise RuntimeError("The 'mutagen' package is required to read this audio format")
        audio = File(io.BytesIO(data))
        if audio is None or not getattr(audio.info, "length", None):
            raise ValueError("Unsupported audio format for duration extraction")
        return float(audio.info.length)

    def get_duration_seconds(self, data: bytes, mime: str) -> float:
        if mime in {"audio/wav", "audio/x-wav", "audio/wave", "audio/vnd.wave"}:
            return self._duration_from_wav(data)
        return self._duration_from_mutagen(data)

    def validate_strokes(self, stroke_points: Iterable[StrokePoint], duration_ms: int) -> StrokeSequence:
        sequence = StrokeSequence.from_iterable(stroke_points)
        if not sequence.points:
            raise ValueError("Stroke sequence must contain at least one point")
        final_time = sequence.points[-1].time_ms
        if abs(final_time - duration_ms) > self._max_deviation_ms:
            raise ValueError(
                f"Stroke data length {final_time}ms deviates from audio duration {duration_ms}ms by more than {self._max_deviation_ms}ms"
            )
        return sequence

    def build_plan(self, *, audio_bytes: bytes, audio_mime: str, stroke_points: Iterable[StrokePoint]) -> MediaSyncPlan:
        duration_seconds = self.get_duration_seconds(audio_bytes, audio_mime)
        duration_ms = int(round(duration_seconds * 1000))
        sequence = self.validate_strokes(stroke_points, duration_ms)
        stroke_csv = sequence.to_csv().encode("utf-8")
        sha256 = hashlib.sha256(stroke_csv).hexdigest()
        return MediaSyncPlan(
            audio_bytes=audio_bytes,
            audio_mime=audio_mime,
            stroke_sequence=sequence,
            stroke_csv=stroke_csv,
            stroke_sha256=sha256,
            duration_ms=duration_ms,
        )
