package com.mjyuttype.ime.keyboard

import android.os.Build
import android.view.HapticFeedbackConstants
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mjyuttype.ime.JyutpingInputMethodService
import com.mjyuttype.ime.R
import com.mjyuttype.ime.feedback.SoundEffect
import com.mjyuttype.ime.models.Candidate
import com.mjyuttype.ime.models.KeyboardForm
import com.mjyuttype.ime.models.LexiconType
import com.mjyuttype.ime.presets.AltPresetColor
import com.mjyuttype.ime.presets.PresetColor
import com.mjyuttype.ime.utilities.JyutpingSyllableTool
import splitties.systemservices.windowManager

private fun Candidate.width(): Dp = when (this.lexicon.type) {
        LexiconType.Cantonese -> (this.text.length * 20 + 32).dp
        LexiconType.Emoji -> 64.dp
        LexiconType.Symbol -> if (this.text.length == 1) 64.dp else (this.text.length * 18).dp
        else -> if (this.text.length == 1) 64.dp else (this.text.length * 18).dp
}

private class CandidateRow(val identifier: Long, val candidates: List<Candidate>, val width: Dp = candidates.map { it.width() }.fold(0.dp) { acc, w -> acc + w })

@Composable
fun CandidateBoard(height: Dp, isPhysicalKeyboard: Boolean = false) {
        val collapseWidth: Dp = 44.dp
        val collapseHeight: Dp = 44.dp
        val view = LocalView.current
        val context = LocalContext.current as JyutpingInputMethodService
        val commentStyle by context.commentStyle.collectAsState()
        val rowVerticalAlignment: Alignment.Vertical = when (commentStyle) {
                CommentStyle.AboveCandidates -> Alignment.Bottom
                CommentStyle.BelowCandidates -> Alignment.Top
                CommentStyle.NoComments -> Alignment.CenterVertically
        }
        val isDarkMode by context.isDarkMode.collectAsState()
        val isHighContrastPreferred by context.isHighContrastPreferred.collectAsState()
        val extraBottomPadding by context.extraBottomPadding.collectAsState()
        val screenWidth: Dp = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                // TODO: Consider SafeArea?
                val windowMetrics = context.windowManager.currentWindowMetrics
                (windowMetrics.bounds.width() / windowMetrics.density).dp
        } else {
                (LocalWindowInfo.current.containerSize.width / LocalDensity.current.density).dp
        }
        val state = rememberLazyListState()
        val allCandidates by context.candidates.collectAsState()
        val syllableFilter by context.syllableFilter.collectAsState()
        val candidateState by context.candidateState.collectAsState()
        LaunchedEffect(candidateState) {
                state.animateScrollToItem(index = 0, scrollOffset = 0)
        }
        // 讀音篩選只作用在顯示層：按候選「第一個音節」的不含聲調純讀音過濾，
        // 命中該讀音全部聲調的字詞（例如 gei2/gei3 → gei）。保留引擎原始順序。
        // 只比對首音節，與左側讀音列表規則一致：篩選只圍繞當前正在輸入的字，
        // 後續音節屬於後面的字，須選定前一個字、候選重新生成後才會出現。
        // 不過濾、不重算、不寫回 context.candidates，故打字編碼、選詞、上屏、撤回、手勢都不受影響。
        val candidates: List<Candidate> = remember(allCandidates, syllableFilter) {
                // 空候選一律不進顯示層：個別數據源（自定義短語、符號聯想）可能給出空字串，
                // 展開頁就會出現一個點不到、也刪不掉的空白項，看起來像「第一項是空的」。
                val visible: List<Candidate> = allCandidates.filter { it.text.isNotBlank() }
                if (syllableFilter == null) {
                        visible
                } else {
                        visible.filter { candidate ->
                                candidate.isCantonese &&
                                        JyutpingSyllableTool.firstWithoutTone(candidate.lexicon.romanization) == syllableFilter
                        }
                }
        }
        // 候選區實際寬度需扣掉左側讀音欄，避免第一排候選被篩選欄遮住
        val candidateAreaWidth: Dp = screenWidth - FilterBarWidth - 12.dp
        val minRowIdentifier: Long = 1000L
        // 用 remember 快取分行結果：僅在候選或寬度變化時重算，避免篩選切換/主題變化等重組時重複分組
        val candidateRows: List<CandidateRow> = remember(candidates, candidateAreaWidth, isPhysicalKeyboard) {
                val rows: MutableList<CandidateRow> = mutableListOf()
                if (candidates.isEmpty()) rows
                else {
                        var cache: MutableList<Candidate> = mutableListOf()
                        var rowID: Long = minRowIdentifier
                        var rowWidth: Dp = 0.dp
                        for (index in candidates.indices) {
                                val candidate = candidates[index]
                                val maxWidth: Dp = if (rows.isEmpty()) (candidateAreaWidth - collapseWidth) else candidateAreaWidth
                                val length: Dp = candidate.width()
                                // cache.isEmpty() 必須先收下當前候選：首個候選若比一整行還寬
                                // （長詞、窄屏、或扣掉折疊按鈕後空間不足），舊條件會 push 一個
                                // candidates 為空的 CandidateRow —— 這正是「下拉第一項空白」的來源。
                                if (cache.isEmpty() || rowWidth < (maxWidth - length)) {
                                        cache.add(candidate)
                                        rowWidth += length
                                } else {
                                        val row = CandidateRow(identifier = rowID, candidates = cache)
                                        rows.add(row)
                                        cache = mutableListOf(candidate)
                                        rowID += 1L
                                        rowWidth = length
                                }
                        }
                        if (cache.isNotEmpty()) {
                                rows.add(CandidateRow(identifier = rowID, candidates = cache))
                        }
                        rows
                }
        }
        Box(
                modifier = Modifier
                        .background(
                                if (isHighContrastPreferred) {
                                        if (isDarkMode) AltPresetColor.darkBackground else AltPresetColor.lightBackground
                                } else {
                                        if (isDarkMode) PresetColor.darkBackground else PresetColor.lightBackground
                                }
                        )
                        .systemBarsPadding()
                        .padding(bottom = extraBottomPadding.applyingValue.dp)
                        .height(height)
                        .fillMaxWidth(),
                contentAlignment = Alignment.TopEnd
        ) {
                Row(modifier = Modifier.fillMaxSize()) {
                        // 左側粵拼讀音篩選欄：點讀音即時過濾右側候選，輸入編碼保持不變
                        CandidateSyllableFilterBar(
                                isDarkMode = isDarkMode,
                                isHighContrastPreferred = isHighContrastPreferred
                        )
                        LazyColumn(
                                modifier = Modifier
                                        .fillMaxHeight()
                                        .weight(1f),
                                state = state,
                                verticalArrangement = Arrangement.Top,
                                horizontalAlignment = Alignment.Start
                        ) {
                        if (candidates.isEmpty()) {
                                item(key = "empty") {
                                        Box(
                                                modifier = Modifier
                                                        .fillMaxWidth()
                                                        .defaultMinSize(minHeight = collapseHeight),
                                                contentAlignment = Alignment.Center
                                        ) {
                                                Text(
                                                        text = stringResource(id = R.string.candidate_filter_empty),
                                                        color = if (isDarkMode) Color.White.copy(alpha = 0.6f) else Color.Black.copy(alpha = 0.6f),
                                                        fontSize = 14.sp
                                                )
                                        }
                                }
                        }
                        items(
                                items = candidateRows,
                                key = { (candidateState * 2000L + it.identifier) }
                        ) { row ->
                                Row(
                                        modifier = Modifier
                                                .defaultMinSize(minHeight = collapseHeight)
                                                .fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(0.dp),
                                        verticalAlignment = rowVerticalAlignment
                                ) {
                                        row.candidates.forEach {
                                                AltCandidateView(
                                                        modifier = Modifier
                                                                .padding(2.dp)
                                                                .weight(it.width() / row.width),
                                                        candidateState = candidateState,
                                                        candidate = it,
                                                        commentStyle = commentStyle,
                                                        isDarkMode = isDarkMode,
                                                        onTap = {
                                                                context.audioFeedback(SoundEffect.Click)
                                                                context.hapticFeedback(view, HapticFeedbackConstants.VIRTUAL_KEY)
                                                                context.selectCandidate(it)
                                                        },
                                                        onLongPress = {
                                                                context.audioFeedback(SoundEffect.Click)
                                                                context.hapticFeedback(view, HapticFeedbackConstants.LONG_PRESS)
                                                                context.inspect(it)
                                                        }
                                                )
                                        }
                                        // In physical keyboard mode, we have three buttons (expand + mode switch + keyboard)
                                        // so we need space for all three
                                        val buttonSpace = if (isPhysicalKeyboard) collapseWidth * 3 + 8.dp else collapseWidth
                                        if (row.identifier == minRowIdentifier) {
                                                Spacer(modifier = Modifier
                                                        .width(buttonSpace)
                                                        .weight(buttonSpace / candidateAreaWidth))
                                        }
                                }
                                HorizontalDivider(
                                        thickness = 1.dp,
                                        color = if (isHighContrastPreferred) {
                                                if (isDarkMode) AltPresetColor.emphaticDark else AltPresetColor.emphaticLight
                                        } else {
                                                if (isDarkMode) PresetColor.emphaticDark else PresetColor.emphaticLight
                                        }
                                )
                        }
                        }
                }
                // Show appropriate buttons based on keyboard mode
                if (isPhysicalKeyboard) {
                        CandidateBoardPhysicalButtons()
                } else {
                        AdvancedIconButton(
                                icon = Icons.Rounded.ArrowUpward,
                                alternative = true
                        ) {
                                context.audioFeedback(SoundEffect.Back)
                                context.hapticFeedback(view, HapticFeedbackConstants.VIRTUAL_KEY)
                                context.transformTo(KeyboardForm.Primary)
                        }
                }
        }
}
