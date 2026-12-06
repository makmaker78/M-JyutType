package org.jyutping.jyutping.keyboard

import android.view.HapticFeedbackConstants
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.jyutping.jyutping.JyutpingInputMethodService
import org.jyutping.jyutping.R
import org.jyutping.jyutping.feedback.SoundEffect
import org.jyutping.jyutping.presets.PresetConstant
import org.jyutping.jyutping.utilities.ToolBox

/**
 * 主键盘专用「换行」键。
 *
 * 与 [ReturnKey] 的分工：ReturnKey 跟随输入框的 IME action（搜索/发送/完成），
 * 并且拼音缓冲时会先确认候选；本键只做一件事——插入一个换行符，
 * 不受 IME action 影响，保证聊天框里随时能换行。
 *
 * @param large 九宫格使用大圆角与大图标，和九键右侧功能列保持一致的观感。
 */
@Composable
fun NewLineKey(modifier: Modifier, large: Boolean = false) {
        val view = LocalView.current
        val context = LocalContext.current as JyutpingInputMethodService
        val keyboardInterface by context.keyboardInterface.collectAsState()
        val isDarkMode by context.isDarkMode.collectAsState()
        val isHighContrastPreferred by context.isHighContrastPreferred.collectAsState()
        var isPressing by remember { mutableStateOf(false) }
        val wideKeys = LocalWideKeyStyle.current
        val keyShape = RoundedCornerShape(
                if (large) PresetConstant.largeKeyCornerRadius.dp else PresetConstant.keyCornerRadius.dp
        )
        val horizontalPadding: Dp = when {
                large -> 3.dp
                wideKeys -> 2.dp
                else -> keyboardInterface.keyHorizontalPadding
        }
        val verticalPadding: Dp = when {
                large -> 3.dp
                wideKeys -> 4.dp
                else -> keyboardInterface.keyVerticalPadding
        }
        Box(
                modifier = modifier
                        .pointerInput(Unit) {
                                detectTapGestures(
                                        onPress = {
                                                isPressing = true
                                                context.audioFeedback(SoundEffect.Return)
                                                context.hapticFeedback(view, HapticFeedbackConstants.CONFIRM)
                                                context.insertNewLine()
                                                try {
                                                        tryAwaitRelease()
                                                } finally {
                                                        isPressing = false
                                                }
                                        }
                                )
                        }
                        .padding(horizontal = horizontalPadding, vertical = verticalPadding)
                        .border(
                                width = 1.dp,
                                color = ToolBox.keyBorderColor(isDarkMode, isHighContrastPreferred),
                                shape = keyShape
                        )
                        .background(
                                color = ToolBox.actionKeyBackColor(isDarkMode, isHighContrastPreferred, isPressing),
                                shape = keyShape
                        )
                        .fillMaxSize(),
                contentAlignment = Alignment.Center
        ) {
                Column(
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally
                ) {
                        Icon(
                                imageVector = ImageVector.vectorResource(id = R.drawable.key_return),
                                contentDescription = null,
                                modifier = Modifier.size(if (large) 20.dp else 18.dp),
                                tint = if (isDarkMode) Color.White else Color.Black
                        )
                        Text(
                                text = "换行",
                                color = if (isDarkMode) Color.White else Color.Black,
                                fontSize = if (large) 11.sp else 10.sp
                        )
                }
        }
}
