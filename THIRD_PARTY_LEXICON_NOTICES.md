# 第三方词库来源与许可 / Third-Party Lexicon Notices

本项目的输入法词库 `preparing/src/main/resources/jyutping.txt` 在原有数据基础上，合并了以下公开合规数据源。所有数据均离线打包，不涉及运行时联网查询。

## 1. rime-cantonese（粵語拼音方案詞庫）

- 来源：https://github.com/rime/rime-cantonese （由「粵語計算語言學基礎建設組」CanCLID 维护）
- 使用文件：`jyut6ping3.chars.dict.yaml`、`jyut6ping3.words.dict.yaml`（版本 2026.08.10）
- 许可证：Creative Commons Attribution 4.0 International（CC BY 4.0）
- 使用方式：提取「词条 + 粤拼」两列，过滤非汉字、超长词条与音节数不匹配项，去重后合并进 `jyutping.txt`。
- 修改说明：仅做格式转换、过滤与去重，未改动读音内容。

## 2. Unicode Unihan Database（kCantonese 字段）

- 来源：https://www.unicode.org/Public/UCD/latest/ucd/Unihan.zip
- 使用文件：`Unihan_Readings.txt` 中的 `kCantonese` 字段
- 许可证：Unicode Terms of Use（https://www.unicode.org/copyright.html）
- 使用方式：把 `U+XXXX\tkCantonese\t读音` 转换为「单字 + 粤拼」，覆盖扩展 A/B 区等生僻字、古字，去重后合并进 `jyutping.txt`。

## 3. 未收录说明：莞宝片（东莞/宝安/围头）粤语

经检索，莞宝片粤语目前没有找到许可证允许再分发的公开词表或字音数据集（现有资料多为百科条目与受版权保护的学术著作）。为避免编造读音或引入版权风险，本次未收录莞宝片专属词条。

## 4. 原有数据

项目原有的 `jyutping.txt`、`wordshk.txt`、`cangjie*.txt`、`stroke.txt`、历史词典等资源保持原样，未做删除或改写。

## 5. OpenCC（简繁转换字表）

- 来源：https://github.com/BYVoid/OpenCC
- 使用部分：`STCharacters.txt`、`STPhrases.txt`、`TSCharacters.txt`、`TSPhrases.txt` 转换出的字表/词组表
- 许可证：Apache License 2.0
- 使用方式：把简繁对应关系转成 Kotlin 常量表嵌入 `Simplifier`，用于候选字形与界面文案的简繁转换；**未引入 OpenCC 运行时依赖**。
- 修改说明：仅改变存储形式（文本 → 代码常量），删去了与本项目无关的条目；转换方向按需取简→繁或繁→简。
- 许可全文：[`licenses/Apache-2.0.txt`](licenses/Apache-2.0.txt)

## 6. 许可全文位置

| 许可 | 文件 |
|---|---|
| CC0 1.0（上游代码） | [`COPYING.txt`](COPYING.txt) |
| Apache-2.0（OpenCC） | [`licenses/Apache-2.0.txt`](licenses/Apache-2.0.txt) |
| Unicode License V3（Unihan） | [`licenses/Unicode-License.txt`](licenses/Unicode-License.txt) |
| CC BY 4.0（rime-cantonese） | 未附全文，按许可要求保留署名与来源链接：<https://creativecommons.org/licenses/by/4.0/legalcode> |

## 7. 关于「背书」

以上数据来源的著作权人**未曾审阅或批准**本项目的改动，也未对本项目的使用作出任何背书。本项目的任何问题与上述数据来源方无关，请勿向其提交本项目的 issue。

## 8. 相对上游的改动（数据部分）

1. `jyutping.txt` 追加了 rime-cantonese 与 Unihan 来源的字词，并做格式统一、去重、音节数校验。
2. 未删除、未改写原有条目内容（读音本身未修改）。
3. 生成物 `appdb.sqlite3` 由 `preparing/` 脚本重新生成，属于上述数据的衍生数据库，随代码以 CC0 发布，但其中数据部分仍受各自原始许可约束。
