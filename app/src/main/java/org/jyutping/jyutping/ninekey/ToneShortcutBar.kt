package org.jyutping.jyutping.ninekey

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DragHandle
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.jyutping.jyutping.JyutpingInputMethodService
import org.jyutping.jyutping.feedback.SoundEffect
import org.jyutping.jyutping.presets.AltPresetColor
import org.jyutping.jyutping.presets.PresetColor
import kotlin.math.roundToInt

/** 聲調欄整體高度。 */
val ToneShortcutBarHeight: Dp = 32.dp

/** 聲調欄按鍵的邊長。 */
private val ToneBarKeySize: Dp = 24.dp

/** 聲調欄按鍵間距。 */
private val ToneBarKeySpacing: Dp = 2.dp

/** 聲調欄內邊距。 */
private val ToneBarPadding: Dp = 3.dp

/** 拖動把手寬度。 */
private val ToneBarGripWidth: Dp = 14.dp

/** 聲調欄圓角。 */
private val ToneBarShape = RoundedCornerShape(9.dp)

/**
 * 聲調欄的整體寬度（固定值，便於鍵盤層計算默認位置）。
 *
 * 組成：拖動把手 + 6 個數字鍵 + 7 個子項之間的間距 + 左右內邊距。
 */
val ToneShortcutBarWidth: Dp = ToneBarGripWidth + ToneBarKeySize * 6 + ToneBarKeySpacing * 6 + ToneBarPadding * 2

/**
 * 九宮格上的橫向聲調快捷欄（1 2 3 4 5 6），**可拖動的浮層**。
 *
 * 設計要點：
 * 1. **可移動**：左端有「⋮⋮」拖動把手，用戶可以把整條聲調欄拖到鍵盤上任何順眼的位置，
 *    位置即時儲存（`tone_bar_offset_x/y`），下次打開鍵盤仍然停在他放的地方。
 *    在設置頁可以一鍵「重置位置」。
 * 2. **不佔高度**：它是浮在鍵盤之上的浮層，**不擠壓主按鍵**（鍵盤高度與原版完全一致）。
 * 3. **默認位置**：水平居中、浮在鍵盤最底邊——只蓋住空格鍵的下半部分，
 *    八個字母鍵、退格、重輸、回車、換行、側邊讀音欄全部不受影響。
 *    絕不壓住候選詞區（候選欄在鍵盤上方，獨立的視窗區域）。
 * 4. 配色跟鍵盤主體一致（深淺色 + 高對比度），當前綁定的聲調用藍色標出，一眼可見；
 *    再點一次同一聲調即取消綁定。
 *
 * @param containerWidth  所在容器（鍵盤區域）的寬度，單位 px，用於計算默認位置與拖動邊界。
 * @param containerHeight 所在容器（鍵盤區域）的高度，單位 px，用於限制拖動範圍。
 */
@Composable
fun ToneShortcutBar(
        modifier: Modifier = Modifier,
        containerWidth: Int = 0,
        containerHeight: Int = 0
) {
        val view = LocalView.current
        val context = LocalContext.current as JyutpingInputMethodService
        val isDarkMode by context.isDarkMode.collectAsState()
        val isHighContrastPreferred by context.isHighContrastPreferred.collectAsState()
        val boundTone by context.boundTone.collectAsState()
        val savedOffsetX by context.toneBarOffsetX.collectAsState()
        val savedOffsetY by context.toneBarOffsetY.collectAsState()
        val density = LocalDensity.current

        val normalText: Color = if (isDarkMode) Color.White else Color.Black
        val borderColor: Color = if (isHighContrastPreferred) {
                if (isDarkMode) Color.White else Color.Black
        } else {
                if (isDarkMode) Color.White.copy(alpha = 0.18f) else Color.Black.copy(alpha = 0.12f)
        }
        val keyBackground: Color = if (isHighContrastPreferred) {
                if (isDarkMode) AltPresetColor.darkBackground else AltPresetColor.lightBackground
        } else {
                if (isDarkMode) PresetColor.darkBackground else PresetColor.lightBackground
        }
        val selectedBack: Color = PresetColor.blue

        // ── 位置計算（全部在 dp 空間裡做，儲存與旋轉後都不會跑偏）──
        val containerWidthDp: Float = with(density) { containerWidth.toDp() }.value
        val containerHeightDp: Float = with(density) { containerHeight.toDp() }.value
        val barWidthDp: Float = ToneShortcutBarWidth.value
        val barHeightDp: Float = ToneShortcutBarHeight.value
        val maxX: Float = (containerWidthDp - barWidthDp).coerceAtLeast(0f)
        val maxY: Float = (containerHeightDp - barHeightDp).coerceAtLeast(0f)
        // 默認位置：水平居中、浮在鍵盤最底邊（只蓋住空格鍵的下半部分）
        val defaultX: Float = (containerWidthDp - barWidthDp) / 2f
        val defaultY: Float = (containerHeightDp - barHeightDp).coerceAtLeast(0f)

        var dragDelta by remember { mutableStateOf(Offset.Zero) }

        val baseX: Float = if (savedOffsetX < 0f) defaultX else savedOffsetX
        val baseY: Float = if (savedOffsetY < 0f) defaultY else savedOffsetY
        val currentX: Float = (baseX + dragDelta.x / density.density).coerceIn(0f, maxX)
        val currentY: Float = (baseY + dragDelta.y / density.density).coerceIn(0f, maxY)

        // pointerInput 的协程不會因為重組而重啟，裡面捕獲的 val 會變成舊值。
        // 用 rememberUpdatedState 保證拖動結束時算的是「當前」的基準位置，
        // 否則第二次拖動會把聲調欄彈回上一次的默認位置。
        val liveBaseX by rememberUpdatedState(baseX)
        val liveBaseY by rememberUpdatedState(baseY)
        val liveMaxX by rememberUpdatedState(maxX)
        val liveMaxY by rememberUpdatedState(maxY)

        val offsetPx: IntOffset = IntOffset(
                x = with(density) { currentX.dp.toPx() }.roundToInt(),
                y = with(density) { currentY.dp.toPx() }.roundToInt()
        )

        Row(
                modifier = modifier
                        .offset { offsetPx }
                        .shadow(3.dp, ToneBarShape)
                        .clip(ToneBarShape)
                        .background(color = keyBackground, shape = ToneBarShape)
                        .border(width = 1.dp, color = borderColor, shape = ToneBarShape)
                        .height(ToneShortcutBarHeight)
                        .padding(horizontal = ToneBarPadding),
                horizontalArrangement = Arrangement.spacedBy(ToneBarKeySpacing, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically
        ) {
                // ── 拖動把手 ──
                Box(
                        modifier = Modifier
                                .width(ToneBarGripWidth)
                                .fillMaxSize()
                                .clip(RoundedCornerShape(6.dp))
                                .pointerInput(Unit) {
                                        detectDragGestures(
                                                onDragStart = {
                                                        context.audioFeedback(SoundEffect.Click)
                                                        context.hapticFeedback(view, android.view.HapticFeedbackConstants.LONG_PRESS)
                                                        dragDelta = Offset.Zero
                                                },
                                                onDrag = { change, amount ->
                                                        change.consume()
                                                        dragDelta += amount
                                                },
                                                onDragEnd = {
                                                        val finalX: Float = (liveBaseX + dragDelta.x / density.density).coerceIn(0f, liveMaxX)
                                                        val finalY: Float = (liveBaseY + dragDelta.y / density.density).coerceIn(0f, liveMaxY)
                                                        context.updateToneBarOffset(finalX, finalY)
                                                        dragDelta = Offset.Zero
                                                },
                                                onDragCancel = {
                                                        dragDelta = Offset.Zero
                                                }
                                        )
                                },
                        contentAlignment = Alignment.Center
                ) {
                        Icon(
                                imageVector = Icons.Outlined.DragHandle,
                                contentDescription = null,
                                modifier = Modifier.size(13.dp),
                                tint = normalText.copy(alpha = 0.55f)
                        )
                }
                for (tone in 1..6) {
                        val isSelected: Boolean = boundTone == tone
                        Box(
                                modifier = Modifier
                                        .size(ToneBarKeySize)
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(color = keyBackground, shape = RoundedCornerShape(6.dp))
                                        .border(
                                                width = 1.dp,
                                                color = if (isSelected) selectedBack else borderColor,
                                                shape = RoundedCornerShape(6.dp)
                                        )
                                        .pointerInput(tone) {
                                                detectTapGestures(
                                                        onTap = {
                                                                context.audioFeedback(SoundEffect.Click)
                                                                context.hapticFeedback(view, android.view.HapticFeedbackConstants.VIRTUAL_KEY)
                                                                context.bindTone(tone)
                                                        }
                                                )
                                        },
                                contentAlignment = Alignment.Center
                        ) {
                                Text(
                                        text = tone.toString(),
                                        color = if (isSelected) selectedBack else normalText,
                                        fontSize = 13.sp,
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                        textAlign = TextAlign.Center
                                )
                        }
                }
        }
}
