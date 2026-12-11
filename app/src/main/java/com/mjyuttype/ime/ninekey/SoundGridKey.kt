package com.mjyuttype.ime.ninekey

import android.view.HapticFeedbackConstants
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mjyuttype.ime.JyutpingInputMethodService
import com.mjyuttype.ime.feedback.SoundEffect
import com.mjyuttype.ime.models.isInlineSoundRow
import kotlinx.coroutines.withTimeoutOrNull

/**
 * 音區鍵盤（九鍵 / 十二鍵）的一格。
 *
 * ## 一格為什麼顯示好幾個音素
 *
 * 這套鍵盤按粵語音系分組：`b p m f` 是**同一個按鍵**的四種可能，
 * 全部留在候選池，由引擎依上下文決定成哪個音節。格內字元只是「這一格管哪些音」
 * 的說明，**不是四個可分別點擊的熱區**——整格就是一個點擊目標。
 * 點擊落點只用來做柔和的排序加分，不強制判定、不剔除任何音素。
 *
 * 音素在格內的位置對應引擎的落點假設（2 個音素上下、3～4 個音素四角），
 * 所以**不能**為了好看把字元擠到中間：那會讓「點左上＝第一個音素」對不上眼睛看到的位置。
 *
 * ## 手勢（沿用 GitHub 1.0.2 原版九鍵）
 *
 * - **短按**：把整格音素集合送進緩衝區（按下即輸入，零延遲）。
 * - **長按（≥180ms）**：撤回剛寫入的那一格，為當前音節綁定聲調
 *   （九格依序 1..9，後三格是入聲 7/8/9）。**不彈面板、沒有常駐聲調條**。
 *   再長按同一格＝取消；選字後自動清空，不會串到下一個音節。
 * - 聲調快捷總開關關閉時，長按完全無效果，短按照舊。
 *
 * 十二鍵同樣支援長按定聲調：每行前 3 格依序 1~9 聲，第 4 列 `tone` 傳 null，長按無效果。
 *
 * ## 外觀
 *
 * 鍵面走 [SoundKeySurface]：圓角與原版一致、無陰影、無漸層。
 *
 * 排版目標是**乾淨、耐看、不搶眼**，具體三條：
 *
 * 1. **同版同字級**：一版鍵盤只用一種字級（由 [tokenSize] 傳入），
 *    不再依音素多寡分四檔——那會讓 `b p` 比 `w gw kw` 大一圈，看起來像兩套鍵盤。
 * 2. **四周留白**：字母離鍵邊至少 [SoundPalette.KeyInsetX]，
 *    再靠 weight 等分把音素釘在 25%／75% 錨點上，鍵內與跨鍵的間距因此一致。
 * 3. **聲調退到背景**：鍵頂正中一枚 9sp 淺灰數字（原版九鍵的位置），
 *    既不壓字母，也不做成色塊——它只是提示，不該跟音素搶重心。
 */
@Composable
fun SoundGridKey(
        tokens: List<String>,
        cellIndex: Int,
        /** 這一格的音區（聲母／元音／韻尾），決定淡染與圓點顏色。 */
        zone: SoundZone,
        modifier: Modifier,
        /** 長按這一格綁定的聲調（1..9）；null＝這格不參與聲調，長按無效果。 */
        tone: Int? = null,
        /**
         * 格內音素的字級。**同一個版面只給一個值**，不再依音素多寡分 24/22/19/17 四檔——
         * 一版鍵盤裡字級只有一種，`b p` 與 `w gw kw` 才會看起來一樣大。
         */
        tokenSize: TextUnit = 20.sp,
        /**
         * 格內三個音素是否**排成一行**（條件式，不是整版開關）。
         *
         * - `true`（十二鍵）：只有三個**單字母**才排成一行、三等分（`p t k`）；
         *   含雙字母的格（`w gw kw`／`eo oe o`／`m n ng`）仍是上二下一，
         *   否則 `gw`／`oe`／`ng` 會跟隔壁黏成一團。
         * - `false`（預設，九鍵）：3 個音素一律上二下一、下面那個居中。
         *
         * 判斷規則必須與 [SoundGrid] 的落點座標同構，所以兩邊共用 [isInlineSoundRow]。
         */
        inlineUnigrams: Boolean = false
) {
        val view = LocalView.current
        val context = LocalContext.current as JyutpingInputMethodService
        val isDarkMode by context.isDarkMode.collectAsState()
        val isHighContrastPreferred by context.isHighContrastPreferred.collectAsState()
        val toneShortcutEnabled by context.toneShortcutEnabled.collectAsState()
        var isPressing by remember { mutableStateOf(false) }
        val colors = soundColors(isDarkMode, isHighContrastPreferred)
        // 聲調快捷總開關關閉時，長按完全無效果（短按照舊）。
        val effectiveTone: Int? = if (toneShortcutEnabled) tone else null
        val longPressEnabled: Boolean = (effectiveTone != null)
        SoundKeySurface(
                modifier = modifier.pointerInput(cellIndex, longPressEnabled) {
                        val width: Float = size.width.toFloat().coerceAtLeast(1f)
                        val height: Float = size.height.toFloat().coerceAtLeast(1f)
                        if (longPressEnabled.not()) {
                                // 聲調快捷關閉：原版「按下即輸入」手勢。
                                detectTapGestures(
                                        onPress = { offset ->
                                                isPressing = true
                                                // 語音回饋前先拍錨：此時預覽還是使用者眼前那個音節。
                                                context.captureGridAnchor()
                                                context.audioFeedback(SoundEffect.Input)
                                                context.hapticFeedback(view, HapticFeedbackConstants.KEYBOARD_TAP)
                                                val biasX: Float = ((offset.x / width) * 2f - 1f).coerceIn(-1f, 1f)
                                                val biasY: Float = ((offset.y / height) * 2f - 1f).coerceIn(-1f, 1f)
                                                context.gridHandle(cellIndex, biasX, biasY)
                                                try {
                                                        tryAwaitRelease()
                                                } finally {
                                                        isPressing = false
                                                }
                                        }
                                )
                        } else {
                                // 短按輸入音素 / 長按綁聲調（1.0.2 原版狀態機）。
                                val dragSlop: Float = viewConfiguration.touchSlop
                                awaitEachGesture {
                                        val down = awaitFirstDown(requireUnconsumed = false)
                                        down.consume()
                                        isPressing = true
                                        context.captureGridAnchor()
                                        context.audioFeedback(SoundEffect.Input)
                                        context.hapticFeedback(view, HapticFeedbackConstants.KEYBOARD_TAP)
                                        val biasX: Float = ((down.position.x / width) * 2f - 1f).coerceIn(-1f, 1f)
                                        val biasY: Float = ((down.position.y / height) * 2f - 1f).coerceIn(-1f, 1f)
                                        context.gridHandle(cellIndex, biasX, biasY)
                                        try {
                                                val phase: GridKeyPhase = withTimeoutOrNull(ToneLongPressMillis) {
                                                        var result: GridKeyPhase? = null
                                                        while (result == null) {
                                                                val event = awaitPointerEvent()
                                                                val change = event.changes.firstOrNull { it.id == down.id }
                                                                if (change == null) {
                                                                        result = GridKeyPhase.Released
                                                                        break
                                                                }
                                                                if (change.changedToUpIgnoreConsumed()) {
                                                                        result = GridKeyPhase.Released
                                                                        break
                                                                }
                                                                val dx: Float = change.position.x - down.position.x
                                                                val dy: Float = change.position.y - down.position.y
                                                                if ((dx * dx + dy * dy) > dragSlop * dragSlop) {
                                                                        result = GridKeyPhase.Dragged
                                                                        break
                                                                }
                                                        }
                                                        result
                                                } ?: GridKeyPhase.LongPress
                                                when (phase) {
                                                        GridKeyPhase.Released -> Unit
                                                        GridKeyPhase.LongPress -> {
                                                                isPressing = false
                                                                context.audioFeedback(SoundEffect.Click)
                                                                context.hapticFeedback(view, HapticFeedbackConstants.LONG_PRESS)
                                                                // 撤回剛寫入的那一格，再綁聲調（與 1.0.2 一致）。
                                                                context.gridRevertLast()
                                                                context.bindGridTone(effectiveTone)
                                                                drainPointerUp(down.id)
                                                        }
                                                        GridKeyPhase.Dragged -> drainPointerUp(down.id)
                                                }
                                        } finally {
                                                isPressing = false
                                        }
                                }
                        }
                },
                pressed = isPressing,
                zone = zone,
                variant = SoundKeyVariant.Tinted
        ) {
                // 格內排版：等分，錨點與引擎的落點假設一一對應。
                //
                // - 三個單字母（十二鍵的 p t k）：一行三等分，坐 1/6、1/2、5/6；
                // - 其餘：2 個左右、3 個上二下一（下面那個**居中**）、4 個四角。
                //
                // 兩種排法都由 `weight(1f)` 等分而來，所以跨鍵間距自然一致；
                // 座標必須與 [SoundGrid] 的 tokenCenter 同構，否則點的位置會對不上眼睛。
                val singleRow: Boolean = inlineUnigrams && isInlineSoundRow(tokens)
                val rows: List<List<String>> = remember(tokens, inlineUnigrams) {
                        when {
                                singleRow -> listOf(tokens)
                                tokens.size <= 2 -> listOf(tokens)
                                else -> listOf(tokens.take(2), tokens.drop(2))
                        }
                }
                Column(
                        modifier = Modifier
                                .fillMaxSize()
                                // 四周留白：字母不貼邊。上下留得多一點，兩排字之間才有呼吸。
                                .padding(
                                        horizontal = SoundPalette.KeyInsetX,
                                        vertical = SoundPalette.KeyInsetY
                                ),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally
                ) {
                        for (row in rows) {
                                Row(
                                        modifier = Modifier
                                                .fillMaxWidth()
                                                .weight(1f),
                                        horizontalArrangement = Arrangement.Center,
                                        verticalAlignment = Alignment.CenterVertically
                                ) {
                                        for (token in row) {
                                                Text(
                                                        text = token,
                                                        modifier = Modifier.weight(1f),
                                                        color = colors.ink,
                                                        textAlign = TextAlign.Center,
                                                        // 字級由呼叫方統一指定：一版鍵盤只有一種大小。
                                                        // 三字母單行時也一樣大——p / t / k 都是窄字母，
                                                        // 三等分後仍有餘裕，縮小反而比隔壁格突兀。
                                                        fontSize = tokenSize,
                                                        // 行距略大於字身，兩排字拉開但不推走錨點。
                                                        lineHeight = tokenSize * 1.08f,
                                                        // 字重一律 Normal：一格裡幾個字母粗細一致，
                                                        // 不靠加粗去強調任何一個音素。
                                                        fontWeight = FontWeight.Normal,
                                                        maxLines = 1,
                                                        softWrap = false
                                                )
                                        }
                                }
                        }
                }
                // 聲調：鍵頂正中一枚極小的淺灰數字，位置在兩個音素之間的空檔裡，
                // 不壓字母、不成色塊——它只是提示「長按這格會綁第幾聲」，不該搶字母的重心。
                if (effectiveTone != null) {
                        Text(
                                text = effectiveTone.toString(),
                                modifier = Modifier
                                        .align(Alignment.TopCenter)
                                        .padding(top = 2.dp),
                                color = colors.ink.copy(alpha = if (isDarkMode) 0.38f else 0.26f),
                                fontSize = 9.sp,
                                lineHeight = 10.sp,
                                fontWeight = FontWeight.Normal,
                                maxLines = 1
                        )
                }
        }
}

private enum class GridKeyPhase {
        Released,
        LongPress,
        Dragged
}
