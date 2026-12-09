package com.mjyuttype.ime.ninekey

import android.view.HapticFeedbackConstants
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

/** AA 键的手势阶段（与 NineKeyInputKey 的 ToneKeyPhase 同义，独立一份避免跨文件耦合）。 */
private enum class SpecialKeyPhase {
        Released,
        LongPress,
        Dragged
}

/**
 * 九宫格左上角按键：只输入粤拼韵母 aa（两个 a 的九宫格编码 2,2）。
 *
 * 外观与 ABC / DEF 等九宫格键完全一致：同样的外框、圆角、边框、底色和按下态，
 * 中间显示 AA。注意这里输出的是粤拼韵母 aa，不是英文字母串。
 *
 * **声调快捷**：短按照常输入 aa；长按（≥180ms）为当前音节绑定**声调 1**
 * 映射：AA=1、ABC=2、DEF=3、GHI=4、JKL=5、MNO=6。
 * 缓冲区为空时没有「当前音节」可绑，长按不做任何事。
 */
private val aaSequence: List<KeypadCombo> = listOf(KeypadCombo.ABC, KeypadCombo.ABC)

@Composable
fun SpecialKey(modifier: Modifier) {
        val view = LocalView.current
        val context = LocalContext.current as JyutpingInputMethodService
        val isDarkMode by context.isDarkMode.collectAsState()
        val isHighContrastPreferred by context.isHighContrastPreferred.collectAsState()
        val toneShortcutEnabled by context.toneShortcutEnabled.collectAsState()
        var isPressing by remember { mutableStateOf(false) }
        val keyShape = RoundedCornerShape(PresetConstant.largeKeyCornerRadius.dp)
        Box(
                modifier = modifier
                        .pointerInput(toneShortcutEnabled) {
                                if (toneShortcutEnabled.not()) {
                                        // ── 原版逻辑，按下即输入 ──
                                        detectTapGestures(
                                                onPress = {
                                                        isPressing = true
                                                        context.audioFeedback(SoundEffect.Input)
                                                        context.hapticFeedback(view, HapticFeedbackConstants.KEYBOARD_TAP)
                                                        context.nineKeyHandleAmbiguous(listOf(aaSequence))
                                                        try {
                                                                tryAwaitRelease()
                                                        } finally {
                                                                isPressing = false
                                                        }
                                                }
                                        )
                                } else {
                                        // ── 短按输入 aa / 长按绑定声调 1 ──
                                        val dragSlop: Float = viewConfiguration.touchSlop
                                        awaitEachGesture {
                                                val down = awaitFirstDown(requireUnconsumed = false)
                                                down.consume()
                                                isPressing = true
                                                context.audioFeedback(SoundEffect.Input)
                                                context.hapticFeedback(view, HapticFeedbackConstants.KEYBOARD_TAP)
                                                // 按下即输入：短按零延迟，与原版手感完全一致。
                                                context.nineKeyHandleAmbiguous(listOf(aaSequence))
                                                try {
                                                        val phase: SpecialKeyPhase = withTimeoutOrNull(ToneLongPressMillis) {
                                                                var result: SpecialKeyPhase? = null
                                                                while (result == null) {
                                                                        val event = awaitPointerEvent()
                                                                        val change = event.changes.firstOrNull { it.id == down.id }
                                                                        if (change == null) {
                                                                                result = SpecialKeyPhase.Released
                                                                                break
                                                                        }
                                                                        if (change.changedToUpIgnoreConsumed()) {
                                                                                result = SpecialKeyPhase.Released
                                                                                break
                                                                        }
                                                                        val dx: Float = change.position.x - down.position.x
                                                                        val dy: Float = change.position.y - down.position.y
                                                                        if ((dx * dx + dy * dy) > dragSlop * dragSlop) {
                                                                                result = SpecialKeyPhase.Dragged
                                                                                break
                                                                        }
                                                                }
                                                                result
                                                        } ?: SpecialKeyPhase.LongPress
                                                        when (phase) {
                                                                SpecialKeyPhase.Released -> {
                                                                        // 短按：aa 已经在按下时写入。
                                                                }
                                                                SpecialKeyPhase.LongPress -> {
                                                                        isPressing = false
                                                                        context.audioFeedback(SoundEffect.Click)
                                                                        context.hapticFeedback(view, HapticFeedbackConstants.LONG_PRESS)
                                                                        // 先撤回刚写入的 aa，再绑定声调 1。
                                                                        context.nineKeyRevertLast()
                                                                        context.bindTone(context.aaKeyTone)
                                                                        drainPointerUp(down.id)
                                                                }
                                                                SpecialKeyPhase.Dragged -> {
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
                // 左上角 AA 兼聲調 1，與音區九鍵第一格一致；快捷關閉時不顯示。
                NineKeyDigitBadge(tone = if (toneShortcutEnabled) 1 else null, isDarkMode = isDarkMode)
                Text(
                        text = "AA",
                        color = if (isDarkMode) Color.White else Color.Black,
                        fontSize = 16.sp
                )
        }
}
