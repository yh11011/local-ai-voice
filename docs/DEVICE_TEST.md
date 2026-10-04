# 小米 15 實機驗收

## 此階段驗收範圍

目前 APK 僅驗證 `Gboard → Local AI Voice → 測試文字 → Gboard/系統選單`。
尚未提供錄音或本機模型，不可將此版當作完整語音 MVP。

依 AGENTS.md，完成此流程的實機驗收後才開始 M2 錄音及 M3 本機模型實驗。
完整 MVP 將提供手動模型匯入、Raw/Smart 繁中模式、推論量測、結果確認及 session 安全取消。

## 安裝

使用 Android Studio 的 Android SDK Platform-Tools，或系統提供的 adb。
USB：啟用開發人員選項及 USB 偵錯、接線並在手機接受本機授權。
無線：手機與執行 adb 的主機必須能直接連線；配對連接埠和偵錯連接埠可能不同。

```bash
adb pair PHONE_IP:PAIRING_PORT
# 依提示輸入手機上當次配對碼，不把配對碼寫入 Git。
adb connect PHONE_IP:DEBUG_PORT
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

- 目標裝置：使用者指定小米 15；Android/HyperOS 版本及 RAM 待手機連線確認。
- 2026-10-04：開發環境 adb 已安裝；`adb devices -l` 沒有連線裝置，USB 只有虛擬機裝置。
- 本機建置：Debug APK 成功（約 3.4 MB），v2 簽章驗證通過；Lint 0 錯誤、4 警告。單元測試任務 NO-SOURCE，尚無案例。
- 安裝／啟用／切換／輸入／返回：尚未實機驗證，M1.2 保持未完成。
- 錄音、辨識品質及延遲：尚未實作或驗證。
