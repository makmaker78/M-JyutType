package com.mjyuttype.ime.ninekey

import android.view.HapticFeedbackConstants
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mjyuttype.ime.JyutpingInputMethodService
import com.mjyuttype.ime.R
import com.mjyuttype.ime.feedback.SoundEffect
import com.mjyuttype.ime.keyboard.CandidateScrollBar
import com.mjyuttype.ime.keyboard.CantoneseNumberRow
import com.mjyuttype.ime.keyboard.ToolBar
import com.mjyuttype.ime.models.KeyboardForm
import com.mjyuttype.ime.models.KeyboardLayout
import com.mjyuttype.ime.models.SoundNineKey
import com.mjyuttype.ime.models.SoundTwelveKey
import com.mjyuttype.ime.presets.PresetConstant

/**
 * 「音區」鍵盤的版面（音區九鍵、音區十二鍵共用）。
 *
 * ## 為什麼要跟原版九鍵分開一個檔案
 *
 * 原版九鍵（`NineKey` / `NineKeyReverse`）有自己的反查鍵、聲調快捷鍵位與 4 行等高排版，
 * 那些行為一個字都不能動。音區鍵盤的需求則相反：**按鍵要盡量大**
 * （鍵面越大，手指落在格內的位置分辨得越細，位置加權才真的可用），
 * 而且外觀要走另一套皮膚（見 `SoundSkin.kt`）。
 *
 * ## 尺寸策略
 *
 * | | 九鍵（3×3） | 十二鍵（4×3） |
 * |---|---|---|
 * | 每格行高 | 1.00 × 標準鍵高 | 1.00 × 標準鍵高 |
 * | 中欄佔寬 | 0.70 | 0.70 |
 * | 左右功能欄 | 各 0.15 | 各 0.15 |
 * | 空格列高 | 1.00 × 標準鍵高 | 1.00 × 標準鍵高 |
 * | 格內字級 | 18sp | 16sp |
 *
 * 兩套音區鍵盤的總高一律是「工具條 + 4 行標準鍵高」，與原版九鍵、26 鍵、三拼完全相同：
 * 都是 3 格行 + 1 空格行（各 1.00）。這樣切換布局時鍵盤不會忽然長高或變矮。
 * **按鍵大、字不撐滿**才是精緻感，字撐滿只會顯得像樣機。
 *
 * ## 音區分色
 *
 * 每一格按 [SoundZone] 淡淡染色（聲母霧藍、元音藕粉、韻尾霧綠），顏色跟著
 * **按鍵塊**走而不是跟著格子位置走——日後後台自訂排布把某一塊搬到別處，
 * 顏色也跟著搬。
 *
 * ## 符號鍵
 *
 * 符號頁由長按左欄 123 進入。若日後自訂佈局把某格清空，
 * 那一格會退回「切符號頁」的鍵，而不是死鍵——[JyutpingInputMethodService.gridHandle]
 * 對非音素格直接返回，不送出任何輸入脈衝。
 */
@Composable
fun SoundBoard(layout: KeyboardLayout, keyHeight: Dp) {
        val context = LocalContext.current as JyutpingInputMethodService
        val isBuffering by context.isBuffering.collectAsState()
        val useDedicatedNumberPad by context.useDedicatedNumberPad.collectAsState()
        val needsInputModeSwitchKey by context.needsInputModeSwitchKey.collectAsState()
        val isDarkMode by context.isDarkMode.collectAsState()
        val isHighContrastPreferred by context.isHighContrastPreferred.collectAsState()
        val extraBottomPadding by context.extraBottomPadding.collectAsState()
        val needsNumberRow by context.needsNumberRow.collectAsState()
        val isTwelve: Boolean = layout.isSoundTwelveKey
        // 十二鍵 4 列 3 行；九鍵 3 列 3 行。兩者都是 3 格行 + 1 空格行。
        val columns: Int = if (isTwelve) SoundTwelveKey.columns else 3
        val gridRows: Int = if (isTwelve) SoundTwelveKey.rows else 3
        // 兩套都有「長按定聲調」，但聲調表長度不同（9 格 / 12 格），按布局取。
        val cellTones: List<Int?> = if (isTwelve) SoundTwelveKey.cellTones else SoundNineKey.cellTones
        val colors = soundColors(isDarkMode, isHighContrastPreferred)

        // 兩套音區鍵盤一律「工具條 + 4 行標準鍵高」，切換布局時高度不跳動：
        // 3 格行 + 1 空格行，各 1.00。
        val gridRowHeight: Dp = keyHeight
        val actionRowHeight: Dp = keyHeight
        // 兩套音區鍵盤統一 16sp。
        // 九鍵格子大，18sp 會讓字撐着鍵面、看着「傻大」，跟十二鍵擺在一起也不像同一套；
        // 收到 16sp 後兩套同字級，雙字母（gw / kw / ng / eo / oe）也不會貼邊。
        val tokenSize: TextUnit = 16.sp
        val boardHeight: Dp = gridRowHeight * gridRows + actionRowHeight
        val totalHeight: Dp = boardHeight + PresetConstant.ToolBarHeight.dp +
                (if (needsNumberRow) keyHeight else 0.dp)
        // 左欄標點面板的高度＝整個格區（不含空格行），123 的高度＝空格行。
        val sidebarHeight: Dp = gridRowHeight * gridRows

        val sideWeight: Float = 0.15f
        val centerWeight: Float = 1f - sideWeight * 2f

        Column(
                modifier = Modifier
                        .background(colors.board)
                        .systemBarsPadding()
                        .padding(bottom = extraBottomPadding.applyingValue.dp)
                        .height(totalHeight)
                        .fillMaxWidth()
        ) {
                Box(
                        modifier = Modifier
                                .height(PresetConstant.ToolBarHeight.dp)
                                .fillMaxWidth(),
                        contentAlignment = Alignment.Center
                ) {
                        if (isBuffering) {
                                CandidateScrollBar()
                        } else {
                                ToolBar()
                        }
                }
                if (needsNumberRow) {
                        CantoneseNumberRow(height = keyHeight)
                }
                Row(
                        modifier = Modifier
                                .height(boardHeight)
                                .fillMaxWidth()
                ) {
                        Column(modifier = Modifier.weight(sideWeight)) {
                                // 標點面板剛好佔滿「格行 × 行數」，123 剛好佔滿空格行：
                                // 這樣 123 的上下邊都跟粵拼那一條對齊，底邊也齊。
                                SoundSidebarPanel(
                                        unitHeight = sidebarHeight / 4f,
                                        modifier = Modifier.height(sidebarHeight)
                                )
                                SoundNavigateKey(
                                        destination = if (useDedicatedNumberPad) KeyboardForm.DedicatedNumbers else KeyboardForm.Numeric,
                                        modifier = Modifier.height(actionRowHeight),
                                        longPressDestination = KeyboardForm.Symbolic
                                )
                        }
                        Column(modifier = Modifier.weight(centerWeight)) {
                                for (rowIndex in 0 until gridRows) {
                                        Row(modifier = Modifier.height(gridRowHeight)) {
                                                for (columnIndex in 0 until columns) {
                                                        val cellIndex: Int = rowIndex * columns + columnIndex
                                                        val tokens: List<String> = if (isTwelve) {
                                                                SoundTwelveKey.cells[cellIndex]
                                                        } else {
                                                                SoundNineKey.cells[cellIndex]
                                                        }
                                                        if (tokens.isEmpty()) {
                                                                // 留給日後自訂佈局清空的格子，清空後仍是一塊能用的鍵（切符號頁）。
                                                                SoundSymbolKey(modifier = Modifier.weight(1f))
                                                        } else {
                                                                SoundGridKey(
                                                                        tokens = tokens,
                                                                        cellIndex = cellIndex,
                                                                        zone = zoneOf(isTwelve, cellIndex),
                                                                        modifier = Modifier.weight(1f),
                                                                        // 鍵頂正中顯示長按要綁的聲調；第 4 列（十二鍵）為 null，長按無效果。
                                                                        tone = cellTones.getOrNull(cellIndex),
                                                                        tokenSize = tokenSize,
                                                                        // 十二鍵：三個單字母排成一行（p t k）；九鍵維持上二下一。
                                                                        inlineUnigrams = isTwelve
                                                                )
                                                        }
                                                }
                                        }
                                }
                                Row(modifier = Modifier.height(actionRowHeight)) {
                                        if (needsInputModeSwitchKey) {
                                                SoundGlobeKey(modifier = Modifier.weight(0.33f))
                                                SoundSpaceKey(modifier = Modifier.weight(0.67f))
                                        } else {
                                                SoundSpaceKey(modifier = Modifier.weight(1f))
                                        }
                                }
                        }
                        Column(
                                modifier = Modifier.weight(sideWeight),
                                verticalArrangement = Arrangement.spacedBy(0.dp)
                        ) {
                                // 退格、換行各佔一個格行，與左邊的格子一一對齊；
                                // 確定吃掉最後一個格行加空格行，剛好補滿整條邊。
                                SoundBackspaceKey(modifier = Modifier.height(gridRowHeight))
                                SoundNewLineKey(modifier = Modifier.height(gridRowHeight))
                                SoundReturnKey(modifier = Modifier.weight(1f), large = true)
                        }
                }
        }
}

/**
 * 每一格屬於哪個音區。
 *
 * 這個對應是**按鍵塊的固有屬性**，不是畫面上的位置：
 * 例如九鍵第 6 格 `[w, gw, kw]` 就算被搬到別處，它仍然是聲母格（霧藍）。
 */
private fun zoneOf(isTwelve: Boolean, cellIndex: Int): SoundZone = when {
        isTwelve -> when (cellIndex) {
                in 0..3 -> SoundZone.Consonant      // b f / d l / g h / w gw kw
                in 4..7 -> SoundZone.Vowel          // a aa / e i / u yu / eo oe o
                in 8..9 -> SoundZone.Consonant      // z c / s j
                in 10..11 -> SoundZone.Coda         // p t k / m n ng（韻尾用法）
                else -> SoundZone.None
        }
        else -> when (cellIndex) {
                in 0..2 -> SoundZone.Consonant      // b f / d l / g h j
                3 -> SoundZone.Vowel                // a aa e i（左中）
                4 -> SoundZone.Consonant            // z c s（正中，與元音對調過）
                in 5..6 -> SoundZone.Vowel          // u o oe yu / w gw kw
                in 7..8 -> SoundZone.Coda           // k t p / n m ng
                else -> SoundZone.None
        }
}

/**
 * 「符號預留鍵」——留給日後自訂佈局清空的格子。
 *
 * 目前兩套音區鍵盤的格位都沒有空格，這支只作防禦：若日後自訂排布把某格清空，
 * 那一格會退回切符號頁的鍵，而不是死鍵。短按目的地與左下角數字鍵的長按相同。
 */
@Composable
private fun SoundSymbolKey(modifier: Modifier) {
        val view = LocalView.current
        val context = LocalContext.current as JyutpingInputMethodService
        val isDarkMode by context.isDarkMode.collectAsState()
        val isHighContrastPreferred by context.isHighContrastPreferred.collectAsState()
        val colors = soundColors(isDarkMode, isHighContrastPreferred)
        var isPressing by remember { mutableStateOf(false) }
        SoundKeySurface(
                modifier = modifier.pointerInput(Unit) {
                        detectTapGestures(
                                onPress = {
                                        isPressing = true
                                        context.audioFeedback(SoundEffect.Click)
                                        context.hapticFeedback(view, HapticFeedbackConstants.KEYBOARD_TAP)
                                        try {
                                                tryAwaitRelease()
                                        } finally {
                                                isPressing = false
                                        }
                                },
                                onTap = { context.transformTo(KeyboardForm.Symbolic) }
                        )
                },
                pressed = isPressing,
                variant = SoundKeyVariant.Action
        ) {
                Text(
                        text = "#+=",
                        modifier = Modifier.fillMaxWidth(),
                        color = colors.inkSoft,
                        textAlign = TextAlign.Center,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Normal,
                        maxLines = 1
                )
        }
}

/** 音區鍵盤右側的「換行」鍵：只插入換行，不影響 IME action。 */
@Composable
private fun SoundNewLineKey(modifier: Modifier) {
        val view = LocalView.current
        val context = LocalContext.current as JyutpingInputMethodService
        val isDarkMode by context.isDarkMode.collectAsState()
        val isHighContrastPreferred by context.isHighContrastPreferred.collectAsState()
        val colors = soundColors(isDarkMode, isHighContrastPreferred)
        var isPressing by remember { mutableStateOf(false) }
        SoundKeySurface(
                modifier = modifier.pointerInput(Unit) {
                        detectTapGestures(
                                onPress = {
                                        isPressing = true
                                        context.audioFeedback(SoundEffect.Return)
                                        context.hapticFeedback(view, HapticFeedbackConstants.CONFIRM)
                                        context.insertNewLine()
                                        try {
                                                tryAwaitRelease()
                                        } finally {
                                                isPressing = false
                                        }
                                }
                        )
                },
                pressed = isPressing,
                variant = SoundKeyVariant.Action
        ) {
                Text(
                        // 走資源：简体「换行」、繁體「換行」、英文「Enter」。
                        // 之前這裡寫死繁體「換行」，簡體使用者看到的也是繁體字。
                        text = stringResource(id = R.string.keyboard_new_line),
                        color = colors.ink,
                        // 與原版九鍵的換行鍵同一字級（15dp→sp）：12sp 擺在確認鍵旁邊明顯小一號。
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Normal,
                        textAlign = TextAlign.Center,
                        maxLines = 1
                )
        }
}
