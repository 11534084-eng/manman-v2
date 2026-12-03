# 慢漫 (ManMan) 版本紀錄

- **版本號**：v2.5.8 (Build r8 / versionCode 28)
- **套件名稱 (Namespace / ApplicationId)**：`com.manman.app`
- **打包性質**：完整獨立專案包（可直接於全新 GitHub 儲存庫或 Android Studio 建置執行）
- **支援環境**：Android 7.0+ (minSdk 24 / targetSdk 34 / compileSdk 34)、JDK 17、Gradle 8.5

## v8 (v2.5.8) 修正與升級項目
1. **PDF 匯出熱力圖邏輯修正 (`index.html`)**：
   - 僅勾選「👟 每日步數」（或未勾選任何習慣）時，**不再產生空白熱力圖**，只輸出每日步數統計表。
   - 每勾選一個習慣，各自產生一張**獨立熱力圖卡片**並明確標註習慣名稱與打卡次數（例如同時勾選「喝一杯溫水」與「伸展五分鐘」，下方會分別呈現兩張標示為「喝一杯溫水」與「伸展五分鐘」的 90 日熱力圖），並設定 `break-inside: avoid` 防止跨頁切斷。
2. **桌面今日步數小工具縮小為 2×1 (`StepWidgetProvider` / `widget_steps.xml` / `step_widget_info.xml`)**：
   - 由原本 `3×2` 精簡為緊湊型 `2×1`（`targetCellWidth="2"`, `targetCellHeight="1"`, `minWidth="110dp"`, `minHeight="40dp"`），消除多餘上下留白，完整顯示今日步數、百分比徽章與進度條。
3. **Pro 會員相簿上傳與 App 內部永久儲存修正 (`MainActivity.kt` / `HabitPrefs.kt` / `index.html`)**：
   - 新增原生選圖橋接 `AndroidBridge.pickHabitPhoto()`，直接透過系統相簿選擇器 (`OpenDocument` + 讀取權限) 讀取圖片並壓縮為 720px JPEG，永久儲存在 App 專屬內部空間 `filesDir/habit_photos/`，徹底解決 WebView `<input type="file">` 無法選圖與 `localStorage` 容量上限問題。
   - 重開 App 會自動從 `filesDir/habit_photos/` 載回所有已儲存相簿底圖，並同步顯示於習慣卡片、圖片庫與 4×2 桌面打卡小工具。

## 歷史修訂紀錄
- **r8 (v2.5.8)**：修正 PDF 匯出（僅選步數不顯示熱力圖、多習慣各自獨立標註熱力圖）、桌面步數小工具縮小為 2×1、Pro 相簿上傳改用原生選圖並永久儲存於 App 內部空間。
- **r7 (v2.5.6)**：修正 `HabitPrefs.kt` Regex 字串不合法跳脫字元導致的編譯錯誤。
- **r6 (v2.5.6)**：7 款風景插畫圖片化、相簿底圖庫、補回 4×2 滿版插畫習慣打卡小工具。
- **r5 (v2.5.0)**：恢復並升級可勾選 A4 PDF 報表匯出功能、新增足跡清單長按刪除誤打卡紀錄。
