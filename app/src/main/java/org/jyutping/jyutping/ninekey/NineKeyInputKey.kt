package org.jyutping.jyutping.ninekey

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.pointerInput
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

/** 判定「已滑動」的位移平方閾值（36dp 的平方）。 */
private const val DragSlopSquared: Float = 36f * 36f

/** 等待下一次指針事件的輪詢時長。 */
private const val PointerPollMillis: Long = 16L

/**
 * 九宮格字母輸入鍵。
 *
 * 短按：正常輸出該鍵的字母組合（走 [JyutpingInputMethodService.nineKeyHandle]）。
 * 長按（≥ [ToneLongPressMillis]）：浮出聲調選擇面板，點數字綁定當前音節聲調。
 *
 * 手勢實作注意：
 * 1. 用 [awaitEachGesture] 自己控狀態機，**先判斷長按是否成立再決定要不要補發短按**。
 *    長按成立後抬手不再補發字母，避免「彈了聲調面板又多打一個字母」。
 * 2. 等待長按期間若手指移動超出閾值，判定為滑動，放棄長按。
 * 3. 聲調面板用 `Popup` + `BottomCenter` 錨定，浮在按鍵正上方；
 *    候選詞區在鍵盤整體上方，不會被遮住。
 * 4. **面板不會因手指抬起而消失**——抬起只是結束「長按」這一步，
 *    使用者接著點數字選聲調。若面板跟著抬手一起關閉，就沒法點了。
 *    面板改由點擊數字、點擊面板外、或再次按同一個鍵來關閉。
 */
@Composable
fun NineKeyInputKey(key: KeypadCombo, modifier: Modifier) {
        val view = LocalView.current
        val context = LocalContext.current as JyutpingInputMethodService
        val isDarkMode by context.isDarkMode.collectAsState()
        val isHighContrastPreferred by context.isHighContrastPreferred.collectAsState()
        val toneShortcutEnabled by context.toneShortcutEnabled.collectAsState()
        val toneShortcutMode by context.toneShortcutMode.collectAsState()
        val boundTone by context.boundTone.collectAsState()
        var isPressing by remember { mutableStateOf(false) }
        var showTonePanel by remember { mutableStateOf(false) }
        val keyShape = RoundedCornerShape(PresetConstant.largeKeyCornerRadius.dp)
        val longPressEnabled: Boolean = toneShortcutEnabled && toneShortcutMode == 1
        Box(
                modifier = modifier
                        .pointerInput(key, longPressEnabled) {
                                awaitEachGesture {
                                        val down = awaitFirstDown(requireUnconsumed = false)
                                        var longPressTriggered = false
                                        try {
                                                if (longPressEnabled && awaitLongPressOrTimeout(down)) {
                                                        longPressTriggered = true
                                                        isPressing = false
                                                        showTonePanel = true
                                                        context.audioFeedback(SoundEffect.Click)
                                                        context.hapticFeedback(view, android.view.HapticFeedbackConstants.KEYBOARD_TAP)
                                                } else if (longPressTriggered.not()) {
                                                        // 短按：輸出字母。再次按同一個鍵可關閉已開的面板。
                                                        if (showTonePanel) {
                                                                showTonePanel = false
                                                        } else {
                                                                isPressing = true
                                                                context.audioFeedback(SoundEffect.Input)
                                                                context.hapticFeedback(view, android.view.HapticFeedbackConstants.KEYBOARD_TAP)
                                                                context.nineKeyHandle(key)
                                                                try {
                                                                        awaitRelease()
                                                                } finally {
                                                                        isPressing = false
                                                                }
                                                        }
                                                }
                                        } finally {
                                                if (longPressTriggered.not()) {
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
                if (showTonePanel) {
                        androidx.compose.ui.window.Popup(
                                alignment = Alignment.BottomCenter,
                                properties = androidx.compose.ui.window.PopupProperties(
                                        focusable = true,
                                        dismissOnBackPress = true,
                                        dismissOnClickOutside = true
                                ),
                                onDismissRequest = { showTonePanel = false }
                        ) {
                                ToneSelectionPanel(
                                        boundTone = boundTone,
                                        onToneSelected = { tone ->
                                                context.bindTone(tone)
                                                showTonePanel = false
                                        },
                                        modifier = Modifier.padding(bottom = 8.dp)
                                )
                        }
                }
        }
}

/**
 * 等待手指抬起，返回後本次手勢結束。
 *
 * 不用 `tryAwaitRelease()`：那是 `PressGestureScope`（`detectTapGestures` 的 `onPress`）的成員，
 * 在 `awaitEachGesture` 作用域裡不可用。這裡自己輪詢事件實現等價行為。
 */
private suspend fun androidx.compose.ui.input.pointer.AwaitPointerEventScope.awaitRelease() {
        while (true) {
                val event = awaitPointerEvent()
                val change: PointerInputChange? = event.changes.firstOrNull()
                if (change == null || change.pressed.not()) break
        }
}

/**
 * 等待長按成立；若期間手指移動超出閾值或提前抬起則放棄（返回 false）。
 *
 * 用 [withTimeoutOrNull] 輪詢而不是 `delay`：`AwaitPointerEventScope` 是受限掛起作用域
 * （`RestrictsSuspension`），裡面只能調用該作用域自身的成員函數，`delay` 屬於
 * `CoroutineScope` 的擴展，會編譯報錯。
 *
 * 也不用 Compose 的 `detectTapGestures(onLongPress=)`：它的長按時長掛鈎系統設置，
 * 無法穩定控制在 150–200ms。
 */
private suspend fun androidx.compose.ui.input.pointer.AwaitPointerEventScope.awaitLongPressOrTimeout(
        down: PointerInputChange
): Boolean {
        var waited: Long = 0L
        while (waited < ToneLongPressMillis) {
                val event = withTimeoutOrNull(PointerPollMillis) { awaitPointerEvent() }
                if (event == null) {
                        // 這一段時間沒有新事件（手指按住不動），繼續累加等待時間。
                        waited += PointerPollMillis
                        continue
                }
                val change: PointerInputChange? = event.changes.firstOrNull { it.id == down.id }
                if (change == null) return false
                if (change.pressed.not()) return false
                val dragX: Float = change.position.x - down.position.x
                val dragY: Float = change.position.y - down.position.y
                if ((dragX * dragX + dragY * dragY) > DragSlopSquared) return false
                waited += PointerPollMillis
        }
        return true
}
