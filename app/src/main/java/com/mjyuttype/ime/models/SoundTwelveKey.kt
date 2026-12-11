package com.mjyuttype.ime.models

/**
 * 音區十二鍵（3 行 4 列，第 7 套方案，實驗性）——格位定義與對外門面。
 *
 * 與 [SoundNineKey] / [SoundSixteenKey] 共用 [SoundGrid] 引擎：同樣的格位→音節枚舉、
 * 同樣的四因子排序、同樣的格內位置加權。差別只在格位表與鍵面排布。
 *
 * ```
 * b f   ｜ d l   ｜ g h     ｜ w gw kw   ← 第 1 行：聲母／半元音
 * a aa  ｜ e i   ｜ eo oe o ｜ u yu      ← 第 2 行：元音區
 * z c   ｜ s j   ｜ m n ng  ｜ p t k     ← 第 3 行：噝音／鼻韻尾／入聲塞尾
 * ```
 *
 * `m n ng` 與 `p t k` 既作聲母也作韻尾：引擎不按鍵位判定，而是把兩條路徑的
 * 音素都放進候選池，由音節枚舉依「是否位於音節開頭」決定能否成音節。
 * 因此同一格在音節開頭取到聲母、在元音之後取到韻尾，無需額外開關。
 *
 * 本方案沿用九鍵的按鍵內位置加權（四角／inline 由版面決定），
 * 但**沒有聲調交互**：長按無效果，短按照舊輸入音素。
 */
object SoundTwelveKey {

        /** 十二個格位，順序即鍵盤視覺順序（3 行 × 4 列），嚴格按設計稿。 */
        val cells: List<List<String>> = listOf(
                listOf("b", "f"),               // 0  第 1 行 1：雙唇塞音／唇齒擦音
                listOf("d", "l"),               // 1  第 1 行 2：舌尖塞音／邊音
                listOf("g", "h"),               // 2  第 1 行 3：軟齶塞音／聲門擦音
                listOf("w", "gw", "kw"),        // 3  第 1 行 4：半元音與圓唇化聲母
                listOf("a", "aa"),              // 4  第 2 行 1：低元音
                listOf("e", "i"),               // 5  第 2 行 2：前元音
                listOf("eo", "oe", "o"),        // 6  第 2 行 3：圓唇元音
                listOf("u", "yu"),              // 7  第 2 行 4：圓唇高元音
                listOf("z", "c"),               // 8  第 3 行 1：齒齦塞擦音
                listOf("s", "j"),               // 9  第 3 行 2：噝音／硬腭半元音
                listOf("m", "n", "ng"),         // 10 第 3 行 3：鼻音（聲母／韻尾皆可用）
                listOf("p", "t", "k")           // 11 第 3 行 4：塞音（聲母／入聲塞尾皆可用）
        )

        const val columns: Int = 4
        const val rows: Int = 3

        /**
         * 12 鍵格內音素一律單行排開（需求：不換行分段），與十五鍵同一套 inline 排版，
         * 落點座標隨之改為 -0.667 / 0 / 0.667。
         */
        val grid: SoundGrid by lazy { SoundGrid(cells = cells, inlineThreeTokens = true) }

        fun isLetterCell(cellIndex: Int): Boolean = cells.getOrNull(cellIndex)?.isNotEmpty() == true

        fun tokensOf(cellIndex: Int): List<String> = cells[cellIndex]

        /** 12 鍵沒有聲調交互，綁定一律為空。 */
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

        fun characters(syllable: String, limit: Int = 800): List<Lexicon> = grid.characters(syllable = syllable, limit = limit)

        fun legalSyllableCount(): Int = grid.legalSyllableCount()

        fun legalSyllables(): Set<String> = grid.legalSyllables()

        const val CANDIDATE_LIMIT: Int = 320
}
