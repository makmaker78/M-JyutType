package org.jyutping.jyutping.ninekey

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.jyutping.jyutping.JyutpingInputMethodService
import org.jyutping.jyutping.feedback.SoundEffect
import org.jyutping.jyutping.presets.AltPresetColor
import org.jyutping.jyutping.presets.PresetColor

/** 聲調欄整體高度（供鍵盤計算總高度用）。 */
val ToneShortcutBarHeight: Dp = 38.dp

/** 聲調欄按鍵的邊長。 */
private val ToneBarKeySize: Dp = 30.dp

/** 聲調欄按鍵間距。 */
private val ToneBarKeySpacing: Dp = 4.dp

/**
 * 九宮格上方的橫向聲調快捷欄（1 2 3 4 5 6）。
 *
 * 與鍵盤主體同一套配色（深淺色 + 高對比度），按鍵尺寸與九宮格主鍵成比例但不搶眼。
 * 放在工具欄下方、數字行（若有）上方，**不佔用主按鍵的高度**，只是多佔一行 38dp。
 * 當前綁定的聲調用藍色底標出，一眼可見；再點一次同一聲調即取消綁定。
 */
@Composable
fun ToneShortcutBar(
        modifier: Modifier = Modifier
) {
        val view = LocalView.current
        val context = LocalContext.current as JyutpingInputMethodService
        val isDarkMode by context.isDarkMode.collectAsState()
        val isHighContrastPreferred by context.isHighContrastPreferred.collectAsState()
        val boundTone by context.boundTone.collectAsState()

        val normalText: Color = if (isDarkMode) Color.White else Color.Black
        val borderColor: Color = if (isHighContrastPreferred) {
                if (isDarkMode) Color.White else Color.Black
        } else {
                if (isDarkMode) Color.White.copy(alpha = 0.18f) else Color.Black.copy(alpha = 0.12f)
        }
        val keyBackground: Color = if (isHighContrastPreferred) {
                if (isDarkMode) AltPresetColor.darkBackground else AltPresetColor.lightBackground
        } else {
                if (isDarkMode) PresetColor.darkBackground else PresetColor.lightBackground
        }
        val selectedBack: Color = PresetColor.blue

        Row(
                modifier = modifier
                        .fillMaxWidth()
                        .height(ToneShortcutBarHeight)
                        .padding(horizontal = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(ToneBarKeySpacing, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically
        ) {
                for (tone in 1..6) {
                        val isSelected: Boolean = boundTone == tone
                        Box(
                                modifier = Modifier
                                        .size(ToneBarKeySize)
                                        .clip(RoundedCornerShape(7.dp))
                                        .background(color = keyBackground, shape = RoundedCornerShape(7.dp))
                                        .border(
                                                width = 1.dp,
                                                color = if (isSelected) selectedBack else borderColor,
                                                shape = RoundedCornerShape(7.dp)
                                        )
                                        .pointerInput(tone) {
                                                detectTapGestures(
                                                        onTap = {
                                                                context.audioFeedback(SoundEffect.Click)
                                                                context.hapticFeedback(view, android.view.HapticFeedbackConstants.VIRTUAL_KEY)
                                                                context.bindTone(tone)
                                                        }
                                                )
                                        },
                                contentAlignment = Alignment.Center
                        ) {
                                Text(
                                        text = tone.toString(),
                                        color = if (isSelected) selectedBack else normalText,
                                        fontSize = 15.sp,
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                        textAlign = TextAlign.Center
                                )
                        }
                }
        }
}
