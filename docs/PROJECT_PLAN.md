# Project Plan — Local AI Voice

## 1. Product definition

Local AI Voice is an Android on-device voice input tool intended to deliver Typeless/Wispr-Flow-like dictation quality while allowing the user to keep Gboard as the normal keyboard.

Core promise:

> Speak naturally and receive clean, ready-to-send Traditional Chinese text without sending the recording to a cloud service by default.

This is a voice-input product, not a general keyboard project.

## 2. Problem

Conventional dictation often returns a literal transcript containing filler words, missing punctuation, recognition mistakes, and spoken phrasing that reads poorly as written text.

Building a complete replacement keyboard would also discard mature Gboard capabilities such as Chinese input, autocorrect, clipboard, emoji, multilingual input, and years of keyboard UX work.

The product therefore focuses only on the differentiated layer: voice → understood, cleaned text.

## 3. Target experience

Normal use:
- user types with Gboard;
- user invokes Local AI Voice when dictation is useful;
- microphone capture starts quickly;
- UI clearly indicates recording;
- user speaks naturally;
- provisional/raw text may appear if the chosen pipeline supports it;
- after stop, local AI produces final cleaned text;
- text is committed to the focused editor;
- the previous keyboard is restored.

Example:

Spoken:
`呃那個幫我跟老師說 就是我今天可能會晚一點到 然後跟他說大概九點`

Desired smart output:
`老師您好，我今天可能會晚一點到，預計約 9 點抵達。`

The model must not answer the request itself.

## 4. MVP scope

MVP includes:
- Android voice IME;
- Traditional Chinese;
- microphone permission and recording;
- local inference;
- raw/literal mode for diagnostics;
- smart cleanup mode;
- text commit into arbitrary editable apps where Android IME input is supported;
- return-to-previous-keyboard flow;
- basic error states;
- latency metrics during development.

MVP excludes:
- full QWERTY keyboard;
- account/login;
- cloud sync;
- cross-device history;
- accessibility-based text injection as the primary path;
- large prompt/template marketplace;
- broad multilingual optimization.

## 5. Technical hypothesis

Primary research path: Google AI Edge LiteRT-LM with an audio-capable Gemma model, informed by Google AI Edge Gallery.

Hypothesis A:
```
audio → multimodal local model → final cleaned text
```

This is attractive because it removes a separate ASR/rewrite boundary.

However, a model accepting `AudioBytes` after recording does not prove true streaming transcription. If post-stop latency or UX is poor, use Hypothesis B:

```
audio → local/streaming ASR → provisional transcript
                         ↓
                 local LLM cleanup
                         ↓
                    final text
```

The choice must be benchmark-driven.

## 6. UX modes

Initial product modes:
- **Raw** — faithful transcription, minimal transformation.
- **Smart** — remove non-semantic fillers, punctuation repair, obvious correction, spoken-to-written phrasing while preserving intent.

Possible later modes:
- concise;
- formal;
- custom vocabulary;
- per-app tone.

Do not build later modes before the core dictation loop is reliable.

## 7. Success criteria

Functional:
- can coexist with Gboard;
- can commit text reliably to common apps;
- does not require network for the core path after required model assets are available;
- output defaults to Traditional Chinese;
- failures do not lose keyboard access.

Quality:
- smart mode preserves intended meaning;
- does not hallucinate responses to dictated commands;
- filler removal and punctuation materially improve readability.

Performance target for experimentation:
- for a roughly 10-second utterance, target final cleaned text within about 1–1.5 seconds after stop on a capable modern Android device.
- If the selected one-pass architecture is consistently around 4+ seconds post-stop, investigate/choose a hybrid streaming-ASR pipeline rather than hiding latency with UI.

These are engineering targets, not verified current performance.

## 8. Privacy

Core voice processing should remain on-device.
Do not upload recordings/transcripts by default.
Do not log dictated text in production.
If optional cloud features are ever introduced, they require an explicit product decision, clear user consent, and a separate privacy design.

## 9. Main risks

### Invocation friction
Android does not provide a public API for injecting a third-party button into Gboard's toolbar. Voice IME switching must therefore be tested for acceptable friction.

### Gboard integration assumptions
Do not assume Gboard's microphone button delegates to arbitrary third-party voice IMEs or `RecognitionService` implementations.

### Model latency
A multimodal LLM may be too slow or memory-heavy for continuous dictation UX.

### Streaming
Audio attachment inference may only process complete clips. True incremental audio support remains an investigation item.

### Device fragmentation
IME switching and subtype behavior can differ across Android/OEM versions. Automatic return to the previous IME needs physical-device verification.

### Model distribution
Large local models create download, storage, update, licensing, and first-run UX issues.

## 10. Milestones

### M0 — repository handoff
Engineering contract, architecture, plan, and task backlog are documented.

### M1 — Voice IME shell
Prove on a physical device:
Gboard → Local AI Voice → commit text → previous keyboard.

### M2 — recording
Capture deterministic audio safely from the IME and expose testable PCM/WAV output.

### M3 — inference spike
Run local audio inference outside the critical IME lifecycle first. Measure quality and latency.

### M4 — architecture decision
Compare one-pass and hybrid approaches and record an ADR/decision with evidence.

### M5 — integrated MVP
Record → transcribe/clean → preview/status → commit → return.

### M6 — reliability and UX
Cancellation, focus/session safety, errors, permissions, model management, lifecycle and performance.

### M7 — beta
Test across representative apps and devices, package diagnostics, document privacy and installation.

## 11. Reference implementations

Research references, not code to blindly copy:
- Google AI Edge Gallery — local LiteRT-LM / multimodal inference and audio handling.
- Sayboard — voice-focused Android IME architecture.
- Other open-source voice IMEs can be used to study lifecycle patterns, subject to their licenses.

Before copying source code, verify its license compatibility and preserve required notices.
