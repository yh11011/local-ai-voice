# Local AI Voice

Android on-device AI voice input designed to work **alongside Gboard**, not replace it.

## Documentation for contributors / coding agents

Start here:

1. [AGENTS.md](AGENTS.md) — engineering contract and mandatory development order.
2. [Project plan](docs/PROJECT_PLAN.md) — product definition, scope, risks and milestones.
3. [Architecture](docs/ARCHITECTURE.md) — module boundaries and inference candidates.
4. [Development tasks](docs/TASKS.md) — executable backlog and acceptance criteria.
5. [AI Model & Optimization Handoff Guide](docs/MODEL_OPTIMIZATION_HANDOFF.md) — verified model URLs/hashes (Gemma 3n E2B & ungated Gemma 4 E2B), one-command model download scripts (scripts/fetch-models.sh / scripts/fetch-models.ps1), Xiaomi 15 benchmarks, and 5 concrete latency/accuracy optimization blueprints for other devices/environments.

A coding agent should read all five before changing architecture or selecting the next milestone.

**For an AI assisting on the user's computer/phone:** read [AI device-test runbook (繁體中文)](docs/AI_DEVICE_TEST_RUNBOOK.md) first. It names the exact model and browser download source, distinguishes Local AI Voice from Gallery, and provides import/load/record/recognize steps and a result template.

## Current status

The repository contains the **Milestone 1 Voice IME shell** and an **isolated recording/LiteRT-LM audio spike (0.2.0)**. Physical-device acceptance, model quality and performance remain pending.

For this version, open **錄音與本機 AI 測試** to import Gemma 3n E2B, initialize the model, choose a WAV fixture or record speech, and display Raw/Smart Traditional Chinese output and timing. Read the [audio spike setup and testing guide](docs/AUDIO_SPIKE_TEST.md) before testing; the multi-gigabyte model is not included in the APK.

Implemented:
- Android `InputMethodService`
- voice-only subtype (`imeSubtypeMode="voice"`)
- Traditional Chinese subtype
- setup status and an in-app test editor
- minimal input panel with commit feedback and password-field guard
- `InputConnection.commitText()` test
- return-to-previous-keyboard flow with picker fallback
- `VoiceInferenceEngine` boundary for LiteRT-LM / Gemma

Audio spike implemented:
- runtime microphone permission, independent 16 kHz mono PCM16 recorder and 30-second limit;
- WAV import/export with deterministic format checks and JVM tests;
- app-private local model import (no download or access to Gallery-private files);
- pinned `com.google.ai.edge.litertlm:litertlm-android:0.11.0` with GPU/CPU selection and CPU audio encoder;
- explicit model initialization, fresh Conversation per clip, cancellable async text output;
- Raw/Smart prompts and initialization/preprocessing/TTFT/inference/request/PSS diagnostics.

Google AI Edge Gallery is a reference implementation only. This does not implement the integrated voice IME: results are displayed on the test page and are not committed into other apps. Actual audio recognition on the target phone is not yet verified.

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

APK: `app/build/outputs/apk/debug/app-debug.apk`. It is automatically debug-signed; no release signing key is required. The audio spike requires a separately downloaded/imported model.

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
