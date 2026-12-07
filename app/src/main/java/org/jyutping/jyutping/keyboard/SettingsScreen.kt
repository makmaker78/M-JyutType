package org.jyutping.jyutping.keyboard

import android.os.Build
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.outlined.DeleteForever
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material.icons.outlined.FileUpload
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Keyboard
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Topic
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonColors
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ButtonGroup
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberSliderState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.jyutping.jyutping.BuildConfig
import org.jyutping.jyutping.CharacterStandard
import org.jyutping.jyutping.JyutpingInputMethodService
import org.jyutping.jyutping.cangjie.CangjieVariant
import org.jyutping.jyutping.R
import org.jyutping.jyutping.extensions.negative
import org.jyutping.jyutping.feedback.SoundEffect
import org.jyutping.jyutping.memory.InputMemoryHelper
import org.jyutping.jyutping.models.InputKeyStyle
import org.jyutping.jyutping.models.KeyboardForm
import org.jyutping.jyutping.models.PreferredInputMode
import org.jyutping.jyutping.presets.AltPresetColor
import org.jyutping.jyutping.presets.PresetColor
import org.jyutping.jyutping.utilities.InterfaceLanguage
import java.util.Locale
import kotlin.math.roundToInt
import kotlin.time.Duration.Companion.milliseconds

/** 设置页的四个分区；首页负责跳转，其余为二级页。 */
private enum class SettingsPage {
        Main,
        Keyboard,
        Typing,
        Candidates,
        About
}

@Composable
fun SettingsScreen(height: Dp) {
        val view: View = LocalView.current
        val context = LocalContext.current as JyutpingInputMethodService
        val isDarkMode by context.isDarkMode.collectAsState()
        val isAudioFeedbackOn by context.isAudioFeedbackOn.collectAsState()
        val isHapticFeedbackOn by context.isHapticFeedbackOn.collectAsState()
        val useDedicatedNumberPad by context.useDedicatedNumberPad.collectAsState()
        val useDedicatedStrokeLayout by context.useDedicatedStrokeLayout.collectAsState()
        val cangjieVariant by context.cangjieVariant.collectAsState()
        val needsNumberRow by context.needsNumberRow.collectAsState()
        val showLowercaseKeys by context.showLowercaseKeys.collectAsState()
        val previewKeyText by context.previewKeyText.collectAsState()
        val isHighContrastPreferred by context.isHighContrastPreferred.collectAsState()
        val needsInputModeSwitchKey by context.needsInputModeSwitchKey.collectAsState()
        val needsLeftKey by context.needsLeftKey.collectAsState()
        val needsRightKey by context.needsRightKey.collectAsState()
        val keyHeightOffset by context.keyHeightOffset.collectAsState()
        val keyHeightSliderState = rememberSliderState(value = keyHeightOffset.toFloat(), steps = 13, trackRange = (-7f..7f))
        val extraBottomPadding by context.extraBottomPadding.collectAsState()
        val inputKeyStyle by context.inputKeyStyle.collectAsState()
        val preferredInputMode by context.preferredInputMode.collectAsState()
        val commentStyle by context.commentStyle.collectAsState()
        val preferredTraditionalStandard by context.preferredTraditionalStandard.collectAsState()
        val isEmojiSuggestionsOn by context.isEmojiSuggestionsOn.collectAsState()
        val isEnglishSuggestionsOn by context.isEnglishSuggestionsOn.collectAsState()
        val isInputMemoryOn by context.isInputMemoryOn.collectAsState()
        val isAutoLexiconUpdateOn by context.isAutoLexiconUpdateOn.collectAsState()
        val isWifiOnlyLexiconUpdateOn by context.isWifiOnlyLexiconUpdateOn.collectAsState()
        val backspaceSwipeSensitivity by context.backspaceSwipeSensitivity.collectAsState()
        val isToneShortcutOn by context.toneShortcutEnabled.collectAsState()
        val isScriptSwitchKeyVisible by context.isScriptSwitchKeyVisible.collectAsState()
        val isSimplifiedPreferred by context.isSimplifiedPreferred.collectAsState()
        val isClearHistoryOnSecondSwipe by context.isClearHistoryOnSecondSwipeEnabled.collectAsState()
        val isUndoStackClearedNoticeOn by context.isUndoStackClearedNoticeEnabled.collectAsState()
        val isInterfaceTraditional by InterfaceLanguage.isTraditional.collectAsState()
        val isTransferringMemory by InputMemoryHelper.shared(context).isTransferring.collectAsState()
        var isTryingToClearInputMemory by remember { mutableStateOf(false) }
        var page by remember { mutableStateOf(SettingsPage.Main) }
        val coroutineScope = rememberCoroutineScope()

        val tintColor: Color = if (isDarkMode) Color.White else Color.Black
        val backColor: Color = if (isDarkMode) Color.Black else Color.White
        val accentColor: Color = MaterialTheme.colorScheme.primary
        val iconContainerColor: Color = accentColor.copy(alpha = if (isDarkMode) 0.22f else 0.12f)
        val buttonColors: ButtonColors = if (isDarkMode) {
                ButtonDefaults.buttonColors(containerColor = Color.Black, contentColor = Color.White)
        } else {
                ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color.Black)
        }
        val destructiveButtonColors: ButtonColors = if (isDarkMode) {
                ButtonDefaults.buttonColors(containerColor = Color.Black, contentColor = Color.Red)
        } else {
                ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color.Red)
        }
        val onHaptic: Int = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) HapticFeedbackConstants.TOGGLE_ON else HapticFeedbackConstants.VIRTUAL_KEY
        val offHaptic: Int = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) HapticFeedbackConstants.TOGGLE_OFF else HapticFeedbackConstants.VIRTUAL_KEY
        val version: String by lazy { BuildConfig.VERSION_NAME + " (" + BuildConfig.VERSION_CODE + ")" }

        fun goTo(target: SettingsPage) {
                context.audioFeedback(SoundEffect.Click)
                view.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                page = target
        }

        fun goBack() {
                context.audioFeedback(SoundEffect.Back)
                view.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                if (page == SettingsPage.Main) {
                        context.transformTo(KeyboardForm.Primary)
                } else {
                        page = SettingsPage.Main
                }
        }

        val pageTitle: Int = when (page) {
                SettingsPage.Main -> R.string.settings_title
                SettingsPage.Keyboard -> R.string.settings_page_keyboard
                SettingsPage.Typing -> R.string.settings_page_typing
                SettingsPage.Candidates -> R.string.settings_page_candidates
                SettingsPage.About -> R.string.settings_page_about
        }

        val listModifier = Modifier.fillMaxSize()
        val listPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)

        val mainPage: @Composable () -> Unit = {
                LazyColumn(
                        modifier = listModifier,
                        contentPadding = listPadding,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                        item {
                                SettingsNavCard(
                                        icon = Icons.Outlined.Keyboard,
                                        title = stringResource(id = R.string.settings_page_keyboard),
                                        subtitle = stringResource(id = R.string.settings_page_keyboard_subtitle),
                                        tint = tintColor,
                                        iconContainerColor = iconContainerColor,
                                        accentColor = accentColor,
                                        backColor = backColor
                                ) { goTo(SettingsPage.Keyboard) }
                        }
                        item {
                                SettingsNavCard(
                                        icon = Icons.Outlined.Edit,
                                        title = stringResource(id = R.string.settings_page_typing),
                                        subtitle = stringResource(id = R.string.settings_page_typing_subtitle),
                                        tint = tintColor,
                                        iconContainerColor = iconContainerColor,
                                        accentColor = accentColor,
                                        backColor = backColor
                                ) { goTo(SettingsPage.Typing) }
                        }
                        item {
                                SettingsNavCard(
                                        icon = Icons.Outlined.Topic,
                                        title = stringResource(id = R.string.settings_page_candidates),
                                        subtitle = stringResource(id = R.string.settings_page_candidates_subtitle),
                                        tint = tintColor,
                                        iconContainerColor = iconContainerColor,
                                        accentColor = accentColor,
                                        backColor = backColor
                                ) { goTo(SettingsPage.Candidates) }
                        }
                        item {
                                SettingsNavCard(
                                        icon = Icons.Outlined.Info,
                                        title = stringResource(id = R.string.settings_page_about),
                                        subtitle = stringResource(id = R.string.settings_page_about_subtitle),
                                        tint = tintColor,
                                        iconContainerColor = iconContainerColor,
                                        accentColor = accentColor,
                                        backColor = backColor
                                ) { goTo(SettingsPage.About) }
                        }
                        item {
                                Text(
                                        text = stringResource(id = R.string.keyboard_settings_navigation_hint),
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp).alpha(0.6f),
                                        color = tintColor,
                                        style = MaterialTheme.typography.bodySmall
                                )
                        }
                }
        }

        val keyboardPage: @Composable () -> Unit = {
                LazyColumn(
                        modifier = listModifier,
                        contentPadding = listPadding,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                        item {
                                SettingsSection(title = stringResource(id = R.string.settings_section_feedback), tint = tintColor, backColor = backColor) {
                                        SettingsSwitchRow(
                                                title = stringResource(id = R.string.keyboard_settings_keyboard_feedback_audio_switch_title),
                                                icon = Icons.Outlined.Keyboard,
                                                tint = tintColor,
                                                iconContainerColor = iconContainerColor,
                                                accentColor = accentColor,
                                                checked = isAudioFeedbackOn
                                        ) {
                                                view.performHapticFeedback(if (it) onHaptic else offHaptic)
                                                context.updateAudioFeedback(it)
                                        }
                                        SettingsDivider(isDarkMode, isHighContrastPreferred)
                                        SettingsSwitchRow(
                                                title = stringResource(id = R.string.keyboard_settings_keyboard_feedback_haptic_switch_title),
                                                icon = Icons.Outlined.Keyboard,
                                                tint = tintColor,
                                                iconContainerColor = iconContainerColor,
                                                accentColor = accentColor,
                                                checked = isHapticFeedbackOn
                                        ) {
                                                context.audioFeedback(SoundEffect.Click)
                                                context.updateHapticFeedback(it)
                                        }
                                }
                        }
                        item {
                                SettingsSection(title = stringResource(id = R.string.settings_section_reverse_lookup), tint = tintColor, backColor = backColor) {
                                        // 筆畫反查鍵盤形態：關 = 26 鍵筆畫，開 = 九宮格筆畫。
                                        SettingsSwitchRow(
                                                title = stringResource(id = R.string.keyboard_settings_stroke_layout_switch_title),
                                                icon = Icons.Outlined.Keyboard,
                                                tint = tintColor,
                                                iconContainerColor = iconContainerColor,
                                                accentColor = accentColor,
                                                checked = useDedicatedStrokeLayout
                                        ) {
                                                view.performHapticFeedback(if (it) onHaptic else offHaptic)
                                                context.audioFeedback(SoundEffect.Click)
                                                context.updateDedicatedStrokeLayoutUsage(it)
                                        }
                                        SettingsDivider(isDarkMode, isHighContrastPreferred)
                                        // 倉頡 / 速成變體：四選一，決定按 V 反查時走哪張表。
                                        SettingsChoiceRow(
                                                title = stringResource(id = R.string.keyboard_settings_cangjie_variant_header),
                                                options = listOf(
                                                        stringResource(id = R.string.keyboard_settings_cangjie_variant_cangjie5),
                                                        stringResource(id = R.string.keyboard_settings_cangjie_variant_cangjie3),
                                                        stringResource(id = R.string.keyboard_settings_cangjie_variant_quick5),
                                                        stringResource(id = R.string.keyboard_settings_cangjie_variant_quick3)
                                                ),
                                                selectedIndex = when (cangjieVariant) {
                                                        CangjieVariant.Cangjie5 -> 0
                                                        CangjieVariant.Cangjie3 -> 1
                                                        CangjieVariant.Quick5 -> 2
                                                        CangjieVariant.Quick3 -> 3
                                                },
                                                tint = tintColor,
                                                view = view,
                                                context = context
                                        ) { index ->
                                                val variant: CangjieVariant = when (index) {
                                                        0 -> CangjieVariant.Cangjie5
                                                        1 -> CangjieVariant.Cangjie3
                                                        2 -> CangjieVariant.Quick5
                                                        else -> CangjieVariant.Quick3
                                                }
                                                context.updateCangjieVariant(variant)
                                        }
                                }
                        }
                        item {
                                SettingsSection(title = stringResource(id = R.string.settings_section_layout), tint = tintColor, backColor = backColor) {
                                        SettingsSwitchRow(
                                                title = stringResource(id = R.string.keyboard_settings_numeric_layout_switch_title),
                                                icon = Icons.Outlined.Keyboard,
                                                tint = tintColor,
                                                iconContainerColor = iconContainerColor,
                                                accentColor = accentColor,
                                                checked = useDedicatedNumberPad
                                        ) {
                                                context.audioFeedback(SoundEffect.Click)
                                                view.performHapticFeedback(if (it) onHaptic else offHaptic)
                                                context.updateDedicatedNumberPadUsage(it)
                                        }
                                        SettingsDivider(isDarkMode, isHighContrastPreferred)
                                        SettingsSwitchRow(
                                                title = stringResource(id = R.string.keyboard_settings_number_row_switch_title),
                                                icon = Icons.Outlined.Keyboard,
                                                tint = tintColor,
                                                iconContainerColor = iconContainerColor,
                                                accentColor = accentColor,
                                                checked = needsNumberRow
                                        ) {
                                                context.audioFeedback(SoundEffect.Click)
                                                view.performHapticFeedback(if (it) onHaptic else offHaptic)
                                                context.updateNeedsNumberRow(it)
                                        }
                                        SettingsDivider(isDarkMode, isHighContrastPreferred)
                                        SettingsSwitchRow(
                                                title = stringResource(id = R.string.keyboard_settings_show_lowercase_keys_switch_title),
                                                icon = Icons.Outlined.Keyboard,
                                                tint = tintColor,
                                                iconContainerColor = iconContainerColor,
                                                accentColor = accentColor,
                                                checked = showLowercaseKeys
                                        ) {
                                                context.audioFeedback(SoundEffect.Click)
                                                view.performHapticFeedback(if (it) onHaptic else offHaptic)
                                                context.updateShowLowercaseKeys(it)
                                        }
                                        SettingsDivider(isDarkMode, isHighContrastPreferred)
                                        SettingsSwitchRow(
                                                title = stringResource(id = R.string.keyboard_settings_globe_key_switch_title),
                                                icon = Icons.Outlined.Keyboard,
                                                tint = tintColor,
                                                iconContainerColor = iconContainerColor,
                                                accentColor = accentColor,
                                                checked = needsInputModeSwitchKey
                                        ) {
                                                context.audioFeedback(SoundEffect.Click)
                                                view.performHapticFeedback(if (it) onHaptic else offHaptic)
                                                context.updateNeedsInputModeSwitchKey(it)
                                        }
                                        SettingsDivider(isDarkMode, isHighContrastPreferred)
                                        SettingsSwitchRow(
                                                title = stringResource(id = R.string.keyboard_settings_left_key_switch_title),
                                                icon = Icons.Outlined.Keyboard,
                                                tint = tintColor,
                                                iconContainerColor = iconContainerColor,
                                                accentColor = accentColor,
                                                checked = needsLeftKey
                                        ) {
                                                context.audioFeedback(SoundEffect.Click)
                                                view.performHapticFeedback(if (it) onHaptic else offHaptic)
                                                context.updateNeedsLeftKey(it)
                                        }
                                        SettingsDivider(isDarkMode, isHighContrastPreferred)
                                        SettingsSwitchRow(
                                                title = stringResource(id = R.string.keyboard_settings_right_key_switch_title),
                                                icon = Icons.Outlined.Keyboard,
                                                tint = tintColor,
                                                iconContainerColor = iconContainerColor,
                                                accentColor = accentColor,
                                                checked = needsRightKey
                                        ) {
                                                context.audioFeedback(SoundEffect.Click)
                                                view.performHapticFeedback(if (it) onHaptic else offHaptic)
                                                context.updateNeedsRightKey(it)
                                        }
                                }
                        }
                        item {
                                SettingsSection(title = stringResource(id = R.string.settings_section_backspace_swipe), tint = tintColor, backColor = backColor) {
                                        SettingsChoiceRow(
                                                title = stringResource(id = R.string.keyboard_settings_backspace_swipe_sensitivity_title),
                                                options = listOf(
                                                        stringResource(id = R.string.keyboard_settings_backspace_swipe_sensitive),
                                                        stringResource(id = R.string.keyboard_settings_backspace_swipe_standard),
                                                        stringResource(id = R.string.keyboard_settings_backspace_swipe_slow_response)
                                                ),
                                                selectedIndex = (backspaceSwipeSensitivity - 1).coerceIn(0, 2),
                                                tint = tintColor,
                                                view = view,
                                                context = context
                                        ) { index ->
                                                context.updateBackspaceSwipeSensitivity(index + 1)
                                        }
                                        Text(
                                                text = stringResource(id = R.string.keyboard_settings_backspace_swipe_sensitivity_subtitle),
                                                color = tintColor.copy(alpha = 0.6f),
                                                fontSize = 11.sp,
                                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 2.dp)
                                        )
                                        SettingsDivider(isDarkMode, isHighContrastPreferred)
                                        SettingsSwitchRow(
                                                title = stringResource(id = R.string.keyboard_settings_clear_history_second_swipe_title),
                                                icon = Icons.Outlined.Keyboard,
                                                tint = tintColor,
                                                iconContainerColor = iconContainerColor,
                                                accentColor = accentColor,
                                                checked = isClearHistoryOnSecondSwipe
                                        ) {
                                                context.audioFeedback(SoundEffect.Click)
                                                view.performHapticFeedback(if (it) onHaptic else offHaptic)
                                                context.updateClearHistoryOnSecondSwipeEnabled(it)
                                        }
                                        Text(
                                                text = stringResource(id = R.string.keyboard_settings_clear_history_second_swipe_subtitle),
                                                color = tintColor.copy(alpha = 0.6f),
                                                fontSize = 11.sp,
                                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 2.dp)
                                        )
                                        SettingsDivider(isDarkMode, isHighContrastPreferred)
                                        SettingsSwitchRow(
                                                title = stringResource(id = R.string.keyboard_settings_undo_cleared_notice_title),
                                                icon = Icons.Outlined.Keyboard,
                                                tint = tintColor,
                                                iconContainerColor = iconContainerColor,
                                                accentColor = accentColor,
                                                checked = isUndoStackClearedNoticeOn
                                        ) {
                                                context.audioFeedback(SoundEffect.Click)
                                                view.performHapticFeedback(if (it) onHaptic else offHaptic)
                                                context.updateUndoStackClearedNoticeEnabled(it)
                                        }
                                        Text(
                                                text = stringResource(id = R.string.keyboard_settings_undo_cleared_notice_subtitle),
                                                color = tintColor.copy(alpha = 0.6f),
                                                fontSize = 11.sp,
                                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 2.dp)
                                        )
                                }
                        }
                        item {
                                SettingsSection(title = stringResource(id = R.string.settings_section_appearance), tint = tintColor, backColor = backColor) {
                                        SettingsChoiceRow(
                                                title = stringResource(id = R.string.keyboard_settings_interface_script_title),
                                                options = listOf(
                                                        stringResource(id = R.string.keyboard_settings_interface_script_simplified),
                                                        stringResource(id = R.string.keyboard_settings_interface_script_traditional)
                                                ),
                                                selectedIndex = if (isInterfaceTraditional) 1 else 0,
                                                tint = tintColor,
                                                view = view,
                                                context = context
                                        ) { index ->
                                                context.updateInterfaceTraditional(index == 1)
                                        }
                                        Text(
                                                text = stringResource(id = R.string.keyboard_settings_interface_script_subtitle),
                                                color = tintColor.copy(alpha = 0.6f),
                                                fontSize = 11.sp,
                                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 2.dp)
                                        )
                                        SettingsDivider(isDarkMode, isHighContrastPreferred)
                                        SettingsSwitchRow(
                                                title = stringResource(id = R.string.keyboard_settings_key_text_preview_switch_title),
                                                icon = Icons.Outlined.Keyboard,
                                                tint = tintColor,
                                                iconContainerColor = iconContainerColor,
                                                accentColor = accentColor,
                                                checked = previewKeyText
                                        ) {
                                                context.audioFeedback(SoundEffect.Click)
                                                view.performHapticFeedback(if (it) onHaptic else offHaptic)
                                                context.updatePreviewKeyText(it)
                                        }
                                        SettingsDivider(isDarkMode, isHighContrastPreferred)
                                        SettingsSwitchRow(
                                                title = stringResource(id = R.string.keyboard_settings_high_contrast_switch_title),
                                                icon = Icons.Outlined.Keyboard,
                                                tint = tintColor,
                                                iconContainerColor = iconContainerColor,
                                                accentColor = accentColor,
                                                checked = isHighContrastPreferred
                                        ) {
                                                context.audioFeedback(SoundEffect.Click)
                                                view.performHapticFeedback(if (it) onHaptic else offHaptic)
                                                context.updateHighContrast(it)
                                        }
                                        SettingsDivider(isDarkMode, isHighContrastPreferred)
                                        SettingsKeyHeightSlider(
                                                title = stringResource(id = R.string.keyboard_settings_key_height_offset_title),
                                                value = keyHeightOffset,
                                                sliderState = keyHeightSliderState,
                                                tint = tintColor,
                                                backColor = backColor,
                                                view = view,
                                                context = context,
                                                onHaptic = onHaptic
                                        )
                                        SettingsDivider(isDarkMode, isHighContrastPreferred)
                                        SettingsChoiceRow(
                                                title = stringResource(id = R.string.keyboard_settings_bottom_padding_title),
                                                options = listOf(
                                                        stringResource(id = R.string.keyboard_settings_bottom_padding_none),
                                                        stringResource(id = R.string.keyboard_settings_bottom_padding_low),
                                                        stringResource(id = R.string.keyboard_settings_bottom_padding_medium),
                                                        stringResource(id = R.string.keyboard_settings_bottom_padding_high)
                                                ),
                                                selectedIndex = when {
                                                        extraBottomPadding.isNone -> 0
                                                        extraBottomPadding.isLow -> 1
                                                        extraBottomPadding.isMedium -> 2
                                                        else -> 3
                                                },
                                                tint = tintColor,
                                                view = view,
                                                context = context
                                        ) { index ->
                                                context.updateExtraBottomPadding(
                                                        when (index) {
                                                                0 -> ExtraBottomPadding.None
                                                                1 -> ExtraBottomPadding.Low
                                                                2 -> ExtraBottomPadding.Medium
                                                                else -> ExtraBottomPadding.High
                                                        }
                                                )
                                        }
                                }
                        }
                        item {
                                SettingsSection(title = stringResource(id = R.string.settings_section_key_display), tint = tintColor, backColor = backColor) {
                                        SettingsChoiceRow(
                                                title = stringResource(id = R.string.keyboard_settings_input_key_style_title),
                                                options = listOf(
                                                        stringResource(id = R.string.keyboard_settings_input_key_style_none),
                                                        stringResource(id = R.string.keyboard_settings_input_key_style_numbers),
                                                        stringResource(id = R.string.keyboard_settings_input_key_style_symbols)
                                                ),
                                                selectedIndex = when {
                                                        inputKeyStyle.isClear -> 0
                                                        inputKeyStyle.isNumbers -> 1
                                                        else -> 2
                                                },
                                                tint = tintColor,
                                                view = view,
                                                context = context
                                        ) { index ->
                                                context.updateInputKeyStyle(
                                                        when (index) {
                                                                0 -> InputKeyStyle.Clear
                                                                1 -> InputKeyStyle.Numbers
                                                                else -> InputKeyStyle.NumbersAndSymbols
                                                        }
                                                )
                                        }
                                }
                        }
                }
        }

        val typingPage: @Composable () -> Unit = {
                LazyColumn(
                        modifier = listModifier,
                        contentPadding = listPadding,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                        item {
                                SettingsSection(title = stringResource(id = R.string.settings_section_input_mode), tint = tintColor, backColor = backColor) {
                                        SettingsChoiceRow(
                                                title = stringResource(id = R.string.keyboard_settings_preferred_input_mode_title),
                                                options = listOf(
                                                        stringResource(id = R.string.keyboard_settings_preferred_input_mode_cantonese),
                                                        stringResource(id = R.string.keyboard_settings_preferred_input_mode_abc),
                                                        stringResource(id = R.string.keyboard_settings_preferred_input_mode_previous)
                                                ),
                                                selectedIndex = when {
                                                        preferredInputMode.isCantonese -> 0
                                                        preferredInputMode.isABC -> 1
                                                        else -> 2
                                                },
                                                tint = tintColor,
                                                view = view,
                                                context = context
                                        ) { index ->
                                                context.updatePreferredInputMode(
                                                        when (index) {
                                                                0 -> PreferredInputMode.Cantonese
                                                                1 -> PreferredInputMode.ABC
                                                                else -> PreferredInputMode.Previous
                                                        }
                                                )
                                        }
                                        SettingsDivider(isDarkMode, isHighContrastPreferred)
                                        SettingsChoiceRow(
                                                title = stringResource(id = R.string.keyboard_settings_comment_style_title),
                                                options = listOf(
                                                        stringResource(id = R.string.keyboard_settings_comment_style_above),
                                                        stringResource(id = R.string.keyboard_settings_comment_style_below),
                                                        stringResource(id = R.string.keyboard_settings_comment_style_none)
                                                ),
                                                selectedIndex = when {
                                                        commentStyle.isAbove -> 0
                                                        commentStyle.isBelow -> 1
                                                        else -> 2
                                                },
                                                tint = tintColor,
                                                view = view,
                                                context = context
                                        ) { index ->
                                                context.updateCommentStyle(
                                                        when (index) {
                                                                0 -> CommentStyle.AboveCandidates
                                                                1 -> CommentStyle.BelowCandidates
                                                                else -> CommentStyle.NoComments
                                                        }
                                                )
                                        }
                                }
                        }
                        item {
                                SettingsSection(title = stringResource(id = R.string.settings_section_tone_shortcut), tint = tintColor, backColor = backColor) {
                                        SettingsSwitchRow(
                                                title = stringResource(id = R.string.keyboard_settings_tone_shortcut_enabled_title),
                                                icon = Icons.Outlined.Keyboard,
                                                tint = tintColor,
                                                iconContainerColor = iconContainerColor,
                                                accentColor = accentColor,
                                                checked = isToneShortcutOn
                                        ) {
                                                context.audioFeedback(SoundEffect.Click)
                                                view.performHapticFeedback(if (it) onHaptic else offHaptic)
                                                context.updateToneShortcutEnabled(it)
                                        }
                                        Text(
                                                text = stringResource(id = R.string.keyboard_settings_tone_shortcut_enabled_subtitle),
                                                color = tintColor.copy(alpha = 0.6f),
                                                fontSize = 11.sp,
                                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 2.dp)
                                        )
                                        if (isToneShortcutOn) {
                                                Text(
                                                        text = stringResource(id = R.string.keyboard_settings_tone_shortcut_mode_subtitle),
                                                        color = tintColor.copy(alpha = 0.6f),
                                                        fontSize = 11.sp,
                                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 2.dp)
                                                )
                                        }
                                }
                        }
                        item {
                                SettingsSection(title = stringResource(id = R.string.settings_section_character_set), tint = tintColor, backColor = backColor) {
                                        SettingsChoiceRow(
                                                title = stringResource(id = R.string.keyboard_settings_default_script_title),
                                                options = listOf(
                                                        stringResource(id = R.string.keyboard_settings_default_script_simplified),
                                                        stringResource(id = R.string.keyboard_settings_default_script_traditional)
                                                ),
                                                selectedIndex = if (isSimplifiedPreferred) 0 else 1,
                                                tint = tintColor,
                                                view = view,
                                                context = context
                                        ) { index ->
                                                context.updateSimplifiedPreferred(index == 0)
                                        }
                                        Text(
                                                text = stringResource(id = R.string.keyboard_settings_default_script_subtitle),
                                                color = tintColor.copy(alpha = 0.6f),
                                                fontSize = 11.sp,
                                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 2.dp)
                                        )
                                        SettingsDivider(isDarkMode, isHighContrastPreferred)
                                        SettingsSwitchRow(
                                                title = stringResource(id = R.string.keyboard_settings_script_switch_visible_title),
                                                icon = Icons.Outlined.Keyboard,
                                                tint = tintColor,
                                                iconContainerColor = iconContainerColor,
                                                accentColor = accentColor,
                                                checked = isScriptSwitchKeyVisible
                                        ) {
                                                context.audioFeedback(SoundEffect.Click)
                                                view.performHapticFeedback(if (it) onHaptic else offHaptic)
                                                context.updateScriptSwitchKeyVisible(it)
                                        }
                                        SettingsDivider(isDarkMode, isHighContrastPreferred)
                                        val standards = listOf(
                                                R.string.keyboard_settings_traditional_character_standard_option1_preset to CharacterStandard.Preset,
                                                R.string.keyboard_settings_traditional_character_standard_option6_hongkong to CharacterStandard.HongKong,
                                                R.string.keyboard_settings_traditional_character_standard_option7_taiwan to CharacterStandard.Taiwan,
                                                R.string.keyboard_settings_traditional_character_standard_option8_prc to CharacterStandard.PrcGeneral,
                                                R.string.keyboard_settings_traditional_character_standard_option9_abp to CharacterStandard.AncientBooksPublishing,
                                                R.string.keyboard_settings_traditional_character_standard_option3_inherited to CharacterStandard.Inherited
                                        )
                                        standards.forEachIndexed { index, entry ->
                                                if (index > 0) {
                                                        SettingsDivider(isDarkMode, isHighContrastPreferred)
                                                }
                                                SettingsRadioRow(
                                                        title = stringResource(id = entry.first),
                                                        selected = preferredTraditionalStandard == entry.second,
                                                        tint = tintColor,
                                                        accentColor = accentColor
                                                ) {
                                                        context.audioFeedback(SoundEffect.Click)
                                                        view.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                                                        context.updatePreferredTraditionalStandard(entry.second)
                                                }
                                        }
                                }
                                Text(
                                        text = stringResource(id = R.string.keyboard_settings_traditional_character_standard_footer),
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp).alpha(0.7f),
                                        color = tintColor,
                                        style = MaterialTheme.typography.bodySmall
                                )
                        }
                }
        }

        val candidatesPage: @Composable () -> Unit = {
                LazyColumn(
                        modifier = listModifier,
                        contentPadding = listPadding,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                        item {
                                SettingsSection(title = stringResource(id = R.string.settings_section_suggestions), tint = tintColor, backColor = backColor) {
                                        SettingsSwitchRow(
                                                title = stringResource(id = R.string.keyboard_settings_emoji_switch_title),
                                                icon = Icons.Outlined.Info,
                                                tint = tintColor,
                                                iconContainerColor = iconContainerColor,
                                                accentColor = accentColor,
                                                checked = isEmojiSuggestionsOn
                                        ) {
                                                context.audioFeedback(SoundEffect.Click)
                                                view.performHapticFeedback(if (it) onHaptic else offHaptic)
                                                context.updateEmojiSuggestionsState(it)
                                        }
                                        SettingsDivider(isDarkMode, isHighContrastPreferred)
                                        SettingsSwitchRow(
                                                title = stringResource(id = R.string.keyboard_settings_english_suggestions_switch_title),
                                                icon = Icons.Outlined.Info,
                                                tint = tintColor,
                                                iconContainerColor = iconContainerColor,
                                                accentColor = accentColor,
                                                checked = isEnglishSuggestionsOn
                                        ) {
                                                context.audioFeedback(SoundEffect.Click)
                                                view.performHapticFeedback(if (it) onHaptic else offHaptic)
                                                context.updateEnglishSuggestionsState(it)
                                        }
                                }
                        }
                        item {
                                SettingsSection(title = stringResource(id = R.string.settings_section_input_memory), tint = tintColor, backColor = backColor) {
                                        SettingsSwitchRow(
                                                title = stringResource(id = R.string.keyboard_settings_input_memory_switch_title),
                                                icon = Icons.Outlined.Topic,
                                                tint = tintColor,
                                                iconContainerColor = iconContainerColor,
                                                accentColor = accentColor,
                                                checked = isInputMemoryOn
                                        ) {
                                                context.audioFeedback(SoundEffect.Click)
                                                view.performHapticFeedback(if (it) onHaptic else offHaptic)
                                                context.updateInputMemoryState(it)
                                        }
                                        SettingsDivider(isDarkMode, isHighContrastPreferred)
                                        Row(
                                                modifier = Modifier
                                                        .fillMaxWidth()
                                                        .padding(horizontal = 10.dp, vertical = 6.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                        ) {
                                                SettingsActionRow(
                                                        icon = Icons.Outlined.DeleteForever,
                                                        text = if (isTryingToClearInputMemory) stringResource(id = R.string.keyboard_settings_clear_input_memory_message) else stringResource(id = R.string.keyboard_settings_clear_input_memory),
                                                        tint = Color.Red,
                                                        enable = isTransferringMemory.negative && isTryingToClearInputMemory.not(),
                                                        modifier = Modifier.weight(1f)
                                                ) {
                                                        context.audioFeedback(SoundEffect.Delete)
                                                        view.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                                                        isTryingToClearInputMemory = true
                                                }
                                                if (isTryingToClearInputMemory) {
                                                        TextButton(
                                                                onClick = {
                                                                        context.audioFeedback(SoundEffect.Delete)
                                                                        view.performHapticFeedback(HapticFeedbackConstants.CONFIRM)
                                                                        if (isTransferringMemory.negative) {
                                                                                context.clearInputMemory()
                                                                        }
                                                                        coroutineScope.launch {
                                                                                delay(1000L.milliseconds) // 1s
                                                                                isTryingToClearInputMemory = false
                                                                        }
                                                                },
                                                                enabled = isTransferringMemory.negative,
                                                                colors = destructiveButtonColors
                                                        ) {
                                                                Text(text = stringResource(id = R.string.keyboard_settings_clear_input_memory_confirm))
                                                        }
                                                        TextButton(
                                                                onClick = {
                                                                        context.audioFeedback(SoundEffect.Click)
                                                                        view.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                                                                        coroutineScope.launch {
                                                                                delay(300L.milliseconds) // 0.3s
                                                                                isTryingToClearInputMemory = false
                                                                        }
                                                                }
                                                        ) {
                                                                Text(text = stringResource(id = R.string.keyboard_settings_clear_input_memory_cancel))
                                                        }
                                                }
                                        }
                                        SettingsDivider(isDarkMode, isHighContrastPreferred)
                                        SettingsActionRow(
                                                icon = Icons.Outlined.FileUpload,
                                                text = stringResource(id = R.string.input_memory_export_button),
                                                tint = tintColor,
                                                enable = isTransferringMemory.negative
                                        ) { context.openMemoryScreen() }
                                        SettingsDivider(isDarkMode, isHighContrastPreferred)
                                        SettingsActionRow(
                                                icon = Icons.Outlined.FileDownload,
                                                text = stringResource(id = R.string.input_memory_import_button),
                                                tint = tintColor,
                                                enable = isTransferringMemory.negative
                                        ) { context.openMemoryScreen() }
                                }
                        }
                        item {
                                SettingsSection(title = stringResource(id = R.string.settings_section_lexicon_update), tint = tintColor, backColor = backColor) {
                                        SettingsSwitchRow(
                                                title = stringResource(id = R.string.keyboard_settings_auto_lexicon_update_title),
                                                icon = Icons.Outlined.Schedule,
                                                tint = tintColor,
                                                iconContainerColor = iconContainerColor,
                                                accentColor = accentColor,
                                                checked = isAutoLexiconUpdateOn
                                        ) {
                                                context.audioFeedback(SoundEffect.Click)
                                                view.performHapticFeedback(if (it) onHaptic else offHaptic)
                                                context.updateAutoLexiconUpdateState(it)
                                        }
                                        SettingsDivider(isDarkMode, isHighContrastPreferred)
                                        SettingsSwitchRow(
                                                title = stringResource(id = R.string.keyboard_settings_wifi_only_lexicon_update_title),
                                                icon = Icons.Outlined.Public,
                                                tint = tintColor,
                                                iconContainerColor = iconContainerColor,
                                                accentColor = accentColor,
                                                checked = isWifiOnlyLexiconUpdateOn
                                        ) {
                                                context.audioFeedback(SoundEffect.Click)
                                                view.performHapticFeedback(if (it) onHaptic else offHaptic)
                                                context.updateWifiOnlyLexiconUpdateState(it)
                                        }
                                        SettingsDivider(isDarkMode, isHighContrastPreferred)
                                        SettingsActionRow(
                                                icon = Icons.Outlined.FileDownload,
                                                text = stringResource(id = R.string.keyboard_settings_check_lexicon_update_now),
                                                tint = tintColor,
                                                enable = true
                                        ) {
                                                context.audioFeedback(SoundEffect.Click)
                                                view.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                                                context.checkLexiconUpdateNow()
                                        }
                                }
                        }
                }
        }

        val aboutPage: @Composable () -> Unit = {
                LazyColumn(
                        modifier = listModifier,
                        contentPadding = listPadding,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                        item {
                                SettingsSection(title = stringResource(id = R.string.settings_section_general), tint = tintColor, backColor = backColor) {
                                        Row(
                                                modifier = Modifier
                                                        .fillMaxWidth()
                                                        .padding(horizontal = 12.dp, vertical = 12.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                        ) {
                                                Text(
                                                        text = stringResource(id = R.string.about_label_version),
                                                        color = tintColor,
                                                        style = MaterialTheme.typography.bodyMedium,
                                                        modifier = Modifier.weight(1f)
                                                )
                                                SelectionContainer {
                                                        Column(horizontalAlignment = Alignment.End) {
                                                                Text(text = version, color = tintColor.copy(alpha = 0.75f), style = MaterialTheme.typography.bodySmall)
                                                                Text(
                                                                        text = stringResource(id = R.string.about_modified_by),
                                                                        color = tintColor.copy(alpha = 0.55f),
                                                                        style = MaterialTheme.typography.bodySmall
                                                                )
                                                        }
                                                }
                                        }
                                }
                        }
                }
        }

        Column(
                modifier = Modifier
                        .background(
                                if (isHighContrastPreferred) {
                                        if (isDarkMode) AltPresetColor.emphaticDark else AltPresetColor.emphaticLight
                                } else {
                                        if (isDarkMode) PresetColor.darkBackground else PresetColor.lightBackground
                                }
                        )
                        .systemBarsPadding()
                        .padding(bottom = extraBottomPadding.applyingValue.dp)
                        .height(height)
                        .fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
        ) {
                Row(
                        modifier = Modifier
                                .height(48.dp)
                                .fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                ) {
                        Spacer(modifier = Modifier.width(4.dp))
                        AdvancedIconButton(icon = Icons.Rounded.ArrowUpward) { goBack() }
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                                text = stringResource(id = pageTitle),
                                color = tintColor,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.weight(1f)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        AdvancedIconButton(
                                modifier = Modifier.alpha(0f),
                                icon = ImageVector.vectorResource(id = R.drawable.button_expand),
                                iconSize = 20.dp
                        ) { }
                        Spacer(modifier = Modifier.width(4.dp))
                }
                AnimatedContent(targetState = page) { currentPage ->
                        when (currentPage) {
                                SettingsPage.Main -> mainPage()
                                SettingsPage.Keyboard -> keyboardPage()
                                SettingsPage.Typing -> typingPage()
                                SettingsPage.Candidates -> candidatesPage()
                                SettingsPage.About -> aboutPage()
                        }
                }
        }
}

/* ---------------- 通用设置页组件 ---------------- */

@Composable
private fun SettingsSection(
        title: String,
        tint: Color,
        backColor: Color,
        content: @Composable ColumnScope.() -> Unit
) {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                        text = title,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                        color = tint.copy(alpha = 0.65f),
                        style = MaterialTheme.typography.labelLarge
                )
                Column(
                        modifier = Modifier
                                .background(color = backColor, shape = RoundedCornerShape(16.dp))
                                .fillMaxWidth(),
                        content = content
                )
        }
}

@Composable
private fun SettingsNavCard(
        icon: ImageVector,
        title: String,
        subtitle: String,
        tint: Color,
        iconContainerColor: Color,
        accentColor: Color,
        backColor: Color,
        onClick: () -> Unit
) {
        Row(
                modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 68.dp)
                        .background(color = backColor, shape = RoundedCornerShape(16.dp))
                        .clickable(onClick = onClick)
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
        ) {
                Box(
                        modifier = Modifier
                                .size(38.dp)
                                .background(color = iconContainerColor, shape = RoundedCornerShape(12.dp)),
                        contentAlignment = Alignment.Center
                ) {
                        Icon(imageVector = icon, contentDescription = null, modifier = Modifier.size(20.dp), tint = accentColor)
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                        Text(text = title, color = tint, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                        Text(text = subtitle, color = tint.copy(alpha = 0.6f), style = MaterialTheme.typography.bodySmall)
                }
                Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp).alpha(0.5f),
                        tint = tint
                )
        }
}

@Composable
private fun SettingsRow(
        title: String,
        subtitle: String? = null,
        icon: ImageVector? = null,
        tint: Color,
        iconContainerColor: Color,
        accentColor: Color,
        onClick: (() -> Unit)? = null,
        trailing: @Composable () -> Unit
) {
        Row(
                modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 50.dp)
                        .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
        ) {
                if (icon != null) {
                        Box(
                                modifier = Modifier
                                        .size(30.dp)
                                        .background(color = iconContainerColor, shape = RoundedCornerShape(10.dp)),
                                contentAlignment = Alignment.Center
                        ) {
                                Icon(imageVector = icon, contentDescription = null, modifier = Modifier.size(17.dp), tint = accentColor)
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                }
                Column(modifier = Modifier.weight(1f)) {
                        Text(text = title, color = tint, style = MaterialTheme.typography.bodyMedium)
                        if (subtitle != null) {
                                Text(text = subtitle, color = tint.copy(alpha = 0.6f), style = MaterialTheme.typography.bodySmall)
                        }
                }
                Spacer(modifier = Modifier.width(8.dp))
                trailing()
        }
}

@Composable
private fun SettingsSwitchRow(
        title: String,
        subtitle: String? = null,
        icon: ImageVector? = null,
        tint: Color,
        iconContainerColor: Color,
        accentColor: Color,
        checked: Boolean,
        onCheckedChange: (Boolean) -> Unit
) {
        SettingsRow(
                title = title,
                subtitle = subtitle,
                icon = icon,
                tint = tint,
                iconContainerColor = iconContainerColor,
                accentColor = accentColor
        ) {
                Switch(
                        checked = checked,
                        onCheckedChange = onCheckedChange,
                        thumbContent = { SettingsSwitchThumb(checked) }
                )
        }
}

@Composable
private fun SettingsRadioRow(
        title: String,
        selected: Boolean,
        tint: Color,
        accentColor: Color,
        onClick: () -> Unit
) {
        Row(
                modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 46.dp)
                        .clickable(onClick = onClick)
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
        ) {
                Text(text = title, color = tint, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                Icon(
                        imageVector = Icons.Rounded.Check,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp).alpha(if (selected) 1f else 0f),
                        tint = accentColor
                )
        }
}

@Composable
private fun SettingsChoiceRow(
        title: String,
        options: List<String>,
        selectedIndex: Int,
        tint: Color,
        view: View,
        context: JyutpingInputMethodService,
        onSelect: (Int) -> Unit
) {
        Column(
                modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp)
        ) {
                Text(text = title, color = tint, style = MaterialTheme.typography.bodyMedium)
                Spacer(modifier = Modifier.height(6.dp))
                ButtonGroup(
                        overflowIndicator = { menuState -> ButtonGroupDefaults.OverflowIndicator(menuState = menuState) },
                        expandedRatio = 0f,
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                        verticalAlignment = Alignment.CenterVertically
                ) {
                        options.forEachIndexed { index, label ->
                                toggleableItem(
                                        checked = selectedIndex == index,
                                        label = label,
                                        onCheckedChange = {
                                                context.audioFeedback(SoundEffect.Click)
                                                view.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                                                onSelect(index)
                                        }
                                )
                        }
                }
        }
}

@Composable
private fun SettingsKeyHeightSlider(
        title: String,
        value: Int,
        sliderState: androidx.compose.material3.SliderState,
        tint: Color,
        backColor: Color,
        view: View,
        context: JyutpingInputMethodService,
        onHaptic: Int
) {
        Column(
                modifier = Modifier.fillMaxWidth().background(color = backColor, shape = RoundedCornerShape(12.dp)).padding(horizontal = 10.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
                Row(modifier = Modifier.padding(horizontal = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(text = title, color = tint, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                        Text(
                                text = String.format(Locale.US, "%+dpt", value),
                                color = tint.copy(alpha = 0.75f),
                                style = MaterialTheme.typography.bodySmall
                        )
                }
                Box(modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp)) {
                        Row(
                                modifier = Modifier.matchParentSize().padding(top = 30.dp, start = 1.dp, end = 5.dp),
                                horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                                for (number in (-7..7)) {
                                        Text(
                                                text = String.format(Locale.US, "%+d", number),
                                                color = tint,
                                                fontSize = MaterialTheme.typography.labelSmall.fontSize,
                                                fontFamily = FontFamily.Monospace
                                        )
                                }
                        }
                        Slider(
                                state = sliderState,
                                onValueChange = {
                                        sliderState.value = it
                                        context.audioFeedback(SoundEffect.Click)
                                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                                                view.performHapticFeedback(HapticFeedbackConstants.SEGMENT_FREQUENT_TICK)
                                        } else {
                                                view.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                                        }
                                },
                                onValueChangeFinished = { context.updateKeyHeightOffset(sliderState.value.roundToInt()) }
                        )
                }
        }
}

@Composable
private fun SettingsActionRow(
        icon: ImageVector,
        text: String,
        tint: Color,
        enable: Boolean,
        modifier: Modifier = Modifier,
        onClick: () -> Unit
) {
        Row(
                modifier = modifier
                        .heightIn(min = 42.dp)
                        .clickable(enabled = enable, onClick = onClick)
                        .padding(horizontal = 8.dp, vertical = 6.dp)
                        .alpha(if (enable) 1f else 0.4f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
                Icon(imageVector = icon, contentDescription = null, modifier = Modifier.size(18.dp), tint = tint)
                Text(text = text, color = tint, style = MaterialTheme.typography.bodyMedium)
        }
}

@Composable
private fun SettingsDivider(isDarkMode: Boolean, isHighContrastPreferred: Boolean) {
        HorizontalDivider(
                modifier = Modifier.padding(horizontal = 12.dp).alpha(0.75f),
                thickness = 1.dp,
                color = if (isHighContrastPreferred) {
                        if (isDarkMode) AltPresetColor.emphaticDark else AltPresetColor.emphaticLight
                } else {
                        if (isDarkMode) PresetColor.emphaticDark else PresetColor.emphaticLight
                }
        )
}

@Composable
private fun SettingsSwitchThumb(isOn: Boolean) {
        Icon(
                imageVector = if (isOn) Icons.Rounded.Check else Icons.Rounded.Close,
                contentDescription = null,
                modifier = Modifier.size(SwitchDefaults.IconSize)
        )
}
