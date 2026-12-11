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
import com.mjyuttype.ime.models.SoundSixteenKey
import com.mjyuttype.ime.models.SoundTwelveKey
import com.mjyuttype.ime.presets.PresetConstant

/**
 * 「音區」鍵盤的版面（第 5 套九鍵、第 6 套十六鍵共用）。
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
 * | | 九鍵（3×3） | 十五鍵（4+4+4+3） |
 * |---|---|---|
 * | 每格行高 | 1.18 × 標準鍵高 | 0.88 × 標準鍵高 |
 * | 中欄佔寬 | 0.70 | 0.74 |
 * | 左右功能欄 | 各 0.15 | 各 0.13 |
 * | 空格列高 | 0.76 × 標準鍵高 | 0.70 × 標準鍵高 |
 * | 格內字級 | 20sp | 18sp |
 *
 * 十六鍵格數多、單格必然比九鍵小，所以把中欄放寬到 0.74、功能欄收窄到 0.13，
 * 換取每格寬度；行高壓到 0.88 讓四行「打平」，總高反而比九鍵略低。
 * 鍵面比原版九鍵大得多，而字級反而收了一檔：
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
 * 十五鍵沒有符號格（原本右下角那格 `#+=` 已拿掉，第 4 行三格鋪滿），
 * 符號頁改由長按左欄 123 進入。若日後自訂佈局把某格清空，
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
        val isSixteen: Boolean = layout.isSoundSixteenKey
        val isTwelve: Boolean = layout.isSoundTwelveKey
        // 十二鍵 4 列 3 行；十五鍵 4 列 4 行；九鍵 3 列 3 行。
        val columns: Int = when {
                isTwelve -> SoundTwelveKey.columns
                isSixteen -> 4
                else -> 3
        }
        val gridRows: Int = when {
                isTwelve -> SoundTwelveKey.rows
                isSixteen -> 4
                else -> 3
        }
        val isToneFree: Boolean = isSixteen || isTwelve
        val colors = soundColors(isDarkMode, isHighContrastPreferred)

        // 大按鍵：格行加高、空格列略收，總高隨之增加（不會擠掉候選欄）。
        // 十五鍵四行、每格只有兩三個音素，格子壓扁一點（0.88）才不會把鍵盤撐得太高；
        // 寬度不變，所以按鍵仍然好按，只是整體「打平」了。
        // 空格列維持最初方案的 0.70，不再往下收：空格是全鍵盤最常按的鍵之一，
        // 收得比格行還扁會顯得「塌下去」，四行打平之後底部那條反而要挺回來。
        // 十二鍵 3 行，與九鍵同高（1.18）；十五鍵 4 行要壓扁（0.88）才不撐高鍵盤。
        val gridRowHeight: Dp = keyHeight * if (isSixteen) 0.88f else 1.18f
        val actionRowHeight: Dp = keyHeight * if (isSixteen) 0.70f else 0.76f
        // 十二鍵 4 列比九鍵窄，格內 3 個音素又要單行排開（w gw kw / m n ng / p t k），
        // 字收一檔避免貼邊；字級由 SoundGridKey 的 autoSize 再按實際寬度微調。
        val tokenSize: TextUnit = when {
                isTwelve -> 15.sp
                isSixteen -> 16.sp
                else -> 18.sp
        }
        val boardHeight: Dp = gridRowHeight * gridRows + actionRowHeight
        val totalHeight: Dp = boardHeight + PresetConstant.ToolBarHeight.dp +
                (if (needsNumberRow) keyHeight else 0.dp)
        // 左欄標點面板的高度＝整個格區（不含空格行），123 的高度＝空格行。
        val sidebarHeight: Dp = gridRowHeight * gridRows

        val sideWeight: Float = if (isSixteen) 0.13f else 0.15f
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
                                                // 十六鍵第 4 行只有 3 格（符號鍵已拿掉），三格平均鋪滿整行：
                                                // 這三格都是 3 個音素，寬一點才排得開三角形，
                                                // 也順手解決了「kw 擠成一團」。
                                                val cellsInRow: Int = when {
                                                        isTwelve -> columns
                                                        isSixteen -> SoundSixteenKey.rowCells[rowIndex]
                                                        else -> columns
                                                }
                                                for (columnIndex in 0 until cellsInRow) {
                                                        val cellIndex: Int = rowIndex * columns + columnIndex
                                                        val tokens: List<String> = when {
                                                                isTwelve -> SoundTwelveKey.cells[cellIndex]
                                                                isSixteen -> SoundSixteenKey.cells[cellIndex]
                                                                else -> SoundNineKey.cells[cellIndex]
                                                        }
                                                        if (tokens.isEmpty()) {
                                                                // 預設格位都沒有空格；這裡留給日後自訂佈局清空的格子，
                                                                // 清空後仍是一塊能用的鍵（切符號頁），而不是死鍵。
                                                                SoundSymbolKey(modifier = Modifier.weight(1f))
                                                        } else {
                                                                SoundGridKey(
                                                                        tokens = tokens,
                                                                        cellIndex = cellIndex,
                                                                        zone = zoneOf(isSixteen, isTwelve, cellIndex),
                                                                        modifier = Modifier.weight(1f),
                                                                        // 十五、十二鍵沒有聲調交互：tone 一律 null，長按無效果。
                                                                        tone = if (isToneFree) null else SoundNineKey.cellTones[cellIndex],
                                                                        tokenSize = tokenSize,
                                                                        // 十五、十二鍵：格內音素一律單行排開（需求：不換行分段）；
                                                                        // 九鍵：4 個四角、3 個上二下一居中，維持原樣。
                                                                        inlineTokens = isToneFree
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
 * 例如十六鍵第 6 格 `[k, ng]` 就算被搬到右下角，它仍然是聲母格（霧藍）。
 */
private fun zoneOf(isSixteen: Boolean, isTwelve: Boolean, cellIndex: Int): SoundZone = when {
        isTwelve -> when (cellIndex) {
                in 0..3 -> SoundZone.Consonant      // b f / d l / g h / w gw kw
                in 4..7 -> SoundZone.Vowel          // a aa / e i / eo oe o / u yu
                in 8..9 -> SoundZone.Consonant      // z c / s j
                in 10..11 -> SoundZone.Coda         // m n ng / p t k（韻尾用法）
                else -> SoundZone.None
        }
        isSixteen -> when (cellIndex) {
                in 0..7 -> SoundZone.Consonant
                in 8..12 -> SoundZone.Vowel
                in 13..14 -> SoundZone.Coda
                else -> SoundZone.None
        }
        else -> when (cellIndex) {
                in 0..3 -> SoundZone.Consonant
                in 4..6 -> SoundZone.Vowel
                in 7..8 -> SoundZone.Coda
                else -> SoundZone.None
        }
}

/**
 * 十五鍵右下角的「符號預留鍵」。
 *
 * 目前只做一件事：短按切到符號鍵盤（與左下角數字鍵的長按同一個目的地）。
 * 之所以叫「預留」，是因為自訂排布完成後這個格子可以改放使用者自己的音素組；
 * 在那之前先給一個真正有用的功能鍵，而不是一塊死鍵。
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
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Normal,
                        textAlign = TextAlign.Center,
                        maxLines = 1
                )
        }
}
