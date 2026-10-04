# LiteRT-LM 音訊測試版 0.2.0

這版驗收目標是：**本機音訊 → Gemma 3n E2B／LiteRT-LM → 繁體中文文字**。
Gallery 只作技術參考；不需要安裝 Gallery，也不呼叫其 App。鍵盤面板仍保留原本測試流程，尚未接入語音結果。

## 版本與裝置

- LiteRT-LM Android：固定 `0.11.0`，與檢查的 Gallery 參考程式相同；不使用 `latest.release`。
- Kotlin：`2.2.21`，與此 Maven artifact 的 Kotlin reflect 版本配合；JDK 17、Gradle 8.9、Android API 設定保持原配置。
- Runtime 原生架構：`arm64-v8a`、`x86_64`；以小米 15 實機為主要測試目標。32 位元裝置不在此版支援範圍。
- Gallery 的 E2B allowlist 列出至少 8 GB 裝置記憶體；實際可用 RAM、GPU 驅動與模型品質仍須在你的手機量測。
- GPU 是預設主模型後端；初始化失敗時可手動選 CPU 重試。音訊編碼器固定 CPU；未加入 NPU。

## 模型準備

1. 在自己的電腦／手機登入 [Google 官方模型庫](https://huggingface.co/google/gemma-3n-E2B-it-litert-lm)，依該頁要求接受 Gemma 授權與取得存取權。
2. 下載 `gemma-3n-E2B-it-int4.litertlm`。請選一般 Android 模型，勿選 `Web`、`mediatek`、`.task` 或僅支援文字的模型。
3. 參考的固定檔案版本：[ba9ca88da013b537b6ed38108be609b8db1c3a16](https://huggingface.co/google/gemma-3n-E2B-it-litert-lm/tree/ba9ca88da013b537b6ed38108be609b8db1c3a16)，檔案約 3.66 GB。App 不包含、不下載、不重新散布模型，也不儲存 Hugging Face token。
4. 將模型放到手機可由系統檔案選擇器讀取的位置（例如 Downloads）。App 會複製一份到私有 `files/models/`；匯入時除了原檔，還需要約一份模型大小的空間與 256 MiB 餘裕。取消／失敗會清除暫存副本，保留原已匯入的模型。
5. Gallery 私有下載目錄不能當作本 App 的模型路徑；需使用可選取的原始模型檔案。

模型採 Gemma 授權，與 Apache 2.0 的 LiteRT-LM runtime 授權不同。Runtime 的 LICENSE 與第三方 notices 隨 APK 放在 `assets/third_party/litertlm/`。

## 在你的電腦建置與安裝

依 README 的 JDK／SDK 說明設定 Android Studio 或命令列，再執行：

```bash
git pull --ff-only origin main
./gradlew :app:assembleDebug :app:testDebugUnitTest :app:lintDebug
# Windows 使用 gradlew.bat
adb devices -l
adb -s DEVICE_SERIAL install -r app/build/outputs/apk/debug/app-debug.apk
```

也可在 GitHub Actions 成功執行紀錄下載 `local-ai-voice-debug`。VPS 不連手機；實機測試由你在自己的電腦執行。

## A：先用已知音檔驗證模型

1. 開啟 App →「錄音與本機 AI 測試」。
2. 匯入模型 → 選 GPU →「載入模型」。確認顯示初始化耗時；失敗時記錄錯誤代碼，再選 CPU 重試。
3. 選擇內容已知、5–10 秒的 **16 kHz、單聲道、PCM16 WAV**。本頁也能先單獨錄音並匯出 WAV，作為自己的固定測試音檔。
4. 選 Smart 或 Raw →「辨識音訊」。確認暫時文字出現，最後顯示「辨識完成」及最終結果。
5. 同一音檔再次測試，確認不會混入上次內容，也不會每次重新初始化模型。
6. 模型準備好後開飛航模式重複此測試，確認核心辨識不需網路。

若已有其他格式音檔，可先在自己的電腦轉換（需要另裝 ffmpeg）：

```bash
ffmpeg -i input.m4a -t 30 -ar 16000 -ac 1 -c:a pcm_s16le fixture.wav
```

App 不把任意 PCM 直接當成 `AudioBytes`；它會建立含 RIFF/WAV 標頭的確定格式音訊，與 Gallery 的音訊附件模式相同。

## B：模型測試通過後，再測錄音

1. 「開始錄音」，在系統對話框授予麥克風權限。
2. 說一段 5–10 秒繁中 →「停止錄音」，確認時長與 PCM 大小非零。
3. 「辨識音訊」，核對最終結果。
4. 可以匯出 WAV，然後重新匯入同一 WAV 測試模型，或在 Gallery Audio Scribe 比較；只有顯式匯出才保存錄音。
5. 分別測 Raw／Smart：
   - `呃，嗯，那個，我今天可能會晚一點到，大概九點。`
   - `請幫我跟老師說，我今天九點到。`（模型應轉寫，不能自行回答、寄信或添加稱呼。）
   - `不是一千五百，是一千五百五十。`（不得遺漏否定及更改數字。）
6. 測拒絕權限、權限永久拒絕、取消、快速停止、30 秒自動停止、切到其他 App。取消後不得顯示過期結果；再次錄音應仍可使用。
7. 辨識途中按取消，再重試；離開測試頁會取消錄音／推論／初始化，返回可重新測試。初始化原生呼叫不可立即中斷，取消會在其返回後釋放資源。
8. 用「釋放模型記憶體」驗證釋放與重新載入。退出此頁會銷毀其 ViewModel 並在背景釋放模型；畫面旋轉時可重用已就緒的 Engine，進行中的錄音／推論會取消。

錄音與結果不存入歷史、不寫入 log、不自動 commit 到其他 App。App 沒有 INTERNET 權限；模型來源按鈕開啟外部瀏覽器。私有資料與模型排除雲端備份及系統裝置轉移。

## C：回報量測

提供手機型號、Android／HyperOS 版本、RAM、模型版本、GPU／CPU 選項，以及測試頁顯示的：

- 音訊時長、PCM 大小；
- 前處理、初始化、首次文字、推論時間；
- 「按下辨識至結果」總時間（用此值比較此次實驗的處理延遲）；
- 「停止至結果」包含手動按下辨識前的等待，**不能直接當作自動聽寫的停止後延遲**。匯入的音檔沒有錄音停止時間，顯示 `—`；
- App PSS 記憶體快照是結果完成時的近似值，不是峰值；
- 第一輪與後續輪次的品質、是否保留原意、有無簡體字、回答／摘要或空白輸出。

本版沒有額外的空跑暖機，初始化與第一次推論分開記錄；請分別回報第一輪及重複測試結果。

文字 token 的串流輸出不等於即時音訊輸入。此實驗傳入已完成的 WAV 附件；LiteRT-LM 的底層 `Session.runPrefill` 雖提供分次 prefill，仍未證明它能在此模型上做有用的即時 PCM 辨識，因此即時音訊能力與最終 pipeline 決策保持未完成。

## 已驗證與待驗證

- 本機 `assembleDebug`、`testDebugUnitTest`、`lintDebug` 通過；12 個 JVM 測試全數通過，涵蓋 WAV 標頭、時長、樣本不變性、metadata padding、錯誤格式、截斷及超長音檔。Lint 0 錯誤、8 項警告（固定依賴非最新版及既有 App 圖示缺失）。APK v2 簽章驗證通過。
- Android build／Lint 可以驗證 dependency 與 API 的編譯相容性，不能證明模型初始化、收音、繁中品質或手機效能。
- VPS 不存模型、不連接手機。實際模型辨識、取消行為、GPU 相容性與所有效能數值需由你實機驗證；`docs/TASKS.md` 的相關驗收維持未完成。

## 上游依據

- [Gallery LlmChatModelHelper](https://github.com/google-ai-edge/gallery/blob/c7e9ccd4c75a476dc4e35b41fbac0a40298dadad/Android/src/app/src/main/java/com/google/ai/edge/gallery/ui/llmchat/LlmChatModelHelper.kt)
- [Gallery WAV 音訊附件](https://github.com/google-ai-edge/gallery/blob/c7e9ccd4c75a476dc4e35b41fbac0a40298dadad/Android/src/app/src/main/java/com/google/ai/edge/gallery/ui/llmchat/LlmChatViewModel.kt)
- [Gallery E2B allowlist](https://github.com/google-ai-edge/gallery/blob/c7e9ccd4c75a476dc4e35b41fbac0a40298dadad/model_allowlists/1_0_9.json)
- [LiteRT-LM 0.11.0 Conversation](https://github.com/google-ai-edge/LiteRT-LM/blob/v0.11.0/kotlin/java/com/google/ai/edge/litertlm/Conversation.kt)
- [LiteRT-LM 0.11.0 Session](https://github.com/google-ai-edge/LiteRT-LM/blob/v0.11.0/kotlin/java/com/google/ai/edge/litertlm/Session.kt)
- [LiteRT-LM 0.11.0 Maven metadata](https://dl.google.com/dl/android/maven2/com/google/ai/edge/litertlm/litertlm-android/0.11.0/litertlm-android-0.11.0.pom)
