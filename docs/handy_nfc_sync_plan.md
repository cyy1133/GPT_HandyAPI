# Handy NFC Sync Architecture Plan

## Overview
This document outlines how an Android application can orchestrate The Handy
stroker using NFC tags that point to media bundles. The approach mirrors the
cloud API described in the Handyfeeling developer documentation and adapts it to
an offline-friendly workflow for this repository.

## Handy API Capabilities
The public Handy API exposes REST endpoints under
`https://www.handyfeeling.com/api/handy/v2/{deviceKey}`. The most relevant
endpoints for synchronized playback are:

- `GET /status` – retrieve device state, firmware version, and active mode.
- `POST /position` – move the stroker head to a normalized position.
- `POST /syncPrepare` – provide the URL, size, and hash of a CSV script that the
  Handy should fetch.
- `POST /syncPlay` – start or pause the prepared script, optionally providing an
  absolute media timestamp in milliseconds.
- `POST /syncOffset` – adjust the script playback offset for fine-tuned
  audio/video synchronization.

All requests return JSON with a `success` flag and optional `error` string. The
API requires the device key that the end-user retrieves from the official Handy
mobile app.

## NFC Trigger Flow
1. The Android app listens for NFC intents. Each compatible tag stores a HTTPS
   URL pointing to a small JSON manifest.
2. The manifest contains `audio_url` and `stroke_url` fields. The audio file can
   be WAV or MP3; the stroke file uses the Handy CSV format with `time,position`
   columns.
3. After scanning, the app downloads both files (either fully or via progressive
   streaming for the audio) and validates them with the logic in
   `handy_api.sync.StrokeSynchronizer`.
4. The validated stroke CSV is uploaded to secure storage (e.g., Firebase
   Storage or AWS S3) with a signed URL that the Handy can fetch. Alternatively,
   the URL embedded in the manifest may already be Handy-accessible.
5. The app calls `HandyAPIClient.prepare_sync` with the CSV metadata (URL,
   content length, hash), waits for the `success` response, then starts playback
   using `HandyAPIClient.sync_play`.

## Audio/Stroke Synchronization
- The audio duration is derived from WAV metadata or Mutagen-supported codecs.
- Stroke CSV data must end at the same timestamp (±30ms). The helper class
  raises an exception if the data is too short or too long, preventing out of
  sync playback.
- When streaming, the Android `ExoPlayer` position can be monitored and the
  `syncOffset` endpoint invoked periodically to compensate for drift.

## Verification Strategy
Since the physical Handy hardware is unavailable in automated tests, we provide
an integration seam via dependency injection. The `HandyAPIClient` accepts a
requests-like session, enabling unit tests to supply a fake session that records
payloads or simulates error responses. Manual verification with real hardware
requires configuring the device key and network access.

## Android Implementation Notes
- Use the NFC foreground dispatch system or a work manager to ensure that scans
  trigger even when the app is backgrounded.
- Persist recent manifests locally to provide offline playback and caching.
- Store the user-specified Handy device key securely (EncryptedSharedPreferences
  or Android Keystore).
- Expose a ViewModel that coordinates audio playback (ExoPlayer) and script
  submission (HandyAPIClient). The ViewModel can subscribe to ExoPlayer position
  updates and invoke `set_sync_offset` when necessary.

## Testing
- JVM unit tests can validate manifest parsing, caching, and ViewModel state.
- Instrumented tests should exercise NFC intent handling using `NfcAdapter` test
  utilities.
- Python-based tests in this repository validate the media synchronization
  helpers, ensuring that stroke CSV data matches the audio duration and that the
  Handy API client serializes requests correctly.
