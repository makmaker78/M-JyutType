package com.mjyuttype.ime.keyboard

import android.view.HapticFeedbackConstants
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mjyuttype.ime.JyutpingInputMethodService
import com.mjyuttype.ime.R
import com.mjyuttype.ime.feedback.SoundEffect
import com.mjyuttype.ime.presets.AltPresetColor
import com.mjyuttype.ime.presets.PresetColor

/** 左側讀音篩選欄寬度。 */
val FilterBarWidth: Dp = 88.dp
/** 「全部」項與單個讀音項的高度。 */
private val FilterItemHeight: Dp = 44.dp

/**
 * 「更多」展開候選頁左側的粵拼讀音篩選欄。
 *
 * 只讀 Service 的 [JyutpingInputMethodService.candidateSyllables] 與
 * [JyutpingInputMethodService.syllableFilter]，點擊後由展開頁右側即時過濾候選。
 * 讀音已去掉聲調數字（例如 ng、ni），點一個讀音即顯示該讀音全部聲調的字詞。
 * 與用戶打字的編碼完全無關，不會清空或修改預編輯內容。
 */
@Composable
fun CandidateSyllableFilterBar(
        modifier: Modifier = Modifier,
        isDarkMode: Boolean,
        isHighContrastPreferred: Boolean
) {
        val view = LocalView.current
        val context = LocalContext.current as JyutpingInputMethodService
        val syllables by context.candidateSyllables.collectAsState()
        val selected by context.syllableFilter.collectAsState()
        val state = rememberLazyListState()
        // 讀音列表一換就即時回到頂端（「全部」+ 頭幾個讀音）。
        // 異步寫入新一批讀音時若沿用上一批的 scrollOffset，開頭的讀音会被滾出畫面。
        val contentKey = syllables.joinToString(separator = "|")
        LaunchedEffect(contentKey) {
                if (syllables.isNotEmpty()) state.scrollToItem(index = 0)
        }

        val normalText: Color = if (isDarkMode) Color.White else Color.Black
        val borderColor: Color = if (isHighContrastPreferred) {
                if (isDarkMode) Color.White else Color.Black
        } else {
                if (isDarkMode) Color.White.copy(alpha = 0.18f) else Color.Black.copy(alpha = 0.12f)
        }
        // 底色跟右側候選面板完全一致，消除白底與候選區的刺眼色差。
        // 候選面板用半透明背景時，這層再疊一次會略深一點，形成柔和且自然的層次分隔。
        val barBackground: Color = if (isHighContrastPreferred) {
                if (isDarkMode) AltPresetColor.darkBackground else AltPresetColor.lightBackground
        } else {
                if (isDarkMode) PresetColor.darkBackground else PresetColor.lightBackground
        }
        val selectedBack: Color = PresetColor.blue
        val selectedText: Color = Color.White

        Column(
                modifier = modifier
                        .width(FilterBarWidth)
                        .fillMaxHeight()
                        .padding(start = 4.dp, top = 2.dp, bottom = 2.dp)
                        .border(
                                width = 1.dp,
                                color = borderColor,
                                shape = RoundedCornerShape(12.dp)
                        )
                        .background(color = barBackground, shape = RoundedCornerShape(12.dp))
                        .clip(RoundedCornerShape(12.dp))
        ) {
                // 標題
                Box(
                        modifier = Modifier
                                .fillMaxWidth()
                                .height(30.dp),
                        contentAlignment = Alignment.Center
                ) {
                        Text(
                                text = stringResource(id = R.string.candidate_filter_title),
                                color = normalText.copy(alpha = 0.6f),
                                fontSize = 11.sp,
                                maxLines = 1
                        )
                }
                HorizontalDivider(thickness = 1.dp, color = borderColor)
                LazyColumn(
                        modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f)
                                .padding(horizontal = 4.dp, vertical = 4.dp),
                        state = state,
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                        item(key = "all") {
                                FilterChip(
                                        text = stringResource(id = R.string.candidate_filter_all),
                                        isSelected = selected == null,
                                        normalText = normalText,
                                        selectedText = selectedText,
                                        selectedBack = selectedBack
                                ) {
                                        context.audioFeedback(SoundEffect.Click)
                                        context.hapticFeedback(view, HapticFeedbackConstants.VIRTUAL_KEY)
                                        context.toggleSyllableFilter(null)
                                }
                        }
                        items(items = syllables, key = { it }) { syllable ->
                                FilterChip(
                                        text = syllable,
                                        isSelected = selected == syllable,
                                        normalText = normalText,
                                        selectedText = selectedText,
                                        selectedBack = selectedBack
                                ) {
                                        context.audioFeedback(SoundEffect.Click)
                                        context.hapticFeedback(view, HapticFeedbackConstants.VIRTUAL_KEY)
                                        context.toggleSyllableFilter(syllable)
                                }
                        }
                }
        }
}

@Composable
private fun FilterChip(
        text: String,
        isSelected: Boolean,
        normalText: Color,
        selectedText: Color,
        selectedBack: Color,
        onClick: () -> Unit
) {
        Box(
                modifier = Modifier
                        .fillMaxWidth()
                        .height(FilterItemHeight)
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (isSelected) selectedBack else Color.Transparent)
                        .pointerInput(text, isSelected) {
                                detectTapGestures(onTap = { onClick() })
                        },
                contentAlignment = Alignment.Center
        ) {
                Row(
                        modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 2.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                ) {
                        Text(
                                text = text,
                                color = if (isSelected) selectedText else normalText,
                                fontSize = 14.sp,
                                maxLines = 1,
                                textAlign = TextAlign.Center,
                                overflow = TextOverflow.Ellipsis
                        )
                }
        }
}
