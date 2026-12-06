package org.jyutping.jyutping.utilities

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

class InheritedDatabaseHelper(context: Context, name: String) : SQLiteOpenHelper(context, name, null, DATABASE_VERSION) {
        override fun onConfigure(db: SQLiteDatabase?) {
                super.onConfigure(db)
                db?.disableWriteAheadLogging()
        }
        override fun onCreate(db: SQLiteDatabase?) {}
        override fun onUpgrade(db: SQLiteDatabase?, oldVersion: Int, newVersion: Int) {}
        override fun onOpen(db: SQLiteDatabase?) {
                super.onOpen(db)
                // 在线增量词库需要向 lexicon_core 追加词条，因此不再设置 PRAGMA query_only。
                // 所有写入统一走 IncrementalLexiconStore：事务包裹、参数化语句、NOT EXISTS 去重。
                // 词库较大，扩大页缓存（8MB）减少候选查询时的磁盘 I/O
                db?.execSQL("PRAGMA cache_size = -8192;")
        }
        companion object {
                private const val DATABASE_VERSION = 1
        }
}
