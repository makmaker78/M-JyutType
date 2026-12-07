import io
import re
import sys

BASE = "app/src/main/res"

# (key, en, zh, yue)
ROWS = [
    ("about_update_heading",
     "What this build adds and changes",
     "相对原版改了什么",
     "相對原版改咗乜"),
    ("about_update_subtitle",
     "Additions and changes on top of the original project",
     "在原项目基础上做的增加与修改",
     "喺原項目基礎上做嘅增加同修改"),
    ("about_update_body",
     "Input layouts: 26-key, triple-stroke, Jyutping nine-key, plus a nine-key reverse lookup\n"
     "A bigger lexicon with online hot-word updates, and reverse-lookup tables restored\n"
     "Candidates can be filtered by reading in the expanded list, and missing characters are fixed\n"
     "Long-press a letter key to bind a tone directly\n"
     "Swipe up on the keyboard to clear (red hint); pull down on backspace or the undo key to undo (green hint)\n"
     "A dedicated newline key, plus undo and script switches on the toolbar",
     "输入方案：26 键、26 键三拼、粤拼九键，并新增九键反查\n"
     "词库扩充并支持联网热词更新，反查码表补回\n"
     "候选展开页可按读音筛选，修复部分常用字候选缺失\n"
     "长按字母键直接绑定声调\n"
     "键盘区上滑清空（红色提示），退格键或撤回键下拉撤回（绿色提示）\n"
     "新增换行键，工具栏加入撤回键与简繁切换",
     "輸入方案：26 鍵、26 鍵三拼、粵拼九鍵，並新增九鍵反查\n"
     "詞庫擴充並支援在線熱詞更新，反查碼表補回\n"
     "候選展開頁可按讀音篩選，修復部分常用字候選缺失\n"
     "長按字母鍵直接綁定聲調\n"
     "鍵盤區上滑清空（紅色提示），退格鍵或撤回鍵下拉撤回（綠色提示）\n"
     "新增換行鍵，工具列加入撤回鍵同簡繁切換"),
    ("about_app_subtitle",
     "Original project, licence and credits",
     "原项目、协议与致谢",
     "原項目、協議與致謝"),
    ("about_rednote_heading",
     "RedNote",
     "小红书",
     "小紅書"),
    ("about_rednote_body",
     "Follow the author on RedNote for updates and usage notes",
     "在小红书关注作者，获取更新与使用说明",
     "喺小紅書關注作者，獲取更新同使用說明"),
    ("about_rednote_label",
     "Open my RedNote profile",
     "打开我的小红书主页",
     "打開我嘅小紅書主頁"),
]

FILES = {
    "en": BASE + "/values/strings.xml",
    "zh": BASE + "/values-b+zh/strings.xml",
    "yue": BASE + "/values-b+yue/strings.xml",
}


def esc(text: str) -> str:
    return (text.replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;")
                .replace("'", "\\'")
                .replace("\n", "&#10;"))


def main() -> int:
    for index, (key, en, zh, yue) in enumerate(ROWS):
        values = {"en": en, "zh": zh, "yue": yue}
        for lang, path in FILES.items():
            with io.open(path, encoding="utf-8") as handle:
                content = handle.read()
            pattern = re.compile(
                r'(<string name="%s">)(.*?)(</string>)' % re.escape(key),
                re.DOTALL,
            )
            if pattern.search(content) is None:
                # key missing: insert before about_footer
                anchor = '<string name="about_footer">'
                insertion = '    <string name="%s">%s</string>\n    ' % (key, esc(values[lang]))
                content = content.replace(anchor, insertion + anchor, 1)
            else:
                content = pattern.sub(
                    lambda m: m.group(1) + esc(values[lang]) + m.group(3),
                    content,
                    count=1,
                )
            with io.open(path, "w", encoding="utf-8", newline="\n") as handle:
                handle.write(content)
    # about_links_heading is no longer used anywhere; drop it to avoid dead strings.
    for path in FILES.values():
        with io.open(path, encoding="utf-8") as handle:
            content = handle.read()
        content = re.sub(r'\s*<string name="about_links_heading">.*?</string>', "", content, flags=re.DOTALL)
        with io.open(path, "w", encoding="utf-8", newline="\n") as handle:
            handle.write(content)
    print("ok")
    return 0


if __name__ == "__main__":
    sys.exit(main())
