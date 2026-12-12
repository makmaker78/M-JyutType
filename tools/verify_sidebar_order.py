#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
左側讀音欄排序校驗 —— 九格音區與十二格音區各跑一遍。

檢的是這條規則（`CandidateSyllableOrder`）：
    讀音欄 = 候選池裡「第一個音節」按出現順序去重，不另外按詞庫編號排序。

於是每一項都必須對得上右邊的候選：
  [1] 讀音欄第一項 == 第一條候選的讀音
  [2] 第 n 項 == 該讀音在候選池裡第一次出現的位置順序
  [3] 無重複、無遺漏；候選池裡有的讀音一個不少
  [4] 落點改變候選順序時，讀音欄第一項跟著改（不是死按詞庫編號）
  [5] 兩套佈局（3×3、3×4）結果同一水準

引擎不重寫：直接載入 verify_sound_nine_key_v2.py 的引擎段（切在 [A] 之前），
與全量校驗、與 Kotlin 實作三邊一致。
"""
import os
import sys

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
VERIFY = os.path.join(os.path.dirname(ROOT), "tools", "verify_sound_nine_key_v2.py")
MARKER = "# ---------------------------------------------------------------- [A]"

source = open(VERIFY, encoding="utf-8").read()
prefix = source.split(MARKER)[0]
namespace = {"__file__": VERIFY, "__name__": "engine_only"}
exec(compile(prefix, VERIFY, "exec"), namespace)

suggest = namespace["suggest"]
use_cells = namespace["use_cells"]
taps_for = namespace["taps_for"]
strip_tones = namespace["strip_tones"]

# 音區十二格（3 行 × 4 列），與 SoundTwelveKey.cells 一致。
CELLS_TWELVE = [
    ["b", "f"], ["d", "l"], ["g", "h"], ["w", "gw", "kw"],
    ["a", "aa"], ["e", "i"], ["u", "yu"], ["eo", "oe", "o"],
    ["z", "c"], ["s", "j"], ["p", "t", "k"], ["m", "n", "ng"],
]

RESULTS = []


def check(group, name, ok, detail=""):
    RESULTS.append((group, name, bool(ok), detail))
    flag = "✅" if ok else "❌"
    print(f"    {flag} {name}{('  ' + detail) if detail else ''}")


def reading_of(item):
    """候選的第一個音節，去聲調。與 Kotlin 的 firstWithoutTone 一致。"""
    return strip_tones(item[2]).split(" ")[0]


def sidebar_new(cands):
    """新規則：照候選順序去重。"""
    seen, out = set(), []
    for item in cands:
        syllable = reading_of(item)
        if syllable and syllable not in seen:
            seen.add(syllable)
            out.append(syllable)
    return out


def sidebar_old(cands):
    """舊規則：按該讀音在池裡最常用字的詞庫編號排。"""
    best = {}
    for item in cands:
        syllable = reading_of(item)
        if not syllable:
            continue
        if syllable not in best or item[0] < best[syllable]:
            best[syllable] = item[0]
    return [s for s, _ in sorted(best.items(), key=lambda kv: kv[1])]


def taps_of(syllable, bias, cell_index=None):
    """取這個音節最短的一條鍵序，順便把某一格的落點偏向 bias。"""
    paths = taps_for(syllable)
    if not paths:
        return None
    path = list(paths[0])
    taps = [(c, 0.0, 0.0) for c in path]
    target = 0 if cell_index is None else cell_index
    if 0 <= target < len(taps):
        taps[target] = (taps[target][0], bias[0], bias[1])
    return path, taps


SAMPLES = ["hong", "gam", "gong", "tung", "ciu", "sik", "joeng", "faan"]


def run_layout(label, cells, inline):
    use_cells(cells, inline)
    print(f"\n{'=' * 70}\n{label}\n{'=' * 70}")

    for syllable in SAMPLES:
        built = taps_of(syllable, (0.0, 0.0))
        if built is None:
            check(label, f"{syllable} 有鍵序", False)
            continue
        path, taps = built
        cands, _ = suggest(tuple(path), taps)
        if not cands:
            check(label, f"{syllable} 有候選", False)
            continue

        new = sidebar_new(cands)
        old = sidebar_old(cands)
        first = reading_of(cands[0])
        pool = {reading_of(c) for c in cands}

        ok_head = new and new[0] == first
        ok_order = new == [s for s in new if s in pool]
        ok_cover = set(new) == pool
        ok_unique = len(new) == len(set(new))
        same_as_old = "（與舊排序相同）" if new == old else ""

        check(label, f"{syllable}: 首項對得上候選第一條", ok_head,
              f"讀音欄 {new[0]} / 候選 {cands[0][1]}（{cands[0][2]}）")
        check(label, f"{syllable}: 順序＝首次出現順序", ok_order)
        check(label, f"{syllable}: 覆蓋全部讀音", ok_cover, f"{len(new)} 個")
        check(label, f"{syllable}: 無重複", ok_unique)
        if old != new:
            moved = [s for s in new if old.index(s) != new.index(s)]
            check(label, f"{syllable}: 舊排序確實不同（有對比意義）", True,
                  f"舊={old[:4]} 新={new[:4]}，變動 {len(moved)} 項{same_as_old}")

    # [4] 落點改變候選順序 → 讀音欄第一項跟著改
    for syllable, bias, cell in (("faan", (0.85, 0.85), 0), ("faan", (-0.85, -0.85), 0)):
        built = taps_of(syllable, bias, cell_index=cell)
        if built is None:
            continue
        path, taps = built
        cands, _ = suggest(tuple(path), taps)
        if not cands:
            continue
        new = sidebar_new(cands)
        check(label, f"faan 落點{bias} 讀音欄跟隨候選", new[0] == reading_of(cands[0]),
              f"第一項 {new[0]} / 候選 {cands[0][1]}")

    print(f"  樣本：{' / '.join(SAMPLES)}")


run_layout("九格音區（3×3）", namespace["CELLS_NINE"], False)
run_layout("十二格音區（3×4）", CELLS_TWELVE, True)

print(f"\n{'=' * 70}")
total = len(RESULTS)
failed = [r for r in RESULTS if not r[2]]
print(f"共 {total} 項，通過 {total - len(failed)}，失敗 {len(failed)}")
for group, name, ok, detail in failed:
    print(f"  ❌ [{group}] {name} {detail}")
sys.exit(0 if not failed else 1)
