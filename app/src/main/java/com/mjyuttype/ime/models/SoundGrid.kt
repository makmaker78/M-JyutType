package com.mjyuttype.ime.models

import com.mjyuttype.ime.Elephant
import com.mjyuttype.ime.extensions.isCantoneseToneDigit
import com.mjyuttype.ime.extensions.isLowercaseBasicLatinLetter
import com.mjyuttype.ime.extensions.isSpace
import com.mjyuttype.ime.utilities.JyutpingSyllableTool
import java.util.PriorityQueue
import kotlin.math.ln
import kotlin.math.sqrt

/**
 * 音區九鍵的一次點擊。
 *
 * @param cellIndex 九宮格格子序號（0..8，由左至右、由上至下）
 * @param biasX 落點相對鍵面中心的水平偏移，範圍 -1（最左）..1（最右）
 * @param biasY 落點相對鍵面中心的垂直偏移，範圍 -1（最上）..1（最下）
 */
data class GridTap(val cellIndex: Int, val biasX: Float, val biasY: Float)

/** 一次查詢的結果：候選、預覽文字、以及切分出來的音節數。 */
data class SoundSuggestion(
        val candidates: List<Lexicon>,
        val preview: String,
        val syllableCount: Int
)

/**
 * 「音區」鍵盤的通用查詢引擎——**格位由建構子注入**，與具體按鍵排布解耦。
 *
 * 同一份引擎同時服務：
 * - [SoundNineKey]：3×3 音區九鍵（實驗性）；
 * - [SoundTwelveKey]：4×3 音區十二鍵（實驗性）。
 *
 * 兩者的差別只有「每一格放哪些音素」與「聲調綁在哪幾格」，
 * 查詢、排序、位置加權、預覽、長詞索引全部共用這裡的實作 ——
 * 因此十二鍵的覆蓋性與九鍵完全同一水準，不需要另一套演算法。
 *
 * ## 與原版 T9 九鍵的分野
 *
 * 原版 T9 把 26 個字母按字母表順序塞進八個數字鍵，靠資料庫預先算好的
 * `anchors_9key` / `spell_9key` 查詞。本方案按**粵語音系**分組，一格管的是
 * 「一組音素字串」（b、ng、gw、aa、oe、yu 都可能），預計算欄位完全不適用。
 * 因此這裡走獨立鏈路：格位 → 枚舉全部合法音節 → 用 `spell` 精確查 `lexicon_core`。
 * **不改資料庫結構、不重建詞庫，也不碰原 4 套方案的任何查詢函式。**
 *
 * ## 覆蓋性（對應「拼得出拼音卻沒有字」的五個歷史成因）
 *
 * 1. 單音節段落**全量枚舉**，不按詞頻截前 6 個（`tin` 曾被砍掉）；
 * 2. 1～3 音節的所有切分用 `roundRobin` **輪流**取查詢額度，不讓 1+6、2+5 吃光 4+3；
 * 3. 候選尾段保留「每個讀音最常用的一個字」，冷門音節也能在左欄露面；
 * 4. 三音節組合用**最佳優先**（各段常用度取對數之和）枚舉，常用詞先出；
 * 5. **4 音節以上改由 [LongPhraseIndex] 直接拿詞庫來比對**：枚舉切分在長輸入下
 *    是上萬種組合的乘法爆炸（22 格曾要 7 秒），而且 `spell` 只有 64 位、
 *    最多容納 9 個字母，7 字詞（27 個字母）根本無法用 `spell` 表達。
 *    改成「按首音節撈詞 → 逐詞驗證格位」後，7.6 萬條長詞沒有一條會被排序擠掉。
 *
 * ## 點擊位置加權
 *
 * 一格內全部音素**一律保留在候選池**，位置只用來做排序加分：
 * 每次點擊先算「意圖強度」（離格子中心多遠）×「相對位置」（這格誰離落點最近），
 * 再用「平均 0.6 ＋ 最差 0.4」合成，多音節詞不會被平均稀釋。
 * 落在正中央時意圖強度為 0 → 各音素一律 0.5 → **排序完全不變**；
 * 手誤偏移時其餘音素也依然在列表裡，只是往後挪。
 *
 * ## 候選綜合排序
 *
 * `位置傾向分 + 聲調匹配分 + 詞組優先級 + 用戶歷史詞頻`，詳見 [scoreOf]。
 * 聲調預設只加分、不刪字；開啟「嚴格聲調校驗」才剔除不匹配的讀音。
 */

/** 3 個音素、且每個都是單字母時排成一行；`gw`／`oe`／`ng` 這類雙字母仍上二下一。 */
fun isInlineSoundRow(tokens: List<String>): Boolean =
        tokens.size == 3 && tokens.all { it.length == 1 }

/**
 * 把聲調數字轉成上標字元（1→¹、5→⁵）。
 *
 * 為什麼用上標：上屏後 `nei⁵ hou²` 讀起來像音標，數字不會跟字母搶高度，
 * 也不會把行距撐開；而 `nei5 hou2` 那串數字在正中間，看起來像打字打錯了。
 * 這些字元（U+00B9/B2/B3、U+2074~2076）在 Android 的 Noto / Roboto 都有，
 * 不依賴任何字型資源。
 *
 * 九鍵與音區鍵盤共用這一份，兩邊的預編輯才會長得一樣。
 */
fun toneSuperscript(tone: Int?): String = when (tone) {
        1 -> "\u00B9"
        2 -> "\u00B2"
        3 -> "\u00B3"
        4 -> "\u2074"
        5 -> "\u2075"
        6 -> "\u2076"
        else -> ""
}

class SoundGrid(
        /** 這個鍵盤的格位定義：每一格是一組音素字串，順序即按鍵視覺順序。 */
        val cells: List<List<String>>,
        /**
         * 3 音素格的排版規則：`true` = 三個**單字母**時排成一行三等分；
         * `false`（預設）= 一律上二下一、下面居中。
         *
         * 只放行單字母，是因為 `gw`／`oe`／`ng` 這種雙字母擠成一行會跟隔壁黏住；
         * 三軸鍵盤的 `p t k` 則一行排開最好認。
         *
         * 這個旗標**只影響落點座標**，不影響候選集合；但必須與 UI 的排法一致，
         * 否則點在左邊會被算成「離中間最近」，位置加權就會反向。
         */
        private val inlineUnigrams: Boolean = false
) {

        /** 每一格全部音素（給 UI 顯示用）。 */
        fun tokensOf(cellIndex: Int): List<String> = cells[cellIndex]

        //region 詞庫索引

        /** 合法單音節 → 該音節最常用單字的 id（越小越常用）。 */
        private val syllableRank: Map<String, Int> by lazy { buildSyllableRank() }

        /** 詞庫內最長音節字母數，用於枚舉剪枝。 */
        private val maxSyllableLength: Int by lazy { syllableRank.keys.maxOfOrNull { it.length } ?: 6 }

        private fun buildSyllableRank(): Map<String, Int> {
                val result: HashMap<String, Int> = HashMap(2048)
                // 只取單字：多字詞的 romanization 帶空格，切不出「一個音節」的語義。
                val command = "SELECT romanization, MIN(id) FROM lexicon_core WHERE char_count = 1 GROUP BY romanization;"
                Elephant.sharedDatabase.rawQuery(command, null).use { cursor ->
                        while (cursor.moveToNext()) {
                                val romanization: String = cursor.getString(0) ?: continue
                                if (romanization.any { it.isWhitespace() }) continue
                                val syllable: String = romanization.filter { it.isLowercaseBasicLatinLetter }
                                if (syllable.isEmpty()) continue
                                val rank: Int = cursor.getInt(1)
                                val existing: Int? = result[syllable]
                                if (existing == null || rank < existing) result[syllable] = rank
                        }
                }
                return result
        }

        //endregion

        //region 對外查詢

        /**
         * 產生候選。
         *
         * @param taps 已按下的格位序列（含每次點擊的落點）
         * @param toneBindings 逐音節聲調（key = 音節序號 0-based，value = 1..9）
         * @param strictTone 「嚴格聲調校驗（學習專用）」是否開啟
         * @param memory 用戶歷史詞頻，key = `word + '\u0000' + romanization`
         * @param limit 回傳上限
         * @param toneAnchor 綁定聲調時「當前音節」的字母串（如 `fan`）。
         *
         * 為什麼必須有這個錨：音區鍵的每一格是一**組**音素，`f` 和 `m` 同格、
         * `a` 和 `aa` 同格，所以 `fan` / `faan` / `man` / `maan` 在格位上是**完全一樣**的
         * （都是 3 格）。只按格位查庫，候選裡必然同時混著這幾個音節的字；
         * 長按指定聲調後，只要 `faan5` 的字詞頻高一點，就會頂到第一位，
         * 預覽也跟著變成 `faan⁵`——使用者看到的就是「明明打 fan，卻跳到 faan」。
         * 有了錨，聲調只作用在「字母串就是 fan」的那個音節上，其餘同格音節一律不參與。
         */
        fun suggest(
                taps: List<GridTap>,
                toneBindings: Map<Int, Int> = emptyMap(),
                strictTone: Boolean = false,
                memory: Map<String, Long> = emptyMap(),
                limit: Int = CANDIDATE_LIMIT,
                toneAnchor: String? = null
        ): SoundSuggestion {
                if (taps.isEmpty()) return SoundSuggestion(emptyList(), "", 0)
                // 前幾格可能已經構成完整的詞，尾巴還有半截或整個下一音節。
                // 退格搜索必須覆蓋「一個音節最多佔幾格」，不能只退一格：
                // 打了三個字再接一個音節時是 9 格，整串在詞庫裡找不到對應的四字詞，
                // 要一直退到 6 格才命中那三個字。舊版只退 1 格，停在 8 格（半截音節）上，
                // 候選就整個空了——使用者看到的就是「打到某個字母就再也沒字」。
                //
                // 但逐格亂退會白白多跑幾次查庫（9 格退到 6 格要試 9/8/7/6 四次），
                // 半截音節（`fa` 之於 `faat`）查了必然為空。所以只在**音節邊界**上試：
                // 9 格切成三個字加一個音節，邊界是 9 和 6，兩次就命中。
                val boundaries: List<Int> = syllableBoundaries(taps)
                val lengths: List<Int> = (listOf(taps.size) + boundaries.filter { it < taps.size })
                        .distinct()
                        .take(MAX_BACKOFF_TRIES)
                var result: SearchResult? = null
                for (length in lengths) {
                        val slice: List<GridTap> = taps.subList(0, length)
                        val found: SearchResult = search(taps = slice, toneBindings = toneBindings, strictTone = strictTone, memory = memory, limit = limit, toneAnchor = toneAnchor)
                        if (found.candidates.isNotEmpty()) {
                                result = found
                                break
                        }
                        if (result == null) result = found
                }
                val settled: SearchResult = result ?: SearchResult(emptyList(), 0)
                val topRomanization: String? = settled.candidates.firstOrNull()?.romanization
                // 音節數以「最優候選的讀音」為準，與預覽、與聲調綁定的目標音節完全一致。
                val syllableCount: Int = syllableLettersOf(topRomanization).size.takeIf { it > 0 }
                        ?: settled.syllableCount
                val preview: String = preview(
                        taps = taps,
                        syllableCount = syllableCount,
                        toneBindings = toneBindings,
                        topRomanization = topRomanization
                )
                return SoundSuggestion(candidates = settled.candidates, preview = preview, syllableCount = syllableCount)
        }

        /** 某一讀音的**全部**單字（供左欄讀音篩選收窄時補字，不受候選上限影響）。 */
        fun characters(syllable: String, limit: Int = 800): List<Lexicon> {
                val spell: Long = spellCode(syllable) ?: return emptyList()
                val command = "SELECT id, word, romanization FROM lexicon_core WHERE spell = $spell AND char_count = 1 ORDER BY id LIMIT $limit;"
                val items: MutableList<Lexicon> = mutableListOf()
                Elephant.sharedDatabase.rawQuery(command, null).use { cursor ->
                        while (cursor.moveToNext()) {
                                val word: String = cursor.getString(1) ?: continue
                                val romanization: String = cursor.getString(2) ?: continue
                                val mark: String = romanization.filterNot { it.isCantoneseToneDigit }
                                items.add(
                                        Lexicon(
                                                text = word,
                                                romanization = romanization,
                                                input = mark.filterNot { it.isSpace },
                                                inputCount = 1,
                                                mark = mark,
                                                number = cursor.getInt(0)
                                        )
                                )
                        }
                }
                return items
        }

        /** 目前詞庫收錄的合法單音節數（校驗用）。 */
        fun legalSyllableCount(): Int = syllableRank.size

        /** 目前詞庫收錄的全部合法單音節（校驗用）。 */
        fun legalSyllables(): Set<String> = syllableRank.keys

        //endregion

        //region 查詢主流程

        private class SearchResult(val candidates: List<Lexicon>, val syllableCount: Int)

        /**
         * 這串點擊裡「前 L 格剛好能切成若干完整音節」的所有 L，由大到小。
         *
         * 退格查庫只在這些長度上做：半截音節（只打了聲母加一半韻母）怎麼查都是空的，
         * 只會白等一次資料庫往返。打了三個字再接一個完整音節時，邊界是 9 和 6，
         * 兩次就能退回前面那個三字詞。
         */
        private fun syllableBoundaries(taps: List<GridTap>): List<Int> {
                val reachable: BooleanArray = BooleanArray(taps.size + 1)
                reachable[0] = true
                val fitsCache: HashMap<Long, Boolean> = HashMap(taps.size * 4)
                for (end in 1..taps.size) {
                        for (cellsUsed in 1..LongPhraseIndex.MAX_CELLS_PER_SYLLABLE) {
                                val start: Int = end - cellsUsed
                                if (start < 0 || !reachable[start]) continue
                                val key: Long = start.toLong() * 100L + end.toLong()
                                val fits: Boolean = fitsCache.getOrPut(key) {
                                        val tokenSets: List<List<String>> =
                                                taps.subList(start, end).map { cells[it.cellIndex] }
                                        matchSyllables(tokenSets, 0, tokenSets.size).isNotEmpty()
                                }
                                if (fits) {
                                        reachable[end] = true
                                        break
                                }
                        }
                }
                return (taps.size downTo 1).filter { reachable[it] }
        }

        private fun search(
                taps: List<GridTap>,
                toneBindings: Map<Int, Int>,
                strictTone: Boolean,
                memory: Map<String, Long>,
                limit: Int,
                toneAnchor: String? = null
        ): SearchResult {
                val size: Int = taps.size
                if (size <= 0) return SearchResult(emptyList(), 0)
                val tokenSets: List<List<String>> = taps.map { cells[it.cellIndex] }
                val partCache: HashMap<Long, List<SyllableMatch>> = HashMap()
                val seen: HashSet<Pair<String, String>> = HashSet()
                val collected: ArrayList<Scored> = ArrayList()
                val pathCache: HashMap<String, List<TokenRef>?> = HashMap()
                var firstSyllableCount: Int = 0
                // 短詞（1～3 音節）用枚舉切分＋spell 精確查庫；4 音節以上改走
                // [LongPhraseIndex] 的詞庫驅動路徑（枚舉會組合爆炸，且 spell 只能
                // 容納 9 個字母，長詞在舊路徑上根本無法表達）。
                val maxSyllableCount: Int = minOf(MAX_ENUMERATED_SYLLABLES, size)
                // 一個音節最多佔 MAX_CELLS_PER_SYLLABLE 格，格位再多也不可能只有一兩個音節，
                // 起點直接抬到下限，省掉大量註定為空的枚舉（長輸入時尤其明顯）。
                val minSyllableCount: Int =
                        (size + LongPhraseIndex.MAX_CELLS_PER_SYLLABLE - 1) / LongPhraseIndex.MAX_CELLS_PER_SYLLABLE
                for (syllableCount in minSyllableCount..maxSyllableCount) {
                        val perPart: Int = syllablesPerPart(syllableCount)
                        val boundsList: List<IntArray> = splits(size = size, parts = syllableCount)
                        val budgetPerSplit: Int = when (syllableCount) {
                                2 -> 2_000
                                3 -> 20_000
                                else -> 900
                        }
                        val perSplit: ArrayList<List<Combo>> = ArrayList(boundsList.size)
                        for (bounds in boundsList) {
                                val combined: List<Combo> = combine(tokenSets = tokenSets, bounds = bounds, cache = partCache, perPart = perPart, budget = budgetPerSplit) ?: continue
                                perSplit.add(combined)
                        }
                        if (perSplit.isEmpty()) continue
                        if (firstSyllableCount == 0) firstSyllableCount = syllableCount
                        // 各切分輪流取用查詢額度，避免前面的切分把額度吃光。
                        val combos: List<Combo> = roundRobin(lists = perSplit, limit = maxSpellPerQuery(syllableCount))
                                .filter { it.text.length <= MAX_PHRASE_LETTERS }
                        if (combos.isEmpty()) continue
                        for (combo in combos) {
                                if (!pathCache.containsKey(combo.text)) {
                                        pathCache[combo.text] = tokenPath(combo.text, taps)
                                }
                        }
                        val phrases: List<String> = combos.map { it.text }
                        for (item in queryWords(phrases = phrases, charCount = syllableCount, pulseCount = size)) {
                                if (!seen.add(item.text to item.romanization)) continue
                                val path: List<TokenRef>? = pathCache[item.input]
                                val parts: ScoreParts? = scoreOf(
                                        item = item,
                                        path = path,
                                        taps = taps,
                                        toneBindings = toneBindings,
                                        memory = memory,
                                        toneAnchor = toneAnchor
                                )
                                if (parts != null) collected.add(
                                        Scored(
                                                lexicon = item,
                                                total = parts.total,
                                                base = parts.base,
                                                toneMatched = parts.toneMatched,
                                                anchored = parts.anchored
                                        )
                                )
                        }
                }
                // 長詞（4 字及以上）：詞庫驅動，不枚舉切分，因此不會有任何一條詞被排序擠掉。
                for (item in LongPhraseIndex.matches(cells = cells, taps = taps)) {
                        if (!seen.add(item.text to item.romanization)) continue
                        val path: List<TokenRef>? = pathCache.getOrPut(item.input) { tokenPath(item.input, taps) }
                        val parts: ScoreParts? = scoreOf(
                                item = item,
                                path = path,
                                taps = taps,
                                toneBindings = toneBindings,
                                memory = memory,
                                toneAnchor = toneAnchor
                        )
                        if (parts != null) collected.add(
                                Scored(
                                        lexicon = item,
                                        total = parts.total,
                                        base = parts.base,
                                        toneMatched = parts.toneMatched,
                                        anchored = parts.anchored
                                )
                        )
                }
                // 聲調是使用者**明確指定**的條件，但它只管「排前面」，不負責把字刪光：
                // 三層 bucketing（層內仍按基礎分排），任何一層都不會把候選清空。
                //   層 0 = 錨定音節 + 指定聲調（使用者真正要的）
                //   層 1 = 錨定音節的其餘聲調（這一句沒有該聲調時，使用者仍有字可選）
                //   層 2 = 其餘候選（只在錨定音節整組都空時才用得上，屬兜底）
                // 錨定音節以外、但格位相同的音節（fan 之於 faan / man / maan）**不參與**：
                // 否則候選第一位會被 faan⁵ 這種「聽起來對、字母不對」的字搶走，
                // 預覽也跟著跳成 faan——那正是使用者回報的 bug。
                val toneBound: Boolean = toneBindings.isNotEmpty()
                val hasAnchor: Boolean = toneAnchor.isNullOrEmpty().not()
                val matchedAll: List<Scored> = if (toneBound) collected.filter { it.toneMatched } else emptyList()
                val matchedTierList: List<Scored> = if (strictTone) matchedAll.filter { it.anchored }.ifEmpty { matchedAll } else {
                        if (hasAnchor) matchedAll.filter { it.anchored } else matchedAll
                }
                val sameSyllable: List<Scored> = if (toneBound && hasAnchor && strictTone.not()) {
                        collected.filter { it.anchored && it.toneMatched.not() }
                } else {
                        emptyList()
                }
                val effective: List<Scored> = when {
                        toneBound.not() && strictTone.not() -> collected
                        strictTone -> matchedTierList.ifEmpty { collected }
                        hasAnchor -> (matchedTierList + sameSyllable).ifEmpty { collected }
                        matchedTierList.isEmpty() -> collected
                        else -> matchedTierList + collected.filter { it.toneMatched.not() }
                }
                // 層 0 = 指定聲調（有錨時再限定在錨定音節）；其餘不得插到它前面。
                val matchedTier: HashSet<Scored> = HashSet(matchedTierList)
                // 候選**集合**一律由基礎分（長匹配 + 詞組優先級 + 用戶歷史詞頻）決定：
                // 位置傾向與聲調匹配只進 total、不參與集合選取。
                // 這樣「手誤點偏」只改排序，任何一個字都不會從列表消失。
                val forSelection: List<Scored> = if (matchedTier.isEmpty()) {
                        effective.sortedByDescending { it.base }
                } else {
                        effective.sortedWith(compareBy({ if (matchedTier.contains(it)) 0 else 1 }, { -it.base }))
                }
                val all: List<Lexicon> = forSelection.map { it.lexicon }
                // 去重**必須在基礎分階段**做，不能等到按綜合分排完再做：
                // 綜合分含位置／聲調，若拿它排序後再去重，點偏一點就可能換掉被保留的那一條，
                // 候選集合就變了 —— 那就違背了「位置只改排序、不改集合」。
                val deduped: List<Lexicon> = dedupeKeepingReadingCoverage(all)
                val narrowed: List<Lexicon> = if (deduped.size <= limit) deduped else withReadingCoverage(deduped, limit)
                val totalByKey: HashMap<String, Double> = HashMap(collected.size * 2)
                val tierByKey: HashMap<String, Int> = HashMap(collected.size * 2)
                for (item in collected) {
                        val key: String = item.lexicon.text + "\u0000" + item.lexicon.romanization
                        totalByKey[key] = item.total
                        // 只有「錨定音節 + 指定聲調」是第 0 層，其餘同層競爭；
                        // 沒有綁定聲調時全員第 0 層，排序結果與原本完全一致。
                        tierByKey[key] = if (matchedTier.contains(item)) 0 else if (matchedTier.isEmpty()) 0 else 1
                }
                val ordered: List<Lexicon> = narrowed.sortedWith(
                        compareBy<Lexicon> { tierByKey[it.text + "\u0000" + it.romanization] ?: 0 }
                                .thenByDescending { totalByKey[it.text + "\u0000" + it.romanization] ?: 0.0 }
                )
                return SearchResult(ordered, firstSyllableCount)
        }

        /**
         * 同一個詞在詞庫裡可能有多個讀音（如「阿爸」aa3 baa4 / aa3 baa1，全庫共三萬多條）。
         * 候選欄裡同一個字連著出現兩遍只會擠掉本該出現的別的字
         * （實測「阿爸」佔兩席，把「阿媽」擠到第三位）。
         *
         * 但**不能直接按詞面去重**：某個音節可能只靠「多音詞的第二讀音」才有字可選，
         * 直接去重會讓那個音節重新變成「拼得出卻沒字」。
         * 所以分兩步：
         *   1) 每個「首音節」先保底留一條 —— 保證任何合法音節在候選裡都有字；
         *   2) 其餘按基礎分補齊，詞面已出現過的跳過。
         * 代價是「多音詞的不同讀音」仍可能各出一條（同一個字顯示兩次），
         * 這是刻意的取捨：寧可偶爾重複，也不能讓任何一個音沒有字。
         *
         * 傳入的 [ordered] 必須是**基礎分**降序（不含位置／聲調），輸出保持同樣順序。
         */
        private fun dedupeKeepingReadingCoverage(ordered: List<Lexicon>): List<Lexicon> {
                val keptIndex: HashSet<Int> = HashSet(ordered.size)
                val coveredHead: HashSet<String> = HashSet(ordered.size * 2)
                for ((index, item) in ordered.withIndex()) {
                        if (coveredHead.add(headSyllableOf(item))) keptIndex.add(index)
                }
                val seenText: HashSet<String> = HashSet(ordered.size * 2)
                val chosen: ArrayList<Int> = ArrayList(ordered.size)
                for (index in ordered.indices) {
                        if (keptIndex.contains(index)) {
                                seenText.add(ordered[index].text)
                                chosen.add(index)
                        }
                }
                for (index in ordered.indices) {
                        if (keptIndex.contains(index)) continue
                        if (seenText.add(ordered[index].text)) chosen.add(index)
                }
                if (chosen.size == ordered.size) return ordered
                chosen.sort()
                return chosen.map { ordered[it] }
        }

        private class Scored(
                val lexicon: Lexicon,
                val total: Double,
                val base: Double,
                val toneMatched: Boolean,
                val anchored: Boolean = true
        )

        /** 綜合分（含位置／聲調，用於最終排序）與基礎分（只含詞頻、歷史與長匹配，用於決定候選集合）。 */
        private class ScoreParts(
                val total: Double,
                val base: Double,
                val toneMatched: Boolean,
                val anchored: Boolean = true
        )

        //endregion

        //region 四因子排序

        /**
         * 綁定的聲調是否命中這個音節。
         *
         * 粵拼名義上有九聲，但詞庫一律只標 1~6：入聲的 7/8/9 聲是「同調值 + 塞音韻尾」，
         * 也就是 7＝1 聲、8＝3 聲、9＝6 聲，再加 -p / -t / -k 收尾。
         *
         * 所以綁 7/8/9 時**必須同時看韻尾**：若只把 7 當成 1 來比，
         * 「綁 7 聲」就會連 `maa1`（媽，非入聲）也一起加分，那就不是九聲了。
         */
        private fun matchesTone(syllable: String, boundTone: Int): Boolean {
                val actual: Int = JyutpingSyllableTool.toneOf(syllable) ?: return false
                if (boundTone in 7..9) {
                        // 7 陰入＝1 聲調值、8 中入＝3 聲調值、9 陽入＝6 聲調值。
                        // 注意不是「減 6」：那樣 9 會對到 3 聲，十（sap6）就綁不上 9 聲了。
                        val equivalent: Int = when (boundTone) {
                                7 -> 1
                                8 -> 3
                                else -> 6
                        }
                        return isCheckedSyllable(syllable) && actual == equivalent
                }
                return actual == boundTone
        }

        /** 音節是否以塞音韻尾 -p / -t / -k 收尾，也就是入聲。 */
        private fun isCheckedSyllable(syllable: String): Boolean {
                val body: String = JyutpingSyllableTool.withoutTone(syllable)
                return body.endsWith("p") || body.endsWith("t") || body.endsWith("k")
        }

        /**
         * 候選綜合排序分 = 長匹配 + 詞組優先級 + 用戶歷史詞頻 + 位置傾向 + 聲調匹配。
         *
         * 量綱校準（詳見檔尾 `W_*` 註解）：長匹配項 0..110、詞頻項 0..72、
         * 位置項 0..40、聲調項 0..32 —— 同一把尺，長匹配刻意壓過詞頻，
         * 這樣「打一長串音節」時完整吻合的成語會浮到最前面。
         *
         * **位置只進 `total`，不影響候選集合**（集合由長匹配、詞頻與歷史詞頻決定），
         * 所以手誤點偏任何一個字都不會從列表消失。聲調則相反：使用者長按指定聲調後
         * 就只保留該聲調的字（見 [search] 裡的硬過濾），這是唯一的剔除。
         */
        private fun scoreOf(
                item: Lexicon,
                path: List<TokenRef>?,
                taps: List<GridTap>,
                toneBindings: Map<Int, Int>,
                memory: Map<String, Long>,
                toneAnchor: String? = null
        ): ScoreParts? {
                // 聲調：逐音節比對。綁定只作用於它前面最近的那個音節，不會串到後面。
                val syllables: List<String> = item.romanization.split(' ')
                var toneScore: Double = 0.0
                var toneChecked: Int = 0
                var toneMatched: Boolean = true
                for ((index, tone) in toneBindings) {
                        if (index < 0 || index >= syllables.size) continue
                        if (matchesTone(syllables[index], tone)) toneScore += 1.0 else toneMatched = false
                        toneChecked += 1
                }
                if (toneChecked > 0) toneScore /= toneChecked
                // 音節錨：被綁定的那個音節，字母串必須就是使用者當下看到的那一串。
                // 只比字母（去聲調），因為 `fan5` 與 `fan1` 是同一音節、不同聲調 —— 那正是
                // 聲調要處理的維度，不能把它算成「不是同一音節」。
                // 錨為空（拿不到預覽，理論上只在極端情況）時視為不設限，退回舊行為。
                val anchorIndex: Int = toneBindings.keys.maxOrNull() ?: -1
                val anchored: Boolean = if (toneAnchor.isNullOrEmpty() || anchorIndex !in syllables.indices) {
                        true
                } else {
                        syllables[anchorIndex].filter { it.isLowercaseBasicLatinLetter } == toneAnchor
                }

                // 位置傾向：候選用到的每個音素，按該次點擊落點換算成「相對貼合度」。
                // 每次點擊先算 0..1（這格裡最貼合的音素＝1、最遠＝0），再取
                // 「平均 0.6 + 最差 0.4」——多音節詞不會因為被平均掉而看不出差別。
                val positionScore: Double = if (path.isNullOrEmpty()) 0.5 else {
                        var total: Double = 0.0
                        var weakest: Double = 1.0
                        var count: Int = 0
                        for (ref in path) {
                                val tap: GridTap = taps.getOrNull(ref.pulseIndex) ?: continue
                                val relative: Double = relativeTokenScore(
                                        tokens = cells[tap.cellIndex],
                                        tokenIndex = ref.tokenIndex,
                                        biasX = tap.biasX,
                                        biasY = tap.biasY
                                )
                                total += relative
                                if (relative < weakest) weakest = relative
                                count += 1
                        }
                        if (count == 0) 0.5 else POSITION_MEAN_SHARE * (total / count) + (1.0 - POSITION_MEAN_SHARE) * weakest
                }

                // 詞組優先級：id 越小越常用；多字詞略有加成。
                val phraseScore: Double = 1.0 - (ln(item.number.toDouble() + 1.0) / ln(MAX_LEXICON_ID))
                val charCount: Int = item.text.codePointCount(0, item.text.length)
                val phraseBonus: Double = 0.04 * (charCount - 1).coerceAtLeast(0)

                // 用戶歷史詞頻：打過的字往前靠。
                val frequency: Long = memory[item.text + "\u0000" + item.romanization] ?: 0L
                val memoryScore: Double = (ln(frequency.toDouble() + 1.0) / ln(1_000.0)).coerceIn(0.0, 1.0)

                // 長匹配：這個候選「從輸入末尾往前」能完全吻合多少格。
                // 打長串時（例如 ding zok uk dim gwo luk ze）使用者心裡是一個完整的
                // 成語／俗語，而不是前面幾個音節拼出來的短詞，所以吃掉輸入越多格越優先。
                // 只算「完全吻合」的格位：猜出來的字（預測補全）不進這一項，
                // 免得「吃掉 3 格 + 猜 3 個字」的候選跟「老老實實吃掉 4 個音節」的成語打平。
                val longMatchShare: Double = if (taps.isEmpty()) 0.0 else {
                        tailAlignedCells(item = item, taps = taps).toDouble() / taps.size
                }

                val phrase: Double = W_PHRASE * (phraseScore + phraseBonus).coerceIn(0.0, 1.2)
                val history: Double = W_MEMORY * memoryScore
                val longMatch: Double = W_LONG_MATCH * longMatchShare
                return ScoreParts(
                        total = phrase + history + longMatch + W_TONE * toneScore + W_POSITION * positionScore,
                        base = phrase + history + longMatch,
                        toneMatched = toneMatched,
                        anchored = anchored
                )
        }

        /**
         * 這個候選從輸入**末尾**往前，能完全吻合多少格位。
         *
         * 逐音節倒著對：最後一個音節佔用輸入最後 1~[LongPhraseIndex.MAX_CELLS_PER_SYLLABLE] 格，
         * 用 [segmentFits] 驗證字母能否被這些格位的音素集拼出來；成功就繼續往前，
         * 一失敗就停（不回傳 0，這樣「只對上末尾一兩個音節」的候選仍拿得到少量分數，
         * 只是不足以壓過吃得更長的成語）。
         *
         * 為什麼從末尾對、而不是從頭對：
         * 使用者打一長串音節時，真正想打的那個詞往往落在**末尾**（前面是上一句話的殘留、
         * 或者是被拆開的另一個詞），從頭對會讓「只匹配前幾個音節」的短詞拿走全部分數。
         */
        private fun tailAlignedCells(item: Lexicon, taps: List<GridTap>): Int {
                val syllables: List<String> = item.syllables.filter { it.isNotEmpty() }
                if (syllables.isEmpty()) return 0
                // 逐音節往前對，但**必須回溯**：同一個音節在音區鍵上可能佔 1 格（`gw` 一格）
                // 也可能佔 2 格（`g` + `w` 各一格）。貪心地「先試最短」會把後面音節的格位
                // 整體擠歪——實測「掂過碌蔗」會被算成只對上 7 格。所以窮舉每個音節的
                // 1..4 格切法，取「起點最靠前（吃掉最多格）」的那條。
                val cache: HashMap<Int, Int> = HashMap(syllables.size * 8)
                fun startOf(syllableIndex: Int, end: Int): Int {
                        if (syllableIndex < 0) return end
                        val key: Int = syllableIndex * (taps.size + 1) + end
                        val cached: Int? = cache[key]
                        if (cached != null) return cached
                        var best: Int = -1
                        for (cellCount in 1..LongPhraseIndex.MAX_CELLS_PER_SYLLABLE) {
                                val start: Int = end - cellCount
                                if (start < 0) break
                                if (!segmentFits(text = syllables[syllableIndex], taps = taps, from = start, to = end)) continue
                                val previous: Int = startOf(syllableIndex - 1, start)
                                if (previous >= 0 && (best < 0 || previous < best)) best = previous
                        }
                        cache[key] = best
                        return best
                }
                val start: Int = startOf(syllableIndex = syllables.size - 1, end = taps.size)
                if (start < 0) return 0
                return taps.size - start
        }

        /**
         * 某音素在格子內的「中心」座標，**必須與 UI 排版一致**。
         *
         * UI 是「行與列都等分」，所以字母坐在 25% / 75%（或三等分的 1/6、1/2、5/6）
         * 這組錨點上，換算成 ±1 的相對座標就是：
         *
         * - 1 個：正中
         * - 2 個：左／右
         * - 3 個：單字母排一行 → 左／中／右；否則上二下一（左上／右上／**下中**）
         * - 4 個：四角
         *
         * 若兩邊不一致，會出現「螢幕上字母明明在左邊、程式卻認為它在上面」的錯位，
         * 位置加權就變成瞎猜。
         */
        private fun tokenCenter(tokens: List<String>, index: Int): Pair<Float, Float> = when {
                tokens.size <= 1 -> 0f to 0f
                tokens.size == 2 -> if (index == 0) -0.5f to 0f else 0.5f to 0f
                // 3 個音素：單字母排「一行三等分」（-0.667 / 0 / 0.667），
                // 其餘「上二下一、下面居中」（-0.5,-0.5 / 0.5,-0.5 / 0,0.5）。
                tokens.size == 3 -> if (inlineUnigrams && isInlineSoundRow(tokens)) {
                        when (index) {
                                0 -> -0.667f to 0f
                                1 -> 0f to 0f
                                else -> 0.667f to 0f
                        }
                } else {
                        when (index) {
                                0 -> -0.5f to -0.5f
                                1 -> 0.5f to -0.5f
                                else -> 0f to 0.5f
                        }
                }
                else -> when (index % 4) {
                        0 -> -0.5f to -0.5f
                        1 -> 0.5f to -0.5f
                        2 -> -0.5f to 0.5f
                        else -> 0.5f to 0.5f
                }
        }

        /**
         * 一次點擊對「這一格裡某個音素」的傾向權重，範圍 [0, 1]。
         *
         * ## 舊版為什麼看不出效果
         *
         * 1. 死區 0.28×0.28 = 鍵寬鍵高各 56% 的中心區一律 0.5 分 —— 手指落在格子中間
         *    （絕大多數情況）完全沒有信號；
         * 2. 值域只有 0.5..1.0（差 0.5），乘上舊權重 15 才 7.5 分，一點詞頻差就蓋過去。
         *
         * ## 現行算法：意圖強度 × 相對位置
         *
         * - **相對位置**：這一格裡，離落點最近＝1、最遠＝0。只用「誰更近」，
         *   不受音素幾何散佈影響（按到格子角落時，絕對距離對所有音素都很遠，
         *   直接算距離會嚴重低估你的意圖）。
         * - **意圖強度**：落點離格子中心多遠（0 = 正中央，1 = 到達 [POSITION_FULL_RADIUS]）。
         *   強度 0 時所有音素一律 0.5 分（完全持平、排序不變），偏得越多差距拉得越開。
         *   因此不需要任何硬性死區，響應是連續的，不會「一過界就跳變」。
         * - 差距最大 [W_POSITION] 分，且**任何落點都不剔除音素、不改變候選集合**。
         */
        private fun relativeTokenScore(tokens: List<String>, tokenIndex: Int, biasX: Float, biasY: Float): Double {
                if (tokens.size <= 1) return NEUTRAL_POSITION_SCORE
                val strength: Double = (sqrt(biasX * biasX + biasY * biasY).toDouble() / POSITION_FULL_RADIUS).coerceIn(0.0, 1.0)
                if (strength <= 0.0) return NEUTRAL_POSITION_SCORE
                val index: Int = tokenIndex.coerceIn(0, tokens.size - 1)
                val distances: DoubleArray = DoubleArray(tokens.size) { position ->
                        val (cx, cy) = tokenCenter(tokens, position)
                        val dx: Double = (biasX - cx).toDouble()
                        val dy: Double = (biasY - cy).toDouble()
                        sqrt(dx * dx + dy * dy)
                }
                var nearest: Double = Double.MAX_VALUE
                var farthest: Double = 0.0
                for (distance in distances) {
                        if (distance < nearest) nearest = distance
                        if (distance > farthest) farthest = distance
                }
                val span: Double = farthest - nearest
                val relative: Double = if (span < DISTANCE_EPSILON) NEUTRAL_POSITION_SCORE
                else ((farthest - distances[index]) / span).coerceIn(0.0, 1.0)
                return NEUTRAL_POSITION_SCORE + strength * (relative - NEUTRAL_POSITION_SCORE)
        }

        /** 把候選的拼寫反推回「哪一格用了哪個音素」，供位置加權使用。 */
        private fun tokenPath(text: String, taps: List<GridTap>): List<TokenRef>? {
                val acc: ArrayList<TokenRef> = ArrayList(taps.size)
                fun walk(pulse: Int, position: Int): Boolean {
                        if (position == text.length && pulse == taps.size) return true
                        if (pulse >= taps.size || position >= text.length) return false
                        val tokens: List<String> = cells[taps[pulse].cellIndex]
                        for ((tokenIndex, token) in tokens.withIndex()) {
                                if (!text.startsWith(token, position)) continue
                                acc.add(TokenRef(pulse, tokenIndex))
                                if (walk(pulse + 1, position + token.length)) return true
                                acc.removeAt(acc.size - 1)
                        }
                        return false
                }
                return if (walk(0, 0)) acc else null
        }

        private class TokenRef(val pulseIndex: Int, val tokenIndex: Int)

        /**
         * 詞頻優先，但保證每個讀音至少有一個字進得來。
         *
         * 只按綜合分取前 N 條的話，冷門音節（cap、bon、daek…）的字全部排在限額外，
         * 左欄讀音也就列不出這個音節，等於「拼得出拼音卻沒有字」。
         * 因此前 N-64 條照綜合分，末 64 條留給每個讀音分數最高的那個字。
         */
        private fun withReadingCoverage(ordered: List<Lexicon>, limit: Int): List<Lexicon> {
                val mainCount: Int = maxOf(0, limit - READING_RESERVE)
                val head: List<Lexicon> = ordered.subList(0, mainCount)
                val covered: HashSet<String> = HashSet(mainCount * 2)
                for (item in head) covered.add(readingOf(item))
                val extras: ArrayList<Lexicon> = ArrayList(READING_RESERVE)
                val budget: Int = limit - mainCount
                for (item in ordered) {
                        if (extras.size >= budget) break
                        if (covered.add(readingOf(item))) extras.add(item)
                }
                if (extras.isEmpty()) return head
                return head + extras
        }

        private fun readingOf(lexicon: Lexicon): String =
                lexicon.romanization.filterNot { it.isCantoneseToneDigit }

        /** 首音節（去聲調），用於「保證每個音節都有字」的保底去重。 */
        private fun headSyllableOf(lexicon: Lexicon): String =
                lexicon.romanization.filterNot { it.isCantoneseToneDigit }.substringBefore(' ')

        //endregion

        //region 預覽（拆分音節邊界）

        /**
         * 預覽文字：按音節邊界分組，逐個附上已錄入的聲調，用中點分隔。
         * 例如 `mou · faan · jing`、`tin1 · hou2`。
         *
         * ## 為什麼要用候選的切分
         *
         * 早期版本用「貪心取詞頻最高的合法音節」自行切分，結果 `m`（唔）、`o`（哦）、
         * `u`（烏）、`a`（呀）、`n`（嗯）這些**單字母本身就是合法粵拼音節**、詞頻又極高，
         * 於是 `mou` 被切成 `m · o · u`，湊滿音節數後剩下的格位只能按首字母倒出來，
         * 預覽就變成一串 `m · o · o · b · a · n · z · a · n`，完全看不出音節。
         *
         * 現在只要已有候選，就直接採用**最優候選自己的音節**做邊界 —— 預覽與候選
         * 永遠一致，不會出現「預覽這樣切、候選那樣拼」的錯位。只有完全沒有候選
         * （只按了半個音節）時才退回「最長合法音節」貪心切分。
         */
        fun preview(
                taps: List<GridTap>,
                syllableCount: Int,
                toneBindings: Map<Int, Int>,
                topRomanization: String? = null
        ): String {
                if (taps.isEmpty()) return ""
                val letters: List<String> = syllableLettersOf(topRomanization)
                if (letters.isNotEmpty()) {
                        val aligned: AlignedPreview? = alignPreview(letters = letters, taps = taps, toneBindings = toneBindings)
                        if (aligned != null) {
                                val parts: ArrayList<String> = ArrayList(aligned.parts)
                                // 候選沒吃滿全部格位（例如已開始下一個音節）：尾巴照原樣接上。
                                if (aligned.consumed < taps.size) {
                                        parts.add(rawLetters(taps.subList(aligned.consumed, taps.size)))
                                }
                                return parts.joinToString(PREVIEW_SEPARATOR)
                        }
                }
                // 尚無候選：由長到短找第一個合法音節，避免切成一堆單字母。
                val parts: ArrayList<String> = ArrayList(maxOf(1, syllableCount))
                var cursor: Int = 0
                while (cursor < taps.size && parts.size < maxOf(1, syllableCount)) {
                        var best: String? = null
                        var bestLength: Int = 0
                        for (end in minOf(taps.size, cursor + maxSyllableLength) downTo (cursor + 1)) {
                                val slice: List<GridTap> = taps.subList(cursor, end)
                                val match: SyllableMatch? = matchSyllables(slice.map { cells[it.cellIndex] }, 0, slice.size).firstOrNull()
                                if (match != null) {
                                        best = match.text
                                        bestLength = end - cursor
                                        break
                                }
                        }
                        if (best == null || bestLength == 0) break
                        val index: Int = parts.size
                        parts.add(best + toneSuperscript(toneBindings[index]))
                        cursor += bestLength
                }
                if (parts.isEmpty()) return rawLetters(taps)
                if (cursor < taps.size) parts.add(rawLetters(taps.subList(cursor, taps.size)))
                return parts.joinToString(PREVIEW_SEPARATOR)
        }

        /** 把候選讀音拆成「去掉聲調記號的逐音節字母」，例如 `mou5 faan2 jing3` → [mou, faan, jing]。 */
        private fun syllableLettersOf(romanization: String?): List<String> {
                if (romanization.isNullOrEmpty()) return emptyList()
                return romanization.trim()
                        .split(' ')
                        .map { syllable -> syllable.filter { it.isLowercaseBasicLatinLetter } }
                        .filter { it.isNotEmpty() }
        }

        /** 預覽對齊結果：[parts] 是逐音節（含聲調）的文字，[consumed] 是吃掉的格位數。 */
        private class AlignedPreview(val parts: List<String>, val consumed: Int)

        /**
         * 把候選讀音的音節，逐一對回它消耗了哪幾格。
         *
         * 舊版用「每格取最長匹配音素」的貪心法推算尾巴起點，遇到
         * `aa` / `a` / `baa` 這類前綴重疊的音節就會錯位 —— 例如
         * `阿爸阿媽`（`aa · baa · aa · maa`，6 格）會被算成只吃掉 4 格，
         * 於是尾巴多冒出一個 `ma`，變成 `aa · baa · aa · maa · ma`。
         *
         * 現在改成**與查詢引擎完全相同的判定**：每個音節依序試 1～4 格，
         * 看哪個格位段剛好能拼出這個音節。對不上就回 [null]，讓呼叫方退回
         * 「最長合法音節」的保底切分，絕不會顯示出錯位的尾巴。
         */
        private fun alignPreview(
                letters: List<String>,
                taps: List<GridTap>,
                toneBindings: Map<Int, Int>
        ): AlignedPreview? {
                val parts: ArrayList<String> = ArrayList(letters.size + 1)
                var cursor: Int = 0
                for ((index, syllable) in letters.withIndex()) {
                        var used: Int = 0
                        for (cellsUsed in 1..LongPhraseIndex.MAX_CELLS_PER_SYLLABLE) {
                                val end: Int = cursor + cellsUsed
                                if (end > taps.size) break
                                if (segmentFits(text = syllable, taps = taps, from = cursor, to = end)) {
                                        used = cellsUsed
                                        break
                                }
                        }
                        if (used == 0) return null
                        parts.add(syllable + toneSuperscript(toneBindings[index]))
                        cursor += used
                }
                return AlignedPreview(parts, cursor)
        }

        /** 單一音節的字母串能否剛好用格位 [from, to) 拼出。 */
        private fun segmentFits(text: String, taps: List<GridTap>, from: Int, to: Int): Boolean {
                fun walk(letterIndex: Int, pulse: Int): Boolean {
                        if (letterIndex == text.length) return pulse == to
                        if (pulse >= to) return false
                        for (token in cells[taps[pulse].cellIndex]) {
                                if (!text.startsWith(token, letterIndex)) continue
                                if (walk(letterIndex + token.length, pulse + 1)) return true
                        }
                        return false
                }
                return walk(0, from)
        }

        /**
         * 尾巴（還沒成音節）原樣拼出，讓用戶看得到自己按了什麼。
         *
         * 一格有多個音素時，取「離落點最近」的那一個，不能永遠取第一個。
         * `b f` 同格時點右半邊是在打 `f`，若預覽一律顯示 `b`，
         * 使用者會以為自己的 f 沒按進去——實際上引擎兩條路都試過了，
         * 只是畫面回饋成 b，看起來就像「打到 f 就斷了」。
         */
        private fun rawLetters(taps: List<GridTap>): String =
                taps.joinToString(separator = "") { tap ->
                        val tokens: List<String> = cells[tap.cellIndex]
                        if (tokens.size <= 1) {
                                tokens.firstOrNull() ?: ""
                        } else {
                                val nearest: Int = tokens.indices.maxByOrNull { index ->
                                        relativeTokenScore(
                                                tokens = tokens,
                                                tokenIndex = index,
                                                biasX = tap.biasX,
                                                biasY = tap.biasY
                                        )
                                } ?: 0
                                tokens[nearest]
                        }
                }

        //endregion

        //region 音節枚舉與組合

        private class SyllableMatch(val text: String, val rank: Int)

        /** 枚舉 [from, to) 這段格位能拼出的**全部**合法音節，依詞頻排序，不截前 6。 */
        private fun matchSyllables(tokenSets: List<List<String>>, from: Int, to: Int): List<SyllableMatch> {
                val count: Int = to - from
                if (count <= 0 || count > maxSyllableLength) return emptyList()
                val found: HashMap<String, Int> = HashMap(8)
                val builder: StringBuilder = StringBuilder()
                var steps: Int = 0
                fun walk(index: Int) {
                        if (steps > MAX_EXPLORE_STEPS) return
                        if (index == to) {
                                steps += 1
                                val text: String = builder.toString()
                                val rank: Int? = syllableRank[text]
                                if (rank != null) {
                                        val existing: Int? = found[text]
                                        if (existing == null || rank < existing) found[text] = rank
                                }
                                return
                        }
                        for (token in tokenSets[index]) {
                                if (builder.length + token.length > maxSyllableLength) continue
                                builder.append(token)
                                walk(index + 1)
                                builder.setLength(builder.length - token.length)
                        }
                }
                walk(from)
                return found.entries.sortedBy { it.value }.map { SyllableMatch(it.key, it.value) }.take(MAX_SYLLABLES_ALL)
        }

        private class Combo(val text: String, val indices: IntArray, val cost: Double)

        /**
         * 依切分把各段音節做**最佳優先**組合：成本 = 各段音節常用度取對數之和，
         * 常用詞一定先被吐出來，不會像「索引和」枚舉那樣把「打電話／男朋友」擠到幾萬名外。
         */
        private fun combine(
                tokenSets: List<List<String>>,
                bounds: IntArray,
                cache: HashMap<Long, List<SyllableMatch>>,
                perPart: Int,
                budget: Int
        ): List<Combo>? {
                val parts: ArrayList<List<SyllableMatch>> = ArrayList(bounds.size - 1)
                for (index in 0 until bounds.size - 1) {
                        val from: Int = bounds[index]
                        val to: Int = bounds[index + 1]
                        val key: Long = from.toLong() * 100L + to.toLong()
                        val all: List<SyllableMatch> = cache.getOrPut(key) { matchSyllables(tokenSets, from, to) }
                        if (all.isEmpty()) return null
                        parts.add(if (all.size > perPart) all.subList(0, perPart) else all)
                }
                val dimensions: Int = parts.size
                val ranks: Array<DoubleArray> = Array(dimensions) { dimension ->
                        DoubleArray(parts[dimension].size) { position ->
                                ln((parts[dimension][position].rank).toDouble() + 1.0)
                        }
                }
                val result: ArrayList<Combo> = ArrayList(minOf(budget, 256))
                val queue: PriorityQueue<Combo> = PriorityQueue(compareBy<Combo> { it.cost })
                val visited: HashSet<Long> = HashSet()
                val startIndices: IntArray = IntArray(dimensions)
                val startCost: Double = (0 until dimensions).sumOf { ranks[it][0] }
                queue.add(Combo(text = buildPhrase(parts, startIndices), indices = startIndices, cost = startCost))
                visited.add(encode(startIndices))
                while (queue.isNotEmpty() && result.size < budget) {
                        val combo: Combo = queue.poll() ?: break
                        result.add(combo)
                        for (dimension in 0 until dimensions) {
                                val position: Int = combo.indices[dimension]
                                if (position + 1 >= parts[dimension].size) continue
                                val nextIndices: IntArray = combo.indices.copyOf()
                                nextIndices[dimension] = position + 1
                                if (!visited.add(encode(nextIndices))) continue
                                val nextCost: Double = combo.cost - ranks[dimension][position] + ranks[dimension][position + 1]
                                queue.add(Combo(text = buildPhrase(parts, nextIndices), indices = nextIndices, cost = nextCost))
                        }
                }
                return result.ifEmpty { null }
        }

        private fun buildPhrase(parts: List<List<SyllableMatch>>, indices: IntArray): String {
                val builder: StringBuilder = StringBuilder(MAX_PHRASE_LETTERS)
                for (dimension in indices.indices) {
                        val syllable: SyllableMatch = parts[dimension][indices[dimension]]
                        if (builder.length + syllable.text.length > MAX_PHRASE_LETTERS) return TOO_LONG
                        builder.append(syllable.text)
                }
                return builder.toString()
        }

        private fun encode(indices: IntArray): Long {
                var value: Long = 0L
                for (index in indices) value = value * 256L + index
                return value
        }

        /** 把多份清單輪流各取一個合併，避免排在前面的清單壟斷整份額度。 */
        private fun <T> roundRobin(lists: List<List<T>>, limit: Int): List<T> {
                if (lists.isEmpty()) return emptyList()
                val result: ArrayList<T> = ArrayList(minOf(limit, 1024))
                val seen: HashSet<T> = HashSet()
                val deepest: Int = lists.maxOf { it.size }
                var round: Int = 0
                while (round < deepest && result.size < limit) {
                        for (list in lists) {
                                val item: T = list.getOrNull(round) ?: continue
                                if (seen.add(item)) {
                                        result.add(item)
                                        if (result.size >= limit) break
                                }
                        }
                        round += 1
                }
                return result
        }

        /** 每個音節段最多取幾個候選音節；單音節全留，避免 tin / caa 被砍。 */
        private fun syllablesPerPart(parts: Int): Int = when (parts) {
                1 -> Int.MAX_VALUE
                2 -> 48
                else -> 128
        }

        private fun maxSpellPerQuery(syllableCount: Int): Int =
                if (syllableCount >= 3) MAX_SPELL_PER_QUERY_LONG else MAX_SPELL_PER_QUERY

        /**
         * 把一段格位切成 [parts] 個音節的所有邊界組合；回傳陣列長度 = parts + 1。
         *
         * 每段格位數限制在 [1, [LongPhraseIndex.MAX_CELLS_PER_SYLLABLE]]：
         * 一個粵拼音節最多三個音素（`gw + aa + ng`、`ng + aa + ng`），
         * 不放這個約束的話，22 格輸入會枚舉出「一段吃七格」這種不可能的切分。
         */
        private fun splits(size: Int, parts: Int): List<IntArray> {
                val minCells: Int = 1
                val maxCells: Int = LongPhraseIndex.MAX_CELLS_PER_SYLLABLE
                if (parts > size) return emptyList()
                if (parts * minCells > size) return emptyList()
                if (parts * maxCells < size) return emptyList()
                val result: ArrayList<IntArray> = ArrayList()
                val boundaries: ArrayList<Int> = ArrayList()
                boundaries.add(0)
                fun walk(start: Int, remaining: Int) {
                        if (remaining == 1) {
                                val tail: Int = size - start
                                if (tail in minCells..maxCells) {
                                        boundaries.add(size)
                                        result.add(boundaries.toIntArray())
                                        boundaries.removeAt(boundaries.size - 1)
                                }
                                return
                        }
                        val from: Int = start + minCells
                        val to: Int = minOf(start + maxCells, size - (remaining - 1) * minCells)
                        for (cut in from..to) {
                                boundaries.add(cut)
                                walk(start = cut, remaining = remaining - 1)
                                boundaries.removeAt(boundaries.size - 1)
                        }
                }
                walk(start = 0, remaining = parts)
                return result
        }

        //endregion

        //region 查庫

        /** 按完整拼寫精確查詞庫；`spell` 是字母逐位乘 100 累加的 Long。 */
        /**
         * 兜底：取第一個音節能拼出的單字，按詞頻由前到後。
         *
         * 音區查詞是按「音節數 = 字數」精確匹配的：輸入了 7 格、切成 3 個音節，
         * 就只查三字詞。詞庫剛好沒有這個三字詞時，候選裡只剩一些吃滿格位的長詞，
         * 單字一個都不出現 —— 使用者看到的就是「出不來、也不讓我選字」。
         *
         * 這個方法把第一音節的常用單字撈出來，讓呼叫方接在長詞後面當退路：
         * 選掉第一個字，剩下的格位還能繼續打。
         */
        fun headSingles(taps: List<GridTap>, limit: Int = 4): List<Lexicon> {
                if (taps.isEmpty()) return emptyList()
                val matches: ArrayList<SyllableMatch> = ArrayList()
                val top: Int = minOf(taps.size, LongPhraseIndex.MAX_CELLS_PER_SYLLABLE)
                for (end in 1..top) {
                        matches.addAll(matchSyllables(taps.subList(0, end).map { cells[it.cellIndex] }, 0, end))
                }
                if (matches.isEmpty()) return emptyList()
                val phrases: List<String> = matches.distinctBy { it.text }.map { it.text }
                return queryWords(phrases = phrases, charCount = 1, pulseCount = taps.size).take(limit)
        }

        private fun queryWords(phrases: Collection<String>, charCount: Int, pulseCount: Int): List<Lexicon> {
                if (phrases.isEmpty()) return emptyList()
                val codes: List<Long> = phrases.mapNotNull { spellCode(it) }.distinct().take(MAX_SPELL_PER_QUERY_LONG)
                if (codes.isEmpty()) return emptyList()
                // 多音節查詢同時撈 char_count = 1：有一批計量用字本身一個字、讀音卻寫成兩個音節。
                val charCounts: String = if (charCount > 1) "$charCount, 1" else "$charCount"
                val command = "SELECT id, word, romanization FROM lexicon_core " +
                        "WHERE spell IN (${codes.joinToString(separator = ",")}) AND char_count IN ($charCounts) " +
                        "ORDER BY id LIMIT $MAX_WORDS_PER_SYLLABLE_COUNT;"
                val items: MutableList<Lexicon> = mutableListOf()
                // spell 超過 9 個字母會 64 位回繞，查回來後按拼寫再核一次，避免撞碼混入。
                val expected: HashSet<String> = HashSet(phrases)
                Elephant.sharedDatabase.rawQuery(command, null).use { cursor ->
                        while (cursor.moveToNext()) {
                                val word: String = cursor.getString(1) ?: continue
                                val romanization: String = cursor.getString(2) ?: continue
                                val mark: String = romanization.filterNot { it.isCantoneseToneDigit }
                                val input: String = mark.filterNot { it.isSpace }
                                if (input !in expected) continue
                                items.add(
                                        Lexicon(
                                                text = word,
                                                romanization = romanization,
                                                input = input,
                                                inputCount = pulseCount,
                                                mark = mark,
                                                number = cursor.getInt(0)
                                        )
                                )
                        }
                }
                return items
        }

        private fun spellCode(syllable: String): Long? {
                if (syllable.isEmpty() || syllable.length > MAX_PHRASE_LETTERS) return null
                var code: Long = 0L
                for (letter in syllable) {
                        if (letter !in 'a'..'z') return null
                        code = code * 100L + (letter - 'a' + 20).toLong()
                }
                return code
        }

        //endregion

        private companion object {

        // 排序權重（單位＝「詞庫詞頻分」的同一把尺）。
        //
        // 量級校準的依據：詞頻項 `W_PHRASE * phraseScore` 的值域是 0..72，
        // 但兩個候選之間實際差多少取決於 id 的對數差 —— id 相差 3 倍約差 3.3 分、
        // 相差 10 倍約差 11 分。
        //
        // 位置項值域 0..40（第二次上調：28 → 40）：大按鍵版把鍵面放大了約三成，
        // 同樣的「偏一點」換算成歸一化座標後信號更細，28 分在實機上仍偏鈍；
        // 40 分＋「半徑 0.45 就給滿」讓一次明確偏向壓得過 10 倍左右的詞頻差，
        // 而落點正中時各音素等距、全部 0.5、**排序完全不變**（容錯由「不剔除候選」保證）。
        private const val W_PHRASE: Double = 60.0
        private const val W_TONE: Double = 32.0
        private const val W_POSITION: Double = 40.0
        private const val W_MEMORY: Double = 20.0

        /**
         * 長匹配權重：候選「從輸入末尾起完全吻合的格數佔比」乘以這個係數。
         *
         * 取值比 [W_PHRASE] 的整個值域（0..72）還大，這是刻意的：
         * 需求是「長匹配優先於短匹配」——吃掉 11 格的成語必須排在
         * 「只吃掉前 9 格、後面全是猜的」短詞前面，光靠字數加成（0.04/字）拉不開差距。
         * 只對**完全吻合**的格位計分，猜出來的部分不計，所以不會出現
         * 「猜得越多排得越前」的反向效果。
         */
        private const val W_LONG_MATCH: Double = 110.0
        private const val MAX_LEXICON_ID: Double = 300_000.0

        /** 位置項裡「平均」與「最差那次點擊」各佔的比重：避免多音節被平均稀釋。 */
        private const val POSITION_MEAN_SHARE: Double = 0.6

        /** 位置權重的中性值：落點在正中央、或無法反推音素路徑時使用，代表「不偏好任何音素」。 */
        private const val NEUTRAL_POSITION_SCORE: Double = 0.5

        /**
         * 落點離格子中心超過這個半徑，位置傾向就給到滿。
         *
         * 與音素中心的 ±0.5 佈局對齊，但略收緊到 0.45：讓「偏到一半」就能拿到較高分，
         * 不必真的推到鍵角（推到鍵角在實機上很容易滑出鍵面）。
         */
        private const val POSITION_FULL_RADIUS: Double = 0.45

        /** 各音素到落點距離差小於此值時視為等距，權重全部持平。 */
        private const val DISTANCE_EPSILON: Double = 0.02

        private const val MAX_SYLLABLES_ALL: Int = 200
        private const val MAX_PHRASE_LETTERS: Int = 24
        private const val MAX_SPELL_PER_QUERY: Int = 6_000
        private const val MAX_SPELL_PER_QUERY_LONG: Int = 20_000
        private const val MAX_WORDS_PER_SYLLABLE_COUNT: Int = 4_000
        private const val MAX_EXPLORE_STEPS: Int = 20_000

        /** 退格查庫最多試幾個音節邊界：夠退回上一個完整的詞，又不會退到單字上白等。 */
        private const val MAX_BACKOFF_TRIES: Int = 6
        /**
         * 走「枚舉切分 + spell 查庫」的音節數上限。
         *
         * 1～3 音節切分數少、`spell` 也塞得下（≤ 21 個字母），枚舉可靠且快；
         * 4 音節以上交給 [LongPhraseIndex]。這個分界線同時解決了兩件事：
         * 組合爆炸（22 格曾飆到 7 秒）與長詞拼寫超出 `spell` 精度。
         */
        private const val MAX_ENUMERATED_SYLLABLES: Int = 3
        private const val CANDIDATE_LIMIT: Int = 320
        private const val READING_RESERVE: Int = 64
        /**
         * 音節之間的分隔符。
         *
         * 原本用「空格＋間隔號＋空格」串起來：間隔號在中文字體裡是「居中大圓點」，
         * 加上兩側空格，上屏後看起來是 `ng · zn` 這種又稀又散的排法，非常顯眼。
         * 粵拼本身就用空格分音節，所以直接留一個空格——邊界一樣清楚，畫面乾淨得多，
         * 也和候選欄的 `nei5 hou2` 寫法一致。
         */
        private const val PREVIEW_SEPARATOR: String = " "
        private const val TOO_LONG: String = "\u0000"
        }
}
