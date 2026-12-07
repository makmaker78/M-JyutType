package org.jyutping.jyutping.keyboard

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.dp
import org.jyutping.jyutping.presets.PresetColor

/**
 * 档位配色：橙=慢删、红=快删、蓝=撤销、绿=全部恢复。
 *
 * 四个颜色在深浅色键盘上都够对比度，所以不做主题分支，避免滑动时颜色跳变。
 */
internal fun backspaceSwipeAccent(mode: BackspaceSwipeMode): Color = when (mode) {
        BackspaceSwipeMode.SlowDelete -> PresetColor.orange
        BackspaceSwipeMode.FastDelete -> PresetColor.red
        BackspaceSwipeMode.Undo -> PresetColor.blue
        BackspaceSwipeMode.RestoreAll -> PresetColor.green
        BackspaceSwipeMode.Idle -> PresetColor.solidEmphaticLight
}

/**
 * 按键内的滑动覆盖层：整键染上档位色，中间一根进度条。
 *
 * 刻意不显示任何文字（不写「慢速刪除」「已刪 N 字」这类说明）：
 * 档位靠颜色区分，离下一档还有多远靠进度条长度表示。
 * 颜色 + 进度条已经够判断当前在做什么，不需要额外文字占用视觉。
 */
@Composable
fun BackspaceSwipeOverlay(
        mode: BackspaceSwipeMode,
        progress: Float,
        shape: Shape,
        modifier: Modifier = Modifier
) {
        if (mode == BackspaceSwipeMode.Idle) return
        val accent: Color = backspaceSwipeAccent(mode)
        Box(
                modifier = modifier
                        .fillMaxSize()
                        .background(color = accent.copy(alpha = 0.92f), shape = shape),
                contentAlignment = Alignment.Center
        ) {
                Box(
                        modifier = Modifier
                                .width(26.dp)
                                .height(2.dp)
                                .background(color = Color.White.copy(alpha = 0.35f), shape = RoundedCornerShape(1.dp))
                ) {
                        Box(
                                modifier = Modifier
                                        .fillMaxWidth(progress.coerceIn(0.06f, 1f))
                                        .height(2.dp)
                                        .background(color = Color.White, shape = RoundedCornerShape(1.dp))
                        )
                }
        }
}
