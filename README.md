# 慢漫 v2（Android 專案原始碼）

本壓縮檔已整合您在網頁版預覽確認的所有功能，並內建 **GitHub Actions 一鍵雲端編譯 APK** 設定檔，免安裝 Android Studio 即可自動產出可安裝的 `.apk`。

## 產出 APK 方法一：免裝軟體（GitHub Actions 雲端自動打包）
1. 登入 GitHub 建立一個新的 Repository（公開或私人皆可）。
2. 解壓縮本 `.zip` 後，將裡面的所有檔案（**務必包含隱藏資料夾 `.github`**）上傳並推播至 `main` 分支。
3. 點擊 GitHub 頁面上方的 **Actions** 分頁 → 進入 **Build ManMan v2 APK**。
4. 等待約 2～3 分鐘顯示綠色勾勾後，於頁面最下方 **Artifacts** 點擊下載 **`manman-v2-apk`**，解壓即可取得 `app-debug.apk` 安裝至手機。

## 產出 APK 方法二：使用 Android Studio 本機打包
1. 解壓縮本 `.zip` 並在 Android Studio 選擇 **Open** 開啟專案資料夾。
2. 等待 Gradle 同步完成後，點選 **Build → Build Bundle(s) / APK(s) → Build APK(s)**。
3. 完成後於 `app/build/outputs/apk/debug/app-debug.apk` 取得安裝檔。
