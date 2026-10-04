# Local AI Voice

Android on-device AI voice input designed to work **alongside Gboard**, not replace it.

## Documentation for contributors / coding agents

Start here:

1. [AGENTS.md](AGENTS.md) — engineering contract and mandatory development order.
2. [Project plan](docs/PROJECT_PLAN.md) — product definition, scope, risks and milestones.
3. [Architecture](docs/ARCHITECTURE.md) — module boundaries and inference candidates.
4. [Development tasks](docs/TASKS.md) — executable backlog and acceptance criteria.

A coding agent should read all four before changing architecture or selecting the next milestone.

## Current status

The repository contains the **Milestone 1 Voice IME skeleton**, but physical-device acceptance is still pending.

Implemented:
- Android `InputMethodService`
- voice-only subtype (`imeSubtypeMode="voice"`)
- Traditional Chinese subtype
- setup status and an in-app test editor
- minimal input panel with commit feedback and password-field guard
- `InputConnection.commitText()` test
- return-to-previous-keyboard flow with picker fallback
- `VoiceInferenceEngine` boundary for LiteRT-LM / Gemma

Do not interpret this as a completed voice-AI implementation. Microphone capture and model inference are later milestones.

## Architecture

```
Gboard
  ↓ switch input method
Local AI Voice (Voice IME)
  ↓
Audio recorder
  ↓
VoiceInferenceEngine
  ↓
local inference pipeline
  ↓
InputConnection.commitText()
  ↓
previous keyboard
```

The current research path evaluates Google AI Edge LiteRT-LM / Gemma audio inference against a possible hybrid local-ASR + LLM cleanup pipeline. The choice is intentionally not frozen until measurements exist.

## Build and test on your own computer

Development runs on a VPS; physical-device testing runs on your own computer. No adb connection to the VPS is needed.

Clone the private repository while signed in to an account with access (or pull `main` in your existing checkout):

```bash
git clone https://github.com/yh11011/local-ai-voice.git
cd local-ai-voice
```


Use JDK 17, Android SDK Platform 35 and Build Tools 34.0.0. The project pins Gradle 8.9 through its checksum-verified Wrapper.

Open the repository in Android Studio and let it configure the SDK, or set `ANDROID_HOME` to your installed SDK directory. Local SDK paths must not be committed.

```bash
./gradlew :app:assembleDebug
# Windows: gradlew.bat :app:assembleDebug
./gradlew :app:testDebugUnitTest :app:lintDebug
```

APK: `app/build/outputs/apk/debug/app-debug.apk`. It is automatically debug-signed; no release signing key or model is required for this stage.

GitHub Actions also builds/checks on pushes to `main`, pull requests and manual dispatches. Download `local-ai-voice-debug` from the successful [Actions run](https://github.com/yh11011/local-ai-voice/actions). APKs are build artifacts, not Git files.

For this ARM64 Linux development host, an existing SDK is available at `/tmp/nexalarm-android-sdk`; the SDK 35-compatible x86_64 `aapt2` can be run through the existing QEMU wrapper locally:

```bash
ANDROID_HOME=/tmp/nexalarm-android-sdk ./gradlew :app:assembleDebug :app:testDebugUnitTest :app:lintDebug -Pandroid.aapt2FromMavenOverride=/tmp/nexalarm-aapt2-run/aapt2 --no-daemon
```

The temporary SDK and QEMU wrapper paths are host-specific; Ubuntu’s older ARM64 `aapt2` cannot read the API 35 resource table. Standard x86_64 Linux/macOS/Windows builds and CI do not need this override.

See [Xiaomi 15 installation and acceptance](docs/DEVICE_TEST.md) for adb commands, setup and verification status.

## Current device acceptance test

1. Install and open **Local AI Voice**.
2. Tap **啟用 Local AI Voice** and enable it.
3. Open any text field while using Gboard.
4. Switch input method to **Local AI Voice (繁體中文)**.
5. Tap **輸入測試文字**.
6. Confirm `Local AI Voice 測試成功` appears in the original app.
7. Tap **返回原鍵盤** and record whether Android returns directly to Gboard or requires the picker.

Physical-device steps must not be marked complete from build/emulator evidence.

## Product principle

The project should improve the voice layer rather than rebuild Gboard. The differentiated path is:

```
natural speech
→ local understanding/transcription
→ remove filler + punctuation/correction
→ preserve intent
→ ready-to-send Traditional Chinese
```

Core processing should remain on-device by default.

## Status

Experimental PoC. Not production ready.
