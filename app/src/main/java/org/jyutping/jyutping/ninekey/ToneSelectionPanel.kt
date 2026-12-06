package org.jyutping.jyutping.ninekey

import android.view.HapticFeedbackConstants
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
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
import androidx.compose.ui.draw.shadow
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

/** 聲調面板單顆按鍵的邊長。 */
private val ToneButtonSize: Dp = 28.dp

/** 聲調面板按鍵之間的間距。 */
private val ToneButtonSpacing: Dp = 4.dp

/** 聲調面板整體的內邊距。 */
private val TonePanelPadding: Dp = 5.dp

/** 聲調面板圓角。 */
private val TonePanelShape = RoundedCornerShape(10.dp)

/** 聲調面板的整體寬度（固定值，供鍵盤層計算浮動位置）。 */
val ToneSelectionPanelWidth: Dp = ToneButtonSize * 6 + ToneButtonSpacing * 5 + TonePanelPadding * 2

/** 聲調面板的整體高度（固定值，供鍵盤層計算浮動位置）。 */
val ToneSelectionPanelHeight: Dp = ToneButtonSize + TonePanelPadding * 2

/**
 * 九宮格字母鍵長按彈出的聲調選擇面板。
 *
 * 設計要點：
 * 1. **渲染在鍵盤內部**（不是系統 Popup）——輸入法視窗裡的 Popup 在部分裝置上
 *    根本不會顯示，改成鍵盤內的浮層後一定看得到。
 * 2. **不遮擋候選詞區**——浮層會被限制在工具欄（候選欄）下方，
 *    位置錨定在被按的那個鍵的上方。
 * 3. **簡潔**——只有 1-6 六個數字，無標題、無說明文字、無箭頭。
 * 4. 配色跟鍵盤一致（深淺色 + 高對比度模式都有對應底色），
 *    選中的聲調用藍色底標出，一眼看出當前綁的是哪個聲調。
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
                        .shadow(4.dp, TonePanelShape)
                        .clip(TonePanelShape)
                        .background(color = panelBackground, shape = TonePanelShape)
                        .border(width = 1.dp, color = borderColor, shape = TonePanelShape)
                        .height(ToneSelectionPanelHeight)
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
                                        fontSize = 16.sp,
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                        textAlign = TextAlign.Center
                                )
                        }
                }
        }
}
