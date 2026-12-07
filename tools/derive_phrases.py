#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""把 rime-cantonese 的词组表派生出粤拼，补进编译期词表。

策略（方案 A，高置信）：
- 只接受「每个字在词库里都只有一个读音」的词组，逐字取音拼接；
- 词组必须全是汉字、长度 2–9；
- 词库里已存在的词组（任何读音）一律跳过；
- 结果追加到 jyutping.txt 末尾（追加在后面 = 排序优先级低于原有词条）。
"""

import io
import os
import sqlite3
import sys

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
DB = os.path.join(ROOT, "app/src/main/assets/appdb.sqlite3")
TARGET = os.path.join(ROOT, "preparing/src/main/resources/jyutping.txt")
SOURCE = os.path.join(ROOT, "dist/rime/jyut6ping3.phrase.dict.yaml")

MIN_LENGTH = 2
MAX_LENGTH = 9


def is_han(char: str) -> bool:
    code = ord(char)
    return (
        0x3400 <= code <= 0x4DBF
        or 0x4E00 <= code <= 0x9FFF
        or 0xF900 <= code <= 0xFAFF
        or 0x20000 <= code <= 0x2FA1F
    )


def load_readings() -> dict:
    connection = sqlite3.connect(f"file:{DB}?mode=ro", uri=True)
    readings: dict = {}
    cursor = connection.execute(
        "SELECT word, romanization FROM lexicon_core WHERE length(word) = 1"
    )
    for word, romanization in cursor:
        readings.setdefault(word, set()).add(romanization)
    connection.close()
    return readings


def load_existing() -> set:
    connection = sqlite3.connect(f"file:{DB}?mode=ro", uri=True)
    existing = {row[0] for row in connection.execute("SELECT DISTINCT word FROM lexicon_core")}
    connection.close()
    return existing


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


def main() -> None:
    readings = load_readings()
    existing = load_existing()
    phrases = load_phrases()

    accepted = []
    seen = set()
    skipped_known = 0
    skipped_ambiguous = 0
    skipped_shape = 0
    for word in phrases:
        if not (MIN_LENGTH <= len(word) <= MAX_LENGTH):
            skipped_shape += 1
            continue
        if not all(is_han(char) for char in word):
            skipped_shape += 1
            continue
        if word in existing or word in seen:
            skipped_known += 1
            continue
        syllables = []
        ok = True
        for char in word:
            options = readings.get(char)
            if not options or len(options) != 1:
                ok = False
                break
            syllables.append(next(iter(options)))
        if not ok:
            skipped_ambiguous += 1
            continue
        romanization = " ".join(syllables)
        if "\t" in romanization or " " in romanization and len(romanization.split(" ")) != len(word):
            continue
        accepted.append((word, romanization))
        seen.add(word)

    if not accepted:
        print("没有可补的词条")
        return

    with io.open(TARGET, "rb") as handle:
        payload = handle.read()
    if payload.endswith(b"\r\n"):
        ending = b"\r\n"
    elif payload.endswith(b"\n"):
        ending = b"\n"
    else:
        ending = b"\r\n"
        payload += ending

    lines = [f"{word}\t{romanization}".encode("utf-8") for word, romanization in accepted]
    with io.open(TARGET, "ab") as handle:
        for line in lines:
            handle.write(line + ending)

    print(f"第三方词组: {len(phrases)}")
    print(f"  跳过（词库已有/重复）: {skipped_known}")
    print(f"  跳过（含多音字或生僻字）: {skipped_ambiguous}")
    print(f"  跳过（长度/字形不合格）: {skipped_shape}")
    print(f"新增词条: {len(accepted)}")
    print("  示例:", ", ".join(f"{w}/{r}" for w, r in accepted[:6]))


if __name__ == "__main__":
    main()
