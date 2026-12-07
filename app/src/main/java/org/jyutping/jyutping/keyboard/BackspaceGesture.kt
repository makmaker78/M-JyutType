package org.jyutping.jyutping.keyboard

import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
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
import org.jyutping.jyutping.SwipeHint
import org.jyutping.jyutping.feedback.SoundEffect
import kotlin.math.absoluteValue

/**
 * 退格键旧版滑动的档位枚举。
 *
 * 现行手势已经废除横向滑动，这些档位不再有任何路径会被设置，恒为 [Idle]。
 * 保留定义只是因为 [BackspaceSwipeOverlay] 与按键外观还在引用它。
 */
enum class BackspaceSwipeMode {
        Idle,
        SlowDelete,
        FastDelete,
        Undo,
        RestoreAll
}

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

        /** 旧版待命态，恒为 false，保留给外观代码 */
        var isArmed by mutableStateOf(false)
                internal set

        /** 深滑清屏后、可再次上滑清历史的待命态（外观染红提示） */
        var isClearing by mutableStateOf(false)
                internal set

        /** 旧版滑动档位，恒为 Idle */
        var mode: BackspaceSwipeMode by mutableStateOf(BackspaceSwipeMode.Idle)
                internal set

        /** 旧版滑动进度，恒为 0 */
        var progress by mutableFloatStateOf(0f)
                internal set

        internal fun reset() {
                isPressing = false
                isDragging = false
                isLongPressing = false
                isArmed = false
                mode = BackspaceSwipeMode.Idle
                progress = 0f
        }
}

@Composable
fun rememberBackspaceGestureState(): BackspaceGestureState = remember { BackspaceGestureState() }

/** 判定为「竖直滑动」时，竖直分量必须明显大于横向分量。 */
private const val VERTICAL_DOMINANCE: Float = 1.2f

/** 判定为滑动的最小位移（超过系统 touchSlop 后再叠这个值，避免轻微手抖触发）。 */
private const val SLOP_EXTRA_DP: Float = 4f

/** 上滑档位（红色删除类）：浅档清预编辑，深档清光标前已上屏文字。 */
private const val CLEAR_SHALLOW_DP: Float = 12f
private const val CLEAR_DEEP_DP: Float = 48f

/** 下拉档位（绿色撤回类）：浅档一步，深档批量。 */
private const val UNDO_SHALLOW_DP: Float = 12f
private const val UNDO_DEEP_DP: Float = 48f

/** 手势事件等待上限，避免异常情况下协程悬挂。 */
private const val GESTURE_TIMEOUT_MILLIS: Long = 3000L
private const val longPressRepeatIntervalMillis: Long = 90L

private enum class BackspaceLevel { None, Shallow, Deep }

private enum class SwipeDir { Up, Down }

/**
 * 退格键（叉）手势 —— 全部清空 / 撤回动作都集中在这一颗键上。
 *
 * # 单击 / 长按
 * - 单击：删一个字符
 * - 原地长按：每 90ms 连续删除一个字符，直到抬手
 *
 * # 上滑（红色删除类，浮标跟手，抬手才执行）
 * - 浅滑（≥12dp）：清掉尚未上屏的预选 / 拼音缓冲，已上屏文字不动
 * - 深滑（≥48dp）：清掉光标前已上屏文字，**写进历史、可下拉撤回**
 * - 深滑执行后进入待命：**再单独上滑一次**（同为深滑）→ 清空历史，
 *   此后那些删除无法再被撤回（浮标提示"清空历史"，红色）
 *
 * # 下拉（绿色撤回类，浮标跟手，抬手才执行）
 * - 浅拉（≥12dp）：撤回一步
 * - 深拉（≥48dp）：批量撤回
 *
 * # 关键实现约束
 * 1. 所有位移一律用 `positionChangeIgnoreConsumed()`：第一阶段已 `change.consume()`，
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
        val undoShallowPx: Float = UNDO_SHALLOW_DP.dp.toPx()
        val undoDeepPx: Float = UNDO_DEEP_DP.dp.toPx()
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
                // 超时未抬手且未滑动 → 长按连删；抬手未滑动 → 单击删除；
                // 先滑动 → 按竖直分量占优判为「上滑」或「下拉」，并进入各自的浮标循环。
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
                                        val isVertical: Boolean =
                                                totalDy.absoluteValue >= totalDx.absoluteValue * VERTICAL_DOMINANCE
                                        result = if (isVertical) {
                                                if (totalDy < 0f) SwipeDecision.Swipe(SwipeDir.Up, totalDy)
                                                else SwipeDecision.Swipe(SwipeDir.Down, totalDy)
                                        } else {
                                                // 横向滑动：取消，什么都不做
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
                                        SwipeDir.Up -> runUpSwipe(
                                                service, view, down.id, decision.initialDy,
                                                clearShallowPx, clearDeepPx, state
                                        )
                                        SwipeDir.Down -> runDownSwipe(
                                                service, view, down.id, decision.initialDy,
                                                undoShallowPx, undoDeepPx
                                        )
                                }
                                service.resumeKeyInput()
                                state.isDragging = false
                        }
                }
        }
}

private sealed class SwipeDecision {
        object Tap : SwipeDecision()
        object Cancel : SwipeDecision()
        object LongPress : SwipeDecision()
        data class Swipe(val dir: SwipeDir, val initialDy: Float) : SwipeDecision()
}

/**
 * 上滑后半段（红色）。
 *
 * 若进入时 [JyutpingInputMethodService.isClearHistoryArmed] 为真，说明上一步深滑已清屏并进入待命，
 * 这一次上滑（浅档即可）执行「清空历史」；否则按浅 / 深档执行清预编辑 / 清屏。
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
        var level: BackspaceLevel = BackspaceLevel.None
        var released: Boolean = false
        while (released.not()) {
                val event = withTimeoutOrNull(GESTURE_TIMEOUT_MILLIS) { awaitPointerEvent() } ?: break
                val change = event.changes.firstOrNull { it.id == downId } ?: break
                totalDy += change.positionChangeIgnoreConsumed().y
                change.consume()
                service.suppressKeyInput()
                val distance: Float = -totalDy
                val next: BackspaceLevel = when {
                        isClearingHistory && distance >= shallowPx -> BackspaceLevel.Deep
                        isClearingHistory.not() && distance >= deepPx -> BackspaceLevel.Deep
                        isClearingHistory.not() && distance >= shallowPx -> BackspaceLevel.Shallow
                        else -> BackspaceLevel.None
                }
                if (next != level && next != BackspaceLevel.None) {
                        service.hapticFeedback(view, HapticFeedbackConstants.CLOCK_TICK)
                }
                level = next
                service.swipeHint.value = when {
                        isClearingHistory && level == BackspaceLevel.Deep -> SwipeHint(
                                text = "松手清空历史（删除不可恢复）", destructive = true,
                                x = change.position.x, y = change.position.y
                        )
                        level == BackspaceLevel.Deep -> SwipeHint(
                                text = "松手清空光标前文字", destructive = true,
                                x = change.position.x, y = change.position.y
                        )
                        level == BackspaceLevel.Shallow -> SwipeHint(
                                text = "松手清空拼音", destructive = true,
                                x = change.position.x, y = change.position.y
                        )
                        else -> null
                }
                if (change.changedToUpIgnoreConsumed()) released = true
        }
        when {
                isClearingHistory && level == BackspaceLevel.Deep -> {
                        service.hapticFeedback(view, HapticFeedbackConstants.GESTURE_END)
                        service.clearHistoryOnly()
                }
                level == BackspaceLevel.Shallow -> {
                        service.hapticFeedback(view, HapticFeedbackConstants.GESTURE_END)
                        service.clearBuffer()
                        service.showTransientHint(text = "已清空拼音", destructive = true, durationMillis = 700L)
                }
                level == BackspaceLevel.Deep -> {
                        service.hapticFeedback(view, HapticFeedbackConstants.GESTURE_END)
                        // 写历史、可撤回；并把「再滑一次清历史」置为待命
                        service.clearInputField()
                        service.armClearHistory()
                        state.isClearing = true
                        service.showTransientHint(text = "已清空，再次上滑可清空历史", destructive = true, durationMillis = 1200L)
                }
                else -> service.swipeHint.value = null
        }
}

/**
 * 下拉后半段（绿色撤回）：浅档撤一步、深档批量撤回，抬手才执行。
 */
private suspend fun androidx.compose.ui.input.pointer.AwaitPointerEventScope.runDownSwipe(
        service: JyutpingInputMethodService,
        view: View,
        downId: androidx.compose.ui.input.pointer.PointerId,
        initialDy: Float,
        shallowPx: Float,
        deepPx: Float
) {
        var totalDy: Float = initialDy
        var level: BackspaceLevel = BackspaceLevel.None
        var released: Boolean = false
        while (released.not()) {
                val event = withTimeoutOrNull(GESTURE_TIMEOUT_MILLIS) { awaitPointerEvent() } ?: break
                val change = event.changes.firstOrNull { it.id == downId } ?: break
                totalDy += change.positionChangeIgnoreConsumed().y
                change.consume()
                val next: BackspaceLevel = when {
                        totalDy >= deepPx -> BackspaceLevel.Deep
                        totalDy >= shallowPx -> BackspaceLevel.Shallow
                        else -> BackspaceLevel.None
                }
                if (next != level && next != BackspaceLevel.None) {
                        service.hapticFeedback(view, HapticFeedbackConstants.CLOCK_TICK)
                }
                level = next
                service.swipeHint.value = if (level == BackspaceLevel.None) {
                        null
                } else {
                        SwipeHint(
                                text = if (level == BackspaceLevel.Deep) "松手批量撤回" else "松手撤回一步",
                                destructive = false,
                                x = change.position.x, y = change.position.y
                        )
                }
                if (change.changedToUpIgnoreConsumed()) released = true
        }
        when (level) {
                BackspaceLevel.Shallow -> {
                        service.hapticFeedback(view, HapticFeedbackConstants.GESTURE_END)
                        service.undoLastStep()
                }
                BackspaceLevel.Deep -> {
                        service.hapticFeedback(view, HapticFeedbackConstants.GESTURE_END)
                        service.undoAllSteps()
                }
                BackspaceLevel.None -> service.swipeHint.value = null
        }
}
