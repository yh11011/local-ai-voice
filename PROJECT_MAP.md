# Project Map — Local AI Voice

## Important entry points

- `AGENTS.md`: development order, privacy and architecture rules.
- `docs/PROJECT_PLAN.md`, `docs/ARCHITECTURE.md`, `docs/AI_EDGE_INTEGRATION.md`, `docs/TASKS.md`: product definition, boundaries and evidence-based acceptance.
- `app/src/main/java/dev/nex11/localaivoice/MainActivity.kt`: setup status, input-method settings/picker, local test editor and isolated audio-test entry.
- `app/src/main/java/dev/nex11/localaivoice/ime/VoiceImeService.kt`: voice IME lifecycle, on-device voice dictation controls, guarded text commit and previous-keyboard/picker flow.
- `app/src/main/java/dev/nex11/localaivoice/transcription/VoiceDictationController.kt`: runtime-agnostic IME dictation coordinator (recording, GPU/CPU lazy initialization with fallback, Smart/Raw transcription and cancellation); unit tests in `app/src/test/`.
- `app/src/main/java/dev/nex11/localaivoice/diagnostics/`: isolated audio/model test UI and ViewModel; permission, state, cancellation and metrics display.
- `app/src/main/java/dev/nex11/localaivoice/audio/`: `AudioCaptureSource` boundary, 30-second microphone recorder, formatted PCM, strict WAV encoding/decoding; pure tests in `app/src/test/`.
- `app/src/main/java/dev/nex11/localaivoice/inference/`: runtime boundary, Raw/Smart prompts (with no-speech sentinel filtering and strict `zh-TW` constraint) and pinned LiteRT-LM Engine/Conversation adapter.
- `app/src/main/java/dev/nex11/localaivoice/model/`: atomic app-private local model import and storage checks.
- `app/src/main/java/dev/nex11/localaivoice/metrics/`: monotonic audio/runtime timings and approximate PSS result metadata.
- `app/src/main/assets/third_party/litertlm/`: runtime redistribution license/notices from the official Maven AAR.
- `app/src/main/AndroidManifest.xml`, `app/src/main/res/xml/method.xml`: app/service registration and voice subtype.
- `app/src/main/res/values/`: Traditional Chinese strings, theme and stable test-editor ID.
- `build.gradle.kts`, `app/build.gradle.kts`, `gradle/wrapper/`: pinned Android/Kotlin/Gradle build configuration.
- `.github/workflows/android.yml`: x86_64 build, unit-test task, lint and downloadable Debug APK.
- `docs/AI_DEVICE_TEST_RUNBOOK.md`: AI-facing exact model/browser-download/App-import/record/recognize procedure, troubleshooting and evidence template; linked from AGENTS and README.
- `docs/DEVICE_TEST.md`, `docs/AUDIO_SPIKE_TEST.md`: user-computer Xiaomi 15/adb acceptance, model setup and isolated audio inference procedure.
- `docs/MODEL_OPTIMIZATION_HANDOFF.md`, `scripts/fetch-models.sh`, `scripts/fetch-models.ps1`: cross-device model acquisition scripts (`Gemma 3n E2B` and ungated `Gemma 4 E2B`) and 5 latency/accuracy optimization blueprints.
- `docs/test-results/2026-10-05-audio-spike.md`, `docs/test-results/2026-10-26-m1-m3-device-acceptance.md`: physical-device test reports on Xiaomi 15.

## Change log (latest 20)

- 2026-10-26: Add `docs/MODEL_OPTIMIZATION_HANDOFF.md` and `scripts/fetch-models.sh` / `scripts/fetch-models.ps1` with verified `Gemma 3n E2B` & ungated `Gemma 4 E2B` download URLs/checksums and 5 latency/accuracy optimization blueprints for cross-device development.

- 2026-10-26: Complete Xiaomi 15 physical-device M1.2 IME switching/commit/return acceptance and M3 `gemma-3n-E2B-it-int4.litertlm` GPU/CPU inference benchmarks (`docs/test-results/2026-10-26-m1-m3-device-acceptance.md`). Filter model no-speech placeholder output and strengthen `zh-TW` prompt in `TranscriptionPrompts.kt`.

- 2026-10-26: Integrate recording and `VoiceInferenceEngine` pipeline into `VoiceImeService` via `VoiceDictationController` with GPU-to-CPU fallback, Smart/Raw mode toggle and JVM unit tests (`VoiceDictationControllerTest`). Preserve M1.2 test-commit button and sensitive-editor guards.

- 2026-10-06: Add AI-facing physical-device runbook, exact model/download versus App loading roles, real button labels and evidence template; link AGENTS/README. Documentation only; physical-device acceptance unchanged.

- 2026-10-05: Updated to main add2690 and tested 0.2.0 recording/WAV flows on Xiaomi 15; partial results in `docs/test-results/2026-10-05-audio-spike.md`. Model inference and IME acceptance remain pending.

- 2026-10-04: Pull upstream LiteRT-LM guide; add isolated recording/WAV/model import/direct inference spike and tests. Physical-device validation remains pending; no IME inference integration.

- 2026-10-04: Clarify VPS/GitHub delivery and user-computer device testing; no code or entry-point changes.

- 2026-10-04: Update CI Actions and explicitly install platform-tools; replace obsolete SDK tools package. No entry-point changes.

- 2026-10-04: Add project map, reproducible Gradle build/CI, setup diagnostics, local test editor and guarded IME test flow. Recording/model work remains gated on physical-device acceptance.
