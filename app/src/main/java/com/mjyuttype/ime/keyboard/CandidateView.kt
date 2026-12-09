package com.mjyuttype.ime.keyboard

import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mjyuttype.ime.models.Candidate
import com.mjyuttype.ime.presets.PresetString

// For CandidateScrollBar
@Composable
fun CandidateView(
        candidateState: Long,
        candidate: Candidate,
        commentStyle: CommentStyle,
        isDarkMode: Boolean,
        onTap: () -> Unit,
        onLongPress: () -> Unit,
        numberLabel: String? = null
) {
        val textColor: Color = if (isDarkMode) Color.White else Color.Black
        val density = LocalDensity.current
        Box(
                modifier = Modifier
                        .pointerInput(Unit) {
                                detectTapGestures(
                                        onLongPress = {
                                                if (candidateState > 0L) {
                                                        onLongPress()
                                                }
                                        },
                                        onTap = { onTap() }
                                )
                        }
                        // 水平留白保留上一轮加大的 16/18dp（「字不要挤在一起」仍然有效），
                        // 但字號全部回到原版：放大後的候選字過於搶眼。
                        .padding(horizontal = if (candidate.isCantonese) 8.dp else 10.dp)
                        .fillMaxHeight(),
                contentAlignment = Alignment.Center
        ) {
                Color.Transparent
                Box(
                        modifier = Modifier
                                .alpha(if (commentStyle.isNone) 0f else 1f)
                                .fillMaxHeight(),
                        contentAlignment = if (commentStyle.isBelow) Alignment.BottomCenter else Alignment.TopCenter
                ) {
                        Color.Transparent
                        Text(
                                // 候選列讀音保持原樣（nei5），不做上標：
                                // 上標只屬於「按鍵那一層」的顯示，候選列改了反而不好認。
                                text = if (candidate.isCantonese) (candidate.comment ?: PresetString.SPACE) else PresetString.SPACE,
                                modifier = Modifier
                                        .padding(vertical = 2.dp)
                                        .height(20.dp),
                                color = textColor,
                                fontSize = with(density) { 12.dp.toSp() },
                                overflow = TextOverflow.Ellipsis,
                                maxLines = 1
                        )
                }
                Row(
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                        verticalAlignment = Alignment.CenterVertically
                ) {
                        numberLabel?.let {
                                Text(
                                        text = it,
                                        color = textColor.copy(alpha = 0.6f),
                                        fontSize = with(density) { 10.dp.toSp() }
                                )
                        }
                        Text(
                                text = candidate.text,
                                modifier = Modifier
                                        .padding(bottom = if (commentStyle.isBelow) 16.dp else 0.dp),
                                color = textColor,
                                // 恢復原版 20dp：放大到 26dp 過於搶眼。
                                fontSize = with(density) { 20.dp.toSp() },
                                overflow = TextOverflow.Ellipsis,
                                maxLines = 1
                        )
                }
        }
}

// For CandidateBoard
@Composable
fun AltCandidateView(
        modifier: Modifier,
        candidateState: Long,
        candidate: Candidate,
        commentStyle: CommentStyle,
        isDarkMode: Boolean,
        onTap: () -> Unit,
        onLongPress: () -> Unit
) {
        val textColor: Color = if (isDarkMode) Color.White else Color.Black
        Column(
                modifier = modifier
                        .pointerInput(Unit) {
                                detectTapGestures(
                                        onLongPress = {
                                                if (candidateState > 0L) {
                                                        onLongPress()
                                                }
                                        },
                                        onTap = { onTap() }
                                )
                        },
                verticalArrangement = Arrangement.spacedBy((-2).dp),
                horizontalAlignment = Alignment.CenterHorizontally
        ) {
                if (candidate.isCantonese && commentStyle.isAbove) {
                        Text(
                                // 候選列讀音保持原樣（nei5），不做上標。
                                text = candidate.comment ?: PresetString.SPACE,
                                color = textColor,
                                autoSize = TextAutoSize.StepBased(minFontSize = 6.sp, maxFontSize = 12.sp),
                                fontSize = 12.sp,
                                overflow = TextOverflow.Ellipsis,
                                maxLines = 1
                        )
                }
                Text(
                        text = candidate.text,
                        color = textColor,
                        autoSize = TextAutoSize.StepBased(minFontSize = 15.sp, maxFontSize = 20.sp),
                        fontSize = 20.sp,
                        overflow = TextOverflow.Ellipsis,
                        maxLines = 1
                )
                if (candidate.isCantonese && commentStyle.isBelow) {
                        Text(
                                text = candidate.comment ?: PresetString.SPACE,
                                color = textColor,
                                autoSize = TextAutoSize.StepBased(minFontSize = 6.sp, maxFontSize = 12.sp),
                                fontSize = 12.sp,
                                overflow = TextOverflow.Ellipsis,
                                maxLines = 1
                        )
                }
        }
}
