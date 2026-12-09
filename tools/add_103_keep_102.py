# -*- coding: utf-8 -*-
"""1.0.3 更新说明：在 1.0.2 原文之上加一段，旧内容一个字都不删。

用法：在仓库根目录执行
    python tools/add_103_keep_102.py

做法：
1. 从 git HEAD 取出 1.0.2 的 about_update_body 原文（= 用户认可过的那一版）；
2. 去掉它开头那行「本次更新（1.0.2）：」（避免和小标题重复）；
3. 在它上面拼上 1.0.3 的兩條（只寫大項，不寫細節）；
4. 写回五个 strings.xml（默认英文 + 简/繁 + 粤语简/繁）。
"""
import io
import re
import subprocess

FILES = [
    "values",
    "values-b+zh",
    "values-b+zh+Hant",
    "values-b+yue",
    "values-b+yue+Hant",
]

NEW_103 = {
    "values": r"""1.0.3:

Two new experimental layouts
Phonetic 9-Key (experimental, large keys) and Phonetic 15-Key (experimental). Both add position-biased weighting inside each key: where you tap nudges the ranking, and never locks in a candidate.

1.0.2:
""",
    "values-b+zh": r"""1.0.3：

新增两套实验性键盘方案
音区九键（实验性，大按键版）、音区十五键（实验性）。两套键盘都支持按键内位置偏向加权：落点倾向辅助排序，不强制锁定候选。

1.0.2：
""",
    "values-b+zh+Hant": r"""1.0.3：

新增兩套實驗性鍵盤方案
音區九鍵（實驗性，大按鍵版）、音區十五鍵（實驗性）。兩套鍵盤都支援按鍵內位置偏向加權：落點傾向輔助排序，不強制鎖定候選。

1.0.2：
""",
    "values-b+yue": r"""1.0.3：

新增两套实验性键盘方案
音区九键（实验性，大按键版）、音区十五键（实验性）。两套键盘都支持按键内位置偏向加权：落点倾向辅助排序，唔强制锁定候选。

1.0.2：
""",
    "values-b+yue+Hant": r"""1.0.3：

新增兩套實驗性鍵盤方案
音區九鍵（實驗性，大按鍵版）、音區十五鍵（實驗性）。兩套鍵盤都支援按鍵內位置偏向加權：落點傾向輔助排序，唔強制鎖定候選。

1.0.2：
""",
}

def original_102(loc):
    raw = subprocess.run(
        ["git", "show", "HEAD:app/src/main/res/%s/strings.xml" % loc],
        capture_output=True,
        check=True,
    ).stdout.decode("utf-8")
    body = re.search(r'<string name="about_update_body">(.*?)</string>', raw, re.S).group(1)
    # 去掉开头的「本次更新（1.0.2）：」小标题，正文原样保留
    return body.split(r"\n", 1)[1]

def main():
    for loc in FILES:
        path = "app/src/main/res/%s/strings.xml" % loc
        text = io.open(path, encoding="utf-8").read()
        old = original_102(loc)
        # 换行必须写成字面的 \n：XML 里的真实换行会被 Android 折叠成一个空格，
        # 那样「小标题：换行正文」的格式就没了。旧文本来就只用 \n，不受影响。
        new_body = (NEW_103[loc] + old).replace("\n", r"\n")
        text = re.sub(
            r'(<string name="about_update_body">).*?(</string>)',
            lambda m: m.group(1) + new_body + m.group(2),
            text,
            count=1,
            flags=re.S,
        )
        io.open(path, "w", encoding="utf-8", newline="\n").write(text)
        print("ok", loc, len(new_body))

if __name__ == "__main__":
    main()
