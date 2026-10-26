# Development Tasks

Agents: read `/AGENTS.md` before working on this file. Check an item only after its acceptance criteria are actually met.

## M0 — Handoff documentation

- [x] Define product goal and non-goals.
- [x] Define agent engineering contract.
- [x] Document architecture boundaries.
- [x] Create milestone backlog.

**Definition of done:** a new coding agent can determine product direction, current state, constraints, and next work without relying on chat history.

---

## M1 — Validate Voice IME shell

Existing code is a skeleton, not yet verified on the target physical device.

### M1.1 Build hygiene
- [x] Add/use Gradle Wrapper so `./gradlew assembleDebug` is reproducible.
- [x] Build debug APK successfully.
- [x] Fix compile/resource/API issues without changing product architecture.

Acceptance:
- clean checkout can build with documented JDK/Android SDK prerequisites;
- exact command is documented.

Verification (2026-10-04): Gradle 8.9 / JDK 17 / Android SDK 35 build succeeded on ARM64 Linux with the local QEMU aapt2 override documented in README. `assembleDebug`, `testDebugUnitTest` (NO-SOURCE; no test cases yet) and `lintDebug` succeeded. Lint: 0 errors, 4 warnings (existing dependency versions, backup rules, missing app icon). Debug APK v2 signature verified. GitHub Actions provides a clean x86_64 checkout build and APK artifact. Physical-device validation remains pending.

### M1.2 Physical-device acceptance
- [x] Install on physical Android device.
- [ ] Enable Local AI Voice in input method settings.
- [ ] From a Gboard text field, switch to Local AI Voice.
- [ ] Press test commit and verify text reaches the original app.
- [ ] Press return and verify Gboard/previous IME is restored, or document exact fallback behavior.
- [ ] Record Android version/device and observed switching steps.

Acceptance:
`Gboard → Local AI Voice → commit → Gboard/previous IME` is demonstrated end-to-end.

**Agent note:** do not mark physical-device items complete based only on emulator/build results.

---

## M2 — Audio capture

2026-10-04 scope: at the user's explicit request, prepare the isolated recording/WAV and direct LiteRT-LM audio spike for user-side device testing while M1.2 remains pending. This does not approve connecting inference to the IME or declare any physical-device acceptance complete. See `AUDIO_SPIKE_TEST.md`.

### M2.1 Permission flow
- [x] Add runtime `RECORD_AUDIO` permission handling.
- [x] Provide clear denied/permanently-denied state.
- [ ] Ensure IME remains usable when permission is unavailable.

### M2.2 Recorder abstraction
- [x] Create `audio/` package.
- [x] Implement recorder independently of `VoiceImeService`.
- [x] Define deterministic audio format.
- [x] Support start, stop, cancel.
- [x] Add maximum duration.
- [ ] Ensure resources are released on cancellation/service teardown.

### M2.3 Audio validation screen/path
- [x] Provide development path to record a short clip outside model inference.
- [x] Verify non-empty PCM/WAV output.
- [x] Record duration and byte size.
- [x] Add unit tests for pure audio conversion/header code where practical.

Acceptance:
a short utterance can be captured repeatedly without crashes/leaked recorder state and produces deterministic model-ready audio.

---

## M3 — Local AI inference spike

Do this as an isolated experiment before deeply wiring it into IME lifecycle.

### M3.1 Research/runtime integration

Implementation handoff: read `docs/AI_EDGE_INTEGRATION.md` first. **AI Edge Gallery is a reference app; integrate the `com.google.ai.edge.litertlm:litertlm-android` runtime, not a Gallery SDK.**
- [x] Verify current Google AI Edge/LiteRT-LM dependency/API versions from primary sources.
- [x] Document model/runtime hardware requirements.
- [x] Determine required audio representation.
- [ ] Determine whether audio input is complete-clip only or supports useful incremental streaming.
- [x] Record model licensing/distribution requirements.

### M3.2 Engine implementation
- [x] Implement a LiteRT-backed `VoiceInferenceEngine` (or revise interface with rationale).
- [x] Keep model initialization separate from per-utterance inference.
- [x] Support cancellation.
- [x] Return structured errors rather than crashing IME.

### M3.3 Prompt/output contract
- [x] Implement Raw mode.
- [x] Implement Smart Traditional Chinese mode.
- [ ] Smart mode removes non-semantic fillers.
- [ ] Smart mode adds punctuation/corrects obvious recognition errors.
- [ ] Verify prompts do not cause the model to answer dictated requests.

### M3.4 Benchmarks
For representative short Traditional Chinese clips record:
- [ ] audio duration;
- [ ] preprocessing time;
- [ ] model initialization/warmup;
- [ ] TTFT if available;
- [ ] generation/inference time;
- [ ] total post-stop latency;
- [ ] approximate memory use;
- [ ] qualitative transcription errors.

Acceptance:
we have real measurements, not architectural guesses.

Partial physical-device verification (2026-10-05): version 0.2.0 installed on Xiaomi 15 / Android 16 / HyperOS OS3.0.303.0.WOCTWXM. WAV import/error handling, microphone recording/export/reimport, cancellation, background interruption and 30-second automatic stop were exercised. The recorded fixture is 10320 ms / 330240 PCM bytes; auto-stop produced 29960 ms / 958720 bytes. Build and 12 JVM tests passed; Lint 0 errors / 9 warnings. No Gemma model is imported yet, so all model quality/runtime/latency acceptance remains pending. IME enable/switch/commit/return remains untested. See `test-results/2026-10-05-audio-spike.md` for evidence and limits.

---

Implementation verification (2026-10-04): direct LiteRT-LM `0.11.0` integration compiles with Kotlin `2.2.21`. The isolated screen imports an app-private model, initializes GPU/CPU with the audio encoder on CPU, sends complete WAV bytes + Raw/Smart prompt via `sendMessageAsync`, and exposes result/timing/PSS. The recorder is limited to 30 s, releases on coroutine cancellation, and is independent of the IME. Pure WAV tests pass. Checked implementation items above do not imply real microphone/native-runtime/quality validation; M1.2, M2 acceptance, M3 benchmarks and model behavior remain pending user-side physical-device tests. No model is available on the VPS. No incremental/live audio claim is made.

## M4 — Pipeline architecture decision

- [ ] Evaluate one-pass audio → Gemma → final text.
- [ ] Evaluate a hybrid/local-ASR option if one-pass latency or streaming UX is insufficient.
- [ ] Compare Traditional Chinese accuracy, post-stop latency, memory, model size, implementation complexity and provisional-text UX.
- [ ] Add `docs/adr/0001-inference-pipeline.md` recording the selected design and evidence.

Decision heuristic:
- Prefer one-pass if quality is good and post-stop latency is close to the product target.
- If roughly 10 s utterances repeatedly require ~4+ s after stop, prioritize investigating hybrid streaming ASR rather than polishing around the delay.

Acceptance:
pipeline choice is documented with measurements and trade-offs.

---

## M5 — Integrated MVP

- [ ] Replace test commit button with record/stop flow.
- [ ] Show explicit Idle/Recording/Processing/Error state.
- [ ] Connect recorder to selected inference pipeline.
- [ ] Display recoverable result before/while committing when appropriate.
- [ ] Commit final text through `InputConnection`.
- [ ] Return to previous IME after successful commit if reliable.
- [ ] Cancel safely.
- [ ] Prevent stale async result from committing into a newer editor/session.
- [ ] Handle empty/no-speech output.

Acceptance:
user can dictate Traditional Chinese into multiple normal Android apps with no cloud dependency in the core path.

---

## M6 — UX and reliability

- [ ] Replace prototype programmatic UI with maintainable UI implementation.
- [ ] Add clear microphone/recording feedback.
- [ ] Add Raw/Smart mode selector.
- [ ] Add model readiness/download diagnostics.
- [ ] Handle rotation/service recreation/lifecycle as applicable.
- [ ] Handle calls/audio focus interruptions.
- [ ] Audit password/sensitive fields.
- [ ] Ensure dictated content is not logged.
- [ ] Test rapid start/stop/cancel.
- [ ] Test focus changes during inference.
- [ ] Test long utterance/max-duration behavior.

---

## M7 — Beta validation

Test at minimum:
- [ ] messaging app text field;
- [ ] browser text field;
- [ ] notes/editor;
- [ ] ChatGPT or equivalent chat input;
- [ ] multiline editor.

Record:
- [ ] Android/OEM/device;
- [ ] switching friction;
- [ ] crashes/errors;
- [ ] latency distribution;
- [ ] common recognition failures;
- [ ] memory/thermal observations.

Then:
- [ ] write privacy documentation;
- [ ] write installation/model setup guide;
- [ ] define release signing/distribution strategy;
- [ ] prepare a small closed beta.

---

## Open research questions

- [ ] Can current LiteRT-LM/Gemma audio inference accept incremental PCM/audio frames in a way useful for live dictation?
- [ ] Can a third-party voice IME be invoked from current Gboard UI on target devices, or is explicit IME switching always required?
- [ ] Does a third-party Android `RecognitionService` materially improve invocation UX, and does Gboard ever respect the selected provider?
- [ ] How reliable is automatic return to previous IME across Android 14–16 and major OEMs?
- [ ] Which local pipeline gives the best Traditional Chinese accuracy/latency/model-size trade-off?
