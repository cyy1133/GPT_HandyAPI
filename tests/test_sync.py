import io
import wave

import pytest

from handy_api.strokes import StrokePoint, generate_random_strokes
from handy_api.sync import StrokeSynchronizer


def make_wav(duration_seconds: float) -> bytes:
    buffer = io.BytesIO()
    framerate = 44100
    total_frames = int(duration_seconds * framerate)
    with wave.open(buffer, "wb") as wav_file:
        wav_file.setnchannels(1)
        wav_file.setsampwidth(2)
        wav_file.setframerate(framerate)
        wav_file.writeframes(b"\x00\x00" * total_frames)
    return buffer.getvalue()


def test_build_plan_with_wav_audio():
    audio = make_wav(0.3)
    synchronizer = StrokeSynchronizer(max_deviation_ms=40)
    duration_ms = int(round(0.3 * 1000))
    strokes = generate_random_strokes(duration_ms, interval_ms=100)
    plan = synchronizer.build_plan(
        audio_bytes=audio,
        audio_mime="audio/wav",
        stroke_points=strokes.points,
    )
    assert plan.duration_ms == duration_ms
    assert plan.stroke_sequence.points[-1].time_ms == duration_ms
    assert plan.audio_mime == "audio/wav"
    payload = plan.script_metadata(url="https://example/script.csv")
    assert payload["type"] == "csv"
    assert payload["size"] == len(plan.stroke_csv)
    assert payload["sha256"] == plan.stroke_sha256


def test_build_plan_with_mp3_audio(monkeypatch):
    fake_audio = b"ID3"
    synchronizer = StrokeSynchronizer()

    class FakeInfo:
        length = 0.42

    class FakeAudio:
        info = FakeInfo()

    def fake_file_handle(data):
        assert isinstance(data, io.BytesIO)
        return FakeAudio()

    monkeypatch.setattr("handy_api.sync.File", fake_file_handle)

    strokes = generate_random_strokes(420, interval_ms=100)
    plan = synchronizer.build_plan(
        audio_bytes=fake_audio,
        audio_mime="audio/mpeg",
        stroke_points=strokes.points,
    )
    assert plan.duration_ms == 420
    assert plan.audio_mime == "audio/mpeg"


def test_validate_strokes_rejects_bad_length():
    audio = make_wav(0.2)
    synchronizer = StrokeSynchronizer(max_deviation_ms=10)
    bad_strokes = [
        StrokePoint(time_ms=0, position=0.1),
        StrokePoint(time_ms=150, position=0.2),
    ]
    with pytest.raises(ValueError):
        synchronizer.build_plan(
            audio_bytes=audio,
            audio_mime="audio/wav",
            stroke_points=bad_strokes,
        )
