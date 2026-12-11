package com.mjyuttype.ime.ninekey

import android.view.HapticFeedbackConstants
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mjyuttype.ime.JyutpingInputMethodService
import com.mjyuttype.ime.feedback.SoundEffect
import com.mjyuttype.ime.presets.PresetColor
import com.mjyuttype.ime.presets.PresetConstant
import com.mjyuttype.ime.utilities.ToolBox

@Composable
fun SidebarPanel(unitHeight: Dp, modifier: Modifier) {
        val view = LocalView.current
        val context = LocalContext.current as JyutpingInputMethodService
        val sidebarEntries by context.sidebarEntries.collectAsState()
        val candidateState by context.candidateState.collectAsState()
        val keyboardForm by context.keyboardForm.collectAsState()
        val isBuffering by context.isBuffering.collectAsState()
        val isDarkMode by context.isDarkMode.collectAsState()
        val isHighContrastPreferred by context.isHighContrastPreferred.collectAsState()
        var isPressing by remember { mutableStateOf(false) }
        var pressingIndex by remember { mutableIntStateOf(-1) }
        var pressingState by remember { mutableIntStateOf(0) }
        val state = rememberLazyListState()
        val entries = if (keyboardForm.isDedicatedNumbers) SidebarEntry.symbols else if (isBuffering) sidebarEntries else SidebarEntry.punctuation
        // 候選是異步算完才寫進 sidebarEntries 的，pressingState 只在點擊時才變，
        // 鍵盤視圖復用又會保留上一批的 scrollOffset —— 結果新一批讀音直接從第 3、4 項
        // 開始顯示，頭一兩個要往上滑才看得到。內容（讀音文本）一變就即時回頂；
        // 用 scrollToItem 不用動畫，避免動畫途中看到中間項。選中態不進 key，
        // 免得點一下就跳回頂端。
        val contentKey = entries.joinToString(separator = "|") { it.text }
        LaunchedEffect(contentKey, pressingState) {
                if (entries.isNotEmpty()) state.scrollToItem(index = 0)
        }
        // 選中態用讀音文本比對，不用下標：候選重算時下標會變，
        // 用下標會讓高亮跳到別的讀音上；文本是穩定 key。
        val selectedTexts: Set<String> = entries.filter { it.isSelected }.map { it.text }.toSet()
        // 選中條目用醒目底色 + 反色文字，和候選展開頁的篩選欄一致，點下去一眼看得出選中了哪個。
        val selectedBackground: Color = if (isHighContrastPreferred) {
                if (isDarkMode) Color.White else Color.Black
        } else {
                PresetColor.blue
        }
        val selectedForeground: Color = if (isHighContrastPreferred) {
                if (isDarkMode) Color.Black else Color.White
        } else {
                Color.White
        }
        LazyColumn(
                modifier = modifier
                        .padding(3.dp)
                        .border(
                                width = 1.dp,
                                color = ToolBox.keyBorderColor(isDarkMode, isHighContrastPreferred),
                                shape = RoundedCornerShape(PresetConstant.largeKeyCornerRadius.dp)
                        )
                        .background(
                                color = ToolBox.actionKeyBackColor(isDarkMode, isHighContrastPreferred, false),
                                shape = RoundedCornerShape(PresetConstant.largeKeyCornerRadius.dp)
                        )
                        .clip(RoundedCornerShape(PresetConstant.largeKeyCornerRadius.dp))
                        .fillMaxSize(),
                state = state
        ) {
                itemsIndexed(
                        items = entries,
                        // 用讀音文本作 key。原先用 (candidateState * 1000 + index)，
                        // 候選一變整列就重建，配合舊的原地排序會讓點擊落空、要點兩次。
                        key = { _, entry -> entry.text }
                ) { index, entry ->
                        val isSelected: Boolean = !entry.isSymbol && entry.text in selectedTexts
                        val isPressed: Boolean = isPressing && pressingIndex == index
                        Box(
                                modifier = Modifier
                                        .pointerInput(entry.text) {
                                                detectTapGestures(
                                                        onPress = {
                                                                isPressing = true
                                                                pressingIndex = index
                                                                tryAwaitRelease()
                                                                isPressing = false
                                                                pressingIndex = -1
                                                        },
                                                        onTap = {
                                                                context.audioFeedback(SoundEffect.Input)
                                                                context.hapticFeedback(view, HapticFeedbackConstants.KEYBOARD_TAP)
                                                                if (isBuffering) {
                                                                        context.handleSidebarTap(index, entry)
                                                                } else {
                                                                        context.input(entry.text)
                                                                }
                                                                pressingState += 1
                                                        }
                                                )
                                        }
                                        // 選中 / 按下都給明確底色，讓點擊有即時回饋；
                                        // 條目一律等高、按下不位移，避免抬手落點錯位。
                                        .background(
                                                color = when {
                                                        isSelected -> selectedBackground
                                                        isPressed -> if (isDarkMode) Color.White.copy(alpha = 0.18f) else Color.Black.copy(alpha = 0.12f)
                                                        else -> Color.Transparent
                                                },
                                                shape = RoundedCornerShape(6.dp)
                                        )
                                        .height(unitHeight)
                                        .fillMaxWidth(),
                                contentAlignment = Alignment.Center
                        ) {
                                Text(
                                        text = if (entry.isSymbol) centerFormed(entry.text) else entry.text,
                                        color = if (isSelected) selectedForeground else (if (isDarkMode) Color.White else Color.Black),
                                        autoSize = TextAutoSize.StepBased(minFontSize = 10.sp, maxFontSize = if (entry.isSymbol) 20.sp else 16.sp),
                                        fontSize = if (entry.isSymbol) 20.sp else 16.sp,
                                        overflow = TextOverflow.Ellipsis,
                                        maxLines = 1
                                )
                        }
                        HorizontalDivider(
                                modifier.alpha(0.35f),
                                thickness = 1.dp,
                                color = Color.Gray
                        )
                }
        }
}

/** Apply Variation Selector to the punctuation mark */
private fun centerFormed(text: String): String {
        if (text.length > 1) return text
        return buildString {
                appendCodePoint(text.codePointAt(0))
                appendCodePoint(65025) // U+FE01
        }
}
