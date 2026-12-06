package org.jyutping.jyutping.ninekey

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.withTimeoutOrNull
import org.jyutping.jyutping.JyutpingInputMethodService
import org.jyutping.jyutping.feedback.SoundEffect
import org.jyutping.jyutping.models.KeypadCombo
import org.jyutping.jyutping.presets.PresetConstant
import org.jyutping.jyutping.utilities.ToolBox

/**
 * 長按判定時長（毫秒）。
 *
 * 取 180ms：明顯短於系統常用的 500ms，
 * 用戶「按住想選聲調」的意圖能很快被識別，又不至於誤傷正常點擊速度。
 */
private const val ToneLongPressMillis: Long = 180L

/**
 * 等待指針事件的兜底時長。
 *
 * 手指滑到螢幕邊緣時事件可能被系統手勢接管，從此再也收不到 up 事件；
 * 沒有這層超時，協程會永遠掛在等待裡，之後所有按鍵都失靈。
 */
private const val PointerDrainTimeoutMillis: Long = 3000L

/** 手勢階段。 */
private enum class ToneKeyPhase {
        /** 在長按門檻內抬起：短按。 */
        Released,

        /** 按住超過門檻：長按。 */
        LongPress,

        /** 手指在鍵上滑動：不觸發任何操作。 */
        Dragged
}

/**
 * 九宮格字母輸入鍵。
 *
 * 短按：正常輸出該鍵的字母組合（走 [JyutpingInputMethodService.nineKeyHandle]）。
 * 長按（≥ [ToneLongPressMillis]，僅「長按彈聲調」模式）：浮出聲調選擇面板。
 *
 * ## 手勢狀態機（2026-12-06 重寫）
 *
 * 上一版把「等待長按」和「等待抬手」寫成兩段獨立的事件循環，
 * 第一段在 `awaitPointerEvent()` 裡**已經把 up 事件消費掉**並返回 false，
 * 第二段又去等一次 up——up 事件不會重播，於是協程永久掛起，
 * `awaitEachGesture` 的 block 永不返回，`isPressing` 卡在 true，
 * 表現就是「按鍵按下去彈不回來，要再按一下才能繼續打下一個字」。
 *
 * 現在改成**單一事件循環，每個事件只消費一次**：
 * 1. 一個循環裡同時判定「抬起 / 長按 / 滑動」，up 事件只會被讀到一次；
 * 2. 長按成立後仍要把抬手事件收乾淨（[drainPointerUp]），block 才會正常返回；
 * 3. `isPressing` 放在 `finally` 裡復位，任何路徑（短按 / 長按 / 滑動 / 取消）都不會卡住。
 *
 * ## 兩種模式下的輸入時機
 *
 * - **聲調欄模式（模式 2）或功能關閉**：完全沿用原版的 `detectTapGestures`，
 *   按下即輸入，行為與原版一字不差（零回歸風險）。
 * - **長按彈聲調模式（模式 1）**：字母在**抬手時**才寫入緩衝。
 *   這樣長按就不會殘留一個多餘的字母（短按正常輸出字母；長按彈聲調），
 *   按鍵的按壓態視覺仍然在按下時就出現，手感不變。
 */
@Composable
fun NineKeyInputKey(
        key: KeypadCombo,
        modifier: Modifier,
        onToneLongPress: (Offset) -> Unit = {}
) {
        val view = LocalView.current
        val context = LocalContext.current as JyutpingInputMethodService
        val isDarkMode by context.isDarkMode.collectAsState()
        val isHighContrastPreferred by context.isHighContrastPreferred.collectAsState()
        val toneShortcutEnabled by context.toneShortcutEnabled.collectAsState()
        val toneShortcutMode by context.toneShortcutMode.collectAsState()
        var isPressing by remember { mutableStateOf(false) }
        // 按鍵中心在整個 IME 視窗中的座標，供長按面板定位用。
        var keyCenterInRoot by remember { mutableStateOf(Offset.Zero) }
        // pointerInput 的協程不會因重組而重啟，用 rememberUpdatedState 保證取到的是當前座標。
        val liveKeyCenter by rememberUpdatedState(keyCenterInRoot)
        val keyShape = RoundedCornerShape(PresetConstant.largeKeyCornerRadius.dp)
        val longPressEnabled: Boolean = toneShortcutEnabled && toneShortcutMode == 1
        Box(
                modifier = modifier
                        .onGloballyPositioned { coordinates ->
                                keyCenterInRoot = coordinates.positionInRoot() + Offset(
                                        coordinates.size.width / 2f,
                                        coordinates.size.height / 2f
                                )
                        }
                        .pointerInput(key, longPressEnabled) {
                                if (longPressEnabled.not()) {
                                        // ── 模式 2 / 功能關閉：原版邏輯，按下即輸入 ──
                                        detectTapGestures(
                                                onPress = {
                                                        isPressing = true
                                                        context.audioFeedback(SoundEffect.Input)
                                                        context.hapticFeedback(view, android.view.HapticFeedbackConstants.KEYBOARD_TAP)
                                                        context.nineKeyHandle(key)
                                                        try {
                                                                tryAwaitRelease()
                                                        } finally {
                                                                isPressing = false
                                                        }
                                                }
                                        )
                                } else {
                                        // ── 模式 1：長按彈聲調面板 ──
                                        val dragSlop: Float = viewConfiguration.touchSlop
                                        awaitEachGesture {
                                                val down = awaitFirstDown(requireUnconsumed = false)
                                                down.consume()
                                                isPressing = true
                                                context.audioFeedback(SoundEffect.Input)
                                                context.hapticFeedback(view, android.view.HapticFeedbackConstants.KEYBOARD_TAP)
                                                try {
                                                        val phase: ToneKeyPhase = withTimeoutOrNull(ToneLongPressMillis) {
                                                                var result: ToneKeyPhase? = null
                                                                while (result == null) {
                                                                        val event = awaitPointerEvent()
                                                                        val change = event.changes.firstOrNull { it.id == down.id }
                                                                        if (change == null) {
                                                                                result = ToneKeyPhase.Released
                                                                                break
                                                                        }
                                                                        if (change.changedToUpIgnoreConsumed()) {
                                                                                result = ToneKeyPhase.Released
                                                                                break
                                                                        }
                                                                        val dx: Float = change.position.x - down.position.x
                                                                        val dy: Float = change.position.y - down.position.y
                                                                        if ((dx * dx + dy * dy) > dragSlop * dragSlop) {
                                                                                result = ToneKeyPhase.Dragged
                                                                                break
                                                                        }
                                                                }
                                                                result
                                                        } ?: ToneKeyPhase.LongPress
                                                        when (phase) {
                                                                ToneKeyPhase.Released -> {
                                                                        // 短按：抬手時才寫入字母，長按時就不會殘留多餘字母。
                                                                        context.nineKeyHandle(key)
                                                                }
                                                                ToneKeyPhase.LongPress -> {
                                                                        isPressing = false
                                                                        context.audioFeedback(SoundEffect.Click)
                                                                        context.hapticFeedback(view, android.view.HapticFeedbackConstants.LONG_PRESS)
                                                                        onToneLongPress(liveKeyCenter)
                                                                        // 長按成立後仍要收乾淨抬手事件，否則 block 不會返回。
                                                                        drainPointerUp(down.id)
                                                                }
                                                                ToneKeyPhase.Dragged -> {
                                                                        // 手指在鍵上滑過：不做任何操作，但必須把事件收乾淨。
                                                                        drainPointerUp(down.id)
                                                                }
                                                        }
                                                } finally {
                                                        isPressing = false
                                                }
                                        }
                                }
                        }
                        .fillMaxSize()
                        .padding(if (isPressing) 1.dp else 3.dp)
                        .border(
                                width = 1.dp,
                                color = ToolBox.keyBorderColor(isDarkMode, isHighContrastPreferred),
                                shape = keyShape
                        )
                        .background(
                                color = ToolBox.inputKeyBackColor(isDarkMode, isHighContrastPreferred, shouldPreviewKey = false, isPressing = isPressing),
                                shape = keyShape
                        ),
                contentAlignment = Alignment.Center
        ) {
                Text(
                        text = key.text,
                        color = if (isDarkMode) Color.White else Color.Black,
                        fontSize = 16.sp,
                )
        }
}

/**
 * 把指定手指的事件收乾淨，直到它抬起為止。
 *
 * 必須保證：返回時該手指已經抬起，否則 `awaitEachGesture` 的 block 帶著「手指仍按下」
 * 的狀態返回，之後的 `awaitFirstDown` 會拿到同一根手指，按鍵就「卡住」了。
 *
 * 用 [withTimeoutOrNull] 兜底：事件被系統手勢接管後可能永遠收不到 up，
 * 那就當作已結束，保證協程不會掛死。
 */
private suspend fun androidx.compose.ui.input.pointer.AwaitPointerEventScope.drainPointerUp(pointerId: PointerId) {
        while (true) {
                val event = withTimeoutOrNull(PointerDrainTimeoutMillis) { awaitPointerEvent() } ?: return
                val change = event.changes.firstOrNull { it.id == pointerId } ?: return
                change.consume()
                if (change.changedToUpIgnoreConsumed()) return
        }
}
