#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""生成「大九键音区 / 十五键音区」格位示意图（GDI+ 绘制，输出 PNG）。

排版严格照真机：
  - 九键：一格 4 个音素摆四角（左上／右上／左下／右下），3 个音素摆「上二下一居中」，
    键顶正中还有一枚浅灰声调数字（长按这一格绑第几声）；
  - 十五键：一格内的音素一行排开，没有声调数字。
每格下面标出这一格的发音部位（双唇音 / 舌尖音 / 软腭音 …）。

格位数据照抄 models/SoundNineKey.kt 与 models/SoundSixteenKey.kt，
改了键盘一定要同时改这里，否则 README 上的图会骗人。

用法：python tools/make_layout_diagrams.py
输出：docs/images/sound-nine-key.png、docs/images/sound-sixteen-key.png
"""
import json
import os
import subprocess
import sys
import tempfile

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
OUT_DIR = os.path.join(ROOT, "docs", "images")

# 与 models/SoundNineKey.kt 的 cells 逐格对应（3 行 × 3 格）：(音素, 发音部位, 声调)
NINE_ROWS = [
    ("第 1 行\n声母", [
        (["b", "p", "m", "f"], "双唇音 · 唇齿音", 1),
        (["d", "t", "n", "l"], "舌尖音", 2),
        (["g", "k", "h", "ng"], "软腭音 · 喉音", 3),
    ]),
    ("第 2 行\n声母／元音", [
        (["z", "c", "s", "j"], "齿音 · 硬腭半元音", 4),
        (["a", "aa", "e", "i"], "前元音", 5),
        (["u", "o", "oe", "yu"], "后元音 · 圆唇元音", 6),
    ]),
    ("第 3 行\n半元音／韵尾", [
        (["w", "gw", "kw"], "半元音 · 圆唇化声母", 7),
        (["n", "m", "ng"], "鼻音韵尾", 8),
        (["k", "t", "p"], "入声塞尾", 9),
    ]),
]
NINE_KINDS = [
    ["initial", "initial", "initial"],
    ["initial", "vowel", "vowel"],
    ["initial", "coda", "coda"],
]

# 与 models/SoundSixteenKey.kt 的 cells 逐格对应（4 + 4 + 4 + 3）
SIXTEEN_ROWS = [
    ("第 1 行\n声母", [
        (["b", "p"], "双唇塞音", None),
        (["m", "f"], "双唇鼻音 · 唇齿擦音", None),
        (["d", "t"], "舌尖塞音", None),
        (["n", "l"], "舌尖鼻音 · 边音", None),
    ]),
    ("第 2 行\n声母", [
        (["g", "h"], "软腭塞音 · 喉擦音", None),
        (["k", "ng"], "软腭塞音 · 软腭鼻音", None),
        (["z", "c"], "齿龈塞擦音", None),
        (["s", "j"], "齿龈擦音 · 硬腭半元音", None),
    ]),
    ("第 3 行\n元音", [
        (["a", "aa"], "低元音", None),
        (["e", "eu", "i"], "前元音", None),
        (["o", "oe"], "圆唇元音", None),
        (["u", "yu"], "圆唇高元音", None),
    ]),
    ("第 4 行\n半元音／韵尾", [
        (["w", "gw", "kw"], "半元音 · 圆唇化声母", None),
        (["m", "n", "ng"], "鼻音韵尾", None),
        (["p", "t", "k"], "入声塞尾", None),
    ]),
]
SIXTEEN_KINDS = [
    ["initial", "initial", "initial", "initial"],
    ["initial", "initial", "initial", "initial"],
    ["vowel", "vowel", "vowel", "vowel"],
    ["initial", "coda", "coda"],
]

KIND_STYLE = {
    "initial": {"fill": "#e9edfd", "stroke": "#c6d0f9", "text": "#3b5bdb", "name": "声母"},
    "vowel": {"fill": "#e5f7ea", "stroke": "#bee6cb", "text": "#2b8a3e", "name": "元音"},
    "coda": {"fill": "#fdefe4", "stroke": "#f6d2b6", "text": "#d9480f", "name": "韵尾／入声"},
}

# 绘制脚本：GDI+ 按归一化锚点摆字，中文全部通过 UTF-8 JSON 传入
PS_SCRIPT = r"""
$ErrorActionPreference = "Stop"
Add-Type -AssemblyName System.Drawing

$spec = Get-Content -Raw -Encoding UTF8 $args[0] | ConvertFrom-Json
$outPath = $args[1]
$s = [double]$spec.scale

$bmp = New-Object System.Drawing.Bitmap ([int]($spec.canvas.w * $s)), ([int]($spec.canvas.h * $s))
$g = [System.Drawing.Graphics]::FromImage($bmp)
$g.SmoothingMode = [System.Drawing.Drawing2D.SmoothingMode]::AntiAlias
$g.TextRenderingHint = [System.Drawing.Text.TextRenderingHint]::AntiAliasGridFit
$g.ScaleTransform($s, $s)

function ColorOf([string]$hex) { return [System.Drawing.ColorTranslator]::FromHtml($hex) }
function NewFont([double]$px, [bool]$bold) {
  $style = if ($bold) { [System.Drawing.FontStyle]::Bold } else { [System.Drawing.FontStyle]::Regular }
  return New-Object System.Drawing.Font("Microsoft YaHei", [single]$px, $style, [System.Drawing.GraphicsUnit]::Pixel)
}
function NewCenterFormat() {
  $sf = New-Object System.Drawing.StringFormat
  $sf.Alignment = [System.Drawing.StringAlignment]::Center
  $sf.LineAlignment = [System.Drawing.StringAlignment]::Center
  return $sf
}
function RoundRect($graphics, $brush, $pen, [double]$x, [double]$y, [double]$w, [double]$h, [double]$r) {
  $path = New-Object System.Drawing.Drawing2D.GraphicsPath
  $d = $r * 2
  $path.AddArc([single]$x, [single]$y, [single]$d, [single]$d, 180, 90)
  $path.AddArc([single]($x + $w - $d), [single]$y, [single]$d, [single]$d, 270, 90)
  $path.AddArc([single]($x + $w - $d), [single]($y + $h - $d), [single]$d, [single]$d, 0, 90)
  $path.AddArc([single]$x, [single]($y + $h - $d), [single]$d, [single]$d, 90, 90)
  $path.CloseFigure()
  $graphics.FillPath($brush, $path)
  if ($pen -ne $null) { $graphics.DrawPath($pen, $path) }
  $path.Dispose()
}
function DrawAt($graphics, [string]$text, $font, $brush, [double]$cx, [double]$cy) {
  $size = $graphics.MeasureString($text, $font, 4000, [System.Drawing.StringFormat]::GenericTypographic)
  $graphics.DrawString($text, $font, $brush,
      [single]($cx - $size.Width / 2), [single]($cy - $size.Height / 2),
      [System.Drawing.StringFormat]::GenericTypographic)
}

$bg = New-Object System.Drawing.SolidBrush (ColorOf $spec.background)
$g.FillRectangle($bg, 0, 0, [single]$spec.canvas.w, [single]$spec.canvas.h)

$padX = [double]$spec.geometry.padX
$y = [double]$spec.geometry.padY

$titleFont = NewFont $spec.typography.title $true
$titleBrush = New-Object System.Drawing.SolidBrush (ColorOf $spec.colors.title)
$g.DrawString($spec.title, $titleFont, $titleBrush, [single]$padX, [single]$y)
$y += [double]$spec.typography.titleLine

$subFont = NewFont $spec.typography.sub $false
$subBrush = New-Object System.Drawing.SolidBrush (ColorOf $spec.colors.sub)
$y += [double]$spec.typography.subGap
foreach ($line in $spec.subtitle) {
  $g.DrawString($line, $subFont, $subBrush, [single]$padX, [single]$y)
  $y += [double]$spec.typography.subLine
}
$y += [double]$spec.geometry.blockGap

$gutter = [double]$spec.geometry.gutter
$gap = [double]$spec.geometry.gap
$keyH = [double]$spec.geometry.keyH
$radius = [double]$spec.geometry.radius
$capH = [double]$spec.typography.captionLine
$innerW = [double]$spec.canvas.w - $padX * 2 - $gutter - $gap
$labelFont = NewFont $spec.typography.rowLabel $false
$labelBrush = New-Object System.Drawing.SolidBrush (ColorOf $spec.colors.rowLabel)
$capFont = NewFont $spec.typography.caption $false
$capBrush = New-Object System.Drawing.SolidBrush (ColorOf $spec.colors.caption)
$toneFont = NewFont $spec.typography.tone $false
$centerFmt = NewCenterFormat

foreach ($row in $spec.rows) {
  $keys = @($row.keys)
  $count = $keys.Count
  $keyW = ($innerW - $gap * ($count - 1)) / $count
  $g.DrawString($row.label, $labelFont, $labelBrush,
      (New-Object System.Drawing.RectangleF ([single]$padX), ([single]$y), ([single]($gutter - $gap)), ([single]$keyH)), $centerFmt)
  $x = $padX + $gutter
  foreach ($key in $keys) {
    $style = $spec.kinds.($key.kind)
    $fill = New-Object System.Drawing.SolidBrush (ColorOf $style.fill)
    $pen = New-Object System.Drawing.Pen (ColorOf $style.stroke), ([single]$spec.geometry.stroke)
    RoundRect $g $fill $pen $x $y $keyW $keyH $radius
    $fill.Dispose(); $pen.Dispose()

    $textBrush = New-Object System.Drawing.SolidBrush (ColorOf $style.text)
    foreach ($token in $key.tokens) {
      $font = NewFont ([double]$token.size) $true
      DrawAt $g $token.text $font $textBrush ($x + [double]$token.ax * $keyW) ($y + [double]$token.ay * $keyH)
      $font.Dispose()
    }
    $textBrush.Dispose()

    if ($null -ne $key.tone) {
      $toneBrush = New-Object System.Drawing.SolidBrush (ColorOf $spec.colors.tone)
      DrawAt $g ([string]$key.tone) $toneFont $toneBrush ($x + $keyW / 2) ($y + [double]$spec.geometry.toneY * $keyH)
      $toneBrush.Dispose()
    }

    $g.DrawString($key.caption, $capFont, $capBrush,
        (New-Object System.Drawing.RectangleF ([single]$x), ([single]($y + $keyH + 4)), ([single]$keyW), ([single]$capH)), $centerFmt)
    $x += $keyW + $gap
  }
  $y += $keyH + $capH + $gap + 4
}

$y += [double]$spec.geometry.blockGap - $gap
$legendFont = NewFont $spec.typography.legend $false
$legendBrush = New-Object System.Drawing.SolidBrush (ColorOf $spec.colors.sub)
$lx = $padX
$dot = [double]$spec.geometry.dot
foreach ($item in $spec.legend) {
  $dotBrush = New-Object System.Drawing.SolidBrush (ColorOf $item.color)
  $dotPath = New-Object System.Drawing.Drawing2D.GraphicsPath
  $dotPath.AddRectangle((New-Object System.Drawing.RectangleF ([single]$lx), ([single]($y + 4)), ([single]$dot), ([single]$dot)))
  $g.FillPath($dotBrush, $dotPath)
  $g.DrawString($item.label, $legendFont, $legendBrush, [single]($lx + $dot + 8), [single]$y)
  $measure = $g.MeasureString($item.label, $legendFont, 4000, [System.Drawing.StringFormat]::GenericTypographic)
  $lx += $dot + 8 + $measure.Width + [double]$spec.geometry.legendGap
  $dotBrush.Dispose(); $dotPath.Dispose()
}
$y += [double]$spec.typography.legendLine

if ($spec.note.Count -gt 0) {
  $y += [double]$spec.geometry.blockGap * 1.1
  $noteFont = NewFont $spec.typography.note $false
  foreach ($line in $spec.note) {
    $g.DrawString($line, $noteFont, $legendBrush, [single]$padX, [single]$y)
    $y += [double]$spec.typography.noteLine
  }
}

$g.Dispose()
$bmp.Save($outPath, [System.Drawing.Imaging.ImageFormat]::Png)
$bmp.Dispose()
"""


def place_tokens(tokens, inline, size_full, size_three):
    """按真机规则算每个音素的锚点（相对键面的 0~1 坐标）。

    九键 4 个：四角（左上／右上／左下／右下）；3 个：上二下一、下面居中；2 个：左右。
    十五键：全部一行，2 个坐 25%/75%，3 个坐 1/6、1/2、5/6。
    """
    placed = []
    count = len(tokens)
    if inline:
        for index, token in enumerate(tokens):
            anchor = (index + 0.5) / count
            size = size_three if count >= 3 else size_full
            placed.append({"text": token, "ax": anchor, "ay": 0.54, "size": size})
        return placed
    if count >= 4:
        spots = [(0.27, 0.32), (0.73, 0.32), (0.27, 0.72), (0.73, 0.72)]
    elif count == 3:
        spots = [(0.27, 0.32), (0.73, 0.32), (0.5, 0.72)]
    else:
        spots = [(0.27, 0.5), (0.73, 0.5)]
    for token, (ax, ay) in zip(tokens, spots):
        placed.append({"text": token, "ax": ax, "ay": ay, "size": size_full})
    return placed


def build_spec(title, subtitle, rows, kinds, note, width, legend, inline=False):
    padX, padY, gutter, gap, keyH = 40, 34, 132, 14, 116
    typo = {
        "title": 30,
        "titleLine": 42,
        "subGap": 4,
        "sub": 15,
        "subLine": 23,
        "rowLabel": 13,
        "token": 30,
        "tone": 11,
        "caption": 12,
        "captionLine": 18,
        "legend": 13,
        "legendLine": 20,
        "note": 13,
        "noteLine": 21,
    }
    geometry = {
        "padX": padX,
        "padY": padY,
        "gutter": gutter,
        "gap": gap,
        "keyH": keyH,
        "radius": 16,
        "stroke": 2,
        "dot": 13,
        "legendGap": 26,
        "blockGap": 22,
        "toneY": 0.13,
    }
    built_rows = []
    for (row_label, cells), row_kinds in zip(rows, kinds):
        keys = []
        for (tokens, caption, tone), kind in zip(cells, row_kinds):
            keys.append({
                "tokens": place_tokens(tokens, inline, typo["token"], typo["token"] * 0.9),
                "tone": tone,
                "caption": caption,
                "kind": kind,
            })
        built_rows.append({"label": row_label, "keys": keys})

    height = (
        padY
        + typo["titleLine"]
        + typo["subGap"]
        + typo["subLine"] * len(subtitle)
        + geometry["blockGap"]
        + (keyH + typo["captionLine"] + gap + 4) * len(rows)
        + geometry["blockGap"]
        + typo["legendLine"]
        + geometry["blockGap"] * 1.1
        + typo["noteLine"] * len(note)
        + padY
    )
    return {
        "canvas": {"w": width, "h": int(height)},
        "scale": 2,
        "background": "#f4f5f7",
        "title": title,
        "subtitle": subtitle,
        "colors": {
            "title": "#1f2328",
            "sub": "#5b6470",
            "rowLabel": "#6b7480",
            "caption": "#7b838d",
            "tone": "#aeb5bd",
        },
        "typography": typo,
        "geometry": geometry,
        "rows": built_rows,
        "kinds": KIND_STYLE,
        "legend": legend,
        "note": note,
    }


def main():
    os.makedirs(OUT_DIR, exist_ok=True)
    legend = [
        {"label": "声母", "color": KIND_STYLE["initial"]["text"]},
        {"label": "元音", "color": KIND_STYLE["vowel"]["text"]},
        {"label": "韵尾／入声", "color": KIND_STYLE["coda"]["text"]},
    ]
    specs = {
        "sound-nine-key": build_spec(
            "大九键音区 · 格位示意",
            [
                "一格四个音：左上、右上、左下、右下各一个；键顶正中那枚小数字，是长按这一格要定的声调。",
                "整格是一个按键，落点偏向哪一角，哪个音就往前排 —— 只调顺序，不排除其他音。",
            ],
            NINE_ROWS,
            NINE_KINDS,
            ["每格下面写的是这一格音素的发音部位；声母、元音、韵尾用底色区分。"],
            1020,
            legend,
        ),
        "sound-sixteen-key": build_spec(
            "十五键音区 · 格位示意",
            [
                "4 + 4 + 4 + 3：同一套分区摊到 15 个更大的键面，格子宽，音素一行排开。",
                "第 4 行三格平均铺满整行；本方案没有声调交互。",
            ],
            SIXTEEN_ROWS,
            SIXTEEN_KINDS,
            ["每格下面写的是这一格音素的发音部位；声母、元音、韵尾用底色区分。"],
            1080,
            legend,
            inline=True,
        ),
    }

    script_path = os.path.join(tempfile.gettempdir(), "mj_draw_layouts.ps1")
    with open(script_path, "w", encoding="utf-8-sig") as handle:
        handle.write(PS_SCRIPT)

    for name, spec in specs.items():
        spec_path = os.path.join(tempfile.gettempdir(), "mj_%s.json" % name)
        with open(spec_path, "w", encoding="utf-8") as handle:
            json.dump(spec, handle, ensure_ascii=False)
        png_path = os.path.join(OUT_DIR, name + ".png")
        if os.path.exists(png_path):
            os.remove(png_path)
        subprocess.run(
            ["powershell", "-NoProfile", "-ExecutionPolicy", "Bypass", "-File", script_path, spec_path, png_path],
            check=True,
        )
        print("OK %s (%d bytes)" % (png_path, os.path.getsize(png_path)))
    return 0


if __name__ == "__main__":
    sys.exit(main())
