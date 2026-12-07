package org.jyutping.jyutping.ninekey

import android.view.HapticFeedbackConstants
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.jyutping.jyutping.JyutpingInputMethodService
import org.jyutping.jyutping.R
import org.jyutping.jyutping.feedback.SoundEffect
import org.jyutping.jyutping.presets.PresetConstant
import org.jyutping.jyutping.utilities.ToolBox

@Composable
fun NineKeyReturnKey(modifier: Modifier, large: Boolean = false) {
        val view = LocalView.current
        val context = LocalContext.current as JyutpingInputMethodService
        val isDarkMode by context.isDarkMode.collectAsState()
        val isHighContrastPreferred by context.isHighContrastPreferred.collectAsState()
        val keyText by context.returnKeyText.collectAsState()
        var isPressing by remember { mutableStateOf(false) }
        val keyShape = RoundedCornerShape(PresetConstant.largeKeyCornerRadius.dp)
        val density = LocalDensity.current
        // 放大態（佔右下兩格）固定顯示「確認」：這一格足夠大，
        // 不再需要跟著輸入框的 IME action 換文案或圖示，一眼就能認出是提交鍵。
        val displayText: String? = if (large) stringResource(id = R.string.keyboard_return_confirm) else keyText
        Box(
                modifier = modifier
                        .pointerInput(Unit) {
                                detectTapGestures(
                                        onPress = {
                                                isPressing = true
                                                context.audioFeedback(SoundEffect.Return)
                                                context.hapticFeedback(view, HapticFeedbackConstants.CONFIRM)
                                                context.performReturn()
                                                try {
                                                        tryAwaitRelease()
                                                } finally {
                                                        isPressing = false
                                                }
                                        }
                                )
                        }
                        .fillMaxSize()
                        .padding(if (isPressing) 1.dp else 3.dp)
                        .border(
                                width = 1.dp,
                                color = ToolBox.keyBorderColor(isDarkMode, isHighContrastPreferred),
                                shape = keyShape
                        )
                        .background(
                                color = ToolBox.actionKeyBackColor(isDarkMode, isHighContrastPreferred, isPressing),
                                shape = keyShape
                        ),
                contentAlignment = Alignment.Center
        ) {
                if (displayText == null) {
                        Icon(
                                imageVector = ImageVector.vectorResource(id = R.drawable.key_return),
                                contentDescription = null,
                                modifier = Modifier.size(22.dp),
                                tint = if (isDarkMode) Color.White else Color.Black
                        )
                } else {
                        Text(
                                text = displayText ?: "return",
                                color = if (isDarkMode) Color.White else Color.Black,
                                fontSize = if (large) 18.sp else with(density) { 15.dp.toSp() },
                        )
                }
        }
}
