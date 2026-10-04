# 小米 15 實機驗收

## 此階段驗收範圍

本文件驗證 `Gboard → Local AI Voice → 測試文字 → Gboard/系統選單`。
0.2.0 另提供獨立錄音／LiteRT-LM 測試頁，請依 [音訊測試指引](AUDIO_SPIKE_TEST.md) 操作；此版仍不是完整語音 IME。

依使用者本次明確要求，M1 實機驗收等待回報期間，先準備獨立錄音與直接 LiteRT-LM 音訊測試；M1.2 保持未完成。語音結果尚未接入 IME，也不宣稱模型品質及效能已驗證。

## 測試分工

VPS 負責開發、建置檢查及推送 GitHub；使用者在自己的電腦下載／編譯、連接小米 15 並執行實機測試。VPS 不需要也不等待 adb 連線。

實機結果由使用者回報，再依結果更新 M1.2 與開始後續開發；沒有回報前不宣稱實機驗收通過。

## 在自己的電腦取得 APK

- 自行編譯：clone／pull GitHub 的 `main` 分支，用 Android Studio 開啟專案，依 README 的 JDK／SDK 需求編譯。
- 直接下載：GitHub → Actions → 成功的 Android Debug APK 執行紀錄 → Artifacts → `local-ai-voice-debug`，解壓取得 `app-debug.apk`。

## 在自己的電腦安裝

使用 Android Studio 的 Android SDK Platform-Tools，或系統提供的 adb。
啟用手機的開發人員選項及 USB 偵錯，以 USB 連接自己的電腦，並在手機接受該電腦授權。

```bash
adb devices -l
adb -s DEVICE_SERIAL install -r app/build/outputs/apk/debug/app-debug.apk
adb -s DEVICE_SERIAL shell am start -n dev.nex11.localaivoice/.MainActivity
```

如果從 GitHub Actions 下載，解壓 `local-ai-voice-debug` artifact 後使用其 `app-debug.apk` 路徑。
若其他來源的 Debug 簽章與已安裝版本不同，Android 會拒絕更新；先確認再手動移除舊測試版（移除會清除該 App 資料）。

## 驗收步驟

1. 開啟 App，確認初始顯示未啟用狀態（全新安裝時）。
2. 按「啟用 Local AI Voice」，在系統設定啟用，再返回 App；確認狀態更新。
3. 點 App 內測試欄位，先選 Gboard。也可使用筆記 App 的普通文字欄位。
4. 使用系統鍵盤切換入口或 App 的「選擇輸入法」，選 Local AI Voice。它可能在系統語音輸入選單中顯示；記錄小米實際操作位置。
5. 按「輸入測試文字」，確認 `Local AI Voice 測試成功` 出現在原欄位，沒有寫入其他欄位。
6. 按「返回原鍵盤」，確認是否直接回到 Gboard。若顯示系統輸入法選單，選 Gboard 並記錄 fallback。
7. 在訊息、瀏覽器、筆記及聊天 App 的文字欄位重複測試；再測橫向畫面及返回 App。
8. 切到密碼欄位，確認測試輸入停用且仍能返回原鍵盤。

不要從 Gboard 麥克風按鈕推測第三方 IME 可啟動；此版採明確切換輸入法。

## 裝置診斷（不包含口述或編輯器內容）

```bash
adb -s DEVICE_SERIAL shell getprop ro.product.model
adb -s DEVICE_SERIAL shell getprop ro.build.version.release
adb -s DEVICE_SERIAL shell getprop ro.build.version.sdk
adb -s DEVICE_SERIAL shell settings get secure default_input_method
adb -s DEVICE_SERIAL shell ime list -s
```

## 實際結果

- 目標裝置：使用者指定小米 15；Android/HyperOS 版本及 RAM 待使用者回報。
- 2026-10-04：確認 VPS 不連接手機；實機測試在使用者自己的電腦進行。GitHub Actions 已成功建置並上傳 APK。
- 本機建置：Debug APK 成功（約 3.4 MB），v2 簽章驗證通過；Lint 0 錯誤、4 警告。單元測試任務 NO-SOURCE，尚無案例。
- 安裝／啟用／切換／輸入／返回：尚未實機驗證，M1.2 保持未完成。
- 0.2.0：錄音與本機推論測試入口已實作；實際收音、模型辨識品質及延遲待使用者實機驗證。
