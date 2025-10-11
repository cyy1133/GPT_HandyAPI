# Handy NFC Sync Toolkit

This repository contains documentation and Python utilities that demonstrate how
an Android application could integrate The Handy API with NFC-triggered media
playback. The primary goals are:

- Resolve an NFC payload into downloadable audio and stroke data.
- Validate that the stroke CSV matches the audio duration.
- Generate deterministic stroke sequences for testing purposes.
- Provide a thin Handy API client suitable for dependency-injected testing.

See `docs/handy_nfc_sync_plan.md` for a high-level architecture plan.

## Python Toolkit
The Python package under `src/handy_api` offers:

- `HandyAPIClient` – small wrapper around the REST API with helpers for
  `syncPrepare`, `syncPlay`, and `syncOffset` requests.
- `NFCContentResolver` – helper that downloads audio and stroke assets referenced
  by an NFC manifest.
- `StrokeSynchronizer` – validates that audio and stroke sequences are aligned
  and produces a media playback plan including hash metadata for Handy uploads.
- `generate_random_strokes` – deterministic pseudo-random stroke generator useful
  for tests and prototyping.
- `SyncContentMetadata`/`MediaSyncPlan` – convenience structures for building
  Handy `syncPrepare` payloads with validated CSV hashes.

## Running Tests
Install the dependencies and run the unit tests with Pytest:

```bash
pip install -e .[test]
pytest
```

The tests synthesize a WAV file on the fly and monkeypatch Mutagen to emulate an
MP3 asset so no external binaries are required.
