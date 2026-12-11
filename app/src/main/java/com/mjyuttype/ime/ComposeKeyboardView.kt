package com.mjyuttype.ime

import android.content.Context
import android.content.res.Configuration
import android.os.Build
import androidx.annotation.DeprecatedSinceApi
import androidx.annotation.RequiresApi
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.AbstractComposeView
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import com.mjyuttype.ime.cangjie.CangjieKeyboard
import com.mjyuttype.ime.editing.EditingPanel
import com.mjyuttype.ime.emoji.EmojiBoard
import com.mjyuttype.ime.keyboard.ABCKeyboard
import com.mjyuttype.ime.keyboard.CandidateBoard
import com.mjyuttype.ime.keyboard.CantoneseKeyboard
import com.mjyuttype.ime.keyboard.CantoneseNumericKeyboard
import com.mjyuttype.ime.keyboard.CantoneseSymbolicKeyboard
import com.mjyuttype.ime.keyboard.CommentStyle
import com.mjyuttype.ime.keyboard.DetailInspectingScreen
import com.mjyuttype.ime.keyboard.LayoutPickerScreen
import com.mjyuttype.ime.keyboard.LocalWideKeyStyle
import com.mjyuttype.ime.keyboard.NumericKeyboard
import com.mjyuttype.ime.keyboard.PhysicalKeyboardCandidateBar
import com.mjyuttype.ime.keyboard.SettingsScreen
import com.mjyuttype.ime.keyboard.SymbolicKeyboard
import com.mjyuttype.ime.keyboard.TripleStrokeKeyboard
import com.mjyuttype.ime.models.CompositionType
import com.mjyuttype.ime.models.InputMethodMode
import com.mjyuttype.ime.models.KeyboardForm
import com.mjyuttype.ime.models.KeyboardInterface
import com.mjyuttype.ime.models.KeyboardLayout
import com.mjyuttype.ime.ninekey.NineKeyKeyboard
import com.mjyuttype.ime.numeric.TailoredNumericKeyboard
import com.mjyuttype.ime.presets.PresetConstant
import com.mjyuttype.ime.stroke.StrokeKeyboard
import com.mjyuttype.ime.stroke.TailoredStrokeKeyboard
import com.mjyuttype.ime.utilities.ProvideInterfaceLanguage
import splitties.systemservices.windowManager
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.time.Duration.Companion.milliseconds

class ComposeKeyboardView(context: Context) : AbstractComposeView(context) {

        @Composable
        override fun Content() {
                ProvideInterfaceLanguage {
                        KeyboardContentBody()
                }
        }

        @Composable
        private fun KeyboardContentBody() {
                val ctx = context as JyutpingInputMethodService
                val needsNumberRow by ctx.needsNumberRow.collectAsState()
                val isHapticFeedbackOn by ctx.isHapticFeedbackOn.collectAsState()
                LocalView.current.isHapticFeedbackEnabled = isHapticFeedbackOn

                // Check if physical keyboard is active
                val isPhysicalKeyboard by ctx.isPhysicalKeyboardActive.collectAsState()

                // Observe physical key preview and clear after short timeout
                val lastPhysicalKey by ctx.lastPhysicalKey.collectAsState()
                LaunchedEffect(lastPhysicalKey) {
                        if (lastPhysicalKey != null) {
                                delay(250L.milliseconds) // 0.25s
                                ctx.lastPhysicalKey.value = null
                        }
                }

                // If physical keyboard is active, show candidates view (collapsed or expanded)
                if (isPhysicalKeyboard) {
                        val keyboardForm by ctx.keyboardForm.collectAsState()
                        val commentStyle by ctx.commentStyle.collectAsState()

                        // Check if we're in expanded mode
                        val isExpanded = keyboardForm == KeyboardForm.CandidateBoard

                        if (isExpanded) {
                                // Expanded mode: show full candidate board
                                // val screenHeight = LocalConfiguration.current.screenHeightDp.dp
                                // val expandedHeight = screenHeight * 0.5f // 50% of screen height
                                val expandedHeight = keyboardHeight(0, needsNumberRow)
                                CandidateBoard(height = expandedHeight, isPhysicalKeyboard = true)
                        } else {
                                // Collapsed mode: show horizontal scrolling candidates
                                // Increased height to prevent number labels from overlapping with Jyutping romanization
                                val collapsedHeight = when (commentStyle) {
                                        CommentStyle.AboveCandidates, CommentStyle.BelowCandidates -> 56.dp
                                        else -> 50.dp
                                }
                                PhysicalKeyboardCandidateBar(height = collapsedHeight)
                        }
                        return
                }

                val keyboardLayout by ctx.keyboardLayout.collectAsState()
                val keyboardForm by ctx.keyboardForm.collectAsState()
                val compositionType by ctx.compositionType.collectAsState()
                val inputMethodMode by ctx.inputMethodMode.collectAsState()
                val keyOffset by ctx.keyHeightOffset.collectAsState()
                // 清空 / 撤回手势已全部集中到退格键（叉）上，键盘容器不再挂任何滑动手势：
                // 这样既不会跟「上拉输入数字 / 符号」抢事件，也不会在键盘中间误触发清空。
                // 容器用 fillMaxWidth()（而非 fillMaxSize()）：输入法窗口高度由内容决定，
                // 写成 fillMaxSize 会把键盘撑到整屏、下面留一大片空白。
                // 浮标层用 matchParentSize()，只对齐父层大小、不参与测量，不会反向撑高。
                Box(modifier = Modifier.fillMaxWidth()) {
                when (keyboardForm) {
                        KeyboardForm.Primary -> when (inputMethodMode) {
                                // 26 键与三拼一行排 10 个键，单独放宽按键样式；九键、数字、符号键盘不在此作用域内
                                InputMethodMode.ABC -> CompositionLocalProvider(LocalWideKeyStyle provides true) {
                                        ABCKeyboard(keyHeight = responsiveKeyHeight(keyOffset))
                                }
                                InputMethodMode.Cantonese -> when (compositionType) {
                                        CompositionType.Primary -> when (keyboardLayout) {
                                                KeyboardLayout.Qwerty -> CompositionLocalProvider(LocalWideKeyStyle provides true) {
                                                        CantoneseKeyboard(keyHeight = responsiveKeyHeight(keyOffset))
                                                }
                                                KeyboardLayout.TripleStroke -> CompositionLocalProvider(LocalWideKeyStyle provides true) {
                                                        TripleStrokeKeyboard(keyHeight = responsiveKeyHeight(keyOffset))
                                                }
                                                KeyboardLayout.NineKey, KeyboardLayout.NineKeyReverse -> NineKeyKeyboard(keyHeight = responsiveKeyHeight(keyOffset))
                                                // 音區九鍵與音區十六鍵都走 NineKeyKeyboard（內部按佈局分派到 SoundBoard 大按鍵版面）。
                                                KeyboardLayout.SoundNineKey, KeyboardLayout.SoundSixteenKey, KeyboardLayout.SoundTwelveKey -> NineKeyKeyboard(keyHeight = responsiveKeyHeight(keyOffset))
                                        }
                                        CompositionType.Pinyin -> CompositionLocalProvider(LocalWideKeyStyle provides true) {
                                                CantoneseKeyboard(keyHeight = responsiveKeyHeight(keyOffset))
                                        }
                                        CompositionType.Cangjie -> CangjieKeyboard(keyHeight = responsiveKeyHeight(keyOffset))
                                        CompositionType.Stroke -> StrokeKeyboard(keyHeight = responsiveKeyHeight(keyOffset))
                                }
                        }
                        KeyboardForm.Numeric -> when (inputMethodMode) {
                                InputMethodMode.ABC -> NumericKeyboard(keyHeight = responsiveKeyHeight(keyOffset))
                                InputMethodMode.Cantonese -> CantoneseNumericKeyboard(keyHeight = responsiveKeyHeight(keyOffset))
                        }
                        KeyboardForm.Symbolic -> when (inputMethodMode) {
                                InputMethodMode.ABC -> SymbolicKeyboard(keyHeight = responsiveKeyHeight(keyOffset))
                                InputMethodMode.Cantonese -> CantoneseSymbolicKeyboard(keyHeight = responsiveKeyHeight(keyOffset))
                        }
                        KeyboardForm.DedicatedNumbers -> TailoredNumericKeyboard(keyHeight = responsiveKeyHeight(keyOffset))
                        KeyboardForm.DedicatedStroke -> TailoredStrokeKeyboard(keyHeight = responsiveKeyHeight(keyOffset))
                        KeyboardForm.CandidateBoard -> CandidateBoard(height = keyboardHeight(keyOffset, needsNumberRow))
                        KeyboardForm.DetailInspecting -> DetailInspectingScreen(height = keyboardHeight(keyOffset, needsNumberRow))
                        KeyboardForm.Settings -> CompactTheme { SettingsScreen(height = keyboardHeight(keyOffset, needsNumberRow)) }
                        KeyboardForm.LayoutPicker -> CompactTheme { LayoutPickerScreen(height = keyboardHeight(keyOffset, needsNumberRow)) }
                        KeyboardForm.EmojiBoard -> EmojiBoard(height = keyboardHeight(keyOffset, needsNumberRow))
                        KeyboardForm.EditingPanel -> EditingPanel(height = keyboardHeight(keyOffset, needsNumberRow))
                }
                }
        }

        @Composable
        private fun keyboardHeight(keyOffset: Int, needsNumberRow: Boolean): Dp = (responsiveKeyHeight(keyOffset) * (if (needsNumberRow) 5 else 4)) + PresetConstant.ToolBarHeight.dp

        @Composable
        private fun responsiveKeyHeight(offset: Int): Dp = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) api34ResponsiveKeyHeight(offset) else legacyResponsiveKeyHeight(offset)

        @Composable
        @RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
        private fun api34ResponsiveKeyHeight(offset: Int): Dp {
                val isLandscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
                val windowMetrics = context.windowManager.currentWindowMetrics
                val bounds = windowMetrics.bounds
                val density = windowMetrics.density
                val windowWidth: Int = (bounds.width() / density).toInt()
                val windowHeight: Int = (bounds.height() / density).toInt()
                val minDimension: Int = min(windowWidth, windowHeight)
                val isPhone: Boolean = minDimension < 500
                val keyboardInterface: KeyboardInterface = when {
                        isPhone && isLandscape -> KeyboardInterface.PhoneLandscape
                        isPhone -> KeyboardInterface.PhonePortrait
                        isLandscape -> KeyboardInterface.PadLandscape
                        else -> KeyboardInterface.PadPortrait
                }
                (context as JyutpingInputMethodService).updateKeyboardInterface(keyboardInterface)
                if (keyboardInterface.isPhoneLandscape) return 40.dp
                val keyHeight: Int = 53 + ((windowWidth - 300) / 20)
                return (keyHeight + offset).dp
        }

        @Composable
        @DeprecatedSinceApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
        private fun legacyResponsiveKeyHeight(offset: Int): Dp {
                val isLandscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
                val containerSize = LocalWindowInfo.current.containerSize
                val density = LocalDensity.current.density
                val windowWidth: Int = (containerSize.width / density).roundToInt()
                val windowHeight: Int = (containerSize.height / density).roundToInt()
                val minDimension = min(windowWidth, windowHeight)
                val isPhone: Boolean = minDimension < 500
                val keyboardInterface: KeyboardInterface = when {
                        isPhone && isLandscape -> KeyboardInterface.PhoneLandscape
                        isPhone -> KeyboardInterface.PhonePortrait
                        isLandscape -> KeyboardInterface.PadLandscape
                        else -> KeyboardInterface.PadPortrait
                }
                (context as JyutpingInputMethodService).updateKeyboardInterface(keyboardInterface)
                if (keyboardInterface.isPhoneLandscape) return 40.dp
                val keyHeight: Int = 53 + ((windowWidth - 300) / 20)
                return (keyHeight + offset).dp
        }
}
