# Changelog

本文件記錄 **makmaker78 定制版** 的改動。
基於 [yuetyam/jyutping-android](https://github.com/yuetyam/jyutping-android) **v0.68.0**（`versionCode 74`）。

---

## v1.0.4 (versionCode 100)

### 新增

- **十二格音區（4×3）**：同一套分區思路壓進十二格，每格最多三個音素；
  三個單字母的排成一行，含雙字母的格仍上二下一。重碼比九格低，代價是單鍵變小。
- 詞庫補充常用搭配與地名，詞條 295,350 行 / 278,346 去重。

### 調整

- 聲調標註統一在第一個音節的右上角，用上標顯示，各方案一致。
- 九格音區重排：`k t p` 移中下、`n m ng` 到右下，`a aa e i` 移正中、`z c s` 到左中。
- 十二格音區 `p t k` 排成一行，鍵頂標 1–9 聲。

### 修復

- 連續按鍵被拼成生造詞（`gaang sei dim` 拼出「更四點」）。
- 生僻字被拉去拼接，出現「覬系」這類組合。
- 深色模式下彈出鍵盤時先閃一層灰。

### 移除

- 十五格音區。

---

## v1.0.3 (versionCode 91)

### 新增

- **「音區」鍵盤（實驗性）**：按「聲母 / 元音 / 韻尾」重新排格的
  **大九鍵音區**（3×3），格位圖見 `docs/images/`。
  - 落點偏向只加權排序，不剔除候選；正中落點完全不加分。
  - 長按九格依次定 1–9 聲，短按照舊送音素；7/8/9 聲只匹配帶塞音韻尾的入聲字。
  - 聲母格去掉與韻尾重複的 `m p n t k ng`，每格最多三個音素；這六個音統一由韻尾格提供。

### 修復

- 九鍵長按聲調補齊 7/8/9 聲：PQRS / TUV / WXYZ 三鍵可以定入聲，候選按「同調值 + 塞音韻尾」篩選。
- 九格音區長按聲調不再跳到別的音節，也不再因聲調不符而清空候選。
- 佈局選擇頁長名稱不再被自動折行劈成「大九鍵音區（實驗 / 性）」，括號部分獨立成行並置中。

## v1.0.2 (versionCode 90)

### 修复

- 修正熄屏唤醒瞬间键盘配色短暂跳变，主题在首帧即正确加载。
- 读音列表与候选池改为同源，切换读音不再出现空白或「暂无候选」，输入结果更稳定。
- 侧栏读音只保留词库中确有候选字的读音。
- 点选侧栏读音时增加清晰的选中高亮。

## v0.68.1-makmaker78

`Modified by makmaker78`　|　基於原版 v0.68.0

### ✨ 新增

- **詞庫擴充**：`jyutping.txt` 由 185,711 行擴至 **216,839 行**，新增 31,128 條詞條。
  新增來源：[rime-cantonese](https://github.com/rime/rime-cantonese)（CC BY 4.0）與
  [Unicode Unihan](https://www.unicode.org/Public/UCD/latest/ucd/Unihan.zip) `kCantonese`
  （Unicode Terms of Use）。來源與許可記錄見 `THIRD_PARTY_LEXICON_NOTICES.md`。
  過濾規則：純漢字（含擴展 A/B 區）、長度 ≤10、多字詞音節數 = 字數、與原詞庫去重。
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
- **聲調快捷輸入**（`ninekey/NineKeyInputKey.kt`、`ninekey/SpecialKey.kt`）：
  **短按正常輸入字母；長按（≥180ms）這六個鍵為當前音節綁定聲調**，
  與候選讀音篩選並行生效、互不干擾。
  - 映射：AA=1、ABC=2、DEF=3、GHI=4、JKL=5、MNO=6；
    PQRS / TUV / WXYZ 不參與，常用鍵不被搶走。
  - 按下即輸入（短按零延遲，與原版手感一致）；長按成立時先撤回剛寫入的字母，
    不留多餘字母。緩衝區為空（還沒打拼音）時長按不生效。
  - **聲調數字可見**：長按後預編輯文字顯示 `dim4`，候選註釋本來就是帶數字的
    Full 讀音（`dim4`），兩處看到的是同一個阿拉伯數字。
  - **改聲調 = 直接替換**：`dim1` 改綁 2 得到 `dim2`，不會追加成 `dim12`／「一二」；
    取消綁定後數字消失、回到 `dim`。
  - **連續輸入**：選字上屏後聲調綁定清空，第一個字的讀音固定不再改變；
    第二個字正常輸入並可重新長按添加自己的聲調。
  - 聲調只作用於當前音節，**只重排不刪除**，取消綁定可完整還原候選列表。
  - 設置裡一個獨立開關，關閉後六個鍵完全恢復原版字母輸入。

### 🔧 優化

- **候選欄加高、字不擠，但字號維持原版**：`PresetConstant.ToolBarHeight` 56 → **72dp**，
  `CandidateView` 水平留白 8/10 → **16/18dp**（字與字之間有呼吸感、更好點）；
  候選字 **20dp**、註釋 **12dp**、數字標籤 **10dp** 全部與原版一致。
  （曾試放大到 26/14/11dp，因字號過於搶眼已全數回退。）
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

### 🐛 修復（九鍵按鍵「按下去彈不回來」）

上一版聲調功能重寫了九鍵字母鍵的手勢狀態機，把「等待長按」和「等待抬手」寫成兩段獨立的事件循環：
第一段在 `awaitPointerEvent()` 裡**已經把 up 事件消費掉**並返回 false，第二段又去等一次 up——
up 事件不會重播，於是協程永久掛起，`awaitEachGesture` 的 block 永不返回，
`isPressing` 卡在 `true`，症狀就是「按鍵按下去像粘住，要再按一下才能繼續打下一個字」。

1. 改為**單一事件循環**，up 事件只被消費一次；判定抬起／長按／滑動在同一個循環裡完成
2. 長按成立後用 `drainPointerUp()` 把抬手事件收乾淨，block 一定返回
3. `isPressing` 放進 `finally` 復位，任何路徑都不會卡住
4. 聲調欄模式下按鍵邏輯**完全沿用原版 `detectTapGestures`**（按下即輸入），零行為改變
5. 回歸腳本 `tools/test_key_gesture.py` 會**復現舊版死鎖**並驗證新版 20 項行為全部正確

### 📄 授權

- 本項目源代碼：**CC0 1.0 Universal**（`COPYING.txt`，原作者授予）
- rime-cantonese 詞庫：**CC BY 4.0** —— 署名義務已於 `THIRD_PARTY_LEXICON_NOTICES.md` 履行
- Unicode Unihan：Unicode Terms of Use —— 記錄於同上文件
- 原作者版權聲明、致謝（README「鳴謝」段）**全部保留**

---

## 原版 v0.68.0 及更早

見 [yuetyam/jyutping-android](https://github.com/yuetyam/jyutping-android) 的發布記錄。
