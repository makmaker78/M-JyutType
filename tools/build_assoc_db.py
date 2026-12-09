# -*- coding: utf-8 -*-
"""生成「联想词库」assets/assoc.sqlite3。

用法（仓库根目录）：
    python tools/build_assoc_db.py

## 为什么单独建一个库

主词库 appdb.sqlite3 有 106MB、25.3 万条，是「拼音 → 字词」的正查引擎，表上
没有 word 前缀索引。联想要做的是「已打好的文字 → 以它开头的短语」，属于另一种
访问形态：前缀区间扫描。往主库加索引要重新生成 106MB 资产，风险大；单独建一个
十几 MB 的小库，坏了也不影响输入。

## 词条来源

1. 主库 `lexicon_core` 里 2–6 字的纯中文词（约 21.6 万条），按 complexity
   换算成频次：complexity 越小越常用，freq = 1_000_000 / complexity；
2. 脚本内置的人工清单：成语、歇后语、粤语俚语、粤语歇后语、粤语常用短句。
   这批条目主库未必收录（尤其是歇后语和整句），是联想质量的关键补充。

## 简繁双列

库里同时存 `word`（原文，繁体为主）与 `simple`（简体形式）。
用户界面切简体时查 simple 列，切繁体时查 word 列，两条索引各管一边。
简繁映射取自主库的 `variant_sim` 表（繁体 → 简体，4124 条）。
"""
import io
import os
import re
import sqlite3

SRC = "app/src/main/assets/appdb.sqlite3"
DST = "app/src/main/assets/assoc.sqlite3"

# 词条类别
KIND_WORD = 0      # 主库词条
KIND_IDIOM = 1     # 成语
KIND_XIEHOUYU = 2  # 歇后语
KIND_SLANG = 3     # 粤语俚语 / 俗语
KIND_YUE_XIEHOU = 4  # 粤语歇后语
KIND_SENTENCE = 5  # 常用短句

# 频次：同一类里没有先后信息，给一个保守档位，让主库里真正的常用词排在前面。
FREQ = {
    KIND_IDIOM: 800,
    KIND_XIEHOUYU: 300,
    KIND_SLANG: 1200,
    KIND_YUE_XIEHOU: 300,
    KIND_SENTENCE: 600,
}

IDIOMS = """
一石二鳥 一舉兩得 一鳴驚人 一箭雙雕 一見如故 一網打盡 一諾千金 一帆風順
三心兩意 千方百計 千鈞一髮 千變萬化 天羅地網 井井有條 五花八門 五光十色
不恥下問 不勞而獲 亡羊補牢 以身作則 出類拔萃 半途而廢 司空見慣 四通八達
守株待兔 如魚得水 名副其實 因地制宜 多多益善 好高騖遠 如願以償 安居樂業
年富力強 有備無患 百發百中 自相矛盾 自強不息 刮目相看 刻舟求劍 事半功倍
來龍去脈 兩全其美 卧薪嘗膽 周而復始 和顏悅色 欣欣向榮 念念不忘 拍案叫絕
明目張膽 東張西望 津津有味 恰到好處 迫不及待 持之以恆 指鹿為馬 按部就班
春風化雨 望梅止渴 畫蛇添足 畫龍點睛 異想天開 脫胎換骨 無獨有偶 無微不至
循序漸進 意氣風發 愚公移山 愛不釋手 萬眾一心 萬無一失 義不容辭 勢如破竹
葉公好龍 輕而易舉 對牛彈琴 精益求精 聚沙成塔 與眾不同 蓋世無雙 廢寢忘食
瞎子摸象 談虎色變 賞心悅目 錦上添花 龍飛鳳舞 優柔寡斷 濫竽充數 掩耳盜鈴
臨渴掘井 舉一反三 膽大心細 繞樑三日 顛倒是非 驚弓之鳥 引人入勝 心曠神怡
心平氣和 忐忑不安 恍然大悟 恰到好處 一氣呵成 水到渠成 名副其實 相得益彰
"""

XIEHOUYU = """
外甥打燈籠——照舊
泥菩薩過江——自身難保
啞巴吃黃連——有苦說不出
豬八戒照鏡——裡外不是人
十五個吊桶打水——七上八下
竹籃打水——一場空
黃鼠狼給雞拜年——沒安好心
和尚打傘——無法無天
小蔥拌豆腐——一清二白
芝麻開花——節節高
鐵公雞——一毛不拔
狗咬呂洞賓——不識好人心
貓哭老鼠——假慈悲
熱鍋上的螞蟻——團團轉
騎驢看唱本——走著瞧
韓信點兵——多多益善
姜太公釣魚——願者上鉤
周瑜打黃蓋——一個願打一個願挨
司馬昭之心——路人皆知
魯班門前弄大斧——不自量力
大水沖了龍王廟——一家人不認一家人
老鼠鑽風箱——兩頭受氣
瞎子點燈——白費蠟
禿子頭上的蝨子——明擺著
茅坑裡的石頭——又臭又硬
啞巴見面——無話可說
半夜敲門——心驚肉跳
"""

YUE_SLANG = """
唔該晒 唔該你 唔好意思 得閒飲茶 冇問題 冇所謂 冇法子 搞掂 搞唔掂
掂過碌蔗 一舊飯 一頭霧水 七國咁亂 九唔搭八 亂晒龍 冇眼睇 有排等
好耐冇見 下次飲茶 唔使客氣 咁都得 真係唔該 你話事 慢慢嚟 等陣先
唔係好明 有冇搞錯 唔關我事 咁啱 唔記得 好正 好鬼正 勁正 頂唔順
唔舒服 病咗 返工 放工 食飯 睇戲 行街 買嘢 沖涼 瞓覺 起身 早唞
唔識做 唔夠喉 唔夠用 唔夠力 唔夠錢 好鬼煩 好鬼攰 死死地氣 一粒字
一粒鐘 一大朝早 一齊去 一齊食 一齊玩 冇乜嘢 有乜嘢 做乜嘢 點解會咁
邊度有 幾時得 幾多錢 邊個嚟 咁樣做 咁樣講 唔該借借 唔該等等
食咗飯未 你去邊度 我而家返工 聽日見 後日見 下個禮拜 上個禮拜
好耐之前 好快就到 即刻嚟 陣間見 得閒打畀我 你講咩話 我聽唔清楚
唔該幫我 唔該晒你 麻煩你幫手 我想問下 我想買 我想食 我想去
"""

YUE_XIEHOU = """
牛皮燈籠——點極唔明
水浸眼眉——冇眼睇
盲公食湯丸——心中有數
跛手打鑼——唔使慌
隔夜油炸鬼——冇厘火氣
床下底劈柴——撞板
黃鱔上沙灘——唔死一身潺
老鼠拉龜——冇埞埋手
風吹雞蛋殼——財散人安樂
阿崩叫狗——越叫越走
泥水佬開門口——過得自己過得人
單眼佬睇老婆——一眼睇晒
太平紳士——有得睇冇得食
"""

SENTENCES = """
唔該幫我睇下
今日天氣好好
你食咗飯未
我等陣先返
聽日見
唔該晒你
麻煩你幫手
我想問下
呢個幾錢
有冇折
唔該埋單
我要一杯凍檸茶
唔該畀我張單
我想訂位
幾點開門
有冇位
我等緊人
我唔得閒
下次再約
早唞啦
路上小心
慢慢行
記得食藥
著多件衫
唔好遲到
我到了
我快到了
五分鐘到
你喺邊度
我正在路上
唔該借過
唔好意思打擾
請問洗手間喺邊
呢度附近有冇超市
可唔可以幫我影張相
我唔太識講廣東話
可以講慢啲嗎
"""


def load_variant_sim(conn):
    table = {}
    for source, target in conn.execute("select source, target from variant_sim"):
        table[chr(source)] = chr(target)
    return table


def to_simple(text, table):
    return "".join(table.get(ch, ch) for ch in text)


def split_list(block):
    """按空白切詞。

    成語／俚語那幾段是一行寫好幾個、用空白隔開；歇後語和短句是一行一條。
    統一用 split() 兩邊都吃得下（歇後語裡的「——」不含空白，不會被切斷）。
    """
    return block.split()


def main():
    if os.path.exists(DST):
        os.remove(DST)
    source = sqlite3.connect(SRC)
    variant = load_variant_sim(source)
    cjk = re.compile(r"^[\u4e00-\u9fff]+$")

    rows = source.execute(
        "select word, complexity from lexicon_core where char_count between 2 and 6"
    ).fetchall()

    best = {}
    for word, complexity in rows:
        if not cjk.match(word):
            continue
        previous = best.get(word)
        if previous is None or complexity < previous:
            best[word] = complexity

    target = sqlite3.connect(DST)
    target.execute("pragma journal_mode = off")
    target.execute("pragma synchronous = off")
    target.execute(
        "create table assoc ("
        "word text not null, "
        "simple text not null, "
        "freq integer not null, "
        "kind integer not null, "
        "primary key (word))"
    )

    # 人工清單先寫，並且用 INSERT OR REPLACE；主庫詞條後寫、用 OR IGNORE，
    # 保證「詞庫裡剛好也有這條」時不把人工條目的頻次蓋掉。
    manual = []
    for kind, block in [
        (KIND_IDIOM, IDIOMS),
        (KIND_XIEHOUYU, XIEHOUYU),
        (KIND_SLANG, YUE_SLANG),
        (KIND_YUE_XIEHOU, YUE_XIEHOU),
        (KIND_SENTENCE, SENTENCES),
    ]:
        for word in split_list(block):
            manual.append((word, to_simple(word, variant), FREQ[kind], kind))

    seen = set()
    unique_manual = []
    for item in manual:
        if item[0] in seen:
            continue
        seen.add(item[0])
        unique_manual.append(item)
    target.executemany(
        "insert or replace into assoc (word, simple, freq, kind) values (?,?,?,?)",
        unique_manual,
    )

    bulk = []
    for word, complexity in best.items():
        if word in seen:
            continue
        # 詞庫詞的頻次壓在 1–2000 這一檔，和人工條目同一個量級：
        # complexity 小的（常用詞）自然排前，生僻詞沉底，品牌名／人名不會蓋過常用詞。
        freq = max(1, 20_000 // max(complexity, 10))
        bulk.append((word, to_simple(word, variant), freq, KIND_WORD))
    target.executemany(
        "insert or ignore into assoc (word, simple, freq, kind) values (?,?,?,?)", bulk
    )

    # 只建 simple 一條索引：繁體前綴先做 繁→簡 映射再查 simple，
    # 簡繁兩種輸入共用同一條索引，省下幾 MB 和一半寫入時間。
    target.execute("create index ix_assoc_simple on assoc (simple, freq desc)")
    target.commit()
    target.execute("vacuum")
    target.close()
    source.close()

    size = os.path.getsize(DST)
    print("人工條目: %d（去重後）" % len(unique_manual))
    print("詞庫條目: %d" % len(bulk))
    print("總計: %d" % (len(unique_manual) + len(bulk)))
    print("檔案: %s  %.1f MB" % (DST, size / 1024 / 1024))


if __name__ == "__main__":
    main()
