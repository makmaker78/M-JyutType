package org.jyutping.jyutping.keyboard

import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChangeIgnoreConsumed
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.withTimeoutOrNull
import org.jyutping.jyutping.JyutpingInputMethodService
import kotlin.math.absoluteValue

/**
 * 工具栏撤回键手势（2026-12-07 v80 重做）。
 *
 * - 没滑动就抬手 → 轻点，撤回一步；
 * - 向下拉 → **跟手逐条撤回**：每拉过 [UNDO_STEP_DP] 就撤回一条记录，实时执行，
 *   拉得慢恢复得慢，拉得快恢复得多；拉回原位不再撤销已执行的步骤；
 * - 横向或向上的滑动 → 什么都不做。
 *
 * 没有任何文字浮标：反馈 = 文字真的被退掉 + 每步一次轻触感。
 *
 * ## 为什么必须用 positionChangeIgnoreConsumed()
 *
 * Compose 的 `positionChange()` 在事件已被下层消费时返回 Offset.Zero（Compose 1.12 实测），
 * 外层手势必须用 `positionChangeIgnoreConsumed()`，否则位移恒为 0、手势静默失效。
 */
private const val UNDO_STEP_DP: Float = 30f

private const val SWIPE_TIMEOUT_MILLIS: Long = 3000L

/** 判定为「下拉」时竖直分量必须明显大于横向分量，避免斜着划也触发撤回。 */
private const val VERTICAL_DOMINANCE: Float = 1.2f

/** 取位移：必须忽略下层按键已经消费掉的部分，否则外层永远读到 0。 */
private fun PointerInputChange.consumedIgnoringOthers(): androidx.compose.ui.geometry.Offset = positionChangeIgnoreConsumed()

/**
 * 撤回键手势：轻点撤一步，下拉跟手逐条撤回。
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
        val stepPx: Float = UNDO_STEP_DP.dp.toPx()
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
                                val delta = change.consumedIgnoringOthers()
                                totalDx += delta.x
                                totalDy += delta.y
                                if (totalDx.absoluteValue > slop || totalDy.absoluteValue > slop) {
                                        entered = true
                                }
                        }

                        val isDownward: Boolean = totalDy > 0f &&
                                totalDy.absoluteValue >= totalDx.absoluteValue * VERTICAL_DOMINANCE
                        if (isDownward.not()) return@awaitEachGesture

                        // 跟手逐条撤回：每累计一个 stepPx 撤一条，实时执行。
                        var consumedSteps: Int = 0
                        var released: Boolean = false
                        while (released.not()) {
                                val event = withTimeoutOrNull(SWIPE_TIMEOUT_MILLIS) { awaitPointerEvent() } ?: break
                                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                val delta = change.consumedIgnoringOthers()
                                totalDx += delta.x
                                totalDy += delta.y
                                change.consume()
                                val step: Int = if (totalDy > 0f) (totalDy / stepPx).toInt() else 0
                                while (consumedSteps < step) {
                                        if (service.undoLastStep()) {
                                                service.hapticFeedback(view, HapticFeedbackConstants.VIRTUAL_KEY)
                                        } else {
                                                // 栈空：不再累计，避免继续下拉每帧空转
                                                consumedSteps = step
                                                service.hapticFeedback(view, HapticFeedbackConstants.CLOCK_TICK)
                                                break
                                        }
                                        consumedSteps += 1
                                }
                                if (change.changedToUpIgnoreConsumed()) released = true
                        }
                } finally {
                        onPressChange(false)
                }
        }
}
