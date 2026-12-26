# AXIOM Mobile change log

## 2026-12-26 — Offline AI, voice, screen-aware calls, and update foundation

### Implemented in source

- Changed the on-device chat route so selecting the local assistant wakes the bundled Qwen2.5 0.5B starter model through the local model manager instead of requiring the legacy rooted helper.
- Updated the model gateway unit test to cover automatic activation of the bundled starter model on an unrooted device.
- Added first-run extraction and checksum validation of the bundled Qwen model into app-private model storage using the existing local model installer.
- Bundled the Piper en_US-john-medium-int8 voice pack in the Android build and added an asset-first extraction path in the TTS engine, retaining network fallback for older installs.
- Removed the unnecessary video-call option from the call picker.
- Added current-screen OCR text to voice-call model context as explicitly untrusted, ephemeral context; it is not persisted as a conversation message.
- Injected the screen text reader into call sessions.
- Added a foreground service for active voice calls, declared the microphone foreground-service permission/type, and wired call start/hang-up to start and stop the service.
- Added a workflow step that publishes the generated APK as a GitHub prerelease asset.
- Changed the release workflow to run FOSS unit tests, build a signed FOSS release APK, verify the APK signature, and verify the release package ID.
- The Android package ID for the release variant remains com.danielealbano.androidremotecontrolmcp.
- The Gradle version code is derived from full Git history, so later commits produce a higher version code.

### Build verification recorded

- GitHub Actions build #266 completed successfully for source commit 1f26e0adc515da056dbcc9580ed0c869747eab0e.
- Build #266 confirmed the Qwen GGUF, Piper voice archive, and ARM64 llama.cpp runtime were present in the generated debug APK.
- Build #266 did not prove first-run model activation on a physical phone, microphone/screen permission flow, or a successful real voice conversation. Those remain device-runtime checks.
- The persistent signing/release workflow is being prepared after build #266; a signed release APK has not yet been produced.

### Update behaviour and limits

- Android can update an existing installation in place when package ID and signing certificate match and the new APK has a higher version code. App-private data is retained by the Android package installer.
- A directly downloaded APK is still a complete APK download. Play Store App Bundles can deliver device-specific splits and optimized update patches; this project does not yet implement Play Store-style differential delivery.
- Build #251 and build #266 were FOSS debug variants with the debug application-ID suffix. The new signed release variant uses the production package ID. It is a one-time package/signature transition, not an in-place update of those debug builds. After installing the signed release once, subsequent signed releases can update it in place, provided the signing key is preserved.
- The release signing keystore must remain private and backed up. Never commit it or its passwords to this public repository.

### Not yet verified

- Physical-device first-run Qwen model extraction, model server startup, and an actual offline chat response.
- Actual speech output quality and voice selection on the Redmi A5.
- Android microphone foreground-service permission acceptance and screen OCR behaviour while switching apps.
- In-place update of a previously installed signed release while retaining app data.
- Play Store/App Bundle delivery or delta patching.
