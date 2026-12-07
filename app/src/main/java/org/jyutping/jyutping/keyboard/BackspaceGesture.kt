package org.jyutping.jyutping.keyboard

import android.os.SystemClock
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.withTimeoutOrNull
import org.jyutping.jyutping.JyutpingInputMethodService
import org.jyutping.jyutping.feedback.SoundEffect
import kotlin.math.absoluteValue

/**
 * 退格键滑动档位。
 *
 * 左右滑动都以「离按下点的水平距离」判定，只认位移绝对值，与手指在键内还是键外无关，
 * 因此手滑出按键范围也不会中断操作。
 */
enum class BackspaceSwipeMode {
        /** 未达到任何档位：松手不执行操作（只当普通点击处理） */
        Idle,

        /** 左滑浅档：慢速逐字删除已上屏文字 */
        SlowDelete,

        /** 左滑深档：快速连续删除已上屏文字 */
        FastDelete,

        /** 右滑：撤销最近删掉的那一段文字（一次只还一段，没有「全部恢复」档） */
        Undo
}

/**
 * 退格键手势状态，供按键外观（按压态、拖拽态、上滑待命态、左右滑档位）使用。
 *
 * 只驱动按键本身的颜色与进度条，不产生任何文字提示。
 */
class BackspaceGestureState {

        /** 手指按在按键上 */
        var isPressing by mutableStateOf(false)
                internal set

        /** 手指已经离开按键原位并在滑动 */
        var isDragging by mutableStateOf(false)
                internal set

        /** 原地长按连续删除中 */
        var isLongPressing by mutableStateOf(false)
                internal set

        /** 已进入上滑档位：松手会清空输入框里的文字（可撤销） */
        var isArmed by mutableStateOf(false)
                internal set

        /** 已进入上滑档位，且输入框本来就是空的：松手会清空撤销历史（不可恢复） */
        var isClearing by mutableStateOf(false)
                internal set

        /** 当前左右滑档位 */
        var mode: BackspaceSwipeMode by mutableStateOf(BackspaceSwipeMode.Idle)
                internal set

        /** 当前滑动进度（0~1），用于键内进度条 */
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

/** 手势判定阶段 */
private enum class BackspacePhase {
        /** 未滑动就抬起：单击删除一个字符 */
        Tap,

        /** 累计位移超过触摸阈值：进入方向判定 */
        Moved,

        /** 原地按住超过长按时限且未滑动：连续删除 */
        LongPress
}

/**
 * 退格键手势，操作对象是**已经上屏的内容**（未上屏的拼音缓冲仍按老规则先退拼音）：
 *
 * 1. 单击（不滑动）→ 删除光标前一个字符（原有行为，未改动）；
 * 2. 原地长按不滑动 → 持续逐字删除；
 * 3. 向左滑动：
 *    - 超过 [slowDeleteThresholdDp] → 慢速逐字删除，每 [slowDeleteIntervalMillis] 删一个；
 *    - 继续滑到 [fastDeleteThresholdDp] → 快速连续删除，每 [fastDeleteIntervalMillis] 删一个；
 *    - 按住不动也会按当前档位的节奏继续删，抬手即停；
 * 4. 向右滑动并松手 → 撤销最近删掉的**一段**文字（一次一段，逐条往前）；
 * 5. 向上滑动 → 按拉动距离分两档：
 *    - 轻拉（≥16dp）：只退**预览区**（未上屏的拼音缓冲），每 120ms 退一格，
 *      松手即停，不会一次清光；
 *    - 重拉（≥48dp）松手：预览区整段直接清掉；预览区本来就空时 →
 *      清空光标前的已上屏文字（进撤销栈，右滑可还回一段）；输入框也空 →
 *      清空**全部撤销历史**（清回收站，不可恢复），这一层受设置项
 *      [JyutpingInputMethodService.isClearHistoryOnSecondSwipeEnabled] 控制；
 * 6. 上滑中途松手、滑回阈值下方再松手、下滑、未达到任何阈值 → 取消，不执行任何操作。
 *
 * 防误触设计：
 * - 任意方向位移超过系统触摸阈值即退出长按判定，慢速滑动不会被误判成连删；
 * - 长按一旦触发就忽略后续滑动；
 * - 水平/竖直方向按「谁大听谁的」锁定，斜着滑不会同时触发删除和清空；
 * - 上滑待命有回退降级（滑回阈值下方自动解除）。
 *
 * 阈值可通过设置项「滑動靈敏度」整体缩放，见 [JyutpingInputMethodService.backspaceSwipeSensitivity]。
 */
private const val slowDeleteThresholdDp: Float = 12f
private const val fastDeleteThresholdDp: Float = 48f

/** 右滑撤销：压到 8dp，几乎一动就触发，不必滑到屏幕边缘。 */
private const val undoThresholdDp: Float = 8f

/**
 * 上滑分两档，按拉动距离区分：
 * - 轻拉（≥ [lightUpThresholdDp]）：只删预览区（未上屏的拼音缓冲），
 *   按 [lightDeleteIntervalMillis] 的节奏一个字一个字退，不会一次清光；
 * - 重拉（≥ [heavyUpThresholdDp]）：预览区整段直接清掉；
 *   预览区本来就空时，继续按「已上屏文字 → 撤销历史」分层。
 */
private const val lightUpThresholdDp: Float = 16f
private const val heavyUpThresholdDp: Float = 48f

/** 轻拉时退预览区的节奏：按住不放也按这个间隔继续退。 */
private const val lightDeleteIntervalMillis: Long = 120L

private const val slowDeleteIntervalMillis: Long = 180L
private const val fastDeleteIntervalMillis: Long = 45L

fun Modifier.backspaceGesture(
        service: JyutpingInputMethodService,
        view: View,
        state: BackspaceGestureState
): Modifier = this.pointerInput(service) {
        val dragSlop: Float = viewConfiguration.touchSlop
        val longPressTimeoutMillis: Long = viewConfiguration.longPressTimeoutMillis

        awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                // 右滑用「相对按下点的绝对位置」算距离，这里先把起手 x 记下来
                val downX: Float = down.position.x
                state.reset()
                state.isPressing = true
                service.audioFeedback(SoundEffect.Delete)
                service.hapticFeedback(view, HapticFeedbackConstants.KEYBOARD_PRESS)

                // 灵敏度倍率：1.0 = 标准，越小越灵敏（阈值越低）
                val scale: Float = service.backspaceSwipeSensitivity.value.coerceIn(1, 3).let {
                        when (it) {
                                1 -> 0.7f
                                3 -> 1.4f
                                else -> 1f
                        }
                }
                val slowThreshold: Float = slowDeleteThresholdDp.dp.toPx() * scale
                val fastThreshold: Float = fastDeleteThresholdDp.dp.toPx() * scale
                val undoThreshold: Float = undoThresholdDp.dp.toPx() * scale
                // 右滑起手补偿：按在键的右半部（更贴屏幕边缘）时预付半个阈值，
                // 保证「从键内起手」就够得着撤销，不必真的滑到屏幕外去
                val keyWidth: Float = size.width.toFloat()
                val rightStartBonus: Float = if (keyWidth > 0f && downX > keyWidth * 0.5f) {
                        undoThreshold * 0.5f
                } else {
                        0f
                }
                val lightThreshold: Float = lightUpThresholdDp.dp.toPx() * scale
                val heavyThreshold: Float = heavyUpThresholdDp.dp.toPx() * scale

                var totalDx: Float = 0f
                var totalDy: Float = 0f

                // 阶段一：区分「单击」「滑动」「原地长按」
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
                                val delta = change.positionChange()
                                totalDx += delta.x
                                totalDy += delta.y
                                change.consume()
                                // 任意方向位移超过系统触摸阈值都说明是在滑动，不再算长按
                                if (totalDx.absoluteValue > dragSlop || totalDy.absoluteValue > dragSlop) {
                                        result = BackspacePhase.Moved
                                }
                        }
                        result
                } ?: BackspacePhase.LongPress

                when (phase) {
                        BackspacePhase.Tap -> service.backspace()
                        BackspacePhase.LongPress -> {
                                // 原地长按：立即删一个字，然后持续逐字删除，直到抬起
                                state.isLongPressing = true
                                service.hapticFeedback(view, HapticFeedbackConstants.LONG_PRESS)
                                service.deleteCommittedCharacter()
                                var isReleased: Boolean = false
                                while (isReleased.not()) {
                                        val upDuringInterval: Boolean? = withTimeoutOrNull(90L) {
                                                var isUp: Boolean = false
                                                while (isUp.not()) {
                                                        val event = awaitPointerEvent()
                                                        val change = event.changes.firstOrNull()
                                                        if (change == null) {
                                                                isUp = true
                                                                break
                                                        }
                                                        change.consume()
                                                        if (change.changedToUpIgnoreConsumed()) {
                                                                isUp = true
                                                        }
                                                }
                                                isUp
                                        }
                                        if (upDuringInterval == true) {
                                                isReleased = true
                                                break
                                        }
                                        service.audioFeedback(SoundEffect.Delete)
                                        service.hapticFeedback(view, HapticFeedbackConstants.VIRTUAL_KEY)
                                        service.deleteCommittedCharacter()
                                }
                        }
                        BackspacePhase.Moved -> {
                                state.isDragging = true
                                // 右滑优先锁水平：退格键在最右侧，手指向右拖时几乎一定会带一点向下，
                                // 若按「谁大听谁」判定就会被误判成竖直滑动、什么都不做——这是右滑时灵时不灵的主因。
                                // 竖直方向本身只有「上滑」有含义，向下滑动本来无功能，所以优先右滑不会抢走上滑。
                                val isRightSwipe: Boolean = totalDx > 0f &&
                                        totalDx >= dragSlop * 0.8f &&
                                        totalDx * 2f >= totalDy.absoluteValue
                                val isHorizontal: Boolean = isRightSwipe || totalDx.absoluteValue >= totalDy.absoluteValue
                                when {
                                        isHorizontal && totalDx < 0f -> {
                                                // ── 左滑：删除已上屏内容 ──
                                                var mode: BackspaceSwipeMode = BackspaceSwipeMode.Idle
                                                var lastDeleteAt: Long = 0L
                                                var isReleased: Boolean = false
                                                while (isReleased.not()) {
                                                        // 16ms 轮询：手指按住不动时没有事件，靠超时驱动「继续删」
                                                        val event = withTimeoutOrNull(16L) { awaitPointerEvent() }
                                                        if (event != null) {
                                                                val change = event.changes.firstOrNull()
                                                                if (change == null) {
                                                                        isReleased = true
                                                                        break
                                                                }
                                                                val delta = change.positionChange()
                                                                totalDx += delta.x
                                                                change.consume()
                                                                if (change.changedToUpIgnoreConsumed()) {
                                                                        isReleased = true
                                                                }
                                                        }
                                                        val leftDistance: Float = -totalDx
                                                        val nextMode: BackspaceSwipeMode = when {
                                                                leftDistance >= fastThreshold -> BackspaceSwipeMode.FastDelete
                                                                leftDistance >= slowThreshold -> BackspaceSwipeMode.SlowDelete
                                                                else -> BackspaceSwipeMode.Idle
                                                        }
                                                        if (nextMode != mode) {
                                                                mode = nextMode
                                                                state.mode = nextMode
                                                                if (nextMode != BackspaceSwipeMode.Idle) {
                                                                        service.hapticFeedback(view, HapticFeedbackConstants.CLOCK_TICK)
                                                                }
                                                        }
                                                        state.progress = (leftDistance / fastThreshold).coerceIn(0f, 1f)
                                                        if (mode != BackspaceSwipeMode.Idle) {
                                                                val interval: Long = if (mode == BackspaceSwipeMode.FastDelete) {
                                                                        fastDeleteIntervalMillis
                                                                } else {
                                                                        slowDeleteIntervalMillis
                                                                }
                                                                val now: Long = SystemClock.uptimeMillis()
                                                                if (now - lastDeleteAt >= interval) {
                                                                        if (service.deleteCommittedCharacter()) {
                                                                                service.audioFeedback(SoundEffect.Delete)
                                                                                service.hapticFeedback(view, HapticFeedbackConstants.VIRTUAL_KEY)
                                                                        }
                                                                        // 删不到东西（输入框已空）也要推进计时，避免每帧空转
                                                                        lastDeleteAt = now
                                                                }
                                                        }
                                                        if (isReleased) break
                                                }
                                        }
                                        isHorizontal -> {
                                                // ── 右滑：撤销最近一段删除 ──
                                                var mode: BackspaceSwipeMode = BackspaceSwipeMode.Idle
                                                var isReleased: Boolean = false
                                                while (isReleased.not()) {
                                                        // 加超时兜底：手指滑到屏幕右缘时，事件可能被系统返回手势接管，
                                                        // 这一帧之后再也收不到 up 事件。没有超时的话协程会一直挂在这里，
                                                        // 之后所有手势都被吃掉——表现为「越用越不灵，直到重开键盘」。
                                                        val event = withTimeoutOrNull(3000L) { awaitPointerEvent() }
                                                        if (event == null) {
                                                                isReleased = true
                                                                break
                                                        }
                                                        val change = event.changes.firstOrNull()
                                                        if (change == null) {
                                                                isReleased = true
                                                                break
                                                        }
                                                        // 用绝对位置而不是逐帧累加：手指短暂被系统手势接管时，
                                                        // 累加会丢掉那几帧，距离永远差一点，看起来就是「滑了没反应」。
                                                        // 再加起手补偿，保证判定以按键内部为起点，不用贴屏幕边缘。
                                                        totalDx = (change.position.x - downX + rightStartBonus).coerceAtLeast(0f)
                                                        change.consume()
                                                        val nextMode: BackspaceSwipeMode = if (totalDx >= undoThreshold) {
                                                                BackspaceSwipeMode.Undo
                                                        } else {
                                                                BackspaceSwipeMode.Idle
                                                        }
                                                        if (nextMode != mode) {
                                                                mode = nextMode
                                                                state.mode = nextMode
                                                                if (nextMode != BackspaceSwipeMode.Idle) {
                                                                        service.hapticFeedback(view, HapticFeedbackConstants.CLOCK_TICK)
                                                                }
                                                        }
                                                        state.progress = (totalDx / undoThreshold).coerceIn(0f, 1f)
                                                        if (change.changedToUpIgnoreConsumed()) {
                                                                isReleased = true
                                                        }
                                                }
                                                // 抬手结算：只有达到档位才执行
                                                if (mode == BackspaceSwipeMode.Undo && service.undoLastDeletion()) {
                                                        service.audioFeedback(SoundEffect.Delete)
                                                        service.hapticFeedback(view, HapticFeedbackConstants.GESTURE_END)
                                                }
                                        }
                                        else -> {
                                                // ── 竖直滑动：上滑按距离分「轻拉 / 重拉」两档 ──
                                                var isLight: Boolean = false
                                                var isHeavy: Boolean = false
                                                var isReleased: Boolean = false
                                                // 「中途松手取消」：只有收到抬手事件，并且抬手那一刻仍在上滑区内才执行
                                                var completedByRelease: Boolean = false
                                                var upwardOffsetAtRelease: Float = 0f
                                                var lastLightDeleteAt: Long = 0L
                                                // 这一次手势里是否已经退过预览区：
                                                // 退过就说明这一滑的「清预览」额度已经用掉了，
                                                // 抬手时不能再顺势把已上屏文字也一起清掉。
                                                var didLightDelete: Boolean = false
                                                while (isReleased.not()) {
                                                        // 与右滑同样的超时兜底，防止事件被系统吞掉后协程卡死
                                                        val event = withTimeoutOrNull(3000L) { awaitPointerEvent() }
                                                        if (event == null) {
                                                                isReleased = true
                                                                break
                                                        }
                                                        val change = event.changes.firstOrNull()
                                                        if (change == null) {
                                                                isReleased = true
                                                                break
                                                        }
                                                        val delta = change.positionChange()
                                                        totalDy += delta.y
                                                        totalDx += delta.x
                                                        change.consume()
                                                        val upwardOffset: Float = -totalDy
                                                        when {
                                                                upwardOffset >= heavyThreshold -> {
                                                                        // 重拉：抬手结算，预览区整段清
                                                                        if (isHeavy.not()) {
                                                                                isHeavy = true
                                                                                isLight = false
                                                                                // 有内容 = 会清点东西（可撤销/可重打）；没内容 = 会清撤销历史（不可恢复）
                                                                                val hasContent: Boolean = service.hasInputContent()
                                                                                state.isArmed = hasContent
                                                                                state.isClearing = hasContent.not()
                                                                                service.hapticFeedback(view, HapticFeedbackConstants.LONG_PRESS)
                                                                        }
                                                                }
                                                                upwardOffset >= lightThreshold -> {
                                                                        // 轻拉：只退预览区，一格一格慢慢退
                                                                        if (isHeavy) {
                                                                                isHeavy = false
                                                                                state.isArmed = false
                                                                                state.isClearing = false
                                                                        }
                                                                        if (isLight.not()) {
                                                                                isLight = true
                                                                                service.hapticFeedback(view, HapticFeedbackConstants.CLOCK_TICK)
                                                                                lastLightDeleteAt = 0L
                                                                        }
                                                                        if (service.isBuffering.value) {
                                                                                val now: Long = SystemClock.uptimeMillis()
                                                                                if (now - lastLightDeleteAt >= lightDeleteIntervalMillis) {
                                                                                        // backspace() 在缓冲区分支里就是退一格拼音，
                                                                                        // 不会碰已经上屏的文字
                                                                                        service.backspace()
                                                                                        didLightDelete = true
                                                                                        service.audioFeedback(SoundEffect.Delete)
                                                                                        service.hapticFeedback(view, HapticFeedbackConstants.VIRTUAL_KEY)
                                                                                        lastLightDeleteAt = now
                                                                                }
                                                                        }
                                                                }
                                                                else -> {
                                                                        if (isLight || isHeavy) {
                                                                                isLight = false
                                                                                isHeavy = false
                                                                                state.isArmed = false
                                                                                state.isClearing = false
                                                                        }
                                                                }
                                                        }
                                                        if (change.changedToUpIgnoreConsumed()) {
                                                                completedByRelease = true
                                                                upwardOffsetAtRelease = upwardOffset
                                                                isReleased = true
                                                                break
                                                        }
                                                }
                                                if (completedByRelease && upwardOffsetAtRelease >= heavyThreshold * 0.6f) {
                                                        service.audioFeedback(SoundEffect.Delete)
                                                        service.hapticFeedback(view, HapticFeedbackConstants.GESTURE_END)
                                                        when {
                                                                service.isBuffering.value || didLightDelete -> {
                                                                        // 重拉第一层：预览区整段清掉（轻拉已经退光的也算这一层）
                                                                        service.clearBuffer()
                                                                }
                                                                service.hasInputContent() -> {
                                                                        // 预览区已空、光标前还有已上屏文字 → 清屏，整段写进撤销栈
                                                                        service.clearInputField()
                                                                }
                                                                service.isClearHistoryOnSecondSwipeEnabled.value -> {
                                                                        // 输入框也空了 → 再上滑才清撤销历史（不可恢复）
                                                                        service.clearUndoStack()
                                                                }
                                                        }
                                                }
                                        }
                                }
                        }
                }
                // 一次手势结束 = 一个段落边界：之后删掉的文字另起一段，
                // 右滑一次只还回这一段，不会跨段把更早的内容一起拉回来。
                service.endDeletionSegment()
                state.reset()
        }
}
