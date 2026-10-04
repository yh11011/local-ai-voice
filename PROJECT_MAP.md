# Project Map — Local AI Voice

## Important entry points

- `AGENTS.md`: development order, privacy and architecture rules.
- `docs/PROJECT_PLAN.md`, `docs/ARCHITECTURE.md`, `docs/TASKS.md`: product definition, boundaries and evidence-based acceptance.
- `app/src/main/java/dev/nex11/localaivoice/MainActivity.kt`: setup status, input-method settings/picker and local test editor.
- `app/src/main/java/dev/nex11/localaivoice/ime/VoiceImeService.kt`: voice IME lifecycle, guarded test commit and previous-keyboard/picker flow.
- `app/src/main/java/dev/nex11/localaivoice/inference/VoiceInferenceEngine.kt`: future local inference boundary; no implementation yet.
- `app/src/main/AndroidManifest.xml`, `app/src/main/res/xml/method.xml`: app/service registration and voice subtype.
- `app/src/main/res/values/`: Traditional Chinese strings, theme and stable test-editor ID.
- `build.gradle.kts`, `app/build.gradle.kts`, `gradle/wrapper/`: pinned Android/Kotlin/Gradle build configuration.
- `.github/workflows/android.yml`: x86_64 build, unit-test task, lint and downloadable Debug APK.
- `docs/DEVICE_TEST.md`: Xiaomi 15/adb acceptance procedure and actual verification status.

## Change log (latest 20)

- 2026-10-04: Clarify VPS/GitHub delivery and user-computer device testing; no code or entry-point changes.

- 2026-10-04: Update CI Actions and explicitly install platform-tools; replace obsolete SDK tools package. No entry-point changes.

- 2026-10-04: Add project map, reproducible Gradle build/CI, setup diagnostics, local test editor and guarded IME test flow. Recording/model work remains gated on physical-device acceptance.
