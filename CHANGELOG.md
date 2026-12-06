# Changelog

本文件記錄 **makmaker78 定制版** 的改動。
基於 [yuetyam/jyutping-android](https://github.com/yuetyam/jyutping-android) **v0.68.0**（`versionCode 74`）。

---

## v0.68.1-makmaker78

`Modified by makmaker78`　|　基於原版 v0.68.0

### ✨ 新增

- **詞庫擴充**：`jyutping.txt` 由 185,711 行擴至 **216,839 行**，新增 31,128 條詞條。
  新增來源：[rime-cantonese](https://github.com/rime/rime-cantonese)（CC BY 4.0）與
  [Unicode Unihan](https://www.unicode.org/Public/UCD/latest/ucd/Unihan.zip) `kCantonese`
  （Unicode Terms of Use）。來源與許可記錄見 `THIRD_PARTY_LEXICON_NOTICES.md`。
  過濾規則：純漢字（含擴展 A/B 區）、長度 ≤10、多字詞音節數 = 字數、與原詞庫去重。
  *莞寶片（東莞／寶安／圍頭）未收錄 —— 無許可允許再分發的公開詞表，不編造讀音。*
- **在線增量熱詞更新**：僅 WiFi、下載校驗哈希、自動去重，無需重裝 APK。
- **退格鍵手勢**（`keyboard/BackspaceGesture.kt`，三處退格鍵統一接入）：
  - 單擊 = 刪一字（**刪前記錄內容，故單擊也可撤銷**）
  - 長按 = 每 90ms 連刪
  - **左滑** ≥12dp 慢速逐字刪（180ms/字）；≥48dp 快速連刪（45ms/字）
  - **右滑** ≥8dp 撤銷一步（**嚴格單步**）；≥40dp 恢復全部
  - **上滑** ≥12dp 清預編輯；≥48dp 清空輸入框（只刪光標前，保留光標後）
  - 拖動中不執行，抬手才結算；左滑／右滑閾值隨設置項 `BackspaceSwipeSensitivity` 縮放
- **候選讀音篩選**（`keyboard/CandidateSyllableFilterBar.kt`）：候選欄「音」按鈕 + 右緣側欄。
  只顯示純粵拼（無聲調數字）；點讀音出該讀音全部聲調；多字編碼按順序逐字加載。
- **獨立換行鍵**（`keyboard/NewLineKey.kt`）：九鍵／26 鍵／三拼主鍵盤均新增，與「回車」互不干擾。
- **九鍵 AA 韻母鍵**（`ninekey/SpecialKey.kt`）：左上角單一大格，輸出粵拼 `aa`。
  按下提交多路徑序列（aa=2,2 / oe=6,3 / eo=3,6）交引擎一起判定（`models/InputPulse.kt` 新增 `Ambiguous`）。
- **九鍵 123 鍵**：短按數字、長按符號；**MNO 右側改為重輸鍵**（`ninekey/NineKeyResetKey.kt`）。
- **撤回棧**（`utilities/InputHistoryStack.kt`）：存文字不存長度，400 條上限。
  一次刪除 = 一條獨立記錄，絕不合併；撤銷只彈棧頂一條。

### 🔧 優化

- **26 鍵／三拼加大按鍵熱區**、收緊內邊距，減少誤觸（`keyboard/KeySpacing.kt`）。
- **預設靜音、預設九鍵**。
- **設置頁改為分類導航**（`keyboard/SettingsScreen.kt`）：首頁分類卡 → 面板內二級頁 → 分組卡片。
- **候選查詢性能**：`Researcher` / `NineKeyResearcher` 的無上限查詢改為 200 行，
  最終候選收斂至 120 條；`InheritedDatabaseHelper` 加 `PRAGMA cache_size = -8192`。
- `JyutpingSyllableTool.kt`：粵拼音節工具。

### 🗑️ 移除

- **反查功能整體移除**（普通話拼音／倉頡／筆畫／拆字）：
  - Service 層 R/V/X/Q 反查觸發全部移除
  - 首頁 4 張反查介紹卡刪除（保留簡拼、筆畫碼表、聲調卡）
  - 三語 + 其餘 17 個語言目錄共 **220 行**無引用反查文案清理乾淨
  - 數據庫 91MB → **42MB**，安裝包體積顯著下降

### 📝 版本標識

- `versionName`：`0.68.0` → **`0.68.1-makmaker78`**（`versionCode` 保持 74，避免觸發數據庫全庫重建）
- 關於頁（App 與輸入法設置頁兩處）顯示版本號 + `Modified by makmaker78` 署名小字
- 關於頁末尾新增**本版改動簡介**卡片

### 🔧 修復（退格手勢「時靈時不靈」四個根因）

1. **方向判定「誰大聽誰」** → 右滑帶一點向下被判成豎直分支。改為 `isRightSwipe` 優先鎖水平
2. **單擊刪除不進棧** → 撤銷沒東西可還。`backspace()` 刪前記錄內容
3. **右滑距離用逐幀累加** → 屏幕邊緣被系統接管時丟幀。改用絕對位置 `change.position.x - downX`
4. **`awaitPointerEvent()` 無超時** → 事件被吞後協程掛死，之後所有手勢失效。右滑與豎直分支均包 `withTimeoutOrNull(3000L)`

### 📄 授權

- 本項目源代碼：**CC0 1.0 Universal**（`COPYING.txt`，原作者授予）
- rime-cantonese 詞庫：**CC BY 4.0** —— 署名義務已於 `THIRD_PARTY_LEXICON_NOTICES.md` 履行
- Unicode Unihan：Unicode Terms of Use —— 記錄於同上文件
- 原作者版權聲明、致謝（README「鳴謝」段）**全部保留**

---

## 原版 v0.68.0 及更早

見 [yuetyam/jyutping-android](https://github.com/yuetyam/jyutping-android) 的發布記錄。
