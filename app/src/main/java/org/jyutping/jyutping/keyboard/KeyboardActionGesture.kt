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
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChangeIgnoreConsumed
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
 * - 撤回键 / 退格键下拉（恢复类，绿色）：浅档撤回一步，深档批量撤回；
 * - 滑动过程中浮标跟手显示将要执行的动作，抬指才生效；不到阈值什么都不做。
 *
 * ## 为什么必须用 positionChangeIgnoreConsumed()
 *
 * 手势挂在外层容器上，而按键自己在自己的 pointerInput 里对每一次移动调用了 `change.consume()`。
 * Compose 的 `positionChange()` 实现是：
 *
 * ```
 * delta = position - previousPosition
 * if (!ignoreConsumed && change.isConsumed()) return Offset.Zero
 * return delta
 * ```
 *
 * 也就是说事件一旦被下层按键消费掉，外层读到的位移就恒为 0，滑动永远判定不出来 ——
 * 这正是「上滑清空完全没反应」「撤回下拉没反应」的根本原因。
 * `positionChangeIgnoreConsumed()` 才是外层容器该用的那个。
 */
private enum class SwipeLevel {
        None,
        Shallow,
        Deep
}

private const val SHALLOW_DP: Float = 12f
private const val DEEP_DP: Float = 48f
private const val SWIPE_TIMEOUT_MILLIS: Long = 3000L

/** 判定为「下拉」时竖直分量必须明显大于横向分量，避免斜着划也触发撤回。 */
private const val VERTICAL_DOMINANCE: Float = 1.2f

private fun SwipeLevel.label(destructive: Boolean): String = when {
        destructive && this == SwipeLevel.Deep -> "松手清空已上屏文字"
        destructive -> "松手清空拼音"
        this == SwipeLevel.Deep -> "松手批量撤回"
        else -> "松手撤回一步"
}

/** 取位移：必须忽略下层按键已经消费掉的部分，否则外层永远读到 0。 */
private fun PointerInputChange.unconsumedDelta(): androidx.compose.ui.geometry.Offset = positionChangeIgnoreConsumed()

/**
 * 挂在键盘容器上的上滑手势（红色删除类）。
 *
 * 只认「向上且竖直分量占优」的滑动，避免横向擦碰或按键抖动被误判成清屏。
 * 左右两侧各 18% 留给功能列与读音列表：在退格键、侧栏上滑的意图不是清屏。
 *
 * [shallowDp] / [deepDp] 由调用方按当前键盘决定：键盘上存在「上拉输入数字/符号」的按键时，
 * 阈值必须大于按键自己的上拉距离（36dp），否则清空会把上拉输入吃掉。
 */
fun Modifier.keyboardUpSwipe(
        service: JyutpingInputMethodService,
        view: View,
        shallowDp: Float = SHALLOW_DP,
        deepDp: Float = DEEP_DP
): Modifier = pointerInput(shallowDp, deepDp) {
        val slop: Float = viewConfiguration.touchSlop
        val shallowPx: Float = shallowDp.dp.toPx()
        val deepPx: Float = deepDp.dp.toPx()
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
                        val delta = change.unconsumedDelta()
                        totalDx += delta.x
                        totalDy += delta.y
                        if (totalDx.absoluteValue > slop || totalDy.absoluteValue > slop) {
                                entered = true
                        }
                }

                val isUpward: Boolean = entered &&
                        totalDy < 0f &&
                        totalDy.absoluteValue >= totalDx.absoluteValue * VERTICAL_DOMINANCE
                if (isUpward.not()) {
                        service.swipeHint.value = null
                        return@awaitEachGesture
                }

                // 认定了上滑：从这一刻起屏蔽按键自身的输入动作，
                // 否则松手时手指下面那颗键还会照常上屏一个字符。
                service.suppressKeyInput()

                var level: SwipeLevel = SwipeLevel.None
                var released: Boolean = false
                while (released.not()) {
                        val event = withTimeoutOrNull(SWIPE_TIMEOUT_MILLIS) { awaitPointerEvent() } ?: break
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        val delta = change.unconsumedDelta()
                        totalDx += delta.x
                        totalDy += delta.y
                        change.consume()
                        service.suppressKeyInput()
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
                        service.swipeHint.value = if (level == SwipeLevel.None) {
                                null
                        } else {
                                SwipeHint(
                                        text = level.label(destructive = true),
                                        destructive = true,
                                        x = change.position.x,
                                        y = change.position.y
                                )
                        }
                        if (change.changedToUpIgnoreConsumed()) released = true
                }
                service.suppressKeyInput()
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
                // 抬手事件已经在本层处理完，按键那一下也已经在同一个事件里跑过了，现在可以放开。
                service.resumeKeyInput()
        }
}

/**
 * 撤回类下拉手势（绿色恢复类），供工具栏撤回键与退格键共用。
 *
 * 一个 pointerInput 同时负责「轻点」与「下拉」，不再和 clickable 抢事件：
 * - 没滑动就抬手 → 轻点，撤一步；
 * - 向下拉过阈值 → 浅档撤一步，深档批量撤回，抬手才执行；
 * - 横向或向上的滑动 → 什么都不做。
 *
 * [onTap] 为 null 时不响应轻点（退格键的轻点是删除，由它自己的手势处理）。
 */
fun Modifier.undoDownSwipe(
        service: JyutpingInputMethodService,
        view: View,
        onPressChange: (Boolean) -> Unit = {},
        onTap: (() -> Unit)? = null
): Modifier = pointerInput(Unit) {
        val slop: Float = viewConfiguration.touchSlop
        val shallowPx: Float = SHALLOW_DP.dp.toPx()
        val deepPx: Float = DEEP_DP.dp.toPx()
        awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                onPressChange(true)
                var totalDx: Float = 0f
                var totalDy: Float = 0f
                var entered: Boolean = false

                try {
                        // 第一段：没滑动就抬手 = 轻点。
                        while (entered.not()) {
                                val event = awaitPointerEvent()
                                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                if (change.changedToUpIgnoreConsumed()) {
                                        onTap?.invoke()
                                        return@awaitEachGesture
                                }
                                val delta = change.unconsumedDelta()
                                totalDx += delta.x
                                totalDy += delta.y
                                if (totalDx.absoluteValue > slop || totalDy.absoluteValue > slop) {
                                        entered = true
                                }
                        }

                        val isDownward: Boolean = totalDy > 0f &&
                                totalDy.absoluteValue >= totalDx.absoluteValue * VERTICAL_DOMINANCE
                        if (isDownward.not()) return@awaitEachGesture

                        var level: SwipeLevel = SwipeLevel.None
                        var released: Boolean = false
                        while (released.not()) {
                                val event = withTimeoutOrNull(SWIPE_TIMEOUT_MILLIS) { awaitPointerEvent() } ?: break
                                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                val delta = change.unconsumedDelta()
                                totalDx += delta.x
                                totalDy += delta.y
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
                                                text = level.label(destructive = false),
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
                } finally {
                        onPressChange(false)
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
