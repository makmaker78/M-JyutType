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
import androidx.compose.foundation.layout.width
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import android.view.HapticFeedbackConstants
import org.jyutping.jyutping.JyutpingInputMethodService
import org.jyutping.jyutping.feedback.SoundEffect
import org.jyutping.jyutping.presets.AltPresetColor
import org.jyutping.jyutping.presets.PresetColor

/** 聲調面板單顆按鍵的邊長。 */
private val ToneButtonSize: androidx.compose.ui.unit.Dp = 34.dp

/** 聲調面板按鍵之間的間距。 */
private val ToneButtonSpacing: androidx.compose.ui.unit.Dp = 5.dp

/** 聲調面板整體的內邊距。 */
private val TonePanelPadding: androidx.compose.ui.unit.Dp = 5.dp

/** 聲調面板圓角。 */
private val TonePanelShape = RoundedCornerShape(10.dp)

/**
 * 九宮格字母鍵長按彈出的聲調選擇面板。
 *
 * 設計要點：
 * 1. **不遮擋候選詞區**——面板以 `Popup` 形式浮在按鍵上方（`Alignment.BottomCenter`
 *    + 縱向偏移），覆蓋的是鍵盤自身區域，候選欄在上方不受影響。
 * 2. **簡潔**——只有 1-6 六個數字，無標題、無說明文字、無箭頭。
 * 3. 配色跟鍵盤一致（深淺色 + 高對比度模式都有對應底色），
 *    選中���聲調用藍色底標出，一眼看出當前綁的是哪個聲調。
 *
 * 點擊數字即把聲調綁定到當前音節；點擊已選中的聲調則取消綁定。
 */
@Composable
fun ToneSelectionPanel(
        boundTone: Int?,
        onToneSelected: (Int) -> Unit,
        modifier: Modifier = Modifier
) {
        val view = LocalView.current
        val context = LocalContext.current as JyutpingInputMethodService
        val isDarkMode by context.isDarkMode.collectAsState()
        val isHighContrastPreferred by context.isHighContrastPreferred.collectAsState()

        val normalText: Color = if (isDarkMode) Color.White else Color.Black
        val borderColor: Color = if (isHighContrastPreferred) {
                if (isDarkMode) Color.White else Color.Black
        } else {
                if (isDarkMode) Color.White.copy(alpha = 0.18f) else Color.Black.copy(alpha = 0.12f)
        }
        // 底色與鍵盤主體一致，浮層不突兀。
        val panelBackground: Color = if (isHighContrastPreferred) {
                if (isDarkMode) AltPresetColor.darkBackground else AltPresetColor.lightBackground
        } else {
                if (isDarkMode) PresetColor.darkBackground else PresetColor.lightBackground
        }
        val selectedBack: Color = PresetColor.blue

        Row(
                modifier = modifier
                        .clip(TonePanelShape)
                        .background(color = panelBackground, shape = TonePanelShape)
                        .border(width = 1.dp, color = borderColor, shape = TonePanelShape)
                        .padding(TonePanelPadding),
                horizontalArrangement = Arrangement.spacedBy(ToneButtonSpacing),
                verticalAlignment = Alignment.CenterVertically
        ) {
                for (tone in 1..6) {
                        val isSelected: Boolean = boundTone == tone
                        Box(
                                modifier = Modifier
                                        .size(ToneButtonSize)
                                        .clip(RoundedCornerShape(7.dp))
                                        .background(if (isSelected) selectedBack else Color.Transparent)
                                        .pointerInput(tone) {
                                                detectTapGestures(
                                                        onTap = {
                                                                context.audioFeedback(SoundEffect.Click)
                                                                context.hapticFeedback(view, HapticFeedbackConstants.VIRTUAL_KEY)
                                                                onToneSelected(tone)
                                                        }
                                                )
                                        },
                                contentAlignment = Alignment.Center
                        ) {
                                Text(
                                        text = tone.toString(),
                                        color = if (isSelected) Color.White else normalText,
                                        fontSize = 17.sp,
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                        textAlign = TextAlign.Center
                                )
                        }
                }
        }
}
