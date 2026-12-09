package com.mjyuttype.ime.ninekey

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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.withTimeoutOrNull
import com.mjyuttype.ime.JyutpingInputMethodService
import com.mjyuttype.ime.feedback.SoundEffect
import com.mjyuttype.ime.models.KeypadCombo
import com.mjyuttype.ime.presets.PresetConstant
import com.mjyuttype.ime.utilities.ToolBox

/**
 * 長按判定時長（毫秒）。
 *
 * 取 180ms：明顯短於系統常用的 500ms，
 * 用戶「按住想綁聲調」的意圖能很快被識別，又不至於誤傷正常點擊速度。
 */
internal const val ToneLongPressMillis: Long = 180L
/**
 * 等待指針事件的兜底時長。
 *
 * 手指滑到螢幕邊緣時事件可能被系統手勢接管，從此再也收不到 up 事件；
 * 沒有這層超時，協程會永遠掛在等待裡，之後所有按鍵都失靈。
 */
internal const val PointerDrainTimeoutMillis: Long = 3000L

/** 手勢階段。 */
private enum class ToneKeyPhase {
        /** 在長按門檻內抬起：短按，正常輸入字母。 */
        Released,

        /** 按住超過門檻：長按，綁定聲調。 */
        LongPress,

        /** 手指在鍵上滑動：不觸發任何操作。 */
        Dragged
}

/**
 * 九宮格字母輸入鍵。
 *
 * - **短按**：正常輸出該鍵的字母（走 [JyutpingInputMethodService.nineKeyHandle]）。
 * - **長按**（≥ [ToneLongPressMillis]）：為當前音節綁定聲調，不輸出字母。
 *   聲調映射由 [JyutpingInputMethodService.toneOfNineKey] 決定
 *   （ABC=2、DEF=3、GHI=4、JKL=5、MNO=6；PQRS/TUV/WXYZ 不參與）。
 *   緩衝區為空時沒有「當前音節」可綁，長按不做任何事。
 *
 * ## 手勢狀態機
 *
 * 單一事件循環同時判定「抬起 / 長按 / 滑動」，**每個事件只消費一次**：
 * 1. up 事件只會被讀到一次，絕不二次等待（上一版就是二次等待 up 導致協程永久掛起、
 *    `isPressing` 卡在 true，表現為「按鍵按下去彈不回來」）；
 * 2. 長按成立後仍要把抬手事件收乾淨（[drainPointerUp]），block 才會正常返回；
 * 3. `isPressing` 放在 `finally` 裡復位，任何路徑（短按 / 長按 / 滑動 / 取消）都不會卡住。
 *
 * ## 兩種情況下的輸入時機
 *
 * - **不參與聲調快捷**（總開關關閉，或 PQRS/TUV/WXYZ 這三個鍵）：
 *   完全沿用原版的 `detectTapGestures`，按下即輸入，行為與原版一字不差。
 * - **參與聲調快捷**：同樣**按下即輸入**（短按零延遲，手感與原版一致）；
 *   長按成立時先把剛寫入的字母撤回（[JyutpingInputMethodService.nineKeyRevertLast]），
 *   再綁定聲調——這樣長按就不會殘留一個多餘的字母。
 */
/**
 * 九鍵鍵頂的聲調數字（AA=1、ABC=2 … WXYZ=9）。
 *
 * 與音區九鍵同一套寫法：9sp、極淺、貼在鍵頂正中，只作提示，
 * 不壓字母、不做底色膠囊——長按這格會綁第幾聲，看一眼就知道。
 */
@Composable
internal fun androidx.compose.foundation.layout.BoxScope.NineKeyDigitBadge(
        tone: Int?,
        isDarkMode: Boolean
) {
        // 傳 null 就不畫：聲調快捷關閉時長按沒有作用，標了數字反而是騙人。
        // 音區九鍵也是同一規則（tone 為 null 時不顯示）。
        if (tone == null) return
        Text(
                text = tone.toString(),
                modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = 2.dp),
                color = if (isDarkMode) Color.White.copy(alpha = 0.38f) else Color.Black.copy(alpha = 0.26f),
                fontSize = 9.sp,
                lineHeight = 10.sp,
                maxLines = 1
        )
}

@Composable
fun NineKeyInputKey(
        key: KeypadCombo,
        modifier: Modifier
) {
        val view = LocalView.current
        val context = LocalContext.current as JyutpingInputMethodService
        val isDarkMode by context.isDarkMode.collectAsState()
        val isHighContrastPreferred by context.isHighContrastPreferred.collectAsState()
        val toneShortcutEnabled by context.toneShortcutEnabled.collectAsState()
        var isPressing by remember { mutableStateOf(false) }
        val keyShape = RoundedCornerShape(PresetConstant.largeKeyCornerRadius.dp)
        val tone: Int? = if (toneShortcutEnabled) context.toneOfNineKey(key) else null
        val longPressEnabled: Boolean = (tone != null)
        Box(
                modifier = modifier
                        .pointerInput(key, longPressEnabled) {
                                if (longPressEnabled.not()) {
                                        // ── 原版邏輯，按下即輸入 ──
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
                                        // ── 短按輸入字母 / 長按綁定聲調 ──
                                        val dragSlop: Float = viewConfiguration.touchSlop
                                        awaitEachGesture {
                                                val down = awaitFirstDown(requireUnconsumed = false)
                                                down.consume()
                                                isPressing = true
                                                context.audioFeedback(SoundEffect.Input)
                                                context.hapticFeedback(view, android.view.HapticFeedbackConstants.KEYBOARD_TAP)
                                                // 按下即輸入：短按零延遲，與原版手感完全一致。
                                                context.nineKeyHandle(key)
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
                                                                        // 短按：字母已經在按下時寫入，這裡什麼都不用做。
                                                                }
                                                                ToneKeyPhase.LongPress -> {
                                                                        isPressing = false
                                                                        context.audioFeedback(SoundEffect.Click)
                                                                        context.hapticFeedback(view, android.view.HapticFeedbackConstants.LONG_PRESS)
                                                                        // 先撤回剛才寫入的字母，再綁定聲調——長按不留多餘字母。
                                                                        context.nineKeyRevertLast()
                                                                        // 緩衝區為空時 Service 會自行忽略。
                                                                        context.bindTone(tone)
                                                                        // 長按成立後仍要收乾淨抬手事件，否則 block 不會返回。
                                                                        drainPointerUp(down.id)
                                                                }
                                                                ToneKeyPhase.Dragged -> {
                                                                        // 手指在鍵上滑過：字母已寫入，保留；只需把事件收乾淨。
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
                // 鍵頂數字與音區九鍵一致：ABC=2 … WXYZ=9；聲調快捷關閉時一併隱藏。
                NineKeyDigitBadge(tone = if (toneShortcutEnabled) key.digit else null, isDarkMode = isDarkMode)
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
internal suspend fun androidx.compose.ui.input.pointer.AwaitPointerEventScope.drainPointerUp(pointerId: PointerId) {
        while (true) {
                val event = withTimeoutOrNull(PointerDrainTimeoutMillis) { awaitPointerEvent() } ?: return
                val change = event.changes.firstOrNull { it.id == pointerId } ?: return
                change.consume()
                if (change.changedToUpIgnoreConsumed()) return
        }
}
