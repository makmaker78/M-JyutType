package com.mjyuttype.ime.keyboard

import android.view.HapticFeedbackConstants
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalGridApi
import androidx.compose.foundation.layout.Grid
import androidx.compose.foundation.layout.GridTrackSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mjyuttype.ime.JyutpingInputMethodService
import com.mjyuttype.ime.R
import com.mjyuttype.ime.feedback.SoundEffect
import com.mjyuttype.ime.models.KeyboardForm
import com.mjyuttype.ime.models.KeyboardLayout
import com.mjyuttype.ime.presets.AltPresetColor
import com.mjyuttype.ime.presets.PresetColor

@OptIn(ExperimentalGridApi::class)
@Composable
fun LayoutPickerScreen(height: Dp) {
        val view = LocalView.current
        val context = LocalContext.current as JyutpingInputMethodService
        val keyboardLayout by context.keyboardLayout.collectAsState()
        val isDarkMode by context.isDarkMode.collectAsState()
        val isHighContrastPreferred by context.isHighContrastPreferred.collectAsState()
        val extraBottomPadding by context.extraBottomPadding.collectAsState()
        val tintColor: Color = if (isDarkMode) Color.White else Color.Black
        fun select(layout: KeyboardLayout) {
                context.audioFeedback(SoundEffect.Click)
                context.hapticFeedback(view, HapticFeedbackConstants.VIRTUAL_KEY)
                context.updateKeyboardLayout(layout)
                // 選中即回輸入界面：以前要手動點左上角返回，多一步。
                context.transformTo(KeyboardForm.Primary)
        }
        Column(
                modifier = Modifier
                        .background(
                                if (isHighContrastPreferred) {
                                        if (isDarkMode) AltPresetColor.emphaticDark else AltPresetColor.emphaticLight
                                } else {
                                        if (isDarkMode) PresetColor.darkBackground else PresetColor.lightBackground
                                }
                        )
                        .systemBarsPadding()
                        .padding(bottom = extraBottomPadding.applyingValue.dp)
                        .height(height)
                        .fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(0.dp),
                horizontalAlignment = Alignment.CenterHorizontally
        ) {
                Row(
                        modifier = Modifier
                                .height(44.dp)
                                .fillMaxWidth(),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                ) {
                        Spacer(modifier = Modifier.width(4.dp))
                        AdvancedIconButton(
                                icon = Icons.Rounded.ArrowUpward
                        ) {
                                context.audioFeedback(SoundEffect.Back)
                                context.hapticFeedback(view, HapticFeedbackConstants.VIRTUAL_KEY)
                                context.transformTo(KeyboardForm.Primary)
                        }
                        Spacer(modifier = Modifier.weight(1f))
                        Text(
                                text = stringResource(id = R.string.keyboard_settings_navigation_hint),
                                modifier = Modifier.alpha(0f),
                                color = tintColor
                        )
                        Spacer(modifier = Modifier.weight(1f))
                        AdvancedIconButton(
                                modifier = Modifier.alpha(0f),
                                icon = ImageVector.vectorResource(id = R.drawable.button_expand),
                                iconSize = 20.dp
                        ) {
                                context.audioFeedback(SoundEffect.Click)
                                context.hapticFeedback(view, HapticFeedbackConstants.VIRTUAL_KEY)
                        }
                        Spacer(modifier = Modifier.width(4.dp))
                }
                LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                        item {
                                Grid(
                                        config = {
                                                // 五套方案：每行三格，第二行放剩下兩個。
                                                repeat(times = 3) {
                                                        column(percentage = 1f / 3f)
                                                }
                                                repeat(times = 2) {
                                                        row(size = GridTrackSize.Auto)
                                                }
                                                rowGap(12.dp)
                                        },
                                        modifier = Modifier
                                                .border(
                                                        width = 1.dp,
                                                        color = Color.Transparent,
                                                        shape = RoundedCornerShape(20.dp)
                                                )
                                                .fillMaxWidth()
                                                .padding(8.dp)
                                ) {
                                        LayoutOptionButton(layout = KeyboardLayout.Qwerty, isSelected = keyboardLayout.isQwerty, isDarkMode = isDarkMode) { select(KeyboardLayout.Qwerty) }
                                        LayoutOptionButton(layout = KeyboardLayout.TripleStroke, isSelected = keyboardLayout.isTripleStroke, isDarkMode = isDarkMode) { select(KeyboardLayout.TripleStroke) }
                                        // 九鍵的 isSelected 要用 == NineKey 而不是 isNineKey：
                                        // isNineKey 現在同時涵蓋「九鍵」與「九鍵反查」，否則兩項會一起高亮。
                                        LayoutOptionButton(layout = KeyboardLayout.NineKey, isSelected = (keyboardLayout == KeyboardLayout.NineKey), isDarkMode = isDarkMode) { select(KeyboardLayout.NineKey) }
                                        LayoutOptionButton(layout = KeyboardLayout.NineKeyReverse, isSelected = keyboardLayout.isNineKeyReverse, isDarkMode = isDarkMode) { select(KeyboardLayout.NineKeyReverse) }
                                        LayoutOptionButton(layout = KeyboardLayout.SoundNineKey, isSelected = keyboardLayout.isSoundNineKey, isDarkMode = isDarkMode) { select(KeyboardLayout.SoundNineKey) }
                                        LayoutOptionButton(layout = KeyboardLayout.SoundSixteenKey, isSelected = keyboardLayout.isSoundSixteenKey, isDarkMode = isDarkMode) { select(KeyboardLayout.SoundSixteenKey) }
                                        LayoutOptionButton(layout = KeyboardLayout.SoundTwelveKey, isSelected = keyboardLayout.isSoundTwelveKey, isDarkMode = isDarkMode) { select(KeyboardLayout.SoundTwelveKey) }
                                }
                        }
                }
        }
}

@Composable
private fun LayoutOptionButton(layout: KeyboardLayout, isSelected: Boolean, isDarkMode: Boolean, onClick: () -> Unit) {
        val accentColor = MaterialTheme.colorScheme.primary
        Column(
                // 填滿整格取代固定寬度：三欄排版下各按鈕才會置中對齊。
                modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
                horizontalAlignment = Alignment.CenterHorizontally
        ) {
                IconButton(
                        onClick = onClick,
                        modifier = Modifier
                                .size(45.dp)
                                .border(
                                        width = 2.dp,
                                        color = if (isSelected) accentColor else Color.Transparent,
                                        shape = CircleShape
                                ),
                        colors = IconButtonDefaults.iconButtonColors(
                                containerColor = if (isDarkMode) PresetColor.solidShallowDark else PresetColor.solidShallowLight,
                                contentColor = if (isSelected) accentColor else if (isDarkMode) Color.White else Color.Black
                        ),
                        shape = CircleShape
                ) {
                        Icon(
                                imageVector = ImageVector.vectorResource(id = if (isSelected) R.drawable.icon_keyboard_checked else R.drawable.icon_keyboard),
                                contentDescription = null,
                                modifier = Modifier.size(if (isSelected) 41.dp else 28.dp),
                        )
                }
                val label = stringResource(
                        id = when (layout) {
                                KeyboardLayout.Qwerty -> R.string.keyboard_layout_layout_qwerty
                                KeyboardLayout.TripleStroke -> R.string.keyboard_layout_layout_triple_stroke
                                KeyboardLayout.NineKey -> R.string.keyboard_layout_layout_nine_key
                                KeyboardLayout.NineKeyReverse -> R.string.keyboard_layout_layout_nine_key_reverse
                                KeyboardLayout.SoundNineKey -> R.string.keyboard_layout_layout_sound_nine_key
                                KeyboardLayout.SoundSixteenKey -> R.string.keyboard_layout_layout_sound_sixteen_key
                                KeyboardLayout.SoundTwelveKey -> R.string.keyboard_layout_layout_sound_twelve_key
                        }
                )
                // 名字一律 12sp 固定字號：以前用 TextAutoSize 自動縮，
                // 名字長的「十五鍵音區（實驗性）」被縮到 9sp，右下角那格明顯比
                // 其他格小一號。
                //
                // 括號部分（「（實驗性）」/「(Experimental)」）強制換到第二行並置中：
                // 交給自動折行的話，「大九鍵音區（實驗性）」會被劈成
                // 「大九鍵音區（實驗 / 性）」，括號被拆散、主名也被擠掉一半，非常難看。
                val bracketStart = label.indexOfAny(charArrayOf('(', '（'))
                val mainLabel = if (bracketStart > 0) label.substring(0, bracketStart).trim() else label
                val qualifierLabel = if (bracketStart > 0) label.substring(bracketStart).trim() else ""
                Text(
                        text = mainLabel,
                        modifier = Modifier.fillMaxWidth(),
                        color = if (isDarkMode) Color.White else Color.Black,
                        fontSize = 12.sp,
                        lineHeight = 15.sp,
                        textAlign = TextAlign.Center,
                        overflow = TextOverflow.Ellipsis,
                        // 英文名較長（Large 9-Key Phonetic），容許折成兩行。
                        maxLines = 2
                )
                if (qualifierLabel.isNotEmpty()) {
                        Text(
                                text = qualifierLabel,
                                modifier = Modifier.fillMaxWidth(),
                                color = if (isDarkMode) Color.White else Color.Black,
                                fontSize = 12.sp,
                                lineHeight = 15.sp,
                                textAlign = TextAlign.Center,
                                overflow = TextOverflow.Ellipsis,
                                maxLines = 1
                        )
                }
        }
}
