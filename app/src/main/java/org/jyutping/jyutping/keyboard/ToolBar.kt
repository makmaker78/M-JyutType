package org.jyutping.jyutping.keyboard

import android.view.HapticFeedbackConstants
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.unit.dp
import org.jyutping.jyutping.JyutpingInputMethodService
import org.jyutping.jyutping.R
import org.jyutping.jyutping.feedback.SoundEffect
import org.jyutping.jyutping.models.KeyboardForm

@Composable
fun ToolBar() {
        // 工具列一行要放 8 个元素（含撤回键），尺寸整体收一档：
        // 5 个图标键 34dp + 中英切换 56dp + 撤回 40dp + 简繁 40dp = 306dp，
        // 360dp 窄屏上仍有富余，不会互相挤压。
        val buttonSize = 34.dp
        val iconSize = 20.dp
        val inputMethodModeSwitchWidth = 56.dp
        val undoButtonSize = 40.dp
        val scriptSwitchWidth = 40.dp
        val interactionSource = remember { MutableInteractionSource() }
        var isUndoPressed by remember { mutableStateOf(false) }
        val view = LocalView.current
        val context = LocalContext.current as JyutpingInputMethodService
        val isDarkMode by context.isDarkMode.collectAsState()
        val iconTint: Color = if (isDarkMode) Color.White else Color.Black
        val pressedBackColor: Color = if (isDarkMode) Color.White.copy(alpha = 0.14f) else Color.Black.copy(alpha = 0.07f)
        Row(
                modifier = Modifier
                        .fillMaxWidth()
                        .fillMaxHeight(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
        ) {
                IconButton(
                        onClick = {
                                context.audioFeedback(SoundEffect.Click)
                                context.hapticFeedback(view, HapticFeedbackConstants.VIRTUAL_KEY)
                                context.transformTo(KeyboardForm.Settings)
                        },
                        modifier = Modifier.size(buttonSize)
                ) {
                        Icon(
                                imageVector = ImageVector.vectorResource(id = R.drawable.button_settings),
                                contentDescription = null,
                                modifier = Modifier.size(iconSize),
                                tint = iconTint
                        )
                }
                IconButton(
                        onClick = {
                                context.audioFeedback(SoundEffect.Click)
                                context.hapticFeedback(view, HapticFeedbackConstants.VIRTUAL_KEY)
                                context.transformTo(KeyboardForm.LayoutPicker)
                        },
                        modifier = Modifier.size(buttonSize)
                ) {
                        Icon(
                                imageVector = ImageVector.vectorResource(id = R.drawable.icon_keyboard),
                                contentDescription = null,
                                modifier = Modifier.size(24.dp),
                                tint = iconTint
                        )
                }
                IconButton(
                        onClick = {
                                context.audioFeedback(SoundEffect.Click)
                                context.hapticFeedback(view, HapticFeedbackConstants.VIRTUAL_KEY)
                                context.transformTo(KeyboardForm.EmojiBoard)
                        },
                        modifier = Modifier.size(buttonSize)
                ) {
                        Icon(
                                imageVector = ImageVector.vectorResource(id = R.drawable.button_emoji),
                                contentDescription = null,
                                modifier = Modifier.size(iconSize),
                                tint = iconTint
                        )
                }
                Box(
                        modifier = Modifier
                                .clickable(interactionSource = interactionSource, indication = null) {
                                        context.audioFeedback(SoundEffect.Click)
                                        context.hapticFeedback(view, HapticFeedbackConstants.VIRTUAL_KEY)
                                        context.toggleInputMethodMode()
                                }
                                .width(inputMethodModeSwitchWidth)
                                .fillMaxHeight(),
                        contentAlignment = Alignment.Center
                ) {
                        InputMethodModeSwitch(totalWidth = inputMethodModeSwitchWidth)
                }
                IconButton(
                        onClick = {
                                context.audioFeedback(SoundEffect.Click)
                                context.hapticFeedback(view, HapticFeedbackConstants.VIRTUAL_KEY)
                                context.transformTo(KeyboardForm.EditingPanel)
                        },
                        modifier = Modifier.size(buttonSize)
                ) {
                        Icon(
                                imageVector = ImageVector.vectorResource(id = R.drawable.button_editing),
                                contentDescription = null,
                                modifier = Modifier.size(24.dp),
                                tint = iconTint
                        )
                }
                // 撤回键：轻点退回上一步；下拉浅档再退一步、深档批量撤回（绿色浮标）。
                // 轻点与下拉由同一个 pointerInput 处理，不再和 clickable 抢事件，
                // 避免「下拉撤回」和「抬手又触发一次轻点撤回」的双重触发。
                Box(
                        modifier = Modifier
                                .size(undoButtonSize)
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (isUndoPressed) pressedBackColor else Color.Transparent)
                                .undoDownSwipe(
                                        service = context,
                                        view = view,
                                        onPressChange = { pressed -> isUndoPressed = pressed },
                                        onTap = {
                                                context.audioFeedback(SoundEffect.Click)
                                                context.hapticFeedback(view, HapticFeedbackConstants.VIRTUAL_KEY)
                                                context.undoLastStep()
                                        }
                                ),
                        contentAlignment = Alignment.Center
                ) {
                        Icon(
                                imageVector = ImageVector.vectorResource(id = R.drawable.icon_undo),
                                contentDescription = null,
                                modifier = Modifier.size(iconSize),
                                tint = iconTint
                        )
                }
                Box(
                        modifier = Modifier
                                .clickable(interactionSource = interactionSource, indication = null) {
                                        context.audioFeedback(SoundEffect.Click)
                                        context.hapticFeedback(view, HapticFeedbackConstants.VIRTUAL_KEY)
                                        context.toggleCharacterScriptVariant()
                                }
                                .width(scriptSwitchWidth)
                                .fillMaxHeight(),
                        contentAlignment = Alignment.Center
                ) {
                        CharacterSetSwitch()
                }
                IconButton(
                        onClick = {
                                context.audioFeedback(SoundEffect.Click)
                                context.hapticFeedback(view, HapticFeedbackConstants.VIRTUAL_KEY)
                                context.dismissKeyboard()
                        },
                        modifier = Modifier.size(buttonSize)
                ) {
                        Icon(
                                imageVector = ImageVector.vectorResource(id = R.drawable.button_dismiss_keyboard),
                                contentDescription = null,
                                modifier = Modifier.padding(bottom = 1.dp).size(22.dp),
                                tint = iconTint
                        )
                }
        }
}
