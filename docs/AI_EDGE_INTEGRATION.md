# Google AI Edge / LiteRT-LM Integration Guide

> For coding agents: **Google AI Edge Gallery is the reference application, not a library that this app should depend on.**  
> The reusable runtime is **LiteRT-LM**, published for Android as `com.google.ai.edge.litertlm:litertlm-android`.

This document exists because saying only "integrate Google AI Edge Gallery" is ambiguous and can send an agent looking for a nonexistent Gallery SDK.

## 1. Upstream sources to inspect

Primary references:

- Google AI Edge Gallery repository: `google-ai-edge/gallery`
- Gallery implementation: `Android/src/app/src/main/java/com/google/ai/edge/gallery/ui/llmchat/LlmChatModelHelper.kt`
- LiteRT-LM repository: `google-ai-edge/LiteRT-LM`
- Kotlin API guide: `LiteRT-LM/docs/api/kotlin/getting_started.md`

Do not integrate the Gallery app as a dependency and do not copy its entire architecture.

## 2. Gradle dependency

Our project uses Gradle. LiteRT-LM publishes an Android Maven artifact:

```kotlin
dependencies {
    implementation("com.google.ai.edge.litertlm:litertlm-android:<PINNED_VERSION>")
}
```

Upstream documentation permits `latest.release` for experimentation, but this repository should pin a tested version once the first build succeeds so builds remain reproducible.

Use Google's Maven repository, which is already available through `google()` in this project.

## 3. GPU native-library declarations

If GPU backend is used, LiteRT-LM's Android guide requires these inside `<application>`:

```xml
<uses-native-library
    android:name="libvndksupport.so"
    android:required="false" />
<uses-native-library
    android:name="libOpenCL.so"
    android:required="false" />
```

Do not add NPU configuration until there is a specific tested reason.

## 4. Model

For the audio spike, use an audio-capable `.litertlm` model.

Google AI Edge Gallery's current allowlists identify:

- Gemma 3n E2B LiteRT-LM
- model id: `google/gemma-3n-E2B-it-litert-lm`
- model file: `gemma-3n-E2B-it-int4.litertlm`
- audio support: true
- minimum device memory listed by Gallery: 8 GB

E2B should be the first experiment before E4B because E4B is substantially larger.

Do not commit the model file to Git.

The first spike may accept a model already copied/imported to app-accessible storage. Product-grade model downloading belongs later.

## 5. Engine initialization

The Gallery does approximately this for Gemma 3n:

```kotlin
import com.google.ai.edge.litertlm.Backend
import com.google.ai.edge.litertlm.Engine
import com.google.ai.edge.litertlm.EngineConfig

val config = EngineConfig(
    modelPath = modelPath,
    backend = Backend.GPU(),       // main LLM backend; CPU is valid for fallback/testing
    audioBackend = Backend.CPU(),  // Gallery explicitly uses CPU for Gemma 3n audio
    maxNumTokens = 4096,
    cacheDir = context.cacheDir.absolutePath,
)

val engine = Engine(config)

// IMPORTANT: initialize off the UI/IME main thread.
engine.initialize()
```

The exact constructor surface can change between LiteRT-LM releases. If the pinned version differs, inspect its Kotlin API and adapt minimally rather than deleting the architecture boundary.

Engine initialization can be expensive. Reuse an initialized engine when lifecycle/memory constraints allow; do not reload it for every utterance.

## 6. Conversation

After initialization:

```kotlin
val conversation = engine.createConversation()
```

The production implementation should own Engine/Conversation lifecycle in `inference/`, not in `VoiceImeService`.

## 7. Audio inference — the important Gallery pattern

Gallery builds multimodal `Content` objects. For an audio request it uses the equivalent of:

```kotlin
import com.google.ai.edge.litertlm.Content
import com.google.ai.edge.litertlm.Contents

val request = Contents.of(
    listOf(
        Content.AudioBytes(audioBytes),
        Content.Text(prompt),
    )
)
```

Then sends the request through the conversation asynchronously.

Gallery's current implementation calls:

```kotlin
conversation.sendMessageAsync(
    request,
    callback,
)
```

and receives streamed message callbacks.

Depending on the exact LiteRT-LM release, a Flow-based overload may also be available. Follow the API of the pinned dependency; do not invent a method signature.

## 8. Prompt for this product

First Smart-mode experiment:

```text
Transcribe the supplied audio into Traditional Chinese.

Requirements:
- Preserve the speaker's meaning.
- Remove filler words such as 呃、嗯、那個 when they do not carry meaning.
- Add natural punctuation.
- Correct obvious speech recognition errors when context is clear.
- Do not summarize.
- Do not answer the speaker.
- Output only the resulting text.
```

Raw mode should request faithful Traditional Chinese transcription without semantic cleanup.

## 9. Where this belongs in Local AI Voice

Target implementation:

```
app/src/main/java/dev/nex11/localaivoice/
├── ime/
│   └── VoiceImeService.kt
├── audio/
│   ├── AudioRecorder.kt
│   └── RecordedAudio.kt
└── inference/
    ├── VoiceInferenceEngine.kt
    └── LiteRtVoiceInferenceEngine.kt
```

`VoiceImeService` must call the interface, not `Engine` directly.

Conceptual implementation:

```kotlin
class LiteRtVoiceInferenceEngine(
    private val context: Context,
    private val modelPath: String,
) : VoiceInferenceEngine {
    // owns/reuses Engine and Conversation

    override suspend fun transcribeAndRewrite(audio: ByteArray): Result<String> {
        // 1. ensure engine initialized on background dispatcher
        // 2. create Content.AudioBytes(audio)
        // 3. append Content.Text(SMART_PROMPT)
        // 4. send through Conversation
        // 5. accumulate streamed text
        // 6. return final text / structured failure
    }
}
```

Do not implement model download, IME recording, and inference in one class.

## 10. Audio format warning

Do not assume arbitrary microphone PCM bytes are accepted just because the API type is `ByteArray`.

Gallery's Audio Scribe path preprocesses/handles audio before handing an audio clip to the LLM helper. Before finalizing `AudioRecorder`, inspect Gallery's current audio utilities and verify the format expected by the pinned LiteRT-LM/Gemma 3n version.

Create a deterministic fixture/test clip first.

## 11. Streaming warning

`Content.AudioBytes(audioBytes)` proves that LiteRT-LM accepts an audio attachment. It does **not** prove that the model can ingest live PCM frames incrementally while the user is speaking.

Therefore M3 must explicitly answer:

- Does the pinned LiteRT-LM version expose incremental audio ingestion?
- If not, what is post-stop latency for a 5–10 second clip?
- Is the UX good enough without provisional transcription?

If not, evaluate the hybrid pipeline documented in `ARCHITECTURE.md`.

## 12. Minimal integration spike — exact order

A coding agent should do this, in order:

1. Finish M1 build hygiene.
2. Add a pinned `litertlm-android` dependency.
3. Add required optional GPU native-library declarations.
4. Add `LiteRtVoiceInferenceEngine` without touching IME logic.
5. Accept a local filesystem model path for the experiment.
6. Initialize Gemma 3n E2B.
7. Feed one known short audio fixture using `Content.AudioBytes`.
8. Use the Smart prompt.
9. Print/show returned text in a development screen.
10. Record initialization and inference latency.
11. Only after the spike works, connect it to live microphone audio.
12. Only after microphone + inference works independently, connect it to the IME commit flow.

## 13. What NOT to do

- Do not search for an artifact named "AI Edge Gallery SDK".
- Do not add the Gallery repository as a Gradle dependency.
- Do not clone/copy the whole Gallery app into this project.
- Do not use the old MediaPipe LLM API merely because older Gallery model metadata mentions it; the current Gallery implementation for these `.litertlm` models uses LiteRT-LM.
- Do not claim audio streaming support without verifying it.
- Do not commit multi-gigabyte model files.
- Do not initialize the model on the IME/UI main thread.

## 14. Source-of-truth rule

LiteRT-LM is evolving. Before changing dependency/API code, check the current upstream Kotlin guide and the current Gallery `LlmChatModelHelper.kt`.

If upstream and this guide disagree on a method signature, upstream wins. Preserve this project's architecture constraints while adapting the API call.
