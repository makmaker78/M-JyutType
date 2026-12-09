package com.mjyuttype.ime.models

/**
 * 音區九鍵（第 5 套輸入方案，實驗性）——格位定義與對外門面。
 *
 * 真正的查詢、排序、位置加權、預覽、長詞索引都在 [SoundGrid]；
 * 這裡只負責「九個格子各放哪些音素」與「哪幾格能長按綁聲調」，
 * 再把呼叫轉給本方案專屬的引擎實例。
 *
 * 與 [SoundSixteenKey] 共用同一份引擎，因此兩套鍵盤的覆蓋性、排序語義、
 * 位置加權完全一致 —— 差別只在按鍵排布與聲調交互。
 */
object SoundNineKey {

        /**
         * 九個格位，順序即鍵盤視覺順序（三行三列）。嚴格對齊設計稿：
         *
         * ```
         * b p m f ｜ d t n l ｜ g k h ng       ← 第 1 行：聲母區
         * z c s j ｜ a aa e i ｜ u o oe yu     ← 第 2 行：聲母／元音
         * w gw kw ｜ n m ng  ｜ k t p         ← 第 3 行：半元音／韻尾區
         * ```
         *
         * `ng` 同時留在右上（聲母）與中下（鼻韻尾），`k` 同時留在右上（聲母）
         * 與右下（入聲塞尾）。**引擎不自動判定它是聲母還是韻尾**：兩條路徑的
         * 音素都留在候選池，由音節枚舉自行決定能否成音節，點擊位置只改排序。
         */
        val cells: List<List<String>> = listOf(
                listOf("b", "p", "m", "f"),      // 0 左上：雙唇／唇齒聲母
                listOf("d", "t", "n", "l"),      // 1 上中：舌尖聲母
                listOf("g", "k", "h", "ng"),     // 2 右上：軟齶聲母（ng 可作聲母）
                listOf("z", "c", "s", "j"),      // 3 左中：齒齦／噝音聲母
                listOf("a", "aa", "e", "i"),     // 4 正中：前元音
                listOf("u", "o", "oe", "yu"),    // 5 右中：後元音與圓唇元音
                listOf("w", "gw", "kw"),         // 6 左下：半元音與圓唇化聲母
                listOf("n", "m", "ng"),          // 7 中下：鼻韻尾（ng）
                listOf("k", "t", "p")            // 8 右下：入聲塞尾（k）
        )

        /**
         * 長按格子對應的聲調（沿用 GitHub 1.0.2 原版九鍵的「長按綁聲調」交互）：
         * 前六格依序 1..6，最後三格不參與（對應原版 PQRS/TUV/WXYZ 不參與）。
         * 不彈面板、沒有常駐聲調條。[SoundSixteenKey] 沒有聲調交互，此表不適用。
         */
        /**
         * 每一格長按綁定的聲調，1~9 依格序排列。
         *
         * 前六格是 1~6 聲；後三格（`w gw kw`／`n m ng`／`k t p`）是入聲的 7/8/9 聲——
         * 這三格的音素本來就都是韻尾與半元音，正好是入聲最常用的收尾，
         * 長按綁 7/8/9 不會跟「按這一格打音素」衝突（短按照舊送音素）。
         */
        val cellTones: List<Int?> = listOf(1, 2, 3, 4, 5, 6, 7, 8, 9)

        /** 本方案專屬的引擎實例（格位固定，索引只建一次）。 */
        val grid: SoundGrid by lazy { SoundGrid(cells) }

        /** 每一格全部音素（給 UI 顯示用）。 */
        fun tokensOf(cellIndex: Int): List<String> = cells[cellIndex]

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
                toneBindings: Map<Int, Int>,
                topRomanization: String? = null
        ): String = grid.preview(taps = taps, syllableCount = syllableCount, toneBindings = toneBindings, topRomanization = topRomanization)

        /** 某一讀音的全部單字（左欄讀音篩選用）。 */
        fun characters(syllable: String, limit: Int = 800): List<Lexicon> = grid.characters(syllable = syllable, limit = limit)

        fun legalSyllableCount(): Int = grid.legalSyllableCount()

        fun legalSyllables(): Set<String> = grid.legalSyllables()

        /** 候選上限，與引擎一致（對外揭露給 Service 拼裝候選時使用）。 */
        const val CANDIDATE_LIMIT: Int = 320
}
