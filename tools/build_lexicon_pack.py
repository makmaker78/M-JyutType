#!/usr/bin/env python3
"""生成在线更新用的词包。

产物（默认输出到 dist/lexicon/）：
  lexicon_pack.txt          词条<TAB>粤拼，每行一条，最多 20000 行 / 4 MB
  lexicon_pack.txt.sha256   "<sha256>  lexicon_pack.txt"

规则与 App 端 IncrementalLexiconStore.parse 完全对齐：
  - 恰好两段，制表符分隔
  - 词条非空，码点数 ≤ 9
  - 粤拼只含 a-z / 0-9 / 空格
  - 音节数 == 词条字数

用法：
  python tools/build_lexicon_pack.py
  python tools/build_lexicon_pack.py --extra new_words.txt   # 追加一份新词（同格式）
"""
import argparse
import hashlib
import os
import sys

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
DEFAULT_SOURCE = os.path.join(ROOT, "preparing/src/main/resources/jyutping.txt")
DEFAULT_OUTPUT = os.path.join(ROOT, "dist/lexicon")
MAX_ENTRIES = 20000
MAX_BYTES = 4 * 1024 * 1024
MAX_CHARS = 9


def is_valid(word: str, romanization: str) -> bool:
    if not word or len(word) > MAX_CHARS:
        return False
    if any(ord(c) < 32 for c in word):
        return False
    if not romanization:
        return False
    if any(not (c.islower() or c.isdigit() or c == " ") for c in romanization):
        return False
    syllables = [s for s in romanization.split(" ") if s]
    return bool(syllables) and len(syllables) == len(word)


def collect(paths):
    seen = set()
    entries = []
    for path in paths:
        if not os.path.isfile(path):
            print("跳过不存在的文件:", path)
            continue
        with open(path, encoding="utf-8") as handle:
            for raw in handle:
                line = raw.rstrip("\n")
                if not line or line.startswith("#"):
                    continue
                parts = line.split("\t")
                if len(parts) != 2:
                    continue
                word = parts[0].strip()
                romanization = " ".join(p for p in parts[1].strip().lower().split(" ") if p)
                key = (word, romanization)
                if key in seen or not is_valid(word, romanization):
                    continue
                seen.add(key)
                entries.append((word, romanization))
                if len(entries) >= MAX_ENTRIES:
                    break
        if len(entries) >= MAX_ENTRIES:
            break
    return entries


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--source", action="append", default=None)
    parser.add_argument("--extra", action="append", default=None)
    parser.add_argument("--output", default=DEFAULT_OUTPUT)
    args = parser.parse_args()

    paths = list(args.source or [DEFAULT_SOURCE]) + list(args.extra or [])
    entries = collect(paths)
    if not entries:
        print("没有可用的词条", file=sys.stderr)
        return 1

    body = "".join("%s\t%s\n" % (w, r) for w, r in entries).encode("utf-8")
    while len(body) > MAX_BYTES and entries:
        entries = entries[: len(entries) * 9 // 10]
        body = "".join("%s\t%s\n" % (w, r) for w, r in entries).encode("utf-8")

    os.makedirs(args.output, exist_ok=True)
    pack_path = os.path.join(args.output, "lexicon_pack.txt")
    hash_path = pack_path + ".sha256"
    with open(pack_path, "wb") as handle:
        handle.write(body)
    digest = hashlib.sha256(body).hexdigest()
    with open(hash_path, "w", encoding="utf-8", newline="\n") as handle:
        handle.write("%s  lexicon_pack.txt\n" % digest)

    print("词条数:", len(entries))
    print("字节数:", len(body))
    print("sha256:", digest)
    print("输出:", pack_path)
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
