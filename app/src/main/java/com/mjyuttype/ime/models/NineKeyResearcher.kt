package com.mjyuttype.ime.models

import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.isActive
import com.mjyuttype.ime.Elephant
import com.mjyuttype.ime.extensions.isSpace
import com.mjyuttype.ime.extensions.negative
import com.mjyuttype.ime.extensions.strippedTones
import com.mjyuttype.ime.presets.PresetCharacter
import com.mjyuttype.ime.presets.PresetString

object NineKeyResearcher {

        private suspend fun isActive(): Boolean = currentCoroutineContext().isActive

        suspend fun suggest(combos: List<KeypadCombo>, segmentation: NineKeySegmentation): List<Lexicon> {
                val shouldProcessSlices: Boolean = (segmentation.firstOrNull()?.firstOrNull()?.alias?.size ?: 0) == 0
                return if (shouldProcessSlices) {
                        processSlices(combos = combos)
                } else {
                        search(combos = combos, segmentation = segmentation)
                }
        }

        private suspend fun processSlices(combos: List<KeypadCombo>, limit: Int? = null): List<Lexicon> {
                if (combos.isEmpty()) return emptyList()
                return (combos.size downTo 1).flatMap { number ->
                        if (isActive().negative) return@flatMap emptyList<Lexicon>()
                        if (number > Researcher.MAX_CHAR_COUNT) return@flatMap emptyList<Lexicon>()
                        val head: List<KeypadCombo> = combos.take(number)
                        // 同時查「首字母錨點」與「完整拼碼」。只查錨點時，同首字母的字詞
                        // 多的時候單字會被擠出默認上限（例如 wan 查不到「云」）。
                        val byAnchors: List<Lexicon> = anchorsMatch(combos = head, limit = limit)
                        val bySpell: List<Lexicon> = spellMatchAnyComplexity(combos = head, limit = limit)
                        (byAnchors + bySpell).distinct()
                }
        }

        private suspend fun search(combos: List<KeypadCombo>, segmentation: NineKeySegmentation, limit: Int? = null): List<Lexicon> {
                if (isActive().negative) return emptyList()
                val inputLength: Int = combos.size
                if (inputLength <= 1) return anchorsMatch(combos = combos, limit = limit)
                val anchorsMatched = anchorsMatch(combos = combos, limit = limit)
                val queried = query(inputLength = inputLength, segmentation = segmentation, limit = limit)
                val fetched: List<Lexicon> = run {
                        val idealQueried = queried.filter { it.inputCount == inputLength }.sortedBy { it.number }.distinct()
                        val notIdealQueried = queried.filter { it.inputCount < inputLength }.sorted().distinct()
                        val extra: List<Lexicon> = if (idealQueried.isNotEmpty()) emptyList() else ExtraEntry.nineKeySearch(combos = combos)
                        (idealQueried + extra + anchorsMatched.take(4) + notIdealQueried).distinct()
                }
                val firstInputCount: Int = fetched.firstOrNull()?.inputCount
                        ?: return processSlices(combos = combos, limit = limit)
                if (firstInputCount >= inputLength) return fetched
                val tailCombos: List<KeypadCombo> = combos.drop(firstInputCount)
                val tailSegmentation: NineKeySegmentation = NineKeySegmenter.segment(combos = tailCombos)
                val tailLexicons: List<Lexicon> = search(combos = tailCombos, segmentation = tailSegmentation, limit = 20)
                if (tailLexicons.isEmpty()) return fetched
                // 拼尾巴只在「兩頭都是常用詞」時才做。
                //
                // 同一個拼碼底下總有生僻字和冷門詞。讓它們參與拼接，就會拼出
                // 詞庫裡根本沒有、也沒人看得懂的組合，使用者還以為是詞庫壞了。
                // 所以頭和尾都要在 [COMMON_WORD_LIMIT] 以內，而且至少兩個字——
                // 單字碰巧同碼的機率高得多，拿單字去接尾巴就會湊出讀不通的東西。
                val headPool: List<Lexicon> = fetched.filter { it.inputCount == firstInputCount }
                val head: Lexicon = headPool
                        .filter { it.text.length >= 2 && it.number <= COMMON_WORD_LIMIT }
                        .maxWithOrNull(compareBy<Lexicon> { it.text.length }.thenByDescending { it.number })
                        ?: return fetched
                val tail: Lexicon = tailLexicons
                        .filter { it.text.length >= 2 && it.number <= COMMON_WORD_LIMIT }
                        .minByOrNull { it.number }
                        ?: return fetched
                // 拼出來的東西是「臨時湊的」，不是詞庫裡真有的詞，排位不能壓過真詞。
                // 兩段都夠常用，湊起來也未必說得通：「月餅」+「少將」就是一條誰都
                // 看不懂的組合，排在第一條反而把真正的四字詞擠掉。所以真詞（兩字以上）
                // 排前面，湊出來的緊跟其後，單字墊底。
                val concatenated: List<Lexicon> = listOfNotNull(head + tail)
                        .sorted()
                        .take(1)
                return fetched.filter { it.text.length >= 2 } + concatenated + fetched.filter { it.text.length < 2 }
        }

        private suspend fun query(inputLength: Int, segmentation: NineKeySegmentation, limit: Int? = null): List<Lexicon> {
                val idealSchemes = segmentation.filter { it.schemeLength == inputLength }
                return if (idealSchemes.isEmpty()) {
                        segmentation.flatMap { scheme -> perform(scheme = scheme, limit = limit) }
                } else {
                        idealSchemes.flatMap { scheme ->
                                when (scheme.size) {
                                        0 -> emptyList()
                                        1 -> perform(scheme = scheme, limit = limit)
                                        else -> (scheme.size downTo 1).flatMap { number -> perform(scheme = scheme.take(number), limit = limit) }
                                }
                        }
                }
        }

        private suspend fun perform(scheme: NineKeyScheme, limit: Int? = null): List<Lexicon> {
                if (isActive().negative || (scheme.size > Researcher.MAX_CHAR_COUNT)) return emptyList()
                val containsIrregular: Boolean = scheme.any { it.isIrregular }
                return if (containsIrregular) {
                        serialMatch(keys = scheme.serialOriginKeys, complexity = scheme.complexity, limit = limit)
                } else {
                        spellMatch(combos = scheme.originCombos, complexity = scheme.complexity, limit = limit)
                }
        }

        fun anchorsMatch(combos: List<KeypadCombo>, limit: Int? = null): List<Lexicon> {
                val charCount: Long = combos.size.toLong()
                if (charCount > Researcher.MAX_CHAR_COUNT) return emptyList()
                val anchorsCode: Long = combos.decimalCombinedCode
                // 默認上限從 80 放寬到 300：粵拼同首字母的字很多，
                // 80 條會把常用單字（如 wan → 云）擠出列表。
                val limitValue: Long = limit?.toLong() ?: 300L
                val items: MutableList<Lexicon> = mutableListOf()
                val command: String = "SELECT rowid, word, romanization FROM lexicon_core WHERE anchors_9key = $anchorsCode AND char_count = $charCount ORDER BY rowid LIMIT $limitValue;"
                Elephant.sharedDatabase.rawQuery(command, null).use { cursor ->
                        while (cursor.moveToNext()) {
                                val number = cursor.getInt(0)
                                val word = cursor.getString(1)
                                val romanization = cursor.getString(2)
                                val anchors = romanization.split(PresetCharacter.SPACE).mapNotNull { it.firstOrNull() }
                                val anchorText = anchors.joinToString(separator = PresetString.EMPTY)
                                val instance = Lexicon(text = word, romanization = romanization, input = anchorText, mark = anchorText, number = number)
                                items.add(instance)
                        }
                }
                return items
        }

        fun spellMatch(combos: List<KeypadCombo>, complexity: Long, input: String? = null, mark: String? = null, limit: Int? = null): List<Lexicon> {
                val code: Long = combos.decimalCombinedCode
                val complexityValue: Long = complexity
                val limitValue: Long = limit?.toLong() ?: 800L
                val items: MutableList<Lexicon> = mutableListOf()
                val command: String = "SELECT rowid, word, romanization FROM lexicon_core WHERE spell_9key = $code AND complexity = $complexityValue ORDER BY rowid LIMIT $limitValue;"
                Elephant.sharedDatabase.rawQuery(command, null).use { cursor ->
                        while (cursor.moveToNext()) {
                                val number = cursor.getInt(0)
                                val word = cursor.getString(1)
                                val romanization = cursor.getString(2)
                                val markText: String = mark ?: romanization.strippedTones()
                                val inputText: String = input ?: markText.filterNot { it.isSpace }
                                val instance = Lexicon(text = word, romanization = romanization, input = inputText, mark = markText, number = number)
                                items.add(instance)
                        }
                }
                return items
        }

        /**
         * 按完整九鍵拼碼查詢，不限 complexity。
         *
         * 單字的 anchors_9key 只存「首字母」碼（云 wan4 → 9），所以按首字母查會落進
         * 幾千條的大池子裡，被上限截斷就丟字（wan 開頭單字 5891 個，云 排第 201）。
         * 而 spell_9key 存的是完整拼碼（云 → 926），與輸入 wan 的碼 926 精確相等，
         * 結果集只有幾百條，既快又不丟字。這是修復「選音後候選變少」的關鍵。
         */
        fun spellMatchAnyComplexity(combos: List<KeypadCombo>, limit: Int? = null): List<Lexicon> {
                if (combos.isEmpty()) return emptyList()
                val code: Long = combos.decimalCombinedCode
                val limitValue: Long = limit?.toLong() ?: -1L
                val items: MutableList<Lexicon> = mutableListOf()
                val command: String = "SELECT rowid, word, romanization FROM lexicon_core WHERE spell_9key = $code ORDER BY rowid LIMIT $limitValue;"
                Elephant.sharedDatabase.rawQuery(command, null).use { cursor ->
                        while (cursor.moveToNext()) {
                                val number = cursor.getInt(0)
                                val word = cursor.getString(1)
                                val romanization = cursor.getString(2)
                                val markText: String = romanization.strippedTones()
                                val inputText: String = markText.filterNot { it.isSpace }
                                val instance = Lexicon(text = word, romanization = romanization, input = inputText, mark = markText, number = number)
                                items.add(instance)
                        }
                }
                return items
        }

        fun serialMatch(keys: List<VirtualInputKey>, complexity: Long, input: String? = null, mark: String? = null, limit: Int? = null): List<Lexicon> {
                val spell: Long = keys.conjoinedCode
                val complexityValue: Long = complexity
                val limitValue: Long = limit?.toLong() ?: 800L
                val items: MutableList<Lexicon> = mutableListOf()
                val command: String = "SELECT rowid, word, romanization FROM lexicon_core WHERE spell = $spell AND complexity = $complexityValue ORDER BY rowid LIMIT $limitValue;"
                Elephant.sharedDatabase.rawQuery(command, null).use { cursor ->
                        while (cursor.moveToNext()) {
                                val number = cursor.getInt(0)
                                val word = cursor.getString(1)
                                val romanization = cursor.getString(2)
                                val markText: String = mark ?: romanization.strippedTones()
                                val inputText: String = input ?: markText.filterNot { it.isSpace }
                                val instance = Lexicon(text = word, romanization = romanization, input = inputText, mark = markText, number = number)
                                items.add(instance)
                        }
                }
                return items
        }

        /**
         * 能參與「首尾拼接」的常用詞上限（詞庫編號，越小越常用）。
         *
         * 四萬以內大致是日常書面語和口語詞；再往後就是只在專業書和古籍裡
         * 出現的冷字冷詞。讓它們參與拼接，只會拼出使用者看不懂的生造詞。
         */
        private const val COMMON_WORD_LIMIT: Int = 40000
}
