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
 * 现行手势已经废除左右滑与上滑，这些档位不再有任何路径会被设置，
 * 恒为 [Idle]。保留定义只是因为 [BackspaceSwipeBanner] 与按键外观还在引用它，
 * 而它们只在档位非 [Idle] 时才绘制，于是自然全部静默。
 */
enum class BackspaceSwipeMode {
        Idle,
        SlowDelete,
        FastDelete,
        Undo,
        RestoreAll
}

/**
 * 退格键手势状态，仅供按键外观读取（按压态 / 长按态）。
 *
 * 滑动相关的字段保留但恒为默认值，避免删除字段时牵动三个按键组件的绘制代码。
 */
class BackspaceGestureState {

        /** 手指按在按键上 */
        var isPressing by mutableStateOf(false)
                internal set

        /** 手指已经离开按键原位（现行手势只用于"已取消"的视觉反馈） */
        var isDragging by mutableStateOf(false)
                internal set

        /** 原地长按连续删除中 */
        var isLongPressing by mutableStateOf(false)
                internal set

        /** 旧版短上滑待命态，已废弃，恒为 false */
        var isArmed by mutableStateOf(false)
                internal set

        /** 旧版长上滑清屏态，已废弃，恒为 false */
        var isClearing by mutableStateOf(false)
                internal set

        /** 旧版左右滑档位，已废弃，恒为 Idle */
        var mode: BackspaceSwipeMode by mutableStateOf(BackspaceSwipeMode.Idle)
                internal set

        /** 旧版滑动进度，已废弃，恒为 0 */
        var progress by mutableFloatStateOf(0f)
                internal set

        internal fun reset() {
                isPressing = false
                isDragging = false
                isLongPressing = false
                isArmed = false
                isClearing = false
                mode = BackspaceSwipeMode.Idle
                progress = 0f
        }
}

@Composable
fun rememberBackspaceGestureState(): BackspaceGestureState = remember { BackspaceGestureState() }

/** 手势判定结果 */
private enum class BackspacePhase {

        /** 未滑动就抬起：删除一个字符 */
        Tap,

        /** 位移超过触摸阈值：取消，什么都不做 */
        Cancelled,

        /** 原地按住超过长按时限且未滑动：连续删除 */
        LongPress
}

private const val longPressRepeatIntervalMillis: Long = 90L

/** 下拉撤回的档位阈值（与键盘区上滑同一套数值）。 */
private const val UNDO_SHALLOW_DP: Float = 12f
private const val UNDO_DEEP_DP: Float = 48f
private const val UNDO_TIMEOUT_MILLIS: Long = 3000L

/** 判定为「下拉」时竖直分量必须明显大于横向分量。 */
private const val VERTICAL_DOMINANCE: Float = 1.2f

/**
 * 退格键手势（现行规则）。
 *
 * - 單擊：刪除一個字元
 * - 原地長按：每 90ms 連續刪除一個字元，直到抬手
 * - **向下拉**：淺檔撤回一步，深檔批量撤回（綠色浮標，抬手才執行）
 * - 其餘方向的滑動：直接取消，不執行任何操作
 *
 * 刪字本身的撤銷由 [JyutpingInputMethodService.backspace] /
 * [JyutpingInputMethodService.deleteCommittedCharacter] 內部記錄；
 * 清空由鍵盤區上滑承擔，撤回由本鍵下拉與工具欄撤回鍵承擔。
 *
 * 注意：位移一律用 `positionChangeIgnoreConsumed()`。本手勢在第一階段就已經
 * `change.consume()` 過，後續若用 `positionChange()` 只會讀到 0。
 */
fun Modifier.backspaceGesture(
        service: JyutpingInputMethodService,
        view: View,
        state: BackspaceGestureState
): Modifier = this.pointerInput(service) {
        val touchSlop: Float = viewConfiguration.touchSlop
        val longPressTimeoutMillis: Long = viewConfiguration.longPressTimeoutMillis
        val undoShallowPx: Float = UNDO_SHALLOW_DP.dp.toPx()
        val undoDeepPx: Float = UNDO_DEEP_DP.dp.toPx()

        awaitEachGesture {
                awaitFirstDown(requireUnconsumed = false)
                state.reset()
                state.isPressing = true
                service.audioFeedback(SoundEffect.Delete)
                service.hapticFeedback(view, HapticFeedbackConstants.KEYBOARD_PRESS)

                var totalDx: Float = 0f
                var totalDy: Float = 0f

                // 階段一：在長按時限內分辨「單擊」還是「滑動」。
                // 超時未抬起且未滑動 → 長按。
                val phase: BackspacePhase = withTimeoutOrNull(longPressTimeoutMillis) {
                        var result: BackspacePhase? = null
                        while (result == null) {
                                val event = awaitPointerEvent()
                                val change = event.changes.firstOrNull()
                                if (change == null) {
                                        result = BackspacePhase.Tap
                                        break
                                }
                                if (change.changedToUpIgnoreConsumed()) {
                                        result = BackspacePhase.Tap
                                        break
                                }
                                val delta = change.positionChangeIgnoreConsumed()
                                totalDx += delta.x
                                totalDy += delta.y
                                change.consume()
                                // 任意方向位移超過系統觸摸閾值，一律視為滑動
                                if (totalDx.absoluteValue > touchSlop || totalDy.absoluteValue > touchSlop) {
                                        result = BackspacePhase.Cancelled
                                }
                        }
                        result
                } ?: BackspacePhase.LongPress

                when (phase) {
                        BackspacePhase.Tap -> {
                                state.isPressing = false
                                service.backspace()
                        }
                        BackspacePhase.Cancelled -> {
                                state.isPressing = false
                                state.isDragging = true
                                val isDownward: Boolean = totalDy > 0f &&
                                        totalDy.absoluteValue >= totalDx.absoluteValue * VERTICAL_DOMINANCE
                                if (isDownward) {
                                        runUndoDownSwipe(
                                                service = service,
                                                view = view,
                                                downId = null,
                                                initialDy = totalDy,
                                                shallowPx = undoShallowPx,
                                                deepPx = undoDeepPx
                                        )
                                } else {
                                        // 其餘方向的滑動：不刪字、不清屏、不撤回，等手指抬起後結束。
                                        waitForUpOrCancellation()
                                }
                                state.isDragging = false
                        }
                        BackspacePhase.LongPress -> {
                                state.isLongPressing = true
                                service.hapticFeedback(view, HapticFeedbackConstants.LONG_PRESS)
                                // 先立即刪一個，讓手感與單擊一致；之後每 90ms 一個
                                service.deleteCommittedCharacter()
                                var isFinished: Boolean = false
                                while (isFinished.not()) {
                                        // 借 withTimeoutOrNull 驅動節拍：按住不動時沒有事件，
                                        // 靠超時繼續刪；有事件則判斷是否抬手或滑動。
                                        val outcome: Pair<Boolean, Boolean>? = withTimeoutOrNull(longPressRepeatIntervalMillis) {
                                                var isUp: Boolean = false
                                                var isMoved: Boolean = false
                                                while (isUp.not() && isMoved.not()) {
                                                        val event = awaitPointerEvent()
                                                        val change = event.changes.firstOrNull()
                                                        if (change == null) {
                                                                isUp = true
                                                                break
                                                        }
                                                        val delta = change.positionChangeIgnoreConsumed()
                                                        if (delta.getDistance() > touchSlop) {
                                                                isMoved = true
                                                        }
                                                        change.consume()
                                                        if (change.changedToUpIgnoreConsumed()) {
                                                                isUp = true
                                                        }
                                                }
                                                isUp to isMoved
                                        }
                                        if (outcome == null) {
                                                // 一個節拍內沒有任何事件：繼續連刪
                                                service.audioFeedback(SoundEffect.Delete)
                                                service.hapticFeedback(view, HapticFeedbackConstants.VIRTUAL_KEY)
                                                service.deleteCommittedCharacter()
                                                continue
                                        }
                                        val isUp: Boolean = outcome.first
                                        val isMoved: Boolean = outcome.second
                                        // 長按過程中一旦滑動立即停止，不再繼續刪
                                        if (isUp || isMoved) {
                                                isFinished = true
                                        }
                                }
                                state.isLongPressing = false
                                state.isPressing = false
                        }
                }
        }
}

/**
 * 退格键「向下拉」的后半段：浅档撤一步、深档批量撤回，绿色浮标，抬手才执行。
 *
 * 必须在 [AwaitPointerEventScope] 内调用。位移用 `positionChangeIgnoreConsumed()`：
 * 第一阶段已经 `change.consume()` 过，普通 `positionChange()` 只会返回 0。
 */
private suspend fun androidx.compose.ui.input.pointer.AwaitPointerEventScope.runUndoDownSwipe(
        service: JyutpingInputMethodService,
        view: View,
        downId: androidx.compose.ui.input.pointer.PointerId?,
        initialDy: Float,
        shallowPx: Float,
        deepPx: Float
) {
        var totalDy: Float = initialDy
        var isDeep: Boolean = totalDy >= deepPx
        var isShallow: Boolean = totalDy >= shallowPx
        var released: Boolean = false
        while (released.not()) {
                val event = withTimeoutOrNull(UNDO_TIMEOUT_MILLIS) { awaitPointerEvent() } ?: break
                val change = event.changes.firstOrNull { downId == null || it.id == downId } ?: break
                totalDy += change.positionChangeIgnoreConsumed().y
                change.consume()
                val nextDeep: Boolean = totalDy >= deepPx
                val nextShallow: Boolean = totalDy >= shallowPx
                if ((nextDeep && isDeep.not()) || (nextShallow && isShallow.not())) {
                        service.hapticFeedback(view, HapticFeedbackConstants.CLOCK_TICK)
                }
                isDeep = nextDeep
                isShallow = nextShallow
                service.swipeHint.value = when {
                        isDeep -> SwipeHint(text = "松手批量撤回", destructive = false, x = change.position.x, y = change.position.y)
                        isShallow -> SwipeHint(text = "松手撤回一步", destructive = false, x = change.position.x, y = change.position.y)
                        else -> null
                }
                if (change.changedToUpIgnoreConsumed()) released = true
        }
        when {
                isDeep -> {
                        service.hapticFeedback(view, HapticFeedbackConstants.GESTURE_END)
                        service.undoAllSteps()
                }
                isShallow -> {
                        service.hapticFeedback(view, HapticFeedbackConstants.GESTURE_END)
                        service.undoLastStep()
                }
                else -> service.swipeHint.value = null
        }
}
