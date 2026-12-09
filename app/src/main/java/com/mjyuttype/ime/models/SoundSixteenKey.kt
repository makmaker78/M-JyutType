package com.mjyuttype.ime.models

/**
 * 音區十五鍵（4 + 4 + 4 + 3，第 6 套方案）——格位定義與對外門面。
 *
 * 與 [SoundNineKey] 共用 [SoundGrid] 引擎：同樣的格位→音節枚舉、同樣的四因子排序、
 * 同樣的點擊位置加權、同樣的長詞索引，只是把音素攤到 15 個更大的鍵面上。
 *
 * ## 名字與類名不一致，是有意的
 *
 * 這套方案最初是 4×4 十六格，右下角留了一格「#+=」。後來拿掉符號鍵，
 * 第 4 行只剩 3 格，改成**三格平均鋪滿整行**（每格寬 1/3，比上三行寬一半），
 * 於是變成 15 格。**對外名稱已改為「音區十五鍵」**；
 * 類名 `SoundSixteenKey` 與 `identifier = 6` 保留不動——
 * 那兩個是已存進使用者設定的持久化值，改了就等於把人家選好的佈局清掉。
 * 符號頁仍有入口：長按左欄的 123 鍵。
 *
 * ## 預設排布
 *
 * ```
 * b p      ｜ m f     ｜ d t     ｜ n l      ← 第 1 行：聲母區
 * g h      ｜ k ng    ｜ z c     ｜ s j      ← 第 2 行：軟齶／噝音
 * a aa     ｜ e eu i  ｜ o oe    ｜ u yu     ← 第 3 行：元音區
 * w gw kw  ｜  m n ng ｜  p t k            ← 第 4 行：三格鋪滿（半元音／韻尾）
 * ```
 *
 * ## 與設計稿的兩處必要補充（皆為「否則打不出來」的硬缺口）
 *
 * 1. **`i` 併入 `e eu` 鍵**：設計稿的元音四格是 `a aa｜e eu｜o oe｜u yu`，
 *    全部音素裡沒有任何 `i`。而 `i` 是粵拼最常用的韻母之一 —— 你（nei）、
 *    係（hai）、食（sik）、星（sing）都靠它，缺了 `i` 這些字全部打不出來。
 *    放在 `e eu` 是因為三者都是**前元音**（i 前高、e 前中、eu 圓唇前），同區最自然。
 * 2. **`ng` 併入 `k` 鍵**：[設計稿] 的 `k(聲母)` 只有一個音素，而 `ng` 作為**聲母**
 *    （我 ngo、牙 ngaa、牛 ngau、外 ngoi）在整張圖裡沒有專屬格位。
 *    雖然「鼻韻尾」鍵裡有 `ng`，但那就變成「聲母 ng 只能借韻尾鍵打」，
 *    與「聲母／韻尾必須分得開、程式不自動判定」的原則衝突。
 *    因此 `k` 與 `ng` 同格（兩者都是軟齶音，九鍵裡本來就同屬 `g k h ng` 一組）。
 *
 * ## 聲調
 *
 * 本方案**沒有聲調交互**：不保留 1–6 數字聲調映射，也不沿用 1.0.2 的長按調聲調。
 * 長按在十六鍵上是「無效果」，短按照舊輸入音素。聲調交互另行設計。
 */
object SoundSixteenKey {

        /**
         * 十五個格位，順序即鍵盤視覺順序（4 + 4 + 4 + 3）。
         * 已經沒有「空清單」格；符號頁改由長按左欄 123 鍵進入。
         */
        val cells: List<List<String>> = listOf(
                listOf("b", "p"),               // 0  第 1 行 1：雙唇塞音
                listOf("m", "f"),               // 1  第 1 行 2：鼻音／唇齒擦音
                listOf("d", "t"),               // 2  第 1 行 3：舌尖塞音
                listOf("n", "l"),               // 3  第 1 行 4：舌尖鼻音／邊音
                listOf("g", "h"),               // 4  第 2 行 1：軟齶塞音／聲門擦音
                listOf("k", "ng"),              // 5  第 2 行 2：軟齶聲母（ng 可作聲母）
                listOf("z", "c"),               // 6  第 2 行 3：齒齦塞擦音
                listOf("s", "j"),               // 7  第 2 行 4：噝音／半元音
                listOf("a", "aa"),              // 8  第 3 行 1：低元音
                listOf("e", "eu", "i"),         // 9  第 3 行 2：前元音（含 i）
                listOf("o", "oe"),              // 10 第 3 行 3：圓唇後／前中元音
                listOf("u", "yu"),              // 11 第 3 行 4：圓唇高元音
                listOf("w", "gw", "kw"),        // 12 第 4 行 1：半元音與圓唇化聲母
                listOf("m", "n", "ng"),         // 13 第 4 行 2：鼻韻尾
                listOf("p", "t", "k")           // 14 第 4 行 3：入聲塞尾
        )

        /** 每行格數：前三行 4 格，最後一行 3 格（沒有符號鍵）。 */
        val rowCells: List<Int> = listOf(4, 4, 4, 3)

        /** 本方案專屬的引擎實例。 */
        /**
         * 十五鍵的格內排版是「一行排開」：格子寬，2～3 個音素並排最好認，
         * 也不會出現第三個字母落單在下一行的情況。落點座標隨之改為 -0.667 / 0 / 0.667。
         */
        val grid: SoundGrid by lazy { SoundGrid(cells = cells, inlineThreeTokens = true) }

        /** 這一格是不是音素格（符號鍵不是）。 */
        fun isLetterCell(cellIndex: Int): Boolean = cells.getOrNull(cellIndex)?.isNotEmpty() == true

        fun tokensOf(cellIndex: Int): List<String> = cells[cellIndex]

        /**
         * 候選生成。十六鍵沒有聲調，因此 [toneBindings] 固定為空、嚴格校驗不參與。
         */
        fun suggest(
                taps: List<GridTap>,
                memory: Map<String, Long> = emptyMap(),
                limit: Int = CANDIDATE_LIMIT
        ): SoundSuggestion = grid.suggest(
                taps = taps,
                toneBindings = emptyMap(),
                strictTone = false,
                memory = memory,
                limit = limit
        )

        fun preview(taps: List<GridTap>, syllableCount: Int, topRomanization: String? = null): String =
                grid.preview(taps = taps, syllableCount = syllableCount, toneBindings = emptyMap(), topRomanization = topRomanization)

        /** 某一讀音的全部單字（左欄讀音篩選用）。 */
        fun characters(syllable: String, limit: Int = 800): List<Lexicon> = grid.characters(syllable = syllable, limit = limit)

        fun legalSyllableCount(): Int = grid.legalSyllableCount()

        fun legalSyllables(): Set<String> = grid.legalSyllables()

        const val CANDIDATE_LIMIT: Int = 320
}
