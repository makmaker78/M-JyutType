"""
音區長句輸入校驗。

背景：打三個字再接一個完整音節（9 格）時，候選會整個變空。
原因是整串在詞庫裡找不到對應的四字詞，而退格搜索只退 1 格，
停在 8 格（半截音節）上，兩次都落空。

本腳本用與 Kotlin 引擎同構的鏡像（tools/verify_sound_nine_key_v2.py）驗證：
  1. 長串能退到「最後一個完整的詞」，且回報的消耗格數就是那個詞的真實格數；
  2. 選掉該詞後，剩下的格位仍能打出下一個詞；
  3. 半截音節不會讓候選變空；
  4. 一般單音節、雙音節查詢不受退格改動影響。

跑法：python tools/verify_long_input.py
"""

import os
import sys

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
VERIFY = os.path.join(os.path.dirname(ROOT), "tools", "verify_sound_nine_key_v2.py")

_source = open(VERIFY, encoding="utf-8").read().split("# ---------------------------------------------------------------- [A]")[0]
_ns = {"__file__": VERIFY, "__name__": "engine"}
exec(compile(_source, VERIFY, "exec"), _ns)

suggest = _ns["suggest"]
use_cells = _ns["use_cells"]

CELLS_NINE = [
    ["b", "f"],
    ["d", "l"],
    ["g", "h", "j"],
    ["a", "aa", "e", "i"],
    ["z", "c", "s"],
    ["u", "o", "oe", "yu"],
    ["w", "gw", "kw"],
    ["k", "t", "p"],
    ["n", "m", "ng"],
]

CELLS_TWELVE = [
    ["b", "f"],
    ["d", "l"],
    ["g", "h"],
    ["w", "gw", "kw"],
    ["a", "aa"],
    ["e", "i"],
    ["u", "yu"],
    ["eo", "oe", "o"],
    ["z", "c"],
    ["s", "j"],
    ["p", "t", "k"],
    ["m", "n", "ng"],
]

# 點擊序列（格位索引）。同一句在三格音區與十二格音區是不同的串。
#   九格：  ngo = n g o → 8,2,5 ｜ m → 8 ｜ zi = z i → 4,3 ｜ faat = f aa t → 0,3,7
#   十二格：ngo = n g o → 11,2,7 ｜ m → 11 ｜ zi = z i → 8,5 ｜ faat = f aa t → 0,4,10
CASES = {
    ("九格", "ngo"): [8, 2, 5],
    ("九格", "ngo m zi"): [8, 2, 5, 8, 4, 3],
    ("九格", "ngo m zi + f"): [8, 2, 5, 8, 4, 3, 0],
    ("九格", "ngo m zi + fa"): [8, 2, 5, 8, 4, 3, 0, 3],
    ("九格", "ngo m zi + faat"): [8, 2, 5, 8, 4, 3, 0, 3, 7],
    ("十二格", "ngo"): [11, 2, 7],
    ("十二格", "ngo m zi"): [11, 2, 7, 11, 8, 5],
    ("十二格", "ngo m zi + f"): [11, 2, 7, 11, 8, 5, 0],
    ("十二格", "ngo m zi + fa"): [11, 2, 7, 11, 8, 5, 0, 4],
    ("十二格", "ngo m zi + faat"): [11, 2, 7, 11, 8, 5, 0, 4, 10],
    ("十二格", "ngo m zi + faat saang"): [11, 2, 7, 11, 8, 5, 0, 4, 10, 9, 4, 11],
}

# 選掉前面那個詞之後剩下的格位，應該還能打出下一個詞。
TAIL_CASES = {
    ("九格", "faat"): ([0, 3, 7], "發"),
    ("九格", "faat saang"): ([0, 3, 7, 4, 3, 8], "發生"),
    ("十二格", "faat"): ([0, 4, 10], "發"),
    ("十二格", "faat saang"): ([0, 4, 10, 9, 4, 11], "發生"),
}

passed = 0
failed = 0


def check(ok, label, detail=""):
    global passed, failed
    if ok:
        passed += 1
        print("    ✅ " + label + ("  " + detail if detail else ""))
    else:
        failed += 1
        print("    ❌ " + label + ("  " + detail if detail else ""))


def run(taps):
    bias = [(c, 0.0, 0.0) for c in taps]
    result = suggest(tuple(taps), bias)
    return result[0], _ns["LAST_CONSUMED"]


print("=" * 70)
print("一、長串輸入：候選不得為空，且要退到最後一個完整的詞")
for (layout, label), taps in CASES.items():
    use_cells(CELLS_NINE if layout == "九格" else CELLS_TWELVE, layout == "十二格")
    cands, used = run(taps)
    words = [c[1] for c in cands[:4]]
    print(f"  [{layout}] {label}  ({len(taps)} 格 → 吃 {used} 格)")
    check(len(cands) > 0, "有候選", " / ".join(words) if words else "(空)")

print("=" * 70)
print("二、退到的那個詞，消耗格數必須等於它的真實格數")
for (layout, label), taps in CASES.items():
    if "ngo m zi" not in label:
        continue
    use_cells(CELLS_NINE if layout == "九格" else CELLS_TWELVE, layout == "十二格")
    cands, used = run(taps)
    top = cands[0][1] if cands else "—"
    check(top == "我唔知" and used == 6, f"{label} 第一條是三字詞，吃 6 格", f"實際 {top}，吃 {used} 格")

print("=" * 70)
print("三、選掉前面那個詞後，剩下的格位仍能打出下一個詞")
for (layout, label), (taps, expected) in TAIL_CASES.items():
    use_cells(CELLS_NINE if layout == "九格" else CELLS_TWELVE, layout == "十二格")
    cands, used = run(taps)
    words = [c[1] for c in cands[:6]]
    print(f"  [{layout}] 剩 {label}  ({len(taps)} 格)")
    check(expected in words, f"候選含「{expected}」", " / ".join(words) if words else "(空)")

print("=" * 70)
print("四、一般查詢不受影響")
for layout, cells in (("九格", CELLS_NINE), ("十二格", CELLS_TWELVE)):
    use_cells(cells, layout == "十二格")
    for syllable, cell_seq in (
        ("ngo", [8, 2, 5] if layout == "九格" else [11, 2, 7]),
        ("sik", [4, 3, 7] if layout == "九格" else [9, 5, 10]),
    ):
        cands, used = run(cell_seq)
        head = cands[0][1] if cands else "—"
        check(len(cands) > 0 and used == len(cell_seq), f"[{layout}] {syllable} 正常出字", head)

print("=" * 70)
print(f"共 {passed + failed} 項，通過 {passed}，失敗 {failed}")
sys.exit(0 if failed == 0 else 1)
