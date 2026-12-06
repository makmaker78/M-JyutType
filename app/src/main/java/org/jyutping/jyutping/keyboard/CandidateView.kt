package org.jyutping.jyutping.keyboard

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
import org.jyutping.jyutping.models.Candidate
import org.jyutping.jyutping.presets.PresetString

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
                        // 水平留白加大：原版 8/10dp 时候选字几乎贴着，
                        // 加大到 16/18dp，字与字之间有呼吸感，也更容易点准。
                        .padding(horizontal = if (candidate.isCantonese) 16.dp else 18.dp)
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
                                text = if (candidate.isCantonese) (candidate.comment ?: PresetString.SPACE) else PresetString.SPACE,
                                modifier = Modifier
                                        .padding(vertical = 3.dp)
                                        .height(22.dp),
                                color = textColor,
                                fontSize = with(density) { 14.dp.toSp() },
                                overflow = TextOverflow.Ellipsis,
                                maxLines = 1
                        )
                }
                Row(
                        horizontalArrangement = Arrangement.spacedBy(3.dp),
                        verticalAlignment = Alignment.CenterVertically
                ) {
                        numberLabel?.let {
                                Text(
                                        text = it,
                                        color = textColor.copy(alpha = 0.6f),
                                        fontSize = with(density) { 11.dp.toSp() }
                                )
                        }
                        Text(
                                text = candidate.text,
                                modifier = Modifier
                                        .padding(bottom = if (commentStyle.isBelow) 20.dp else 0.dp),
                                color = textColor,
                                // 原版 20dp，候选字偏小、挤在一起，
                                // 放大到 26dp，配合加高后的候选栏更好看也更好点。
                                fontSize = with(density) { 26.dp.toSp() },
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
