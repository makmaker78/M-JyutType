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
import kotlin.math.absoluteValue
import kotlin.math.roundToInt

/**
 * 全域滑动手势，参照微信 / 搜狗的深度滑动逻辑：
 *
 * - 键盘区域上滑（删除类，红色）：浅档清未上屏的拼音，深档清光标前已上屏文字（不可撤销）；
 * - 撤回键下拉（恢复类，绿色）：浅档撤回一步，深档批量撤回；
 * - 滑动过程中浮标跟手显示将要执行的动作，抬指才生效；不到阈值什么都不做。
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
 * 挂在键盘容器上的上滑手势（红色删除类）。
 *
 * 只认「向上且竖直分量占优」的滑动，避免横向擦碰或按键抖动被误判成清屏。
 * 左右两侧各 18% 留给功能列与读音列表：在退格键、侧栏上滑的意图不是清屏。
 */
fun Modifier.keyboardUpSwipe(service: JyutpingInputMethodService, view: View): Modifier = pointerInput(Unit) {
        val slop: Float = viewConfiguration.touchSlop
        val shallowPx: Float = SHALLOW_DP.dp.toPx()
        val deepPx: Float = DEEP_DP.dp.toPx()
        awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                val width: Float = size.width.toFloat()
                val isInSafeZone: Boolean = (width <= 0f) ||
                        (down.position.x >= width * 0.18f && down.position.x <= width * 0.82f)
                if (isInSafeZone.not()) return@awaitEachGesture
                var totalDx: Float = 0f
                var totalDy: Float = 0f
                var entered: Boolean = false

                // 第一段：先让手指离开触摸阈值；没滑动就抬手即普通点按，完全不干涉按键。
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
                                                text = if (level == SwipeLevel.Deep) "松手清空已上屏文字" else "松手清空拼音",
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
                                        service.showTransientHint(text = "已清空拼音", destructive = true, durationMillis = 700L)
                                }
                                SwipeLevel.Deep -> {
                                        service.clearCommittedTextIrreversibly()
                                        service.hapticFeedback(view, HapticFeedbackConstants.GESTURE_END)
                                        service.showTransientHint(text = "已清空已上屏文字", destructive = true, durationMillis = 900L)
                                }
                                SwipeLevel.None -> {
                                        service.swipeHint.value = null
                                }
                        }
                } else {
                        service.swipeHint.value = null
                }
        }
}

/**
 * 挂在撤回键上的下拉手势（绿色恢复类）。
 *
 * 轻点由工具栏的 clickable 负责（撤一步）；这里只处理下拉：
 * 浅下拉撤一步，深下拉批量撤回，抬手才执行。
 */
fun Modifier.undoDownSwipe(service: JyutpingInputMethodService, view: View): Modifier = pointerInput(Unit) {
        val slop: Float = viewConfiguration.touchSlop
        val shallowPx: Float = SHALLOW_DP.dp.toPx()
        val deepPx: Float = DEEP_DP.dp.toPx()
        awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                var totalDy: Float = 0f
                var entered: Boolean = false

                // 未超过触摸阈值就抬手：交给 clickable 处理，这里不重复执行。
                while (entered.not()) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        if (change.changedToUpIgnoreConsumed()) break
                        totalDy += change.positionChange().y
                        if (totalDy.absoluteValue > slop) entered = true
                }
                if (entered.not() || totalDy <= 0f) return@awaitEachGesture

                var level: SwipeLevel = SwipeLevel.None
                var released: Boolean = false
                while (released.not()) {
                        val event = withTimeoutOrNull(SWIPE_TIMEOUT_MILLIS) { awaitPointerEvent() } ?: break
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        totalDy += change.positionChange().y
                        change.consume()
                        val next: SwipeLevel = when {
                                totalDy >= deepPx -> SwipeLevel.Deep
                                totalDy >= shallowPx -> SwipeLevel.Shallow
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
                                        text = if (level == SwipeLevel.Deep) "松手批量撤回" else "松手撤回一步",
                                        destructive = false,
                                        x = change.position.x,
                                        y = change.position.y
                                )
                        }
                        if (change.changedToUpIgnoreConsumed()) released = true
                }
                when (level) {
                        SwipeLevel.Shallow -> {
                                service.hapticFeedback(view, HapticFeedbackConstants.GESTURE_END)
                                service.undoLastStep()
                        }
                        SwipeLevel.Deep -> {
                                service.hapticFeedback(view, HapticFeedbackConstants.GESTURE_END)
                                service.undoAllSteps()
                        }
                        SwipeLevel.None -> service.swipeHint.value = null
                }
        }
}

/** 手势浮标：红色 = 删除，绿色 = 撤回；跟手显示，抬手后短暂停留再消失。 */
@Composable
fun SwipeActionOverlay() {
        val context = LocalContext.current as JyutpingInputMethodService
        val hint: SwipeHint? by context.swipeHint.collectAsState()
        val current: SwipeHint = hint ?: return
        val density = LocalDensity.current
        val color: Color = if (current.destructive) Color(0xFFD93025) else Color(0xFF1E8E3E)
        // 浮标要落在手指上方：水平居中对齐指尖，垂直抬高一截避免被手指挡住。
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
