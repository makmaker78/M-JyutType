# -*- coding: utf-8 -*-
"""前綴聯想（第一批：本地兩級）的靜態與數據校驗。

用法（jyutping-android 目錄）：
    python tools/verify_assoc.py

檢查五類：
A. 聯想詞庫：檔案存在、條目數、前綴查詢真的能命中、類別覆蓋；
B. 引擎：AssocIndex 只讀打開、前綴區間查詢、繁體前綴先轉簡體；
C. 歷史：5000 條上限、只在本機、有清空入口、只記兩字以上；
D. 接入：候選池為空才注入、粵語模式才注入、聯想上屏清緩衝、進歷史；
E. 邊界：庫缺失/查詢失敗返回空表（不崩潰）、不聯網。
"""
import io
import os
import re
import sqlite3
import sys

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
ASSOC = os.path.join(ROOT, "app/src/main/assets/assoc.sqlite3")
MAIN_DB = os.path.join(ROOT, "app/src/main/assets/appdb.sqlite3")
SRC = os.path.join(ROOT, "app/src/main/java/com/mjyuttype/ime")
SERVICE = os.path.join(SRC, "JyutpingInputMethodService.kt")

passed = 0
failed = []


def check(group, name, condition, detail=""):
    global passed
    if condition:
        passed += 1
    else:
        failed.append(f"[{group}] {name} {detail}")


def read(path):
    with io.open(path, encoding="utf-8") as handle:
        return handle.read()


# ---------------- A. 聯想詞庫 ----------------
check("A", "assoc.sqlite3 存在", os.path.exists(ASSOC))
if os.path.exists(ASSOC):
    size_mb = os.path.getsize(ASSOC) / 1024 / 1024
    check("A", "體積 ≤ 15MB（用戶定的上限）", size_mb <= 15.0, "%.1fMB" % size_mb)

    conn = sqlite3.connect(ASSOC)
    total = conn.execute("select count(*) from assoc").fetchone()[0]
    check("A", "條目數 ≥ 20 萬", total >= 200000, str(total))

    columns = [row[1] for row in conn.execute("pragma table_info(assoc)")]
    check("A", "表結構含 word/simple/freq/kind", columns == ["word", "simple", "freq", "kind"], str(columns))
    indexes = [row[1] for row in conn.execute("pragma index_list(assoc)")]
    check("A", "simple 前綴索引存在", any("simple" in name for name in indexes), str(indexes))

    kinds = dict(conn.execute("select kind, count(*) from assoc group by kind").fetchall())
    for kind, label in [(1, "成語"), (2, "歇後語"), (3, "粵語俚語"), (4, "粵語歇後語"), (5, "常用短句")]:
        check("A", f"內置{label}條目存在", kinds.get(kind, 0) > 0, str(kinds))

    def query(prefix, limit=15):
        upper = prefix + "\uffff"
        return conn.execute(
            "select word from assoc where simple >= ? and simple < ? order by freq desc limit ?",
            (prefix, upper, limit),
        ).fetchall()

    check("A", "前綴「唔该」能聯想出「唔該你」之類", any("唔該" in row[0] for row in query("唔该")))
    check("A", "前綴「一石」命中成語", any(row[0] == "一石二鳥" for row in query("一石")))
    check("A", "前綴「外甥」命中歇後語", any("——" in row[0] for row in query("外甥")))

    # 繁體前綴必須先轉簡體才能命中（simple 列存的是簡體）
    direct = query("唔該")
    converted = query("唔该")
    check("A", "繁體前綴直接查不到（證明必須先轉簡體）", direct == [] or direct != converted)
    conn.close()

# ---------------- B. 引擎 ----------------
assoc_kt = read(os.path.join(SRC, "assoc/AssocIndex.kt"))
check("B", "只讀打開聯想庫", "OPEN_READONLY" in assoc_kt)
_query_raw = assoc_kt.split("private const val QUERY: String =")[1].split("private const val PREFIX_UPPER_BOUND")[0]
_query_block = " ".join(re.findall(r'"([^"]*)"', _query_raw))
check("B", "用索引區間而不是 LIKE",
      "simple >= ? AND simple < ?" in _query_block and "LIKE" not in _query_block)
check("B", "查詢前做繁→簡轉換", "Simplifier.convert(prefix)" in assoc_kt)
check("B", "查詢失敗不外拋（runCatching 包住 rawQuery）",
      "runCatching {\n                        db.rawQuery" in assoc_kt)
check("B", "庫未就緒返回空表", "val db: SQLiteDatabase = database ?: return emptyList()" in assoc_kt)

# ---------------- C. 歷史 ----------------
history_kt = read(os.path.join(SRC, "assoc/SentenceHistory.kt"))
check("C", "歷史上限 5000 條", "MAX_ENTRIES: Int = 5000" in history_kt)
check("C", "超出按 updated 淘汰最舊", "ORDER BY updated DESC LIMIT ?" in history_kt)
check("C", "有清空入口", "fun clear()" in history_kt)
check("C", "只記兩字以上", "MIN_LENGTH: Int = 2" in history_kt)
check("C", "重複提交累加頻次", "freq = freq + 1" in history_kt)
check("C", "前綴查詢按頻次排序", "ORDER BY freq DESC, updated DESC" in history_kt)
check("C", "歷史庫只在本機（無網絡 API）",
      not any(token in history_kt for token in ["http", "URL", "Socket", "OkHttp"]))
check("C", "歷史庫與主詞庫分離", 'DATABASE_NAME: String = "sentence_history.sqlite3"' in history_kt)

# ---------------- D. 接入 ----------------
service = read(SERVICE)
check("D", "只在候選池為空時注入",
      "val final: List<Candidate> = if (clean.isEmpty())" in service)
check("D", "只在粵語輸入模式注入", "if (!inputMethodMode.value.isCantonese) return emptyList()" in service)
check("D", "只在正在輸入（緩衝非空）時注入", "if (!isBuffering.value) return emptyList()" in service)
check("D", "前綴取游標前連續漢字", "getTextBeforeCursor(ASSOC_CONTEXT_LENGTH" in service)
_build = service.split("private fun buildAssociations()")[1].split("private fun associationPrefix()")[0]
check("D", "詞庫在前、歷史在後（需求定的優先級）",
      _build.index("AssocIndex.suggest(prefix") < _build.index("SentenceHistory.shared("))
check("D", "聯想上屏後丟掉無效緩衝",
      "if (item.lexicon.type == LexiconType.Association)" in service and
      "clearBuffer()\n                        return" in service)
check("D", "每次提交都記歷史（IO 線程）",
      "SentenceHistory.shared(applicationContext).record(recorded)" in service and
      "lifecycleScope.launch(Dispatchers.IO)" in service)
check("D", "聯想庫在主庫就緒後才準備",
      service.index("DatabasePreparer.prepare(applicationContext)") <
      service.index("AssocIndex.prepare(applicationContext)"))
check("D", "聯想結果按詞庫頻次（SQL 裏 ORDER BY freq DESC）", "ORDER BY freq DESC" in assoc_kt)

# ---------------- E. 邊界 ----------------
lexicon_type = read(os.path.join(SRC, "models/LexiconType.kt"))
check("E", "聯想不是粵語詞條（不進讀音欄）", "Association;" in lexicon_type)
check("E", "聯想不參與粵語候選合併",
      "isCantonese: Boolean\n                get() = (this == Cantonese)" in lexicon_type)
check("E", "聯想模組不聯網（無網絡權限調用）",
      not any(token in assoc_kt for token in ["http", "OkHttp", "Socket", "URLConnection"]))
check("E", "詞庫缺失時聯想靜默為空（不崩潰）",
      "if (target.exists().not()) return" in assoc_kt)

print("=" * 68)
print("通過 %d 條" % passed)
if failed:
    print("失敗 %d 條：" % len(failed))
    for item in failed:
        print("  " + item)
    sys.exit(1)
print("✅ 聯想（本地兩級）校驗通過")
