package com.mjyuttype.ime.assoc

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import com.mjyuttype.ime.BuildConfig
import com.mjyuttype.ime.models.Simplifier
import java.io.File
import java.io.FileOutputStream

/**
 * 一條聯想詞條。
 *
 * @param text 庫裡的原樣文字（繁體為主，粵語俚語本來就該是繁體）
 * @param simple 簡體形式，界面切簡體時用它顯示與上屏
 * @param freq 頻次（詞庫詞由 complexity 換算，人工條目按類別給檔位）
 * @param kind 類別，見 `tools/build_assoc_db.py` 的 KIND_* 常量
 */
data class AssocEntry(
        val text: String,
        val simple: String,
        val freq: Int,
        val kind: Int
) {

        /** 按當前字型標準取顯示文字。 */
        fun display(simplified: Boolean): String = if (simplified) simple else text
}

/**
 * 聯想詞庫（[assets/assoc.sqlite3]，約 14MB、21.6 萬條）。
 *
 * ## 為什麼單獨一個庫
 *
 * 主詞庫是「拼音 → 字詞」的正查引擎，`word` 上沒有索引；聯想要的是
 * 「已打好的文字 → 以它開頭的短語」，屬於前綴區間掃描。往 106MB 的主庫加索引
 * 得重新生成整份資產，得不償失，所以另建一個小庫，壞了也不影響輸入。
 *
 * ## 為什麼只用一條 simple 索引
 *
 * 繁體前綴先做一次 繁→簡 映射，再拿簡體去查 `simple` 列：簡繁兩種輸入共用
 * 同一條索引，省幾 MB 體積。顯示時再按用戶的字型標準選 `word` 或 `simple`。
 *
 * ## 線程
 *
 * [prepare] 在輸入法初始化時呼叫（IO 線程）；[suggest] 在候選生成路徑上呼叫，
 * 必須是毫秒級——實測前綴查詢 0.1～0.6ms，可以直接在主線程跑。
 */
object AssocIndex {

        private const val SOURCE_FILENAME: String = "assoc.sqlite3"

        /** 庫名帶 versionCode：APK 升級後自動換一份新的，不會用到舊詞庫。 */
        private val databaseName: String
                get() = "assoc-v${BuildConfig.VERSION_CODE}-using.sqlite3"

        private var database: SQLiteDatabase? = null

        val isReady: Boolean
                get() = database != null

        /** 準備聯想庫：首次執行從 assets 複製，之後直接打開。 */
        @Synchronized
        fun prepare(context: Context) {
                if (database != null) return
                val target: File = context.getDatabasePath(databaseName)
                if (target.exists().not()) {
                        target.parentFile?.mkdirs()
                        val temporary = File(target.parentFile, "$databaseName.tmp")
                        runCatching {
                                context.assets.open(SOURCE_FILENAME).use { input ->
                                        FileOutputStream(temporary).use { output ->
                                                input.copyTo(output)
                                                output.fd.sync()
                                        }
                                }
                                temporary.renameTo(target)
                        }.onFailure {
                                temporary.delete()
                        }
                }
                if (target.exists().not()) return
                database = runCatching {
                        SQLiteDatabase.openDatabase(
                                target.path,
                                null,
                                SQLiteDatabase.OPEN_READONLY
                        )
                }.getOrNull()
        }

        /**
         * 以 [prefix] 為前綴查聯想詞。
         *
         * @param prefix 已上屏的文字（漢字），長度建議 1～8
         * @param limit 最多返回多少條
         * @return 按頻次降序；庫未就緒或查詢失敗時返回空表，永不拋異常
         */
        fun suggest(prefix: String, limit: Int = 20): List<AssocEntry> {
                val db: SQLiteDatabase = database ?: return emptyList()
                if (prefix.isEmpty()) return emptyList()
                // 繁體前綴 → 簡體，才能命中 simple 索引。
                val key: String = runCatching { Simplifier.convert(prefix) }.getOrDefault(prefix)
                if (key.isEmpty()) return emptyList()
                val upper: String = key + PREFIX_UPPER_BOUND
                val result: MutableList<AssocEntry> = mutableListOf()
                runCatching {
                        db.rawQuery(QUERY, arrayOf(key, upper, limit.toString())).use { cursor ->
                                while (cursor.moveToNext()) {
                                        result.add(
                                                AssocEntry(
                                                        text = cursor.getString(0),
                                                        simple = cursor.getString(1),
                                                        freq = cursor.getInt(2),
                                                        kind = cursor.getInt(3)
                                                )
                                        )
                                }
                        }
                }
                return result
        }

        private const val QUERY: String =
                "SELECT word, simple, freq, kind FROM assoc " +
                        "WHERE simple >= ? AND simple < ? ORDER BY freq DESC LIMIT ?"

        /** 比任何漢字都大的字元，用來把 `LIKE '前綴%'` 改寫成索引區間。 */
        private const val PREFIX_UPPER_BOUND: String = "\uFFFF"
}
