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

Existing code is a skeleton, verified on the target physical device (Xiaomi 15) on 2026-10-26.

### M1.1 Build hygiene
- [x] Add/use Gradle Wrapper so `./gradlew assembleDebug` is reproducible.
- [x] Build debug APK successfully.
- [x] Fix compile/resource/API issues without changing product architecture.

Acceptance:
- clean checkout can build with documented JDK/Android SDK prerequisites;
- exact command is documented.

Verification (2026-10-04): Gradle 8.9 / JDK 17 / Android SDK 35 build succeeded on ARM64 Linux with the local QEMU aapt2 override documented in README. `assembleDebug`, `testDebugUnitTest` (NO-SOURCE; no test cases yet) and `lintDebug` succeeded. Lint: 0 errors, 4 warnings (existing dependency versions, backup rules, missing app icon). Debug APK v2 signature verified. GitHub Actions provides a clean x86_64 checkout build and APK artifact.

### M1.2 Physical-device acceptance
- [x] Install on physical Android device.
- [x] Enable Local AI Voice in input method settings.
- [x] From a Gboard text field, switch to Local AI Voice.
- [x] Press test commit and verify text reaches the original app.
- [x] Press return and verify Gboard/previous IME is restored, or document exact fallback behavior.
- [x] Record Android version/device and observed switching steps.

Acceptance:
`Gboard → Local AI Voice → commit → Gboard/previous IME` is demonstrated end-to-end.

Physical-device verification (2026-10-26): Verified on Xiaomi 15 (`24129PN74G`), Android 16 (SDK 36), HyperOS `OS3.0.303.0.WOCTWXM`. Switching from Gboard via the system Input Method Picker (`Local AI Voice` appears below `Google Voice Typing`), committing `Local AI Voice 測試成功` into the focused editor, and pressing `返回原鍵盤` directly restored Gboard (`com.google.android.inputmethod.latin/.LatinIME`) via `switchToPreviousInputMethod()`. See `docs/test-results/2026-10-26-m1-m3-device-acceptance.md`.

---

## M2 — Audio capture

### M2.1 Permission flow
- [x] Add runtime `RECORD_AUDIO` permission handling.
- [x] Provide clear denied/permanently-denied state.
- [x] Ensure IME remains usable when permission is unavailable.

### M2.2 Recorder abstraction
- [x] Create `audio/` package.
- [x] Implement recorder independently of `VoiceImeService`.
- [x] Define deterministic audio format.
- [x] Support start, stop, cancel.
- [x] Add maximum duration.
- [x] Ensure resources are released on cancellation/service teardown.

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
- [x] Smart mode adds punctuation/corrects obvious recognition errors.
- [x] Verify prompts do not cause the model to answer dictated requests.

### M3.4 Benchmarks
For representative short Traditional Chinese clips record:
- [x] audio duration;
- [x] preprocessing time;
- [x] model initialization/warmup;
- [x] TTFT if available;
- [x] generation/inference time;
- [x] total post-stop latency;
- [x] approximate memory use;
- [x] qualitative transcription errors.

Acceptance:
we have real measurements, not architectural guesses.

Physical-device verification (2026-10-05 & 2026-10-26): Tested on Xiaomi 15 / Android 16 / HyperOS `OS3.0.303.0.WOCTWXM` with `gemma-3n-E2B-it-int4.litertlm` (`3,655,827,456` bytes, SHA-256 `2ed7bc3a0026c93d5b8a4544b352d9d00cd66ff0bac3ef6a20ac3d2cba4010d6`). GPU initialization took `12,561 ms`; warm GPU inference on a `10,320 ms` clip took `1,837 ms` (TTFT `1,478 ms`, PSS `1,778 MB`), and `4 s` clips took `2,313–2,503 ms` in Smart mode (PSS `1,656–1,690 MB`). CPU initialization took `5,881 ms` and CPU inference on a `4,017 ms` clip took `5,132 ms` (TTFT `4,227 ms`, PSS `3,579 MB`). See `docs/test-results/2026-10-26-m1-m3-device-acceptance.md`.

---

## M4 — Pipeline architecture decision

- [x] Evaluate one-pass audio → Gemma → final text.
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
- [x] Show explicit Idle/Recording/Processing/Error state.
- [x] Connect recorder to selected inference pipeline.
- [x] Display recoverable result before/while committing when appropriate.
- [x] Commit final text through `InputConnection`.
- [x] Return to previous IME after successful commit if reliable.
- [x] Cancel safely.
- [x] Prevent stale async result from committing into a newer editor/session.
- [x] Handle empty/no-speech output.

Acceptance:
user can dictate Traditional Chinese into multiple normal Android apps with no cloud dependency in the core path.

---

## M6 — UX and reliability

- [ ] Replace prototype programmatic UI with maintainable UI implementation.
- [x] Add clear microphone/recording feedback.
- [x] Add Raw/Smart mode selector.
- [x] Add model readiness/download diagnostics.
- [ ] Handle rotation/service recreation/lifecycle as applicable.
- [ ] Handle calls/audio focus interruptions.
- [x] Audit password/sensitive fields.
- [x] Ensure dictated content is not logged.
- [ ] Test rapid start/stop/cancel.
- [ ] Test focus changes during inference.
- [x] Test long utterance/max-duration behavior.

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
