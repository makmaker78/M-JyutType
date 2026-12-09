# M-JyutType

> **非官方构建。** 本项目是 [yuetyam/jyutping-android](https://github.com/yuetyam/jyutping-android)（v0.68.0）的二次开发版本，  
> 与原作者**没有任何隶属或授权关系**，不代表原作者，也不应被当作官方版本传播。  
> 原项目的版权声明、致谢与作者信息全部保留。
>
> 应用名 **M-JyutType**，包名 `com.mjyuttype.ime`，与原版（`org.jyutping.jyutping`）互不覆盖，可同机共存。

版本 `1.0.3`（versionCode 91）　|　修改者 **mak**　|　仅 Android

原版是 Android 上的粤语拼音输入法，采用[香港语言学学会粤语拼音方案](https://jyutping.org/jyutping)。  
本版在原版基础上扩大词库、重做退格手势与撤销、加入声调快捷，并把设置页改成分类导航。

---

## 具体更新

下表只列**用户能感知的行为差异**，逐条对应代码。

| 项目   | 本版 M-JyutType 1.0.3                                                                        |
| ---- | ------------------------------------------------------------------------------------------ |
| 词库   | 270,470 行 / **253,521 个去重词**（+80,372 词，+46%；含从 rime-cantonese 词组表派生的 53,631 条），并支持在线同步上游词表 |
| 输入方案 | **6 套**：26 键、26 键三拼、粤拼九键、九键反查，外加两套新的**音区键盘**（大九键音区、十五键音区，见下一节）；九键左上角为 **AA**（按一下直接出 `aa`）     |
| 音区键盘 | **新增**「大九键音区」「十五键音区」两套实验方案：按键按**声母 / 元音 / 韵尾**分区重排，格位大、看得清；落点偏向参与排序（不锁死候选）                     |
| 声调输入 | 另加九键**长按** AA/ABC/DEF/GHI/JKL/MNO 为当前音节定 1–6 声，不必上滑或切页；短按仍是字母；音区九键长按 9 格分别定 1–9 声                     |
| 退格键  | 单击删一字；长按每 90ms 连删；**左滑分两档（12dp 起逐字慢删、48dp 起快速连删）**；**右滑撤销一段**；主键盘、数字页、符号页、编辑面板共用同一套手势      |
| 撤销   | 输入法自己记账：**一次删除动作 = 一段**，右滑一次只还一段                                                           |
| 上滑   | **两档**：轻拉（16dp 起）只退预览区、每 120ms 一格；重拉（48dp 起）清整段预览；预览空了才清已上屏文字，输入框也空了才清撤销记录                 |
| 读音筛选 | **新增**展开页顶部筛选栏；九键读音栏修好不再塌陷；两处都是临时筛选，点另一个读音直接换，选字上屏自动解除，选中高亮清晰                                |
| 设置页  | **首页分类入口 + 二级分组卡片**（键盘设置 / 输入设置 / 候选与词库 / 关于）                                                  |

**没有改变**：粤拼编码与读音匹配规则、词库底层用字（沿用上游的繁体字形，简体由字符集转换生成）、输入法服务的整体架构。  
键位尺寸与工具栏宽度有过微调，已在上面各行写明，不单列。

本仓库保留了上游的完整提交历史，`master` 分支与上游 `master` 完全一致，  
本版的全部改动都在 `feature/makmaker78-v2` 分支。  
逐行差异可直接看本仓库的对比（`master` 即上游状态，等价于与上游的差异）：  
<https://github.com/makmaker78/M-JyutType/compare/master...feature/makmaker78-v2>

词库那两个数字可以自己复核：

```bash
# 上游
git show master:preparing/src/main/resources/jyutping.txt | wc -l          # 行数 185,711
git show master:preparing/src/main/resources/jyutping.txt | cut -f1 | sort -u | wc -l   # 去重 173,149

# 本版（装入 appdb.sqlite3 后）
sqlite3 app/src/main/assets/appdb.sqlite3 "select count(*) from lexicon_core"                  # 行数 270,470
sqlite3 app/src/main/assets/appdb.sqlite3 "select count(distinct word) from lexicon_core"     # 去重 253,521
```

> 关于 AA 键的取舍：`aa` 是粤语里最常用的长元音韵腹，原本要连按两次 `a` 所在的键。  
> 现在一次按下就出两个字母，代价是这一格不再是反查键 —— 需要反查的用户请选「九键反查」方案。

---

## 两套「音区」键盘（1.0.3 新增，实验性）

普通九键把 26 个字母按 `ABC` / `DEF` 均分进 9 格，**一格压着三四个字母，重码特别多**：
`ng`、`aa`、`yu` 这种两字母音素被拆散，`b` 和 `p` 这种发音部位相同、最容易按错的音反而隔得很远。

音区键盘就是针对这一点：按 **声母 / 元音 / 韵尾** 重新分区，同一格里的音素发音部位相近；
再把落点偏向算进去 —— 手指按在哪一角，那一角的音就往前排。格子也做得更大。

### 大九键音区（3 行 × 3 格）

![大九键音区格位示意](docs/images/sound-nine-key.png)

一格四个音，就摆左上、右上、左下、右下四角；一格三个音的，上排两个、下面那个居中。
键顶正中那枚小数字，是长按这一格要定的声调。

| 位置 | 第 1 格 | 第 2 格 | 第 3 格 |
| --- | --- | --- | --- |
| 第 1 行 · 声母 | `b p m f`<br>双唇音 · 唇齿音 | `d t n l`<br>舌尖音 | `g k h ng`<br>软腭音 · 喉音 |
| 第 2 行 · 声母／元音 | `z c s j`<br>齿音 · 硬腭半元音 | `a aa e i`<br>前元音 | `u o oe yu`<br>后元音 · 圆唇元音 |
| 第 3 行 · 半元音／韵尾 | `w gw kw`<br>半元音 · 圆唇化声母 | `n m ng`<br>鼻音韵尾 | `k t p`<br>入声塞尾 |

表格里的书写顺序，就是键面上的位置顺序：左上 → 右上 → 左下 → 右下。

### 十五键音区（4 + 4 + 4 + 3）

同一套分区摊到 15 个更大的键面：前三行各 4 格，最后一行 3 格平均铺满整行。格子宽，音素一行排开。

![十五键音区格位示意](docs/images/sound-sixteen-key.png)

| 位置 | 第 1 格 | 第 2 格 | 第 3 格 | 第 4 格 |
| --- | --- | --- | --- | --- |
| 第 1 行 · 声母 | `b p`<br>双唇塞音 | `m f`<br>双唇鼻音 · 唇齿擦音 | `d t`<br>舌尖塞音 | `n l`<br>舌尖鼻音 · 边音 |
| 第 2 行 · 声母 | `g h`<br>软腭塞音 · 喉擦音 | `k ng`<br>软腭塞音 · 软腭鼻音 | `z c`<br>齿龈塞擦音 | `s j`<br>齿龈擦音 · 硬腭半元音 |
| 第 3 行 · 元音 | `a aa`<br>低元音 | `e eu i`<br>前元音 | `o oe`<br>圆唇元音 | `u yu`<br>圆唇高元音 |
| 第 4 行 · 半元音／韵尾 | `w gw kw`<br>半元音 · 圆唇化声母 | `m n ng`<br>鼻音韵尾 | `p t k`<br>入声塞尾 | — |

### 几处合并

- **`i` 併进 `e eu i`**：四格元音里原本没有 `i`，而 `i` 是粤拼最高频的韵母之一（你 `nei`、係 `hai`、食 `sik`、星 `sing`），
  缺了这个键盘就没法用。三者都是前元音，放一起最自然。
- **`ng` 併进 `k`**：`ng` 也当声母（我 `ngo`、牙 `ngaa`、牛 `ngau`、外 `ngoi`），不能只留在韵尾区。
- **韵尾区照样保留 `n m ng` 与 `k t p`**：同一个音素在声母位置和韵尾位置各有一个键，
  程序就不必猜「这次按的到底是声母还是韵尾」。

**这一步不算好做法，只是暂时没找到更好的。** `n`、`m`、`ng`、`k`、`t`、`p` 在两边各占一格，
同一个音素占两个位置：每格本来放三个音，现在要挤到四个，键位被重复吃掉，重码率跟着高上去。
可只留一处也不行——打声母 `ng`（我 `ngo`、牙 `ngaa`、牛 `ngau`、外 `ngoi`）就得去借韵尾键，
程序还得猜这次按的是声母还是韵尾。两边怎么取舍还没想清楚，先这样，后续再研究。

### 落点与声调

- **落点只加权，不锁死。** 手指落在格子偏哪一角，那一角的音素加分；正中则完全不加、大家持平。
  它只改排序，**不会把其他音素从候选里剔掉** —— 按歪了最多是候选顺序变一变，不会打不出来。
- **九键长按定声调。** 第 1、2 行六格依次定 1–6 声，第 3 行三格定 7–9 声（入声）。
  短按照旧送音素，不弹面板、没有常驻声调条。
- **十五键暂无声调交互**：长按无效果，另行设计。

---

## 安装前必读

- **包名已改为 `com.mjyuttype.ime`**，与官方版（`org.jyutping.jyutping`）是两个独立应用，**可以同机共存**。
- 直接覆盖安装即可升级；与官方版包名不同，可同时存在、互不覆盖。
- 本版只是个人定制，**不发布到 Google Play / F-Droid 等商店**，请勿代为提交。

---

## 在线更新词库

设置 → 候选与词库 → 「立即检查词库更新」，会给出明确结果；开机后也会在 Wi-Fi 下静默检查一次（24 小时一次）。

- 同步两个上游文件：`jyut6ping3.words.dict.yaml`（带粤拼的词，直接入库）与 `jyut6ping3.phrase.dict.yaml`（只有词、无粤拼，逐字取音、只收每个字读音唯一的词组）。
- 直接同步开源词典 **rime/rime-cantonese**（CC BY 4.0 / ODbL），经 **jsDelivr（cdn / fastly / gcore 三节点）** 转发，国内无需任何特殊网络环境，也不需要作者自己的服务器、账号或令牌。
- 写入是幂等的（`INSERT ... WHERE NOT EXISTS`），重复同步不会产生重复词条；同步到的词会留底，APK 升级重建主库后自动重放。
- 全部失败时只提示「连不上词库服务器」，不影响打字。

---

## 隐私

- **不收集、不上传任何输入内容**，没有统计 SDK、没有崩溃上报、没有账号体系。
- 唯一的网络请求是下载上面那两个上游词表文件；请求里没有设备标识，也没有用户输入。
- 代码层加了**域名白名单**：只允许访问上面列出的几个 CDN 域名，且必须是 HTTPS；即使地址被改、或请求发生跳转，流量也出不了这份名单。
- 已关闭系统云备份（`allowBackup="false"`，并在 `data_extraction_rules.xml` 里显式排除），设置不会随 Google 云备份离开设备。
- 全部权限只有三个：`VIBRATE`（按键震动）、`INTERNET` 与 `ACCESS_NETWORK_STATE`（仅用于词库更新）。

---

## 词库来源与许可

| 数据         | 来源                                                                                                  | 许可                                            |
| ---------- | --------------------------------------------------------------------------------------------------- | --------------------------------------------- |
| 粤语词条       | [rime-cantonese](https://github.com/rime/rime-cantonese) `jyut6ping3.words.dict.yaml`（2026.08.10 版） | **CC BY 4.0 + ODbL**（上游另附 `LICENSE-ODbL`），已署名 |
| 粤语词组（派生读音） | 同上 `jyut6ping3.phrase.dict.yaml`（2021.09.05 版，只有词、无读音，逐字取音）                                         | 同上                                            |
| 生僻字读音      | [Unicode Unihan](https://www.unicode.org/Public/UCD/latest/ucd/Unihan.zip) `kCantonese`             | Unicode Terms of Use                          |
| 简繁转换       | [OpenCC](https://github.com/BYVoid/OpenCC) 字表与词组表                                                   | Apache-2.0                                    |
| 项目源码       | 上游 yuetyam/jyutping-android                                                                         | **CC0 1.0**（见 `COPYING.txt`）                  |

完整记录、修改说明与逐项署名见 [`THIRD_PARTY_LEXICON_NOTICES.md`](THIRD_PARTY_LEXICON_NOTICES.md)，  
相关许可全文在 `licenses/` 目录。



---

## 致谢

- 上游项目与原作者：[yuetyam/jyutping-android](https://github.com/yuetyam/jyutping-android)  
  （更早的仓库：[bingzheung/jyutping-android](https://github.com/bingzheung/jyutping-android)）
- 其他平台版本：[iOS / macOS](https://github.com/yuetyam/jyutping) ·  
  [Windows](https://github.com/yuetyam/jyutping-windows) ·  
  [HarmonyOS](https://github.com/yuetyam/jyutping-harmony)
- [Rime-Cantonese](https://github.com/rime/rime-cantonese)、[OpenCC](https://github.com/BYVoid/OpenCC)、  
  Unicode Unihan、[JetBrains](https://www.jetbrains.com/)（开源开发授权）

原项目的捐赠入口属于原作者，与本版无关：<https://jyutping.app/donate>

---

## 许可

本仓库**源代码**沿用上游的 **CC0 1.0 Universal**（见 `COPYING.txt`），可自由使用、修改与分发。

需要注意 CC0 **只覆盖代码**，不覆盖：原作者的名称与标识、第三方词库数据、以及「Jyutping / 粤拼输入法」在应用商店中的身份。  
第三方数据的许可与署名义务见上表与 `THIRD_PARTY_LEXICON_NOTICES.md`。

---

## 声明

1.本项目大部分代码由大模型生成，作者看代码如同看天书。如有侵权，欢迎联系，火速删除。

2.目前只提供安卓版本，本人只用安卓机。想要其他平台版本，请自行找大模型帮忙编译！😂
