# 慢漫 (ManMan) v2.5.6 (v6) Android 完整獨立專案

本壓縮檔包含**完整的 Android 專案原始碼、7 款風景插畫圖檔、美化步數小工具、4×2 滿版習慣打卡小工具、Gradle 設定與 GitHub Actions 自動打包腳本**，無需依賴任何舊檔案，可直接開啟全新專案建置 APK。

## 方式一：開全新的 GitHub 儲存庫自動打包 APK（推薦）

### 若使用 GitHub Desktop 或 Git 指令（最簡單，一次全上傳）
1. 在 GitHub 建立一個全新空白儲存庫（例如 `manman-v2.5.6`）。
2. 解壓縮本 ZIP 檔，將資料夾內**所有檔案（含 `.github`）**推送至該儲存庫。
3. 切到 GitHub 的 **Actions** 分頁，等待綠勾完成後，於頁面最底部 **Artifacts** 下載 `ManMan-v2.5.6-v6-debug-apk`。

### 若使用 GitHub 網頁「Upload files」
> GitHub 網頁拖曳上傳會擋住 `.` 開頭的隱藏資料夾，請分兩步完成：
1. 建立全新空白儲存庫後，點 **uploading an existing file**，拖曳上傳解壓縮後的：
   - `app` 資料夾
   - `gradle` 資料夾
   - `build.gradle.kts`
   - `settings.gradle.kts`
   - `gradle.properties`
   - `README.md`、`VERSION.md`
   點 **Commit changes** 提交。
2. 接著點 **Add file → Create new file**，在檔名欄位輸入 `.github/workflows/build.yml`，並貼上壓縮檔內 `.github/workflows/build.yml` 的完整內容後點 **Commit changes**，GitHub Actions 便會自動開始編譯 APK。

## 方式二：使用 Android Studio 本機開啟
1. 解壓縮本 ZIP 檔至不含中文字元的路徑（例如 `C:\Projects\manman-v6`）。
2. 開啟 Android Studio → **Open** 選擇該資料夾。
3. 等待 Gradle 8.5（JDK 17）同步完成後，即可點選 **Build → Build APK(s)**。

## 安裝後如何新增桌面小工具
長按手機桌面空白處 → 點選「小工具 (Widgets)」→ 找到 **慢漫**：
- **慢漫 · 今日步數**：美化版純步數卡片（顯示今日步數、目標進度條與達成徽章）。
- **慢漫 · 習慣打卡 (4×2)**：4×2 滿版風景插畫／相簿底圖打卡卡片，左下為 `✓ 完成`、右下為 `🌱 微完成`，右上角支援 `✎` 10 字備註打卡與 `⇄` 切換習慣，可加入多組不同習慣小工具。
