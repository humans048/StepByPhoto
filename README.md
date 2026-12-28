# 一步一圖 · Android 1.2

以「洗手」和「餅乾包裝」示範圖像輔助的生活及工作練習。內建照片與國語語音都在 APK 裡，可離線操作。

## 課堂展示

1. 選「洗手」或「餅乾包裝」。
2. 按「重播說明」，示範照片、短句和語音。按「完成這一步」進到下一步。
3. 按「我需要幫忙」，畫面提示找身邊的工作人員，並記下求助步驟與次數。
4. 完成後按「查看練習紀錄」，或從首頁進入「教材管理與紀錄」。
5. 在教材管理中可建立或編輯任務，設定 3 到 6 步、相機拍照或選入照片、匯入語音檔、調整順序，再儲存返回首頁練習。

練習紀錄只代表使用者在 App 中按了哪些操作。示範教材適合課堂展示，正式使用前由現場人員確認照片、步驟與指示。新增或改寫步驟可匯入對應的本機音檔。求助畫面提供現場提示。

## 相機輔助

在任務頁按「開啟相機輔助」，先閱讀使用說明，再決定是否同意。首次同意後，Android 會另外詢問相機權限。相機開啟後可切換前後鏡頭或隨時關閉。離開練習畫面或把 App 切到背景時，相機會停止。

CameraX 在裝置上提供即時預覽，MediaPipe Hand Landmarker 分析手部位置。畫面持續約 3.5 秒看不到手，App 會詢問要不要重播。洗手的「搓洗」步驟會觀察雙手距離與相對移動，雙手靠近但持續約 5.5 秒沒有看到來回動作時，也會提醒。按「完成這一步」時，若相機還沒看清楚，會讓使用者選擇重播或自行確認。相機只能觀察手部，洗手或包裝是否正確仍由使用者與教保員確認。

## 測試方式

在 Android 模擬器中，選餅乾包裝，第二步按求助後回到練習。完成四步後，紀錄應顯示第二步求助一次。相機測試可選洗手第三步，讓雙手離開畫面，確認是否出現重播提示。若不開相機，仍可完成整個任務。

相機輔助不錄影、不錄音、不保存分析畫面。教材管理的「拍照」是另行觸發的功能，拍下的照片會存在本機供教材使用。

## Android Studio

開啟本資料夾的專案根目錄。使用 Android SDK 36、Gradle JDK 17 或 21，選一台 Android 7.0 或更新的裝置後按 Run。第一次 Gradle 同步需要下載套件。

Windows 也可在專案根目錄執行 `gradlew.bat :app:assembleDebug`。APK 會產生在 `app/build/outputs/apk/debug/app-debug.apk`。

專案採 Kotlin、Jetpack Compose、ViewModel、Repository 和 Room。Room 儲存教材與練習紀錄，選入的相片及語音複製到本機 App 檔案區。資料只存在目前裝置。

## 素材

- `app/src/main/res/drawable-nodpi/` 的八張步驟照片取自同一張內建圖片工具生成的情境素材，並分格擷取。Logo 沿用原提案的概念圖。
- `app/src/main/res/raw/` 的八段示範語音以 Windows Microsoft Hanhan 國語語音產生。
- `app/src/main/assets/hand_landmarker.task` 使用 Google MediaPipe 的 [Hand Landmarker 模型](https://storage.googleapis.com/mediapipe-models/hand_landmarker/hand_landmarker/float16/1/hand_landmarker.task)，在手機端執行。
- 照片提示詞：Generate a 4 × 2 contact sheet of realistic adult task-training photos with no text. Top row: wet hands under tap, dispense soap, rub soapy hands, dry hands. Bottom row: open a clear cookie bag, insert a cookie, seal the bag, place it in a light green tray. Use clean indoor settings and exclude faces.
