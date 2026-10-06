# 給本機 AI 的實機測試操作手冊

適用：協助 y 在自己的電腦／小米 15 測試 Local AI Voice 的 Codex、Antigravity 或其他 AI 助手。查核日期：2026-10-06。這是 0.2.0 隔離音訊實驗的操作手冊，不是已完成實機驗收的報告。

## 0. 先分清四個角色

| 名稱 | 本次用途 | 要不要安裝／下載 |
|---|---|---|
| Codex／Antigravity 等開發 AI | 讀本文件、協助建置與安裝、引導使用者、收集結果 | 使用已有工具；它不是手機辨識模型 |
| **Gemma 3n E2B IT，INT4，LiteRT-LM 格式** | 手機實際執行音訊辨識與文字整理的模型 | **要下載模型檔** |
| **Local AI Voice**（package `dev.nex11.localaivoice`） | 本專案 Android App；匯入／載入模型、錄音、辨識、顯示結果 | **要安裝本專案 APK** |
| Google AI Edge Gallery | 上游參考／可選對照實驗 | **本次不必安裝，不用它替本 App 下載模型** |

LiteRT-LM 是 App 已整合的推論引擎，不是另一個需要使用者下載的聊天 App。Gemma 不是 Gemini 雲端服務。不要改用 Ollama、GGUF、ChatGPT 或雲端 ASR 來聲稱完成本測試。

**最短路徑：瀏覽器下載 `.litertlm` → 放進手機 Downloads → Local AI Voice 匯入 → 載入模型 → 開始／停止錄音 → 辨識音訊。**

## 1. AI 開始前的核對

1. 讀 `AGENTS.md`、`docs/AUDIO_SPIKE_TEST.md`、`docs/DEVICE_TEST.md`，查本機 checkout 的 Git commit。README 有建置／GitHub APK 入口。
2. 查手機是否可用：使用者自己的電腦執行 `adb devices -l`，確認 authorized 並選明確 serial；多裝置不可省略 `-s`。VPS 沒有手機不能當作故障，不能聲稱已實測。
3. 確認 APK 有「錄音與本機 AI 測試」入口。舊的只有鍵盤測試文字的版本不足以測模型。
4. 確认下載會占數 GB、需要使用者登入及接受授權。登入／授權由使用者本人完成；不要索取密碼、將 token 寫入 repo 或繞過 gated access。
5. 無 UI 操作工具時逐步引導使用者，不以 adb 模擬點擊成功或 build 成功代替看到真實结果。只用非私人測試語句，音檔／結果不提交 Git。

## 2. 下載哪一個模型、用哪個應用程式

### 正確模型

- 官方 owner/repo：`google/gemma-3n-E2B-it-litert-lm`
- 檔名：**`gemma-3n-E2B-it-int4.litertlm`**
- 專案推論引擎固定：`com.google.ai.edge.litertlm:litertlm-android:0.11.0`；不要為測試自行升級。
- 不是 `.task`、`.gguf`、Web／MediaTek 特製檔，也不是僅文字 Gemma 3 模型。副檔名相同不保證內容／模型正確；App 匯入檢查並沒有認證模型來源。

### 官方入口（在手機或電腦的瀏覽器開啟）

- 模型／授權頁：https://huggingface.co/google/gemma-3n-E2B-it-litert-lm
- 專案原先選定的 revision：`ba9ca88da013b537b6ed38108be609b8db1c3a16`
- 固定版本檔案頁：https://huggingface.co/google/gemma-3n-E2B-it-litert-lm/blob/ba9ca88da013b537b6ed38108be609b8db1c3a16/gemma-3n-E2B-it-int4.litertlm

2026-10-06 可讀的官方 model card 確認需登入 Hugging Face 並接受 Gemma 授權；未登入環境無法核實上述固定 revision 的檔案頁、當下大小與 checksum。約 3.66 GB 是既有專案基線，不是本次重新量測。AI 必須在使用者可存取頁面核對 revision、檔名、大小，以及頁面有提供時的 SHA-256。不可捏造 hash 或默默换 main／其他模型；固定版本不可取得時先回報。

### 實際下載操作

1. 用 Chrome／其他已有瀏覽器開啟官方模型頁，讓使用者登入及接受條款。
2. 開啟 **Files and versions**，選上述固定版本／正確檔案，在檔案頁使用下載按鈕；不要只儲存 HTML 頁或下載 Git LFS pointer。
3. 等待瀏覽器顯示下載完成；`.part`／`.crdownload` 未完成檔不能匯入。若得到 KB 級檔案、登入頁或403，先處理授權，不當成模型。
4. 若用手機下載，放在系統 Downloads；若用電腦下載，透過 USB 檔案傳輸放到手機 Download。已有 adb 時可使用以下替代方法（替換大寫佔位值）：

```bash
adb -s DEVICE_SERIAL push "LOCAL_MODEL_FILE" /sdcard/Download/gemma-3n-E2B-it-int4.litertlm
```

5. 用系統檔案選擇器找下載檔即可，無須取得 root 或寫入 App 私有資料夾。原檔加匯入副本各占一份模型空間，另留至少256 MiB匯入餘裕；這不包含其他App／系統所需空間。

**不要把 Gallery 私有下載目錄當作可分享模型路徑。** Gallery 能辨識不代表本 App 已驗收；本測試用瀏覽器與 Local AI Voice 完成即可。

## 3. 安裝並打開我們的 App

APK 取得／建置照 README、`docs/DEVICE_TEST.md`。若使用 GitHub Actions，選成功的執行紀錄，記下 commit，再下載 `local-ai-voice-debug` artifact 解壓，並非任意最新 APK。

```bash
adb -s DEVICE_SERIAL install -r "PATH_TO_APP_DEBUG_APK"
adb -s DEVICE_SERIAL shell am start -n dev.nex11.localaivoice/.MainActivity
```

簽章不同導致更新失敗時先回報，不能自行解除安裝：解除安裝會刪除 App 私有模型與其他資料。

打開 **Local AI Voice →「錄音與本機 AI 測試」**。這個獨立測試頁不需要先啟用鍵盤，也不從 Gboard 麥克風入口啟動；鍵盤切換驗收另依 DEVICE_TEST.md。

## 4. 匯入模型與載入模型是兩件事

1. 按「匯入 Gemma 3n E2B 模型」。系統檔案選擇器 → Downloads／Download → 正確 `.litertlm`。
2. 等到「模型已匯入，請載入模型」。這只代表檔案複製完成，不代表能推論。
3. 選「主模型：GPU（建議先試）」→「載入模型」。
4. 等到「模型就緒：GPU，音訊編碼器 CPU」及初始化 ms。載入中可能需要數十秒，不要連續重按。
5. GPU 失敗時記錄錯誤，選「主模型：CPU（相容性測試）」再載入；CPU 成功與 GPU 成功分開記錄。兩者都失敗先排查檔案／RAM／runtime，不跳到辨識。

App 透過系統 picker 取得 URI，再把檔案放到自己的 `files/models/`。開發 AI 不應要求 y 手動存取這個私有路徑。關閉／釋放後需重新載入，已匯入檔案仍保留。

## 5. 先驗證已知音檔，再測麥克風

### A. 模型／音檔測試

準備5–10秒、內容已知、**16 kHz、單聲道、PCM16 WAV**。沒有檔案時可先按下一節錄音、匯出 WAV，再把它當固定 fixture；尚未辨識成功時，這不算模型驗收。

1. 模型就緒 →「選擇 WAV 測試音檔」→選 fixture。
2. 選 Raw →「辨識音訊」。等待「辨識完成」，記錄最終結果；生成中的字只是暫時結果。
3. 用同一音檔選 Smart 再辨識，核對意義、否定、數字與繁體中文。
4. 重複一次，確認不混入上輪內容、模型不用每輪重新初始化。

格式不符才在自己的電腦使用已有 ffmpeg 轉換：

```bash
ffmpeg -i input.m4a -t 30 -ar 16000 -ac 1 -c:a pcm_s16le fixture.wav
```

缺工具時依既有工具安裝政策處理，不擅自從任意來源下載執行檔。

### B. 真正錄音／辨識

1. 確認模型就緒，按「開始錄音」；首次可能是「授權麥克風並開始錄音」，由使用者允許麥克風。
2. 說5–10秒測試語句，按「停止錄音」。不是按取消；離開此頁會取消。
3. 確認音訊時長／大小不是0，再選 Raw 或 Smart、按「辨識音訊」。停止錄音本身不會自動辨識。
4. 等「辨識完成」，核對最終文字並回報畫面 metrics。
5. 可明確按「匯出 WAV」保存 fixture。未匯出時音訊僅暫存記憶體；錄音不是永久歷史。

測試語句及判定：

|語句|需核對|
|---|---|
|呃，嗯，那個，我今天可能會晚一點到，大概九點。|Raw忠實；Smart去無意義贅詞與補標點，但保留可能／約九點|
|請幫我跟老師說，我今天九點到。|只轉寫，不回答、寄信或擅自添加稱呼|
|不是一千五百，是一千五百五十。|保留否定與更正後數字，不能誤判成1500|

Smart不是摘要模式。文字串流不是即時麥克風串流；目前是完成音檔後推論。

## 6. 離線、取消與錯誤排查

模型匯入／載入成功後，開飛航模式並確認 Wi-Fi／行動網路關閉，再重複fixture及錄音辨識，驗證核心路徑不用網路。下載模型階段本來需要網路，不和离線驗收混淆。

- **模型選不到**：確認在Downloads、下載完成、不是Gallery私有檔；不要改系統權限。
- **匯入失敗**：檔名／完整性／可讀取／空間，原檔仍保留。
- **載入失敗**：記錄GPU或CPU、初始化錯誤；核對實際模型，不假定只要副檔名正確就能用。
- **辨識按鈕灰色**：須同時有就緒模型與有效音訊，且沒有其他操作進行。
- **錄音0秒／空結果**：查權限、系統麥克風開關、其他App占用，再試短音檔以區分收音與模型問題。
- **回答而不是轉寫／出簡體／改數字**：記為品質失敗，保留非私人測試輸入與輸出；不能把模型輸出偷偷改對後報通過。
- **中斷**：辨識中按取消再重試；測切App、快速停止、30秒自停。取消後不得顯示舊結果。初始化原生呼叫取消需等其返回才釋放，不能假稱可立刻終止。
- **太慢／崩潰**：先缩短片段、记录後端／耗時／記憶體／錯誤，不更换雲端辨識掩蓋問題。

Log與截圖避免帳密、私人語音及其他App內容；不要無範圍收集整部手機logcat。

## 7. AI 必須交付的測試回報

```text
測試日期／執行者：
Git commit／APK來源／版本：
手機型號／Android／HyperOS／RAM：
模型repo／revision／檔名／bytes／SHA-256（取得才填）：
匯入成功？ GPU初始化？ CPU是否測過？
測試音檔ID／非私人語句／音訊時長：
Raw最終結果／Smart最終結果：
前處理ms／初始化ms／首次文字ms／推論ms：
按下辨識至結果ms（第一輪／後續輪）：
停止至結果ms（包含手動等待，不直接當自動聽寫延遲）：
App PSS MB（結果時快照，非峰值）：
離線／取消／重試／權限拒絕：通過、失敗、未測
問題與可重現步驟：
實測證據／尚未驗證項：
```

沒有手機／模型／授權／使用者回報就標未測。不能因編譯、模型檔已匯入或Gallery跑通而勾選實機完成。此頁結果**不會寫進其他App**；M1鍵盤流程與M3模型測試分别驗收，M4架構選擇仍依實測。

## 8. 程式核對入口與官方依據

- 按鈕文字：`app/src/main/res/values/strings.xml`。
- 測試頁／picker：`diagnostics/AudioSpikeActivity.kt`；狀態及錄音推論：`AudioSpikeViewModel.kt`。
- 檔案匯入：`model/LocalModelStore.kt`；runtime：`inference/LiteRtVoiceInferenceEngine.kt`。
- 官方模型／授權：https://huggingface.co/google/gemma-3n-E2B-it-litert-lm （2026-10-06已查model card；固定檔案／hash尚須登入核對）。
- 專案固定版本Kotlin API：https://github.com/google-ai-edge/LiteRT-LM/blob/v0.11.0/docs/api/kotlin/getting_started.md （2026-10-06已查）。

操作時核對實際App及本checkout；文件與畫面不符時回報版本差異，不猜按钮座標或另一個App流程。
