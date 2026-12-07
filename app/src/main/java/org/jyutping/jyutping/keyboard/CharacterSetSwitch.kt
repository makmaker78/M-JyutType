package org.jyutping.jyutping.keyboard

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import org.jyutping.jyutping.JyutpingInputMethodService
import org.jyutping.jyutping.extensions.negative
import org.jyutping.jyutping.utilities.ToolBox

/**
 * 简 / 繁 切换键。
 *
 * 2026-12-07 重排：旧版把两个 28dp 的胶囊叠在 48dp 的槽里，互相压住 8dp，
 * 又塞进 40dp 的工具列格子，结果选中项把未选中项的字压掉一半——
 * 截图里那一坨「簡/繁」重叠就是这么来的。现在改为等宽两格、不重叠、
 * 整体正好 40dp 宽，选中格填充浅色底，未选中格淡出。
 */
@Composable
fun CharacterSetSwitch() {
        val context = LocalContext.current as JyutpingInputMethodService
        val characterStandard by context.characterStandard.collectAsState()
        val isDarkMode by context.isDarkMode.collectAsState()
        val isHighContrastPreferred by context.isHighContrastPreferred.collectAsState()
        val density = LocalDensity.current
        val totalWidth = 40.dp
        val totalHeight = 22.dp
        val cornerRadius = 11.dp
        val isSimplified: Boolean = characterStandard.isMutilated
        Row(
                modifier = Modifier
                        .width(totalWidth)
                        .height(totalHeight)
                        .border(
                                width = 1.dp,
                                color = ToolBox.keyBorderColor(isDarkMode, isHighContrastPreferred),
                                shape = RoundedCornerShape(cornerRadius)
                        )
                        .background(
                                color = ToolBox.actionKeyBackColor(isDarkMode, isHighContrastPreferred, false),
                                shape = RoundedCornerShape(cornerRadius)
                        )
                        .padding(1.5.dp),
                verticalAlignment = Alignment.CenterVertically
        ) {
                ScriptCell(
                        text = "繁",
                        isSelected = isSimplified.negative,
                        isDarkMode = isDarkMode,
                        isHighContrastPreferred = isHighContrastPreferred,
                        modifier = Modifier.weight(1f)
                )
                ScriptCell(
                        text = "简",
                        isSelected = isSimplified,
                        isDarkMode = isDarkMode,
                        isHighContrastPreferred = isHighContrastPreferred,
                        modifier = Modifier.weight(1f)
                )
        }
}

@Composable
private fun ScriptCell(
        text: String,
        isSelected: Boolean,
        isDarkMode: Boolean,
        isHighContrastPreferred: Boolean,
        modifier: Modifier
) {
        val density = LocalDensity.current
        val shape = RoundedCornerShape(9.dp)
        Box(
                modifier = modifier
                        .fillMaxHeight()
                        .clip(shape)
                        .background(
                                color = if (isSelected) selectedBackColor(isDarkMode, isHighContrastPreferred) else Color.Transparent,
                                shape = shape
                        ),
                contentAlignment = Alignment.Center
        ) {
                Text(
                        text = text,
                        color = if (isDarkMode) Color.White else Color.Black,
                        fontSize = with(density) { (if (isSelected) 13.dp else 11.dp).toSp() },
                        fontWeight = if (isSelected) FontWeight.Medium else FontWeight.Normal,
                        modifier = Modifier.alpha(if (isSelected) 1f else 0.45f)
                )
        }
}

/**
 * 选中格的底色。
 *
 * 不能用 PresetColor.shallowLight（是白色 0.95），在浅色底板上等于看不见；
 * 这里统一用「向背景反方向叠一层」的做法，深浅两个主题都能显出选中态。
 */
private fun selectedBackColor(isDarkMode: Boolean, isHighContrastPreferred: Boolean): Color = if (isDarkMode) {
        Color.White.copy(alpha = if (isHighContrastPreferred) 0.30f else 0.18f)
} else {
        Color.Black.copy(alpha = if (isHighContrastPreferred) 0.18f else 0.10f)
}
