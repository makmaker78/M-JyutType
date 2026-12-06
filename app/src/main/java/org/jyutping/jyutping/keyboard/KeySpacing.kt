package org.jyutping.jyutping.keyboard

import androidx.compose.runtime.compositionLocalOf

/**
 * 只对 26 键 / 三拼主键盘生效的按键间距样式。
 *
 * 这两种键盘一行要排 10 个键，按键面偏小、容易误触；在同一个 CompositionLocal 作用域里
 * 统一收窄按键内边距、略微缩小主字符字号，让按键面更大、字符不贴边。
 * 九宫格、数字键盘、符号键盘都不在该作用域内，视觉与热区完全不变。
 */
val LocalWideKeyStyle = compositionLocalOf { false }
