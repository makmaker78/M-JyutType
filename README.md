# M-JyutType

> **非官方构建。** 本项目是 [yuetyam/jyutping-android](https://github.com/yuetyam/jyutping-android)（v0.68.0）的二次开发版本，
> 与原作者**没有任何隶属或授权关系**，不代表原作者，也不应被当作官方版本传播。
> 原项目的版权声明、致谢与作者信息全部保留。
>
> 应用名 **M-JyutType**，包名 `com.mjyuttype.ime`，与原版（`org.jyutping.jyutping`）互不覆盖，可同机共存。

版本 `1.0.1`（versionCode 89）　|　修改者 **mak**　|　仅 Android

原版是 Android 上的粤语拼音输入法，采用[香港语言学学会粤语拼音方案](https://jyutping.org/jyutping)。
本版在原版基础上扩大词库、重做退格手势与撤销、加入声调快捷，并把设置页改成分类导航。

---

## 与原版的区别

下表只列**用户能感知的行为差异**，逐条对应代码。

| 项目 | 原版 0.68.0 | 本版 M-JyutType 1.0.1 |
|---|---|---|
| 词库 | 185,711 行 / **173,149 个去重词** | 270,470 行 / **253,521 个去重词**（+80,372 词，+46%；含从 rime-cantonese 词组表派生的 53,631 条），并支持在线同步上游词表 |
| 输入方案 | **3 套**：26 键、26 键三拼、九键（左上角为 R / V / X / Q 反查） | **4 套**：把九键左上角改为 **AA**（按一下直接出 `aa`），另复制一套保留原版的 **R / V / X / Q 反查** |
| 声调输入 | 拼写状态下敲 `1`–`6` 即为声调（`toneSet` 只收 1–6）；26 键的数字藏在字母键的上滑候选里（键帽上方标着对应数字，如 q 键标 1、t 键标 5），也可切到数字页敲 | 另加九键**长按** AA/ABC/DEF/GHI/JKL/MNO 为当前音节定 1–6 声，不必上滑或切页；短按仍是字母 |
| 123 与符号键 | 单一入口 | **短按进数字页，长按进符号页**；数字页右侧的等号、加号换成**换行键**，避免误触 |
| 退格键 | 单击删一字 | **单击删一字 / 长按每 90ms 连删 / 左滑慢删或快删 / 右滑撤销 / 上滑清空**，三处退格键统一 |
| 撤销 | 输入法没有自己的撤销栈，删除只能靠宿主 App 的撤销（多数 App 不支持） | 输入法自己记账：**一次删除动作 = 一段**，右滑一次只还一段 |
| 上滑清空 | — | **两档**：轻拉只退预览区（每 120ms 退一格）；重拉整段清预览，预览空了才清已上屏文字，输入框也空了才清撤销记录 |
| 读音筛选 | 展开页有筛选栏；九键左侧读音栏点一个读音后**整列被替换成单项**，要再点一次才回退 | 两处都改为**临时**筛选：更多页顶部筛选栏、九键左侧读音栏；点另一个读音直接换，选字上屏自动解除，不做高亮 |
| 简繁 | 候选栏简/繁键 + 设置里三个相关选项 | 只留候选栏那颗键，设置项删除；界面固定简体 |
| 设置页 | 一条长列表（`LazyColumn` 里十余个连续区块） | **首页分类入口 + 二级分组卡片**（键盘 / 输入 / 候选与词库 / 关于） |
| 关于页 | 原作者 Instagram / Threads / Telegram / QQ / 邮箱等入口 | 只留小红书入口，附 8 条本版改动说明 |

**没有改变**：粤拼编码与读音匹配规则、词库底层用字（仍是简体字形，繁体由转换生成）、输入法服务的整体架构。
键位尺寸与工具栏宽度有过微调，已在上面各行写明，不单列。

**怎么核对这张表**：本仓库保留了上游的完整提交历史，`master` 分支与上游 `master` 完全一致，
本版的全部改动都在 `feature/makmaker78-v2` 分支。
逐行差异可直接用 GitHub 的跨仓库对比查看：
<https://github.com/yuetyam/jyutping-android/compare/master...YOUR_GITHUB_NAME:feature/makmaker78-v2>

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

## 安装前必读

- **包名已改为 `com.mjyuttype.ime`**，与官方版（`org.jyutping.jyutping`）是两个独立应用，**可以同机共存**。
- 从 0.68.1-mak（versionCode 87 及以前）升级过来属于换身份，**新版不会覆盖旧版**，需先卸载旧版。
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

| 数据 | 来源 | 许可 |
|---|---|---|
| 粤语词条 | [rime-cantonese](https://github.com/rime/rime-cantonese) `jyut6ping3.words.dict.yaml`（2026.08.10 版） | **CC BY 4.0 + ODbL**（上游另附 `LICENSE-ODbL`），已署名 |
| 粤语词组（派生读音） | 同上 `jyut6ping3.phrase.dict.yaml`（2021.09.05 版，只有词、无读音，逐字取音） | 同上 |
| 生僻字读音 | [Unicode Unihan](https://www.unicode.org/Public/UCD/latest/ucd/Unihan.zip) `kCantonese` | Unicode Terms of Use |
| 简繁转换 | [OpenCC](https://github.com/BYVoid/OpenCC) 字表与词组表 | Apache-2.0 |
| 项目源码 | 上游 yuetyam/jyutping-android | **CC0 1.0**（见 `COPYING.txt`） |

完整记录、修改说明与逐项署名见 [`THIRD_PARTY_LEXICON_NOTICES.md`](THIRD_PARTY_LEXICON_NOTICES.md)，
相关许可全文在 `licenses/` 目录。

莞宝片（东莞 / 宝安 / 围头）粤语未收录 —— 没有找到许可允许再分发的公开词表，不编造读音。

---

## 构建

前置：JDK 21，以及能打开 AGP 9.5.1 工程的 Android Studio（本工程 `compileSdk 37`）。

```bash
git clone https://github.com/YOUR_GITHUB_NAME/jyutping-android-mak.git
cd jyutping-android-mak

# 词库数据库不在仓库内（106 MB，超过 GitHub 单文件上限），
# 先从 Releases 页面下载 appdb.sqlite3，放进 assets：
cp path/to/appdb.sqlite3 app/src/main/assets/

./gradlew :app:assembleDebug
```

产物：`app/build/outputs/apk/debug/app-debug.apk`

> **不要用 `cd preparing && ./gradlew run` 建库。**
> `preparing/Main.kt` 只跑 `KeyboardDataPreparer` 与 `AppDataPreparer`，生成出来的库只有 18 张表；
> 运行期反查要用的 `pinyin_lexicon`、`cangjie_table`、`quick_table`、`stroke_table`、`structure_table`、
> `syllable_pinyin_table` 六张表不在其中，装上去反查是坏的，库也会从 106 MB 缩到 52 MB。
>
> 需要扩充词表时，用 `tools/insert_phrases.py` 往 `lexicon_core` **增量追加行**，不要整库重建。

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

本项目为个人兴趣改版，按现状（as-is）提供，不附带任何担保；如需商用，请自行确认上表第三方数据的许可条件。
若权利人认为本项目有不妥之处，请提 issue，会立即处理。

目前只提供 Android 版本。
