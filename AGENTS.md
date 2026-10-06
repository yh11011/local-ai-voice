# AGENTS.md — Local AI Voice

This file is the primary handoff contract for coding agents working in this repository.

## Mission

Build a privacy-first Android voice input experience similar in intent to Typeless/Wispr Flow while preserving Gboard as the user's normal keyboard.

The product is not intended to become a full QWERTY/Chinese keyboard. It should act as a focused voice input method:

```
Gboard
→ user invokes/switches to Local AI Voice
→ record speech
→ on-device transcription + cleanup
→ commit final text into the focused app
→ return to the previous keyboard
```

The desired output is not merely literal ASR. The system should preserve meaning while removing filler words, adding punctuation, correcting obvious recognition mistakes, and producing natural Traditional Chinese.

## Product constraints

1. On-device processing is the default architecture. Do not introduce a cloud dependency without explicit approval.
2. Do not replace Gboard with a full custom keyboard.
3. Keep the IME shell independent from model/runtime implementation.
4. Do not couple `InputMethodService` directly to LiteRT-LM APIs. Depend on an internal inference abstraction.
5. Traditional Chinese (`zh-TW`) is the primary language for the MVP.
6. Never silently summarize or answer the user's dictated content. Transform speech into intended written text.
7. Preserve a path to a raw/literal transcription mode.
8. Treat low latency as a product requirement, not a later optimization.
9. AccessibilityService/overlay text injection is not the default implementation. Prefer Android IME APIs.
10. Do not assume Gboard can invoke third-party voice IMEs or RecognitionService providers from its microphone button. Such behavior must be proven on-device.

## Current state

Milestone 1 skeleton exists:
- Android `InputMethodService`
- voice subtype
- `zh_TW` subtype
- test `InputConnection.commitText()`
- return-to-previous-IME attempt with system picker fallback
- `VoiceInferenceEngine` boundary

This repository has NOT yet proven the flow on the target physical device. Do not mark Milestone 1 complete until the manual device acceptance test in `docs/TASKS.md` passes.

## Required development order

Follow `docs/TASKS.md` in order.

The key dependency chain is:

```
IME shell validated on device
→ microphone recording
→ deterministic WAV/PCM pipeline
→ local inference spike
→ latency/quality measurement
→ choose one-pass vs hybrid pipeline
→ integrate final pipeline into IME
→ UX refinement
```

Do not skip directly to a polished UI or large model integration.

## Architecture boundaries

Keep these responsibilities separate:

- `ime/`: Android input-method lifecycle, focused editor interaction, commit/cancel, switching.
- `audio/`: microphone capture and audio conversion only.
- `inference/`: model/runtime abstraction and implementations.
- `transcription/`: speech-to-text orchestration when a dedicated ASR path is used.
- `rewrite/`: semantic cleanup/rewrite policy when a second-stage model is used.
- `metrics/`: latency and performance measurements.
- app/settings UI: permissions, model/settings diagnostics; never own IME logic.

Prefer small interfaces and testable classes over a large `InputMethodService`.

## Inference strategy

Google AI Edge Gallery is the main technical reference for the initial spike. Its LiteRT-LM path demonstrates multimodal audio input and Gemma-family local inference.

Two candidate pipelines must be evaluated empirically:

### A — one-pass audio model

```
audio → Gemma 3n/LiteRT-LM → cleaned final text
```

### B — hybrid

```
audio → streaming/local ASR → raw transcript → local LLM cleanup → final text
```

Do not decide between A and B from preference. Measure latency, Traditional Chinese quality, memory use, and UX on a physical Android device.

A critical open question is whether the selected LiteRT-LM audio API supports useful incremental/live audio ingestion. Passing a completed audio byte array is not equivalent to streaming ASR.

## Rewrite contract

For smart/clean mode, behavior should be equivalent to:

- output Traditional Chinese by default;
- preserve speaker meaning;
- remove filler words such as 呃、嗯、那個 when they do not carry meaning;
- add natural punctuation;
- fix obvious transcription mistakes when context makes the correction clear;
- do not summarize;
- do not answer the speaker;
- output only the dictated text.

Keep literal/raw transcription available for debugging and later user choice.

## Engineering rules

- Kotlin first.
- JDK 17.
- Keep Android API compatibility consistent with Gradle configuration unless there is a documented reason to change it.
- Prefer Android platform APIs and small dependencies.
- Never commit model binaries, APKs, secrets, signing keys, local SDK paths, or generated build directories.
- Document any new model download/storage mechanism.
- Handle microphone permission denial and interrupted recordings explicitly.
- Never block the IME main thread with recording, preprocessing, or inference.
- Cancel inference when the IME/session is destroyed or the user cancels.
- Do not commit text after focus has moved to a different editor/session.
- Password/sensitive input fields require special care; do not automatically capture speech in them.
- Add logs useful for development without logging dictated content by default.

## AI-assisted physical-device testing

Before guiding model download, loading, recording, or recognition on the user's computer/phone, read `docs/AI_DEVICE_TEST_RUNBOOK.md`. It identifies the exact Gemma model, browser download versus Local AI Voice import/load, actual button labels, failure handling and evidence template. Gallery is not required and is not this app's model downloader. Have the user complete Hugging Face login/license consent; never claim device acceptance from build success or an imported file.

## Validation

For every meaningful change:
1. run the available Gradle build/tests;
2. state what was actually tested;
3. do not claim physical-device behavior from emulator/build success;
4. update `docs/TASKS.md` only when its acceptance criteria are actually met.

Performance work must record at minimum:
- audio duration;
- preprocessing time;
- model initialization/warmup time;
- time to first output when applicable;
- inference/generation time;
- total post-stop latency;
- peak or approximate memory use when measurable.

## Agent workflow

At the beginning of a task:
1. read this file;
2. read `docs/PROJECT_PLAN.md`;
3. read `docs/ARCHITECTURE.md`;
4. read `docs/AI_EDGE_INTEGRATION.md` before any model/runtime work;
5. read `docs/TASKS.md`;
6. inspect current code and git status;
7. choose the first incomplete task whose prerequisites are satisfied.

At the end:
- keep commits scoped;
- update docs when architecture or verified status changes;
- report blockers explicitly;
- leave unchecked tasks unchecked when they require physical-device verification.

If a task requires a product decision not covered here, stop and document the decision instead of silently changing product direction.
