package com.mjyuttype.ime.lexicon

import android.content.Context
import com.mjyuttype.ime.Elephant
import com.mjyuttype.ime.extensions.characterCount
import com.mjyuttype.ime.memory.MemoryLexicon
import java.io.File

/**
 * 增量词库的解析、写入与本地留底。
 *
 * 设计要点：
 * 1. 词条格式与编译期词库 `jyutping.txt` 完全一致：`词条<TAB>粤拼`，多音节用空格分隔。
 * 2. 写入使用 `INSERT ... SELECT ... WHERE NOT EXISTS`，天然幂等，重复执行不会产生重复词条。
 * 3. 编码字段（char_count / complexity / anchors / spell / anchors_9key / spell_9key）
 *    复用 [MemoryLexicon.new]，与运行时候选查询使用的编码完全同源。
 * 4. 已应用的词条会写一份到 App 私有目录，APK 升级重建主库后自动重放，不会丢失。
 */
object IncrementalLexiconStore {

        private const val CACHE_FILENAME: String = "incremental_lexicon.tsv"
        private const val MAX_ENTRIES: Int = 20000
        private const val MAX_SCAN_LINES: Int = MAX_ENTRIES * 3
        private const val MAX_CHAR_COUNT: Int = 9
        private const val MAX_CACHE_BYTES: Long = 4L * 1024 * 1024

        data class Entry(val word: String, val romanization: String)

        /**
         * 解析词包文本，逐行校验，非法行直接跳过（不会让整包失败）。
         *
         * 合法行必须满足：
         * - 恰好两段，制表符分隔
         * - 词条非空，字符数（按 code point）不超过 9
         * - 粤拼只含 a-z、0-9、空格
         * - 音节数等于词条字数（保证与词库的 complexity 编码对齐）
         */
        fun parse(text: String): List<Entry> {
                val result: ArrayList<Entry> = ArrayList()
                var scanned: Int = 0
                for (raw in text.lineSequence()) {
                        scanned += 1
                        if (scanned > MAX_SCAN_LINES) break
                        val line: String = raw.trim()
                        if (line.isEmpty() || line.startsWith("#")) continue
                        val parts: List<String> = line.split('\t')
                        if (parts.size != 2) continue
                        val word: String = parts[0].trim()
                        val romanization: String = parts[1].trim().lowercase()
                        if (word.isEmpty() || word.characterCount > MAX_CHAR_COUNT) continue
                        if (romanization.isEmpty()) continue
                        if (romanization.any { !(it in 'a'..'z' || it in '0'..'9' || it == ' ') }) continue
                        if (word.any { it.isISOControl() }) continue
                        val syllables: List<String> = romanization.split(' ').filter { it.isNotEmpty() }
                        if (syllables.isEmpty() || syllables.size != word.characterCount) continue
                        result.add(Entry(word = word, romanization = syllables.joinToString(separator = " ")))
                        if (result.size >= MAX_ENTRIES) break
                }
                return result.distinctBy { it.word to it.romanization }
        }

        /**
         * 把词条追加进主词库。
         * @return 实际新增的条数；已存在的词条会被跳过。
         */
        fun apply(entries: List<Entry>): Int {
                if (entries.isEmpty()) return 0
                if (Elephant.isReady.not()) return 0
                val database = Elephant.sharedDatabase
                if (database.isOpen.not() || database.isReadOnly) return 0
                var inserted: Int = 0
                database.beginTransaction()
                try {
                        val command: String = "INSERT INTO lexicon_core (word, romanization, char_count, complexity, anchors, spell, anchors_9key, spell_9key) " +
                                "SELECT ?, ?, ?, ?, ?, ?, ?, ? " +
                                "WHERE NOT EXISTS (SELECT 1 FROM lexicon_core WHERE word = ? AND romanization = ?);"
                        database.compileStatement(command).use { statement ->
                                for (entry in entries) {
                                        val lexicon: MemoryLexicon = MemoryLexicon.new(word = entry.word, romanization = entry.romanization)
                                        statement.clearBindings()
                                        statement.bindString(1, lexicon.word)
                                        statement.bindString(2, lexicon.romanization)
                                        statement.bindLong(3, lexicon.charCount.toLong())
                                        statement.bindLong(4, lexicon.complexity)
                                        statement.bindLong(5, lexicon.anchors)
                                        statement.bindLong(6, lexicon.spell)
                                        statement.bindLong(7, lexicon.nineKeyAnchors)
                                        statement.bindLong(8, lexicon.nineKeySpell)
                                        statement.bindString(9, lexicon.word)
                                        statement.bindString(10, lexicon.romanization)
                                        if (statement.executeInsert() > 0L) inserted += 1
                                }
                        }
                        database.setTransactionSuccessful()
                } finally {
                        database.endTransaction()
                }
                return inserted
        }

        /** 把已应用的词条写到私有目录，作为 APK 升级后重建主库时的重放来源。 */
        fun saveCache(context: Context, entries: List<Entry>) {
                if (entries.isEmpty()) return
                try {
                        val target: File = File(context.filesDir, CACHE_FILENAME)
                        val temporary: File = File(context.filesDir, "$CACHE_FILENAME.tmp")
                        val content: String = entries.joinToString(separator = "\n") { "${it.word}\t${it.romanization}" }
                        temporary.writeText(content, Charsets.UTF_8)
                        if (target.exists()) target.delete()
                        temporary.renameTo(target)
                } catch (_: Throwable) {
                        // 留底失败不影响本次词库更新，下次会重新下载。
                }
        }

        fun loadCache(context: Context): List<Entry> {
                return try {
                        val file: File = File(context.filesDir, CACHE_FILENAME)
                        if (file.exists().not() || file.length() > MAX_CACHE_BYTES) {
                                emptyList()
                        } else {
                                parse(file.readText(Charsets.UTF_8))
                        }
                } catch (_: Throwable) {
                        emptyList()
                }
        }

        /**
         * 把新同步的词条并入本地留底（保留历史），供 APK 升级重建主库后重放。
         *
         * 合并而不是覆盖：每次同步可能只带来几条新词，覆盖会把以前同步的丢掉。
         * 超过上限时保留最新的部分，宁可少留底也不要让文件无限长大。
         */
        fun appendCache(context: Context, entries: List<Entry>) {
                if (entries.isEmpty()) return
                try {
                        val merged: LinkedHashMap<Pair<String, String>, Entry> = LinkedHashMap()
                        for (old in loadCache(context)) {
                                merged[old.word to old.romanization] = old
                        }
                        for (entry in entries) {
                                merged[entry.word to entry.romanization] = entry
                        }
                        val kept: List<Entry> = merged.values.toList().takeLast(MAX_ENTRIES)
                        val target: File = File(context.filesDir, CACHE_FILENAME)
                        val temporary: File = File(context.filesDir, "$CACHE_FILENAME.tmp")
                        val content: String = kept.joinToString(separator = "\n") { "${it.word}\t${it.romanization}" }
                        temporary.writeText(content, Charsets.UTF_8)
                        if (target.exists()) target.delete()
                        temporary.renameTo(target)
                } catch (_: Throwable) {
                        // 留底失败不影响本次词库更新，下次会重新同步。
                }
        }

        /** 主库刚被重建（APK 升级）时调用，把历史增量词重新写回去。 */
        fun replay(context: Context): Int {
                val entries: List<Entry> = loadCache(context)
                if (entries.isEmpty()) return 0
                return apply(entries)
        }
}
