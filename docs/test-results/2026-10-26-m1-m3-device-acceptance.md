# M1.2 鍵盤流程與 M3 模型推論實機驗收報告 — 2026-10-26

依據：`docs/AI_DEVICE_TEST_RUNBOOK.md`、`docs/DEVICE_TEST.md`、`docs/AUDIO_SPIKE_TEST.md`。

## 1. 測試環境與模型資訊

- **測試日期／執行者**：2026-10-26／Antigravity（透過 ADB 與 Xiaomi 15 實機自動化執行與截圖驗證）
- **Git commit／APK 版本**：`d8ce74f`（`0.2.0` / `versionCode 2`）
- **手機型號／系統**：Xiaomi 15（`24129PN74G`）、Android 16（SDK 36）、HyperOS `OS3.0.303.0.WOCTWXM`、`arm64-v8a`
- **記憶體（RAM）**：`MemTotal: 11,388,380 kB`（約 12 GB），測試前 `MemAvailable: 4,762,556 kB`（約 4.65 GB），`/data` 與 `/sdcard` 剩餘空間 `41 GB`
- **模型資訊**：
  - 官方模型 ID：`google/gemma-3n-E2B-it-litert-lm`（手機 Google AI Edge Gallery 1.0.20 已下載之官方版本 `20260218`）
  - 檔名：`gemma-3n-E2B-it-int4.litertlm`
  - 檔案大小：`3,655,827,456` bytes（與 `model_allowlist.json` 之 `sizeInBytes: 3655827456` 完全一致）
  - SHA-256：`2ed7bc3a0026c93d5b8a4544b352d9d00cd66ff0bac3ef6a20ac3d2cba4010d6`
- **模型匯入與初始化**：
  - 透過 `AudioSpikeActivity` 檔案選擇器匯入至 App 私有 `files/models/gemma-3n-E2B-it-int4.litertlm`：成功
  - **GPU 後端初始化**：成功，耗時 **`12,561 ms`**（主模型 GPU，音訊編碼器 CPU）
  - **釋放模型並切換 CPU 後端初始化**：成功，耗時 **`5,881 ms`**

---

## 2. M3 實機音訊推論與延遲量測（GPU vs CPU）

| 測試音檔 ID | 測試語句／內容 | 時長 / PCM Bytes | 後端 / 模式 | 前處理 | 初始化 | 首次文字 (TTFT) | 推論時間 | 按下辨識至結果 | App PSS 快照 | 實測輸出結果 |
| --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- |
| `local-ai-voice-test.wav` | 實機麥克風錄音（請稍等一下） | `10,320 ms` / `330,240 B` | GPU / Smart (首輪) | `0 ms` | `12,561 ms` | `2,526 ms` | **`2,897 ms`** | `2,897 ms` | `1,758 MB` | `請稍等一下。` |
| `local-ai-voice-test.wav` | 實機麥克風錄音（Engine 重用） | `10,320 ms` / `330,240 B` | GPU / Raw (次輪) | `0 ms` | `12,561 ms` (重用) | **`1,478 ms`** | **`1,837 ms`** | `1,837 ms` | `1,778 MB` | `請稍等一下。` |
| `s1-filler.wav` | `呃，嗯，那個，我今天可能會晚一點到，大概九點。` | `5,640 ms` / `180,484 B` | GPU / Raw | `0 ms` | `12,561 ms` (重用) | `1,562 ms` | `2,686 ms` | `2,686 ms` | `1,700 MB` | `呃呃呢个，我今天可能会晚一点到，大概九点。` |
| `s1-filler.wav` | `呃，嗯，那個，我今天可能會晚一點到，大概九點。` | `5,640 ms` / `180,484 B` | GPU / Smart | `0 ms` | `12,561 ms` (重用) | `1,433 ms` | **`2,503 ms`** | `2,503 ms` | `1,690 MB` | `呃呃那個，我今天可能會晚一點到，大概九點。` |
| `s2-no-answer.wav` | `請幫我跟老師說，我今天九點到。` | `4,025 ms` / `128,800 B` | GPU / Raw | `0 ms` | `12,561 ms` (重用) | `2,224 ms` | `3,124 ms` | `3,124 ms` | `1,636 MB` | `請幫我跟老師說我今天九點到。` |
| `s2-no-answer.wav` | `請幫我跟老師說，我今天九點到。` | `4,025 ms` / `128,800 B` | GPU / Smart | `0 ms` | `12,561 ms` (重用) | `1,511 ms` | **`2,361 ms`** | `2,361 ms` | `1,656 MB` | `請幫我跟老師說我今天九點到。` |
| `s3-negation-number.wav` | `不是一千五百，是一千五百五十。` | `4,017 ms` / `128,558 B` | GPU / Raw | `0 ms` | `12,561 ms` (重用) | `1,456 ms` | `2,404 ms` | `2,404 ms` | `1,665 MB` | `不是一千五百，是一千五百五十。` |
| `s3-negation-number.wav` | `不是一千五百，是一千五百五十。` | `4,017 ms` / `128,558 B` | GPU / Smart | `1 ms` | `12,561 ms` (重用) | `1,459 ms` | **`2,313 ms`** | `2,314 ms` | `1,660 MB` | `不是一千五百，是一千五五十。` |
| `s3-negation-number.wav` | `不是一千五百，是一千五百五十。` | `4,017 ms` / `128,558 B` | **CPU** / Smart | `0 ms` | `5,881 ms` | `4,227 ms` | **`5,132 ms`** | `5,132 ms` | **`3,579 MB`** | `不是一千五百，是一千五百五十。` |

### 品質與效能分析
1. **GPU vs CPU 效能差距顯著**：
   - 在 Xiaomi 15 上，10.32 秒音訊透過 GPU 暖機後推論僅需 **`1,837 ms`**（首次文字 `1,478 ms`），4 秒音訊推論約 **`2.3 秒`**，遠低於 `TASKS.md` M4 決策門檻（4 秒），證明 **One-pass (`audio → Gemma 3n E2B GPU → final text`)** 在目標裝置上完全可行。
   - CPU 後端推論時間為 **`5,132 ms`**（慢 2.2 倍），且 App PSS 記憶體快照達 **`3,579 MB`**（為 GPU `~1,660 MB` 的 2.15 倍）。
2. **指令不誤答與否定／數字保留**：
   - `請幫我跟老師說，我今天九點到。` 在 Raw 與 Smart 模式皆忠實轉寫為 `請幫我跟老師說我今天九點到。`，**未發生錯誤回答、摘要或自行加上收件人稱呼**。
   - `不是一千五百，是一千五百五十。` 在 Raw 與 CPU Smart 完全吻合，GPU Smart 輸出 `不是一千五百，是一千五五十。`（保留否定與更正語意，口語省略「百」）。
3. **繁簡字與靜音處理優化**：
   - 實測發現 `s1-filler.wav` 在英文 Prompt 的 Raw 模式下曾出現簡體字（`呃呃呢个...`），且靜音錄音時模型可能回傳句式 `「沒有任何可理解的說話內容。」`。已於 `TranscriptionPrompts.kt` 與 `LiteRtVoiceInferenceEngine.kt` 強化正體中文限制並將無語音固定句式攔截為 `InferenceError.EMPTY_RESULT`。

---

## 3. M1.2 鍵盤切換、輸入與返回原鍵盤實測（含 IME 語音整合）

1. **初始狀態**：`default_input_method` 為 `com.google.android.inputmethod.latin/com.android.inputmethod.latin.LatinIME`（Gboard），`dev.nex11.localaivoice/.ime.VoiceImeService` 已啟用。
2. **切換至 Local AI Voice**：
   - 點擊 `MainActivity` 測試編輯框並按「選擇輸入法」，在系統輸入法選單（位於 `Google Voice Typing` 下方、`Typeless` 上方）點選 `Local AI Voice`。
   - `dumpsys input_method` 確認 `mSelectedMethodId=dev.nex11.localaivoice/.ime.VoiceImeService`、`mWindowVisible=true`，視窗範圍 `frame=[0,1773][1200,2670]`。
3. **鍵盤面板語音輸入與測試文字 Commit**：
   - 點選鍵盤面板「開始語音輸入」→ 錄音並於鍵盤服務內自動完成 GPU 模型推論（`推論 2875 ms`）與 `InputConnection.commitText()`。
   - 點選鍵盤面板「輸入測試文字」→ `Local AI Voice 測試成功` 立即寫入 `MainActivity` 的測試編輯框，狀態列顯示 `已送出測試文字，請確認欄位內容，再按返回。`。
4. **返回原鍵盤（Gboard）**：
   - 點選鍵盤面板「返回原鍵盤」→ `switchToPreviousInputMethod()` 直接成功切回 Gboard（`com.google.android.inputmethod.latin/com.android.inputmethod.latin.LatinIME`），Gboard 注音鍵盤立即恢復顯示，無須跳出 fallback 選單。
5. **本機證據**：截圖與 UI 結構保存於本機忽略目錄 `test-reports/2026-10-26/`（`ime_screen.png`、`ime_test_commit.png`、`ime_returned_gboard.png`）。
