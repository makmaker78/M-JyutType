#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""把派生词组直接写入编译期数据库的 lexicon_core。

不重建整个库（重建会丢掉 pinyin/stroke/cangjie 等反查表），只追加行，
编码字段按 MemoryLexicon.new() 的算法逐一计算：

    complexity    = 各音节长度按十进制拼接
    anchors       = 各音节首字母的 serialCode (a=20 … z=45, 百进制)
    spell         = 全部字母的 serialCode
    anchors_9key  = 各音节首字母的九键数字拼接
    spell_9key    = 全部字母的九键数字拼接
"""

import io
import os
import sqlite3
import sys

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
DB = os.path.join(ROOT, "app/src/main/assets/appdb.sqlite3")
SOURCE = os.path.join(ROOT, "dist/rime/jyut6ping3.phrase.dict.yaml")

LETTER_CODE = {chr(ord("a") + i): 20 + i for i in range(26)}
KEYPAD = {}
for letters, digit in (
    ("abc", 2), ("def", 3), ("ghi", 4), ("jkl", 5), ("mno", 6),
    ("pqrs", 7), ("tuv", 8), ("wxyz", 9),
):
    for char in letters:
        KEYPAD[char] = digit

MASK = (1 << 64) - 1


def wrap(value: int) -> int:
    value &= MASK
    return value - (1 << 64) if value >> 63 else value


def radix100(text: str) -> int:
    acc = 0
    for char in text:
        code = LETTER_CODE.get(char)
        if code is None:
            continue
        acc = wrap(acc * 100 + code)
    return acc


def decimal(text_codes: list) -> int:
    acc = 0
    for code in text_codes:
        acc = wrap(acc * 10 + code)
    return acc


def encode(word: str, romanization: str) -> tuple:
    phones = [part for part in "".join(ch for ch in romanization if not ch.isdigit()).split(" ") if part]
    complexity = decimal([len(phone) for phone in phones])
    anchors_text = "".join(phone[0] for phone in phones if phone)
    letters = "".join(ch for ch in romanization if "a" <= ch <= "z")
    return (
        len(word),
        complexity,
        radix100(anchors_text),
        radix100(letters),
        decimal([KEYPAD[ch] for ch in anchors_text if ch in KEYPAD]),
        decimal([KEYPAD[ch] for ch in letters if ch in KEYPAD]),
    )


def is_han(char: str) -> bool:
    code = ord(char)
    return (
        0x3400 <= code <= 0x4DBF
        or 0x4E00 <= code <= 0x9FFF
        or 0xF900 <= code <= 0xFAFF
        or 0x20000 <= code <= 0x2FA1F
    )


def load_phrases() -> list:
    items = []
    started = False
    with io.open(SOURCE, encoding="utf-8") as handle:
        for line in handle:
            line = line.rstrip("\n")
            if line.startswith("..."):
                started = True
                continue
            if not started:
                continue
            line = line.strip()
            if not line or line.startswith("#"):
                continue
            word = line.split("\t")[0].strip().split(" ")[0]
            if word:
                items.append(word)
    return items


def self_check(cursor) -> bool:
    """用库里已有词条验证编码算法是否与 App 端一致。"""
    ok = True
    for word in ("香港", "我", "輸入法", "廣東話"):
        row = cursor.execute(
            "SELECT romanization, char_count, complexity, anchors, spell, anchors_9key, spell_9key "
            "FROM lexicon_core WHERE word = ? LIMIT 1", (word,)
        ).fetchone()
        if not row:
            continue
        computed = encode(word, row[0])
        match = tuple(row[1:]) == computed
        print(f"  自检 {word}: {'一致' if match else '不一致'} {tuple(row[1:])} vs {computed}")
        ok = ok and match
    return ok


def main() -> None:
    connection = sqlite3.connect(DB)
    cursor = connection.cursor()
    print("编码自检：")
    if not self_check(cursor):
        print("编码不一致，中止")
        sys.exit(1)

    readings = {}
    for word, romanization in cursor.execute(
        "SELECT word, romanization FROM lexicon_core WHERE length(word) = 1"
    ):
        readings.setdefault(word, set()).add(romanization)
    existing = {row[0] for row in cursor.execute("SELECT DISTINCT word FROM lexicon_core")}

    rows = []
    seen = set()
    for word in load_phrases():
        if not (2 <= len(word) <= 9):
            continue
        if word in existing or word in seen:
            continue
        if not all(is_han(char) for char in word):
            continue
        syllables = []
        for char in word:
            options = readings.get(char)
            if not options or len(options) != 1:
                syllables = None
                break
            syllables.append(next(iter(options)))
        if not syllables:
            continue
        romanization = " ".join(syllables)
        char_count, complexity, anchors, spell, anchors_9key, spell_9key = encode(word, romanization)
        rows.append((word, romanization, char_count, complexity, anchors, spell, anchors_9key, spell_9key))
        seen.add(word)

    print(f"待写入: {len(rows)}")
    cursor.execute("BEGIN")
    cursor.executemany(
        "INSERT INTO lexicon_core (word, romanization, char_count, complexity, anchors, spell, anchors_9key, spell_9key) "
        "VALUES (?, ?, ?, ?, ?, ?, ?, ?)", rows
    )
    connection.commit()
    total = cursor.execute("SELECT COUNT(*) FROM lexicon_core").fetchone()[0]
    words = cursor.execute("SELECT COUNT(DISTINCT word) FROM lexicon_core").fetchone()[0]
    print(f"写入完成：lexicon_core {total} 行 / 去重词 {words}")
    sample = cursor.execute(
        "SELECT word, romanization, char_count, complexity FROM lexicon_core WHERE word = ? LIMIT 1",
        (rows[0][0],)
    ).fetchone()
    print("抽查:", sample)
    connection.close()


if __name__ == "__main__":
    main()
