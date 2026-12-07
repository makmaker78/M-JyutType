package org.jyutping.jyutping.keyboard

import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChangeIgnoreConsumed
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.withTimeoutOrNull
import org.jyutping.jyutping.JyutpingInputMethodService
import org.jyutping.jyutping.feedback.SoundEffect
import kotlin.math.absoluteValue

/**
 * 退格键手势状态，仅供按键外观读取（按压态 / 长按态 / 清历史待命态）。
 */
class BackspaceGestureState {

        /** 手指按在按键上 */
        var isPressing by mutableStateOf(false)
                internal set

        /** 手指离开按键原位（滑动中） */
        var isDragging by mutableStateOf(false)
                internal set

        /** 原地长按连续删除中 */
        var isLongPressing by mutableStateOf(false)
                internal set

        /** 上滑已达浅档：松开只清预编辑内容（外观提示用） */
        var isArmed by mutableStateOf(false)
                internal set

        /** 深滑清屏后、可再次上滑清历史的待命态（外观提示用） */
        var isClearing by mutableStateOf(false)
                internal set

        internal fun reset() {
                isPressing = false
                isDragging = false
                isLongPressing = false
                isArmed = false
        }
}

@Composable
fun rememberBackspaceGestureState(): BackspaceGestureState = remember { BackspaceGestureState() }

/** 判定为「竖直滑动」时，竖直分量必须明显大于横向分量。 */
private const val VERTICAL_DOMINANCE: Float = 1.2f

/** 判定为滑动的最小位移（超过系统 touchSlop 后再叠这个值，避免轻微手抖触发）。 */
private const val SLOP_EXTRA_DP: Float = 4f

/** 上滑档位：浅档清预编辑，深档清光标前已上屏文字。 */
private const val CLEAR_SHALLOW_DP: Float = 12f
private const val CLEAR_DEEP_DP: Float = 48f

/**
 * 左滑逐字删除：每滑过这个距离删一个字，实时执行。
 * 滑得快 → 单位时间内滑过的距离多 → 删得快；滑一点 → 只删一点。
 */
private const val DELETE_STEP_DP: Float = 16f

/**
 * 下拉逐条撤回：每拉过这个距离撤回一条记录，实时执行。
 * 拉得慢恢复得慢，一个一个拉就一条一条恢复，拉得快恢复得多。
 */
private const val UNDO_STEP_DP: Float = 30f

/** 手势事件等待上限，避免异常情况下协程悬挂。 */
private const val GESTURE_TIMEOUT_MILLIS: Long = 3000L
private const val longPressRepeatIntervalMillis: Long = 90L

private enum class ClearLevel { None, Shallow, Deep }

private enum class SwipeDir { Up, Down, Left }

private sealed class SwipeDecision {
        object Tap : SwipeDecision()
        object Cancel : SwipeDecision()
        object LongPress : SwipeDecision()
        data class Swipe(val dir: SwipeDir, val initialDx: Float, val initialDy: Float) : SwipeDecision()
}

/**
 * 退格键（叉）手势 —— 全部清空 / 撤回 / 连删动作都集中在这一颗键上。
 *
 * # 单击 / 长按
 * - 单击：删一个字符
 * - 原地长按：每 90ms 连续删除一个字符，直到抬手
 *
 * # 左滑（跟手逐字删除）
 * - 每滑过 [DELETE_STEP_DP] 实时删一个字符，滑多少删多少；
 * - 滑得快删得快，滑得慢删得慢；抬手即停；
 * - 未上屏的拼音缓冲会先按单击规则退掉（[JyutpingInputMethodService.deleteCommittedCharacter] 内部处理）。
 *
 * # 下拉（跟手逐条撤回）
 * - 每拉过 [UNDO_STEP_DP] 实时撤回一条历史记录；
 * - 一个一个拉就一条一条恢复，拉得快恢复得多；抬手即停；
 * - 栈空后继续拉只给一次轻触感，不会每帧空转。
 *
 * # 上滑（清空类）
 * - 浅滑：清掉尚未上屏的预选 / 拼音缓冲，已上屏文字不动
 * - 深滑：清掉光标前已上屏文字，写进历史、可下拉撤回
 * - 深滑执行后进入待命（按键图标变红提示）：再单独上滑一次 → 清空历史，删除不可恢复
 *
 * # 右滑 / 斜滑：取消，什么都不做。
 *
 * # 反馈
 * 没有任何文字浮标（红红绿绿的气泡已按需求删除）：
 * 删除/撤回的反馈就是文字真的变化 + 每步一次触感；清空类的待命态由按键图标颜色承担。
 *
 * # 关键实现约束
 * 1. 所有位移一律用 `positionChangeIgnoreConsumed()`：事件被子节点消费后
 *    普通 `positionChange()` 只会读到 0，手势会永远静默失效（Compose 1.12 实测）。
 * 2. 单一 pointerInput 同时负责判定阶段与滑动阶段，内部先 consume，避免多个 modifier 抢事件。
 * 3. 上滑认定后调用 [JyutpingInputMethodService.suppressKeyInput]，
 *    抬手处理完再 [JyutpingInputMethodService.resumeKeyInput]，否则手指下的键会补打一个字。
 */
fun Modifier.backspaceGesture(
        service: JyutpingInputMethodService,
        view: View,
        state: BackspaceGestureState
): Modifier = this.pointerInput(service) {
        val slop: Float = viewConfiguration.touchSlop
        val slopExtraPx: Float = SLOP_EXTRA_DP.dp.toPx()
        val moveThreshold: Float = slop + slopExtraPx
        val clearShallowPx: Float = CLEAR_SHALLOW_DP.dp.toPx()
        val clearDeepPx: Float = CLEAR_DEEP_DP.dp.toPx()
        val deleteStepPx: Float = DELETE_STEP_DP.dp.toPx()
        val undoStepPx: Float = UNDO_STEP_DP.dp.toPx()
        val longPressTimeoutMillis: Long = viewConfiguration.longPressTimeoutMillis

        awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                state.reset()
                state.isPressing = true
                service.audioFeedback(SoundEffect.Delete)
                service.hapticFeedback(view, HapticFeedbackConstants.KEYBOARD_PRESS)

                var totalDx: Float = 0f
                var totalDy: Float = 0f

                // 判定阶段：长按时限内分辨「单击 / 长按 / 滑动」。
                val decision: SwipeDecision = withTimeoutOrNull(longPressTimeoutMillis) {
                        var result: SwipeDecision? = null
                        while (result == null) {
                                val event = awaitPointerEvent()
                                val change = event.changes.firstOrNull { it.id == down.id }
                                if (change == null || change.changedToUpIgnoreConsumed()) {
                                        result = SwipeDecision.Tap
                                        break
                                }
                                val delta = change.positionChangeIgnoreConsumed()
                                totalDx += delta.x
                                totalDy += delta.y
                                change.consume()
                                if (totalDx.absoluteValue > moveThreshold || totalDy.absoluteValue > moveThreshold) {
                                        result = if (totalDy.absoluteValue >= totalDx.absoluteValue * VERTICAL_DOMINANCE) {
                                                if (totalDy < 0f) {
                                                        SwipeDecision.Swipe(SwipeDir.Up, totalDx, totalDy)
                                                } else {
                                                        SwipeDecision.Swipe(SwipeDir.Down, totalDx, totalDy)
                                                }
                                        } else if (totalDx < 0f) {
                                                SwipeDecision.Swipe(SwipeDir.Left, totalDx, totalDy)
                                        } else {
                                                // 右滑：取消，什么都不做
                                                SwipeDecision.Cancel
                                        }
                                }
                        }
                        result
                } ?: SwipeDecision.LongPress

                when (decision) {
                        SwipeDecision.Tap -> {
                                state.isPressing = false
                                service.backspace()
                        }
                        SwipeDecision.Cancel -> {
                                state.isPressing = false
                                state.isDragging = true
                                waitForUpOrCancellation()
                                state.isDragging = false
                        }
                        SwipeDecision.LongPress -> {
                                state.isLongPressing = true
                                service.hapticFeedback(view, HapticFeedbackConstants.LONG_PRESS)
                                service.deleteCommittedCharacter()
                                var isFinished: Boolean = false
                                while (isFinished.not()) {
                                        val outcome: Pair<Boolean, Boolean>? =
                                                withTimeoutOrNull(longPressRepeatIntervalMillis) {
                                                        var isUp: Boolean = false
                                                        var isMoved: Boolean = false
                                                        while (isUp.not() && isMoved.not()) {
                                                                val event = awaitPointerEvent()
                                                                val change = event.changes.firstOrNull { it.id == down.id }
                                                                if (change == null) {
                                                                        isUp = true
                                                                        break
                                                                }
                                                                val delta = change.positionChangeIgnoreConsumed()
                                                                if ((delta.x * delta.x + delta.y * delta.y) > (slop * slop)) {
                                                                        isMoved = true
                                                                }
                                                                change.consume()
                                                                if (change.changedToUpIgnoreConsumed()) isUp = true
                                                        }
                                                        isUp to isMoved
                                                }
                                        if (outcome == null) {
                                                service.audioFeedback(SoundEffect.Delete)
                                                service.hapticFeedback(view, HapticFeedbackConstants.VIRTUAL_KEY)
                                                service.deleteCommittedCharacter()
                                                continue
                                        }
                                        if (outcome.first || outcome.second) isFinished = true
                                }
                                state.isLongPressing = false
                                state.isPressing = false
                        }
                        is SwipeDecision.Swipe -> {
                                state.isPressing = false
                                state.isDragging = true
                                // 手势一旦认定，屏蔽按键自身输入，避免抬手那一下又打一个字。
                                service.suppressKeyInput()
                                when (decision.dir) {
                                        SwipeDir.Left -> runLeftSwipe(
                                                service, view, down.id, decision.initialDx, deleteStepPx
                                        )
                                        SwipeDir.Down -> runDownPull(
                                                service, view, down.id, decision.initialDy, undoStepPx
                                        )
                                        SwipeDir.Up -> runUpSwipe(
                                                service, view, down.id, decision.initialDy,
                                                clearShallowPx, clearDeepPx, state
                                        )
                                }
                                service.resumeKeyInput()
                                state.isDragging = false
                        }
                }
        }
}

/**
 * 左滑后半段：跟手逐字删除。
 *
 * 每累计一个 [stepPx] 实时删一个字符（含未上屏拼音缓冲的回退），
 * 不等抬手 —— 滑多少删多少，滑得快删得快。
 */
private suspend fun androidx.compose.ui.input.pointer.AwaitPointerEventScope.runLeftSwipe(
        service: JyutpingInputMethodService,
        view: View,
        downId: androidx.compose.ui.input.pointer.PointerId,
        initialDx: Float,
        stepPx: Float
) {
        var totalDx: Float = initialDx
        var consumedSteps: Int = 0
        var released: Boolean = false
        while (released.not()) {
                val event = withTimeoutOrNull(GESTURE_TIMEOUT_MILLIS) { awaitPointerEvent() } ?: break
                val change = event.changes.firstOrNull { it.id == downId } ?: break
                totalDx += change.positionChangeIgnoreConsumed().x
                change.consume()
                service.suppressKeyInput()
                val step: Int = if (totalDx < 0f) (-totalDx / stepPx).toInt() else 0
                while (consumedSteps < step) {
                        service.audioFeedback(SoundEffect.Delete)
                        service.hapticFeedback(view, HapticFeedbackConstants.VIRTUAL_KEY)
                        service.deleteCommittedCharacter()
                        consumedSteps += 1
                }
                if (change.changedToUpIgnoreConsumed()) released = true
        }
}

/**
 * 下拉后半段：跟手逐条撤回。
 *
 * 每累计一个 [stepPx] 实时撤回一条历史记录；拉得慢恢复得慢，拉得快恢复得多。
 * 栈空后继续拉只给一次轻触感，不空转。
 */
private suspend fun androidx.compose.ui.input.pointer.AwaitPointerEventScope.runDownPull(
        service: JyutpingInputMethodService,
        view: View,
        downId: androidx.compose.ui.input.pointer.PointerId,
        initialDy: Float,
        stepPx: Float
) {
        var totalDy: Float = initialDy
        var consumedSteps: Int = 0
        var isEmptyStack: Boolean = false
        var released: Boolean = false
        while (released.not()) {
                val event = withTimeoutOrNull(GESTURE_TIMEOUT_MILLIS) { awaitPointerEvent() } ?: break
                val change = event.changes.firstOrNull { it.id == downId } ?: break
                totalDy += change.positionChangeIgnoreConsumed().y
                change.consume()
                service.suppressKeyInput()
                val step: Int = if (totalDy > 0f) (totalDy / stepPx).toInt() else 0
                while (consumedSteps < step) {
                        if (service.undoLastStep()) {
                                service.hapticFeedback(view, HapticFeedbackConstants.VIRTUAL_KEY)
                        } else {
                                isEmptyStack = true
                                break
                        }
                        consumedSteps += 1
                }
                if (isEmptyStack) {
                        // 空栈只提示一次：继续拉也不再累计，避免抬手时突然恢复一大片
                        consumedSteps = step
                        service.hapticFeedback(view, HapticFeedbackConstants.CLOCK_TICK)
                        isEmptyStack = false
                }
                if (change.changedToUpIgnoreConsumed()) released = true
        }
}

/**
 * 上滑后半段（清空类）。
 *
 * 若进入时 [JyutpingInputMethodService.isClearHistoryArmed] 为真，说明上一步深滑已清屏并进入待命，
 * 这一次上滑（浅档即可）执行「清空历史」；否则按浅 / 深档执行清预编辑 / 清屏。
 * 没有文字提示，档位切换只有一次触感；待命态由按键图标颜色承担。
 */
private suspend fun androidx.compose.ui.input.pointer.AwaitPointerEventScope.runUpSwipe(
        service: JyutpingInputMethodService,
        view: View,
        downId: androidx.compose.ui.input.pointer.PointerId,
        initialDy: Float,
        shallowPx: Float,
        deepPx: Float,
        state: BackspaceGestureState
) {
        val isClearingHistory: Boolean = service.isClearHistoryArmed()
        var totalDy: Float = initialDy
        var level: ClearLevel = ClearLevel.None
        var released: Boolean = false
        while (released.not()) {
                val event = withTimeoutOrNull(GESTURE_TIMEOUT_MILLIS) { awaitPointerEvent() } ?: break
                val change = event.changes.firstOrNull { it.id == downId } ?: break
                totalDy += change.positionChangeIgnoreConsumed().y
                change.consume()
                service.suppressKeyInput()
                val distance: Float = -totalDy
                val next: ClearLevel = when {
                        isClearingHistory && distance >= shallowPx -> ClearLevel.Deep
                        isClearingHistory.not() && distance >= deepPx -> ClearLevel.Deep
                        isClearingHistory.not() && distance >= shallowPx -> ClearLevel.Shallow
                        else -> ClearLevel.None
                }
                if (next != level && next != ClearLevel.None) {
                        service.hapticFeedback(view, HapticFeedbackConstants.CLOCK_TICK)
                }
                level = next
                state.isArmed = level == ClearLevel.Shallow
                if (change.changedToUpIgnoreConsumed()) released = true
        }
        when {
                isClearingHistory && level == ClearLevel.Deep -> {
                        service.hapticFeedback(view, HapticFeedbackConstants.GESTURE_END)
                        service.clearHistoryOnly()
                }
                level == ClearLevel.Shallow -> {
                        service.hapticFeedback(view, HapticFeedbackConstants.GESTURE_END)
                        service.clearBuffer()
                }
                level == ClearLevel.Deep -> {
                        service.hapticFeedback(view, HapticFeedbackConstants.GESTURE_END)
                        // 写历史、可下拉撤回；并把「再滑一次清历史」置为待命
                        service.clearInputField()
                        service.armClearHistory()
                        state.isClearing = true
                }
                else -> Unit
        }
}
