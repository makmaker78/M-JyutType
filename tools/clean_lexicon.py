#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""清理 lexicon_core 里的杂词。

清理对象（只删，不改）：
  1. 商铺、公司、学校、屋苑等机构名（含「店」「廠」「公司」「實業」等字样）；
  2. 同批导入里既不是街巷村，也不是地名的条目（商場、閣、苑、站、巴士總站等）；
  3. 用体貌词机械派生出来的组合（「要咗」「要過」「佢陪埋」这一类）。

保留：街、路、道、巷、里、徑、段、村、邨、圍、坊、鎮、鄉、縣、區、市 结尾的地名。
单字条目不动。

执行前会把原库备份到 db-backup/，并把删掉的每一条写进 db-backup/removed-<时间>.tsv，便于回溯。
"""

import os
import sqlite3
import sys
import time

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
DB = os.path.join(ROOT, "app/src/main/assets/appdb.sqlite3")
BACKUP_DIR = os.path.join(ROOT, "db-backup")

BIZ_KEYWORDS = [
    "店", "廠", "厂", "舖", "铺", "公司", "實業", "实业", "工業", "工业",
    "電器", "电器", "紙品", "纸品", "汽修", "士多", "菜館", "菜馆", "集團", "集团",
    "有限", "五金", "製品", "制品", "貿易", "贸易", "工程", "批發", "批发",
    "門市", "门市", "超市", "藥房", "药房", "診所", "诊所", "銀行", "银行",
    "學校", "学校", "小學", "小学", "中學", "中学", "大學", "大学",
    "幼兒園", "幼儿园", "消防局", "警署", "郵局", "邮局", "市場", "市场",
    "大廈", "大厦", "花園", "花园", "山莊", "山庄", "別墅", "别墅", "公寓",
    "酒店", "賓館", "宾馆", "酒家", "餐廳", "餐厅", "商場", "商场", "中心",
    "大樓", "大楼", "商行", "企業", "企业", "會所", "經銷", "经销", "美容",
    "眼鏡", "眼镜", "藥業", "药业", "地產", "地产", "物業", "物业",
    "裝修", "装修", "運輸", "运输", "物流", "汽車", "汽车", "電訊", "电讯",
    "科技", "電子", "电子", "服裝", "服装", "食品", "飲食", "饮食",
    "茶餐廳", "快餐", "麵包", "面包", "燒臘", "烧腊", "海鮮", "海鲜",
    "珠寶", "珠宝", "金行", "電業", "电业", "電機", "电机", "機械", "机械",
    "塑膠", "塑胶", "印刷", "包裝", "包装", "針織", "针织", "製衣", "制衣",
    "傢俬", "傢具", "建材", "車行", "车行", "髮型", "发型", "桑拿", "按摩",
    "補習", "补习", "安老", "護老", "养老", "物業", "車位", "车位",
]

GEO_TAIL = set("街路道巷里徑段村邨圍坊鎮鄉縣區市")

MARK_TAIL = set("咗緊過埋吓住起落開完")

# 只有这些编号之后的条目可能是导入的机构名 / 机械派生词；
# 之前的都是词典原始条目，一律不动。
POI_START = 215000
POI_END = 270000
MARK_START = 270000


def main() -> int:
    os.makedirs(BACKUP_DIR, exist_ok=True)
    stamp = time.strftime("%Y%m%d-%H%M%S")
    backup = os.path.join(BACKUP_DIR, f"appdb-{stamp}-preclean.sqlite3")
    print(f"备份 {DB} -> {backup}")
    with open(DB, "rb") as src, open(backup, "wb") as dst:
        while True:
            chunk = src.read(4 * 1024 * 1024)
            if not chunk:
                break
            dst.write(chunk)

    connection = sqlite3.connect(DB)
    cursor = connection.cursor()
    rows = cursor.execute(
        "SELECT id, word, char_count FROM lexicon_core ORDER BY id"
    ).fetchall()
    before = len(rows)

    removes = []  # (id, word, 原因)
    for row_id, word, char_count in rows:
        if POI_START <= row_id < POI_END:
            if any(keyword in word for keyword in BIZ_KEYWORDS):
                removes.append((row_id, word, "机构名"))
            elif not (word and word[-1] in GEO_TAIL and len(word) <= 6):
                removes.append((row_id, word, "非地名"))
        elif row_id >= MARK_START and char_count >= 2 and word and word[-1] in MARK_TAIL:
            removes.append((row_id, word, "机械派生"))

    log_path = os.path.join(BACKUP_DIR, f"removed-{stamp}.tsv")
    with open(log_path, "w", encoding="utf-8") as log:
        log.write("id\tword\treason\n")
        for row_id, word, reason in removes:
            log.write(f"{row_id}\t{word}\t{reason}\n")

    cursor.executemany(
        "DELETE FROM lexicon_core WHERE id = ?", [(row_id,) for row_id, _, _ in removes]
    )
    connection.commit()
    after = cursor.execute("SELECT COUNT(*) FROM lexicon_core").fetchone()[0]
    connection.execute("VACUUM")
    connection.close()

    print(f"删除 {len(removes)} 条，{before} -> {after}")
    print(f"删除明细 {log_path}")
    return 0


if __name__ == "__main__":
    sys.exit(main())
