package com.mjyuttype.ime.assoc

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

/**
 * 用戶自己的輸入歷史（聯想的第二級來源）。
 *
 * ## 只在這一台機器上
 *
 * 整個過程不聯網、不上傳、不進任何日誌：資料落在應用私有目錄下的一個獨立
 * SQLite 檔裡，只有輸入法進程讀得到，卸載即消失。設置頁給「清空輸入歷史」。
 *
 * ## 為什麼只記長度 ≥ 2 的提交
 *
 * 逐字提交（打完一個字就上屏一個字）如果全記，表裡會塞滿單字，聯想時前綴一打
 * 就全是噪音。只記兩字以上的提交，剛好覆蓋「詞、短語、整句」，和聯想的用途一致。
 *
 * ## 上限
 *
 * 5000 條，超出按 `updated` 淘汰最舊的。一條短語平均幾十字節，整表幾百 KB。
 */
class SentenceHistory private constructor(context: Context) :
        SQLiteOpenHelper(context.applicationContext, DATABASE_NAME, null, DATABASE_VERSION) {

        override fun onConfigure(db: SQLiteDatabase?) {
                super.onConfigure(db)
                db?.enableWriteAheadLogging()
        }

        override fun onCreate(db: SQLiteDatabase?) {
                db?.execSQL(CREATE_TABLE)
                db?.execSQL(CREATE_INDEX)
        }

        override fun onUpgrade(db: SQLiteDatabase?, oldVersion: Int, newVersion: Int) {}

        /**
         * 記一次提交。
         *
         * 同一個短語重複提交時累加 `freq`、刷新 `updated`——這正是聯想的排序依據：
         * 你自己常打的句子排在前面。
         */
        fun record(text: CharSequence?) {
                val content: String = text?.toString()?.trim().orEmpty()
                if (content.length < MIN_LENGTH) return
                if (content.any { it in IGNORED_CHARS }) return
                runCatching {
                        val database: SQLiteDatabase = writableDatabase
                        database.beginTransaction()
                        try {
                                database.execSQL(UPSERT, arrayOf<Any>(content, System.currentTimeMillis()))
                                database.execSQL(TRIM, arrayOf<Any>(MAX_ENTRIES))
                                database.setTransactionSuccessful()
                        } finally {
                                database.endTransaction()
                        }
                }
        }

        /**
         * 以 [prefix] 為前綴查歷史。
         *
         * 歷史表只有幾千行，直接 `LIKE` 掃全表也是微秒級，不需要索引區間那一套；
         * 這樣簡繁混寫的歷史（用戶有時打繁體、有時打簡體）也都能命中。
         */
        fun suggest(prefix: String, limit: Int = 20): List<String> {
                if (prefix.isEmpty()) return emptyList()
                val result: MutableList<String> = mutableListOf()
                runCatching {
                        readableDatabase.rawQuery(
                                "SELECT text FROM sentence WHERE text LIKE ? ESCAPE '\\' " +
                                        "ORDER BY freq DESC, updated DESC LIMIT ?",
                                arrayOf(escapeLike(prefix) + "%", limit.toString())
                        ).use { cursor ->
                                while (cursor.moveToNext()) result.add(cursor.getString(0))
                        }
                }
                return result
        }

        /** 清空全部歷史。設置頁的按鈕直接呼叫這個。 */
        fun clear() {
                runCatching { writableDatabase.execSQL("DELETE FROM sentence;") }
        }

        /** 目前記了多少條（設置頁顯示用）。 */
        fun count(): Int = runCatching {
                readableDatabase.rawQuery("SELECT COUNT(*) FROM sentence;", null).use {
                        if (it.moveToFirst()) it.getInt(0) else 0
                }
        }.getOrDefault(0)

        private fun escapeLike(text: String): String = buildString {
                for (character in text) {
                        when (character) {
                                '%', '_', '\\' -> append('\\').append(character)
                                else -> append(character)
                        }
                }
        }

        companion object {
                private const val DATABASE_NAME: String = "sentence_history.sqlite3"
                private const val DATABASE_VERSION: Int = 1
                private const val MIN_LENGTH: Int = 2
                private const val MAX_ENTRIES: Int = 5000

                /** 這些字元出現就說明不是「一句話」，不進歷史（純數字、網址、標點串）。 */
                private val IGNORED_CHARS: Set<Char> = setOf('/', '\\', '@', '#')

                private const val CREATE_TABLE: String =
                        "CREATE TABLE IF NOT EXISTS sentence (" +
                                "text TEXT PRIMARY KEY, " +
                                "freq INTEGER NOT NULL DEFAULT 1, " +
                                "updated INTEGER NOT NULL);"

                private const val CREATE_INDEX: String =
                        "CREATE INDEX IF NOT EXISTS ix_sentence_updated ON sentence (updated);"

                private const val UPSERT: String =
                        "INSERT INTO sentence (text, freq, updated) VALUES (?, 1, ?) " +
                                "ON CONFLICT(text) DO UPDATE SET freq = freq + 1, updated = excluded.updated;"

                private const val TRIM: String =
                        "DELETE FROM sentence WHERE text NOT IN " +
                                "(SELECT text FROM sentence ORDER BY updated DESC LIMIT ?);"

                @Volatile
                private var instance: SentenceHistory? = null

                fun shared(context: Context): SentenceHistory =
                        instance ?: synchronized(this) {
                                instance ?: SentenceHistory(context).also { instance = it }
                        }
        }
}
