package com.mjyuttype.ime.models

import com.mjyuttype.ime.Elephant
import com.mjyuttype.ime.extensions.isCantoneseToneDigit
import com.mjyuttype.ime.extensions.isLowercaseBasicLatinLetter

/**
 * 長詞索引（4 字及以上）——「詞庫驅動」的最終召回路徑。
 *
 * ## 為什麼長詞不能走枚舉
 *
 * 音區九鍵的短詞（1～3 音節）靠「枚舉切分 → 組合音節 → 查 spell」是可靠的，
 * 但 4 音節以上完全行不通：
 *
 * 1. 一個 22 格的輸入，光「每段都能成音節」的切分就有上萬種（單字母音節
 *    `n` / `m` / `ng` / `a` / `o` 讓任何空隙都能切成音節）；
 * 2. 即使切分固定，段內的音節歧義同樣是乘法關係，按常用度排前 N 條時，
 *    目標詞會被成千上萬個「更常用但錯誤」的組合擠到看不見的地方；
 * 3. `spell` 是 64 位整數，**最多只能精確容納 9 個字母**，而 7 字詞的
 *    拼寫就有 27 個字母，長詞在舊路徑上根本無法表達。
 *
 * ## 現在的作法：反過來，讓詞庫來匹配輸入
 *
 * 詞庫裡 4 字以上的詞一共 7.6 萬條，可以一次性讀進記憶體，按**首音節**分桶。
 * 使用者按下格位後：
 *
 * 1. 枚舉「前 1～4 格能拼出的所有字母串」（不看是否為合法音節，避免漏掉
 *    `ki` / `fi` 這類「詞庫裡有詞、但沒有對應單字」的音節）；
 * 2. 用這些字母串去桶裡撈候選詞；
 * 3. 對每個候選詞做一次規則很輕的 DP：它的第 i 個音節，能不能剛好用掉
 *    接下來 1～4 個格位。
 *
 * 這樣**枚舉的方向是「詞」而不是「組合」**，7.6 萬條詞裡沒有一條會被
 * 排序擠掉 —— 從結構上根除「拼得出拼音卻沒有字」。
 */
object LongPhraseIndex {

        /** 索引收錄的最小字數。1～3 字詞仍走 [SoundGrid] 的枚舉路徑。 */
        private const val MIN_CHAR_COUNT: Int = 4

        /** 一個音節最多佔用的格位數（`ng + aa + ng`＝3，留一格容錯）。 */
        const val MAX_CELLS_PER_SYLLABLE: Int = 4

        private class Entry(
                val number: Int,
                val text: String,
                val romanization: String,
                val syllables: Array<String>
        )

        private var entries: List<Entry> = emptyList()

        /** 首音節（去聲調）→ 詞條下標。 */
        private var buckets: Map<String, IntArray> = emptyMap()

        private var loaded: Boolean = false

        /** 目前索引收錄的長詞條數（校驗用）。 */
        val size: Int
                get() {
                        ensureLoaded()
                        return entries.size
                }

        /**
         * 預先載入索引。輸入法服務啟動時可在背景執行緒呼叫，避免第一次打長詞時卡頓。
         * 重複呼叫安全。
         */
        fun preload() {
                ensureLoaded()
        }

        @Synchronized
        private fun ensureLoaded() {
                if (loaded) return
                loaded = true
                val items: ArrayList<Entry> = ArrayList(80_000)
                val command = "SELECT id, word, romanization FROM lexicon_core WHERE char_count >= $MIN_CHAR_COUNT ORDER BY id;"
                Elephant.sharedDatabase.rawQuery(command, null).use { cursor ->
                        while (cursor.moveToNext()) {
                                val word: String = cursor.getString(1) ?: continue
                                val romanization: String = cursor.getString(2) ?: continue
                                val syllables: Array<String> = romanization.trim()
                                        .split(' ')
                                        .map { syllable -> syllable.filter { it.isLowercaseBasicLatinLetter } }
                                        .filter { syllable -> syllable.isNotEmpty() }
                                        .toTypedArray()
                                if (syllables.isEmpty()) continue
                                items.add(Entry(cursor.getInt(0), word, romanization, syllables))
                        }
                }
                entries = items
                val groups: HashMap<String, ArrayList<Int>> = HashMap(1024)
                for ((index, entry) in items.withIndex()) {
                        groups.getOrPut(entry.syllables[0]) { ArrayList(8) }.add(index)
                }
                val built: HashMap<String, IntArray> = HashMap(groups.size * 2)
                for ((key, value) in groups) built[key] = value.toIntArray()
                buckets = built
        }

        /**
         * 找出全部「能由這串格位拼出」的 4 字及以上詞。
         *
         * 回傳的 [Lexicon] 已帶好 `input`（去聲調完整拼寫）與 `inputCount`（格位數），
         * 格位定義由呼叫方（[SoundGrid]）傳入，排序與位置加權交給它的統一評分。
         */
        fun matches(cells: List<List<String>>, taps: List<GridTap>): List<Lexicon> {
                if (taps.isEmpty()) return emptyList()
                ensureLoaded()
                if (entries.isEmpty()) return emptyList()
                val size: Int = taps.size
                val heads: HashSet<String> = HashSet(384)
                for (limit in 1..minOf(MAX_CELLS_PER_SYLLABLE, size)) {
                        collectHeads(cells = cells, taps = taps, index = 0, limit = limit, builder = StringBuilder(8), output = heads)
                }
                val picked: HashSet<Int> = HashSet(64)
                val result: ArrayList<Lexicon> = ArrayList(32)
                for (head in heads) {
                        val indices: IntArray = buckets[head] ?: continue
                        for (index in indices) {
                                if (index in picked) continue
                                val entry: Entry = entries[index]
                                val syllableCount: Int = entry.syllables.size
                                // 每個音節至少佔 1 格、最多 MAX_CELLS_PER_SYLLABLE 格。
                                if (syllableCount > size) continue
                                if (syllableCount * MAX_CELLS_PER_SYLLABLE < size) continue
                                if (!fits(cells = cells, syllables = entry.syllables, taps = taps)) continue
                                picked.add(index)
                                val mark: String = entry.romanization.filterNot { it.isCantoneseToneDigit }
                                result.add(
                                        Lexicon(
                                                text = entry.text,
                                                romanization = entry.romanization,
                                                input = mark.filterNot { it.isWhitespace() },
                                                inputCount = size,
                                                mark = mark,
                                                number = entry.number
                                        )
                                )
                        }
                }
                return result
        }

        /** 枚舉前 [limit] 格能拼出的所有字母串（不要求是合法音節）。 */
        private fun collectHeads(
                cells: List<List<String>>,
                taps: List<GridTap>,
                index: Int,
                limit: Int,
                builder: StringBuilder,
                output: HashSet<String>
        ) {
                if (index == limit) {
                        output.add(builder.toString())
                        return
                }
                for (token in cells[taps[index].cellIndex]) {
                        builder.append(token)
                        collectHeads(cells, taps, index + 1, limit, builder, output)
                        builder.setLength(builder.length - token.length)
                }
        }

        /** 這串音節能否剛好吃掉全部格位。 */
        private fun fits(cells: List<List<String>>, syllables: Array<String>, taps: List<GridTap>): Boolean =
                walkSyllables(cells = cells, syllables = syllables, syllableIndex = 0, position = 0, taps = taps)

        private fun walkSyllables(
                cells: List<List<String>>,
                syllables: Array<String>,
                syllableIndex: Int,
                position: Int,
                taps: List<GridTap>
        ): Boolean {
                if (syllableIndex == syllables.size) return position == taps.size
                val syllable: String = syllables[syllableIndex]
                for (cellCount: Int in 1..MAX_CELLS_PER_SYLLABLE) {
                        val end: Int = position + cellCount
                        if (end > taps.size) break
                        // 注意：迴圈變數不能叫 cells，會遮住「格位定義」參數。
                        if (!segmentFits(cells = cells, text = syllable, taps = taps, from = position, to = end)) continue
                        if (walkSyllables(cells, syllables, syllableIndex + 1, end, taps)) return true
                }
                return false
        }

        /** 單一音節的字母串能否剛好用格位 [from, to) 拼出。 */
        private fun segmentFits(cells: List<List<String>>, text: String, taps: List<GridTap>, from: Int, to: Int): Boolean =
                walkLetters(cells = cells, text = text, letterIndex = 0, pulse = from, taps = taps, to = to)

        private fun walkLetters(
                cells: List<List<String>>,
                text: String,
                letterIndex: Int,
                pulse: Int,
                taps: List<GridTap>,
                to: Int
        ): Boolean {
                if (letterIndex == text.length) return pulse == to
                if (pulse >= to) return false
                for (token in cells[taps[pulse].cellIndex]) {
                        if (!text.startsWith(token, letterIndex)) continue
                        if (walkLetters(cells, text, letterIndex + token.length, pulse + 1, taps, to)) return true
                }
                return false
        }
}
