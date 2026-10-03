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
- minimal input panel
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

## Build

Open in a recent Android Studio with JDK 17 and sync Gradle.

A reproducible Gradle Wrapper/build verification is the first unchecked engineering task in `docs/TASKS.md`.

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
