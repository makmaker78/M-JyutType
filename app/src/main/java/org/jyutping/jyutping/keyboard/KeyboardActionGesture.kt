package org.jyutping.jyutping.keyboard

import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.withTimeoutOrNull
import org.jyutping.jyutping.JyutpingInputMethodService
import org.jyutping.jyutping.SwipeHint
import org.jyutping.jyutping.feedback.SoundEffect
import kotlin.math.absoluteValue
import kotlin.math.roundToInt

/**
 * 全域滑動手勢，參照微信 / 搜狗的手感重做：
 *
 * - 鍵盤區域上滑：12dp 淺檔清預編輯，48dp 深檔清光標前已上屏文字（不可逆），紅色浮標；
 * - 撤回鍵下拉：輕點或 12dp 撤一步，48dp 批量撤回，綠色浮標；
 * - 浮標跟手走，抬手才執行；未過閾值什麼都不做；
 * - 退格鍵自己的滑動全部作廢（見 [BackspaceGesture]）。
 */
private enum class SwipeLevel {
        None,
        Shallow,
        Deep
}

private const val SHALLOW_DP: Float = 12f
private const val DEEP_DP: Float = 48f
private const val SWIPE_TIMEOUT_MILLIS: Long = 3000L

/**
 * 掛在鍵盤根容器上的上滑手勢（紅色刪除類）。
 *
 * 只認「向上且豎直分量佔優」的滑動，避免把橫向擦碰或按鍵時的抖動誤判成清屏。
 */
fun Modifier.keyboardUpSwipe(service: JyutpingInputMethodService, view: View): Modifier = pointerInput(Unit) {
        val slop: Float = viewConfiguration.touchSlop
        val shallowPx: Float = SHALLOW_DP.dp.toPx()
        val deepPx: Float = DEEP_DP.dp.toPx()
        awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                // 左右兩側各 18% 留給功能列與讀音列表：
                // 在退格 / 確認鍵上上滑，用戶想的是「刪字」；在側欄上滑，想的是「滾列表」。
                // 若這裡也接管，會變成不可逆清屏——那是災難性誤觸，所以直接放行不處理。
                val width: Float = size.width.toFloat()
                val isInSafeZone: Boolean = (width <= 0f) ||
                        (down.position.x >= width * 0.18f && down.position.x <= width * 0.82f)
                if (isInSafeZone.not()) return@awaitEachGesture
                var totalDx: Float = 0f
                var totalDy: Float = 0f
                var entered: Boolean = false

                // 第一階段：先讓手指離開觸摸閾值；沒滑動就抬手 = 普通點按，完全不干涉按鍵。
                while (entered.not()) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        if (change.changedToUpIgnoreConsumed()) break
                        val delta = change.positionChange()
                        totalDx += delta.x
                        totalDy += delta.y
                        if (totalDx.absoluteValue > slop || totalDy.absoluteValue > slop) {
                                entered = true
                        }
                }

                val isUpward: Boolean = entered && totalDy < 0f && totalDy.absoluteValue >= totalDx.absoluteValue
                if (isUpward) {
                        var level: SwipeLevel = SwipeLevel.None
                        var released: Boolean = false
                        while (released.not()) {
                                val event = withTimeoutOrNull(SWIPE_TIMEOUT_MILLIS) { awaitPointerEvent() } ?: break
                                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                totalDx += change.positionChange().x
                                totalDy += change.positionChange().y
                                change.consume()
                                val distance: Float = -totalDy
                                val next: SwipeLevel = when {
                                        distance >= deepPx -> SwipeLevel.Deep
                                        distance >= shallowPx -> SwipeLevel.Shallow
                                        else -> SwipeLevel.None
                                }
                                if (next != level && next != SwipeLevel.None) {
                                        service.hapticFeedback(view, HapticFeedbackConstants.CLOCK_TICK)
                                }
                                level = next
                                if (level == SwipeLevel.None) {
                                        service.swipeHint.value = null
                                } else {
                                        service.swipeHint.value = SwipeHint(
                                                text = if (level == SwipeLevel.Deep) "清除已上屏文字（不可撤回）" else "清除未上屏拼音",
                                                destructive = true,
                                                x = change.position.x,
                                                y = change.position.y
                                        )
                                }
                                if (change.changedToUpIgnoreConsumed()) released = true
                        }
                        when (level) {
                                SwipeLevel.Shallow -> {
                                        service.clearBuffer()
                                        service.hapticFeedback(view, HapticFeedbackConstants.GESTURE_END)
                                }
                                SwipeLevel.Deep -> {
                                        service.clearCommittedTextIrreversibly()
                                        service.hapticFeedback(view, HapticFeedbackConstants.GESTURE_END)
                                }
                                SwipeLevel.None -> Unit
                        }
                }
                service.swipeHint.value = null
        }
}

/**
 * 掛在撤回鍵上的下拉手勢（綠色恢復類）。
 *
 * 輕點與淺下拉都是「撤一步」，深下拉是「批量撤回」。
 */
fun Modifier.undoDownSwipe(service: JyutpingInputMethodService, view: View): Modifier = pointerInput(Unit) {
        val slop: Float = viewConfiguration.touchSlop
        val shallowPx: Float = SHALLOW_DP.dp.toPx()
        val deepPx: Float = DEEP_DP.dp.toPx()
        awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                var totalDy: Float = 0f
                var entered: Boolean = false
                var tapped: Boolean = false

                while (entered.not()) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        if (change.changedToUpIgnoreConsumed()) {
                                tapped = true
                                break
                        }
                        val delta = change.positionChange()
                        totalDy += delta.y
                        if (totalDy.absoluteValue > slop) entered = true
                }

                if (tapped) {
                        service.audioFeedback(SoundEffect.Click)
                        service.hapticFeedback(view, HapticFeedbackConstants.VIRTUAL_KEY)
                        service.undoLastDeletion()
                } else if (entered && totalDy > 0f) {
                        var level: SwipeLevel = SwipeLevel.None
                        var released: Boolean = false
                        while (released.not()) {
                                val event = withTimeoutOrNull(SWIPE_TIMEOUT_MILLIS) { awaitPointerEvent() } ?: break
                                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                totalDy += change.positionChange().y
                                change.consume()
                                val distance: Float = totalDy
                                val next: SwipeLevel = when {
                                        distance >= deepPx -> SwipeLevel.Deep
                                        distance >= shallowPx -> SwipeLevel.Shallow
                                        else -> SwipeLevel.None
                                }
                                if (next != level && next != SwipeLevel.None) {
                                        service.hapticFeedback(view, HapticFeedbackConstants.CLOCK_TICK)
                                }
                                level = next
                                service.swipeHint.value = if (level == SwipeLevel.None) {
                                        null
                                } else {
                                        SwipeHint(
                                                text = if (level == SwipeLevel.Deep) "批量撤回" else "撤回一步",
                                                destructive = false
                                        )
                                }
                                if (change.changedToUpIgnoreConsumed()) released = true
                        }
                        when (level) {
                                SwipeLevel.Shallow -> service.undoLastDeletion()
                                SwipeLevel.Deep -> service.restoreAllDeletions()
                                SwipeLevel.None -> Unit
                        }
                        if (level != SwipeLevel.None) {
                                service.hapticFeedback(view, HapticFeedbackConstants.GESTURE_END)
                        }
                }
                service.swipeHint.value = null
        }
}

/** 手勢浮標：紅色 = 刪除，綠色 = 撤回；跟手顯示，抬手即消失。 */
@Composable
fun SwipeActionOverlay() {
        val context = LocalContext.current as JyutpingInputMethodService
        val hint: SwipeHint? by context.swipeHint.collectAsState()
        val current: SwipeHint = hint ?: return
        val density = LocalDensity.current
        val color: Color = if (current.destructive) Color(0xFFD93025) else Color(0xFF1E8E3E)
        // 浮標要落在手指上方：水平居中對齊指點，垂直抬高一截避免被手指擋住。
        val horizontalOffsetPx: Int = with(density) { 56.dp.roundToPx() }
        val verticalOffsetPx: Int = with(density) { 76.dp.roundToPx() }
        Box(modifier = Modifier.fillMaxSize()) {
                val bubble = Modifier
                        .background(color = color, shape = RoundedCornerShape(18.dp))
                        .padding(horizontal = 14.dp, vertical = 7.dp)
                val x: Float? = current.x
                val y: Float? = current.y
                if (x != null && y != null) {
                        Box(
                                modifier = bubble.offset {
                                        IntOffset(
                                                x = x.roundToInt() - horizontalOffsetPx,
                                                y = y.roundToInt() - verticalOffsetPx
                                        )
                                }
                        ) {
                                Text(text = current.text, color = Color.White, fontSize = 13.sp)
                        }
                } else {
                        Box(
                                modifier = bubble
                                        .align(Alignment.TopCenter)
                                        .offset(y = 6.dp)
                        ) {
                                Text(text = current.text, color = Color.White, fontSize = 13.sp)
                        }
                }
        }
}
