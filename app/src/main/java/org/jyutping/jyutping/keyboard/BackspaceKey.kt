package org.jyutping.jyutping.keyboard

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
import org.jyutping.jyutping.presets.PresetColor
import org.jyutping.jyutping.presets.PresetConstant
import org.jyutping.jyutping.utilities.ToolBox

@Composable
fun BackspaceKey(modifier: Modifier) {
        val view = LocalView.current
        val context = LocalContext.current as JyutpingInputMethodService
        val keyboardInterface by context.keyboardInterface.collectAsState()
        val wideKeys = LocalWideKeyStyle.current
        val horizontalPadding = if (wideKeys) 2.dp else keyboardInterface.keyHorizontalPadding
        val verticalPadding = if (wideKeys) 4.dp else keyboardInterface.keyVerticalPadding
        val isDarkMode by context.isDarkMode.collectAsState()
        val isHighContrastPreferred by context.isHighContrastPreferred.collectAsState()
        val isHistoryClearArmed by context.clearHistoryArmed.collectAsState()
        val gestureState = rememberBackspaceGestureState()
        val isActive: Boolean = gestureState.isPressing || gestureState.isDragging || gestureState.isLongPressing
        val iconTint: Color = when {
                isHistoryClearArmed -> PresetColor.red
                gestureState.isClearing -> PresetColor.red
                gestureState.isArmed -> PresetColor.orange
                isDarkMode -> Color.White
                else -> Color.Black
        }
        val keyShape = RoundedCornerShape(PresetConstant.keyCornerRadius.dp)
        Box(
                modifier = modifier
                        .backspaceGesture(service = context, view = view, state = gestureState)
                        .padding(horizontal = horizontalPadding, vertical = verticalPadding)
                        .border(
                                width = 1.dp,
                                color = ToolBox.keyBorderColor(isDarkMode, isHighContrastPreferred),
                                shape = keyShape
                        )
                        .background(
                                color = ToolBox.actionKeyBackColor(isDarkMode, isHighContrastPreferred, isPressing = isActive),
                                shape = keyShape
                        )
                        .fillMaxSize(),
                contentAlignment = Alignment.Center
        ) {
                Icon(
                        imageVector = ImageVector.vectorResource(id = if (isActive) R.drawable.key_backspacing else R.drawable.key_backspace),
                        contentDescription = null,
                        modifier = Modifier.size(22.dp),
                        tint = iconTint
                )
                // 左右滑动时整键染色 + 方向箭头 + 档位进度，覆盖在图标之上
                BackspaceSwipeOverlay(
                        mode = gestureState.mode,
                        progress = gestureState.progress,
                        shape = keyShape
                )
        }
}
