#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""把常用成語補進 lexicon_core（只補缺的，不動已有條目）。

成語的粵拼按「字 → 讀音」逐字拼出。多音字（少、將、為、行、與…）按成語
在普通話裡的實際讀法指定，見 READINGS。音節會先對照庫裡的音節表校驗，
拼不出一律跳過，不寫半截的東西。

編碼字段沿用 insert_phrases.py 的算法（與 MemoryLexicon.new() 一致）。
"""

import io
import os
import sqlite3
import sys

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
DB = os.path.join(ROOT, "app/src/main/assets/appdb.sqlite3")
SOURCE = os.path.join(os.path.dirname(os.path.abspath(__file__)), "idioms.txt")

LETTER_CODE = {chr(ord("a") + i): 20 + i for i in range(26)}
KEYPAD = {}
for letters, digit in (
    ("abc", 2), ("def", 3), ("ghi", 4), ("jkl", 5), ("mno", 6),
    ("pqrs", 7), ("tuv", 8), ("wxyz", 9),
):
    for char in letters:
        KEYPAD[char] = digit

MASK = (1 << 64) - 1


def wrap(value):
    value &= MASK
    return value - (1 << 64) if value >> 63 else value


def radix100(text):
    acc = 0
    for char in text:
        code = LETTER_CODE.get(char)
        if code is None:
            continue
        acc = wrap(acc * 100 + code)
    return acc


def decimal(codes):
    acc = 0
    for code in codes:
        acc = wrap(acc * 10 + code)
    return acc


def encode(word, romanization):
    phones = [p for p in "".join(c for c in romanization if not c.isdigit()).split(" ") if p]
    complexity = decimal([len(p) for p in phones])
    anchors_text = "".join(p[0] for p in phones)
    letters = "".join(c for c in romanization if "a" <= c <= "z")
    return (
        len(word),
        complexity,
        radix100(anchors_text),
        radix100(letters),
        decimal([KEYPAD[c] for c in anchors_text]),
        decimal([KEYPAD[c] for c in letters]),
    )


# 成語裡多音字按此讀法；其餘字取自庫裡的單字讀音。
READINGS = {
    "為": "wai4", "少": "siu2", "將": "zoeng3", "行": "hang4", "與": "jyu5",
    "細": "sai3", "重": "cung5", "長": "coeng4", "好": "hou2", "中": "zung1",
    "還": "waan4", "差": "caa1", "數": "sou3", "朝": "ciu4", "傳": "cyun4",
    "間": "gaan1", "看": "hon3", "便": "bin6", "調": "diu6", "背": "bui3",
    "應": "jing3", "相": "soeng1", "只": "zi2", "處": "cyu3",
    "藏": "cong4", "露": "lou6", "惡": "ok3", "量": "loeng6", "省": "saang2",
}

# 個別成語的完整讀法（上面查不到、或需要整條指定的）
FULL = {
    "缺兵少將": "kyut3 bing1 siu2 zoeng3",
    "寡不敵眾": "gwaa2 bat1 dik6 zung3",
    "以寡敵眾": "ji5 gwaa2 dik6 zung3",
    "個個擊破": "go3 go3 gik1 po3",
    "化險為夷": "faa3 him2 wai4 ji4",
    "唇亡齒寒": "seon4 mong4 ci2 hon4",
    "唯命是從": "wai4 ming6 si6 cung4",
    "四面受敵": "sei3 min6 sau6 dik6",
    "引以為戒": "jan5 ji5 wai4 gaai3",
    "指鹿為馬": "zi2 luk6 wai4 maa5",
    "碌碌無為": "luk1 luk1 mou4 wai4",
    "見義勇為": "gin3 ji6 jung5 wai4",
    "反客為主": "faan2 haak3 wai4 zyu2",
    "上行下效": "soeng6 hang4 haa6 haau6",
    "下不為例": "haa6 bat1 wai4 lai6",
    "丹青妙筆": "daan1 cing1 miu6 bat1",
    "以鄰為壑": "ji5 leon4 wai4 kok3",
    "休戚與共": "jau1 cik1 jyu5 gung6",
    "眾志成城": "zung3 zi3 sing4 sing4",
    "化整為零": "faa3 zing2 wai4 ling4",
    "另起爐灶": "ling6 hei2 lou4 zou3",
    "各個擊破": "gok3 go3 gik1 po3",
    "各家各戶": "gok3 gaa1 gok3 wu6",
    "後來者居上": "hau6 loi4 ze2 geoi1 soeng6",
    "層見疊出": "cang4 gin3 dip6 ceot1",
    "恥居人後": "ci2 geoi1 jan4 hau6",
    "慢工出細活": "maan6 gung1 ceot1 sai3 wut6",
    "承前啟後": "sing4 cin4 kai2 hau6",
    "無所不為": "mou4 so2 bat1 wai4",
    "眾口鑠金": "zung3 hau2 soek3 gam1",
    "負重致遠": "fu6 cung5 zi3 jyun5",
    "馬虎了事": "maa5 fu2 liu5 si6",
    "黷武窮兵": "duk6 mou5 kung4 bing1",
    "鼓足幹勁": "gu2 zuk1 gon3 ging6",
}


def load_words():
    with io.open(SOURCE, encoding="utf-8") as handle:
        return [line.strip() for line in handle if line.strip()]


def main():
    connection = sqlite3.connect(DB)
    cursor = connection.cursor()

    syllables = {row[0] for row in cursor.execute("SELECT DISTINCT origin FROM syllable_core_table")}
    single = {}
    for word, romanization in cursor.execute(
        "SELECT word, romanization FROM lexicon_core WHERE length(word) = 1"
    ):
        single.setdefault(word, []).append(romanization)
    existing = {row[0] for row in cursor.execute("SELECT DISTINCT word FROM lexicon_core")}

    rows = []
    skipped = []
    for word in load_words():
        if len(word) < 2 or word in existing:
            continue
        text = FULL.get(word)
        if text:
            parts = text.split(" ")
        else:
            parts = []
            for char in word:
                reading = READINGS.get(char)
                if reading is None:
                    options = single.get(char)
                    if not options or len(options) != 1:
                        parts = None
                        break
                    reading = options[0]
                parts.append(reading)
        if not parts or len(parts) != len(word):
            skipped.append(word)
            continue
        if any("".join(c for c in part if not c.isdigit()) not in syllables for part in parts):
            skipped.append(word)
            continue
        romanization = " ".join(parts)
        char_count, complexity, anchors, spell, anchors_9key, spell_9key = encode(word, romanization)
        rows.append((word, romanization, char_count, complexity, anchors, spell, anchors_9key, spell_9key))

    print(f"待補 {len(rows)} 條，跳過 {len(skipped)} 條")
    if skipped:
        print("  跳過：", " ".join(skipped))
    if not rows:
        connection.close()
        return 1

    cursor.execute("BEGIN")
    cursor.executemany(
        "INSERT INTO lexicon_core (word, romanization, char_count, complexity, anchors, spell, anchors_9key, spell_9key) "
        "VALUES (?, ?, ?, ?, ?, ?, ?, ?)", rows
    )
    connection.commit()
    connection.close()

    print("寫入完成")
    return 0


if __name__ == "__main__":
    sys.exit(main())
