"""Stroke sequence helpers."""
from __future__ import annotations

from dataclasses import dataclass
from typing import Iterable, List


@dataclass(frozen=True)
class StrokePoint:
    """Represents a single timestamped stroke position."""

    time_ms: int
    position: float


@dataclass
class StrokeSequence:
    """Container for an ordered collection of stroke points."""

    points: List[StrokePoint]

    def to_csv(self) -> str:
        header = "time,position"
        rows = [f"{point.time_ms},{point.position:.4f}" for point in self.points]
        return "\n".join([header, *rows])

    @classmethod
    def from_iterable(cls, entries: Iterable[StrokePoint]) -> "StrokeSequence":
        return cls(points=list(entries))


def generate_random_strokes(duration_ms: int, interval_ms: int = 50) -> StrokeSequence:
    """Generate pseudo-random stroke data for the given duration.

    The positions are normalized between 0 and 1. The sequence always starts at
    0 ms and includes the last timestamp equal to the provided duration.
    """

    if duration_ms <= 0:
        raise ValueError("duration_ms must be positive")
    if interval_ms <= 0:
        raise ValueError("interval_ms must be positive")

    import random

    rng = random.Random(duration_ms)
    points = []
    time_ms = 0
    while time_ms < duration_ms:
        points.append(StrokePoint(time_ms=time_ms, position=rng.random()))
        time_ms += interval_ms
    points.append(StrokePoint(time_ms=duration_ms, position=rng.random()))
    return StrokeSequence(points=points)
