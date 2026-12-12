"""
把被「只保留道路通名」规则误删的地名捞回来。

上次清理按「止于街/路/道/巷/里/徑/段/村/邨/圍/坊/鎮/鄉/縣/區/市」判定地名，
村落的短形式（馬山頭、根竹園、馬山崗、劉屋 …）因为止于「頭/園/崗/屋」全被删了，
只留下带「村」的长形式（馬山頭村）。结果是打三格拼音查三字词时一条都没有。

恢复分两类，都从清理前的备份整行复制，字段与算法保持一致：

  A. **短形式**：该词是现库里某个地名的前缀（馬山頭 ← 馬山頭村）。
     这是最可靠的信号——村名及其「XX村」写法在词库里是成对存在的。
  B. **聚落通名结尾**：止于頭/園/山/崗/嶺/灣/洲/洞/背/尾/仔/排/嘴/埔/涌/坑/澳/
     塘/角/環/沙/田/約/埗/滘/瀝/篤/塱/墩/坪/寮/塑/逕/窩/谷/島/嶼/屋，
     长度 2–4 字，且不含机构、商铺、屋苑后缀。

跑法：python tools/restore_geo.py
"""

import os
import random
import shutil
import sqlite3
import time

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
LIVE = os.path.join(ROOT, "app/src/main/assets/appdb.sqlite3")
LIVE_ASSOC = os.path.join(ROOT, "app/src/main/assets/assoc.sqlite3")
BACKUP_DIR = os.path.join(ROOT, "db-backup")
PRE = os.path.join(BACKUP_DIR, "appdb-20261212-073240-preclean.sqlite3")
PRE_ASSOC = os.path.join(BACKUP_DIR, "assoc-20261212-073659-preclean.sqlite3")

GEO_TAIL = set("街路道巷里徑段村邨圍坊鎮鄉縣區市")
SETTLE_TAIL = set("頭園山崗嶺灣洲洞背尾仔排嘴埔涌坑澳塘角環沙田約埗滘瀝篤塱墩坪寮塑逕窩谷島嶼屋")

BIZ = [
    "書店", "圖書館", "市場", "街市", "總站", "巴士", "小巴", "車站", "碼頭",
    "學校", "小學", "中學", "大學", "幼稚園", "幼兒園", "診所", "醫院", "銀行",
    "餐廳", "酒樓", "酒店", "賓館", "超市", "藥房", "藥業", "五金", "製品",
    "汽修", "車行", "車房", "地產", "物業", "裝修", "搬屋", "美甲", "美容",
    "髮型", "眼鏡", "珠寶", "金行", "電器", "電訊", "科技", "電子", "服裝",
    "食品", "飲食", "茶餐廳", "快餐", "麪包", "面包", "燒臘", "海鮮", "湘菜",
    "川菜", "菜館", "飯店", "食堂", "冰室", "士多", "便利店", "公司", "集團",
    "企業", "實業", "工業", "貿易", "工程", "批發", "門市", "商場", "大廈",
    "大樓", "廣場", "中心", "會所", "花園", "山莊", "別墅", "公寓", "豪庭",
    "華庭", "農莊", "茶園", "菜園", "果園", "草莓", "作坊", "廠", "店", "鋪",
    "舖", "號", "苑", "閣", "軒", "公園", "書屋", "出租", "淘寶", "五味",
    "你在", "舞園", "豐田", "汽車",
]

# 這批地址資料裡，「XX園 / XX屋」絕大多數是湘菜川菜館。它們跟村名同形，
# 只能靠菜系字避開：帶「湘 / 渝 / 荊 / 辣 / 鍋」的一律不要；帶「川」的
# 還要再要求止於園 / 館 / 屋（川龍、川田 是真地名，不能誤傷）。
FOOD = ("湘", "渝", "荊", "辣", "鍋", "菜館", "酒家", "意粉")


def main():
    stamp = time.strftime("%Y%m%d-%H%M%S")
    for path in (LIVE, LIVE_ASSOC):
        target = os.path.join(BACKUP_DIR, f"{os.path.basename(path)}-{stamp}-prerestore")
        shutil.copy2(path, target)
        print("備份", target)

    live = sqlite3.connect(LIVE)
    prefixes = set()
    for (word,) in live.execute("SELECT word FROM lexicon_core WHERE char_count >= 2;"):
        if word and word[-1] in GEO_TAIL:
            for cut in range(1, len(word)):
                prefixes.add(word[:cut])

    removed = [
        (int(parts[0]), parts[1])
        for parts in (line.split("\t") for line in open(
            os.path.join(BACKUP_DIR, "removed-20261212-073240.tsv"), encoding="utf-8"
        ).read().splitlines()[1:])
        if parts[2] == "非地名"
    ]

    short_forms = [
        (i, w) for i, w in removed
        if len(w) >= 2 and w in prefixes and not any(key in w for key in FOOD)
    ]
    short_ids = {i for i, _ in short_forms}
    settle_forms = [
        (i, w) for i, w in removed
        if i not in short_ids
        and w and w[-1] in SETTLE_TAIL
        and 2 <= len(w) <= 4
        and not any(key in w for key in BIZ)
        and not any(key in w for key in FOOD)
        and not ("川" in w and w[-1] in "園館屋")
    ]

    ids = [i for i, _ in short_forms] + [i for i, _ in settle_forms]
    words = [w for _, w in short_forms] + [w for _, w in settle_forms]
    print(f"短形式 {len(short_forms)} 條、聚落通名 {len(settle_forms)} 條，合計 {len(ids)} 條")

    before = live.execute("SELECT count(*) FROM lexicon_core;").fetchone()[0]
    live.execute(f"ATTACH DATABASE '{PRE}' AS bak;")
    live.execute("BEGIN;")
    for start in range(0, len(ids), 900):
        chunk = ids[start:start + 900]
        live.execute(
            f"INSERT OR IGNORE INTO lexicon_core SELECT * FROM bak.lexicon_core WHERE id IN ({','.join('?' * len(chunk))});",
            chunk,
        )
    live.commit()
    live.execute("DETACH DATABASE bak;")
    after = live.execute("SELECT count(*) FROM lexicon_core;").fetchone()[0]
    live.close()

    assoc = sqlite3.connect(LIVE_ASSOC)
    assoc_before = assoc.execute("SELECT count(*) FROM assoc;").fetchone()[0]
    assoc.execute(f"ATTACH DATABASE '{PRE_ASSOC}' AS bak;")
    assoc.execute("BEGIN;")
    for start in range(0, len(words), 900):
        chunk = words[start:start + 900]
        assoc.execute(
            f"INSERT OR IGNORE INTO assoc SELECT * FROM bak.assoc WHERE word IN ({','.join('?' * len(chunk))});",
            chunk,
        )
    assoc.commit()
    assoc.execute("DETACH DATABASE bak;")
    assoc_after = assoc.execute("SELECT count(*) FROM assoc;").fetchone()[0]
    assoc.execute("VACUUM;")
    assoc.close()

    log = os.path.join(BACKUP_DIR, f"restored-{stamp}.tsv")
    with open(log, "w", encoding="utf-8") as handle:
        handle.write("id\tword\trule\n")
        for i, w in short_forms:
            handle.write(f"{i}\t{w}\t短形式\n")
        for i, w in settle_forms:
            handle.write(f"{i}\t{w}\t聚落通名\n")

    print(f"詞庫 {before} → {after}（+{after - before}）")
    print(f"聯想庫 {assoc_before} → {assoc_after}（+{assoc_after - assoc_before}）")
    print("清單", log)
    random.seed(1)
    print("抽樣：", " / ".join(random.sample(words, min(40, len(words)))))


if __name__ == "__main__":
    main()
