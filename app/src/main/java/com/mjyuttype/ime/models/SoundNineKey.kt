package com.mjyuttype.ime.models

/**
 * 音區九鍵（第 5 套輸入方案，實驗性）——格位定義與對外門面。
 *
 * 真正的查詢、排序、位置加權、預覽、長詞索引都在 [SoundGrid]；
 * 這裡只負責「九個格子各放哪些音素」與「哪幾格能長按綁聲調」，
 * 再把呼叫轉給本方案專屬的引擎實例。
 *
 * 與 [SoundTwelveKey] 共用同一份引擎，因此兩套鍵盤的覆蓋性、排序語義、
 * 位置加權完全一致 —— 差別只在按鍵排布與聲調交互。
 */
object SoundNineKey {

        /**
         * 九個格位，順序即鍵盤視覺順序（三行三列）：
         *
         * ```
         * b f      ｜ d l       ｜ g h j          ← 第 1 行：聲母區（每格最多 3 個音素）
         * a aa e i ｜ z c s     ｜ u o oe yu      ← 第 2 行：元音居中，噝音在左
         * w gw kw   ｜ k t p     ｜ n m ng         ← 第 3 行：半元音／韻尾區
         * ```
         *
         * 第 2 行把最常用的元音 `a aa e i` 擺在正中（拇指正落點），
         * 噝音 `z c s` 退到左邊。
         *
         * ## 聲母格去掉與韻尾重複的音素
         *
         * 初版在聲母格也放了 `p m`（左上）、`t n`（上中）、`k ng`（右上），
         * 但這六個音素在第 3 行的韻尾格（`k t p`／`n m ng`）各有一份，
         * 同一字母出現在兩格既亂又難認。現在聲母格只留不重複的：
         * `b f`／`d l`／`g h j`／`z c s`。
         *
         * **引擎不區分聲母格與韻尾格**：它把每格音素拼成字母串再查詞庫，
         * 所以 `maa`（媽）、`ngo`（我）、`kaa`（卡）照樣打得出来 —— 只是那幾個
         * 音素現在要從下方韻尾格取，點擊位置稍稍往下移，候選一個不少。
         * `j` 從 `z c s` 挪到 `g h`，讓全鍵盤每格最多三個音素，不再有「四個擠一格」。
         *
         * 第 3 行中間放 `k t p`、右邊放 `n m ng`：入聲塞尾落點在正中，最常按。
         */
        val cells: List<List<String>> = listOf(
                listOf("b", "f"),                // 0 左上：雙唇／唇齒聲母（p m 歸韻尾格）
                listOf("d", "l"),                // 1 上中：舌尖聲母（t n 歸韻尾格）
                listOf("g", "h", "j"),           // 2 右上：軟齶聲母 + 舌面 j（k ng 歸韻尾格）
                listOf("a", "aa", "e", "i"),     // 3 左中：前元音（正中位置讓給最常用的 a）
                listOf("z", "c", "s"),           // 4 正中：齒齦／噝音聲母
                listOf("u", "o", "oe", "yu"),    // 5 右中：後元音與圓唇元音
                listOf("w", "gw", "kw"),         // 6 左下：半元音與圓唇化聲母
                listOf("k", "t", "p"),           // 7 中下：入聲塞尾（k 亦可作聲母）
                listOf("n", "m", "ng")           // 8 右下：鼻韻尾（ng 亦可作聲母）
        )

        /**
         * 每一格長按綁定的聲調，1~9 依格序排列。
         *
         * 前六格是 1~6 聲；後三格（`w gw kw`／`k t p`／`n m ng`）是入聲的 7/8/9 聲——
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
