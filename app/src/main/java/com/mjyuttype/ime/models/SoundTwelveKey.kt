package com.mjyuttype.ime.models

/**
 * 音區十二鍵（3 行 4 列，第 7 套方案，實驗性）——格位定義與對外門面。
 *
 * 與 [SoundNineKey] 共用 [SoundGrid] 引擎：同樣的格位→音節枚舉、
 * 同樣的四因子排序、同樣的格內位置加權。差別只在格位表與鍵面排布。
 *
 * ```
 * b f   ｜ d l   ｜ g h      ｜ w gw kw   ← 第 1 行：聲母／半元音
 * a aa  ｜ e i   ｜ u yu     ｜ eo oe o   ← 第 2 行：整行元音
 * z c   ｜ s j   ｜ p t k    ｜ m n ng    ← 第 3 行：噝音／塞音／鼻音（皆可作韻尾）
 * ```
 *
 * 第 2 行四格全是元音，第 3 行留給韻尾與噝音：打一個音節時手指的路徑
 * 大致是「上排聲母 → 中排元音 → 下排韻尾」，不必在同一行裡來回找。
 *
 * `p t k` 與 `m n ng` 既作聲母也作韻尾：引擎不按鍵位判定，而是把兩條路徑的
 * 音素都放進候選池，由音節枚舉依「是否位於音節開頭」決定能否成音節。
 * 因此同一格在音節開頭取到聲母、在元音之後取到韻尾，無需額外開關。
 *
 * ## 格內排版
 *
 * - 2 個音素：左右並排。
 * - 3 個音素且全是單字母（`p t k`）：排成一行、三等分，中間不換行。
 * - 3 個音素含雙字母（`w gw kw`、`eo oe o`、`m n ng`）：上二下一、下面居中，
 *   否則 `gw`／`oe`／`ng` 這種雙字母會跟隔壁黏在一起。
 *
 * 本方案沿用九鍵的按鍵內位置加權，也沿用九鍵的「長按定聲調」：
 * 每行前 3 格依序定 1~9 聲（第 3 行的 7~9 是入聲），第 4 列不參與。
 * 短按照舊送出音素，不彈面板、沒有常駐聲調條。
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
                listOf("u", "yu"),              // 6  第 2 行 3：圓唇高元音
                listOf("eo", "oe", "o"),        // 7  第 2 行 4：圓唇元音
                listOf("z", "c"),               // 8  第 3 行 1：齒齦塞擦音
                listOf("s", "j"),               // 9  第 3 行 2：噝音／硬腭半元音
                listOf("p", "t", "k"),          // 10 第 3 行 3：塞音（聲母／入聲塞尾皆可用）
                listOf("m", "n", "ng")          // 11 第 3 行 4：鼻音（聲母／韻尾皆可用）
        )

        const val columns: Int = 4
        const val rows: Int = 3

        /**
         * 長按每一格綁定的聲調。1~9 依「行」順序排，每行前 3 格，第 4 列不參與。
         *
         * 與九鍵同一套直覺：第 1 行聲母 1~3 聲、第 2 行元音 4~6 聲、
         * 第 3 行 7~9 聲（入聲）。第 3 行第 3 格正好是 `p t k`，長按綁 9 聲＝6 調值＋塞音尾，
         * `sap6`（十）、`baat3`（八）這類入聲字會排到前面。
         *
         * 第 4 列（`w gw kw`／`eo oe o`／`m n ng`）不綁：九個聲調只夠三行各三格。
         */
        val cellTones: List<Int?> = listOf(
                1, 2, 3, null,
                4, 5, 6, null,
                7, 8, 9, null
        )

        /**
         * 12 鍵啟用「單字母三等分」排法：只有 `p t k` 這種三個單字母的格子會排成一行，
         * 其餘含雙字母的格仍是上二下一。座標與 UI 同構，落點不會對不上眼睛。
         */
        val grid: SoundGrid by lazy { SoundGrid(cells = cells, inlineUnigrams = true) }

        fun isLetterCell(cellIndex: Int): Boolean = cells.getOrNull(cellIndex)?.isNotEmpty() == true

        fun tokensOf(cellIndex: Int): List<String> = cells[cellIndex]

        /** 便捷入口：與九鍵同一套簽名，聲調綁定可選。 */
        fun suggest(
                taps: List<GridTap>,
                toneBindings: Map<Int, Int> = emptyMap(),
                strictTone: Boolean = false,
                memory: Map<String, Long> = emptyMap(),
                limit: Int = CANDIDATE_LIMIT
        ): SoundSuggestion = grid.suggest(
                taps = taps,
                toneBindings = toneBindings,
                strictTone = strictTone,
                memory = memory,
                limit = limit
        )

        fun preview(
                taps: List<GridTap>,
                syllableCount: Int,
                toneBindings: Map<Int, Int> = emptyMap(),
                topRomanization: String? = null
        ): String = grid.preview(taps = taps, syllableCount = syllableCount, toneBindings = toneBindings, topRomanization = topRomanization)

        fun characters(syllable: String, limit: Int = 800): List<Lexicon> = grid.characters(syllable = syllable, limit = limit)

        fun legalSyllableCount(): Int = grid.legalSyllableCount()

        fun legalSyllables(): Set<String> = grid.legalSyllables()

        const val CANDIDATE_LIMIT: Int = 320
}
