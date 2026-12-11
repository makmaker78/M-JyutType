package com.mjyuttype.ime.models

import android.database.sqlite.SQLiteStatement
import com.mjyuttype.ime.CharacterStandard
import com.mjyuttype.ime.Elephant

object Converter {
        fun dispatch(
                memory: List<Lexicon>,
                defined: List<Lexicon>,
                texts: List<Lexicon>,
                symbols: List<Lexicon>,
                queried: List<Lexicon>,
                commentForm: RomanizationForm,
                charset: CharacterStandard,
                sessionState: Long
        ): List<Candidate> {
                val idealMemory = memory.filter { it.isIdealInputMemory }
                val notIdealMemory = memory.filter { it.isNotIdealInputMemory }
                val chained: MutableList<Lexicon> = if (idealMemory.isEmpty()) queried.toMutableList() else queried.filterNot { it.isCompound }.toMutableList()
                for (entry in notIdealMemory.reversed()) {
                        val index = chained.indexOfFirst { it.inputCount <= entry.inputCount }
                        if (index >= 0) {
                                chained.add(index = index, element = entry)
                        } else {
                                chained.add(entry)
                        }
                }
                // 以前选过的字最多提前三筆。舊版把 idealMemory 全部塞到列表頭部，
                // 用久了就變成「過去選過的字永遠霸佔前幾格」，詞庫本來靠前的常用字
                // 被擠到要滑動才看得到（例如 joeng/loeng 同碼時「梁」）。
                // 其餘歷史詞若詞庫結果已包含就不重複插入，缺失的補在前三筆之後。
                val leadingMemory = idealMemory.take(3)
                chained.addAll(index = 0, elements = defined + texts + leadingMemory)
                val insertAt = (defined.size + texts.size + leadingMemory.size).coerceAtMost(chained.size)
                for (entry in idealMemory.drop(3)) {
                        if (chained.none { it.text == entry.text && it.romanization == entry.romanization }) {
                                chained.add(index = insertAt, element = entry)
                        }
                }
                for (symbol in symbols.reversed()) {
                        val index = chained.indexOfFirst { it.isCantonese && it.text == symbol.attached && it.romanization == symbol.romanization }
                        if (index >= 0) {
                                chained.add(index = index + 1, element = symbol)
                        }
                }
                return transformed(lexicons = chained, commentForm = commentForm, charset = charset, sessionState = sessionState)
        }

        fun transformed(lexicons: List<Lexicon>, commentForm: RomanizationForm, charset: CharacterStandard, sessionState: Long): List<Candidate> {
                when (charset) {
                        CharacterStandard.Preset, CharacterStandard.Custom, CharacterStandard.Etymology, CharacterStandard.OpenCC -> {
                                return lexicons.map { Candidate(lexicon = it, commentForm = commentForm, sessionState = sessionState) }.distinct()
                        }
                        CharacterStandard.Inherited, CharacterStandard.HongKong, CharacterStandard.Taiwan, CharacterStandard.AncientBooksPublishing -> {
                                val command = "SELECT IFNULL((SELECT target FROM ${charset.variantTableName} WHERE source = ? LIMIT 1), 0) AS code_point;"
                                val statement = Elephant.sharedDatabase.compileStatement(command)
                                val entries = lexicons.map { lexicon ->
                                        if (lexicon.isNotCantonese) return@map Candidate(lexicon = lexicon, commentForm = commentForm, sessionState = sessionState)
                                        val codes = lexicon.text.codePoints().map { variantMatch(it, statement) }
                                        val convertedText = buildString { codes.forEachOrdered { appendCodePoint(it) } }
                                        return@map Candidate(text = convertedText, lexicon = lexicon, commentForm = commentForm, sessionState = sessionState)
                                }.distinct()
                                statement.close()
                                return entries
                        }
                        CharacterStandard.PrcGeneral -> {
                                val command = "SELECT IFNULL((SELECT target FROM ${charset.variantTableName} WHERE source = ? LIMIT 1), 0) AS code_point;"
                                val statement = Elephant.sharedDatabase.compileStatement(command)
                                val entries = TailoredConverter.transformed(lexicons = lexicons, commentForm = commentForm, sessionState = sessionState, statement = statement)
                                statement.close()
                                return entries
                        }
                        CharacterStandard.Mutilated -> {
                                val command = "SELECT IFNULL((SELECT target FROM ${charset.variantTableName} WHERE source = ? LIMIT 1), 0) AS code_point;"
                                val statement = Elephant.sharedDatabase.compileStatement(command)
                                val entries = Simplifier.transformed(lexicons = lexicons, commentForm = commentForm, sessionState = sessionState, statement = statement)
                                statement.close()
                                return entries
                        }
                }
        }
        private fun variantMatch(code: Int, statement: SQLiteStatement): Int {
                statement.clearBindings()
                statement.bindLong(1, code.toLong())
                val target = statement.simpleQueryForLong()
                return if (target < 1) code else target.toInt()
        }
}

private val CharacterStandard.variantTableName: String
        get() = when (this) {
                CharacterStandard.Inherited -> "variant_old"
                CharacterStandard.HongKong -> "variant_hk"
                CharacterStandard.Taiwan -> "variant_tw"
                CharacterStandard.PrcGeneral -> "variant_prc"
                CharacterStandard.AncientBooksPublishing -> "variant_abp"
                CharacterStandard.Mutilated -> "variant_sim"
                else -> "variant_hk"
        }
