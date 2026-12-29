# HandySync

An offline-first Kotlin library that demonstrates how to control The Handy masturbator via the Handy Feeling API.
It focuses on the NFC workflow described in the Handy developer documentation: scan an NFC tag, download the
referenced audio track and stroke data, and trigger synchronized playback on the device.

## Project structure

- `lib/src/main/kotlin/handy/sync` – Domain implementation: NFC parsing, CSV parsing, audio metadata extraction and
  Handy API client.
- `lib/src/test/kotlin/handy/sync` – End-to-end unit tests built with MockWebServer.

## Running the tests

```bash
./gradlew test
```

The main test (`HandySyncCoordinatorTest`) fabricates a random stroke CSV that matches the duration of a generated
WAV file. The test stands up fake HTTP servers for the Handy API and the asset CDN to prove that the coordinator
sends the correct `syncSet`, `syncPrepare` and `syncPlay` calls with streaming audio.

## Next steps for an Android app

1. Wrap `HandySyncCoordinator` with an Android `ViewModel` and drive it from an NFC foreground service.
2. Replace `AudioStreamManager` with an ExoPlayer-based implementation that streams directly to the device speakers.
3. Store pre-downloaded stroke CSV files in `Room` to support offline playback.
4. Gate the device key with encrypted storage such as `EncryptedSharedPreferences`.

## License

Original work by cyy1133 is available under the [MIT + No Capture License (MITNC-1.1)](LICENSE).
The Gradle Wrapper retains its [Apache-2.0 license](https://www.apache.org/licenses/LICENSE-2.0).
