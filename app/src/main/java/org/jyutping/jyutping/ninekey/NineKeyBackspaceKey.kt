package org.jyutping.jyutping.ninekey

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.unit.dp
import org.jyutping.jyutping.JyutpingInputMethodService
import org.jyutping.jyutping.R
import org.jyutping.jyutping.keyboard.BackspaceSwipeOverlay
import org.jyutping.jyutping.keyboard.backspaceGesture
import org.jyutping.jyutping.keyboard.rememberBackspaceGestureState
import org.jyutping.jyutping.presets.PresetColor
import org.jyutping.jyutping.presets.PresetConstant
import org.jyutping.jyutping.utilities.ToolBox

@Composable
fun NineKeyBackspaceKey(modifier: Modifier) {
        val view = LocalView.current
        val context = LocalContext.current as JyutpingInputMethodService
        val isDarkMode by context.isDarkMode.collectAsState()
        val isHighContrastPreferred by context.isHighContrastPreferred.collectAsState()
        val gestureState = rememberBackspaceGestureState()
        val isActive: Boolean = gestureState.isPressing || gestureState.isDragging || gestureState.isLongPressing
        val iconTint: Color = when {
                gestureState.isClearing -> PresetColor.red
                gestureState.isArmed -> PresetColor.orange
                isDarkMode -> Color.White
                else -> Color.Black
        }
        val keyShape = RoundedCornerShape(PresetConstant.largeKeyCornerRadius.dp)
        Box(
                modifier = modifier
                        .backspaceGesture(service = context, view = view, state = gestureState)
                        .fillMaxSize()
                        .padding(if (isActive) 1.dp else 3.dp)
                        .border(
                                width = 1.dp,
                                color = ToolBox.keyBorderColor(isDarkMode, isHighContrastPreferred),
                                shape = keyShape
                        )
                        .background(
                                color = ToolBox.actionKeyBackColor(isDarkMode, isHighContrastPreferred, isPressing = isActive),
                                shape = keyShape
                        ),
                contentAlignment = Alignment.Center
        ) {
                Icon(
                        imageVector = ImageVector.vectorResource(id = if (isActive) R.drawable.key_backspacing else R.drawable.key_backspace),
                        contentDescription = null,
                        modifier = Modifier.size(22.dp),
                        tint = iconTint
                )
                // 左右滑动时整键染色 + 方向箭头 + 档位进度
                BackspaceSwipeOverlay(
                        mode = gestureState.mode,
                        progress = gestureState.progress,
                        shape = keyShape
                )
        }
}
