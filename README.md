# M-JyutType

> **非官方构建。** 本项目是 [yuetyam/jyutping-android](https://github.com/yuetyam/jyutping-android)（v0.68.0）的二次开发版本，
> 与原作者**没有任何隶属或授权关系**，不代表原作者，也不应被当作官方版本传播。
> 原项目的版权声明、致谢与作者信息全部保留。
>
> 应用名 **M-JyutType**，包名 `com.mjyuttype.ime`，与原版（`org.jyutping.jyutping`）互不覆盖，可同机共存。

版本 `1.0.0`（versionCode 88）　|　修改者 **mak**

原版是 Android 上的粤语拼音输入法，采用[香港语言学学会粤语拼音方案](https://jyutping.org/jyutping)。
本版在原版基础上扩大词库、重做退格手势与撤销、加入声调快捷，并把设置页改成分类导航。

---

## 与原版的区别

下表只列**用户能感知的行为差异**，逐条对应代码。

| 项目 | 原版 0.68.0 | 本版 M-JyutType 1.0.0 |
|---|---|---|
| 词库 | 185,711 条 | **216,839 条**（补入 rime-cantonese 与 Unihan 的生僻字词） |
| 输入方案 | 26 键、26 键三拼、九键反查 | 上述之外**新增一套九键**：左上角反查键改为 **AA**，按一下直接出 `aa` 两个字母 |
| 声调输入 | 打声调数字 | 九键**长按** AA/ABC/DEF/GHI/JKL/MNO 为当前音节定 1–6 声；短按仍是正常字母 |
| 退格键 | 单击删一字 | **单击删一字 / 长按每 90ms 连删 / 左滑慢删或快删 / 右滑撤销 / 上滑清空**，三处退格键统一 |
| 撤销 | 依赖系统撤销 | 输入法自己记账：**一次删除动作 = 一段**，右滑一次只还一段 |
| 上滑清空 | — | **两档**：轻拉只退预览区（每 120ms 退一格），重拉整段清预览；预览空了才清已上屏文字 |
| 读音筛选 | 展开页筛选 | 点读音**临时**筛选，可直接换读音，选字上屏自动解除；不做高亮 |
| 简繁 | 候选栏简/繁键 + 设置项 | 简繁**只在候选栏那颗键上切**，设置里的「默认字形 / 是否显示该键」已删除；界面固定简体 |
| 设置页 | 一条长列表 | **首页分类入口 + 二级分组卡片**（键盘 / 输入 / 候选与词库 / 关于） |
| 关于页 | 原作者社交与问卷入口 | 只留小红书入口，附本版改动说明；链接类入口按需精简 |

**没有改变**：粤拼读音匹配规则、词库底层用字（仍是简体字形，繁体由转换生成）、键盘布局比例、输入法服务架构。

**怎么核对这张表**：本仓库保留了上游的完整提交历史，`master` 分支与上游 `master` 完全一致，
本版的全部改动都在 `feature/makmaker78-v2` 分支。
逐行差异可直接用 GitHub 的跨仓库对比查看：
<https://github.com/yuetyam/jyutping-android/compare/master...makmaker78:feature/makmaker78-v2>

> 关于 AA 键的取舍：`aa` 是粤语里最常用的长元音韵腹，原本要连按两次 `a` 所在的键。
> 现在一次按下就出两个字母，代价是这一格不再是反查键 —— 需要反查的用户请选「九键反查」方案。

---

## 安装前必读

- **包名已改为 `com.mjyuttype.ime`**，与官方版（`org.jyutping.jyutping`）是两个独立应用，**可以同机共存**。
- 但从 0.68.1-mak（versionCode 87 及以前）升级过来属于换身份，**新版不会覆盖旧版**，需先卸载旧版。
- 本版只是个人定制，**不发布到 Google Play / F-Droid 等商店**，请勿代为提交。

---

## 在线更新词库

设置 → 候选与词库 → 「立即检查词库更新」，会给出明确结果；开机后也会在 Wi-Fi 下静默检查一次（24 小时一次）。

- 词包是纯文本（`词条<TAB>粤拼`），单包上限 2 万条 / 4 MB，下载后校验 SHA-256 才写入。
- 托管在公开仓库 `makmaker78/m-jyuttype-lexicon`，经 **jsDelivr（cdn / fastly / gcore 三节点）**、**statically**、**gh-proxy** 五个免费源按顺序回退，国内无需任何特殊网络环境。
- 全部失败时只提示「连不上词库服务器」，不影响打字。
- 以后换成自建对象存储（如腾讯云 COS），只需改 `IncrementalLexiconUpdater` 的 `BASE_URLS` 与 `ALLOWED_HOSTS` 两处。
- 生成词包：`python tools/build_lexicon_pack.py`，产物在 `dist/lexicon/`。

---

## 隐私

- **不收集、不上传任何输入内容**，没有统计 SDK、没有崩溃上报、没有账号体系。
- 唯一的网络请求是下载上面那份静态词包；请求里没有设备标识，也没有用户输入。
- 代码层加了**域名白名单**：只允许访问上面列出的几个 CDN 域名，且必须是 HTTPS；即使地址被改、或请求发生跳转，流量也出不了这份名单。
- 已关闭系统云备份（`allowBackup="false"`，并在 `data_extraction_rules.xml` 里显式排除），设置不会随 Google 云备份离开设备。
- 唯一的权限是 `VIBRATE`（按键震动）、`INTERNET` 与 `ACCESS_NETWORK_STATE`（仅用于词库更新）。

---

## 词库来源与许可

| 数据 | 来源 | 许可 |
|---|---|---|
| 粤语词表 | [rime-cantonese](https://github.com/rime/rime-cantonese)（2026.08.10 版） | **CC BY 4.0**，已署名 |
| 生僻字读音 | [Unicode Unihan](https://www.unicode.org/Public/UCD/latest/ucd/Unihan.zip) `kCantonese` | Unicode Terms of Use |
| 简繁转换 | [OpenCC](https://github.com/BYVoid/OpenCC) 字表与词组表 | Apache-2.0 |
| 项目源码 | 上游 yuetyam/jyutping-android | **CC0 1.0**（见 `COPYING.txt`） |

完整记录、修改说明与逐项署名见 [`THIRD_PARTY_LEXICON_NOTICES.md`](THIRD_PARTY_LEXICON_NOTICES.md)。
莞宝片（东莞 / 宝安 / 围头）粤语未收录 —— 没有找到许可允许再分发的公开词表，不编造读音。

---

## 构建

前置：Android Studio 2026.1.3+、JDK 21。

```bash
git clone https://github.com/makmaker78/jyutping-android-mak.git
cd jyutping-android-mak

# 先生成数据库（首次约几分钟）
cd ./preparing/
./gradlew run
cd ..

./gradlew :app:assembleDebug
```

产物：`app/build/outputs/apk/debug/app-debug.apk`

> 数据库 `app/src/main/assets/appdb.sqlite3` 约 91 MB，**不在仓库里**（`.gitignore` 已排除），
> 必须跑 `preparing` 生成。生成脚本会读取 `preparing/src/main/resources/` 下的词表。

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
