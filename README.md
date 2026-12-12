# KeyKey 設定 — Android 版

由原 Windows 版「KeyKey 單模版配置軟體 V1.0.0」移植。原程式是 PyInstaller 打包的 Python + PySide6 程式，
已解包還原 USB 通訊協定，以 Kotlin + Android USB Host API 重寫，不依賴任何第三方函式庫。

## 功能對照

| 原 Windows 版 | Android 版 |
|---|---|
| 按鍵：鍵盤鍵 / 組合鍵 / 多媒體鍵 / 滑鼠 | ✅ |
| 巨集：鍵盤巨集 12 步、滑鼠巨集 7 步、循環次數 / 無限 / 按住循環 | ✅ |
| RGB：按下亮(幸運色1/2/指定色)、小夜燈(彩虹/指定色/呼吸)、關燈 | ✅（顏色改用 HSL 滑桿） |
| 讀取韌體版本 | ✅ |
| 韌體更新（CH55x DFU） | ❌ 請用 Windows 版 |
| 中 / 英切換 | 僅繁體中文 |

## 編譯 APK

**方法 A：GitHub Actions（不用裝 Android Studio）**
1. 在 GitHub 建一個新 repo，把整個資料夾推上去。
2. 到 repo 的 **Actions** 分頁，`Build APK` 會自動執行（約 3–5 分鐘）。
3. 完成後在該次執行頁面下方 **Artifacts** 下載 `KeyKey-Android-apk`，解壓得到 `app-debug.apk`。

**方法 B：Android Studio**
用 Android Studio 開啟此資料夾 → 等 Gradle 同步 → Run 或 Build › Build APK(s)。

## 使用

1. 手機需支援 USB OTG，用 OTG 轉接頭接上 KeyKey。
2. 安裝 APK（需允許「安裝未知來源應用程式」）。
3. 插上 KeyKey 時系統會詢問是否用本 App 開啟並授權 USB，選「確定」。
4. 頂端狀態列顯示「KeyKey 已連接」即可設定；點狀態列可重新連線。

## 通訊協定（還原結果）

- USB VID `0x5262` / PID `0x4B55`，HID interface 1，64-byte report（無 report ID）
- 單鍵：`[01, layer, keyIdx, 01, type, b1, b2, b3, b4]`
  - type 1 鍵盤：b1=modifier bitmask、b2=HID usage
  - type 2 多媒體：b1/b2 = Consumer usage 低/高位元組
  - type 3 滑鼠：b1=按鍵 bitmask、b2=X、b3=Y、b4=滾輪（二補數）
- 鍵盤巨集：`[01, layer, keyIdx, 02, 01, loop, (mod, key, press, delay)×12]`
- 滑鼠巨集：`[01, layer, keyIdx, 02, 03, loop, (btn, x, y, wheel, press, delay)×7]`
  - loop：0–250 次、`FF` 無限、`FE` 按住循環；press/delay 單位 10ms
- RGB：`[02, ledIdx, hueH, hueL, sat, light, mode1, mode2]`（HSL 同 Qt QColor 定義）
- 讀版本：送 `[03, 04]`，回 `[03, 04, major, minor, patch]`

位元組配置已用 `app/src/test/.../ProtocolTest.kt` 對照原程式寫法驗證。
