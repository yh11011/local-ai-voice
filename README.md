# Local AI Voice

Android on-device AI voice input designed to work **alongside Gboard**, not replace it.

## Milestone 1 — Voice IME PoC

Implemented:
- Android `InputMethodService`
- voice-only subtype (`imeSubtypeMode="voice"`)
- Traditional Chinese subtype
- minimal input panel
- `InputConnection.commitText()` test
- return-to-previous-keyboard flow with picker fallback
- `VoiceInferenceEngine` boundary for LiteRT-LM / Gemma

## Architecture

```
Gboard
  ↓
Local AI Voice (Voice IME)
  ↓
Audio recorder                 [next]
  ↓
VoiceInferenceEngine
  ↓
LiteRT-LM / Gemma 3n           [next]
  ↓
InputConnection.commitText()
  ↓
previous keyboard
```

## Build

Open in a recent Android Studio with JDK 17, sync Gradle, then run the `app` configuration.

## Device test

1. Install and open **Local AI Voice**.
2. Tap **啟用 Local AI Voice** and enable it.
3. Open any text field.
4. Switch input method to **Local AI Voice (繁體中文)**.
5. Tap **輸入測試文字**.
6. Confirm `Local AI Voice 測試成功` appears.
7. Tap **返回原鍵盤** and verify it returns to Gboard. A system picker is used as fallback.

## Next milestone

- microphone recording
- audio preprocessing
- Google AI Edge LiteRT-LM
- Gemma 3n audio inference
- Traditional Chinese transcription + filler removal + punctuation
- latency instrumentation

The IME and AI runtime are deliberately separated so device-specific IME behavior can be verified before model/runtime debugging is introduced.

## Status

Experimental PoC; not production ready.
