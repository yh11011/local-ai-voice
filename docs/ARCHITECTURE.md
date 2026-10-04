# Architecture

## 1. System overview

```
┌──────────────────────── target app ────────────────────────┐
│ focused EditText / editor                                 │
└───────────────────────▲────────────────────────────────────┘
                        │ InputConnection.commitText()
┌───────────────────────┴────────────────────────────────────┐
│ ime/ VoiceImeService                                      │
│ session + UI + commit/cancel + IME switching              │
└───────────────┬───────────────────────────────▲─────────────┘
                │                               │
                ▼                               │ final text
┌──────────────────────────┐       ┌────────────┴────────────┐
│ audio/                   │       │ orchestration           │
│ recorder + PCM/WAV       │──────▶│ transcription/rewrite  │
└──────────────────────────┘       └────────────┬────────────┘
                                               │
                                               ▼
                                  ┌──────────────────────────┐
                                  │ inference/               │
                                  │ VoiceInferenceEngine     │
                                  │ LiteRT implementation    │
                                  └──────────────────────────┘
```

Metrics observe each stage without owning product logic.

## 2. Module responsibilities

### ime

Owns:
- `InputMethodService` lifecycle;
- current editor/session identity;
- recording controls presented inside the IME;
- commit/cancel;
- safe switching back to the previous input method.

Must not:
- implement model-specific inference;
- contain WAV conversion logic;
- perform blocking inference on main thread.

### audio

Planned types:
- `AudioRecorder`
- `AudioConfig`
- `RecordedAudio`
- WAV/PCM utilities

Responsibilities:
- microphone lifecycle;
- deterministic sample rate/channel/PCM format;
- max-duration guard;
- cancellation;
- conversion required by inference runtime.

No text/model logic belongs here.

### inference

Current abstraction separates `initialize(model: File, backend)`, `transcribeAndRewrite(RecordedAudio, mode, stoppedAtMs?, onPartial)` and `close()`. Results carry text plus latency/PSS metadata; typed failures distinguish missing model, initialization, unsupported runtime, generation and empty results. Coroutine cancellation propagates rather than being converted into a successful result.

`RecordedAudio` carries mono PCM16 samples at 16 kHz. The adapter builds encoded WAV bytes before creating `Content.AudioBytes`; bare PCM is not passed as an audio attachment.

Possible implementations:
- `LiteRtVoiceInferenceEngine` (implemented with LiteRT-LM 0.11.0 for the isolated spike)
- experimental fake/test engine
- later hybrid composition

Model initialization should be reusable across sessions where safe; do not reload a large model for every utterance if the runtime supports reuse.

### transcription

Only required as a separate layer if a dedicated ASR pipeline is selected.

It should expose raw/provisional transcript semantics independently from cleanup.

### rewrite

Only required as a separate stage for the hybrid architecture.

Input: raw transcript + rewrite mode/context.
Output: cleaned text.

Do not let rewrite code directly commit to Android editors.

### metrics

Use monotonic timing for:
- recording stop;
- preprocessing;
- model readiness/warmup;
- first output;
- inference complete;
- final commit.

Avoid storing actual dictated content in metrics.

## 3. Session safety

IME focus is volatile. The editor active when recording starts may not be the editor active when inference finishes.

Introduce a session token/id when async work begins. Before committing:
- confirm the session has not been cancelled;
- confirm the IME still owns a valid input connection;
- ensure a newer recording/session has not superseded it.

If uncertain, show result for manual recovery rather than committing into the wrong field.

## 4. State model

Recommended high-level states:

```
Idle
→ Recording
→ Processing
→ ReadyToCommit
→ Idle

Recording → Cancelled → Idle
Processing → Error → Idle
Processing → Cancelled → Idle
```

Do not represent this as unrelated booleans such as `isRecording`, `isLoading`, `hasError` if mutually impossible combinations can result. Prefer a sealed state model.

## 5. Audio baseline

Initial experimental baseline:
- mono PCM;
- deterministic sample rate selected to match model/runtime requirements;
- bounded clip duration;
- no network transport.

Do not freeze a sample rate in architecture docs until verified against the chosen model/runtime.

## 6. Inference decision

### One-pass candidate

```
RecordedAudio
→ LiteRT-LM/Gemma audio input
→ prompt instructing transcription + cleanup
→ final text
```

Pros:
- simpler semantic pipeline;
- model can use audio context directly.

Risks:
- post-stop latency;
- no useful provisional text;
- memory/thermal load;
- audio input may require completed clips.

### Hybrid candidate

```
audio frames
→ local ASR
→ provisional/raw transcript
→ local rewrite model
→ final text
```

Pros:
- responsive streaming UX;
- raw transcript available;
- cleanup can be independently tuned.

Risks:
- two runtimes/models;
- extra integration complexity;
- potential cumulative latency.

Selection belongs in an Architecture Decision Record after M3 measurements.

## 7. IME switching

Primary shell is a voice-only Android IME subtype.

Current behavior:
- user explicitly switches to Local AI Voice;
- app commits through `InputConnection`;
- `switchToPreviousInputMethod()` is attempted where available;
- input-method picker is fallback.

Automatic switching behavior must be verified across target Android/OEM versions.

Do not build a full keyboard merely to avoid switching friction without an explicit product decision.

## 8. Model lifecycle

Desired lifecycle:
- model availability check;
- explicit download/setup if required;
- initialization/warmup outside the recording critical path where practical;
- reusable engine instance;
- cancellation;
- cleanup under memory pressure/service destruction.

Model binaries must not be committed to Git.

## 9. Error handling

User-visible categories should distinguish:
- microphone permission denied;
- recording failure;
- no speech/empty result;
- model missing/downloading;
- model initialization failure;
- inference failure;
- focus lost before commit;
- unsupported device/runtime.

Always leave the user with a usable keyboard path after failure.

## 10. Security/privacy

IME services can observe sensitive editor context. Minimize data access.
Do not persist editor contents.
Do not log dictated audio/text by default.
Avoid recording in sensitive/password contexts unless explicitly designed and justified.
Keep processing local for the core MVP.

## 11. Isolated audio spike (0.2.0)

`diagnostics/AudioSpikeActivity` and its ViewModel own the development screen and orchestration. `audio/` owns recording and strict WAV conversion/parsing; `model/LocalModelStore` imports an explicitly selected `.litertlm` into private storage via a temporary file and atomic replacement. No model download/network client is added.

The inference adapter serializes Engine/Conversation lifecycle with a mutex on a background dispatcher. Engine initialization is explicit and reusable, every clip gets a new Conversation, asynchronous text chunks update the development screen, and cancellation calls `cancelProcess()` before closing the Conversation. A cancelled native initialization is released after its blocking call returns. The ViewModel releases the Engine asynchronously when cleared; no runtime API is referenced by the IME.

This is a complete-clip experiment with manual recording-stop and transcription controls, not streaming microphone ingestion. Its metrics distinguish total request processing from stop-to-result time that includes manual waiting. PSS is a snapshot rather than peak memory. See `AUDIO_SPIKE_TEST.md` for model/storage/licensing and the user-side acceptance procedure.
