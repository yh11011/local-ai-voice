# AI Model & Latency/Accuracy Optimization Handoff Guide

This document packages the **current verified AI model specifications**, **reproducible acquisition scripts**, **Xiaomi 15 physical-device baseline measurements**, and **5 concrete engineering optimization blueprints** so development and model optimization can continue seamlessly on another workstation, VPS, or GPU environment.

---

## 1. Current AI Models & How to Fetch Them on Another Device

### Why Model Binaries Are Not Stored Inside Git Commits

Per [`AGENTS.md`](../AGENTS.md) (*"Never commit model binaries, APKs, secrets, signing keys, local SDK paths, or private audio recordings"*) and GitHub platform limits (100 MB per file in Git history; 2 GB per file in GitHub Releases), multi-gigabyte `.litertlm` files cannot be pushed directly into the Git tree.

Instead, this repository provides one-command acquisition scripts that download the exact byte-verified `.litertlm` binaries directly from Hugging Face onto any target machine:

- **Linux / macOS / WSL / VPS**: [`scripts/fetch-models.sh`](../scripts/fetch-models.sh)
- **Windows PowerShell**: [`scripts/fetch-models.ps1`](../scripts/fetch-models.ps1)

### Quick Start on Another Device

```bash
git clone https://github.com/yh11011/local-ai-voice.git
cd local-ai-voice

# Option A: Download Gemma 4 E2B (2.41 GiB, UNGATED — no Hugging Face login/token required!)
./scripts/fetch-models.sh gemma4

# Option B: Download Gemma 3n E2B (3.40 GiB, gated — requires HF_TOKEN with Gemma license accepted)
HF_TOKEN=hf_your_token_here ./scripts/fetch-models.sh gemma3n

# Option C: Download both models into ./models/
HF_TOKEN=hf_your_token_here ./scripts/fetch-models.sh all
```

On Windows PowerShell:

```powershell
.\scripts\fetch-models.ps1 -Model gemma4
# Or with HF_TOKEN for Gemma 3n E2B:
$env:HF_TOKEN="hf_your_token_here"; .\scripts\fetch-models.ps1 -Model all
```

### Verified Model Catalog

| Model Role | File Name | Hugging Face Repo & Commit | Exact Size (Bytes) | SHA-256 Checksum | Auth Required | Notes |
| :--- | :--- | :--- | :--- | :--- | :--- | :--- |
| **Current Baseline (M3 Verified)** | `gemma-3n-E2B-it-int4.litertlm` | `google/gemma-3n-E2B-it-litert-lm`<br>Commit: `ba9ca88da013b537b6ed38108be609b8db1c3a16` | `3,655,827,456` (~3.40 GiB) | `2ed7bc3a0026c93d5b8a4544b352d9d00cd66ff0bac3ef6a20ac3d2cba4010d6` | Yes (`HF_TOKEN`, manual Gemma license gate) | Verified on Xiaomi 15 (`69386b54`). Audio encoder runs on CPU; LLM runs on GPU (`opencl`) with CPU fallback. |
| **Optimization Candidate (Xiaomi 15 Gallery Rev)** | `gemma-4-E2B-it.litertlm` | `litert-community/gemma-4-E2B-it-litert-lm`<br>Commit: `6e5c4f1e395deb959c494953478fa5cec4b8008f` | `2,588,147,712` (~2.41 GiB) | Verify via `fetch-models` after download | **No (`gated: false`)** | 30% smaller than Gemma 3n E2B; pre-installed in Xiaomi 15 Google AI Edge Gallery. Supports `llmSupportAudio: true`. |
| **Optimization Candidate (Latest MTP Rev)** | `gemma-4-E2B-it.litertlm` | `litert-community/gemma-4-E2B-it-litert-lm`<br>Commit: `7fa1d78473894f7e736a21d920c3aa80f950c0db` | `2,583,085,056` (~2.41 GiB) | Verify via `fetch-models` after download | **No (`gated: false`)** | Adds **Multi-Token Prediction (`speculative_decoding`)** for faster token generation on LiteRT-LM. |

#### Direct Download URLs

1. **`gemma-3n-E2B-it-int4.litertlm` (`3,655,827,456` bytes, requires `Authorization: Bearer $HF_TOKEN`)**:
   ```text
   https://huggingface.co/google/gemma-3n-E2B-it-litert-lm/resolve/ba9ca88da013b537b6ed38108be609b8db1c3a16/gemma-3n-E2B-it-int4.litertlm?download=true
   ```
2. **`gemma-4-E2B-it.litertlm` — Xiaomi 15 Gallery Revision (`2,588,147,712` bytes, no token required)**:
   ```text
   https://huggingface.co/litert-community/gemma-4-E2B-it-litert-lm/resolve/6e5c4f1e395deb959c494953478fa5cec4b8008f/gemma-4-E2B-it.litertlm?download=true
   ```
3. **`gemma-4-E2B-it.litertlm` — Latest MTP Revision (`2,583,085,056` bytes, no token required)**:
   ```text
   https://huggingface.co/litert-community/gemma-4-E2B-it-litert-lm/resolve/7fa1d78473894f7e736a21d920c3aa80f950c0db/gemma-4-E2B-it.litertlm?download=true
   ```

---

## 2. Empirical Baseline on Xiaomi 15 (`24129PN74G`, Android 16 / SDK 36)

Full report: [`docs/test-results/2026-10-26-m1-m3-device-acceptance.md`](test-results/2026-10-26-m1-m3-device-acceptance.md).

### Latency & Memory Baseline (`gemma-3n-E2B-it-int4.litertlm`)

| Metric | GPU Backend (`Backend.GPU` + CPU Audio) | CPU Backend (`Backend.CPU` + CPU Audio) | Bottleneck Analysis |
| :--- | :--- | :--- | :--- |
| **Cold Model Initialization** | `12,561 ms` | `5,881 ms` | Dominates first-use wait time if triggered lazily after recording stops. |
| **Audio Preprocessing (PCM16 -> WAV)** | `14–31 ms` | `15 ms` | Negligible overhead. |
| **Warm Inference (4.0s–5.6s speech)** | `2,313–2,503 ms` | `5,132 ms` | CPU audio encoder + GPU prefill dominate (`TTFT ≈ Total Inference Time`). |
| **Warm Inference (10.3s clip)** | `1,837 ms` | — | Fast when output token count is short. |
| **App Memory (`PSS`)** | `1,636–1,778 MB` | `3,579 MB` | GPU keeps heap/PSS under 1.8 GB; CPU backend doubles PSS to ~3.6 GB. |

### Qualitative Accuracy Baseline & Observed Failure Modes

1. **Silence / Noise Hallucination (`local-ai-voice-test.wav`)**:
   - *Before fix*: Model responded with explanatory sentence `"沒有任何可理解的說話內容。"` (`1,837 ms`), which would be committed as text if unfiltered.
   - *Status*: **Fixed in commit `30fb8c8`** via `TranscriptionPrompts.isModelNoSpeechOutput()` in [`TranscriptionPrompts.kt`](../app/src/main/java/dev/nex11/localaivoice/inference/TranscriptionPrompts.kt), which maps no-speech sentinel phrases to `InferenceError.EMPTY_RESULT`.
2. **Clause-Initial Filler Retention (`s1-filler.wav`)**:
   - *Input speech*: `呃…嗯…那個，我今天可能會晚一點到，大概九點。`
   - *Smart output*: `呃呃那個，我今天可能會晚一點到，大概九點。`
   - *Root cause*: Small 2B audio-text models attend strongly to initial acoustic tokens at position 0 and occasionally copy leading fillers (`呃呃那個，`) before applying cleanup rules.
3. **Simplified Chinese Character Drift (`s1-filler.wav` under CPU run)**:
   - *Observed*: Occasional drift to `晚一点` (`点` instead of `點`) when prompt constraint was brief.
   - *Status*: Prompt strengthened in [`TranscriptionPrompts.kt`](../app/src/main/java/dev/nex11/localaivoice/inference/TranscriptionPrompts.kt); should be paired with a deterministic `0 ms` character-normalization table for 100% guarantee.
4. **Prompt Question Answering & Negation/Time Preservation (`s2-no-answer.wav`, `s3-negation-number.wav`)**:
   - *Status*: **Passed 100%**. Question `"請問明天早上九點的會議要改到幾點？"` was transcribed verbatim as a question without answering it; `"我今天不去台北，改明天下午三點半到，總共三個人。"` preserved all negations, times, and numbers accurately.

---

## 3. Five Concrete Optimization Directions (Implementation Blueprint)

When continuing optimization on another device, implement these 5 changes in order of impact:

### Optimization 1: Background Pre-loading & Parallel Init-During-Recording (Saves ~12.5 Seconds on First Use)

- **Problem**: `VoiceDictationController.stopAndTranscribe()` currently waits until the user finishes speaking before calling `ensureModelReady()`. On a cold process start, the user stares at `"正在載入本機 AI 模型…"` for `12.5 seconds` before inference even starts.
- **Target Files**:
  - [`app/src/main/java/dev/nex11/localaivoice/transcription/VoiceDictationController.kt`](../app/src/main/java/dev/nex11/localaivoice/transcription/VoiceDictationController.kt)
  - [`app/src/main/java/dev/nex11/localaivoice/ime/VoiceImeService.kt`](../app/src/main/java/dev/nex11/localaivoice/ime/VoiceImeService.kt)
- **Implementation Blueprint**:
  1. Add `fun warmUpModelAsync()` on `VoiceDictationController` guarded by a `Mutex` so concurrent warm-up and `stopAndTranscribe()` calls share a single initialization job instead of double-initializing `LiteRtVoiceInferenceEngine`.
  2. Trigger `controller.warmUpModelAsync()` in `VoiceImeService.onStartInputView()` when a non-password editor is focused AND in `VoiceDictationController.startDictation()` while the user is speaking.
  3. **Expected Gain**: First-use wait time after stopping recording drops from **`~15.0 s` (`12.5 s` init + `2.5 s` inference)** to **`~2.3 s`**.

### Optimization 2: Leading/Trailing Silence Trimming Before WAV Encoding (Cuts 30%–50% Inference Time)

- **Problem**: `LiteRtVoiceInferenceEngine` encodes the entire `RecordedAudio` buffer into WAV bytes and feeds it into the CPU audio encoder. Notice that `TTFT` equals `inferenceMs` (`~2,300 ms`)—almost 90% of inference latency is spent encoding and pre-filling audio frames, including dead air before the user starts speaking and after they finish before tapping Stop.
- **Target Files**:
  - Create `app/src/main/java/dev/nex11/localaivoice/audio/SilenceTrimmer.kt`
  - Wire into [`VoiceDictationController.kt`](../app/src/main/java/dev/nex11/localaivoice/transcription/VoiceDictationController.kt) and [`AudioTestViewModel.kt`](../app/src/main/java/dev/nex11/localaivoice/diagnostics/AudioTestViewModel.kt)
  - Add pure JVM unit tests in `app/src/test/java/dev/nex11/localaivoice/audio/SilenceTrimmerTest.kt`
- **Implementation Blueprint**:
  1. Scan `RecordedAudio.pcm16` in `20 ms` windows (`320` samples at `16 kHz`).
  2. Compute RMS energy per window; find the first and last window exceeding the speech threshold (e.g., `RMS > 250` on 16-bit PCM).
  3. Keep a safety margin of `200 ms` (`3,200` samples) before the first active window and `250 ms` (`4,000` samples) after the last active window so initial consonants and trailing tones are never clipped.
  4. If no window exceeds the threshold across the whole recording, return `InferenceError.EMPTY_RESULT` immediately in **`< 5 ms`** without invoking the 3.4 GB LLM at all!
  5. **Expected Gain**: Short commands with 1–2 seconds of button-tap padding shrink by 30%–50%, reducing warm GPU latency from **`~2.4 s` to `~1.2–1.5 s`**, and pure silence clips complete in **`< 5 ms` instead of `1,837 ms`**.

### Optimization 3: LiteRT-LM Context Window & Sampling Tuning (`maxNumTokens = 1024`)

- **Problem**: [`LiteRtVoiceInferenceEngine.kt`](../app/src/main/java/dev/nex11/localaivoice/inference/LiteRtVoiceInferenceEngine.kt) currently sets `DEFAULT_MAX_NUM_TOKENS = 4096` and `SamplerConfig(topK = 16, topP = 0.9, temperature = 0.1)`. Because recording is hard-capped at 30 seconds (`AudioRecorder.MAX_DURATION_MS = 30_000L`), audio tokens + prompt + transcript never exceed `~600` tokens. Allocating a 4096-token KV cache wastes GPU memory and initialization time.
- **Target Files**:
  - [`app/src/main/java/dev/nex11/localaivoice/inference/LiteRtVoiceInferenceEngine.kt`](../app/src/main/java/dev/nex11/localaivoice/inference/LiteRtVoiceInferenceEngine.kt)
- **Implementation Blueprint**:
  1. Lower `DEFAULT_MAX_NUM_TOKENS` from `4096` to `1024`.
  2. Set greedy or near-greedy decoding for transcription (`topK = 1, topP = 1.0, temperature = 0.0`) to avoid random sampling overhead and reduce hallucination variance.
  3. **Expected Gain**: Lower GPU PSS memory footprint and faster `Engine.initialize()` / `createConversation()`.

### Optimization 4: Deterministic `0 ms` Post-Processing Rewrite Stage (`TranscriptCleaner`)

- **Problem**: Even with `SMART` prompt instructions, a 2B model occasionally copies leading fillers (`呃呃那個，`) at token 0 or emits an isolated Simplified character (`点`, `这`, `里`, `么`). Calling a second LLM pass would double latency (`+2,000 ms`), whereas a deterministic post-processor takes `< 1 ms`.
- **Target Files**:
  - Create `app/src/main/java/dev/nex11/localaivoice/rewrite/TranscriptCleaner.kt`
  - Call from [`TranscriptionPrompts.normalizeTranscript()`](../app/src/main/java/dev/nex11/localaivoice/inference/TranscriptionPrompts.kt) (with `mode: TranscriptionMode` parameter)
  - Add unit tests in `app/src/test/java/dev/nex11/localaivoice/rewrite/TranscriptCleanerTest.kt`
- **Implementation Blueprint**:
  1. **For both `RAW` and `SMART` modes**:
     - Normalize high-frequency Simplified-to-Traditional character/phrase drift (`晚一点` -> `晚一點`, `几点` -> `幾點`, `这` -> `這`, `那个` -> `那個`, `什么` -> `什麼`, `没有` -> `沒有`, `软体` -> `軟體`, `连结` -> `連結`, `讯息` -> `訊息`).
  2. **For `SMART` mode only**:
     - Strip clause-initial filler prefixes matching `^(?:[呃嗯啊喔欸]+[，、…\s]*)+(?:那個[，、\s]*)?` while preserving semantic uses of `那個` (e.g., `"那個檔案"` is kept because `"那個"` is followed by a noun rather than a pause/comma or hesitation).
     - Collapse repeated punctuation (`，，+` -> `，`).
  3. **Expected Gain**: Solves the `s1-filler.wav` (`呃呃那個，...` -> `我今天可能會晚一點到，大概九點。`) and Simplified character drift issues in **`< 1 ms`**.

### Optimization 5: Multi-Model Support for `Gemma 4 E2B` (`gemma-4-E2B-it.litertlm`)

- **Problem**: [`LocalModelStore.kt`](../app/src/main/java/dev/nex11/localaivoice/model/LocalModelStore.kt) hardcodes `EXPECTED_MODEL_FILE_NAME = "gemma-3n-E2B-it-int4.litertlm"`. Even if a user imports `gemma-4-E2B-it.litertlm`, it gets renamed to `gemma-3n-E2B-it-int4.litertlm` and overwrites the previous model.
- **Target Files**:
  - [`app/src/main/java/dev/nex11/localaivoice/model/LocalModelStore.kt`](../app/src/main/java/dev/nex11/localaivoice/model/LocalModelStore.kt)
  - [`app/src/main/java/dev/nex11/localaivoice/diagnostics/AudioTestViewModel.kt`](../app/src/main/java/dev/nex11/localaivoice/diagnostics/AudioTestViewModel.kt)
- **Implementation Blueprint**:
  1. Allow `LocalModelStore` to store recognized `.litertlm` filenames (`gemma-3n-E2B-it-int4.litertlm` and `gemma-4-E2B-it.litertlm`) and remember the active model selection in `SharedPreferences`.
  2. Expose a model selector in `AudioTestActivity` so side-by-side latency and accuracy benchmarks can be run on the same WAV fixtures between `Gemma 3n E2B` (`3.40 GiB`) and `Gemma 4 E2B` (`2.41 GiB`, MTP-enabled).

---

## 4. Offline Model Weight Optimization (For GPU Workstation / Colab / Linux Server)

If you want to modify or fine-tune the model weights themselves on another machine with a dedicated GPU:

1. **Why `.litertlm` Cannot Be Edited In-Place**:
   - `.litertlm` is a compiled deployment bundle containing int4-quantized TFLite/LiteRT subgraphs (`audio_encoder`, `embedder`, `prefill_decode`), tokenizer SentencePiece model, and metadata flatbuffers.
2. **Workflow for Weight-Level Customization**:
   - **Option A — Re-quantize / Re-export with Shorter Prefill Window**:
     Use Google's [`ai-edge-torch`](https://github.com/google-ai-edge/ai-edge-torch) and `litert-lm` conversion pipeline on Linux with PyTorch to export `google/gemma-3n-E2B-it` or `google/gemma-4-E2B-it` with a smaller static prefill sequence length (e.g., `512` or `1024` instead of `4096`), reducing mobile GPU buffer allocation.
   - **Option B — LoRA Fine-Tuning for Taiwan Mandarin (`zh-TW`) Spoken-to-Written Cleanup**:
     1. Fine-tune the base PyTorch checkpoint (`google/gemma-3n-E2B-it` or `google/gemma-4-E2B-it`) using QLoRA on paired `(audio, cleaned_zh_tw_transcript)` examples.
     2. Merge the LoRA adapter weights back into the base checkpoint (`model.merge_and_unload()`).
     3. Convert the merged checkpoint to `.litertlm` (int4 dynamic/block quantization) using `ai-edge-torch`.
   - **Option C — Hybrid Whisper/Moonshine + Tiny LLM Architecture (Milestone 2.2 Candidate)**:
     As documented in [`docs/ARCHITECTURE.md`](ARCHITECTURE.md), `VoiceDictationController` and `VoiceInferenceEngine` are completely decoupled from LiteRT-LM. A dedicated encoder-decoder ASR model (`Whisper-small` / `SenseVoiceSmall` / `Moonshine` at `150–400 MB`) can implement `VoiceInferenceEngine` to achieve `< 400 ms` transcription latency while using deterministic or lightweight LLM rewrite for filler removal.
