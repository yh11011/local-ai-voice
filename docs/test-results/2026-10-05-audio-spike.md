# Audio spike 實機測試 — 2026-10-05

依據：`docs/AUDIO_SPIKE_TEST.md`。受測版本 `0.2.0` / versionCode `2`，Git commit `add26900005c055c31c4eb184b32d9b279b9a554`。本機原工作目錄乾淨，以 `git pull --ff-only origin main` 更新。此次沒有修改 APP 程式。

## 環境與建置

- 裝置：Xiaomi 15（24129PN74G）、Android 16、HyperOS `OS3.0.303.0.WOCTWXM`、arm64-v8a。
- RAM：系統 MemTotal `11,388,380 kB`（約 12 GB 規格）；測試末尾 MemAvailable `3,742,436 kB`。不是推論記憶體峰值。
- 電腦：Windows、JDK 17、Gradle Wrapper 8.9、Android SDK 35。
- 命令：`gradlew.bat :app:assembleDebug :app:testDebugUnitTest :app:lintDebug --console=plain`；成功，51 個工作實際執行，耗時 3 分 3 秒。
- JVM：WavDecoder 7 項、WavEncoder 5 項，共 12 項通過，0 失敗。
- Lint：0 errors、9 warnings。與前次文件的 8 項警告不同，以本次保存的報告為準。
- APK：57,574,134 bytes；SHA256 `8947B0F70C26DCAC96E107E1E2E22136331713EBF0F3D57C4F29A47B06B4325D`；apksigner v2 驗證通過。
- 首次 USB 安裝遭 HyperOS 回報 `INSTALL_FAILED_USER_RESTRICTED`。使用者允許後重試成功；沒有卸載任何 APP。

## 已執行的實機測試

| 項目 | 結果 | 證據／數值 |
| --- | --- | --- |
| 啟動與測試頁入口 | 通過 | 主畫面可進入錄音與本機 AI 測試 |
| 缺少模型時的操作限制 | 通過 | 私有 models 目錄無模型；載入／釋放／辨識保持停用 |
| 合法 WAV 匯入 | 通過 | 合成 5 秒 16 kHz mono PCM16 音檔；5000 ms、160000 PCM bytes |
| 不支援格式 | 通過 | 8 kHz WAV 拒絕，顯示音檔格式錯誤；不留下可辨識音訊 |
| 截斷 WAV | 通過 | 60 bytes 截斷檔拒絕，顯示 IllegalArgumentException 類別，不顯示私有內容 |
| 系統麥克風權限拒絕 | 通過 | 實際按 Don't allow；沒有開始錄音，仍可操作／使用音檔 |
| 永久拒絕狀態 | 通過（模擬權限旗標） | 以 adb revoke + user-fixed 模擬；畫面引導 App 設定，重試不開始錄音。不是兩次手動拒絕完整流程 |
| 麥克風授權與錄音停止 | 通過 | 使用者準備好後授權錄音；10320 ms、330240 PCM bytes |
| WAV 匯出與重新匯入 | 通過 | 330284 bytes，1 channel、16000 Hz、16 bits、165120 frames，重新匯入顯示同樣 10320 ms |
| 收音非零 | 通過 | 163406 個非零樣本；RMS 315.93、峰值 5152。這只證明非靜音，不證明內容辨識品質 |
| 取消錄音 | 通過 | 音訊與結果清空，匯出停用，可再次錄音 |
| 快速停止 | 可恢復 | 尚未取得樣本時顯示空音訊／錄音失敗；接著可正常重新錄音，無崩潰 |
| 30 秒自動停止 | 通過 | 29960 ms、958720 PCM bytes；停止按鈕停用、開始與匯出恢復 |
| 切到背景 | 通過 | 錄音中回到桌面，再回測試頁；錄音取消，沒有過期結果，可再次使用 |
| 此 APP 的 AndroidRuntime 錯誤 | 未發現 | 僅按 APP PID 收集 AndroidRuntime；不是全面 native crash／效能證明 |

測試錄音只在明確執行匯出後保存。手機檔案位於 `Download/LocalAIVoiceTest-20261005/local-ai-voice-test.wav`；電腦副本在忽略的 `.wav` 測試資產內。沒有上傳或提交音訊、模型或口述內容。

永久拒絕測試後，已清除測試新增的 user-fixed，恢復 RECORD_AUDIO 已授權，旗標為 USER_SET 與系統敏感權限旗標。沒有切換日常預設鍵盤，沒有更改飛航模式。

## 尚未完成：模型依賴的 A／B／C 驗收

目前 APP 未匯入 `gemma-3n-E2B-it-int4.litertlm`，尚待使用者提供已接受 Gemma 授權後下載的模型路徑。因此以下全部保持待驗證：

- GPU 初始化、初始化錯誤代碼與 CPU 回退。
- 已知人聲 WAV 的 Raw／Smart 結果、繁中品質、否定／數字保留、是否錯誤回答或摘要。
- 同一音檔多輪測試與 Engine 重用。
- 準備模型後的飛航模式辨識。
- 推論／初始化取消、旋轉與模型釋放／重載。
- 模型初始化、前處理、首次文字、推論、總處理時間及結果時 PSS。

第一段錄音已保存為固定人聲 fixture，可在模型備妥後使用；不能把此次錄音成功當成模型辨識成功。完整音訊 spike 驗收尚未通過，IME 的實機輸入／返回驗收亦未執行。

## 本機證據

完整建置、安裝、格式與裝置 UI 證據位於 `test-reports/2026-10-05/`：`build.log`、`unit-results/`、`lint.txt`、`apk-signature.log`、`install-retry.log`、`recording-metadata.json`、各項 `*-ui.xml`。口述音訊與產物不應加入 Git。
