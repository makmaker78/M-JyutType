package com.mjyuttype.ime

import android.content.ClipData
import android.content.ClipDescription.MIMETYPE_TEXT_PLAIN
import android.content.ClipboardManager
import android.content.Intent
import android.content.res.Configuration
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.KeyEvent
import android.view.View
import android.view.WindowManager
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.ExtractedTextRequest
import android.view.inputmethod.InputConnection
import android.widget.Toast
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.core.content.edit
import androidx.core.view.WindowCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.mjyuttype.ime.cangjie.Cangjie
import com.mjyuttype.ime.cangjie.CangjieVariant
import com.mjyuttype.ime.emoji.Emoji
import com.mjyuttype.ime.emoji.EmojiCategory
import com.mjyuttype.ime.extensions.convertedS2T
import com.mjyuttype.ime.extensions.formattedCodePointsText
import com.mjyuttype.ime.extensions.generateSymbol
import com.mjyuttype.ime.extensions.isBasicLatinLetter
import com.mjyuttype.ime.extensions.isCantoneseToneDigit
import com.mjyuttype.ime.extensions.markFormatted
import com.mjyuttype.ime.extensions.negative
import com.mjyuttype.ime.extensions.toneConverted
import com.mjyuttype.ime.feedback.SoundEffect
import com.mjyuttype.ime.keyboard.CommentStyle
import com.mjyuttype.ime.keyboard.ExtraBottomPadding
import com.mjyuttype.ime.keyboard.ReturnKeyForm
import com.mjyuttype.ime.keyboard.SpaceKeyForm
import com.mjyuttype.ime.lexicon.IncrementalLexiconStore
import com.mjyuttype.ime.lexicon.IncrementalLexiconUpdater
import com.mjyuttype.ime.memory.InputMemoryHelper
import com.mjyuttype.ime.memory.nineKeySearch
import com.mjyuttype.ime.memory.suggest
import com.mjyuttype.ime.models.BasicInputEvent
import com.mjyuttype.ime.models.Candidate
import com.mjyuttype.ime.models.CangjieConverter
import com.mjyuttype.ime.models.CompositionType
import com.mjyuttype.ime.models.Converter
import com.mjyuttype.ime.models.InputKeyStyle
import com.mjyuttype.ime.models.InputMethodMode
import com.mjyuttype.ime.models.InputPulse
import com.mjyuttype.ime.models.KeyboardCase
import com.mjyuttype.ime.models.KeyboardForm
import com.mjyuttype.ime.models.KeyboardInterface
import com.mjyuttype.ime.models.KeyboardLayout
import com.mjyuttype.ime.models.KeypadCombo
import com.mjyuttype.ime.models.Lexicon
import com.mjyuttype.ime.models.NineKeyResearcher
import com.mjyuttype.ime.models.NineKeySegmenter
import com.mjyuttype.ime.models.PinyinNineKeySegmenter
import com.mjyuttype.ime.models.PinyinResearcher
import com.mjyuttype.ime.models.PinyinSegmenter
import com.mjyuttype.ime.models.PreferredInputMode
import com.mjyuttype.ime.models.Researcher
import com.mjyuttype.ime.models.RomanizationForm
import com.mjyuttype.ime.models.Segmenter
import com.mjyuttype.ime.models.Simplifier
import com.mjyuttype.ime.models.Structure
import com.mjyuttype.ime.models.VirtualInputKey
import com.mjyuttype.ime.models.basicEvents
import com.mjyuttype.ime.models.dropInputUnits
import com.mjyuttype.ime.models.keypadComboExpansions
import com.mjyuttype.ime.models.keypadCombos
import com.mjyuttype.ime.models.previewMark
import com.mjyuttype.ime.models.previewMarkNormalized
import com.mjyuttype.ime.models.schemeLength
import com.mjyuttype.ime.ninekey.SidebarEntry
import com.mjyuttype.ime.numeric.NumericLayout
import com.mjyuttype.ime.presets.AltPresetColor
import com.mjyuttype.ime.presets.PresetColor
import com.mjyuttype.ime.presets.PresetConstant
import com.mjyuttype.ime.presets.PresetString
import com.mjyuttype.ime.stroke.Stroke
import com.mjyuttype.ime.stroke.StrokeLayout
import com.mjyuttype.ime.stroke.StrokeVirtualKey
import com.mjyuttype.ime.utilities.DatabasePreparer
import com.mjyuttype.ime.utilities.InputHistoryStack
import com.mjyuttype.ime.utilities.InterfaceLanguage
import com.mjyuttype.ime.utilities.JyutpingSyllableTool
import kotlin.math.roundToInt
import kotlin.properties.Delegates
import kotlin.time.Duration.Companion.milliseconds

/** 候選去重鍵的分隔符；用 NUL 保證不會與候選文字本身撞車。 */
private const val CANDIDATE_KEY_SEPARATOR: String = "\u0000"

class JyutpingInputMethodService: LifecycleInputMethodService(),
        ViewModelStoreOwner,
        SavedStateRegistryOwner {

        override fun onEvaluateInputViewShown(): Boolean {
                super.onEvaluateInputViewShown()
                // Always show on-screen keyboard even if a hardware keyboard is connected
                return true
        }

        /**
         * Prevent the system from switching to the full-screen extract editor UI.
         * Some devices/hosts cause the IME to enter a full-screen text box (with a submit
         * button) in landscape. Returning false forces the IME to keep the input view
         * anchored (inline) instead of using the extract/fullscreen UI.
         */
        override fun onEvaluateFullscreenMode() = false

        private var canBlurWindow: Boolean = false
        private val blurBlackList: Set<String> by lazy { setOf("zte", "nubia", "redmagic", "red magic") }
        override fun onCreate() {
                super.onCreate()
                savedStateRegistryController.performRestore(null)
                InterfaceLanguage.initialize(applicationContext)
                lifecycleScope.launch(Dispatchers.IO) {
                        val isFreshDatabase: Boolean = DatabasePreparer.prepare(applicationContext)
                        memoryHelper.ensureReady()
                        if (isFreshDatabase) {
                                IncrementalLexiconStore.replay(applicationContext)
                        }
                        IncrementalLexiconUpdater.run(applicationContext, force = false)
                }
                val manufacturer = Build.MANUFACTURER.lowercase()
                val brand = Build.BRAND.lowercase()
                val shouldDisableBlur: Boolean = blurBlackList.contains(manufacturer) || blurBlackList.contains(brand)
                canBlurWindow = if (shouldDisableBlur) false else (getSystemService(WindowManager::class.java)?.isCrossWindowBlurEnabled ?: false)
                PresetColor.attach(canBlur = canBlurWindow)
                // 服务创建时就按当前 configuration 定好配色，键盘首帧直接取到正确颜色
                syncThemeState()
                if (canBlurWindow) {
                        window?.window?.let { win ->
                                win.addFlags(WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED)
                                val density = resources.displayMetrics.density
                                val blurPixel = (50 * density).roundToInt()
                                win.setBackgroundBlurRadius(blurPixel)
                        }
                }
        }
        /**
         * 同步深色模式与窗口颜色。
         *
         * 熄屏再唤醒时系统会重新分发 configuration（夜间模式可能在此期间改变），
         * 但键盘是常驻服务，onCreate 只会走一次。如果只靠 onStartInput 更新，
         * 键盘第一帧会用上一次的配色渲染，随后才跳到正确颜色，看起来就是「闪一下」。
         * 把所有更新颜色的入口统一到这里，configuration 一变就立刻同步，
         * 让键盘首帧就是正确配色。
         */
        private fun syncThemeState(config: Configuration = resources.configuration) {
                val isNightMode: Boolean = (config.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
                isDarkMode.value = isNightMode
                window?.window?.let { win ->
                        WindowCompat.getInsetsController(win, win.decorView).isAppearanceLightNavigationBars = isNightMode.negative
                        val bgColor: Color = if (isHighContrastPreferred.value) {
                                if (isNightMode) AltPresetColor.darkBackground else AltPresetColor.lightBackground
                        } else {
                                if (isNightMode) PresetColor.darkBackground else PresetColor.lightBackground
                        }
                        val barColor: Color = if (canBlurWindow) bgColor else bgColor.copy(alpha = 1f)
                        @Suppress("DEPRECATION")
                        win.navigationBarColor = barColor.toArgb()
                }
        }

        override fun onConfigurationChanged(newConfig: Configuration) {
                super.onConfigurationChanged(newConfig)

                // 主题颜色随 configuration 立即同步，避免熄屏唤醒时先渲染旧配色再跳变
                syncThemeState(newConfig)

                // Update view state based on hardware keyboard availability
                if (hasHardwareKeyboard()) {
                        if (!isPhysicalKeyboardActive.value) {
                                showPhysicalKeyboardCandidates()
                        }
                } else {
                        if (isPhysicalKeyboardActive.value) {
                                showSoftKeyboard()
                        }
                }
        }

        override fun onCreateInputView(): View {
                window?.window?.decorView?.let { decorView ->
                        decorView.setViewTreeLifecycleOwner(this)
                        decorView.setViewTreeViewModelStoreOwner(this)
                        decorView.setViewTreeSavedStateRegistryOwner(this)
                }
                if (canBlurWindow) {
                        val canNowBlur: Boolean = getSystemService(WindowManager::class.java)?.isCrossWindowBlurEnabled ?: false
                        if (canNowBlur.negative) {
                                canBlurWindow = false
                                PresetColor.attach(canBlur = false)
                        }
                }
                // 每次真正创建键盘视图时再同步一次，覆盖「服务常驻期间夜间模式被改」的情况
                syncThemeState()
                return ComposeKeyboardView(this)
        }
        // 撤回栈：保存每一次 commitText 提交的文本长度，单位与 deleteSurroundingText 一致（UTF-16 码元）。
        private val committedLengthStack: ArrayDeque<Int> = ArrayDeque()

        /**
         * 上屏内容历史栈：保存「提交了什么」和「删掉了什么」的文字本身。
         *
         * 与 [committedLengthStack] 并存而不是替换：前者服务旧的「撤回上一次提交」，
         * 后者服务退格键左右滑动 —— 左滑删除要能右滑恢复，必须拿到被删文字的内容。
         */
        private val inputHistory: InputHistoryStack = InputHistoryStack()


        /**
         * 撤銷歷史的「二次清空」開關。
         *
         * 退格鍵上滑是分層的：輸入框裡還有文字 → 第一次上滑清空文字（寫進撤銷棧，右滑可恢復）；
         * 輸入框已經空了 → 再上滑一次才清空全部撤銷歷史（清回收站，之後無法恢復）。
         * 分層只看「輸入框有沒有東西」，不用任何計時器，所以不會因為手快手慢而變了行為。
         * 關掉這個開關後，第二次上滑不會動撤銷歷史。
         */
        val isClearHistoryOnSecondSwipeEnabled: MutableStateFlow<Boolean> by lazy {
                MutableStateFlow(sharedPreferences.getBoolean(UserSettingsKey.ClearHistoryOnSecondSwipe, true))
        }
        fun updateClearHistoryOnSecondSwipeEnabled(isOn: Boolean) {
                isClearHistoryOnSecondSwipeEnabled.value = isOn
                sharedPreferences.edit {
                        putBoolean(UserSettingsKey.ClearHistoryOnSecondSwipe, isOn)
                }
        }

        /**
         * 清空撤銷歷史時要不要給一條提示。
         *
         * 默認開：清回收站是不可恢復的操作，給一句「撤銷記錄已清空」至少讓人知道剛才做了什麼。
         * 覺得吵可以在設置裡單獨關掉。
         */
        val isUndoStackClearedNoticeEnabled: MutableStateFlow<Boolean> by lazy {
                MutableStateFlow(sharedPreferences.getBoolean(UserSettingsKey.ShowUndoStackClearedNotice, true))
        }
        fun updateUndoStackClearedNoticeEnabled(isOn: Boolean) {
                isUndoStackClearedNoticeEnabled.value = isOn
                sharedPreferences.edit {
                        putBoolean(UserSettingsKey.ShowUndoStackClearedNotice, isOn)
                }
        }

        /**
         * 手勢接管期間屏蔽按鍵自身的輸入動作。
         *
         * 鍵盤區上滑是「清空」而不是「打字」：手指下面的那顆鍵在自己的 pointerInput 裡
         * 已經按下了，抬手時還會照常上屏一個字符。手勢一旦認定是上滑就呼叫這裡，
         * 在 [process] / [handle] 等入口擋掉，時效窗口隨手勢持續刷新。
         */
        @Volatile
        private var keyInputSuppressedUntil: Long = 0L

        fun suppressKeyInput(durationMillis: Long = 3000L) {
                keyInputSuppressedUntil = System.currentTimeMillis() + durationMillis
        }

        /**
         * 手势收尾时调用。
         *
         * 按键是在同一个事件的 Main 阶段里**先于**外层容器执行的，所以放手那一刻按键已经
         * 调过 [process] / [handle] 了；这里必须等外层容器处理完抬手事件再放开，
         * 否则「上滑清空」之后那颗键还会补打一个字。
         */
        fun resumeKeyInput() {
                keyInputSuppressedUntil = 0L
        }

        private val isKeyInputSuppressed: Boolean
                get() = System.currentTimeMillis() < keyInputSuppressedUntil

        /**
         * 统一提交入口：项目中所有 commitText 都经由这里，保证每次提交都记录长度与内容。
         */
        private fun commitTextAndRecord(text: CharSequence) {
                currentInputConnection.commitText(text, 1)
                committedLengthStack.addLast(text.length)
                inputHistory.recordCommit(text)
        }

        /**
         * 裸提交：写回文字但**不**写历史。
         *
         * 专供「撤销」把删掉的文字写回光标处使用。若这里也记一条 commit，
         * 历史栈会变成「删除→恢复(算新提交)」，下一次撤销又把刚恢复的内容退掉，
         * 出现「越撤越乱 / 越撤越多」的现象。撤销是不可记录的反向操作。
         */
        private fun commitTextWithoutRecord(text: CharSequence) {
                currentInputConnection.commitText(text, 1)
        }

        /**
         * 把一段对输入框的连续修改包成一次编辑事务。
         *
         * 为什么要 beginBatchEdit：撤销/清空这种「一次手势改一大片」的操作，
         * 如果不打包，宿主应用（尤其 EditText、部分网页编辑器）会把它拆成很多次
         * 独立编辑，进而和它自己的 undo 历史交叉；打包之后宿主看到的是「一次编辑」，
         * 我们自己的撤销栈就是唯一权威，不会再出现「按了撤销，宿主又反向撤销一次」。
         */
        private inline fun <T> inBatchEdit(block: () -> T): T {
                val connection: InputConnection = currentInputConnection ?: return block()
                connection.beginBatchEdit()
                return try {
                        block()
                } finally {
                        connection.endBatchEdit()
                }
        }

        override fun onStartInput(attribute: EditorInfo?, restarting: Boolean) {
                super.onStartInput(attribute, restarting)
                clearSyllableFilter()
                committedLengthStack.clear()
                // 换了输入框，之前那个框里删掉的文字已经不可能原位恢复，历史必须归零
                inputHistory.clear()
                inputClientMonitorJob?.cancel()
                isPhysicalKeyboardActive.value = hasHardwareKeyboard()
                syncThemeState()
                inputMethodMode.value = fetchedInputMethodMode()
                keyboardForm.value = KeyboardForm.Primary
                compositionType.value = CompositionType.Primary
                updateSpaceKeyForm()
                updateReturnKeyForm(attribute)
                inputClientMonitorJob = CoroutineScope(Dispatchers.Default).launch {
                        while (isActive) {
                                delay(800L.milliseconds) // 0.8s
                                monitorInputClient()
                        }
                }
        }
        override fun onFinishInputView(finishingInput: Boolean) {
                inputClientMonitorJob?.cancel()
                suggestionJob?.cancel()
                isPhysicalKeyboardActive.value = false
                if (selectedLexicons.isNotEmpty()) {
                        selectedLexicons.clear()
                }
                if (isBuffering.value) {
                        val text = joinedBufferTexts()
                        commitTextAndRecord(text)
                        clearBuffer()
                }
                if (candidates.value.isNotEmpty()) {
                        candidates.value = emptyList()
                        candidateState.value += 1L
                }
                super.onFinishInputView(finishingInput)
        }

        private var inputClientMonitorJob: Job? = null
        private fun monitorInputClient() {
                if (isBuffering.value) {
                        val isTextEmpty = currentInputConnection.getTextBeforeCursor(1, 0).isNullOrEmpty()
                        if (isTextEmpty) {
                                clearBuffer()
                        }
                }
        }

        override val viewModelStore: ViewModelStore
                get() = store
        override val lifecycle: Lifecycle
                get() = dispatcher.lifecycle

        private val store = ViewModelStore()

        private val savedStateRegistryController = SavedStateRegistryController.create(this)

        override val savedStateRegistry: SavedStateRegistry get() = savedStateRegistryController.savedStateRegistry

        // References to views
        val isPhysicalKeyboardActive = MutableStateFlow(false)

        // Check if physical/hardware keyboard is available
        private fun hasHardwareKeyboard(): Boolean {
                val config = resources.configuration
                return config.keyboard != Configuration.KEYBOARD_NOKEYS &&
                       config.hardKeyboardHidden != Configuration.HARDKEYBOARDHIDDEN_YES
        }

        fun showPhysicalKeyboardCandidates() {
                isPhysicalKeyboardActive.value = true
        }

        fun showSoftKeyboard() {
                isPhysicalKeyboardActive.value = false
        }

        private val sharedPreferences by lazy { getSharedPreferences(UserSettingsKey.PreferencesFileName, MODE_PRIVATE) }

        val isDarkMode: MutableStateFlow<Boolean> by lazy {
                val isNightMode: Boolean = (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
                MutableStateFlow(isNightMode)
        }

        // Last physical key pressed (for UI preview)
        val lastPhysicalKey: MutableStateFlow<VirtualInputKey?> by lazy { MutableStateFlow(null) }

        // Candidate offset for physical keyboard number selection
        val candidateOffset: MutableStateFlow<Int> by lazy { MutableStateFlow(0) }

        // Track if a key was pressed while Shift was down (to distinguish Shift-only press from Shift+Key)
        private var keyPressedDuringShift = false

        private fun emitPhysicalKeyPreview(inputKey: VirtualInputKey) {
                lastPhysicalKey.value = inputKey
                // audio/haptic feedback
                audioFeedback(SoundEffect.Click)
        }

        val spaceKeyForm: MutableStateFlow<SpaceKeyForm> by lazy { MutableStateFlow(SpaceKeyForm.Fallback) }
        private fun updateSpaceKeyForm() {
                val isSimplified: Boolean = characterStandard.value.isMutilated
                val newForm: SpaceKeyForm = when {
                        inputMethodMode.value.isABC -> SpaceKeyForm.English
                        keyboardForm.value.isDedicatedNumbers -> SpaceKeyForm.Fallback
                        isBuffering.value -> {
                                if (candidates.value.isEmpty()) {
                                        if (isSimplified) SpaceKeyForm.ConfirmSimplified else SpaceKeyForm.Confirm
                                } else {
                                        if (isSimplified) SpaceKeyForm.SelectSimplified else SpaceKeyForm.Select
                                }
                        }
                        else -> when (keyboardCase.value) {
                                KeyboardCase.Lowercased -> if (isSimplified) SpaceKeyForm.LowercasedSimplified else SpaceKeyForm.Lowercased
                                KeyboardCase.Uppercased -> if (isSimplified) SpaceKeyForm.UppercasedSimplified else SpaceKeyForm.Uppercased
                                KeyboardCase.CapsLocked -> if (isSimplified) SpaceKeyForm.CapsLockedSimplified else SpaceKeyForm.CapsLocked
                        }
                }
                if (spaceKeyForm.value != newForm) {
                        spaceKeyForm.value = newForm
                }
        }

        private val returnKeyForm: MutableStateFlow<ReturnKeyForm> by lazy { MutableStateFlow(ReturnKeyForm.StandbyTraditional) }
        val returnKeyText: MutableStateFlow<String?> by lazy { MutableStateFlow(null) }
        private fun updateReturnKeyForm(editorInfo: EditorInfo? = null) {
                val newForm: ReturnKeyForm = when (inputMethodMode.value) {
                        InputMethodMode.ABC -> ReturnKeyForm.StandbyABC
                        InputMethodMode.Cantonese -> {
                                if (isBuffering.value) {
                                        if (characterStandard.value.isMutilated) ReturnKeyForm.BufferingSimplified else ReturnKeyForm.BufferingTraditional
                                } else {
                                        if (characterStandard.value.isMutilated) ReturnKeyForm.StandbySimplified else ReturnKeyForm.StandbyTraditional
                                }
                        }
                }
                if (returnKeyForm.value != newForm) {
                        returnKeyForm.value = newForm
                }
                val imeAction = (editorInfo?.imeOptions ?: currentInputEditorInfo.imeOptions).and(EditorInfo.IME_MASK_ACTION)
                val newKeyText: String? = newForm.keyText(imeAction)
                if (returnKeyText.value != newKeyText) {
                        returnKeyText.value = newKeyText
                }
        }

        val inputMethodMode: MutableStateFlow<InputMethodMode> by lazy { MutableStateFlow(InputMethodMode.Cantonese) }
        private fun fetchedInputMethodMode(): InputMethodMode = when (preferredInputMode.value) {
                PreferredInputMode.Cantonese -> InputMethodMode.Cantonese
                PreferredInputMode.ABC -> InputMethodMode.ABC
                PreferredInputMode.Previous -> {
                        val savedValue: Int = sharedPreferences.getInt(UserSettingsKey.LatestInputMethodMode, InputMethodMode.Cantonese.identifier)
                        InputMethodMode.modeOf(savedValue)
                }
        }
        fun toggleInputMethodMode() {
                if (inputMethodMode.value.isCantonese && isBuffering.value) {
                        val text = joinedBufferTexts()
                        commitTextAndRecord(text)
                        clearBuffer()
                }
                val newMode: InputMethodMode = if (inputMethodMode.value.isABC) InputMethodMode.Cantonese else InputMethodMode.ABC
                inputMethodMode.value = newMode
                updateSpaceKeyForm()
                updateReturnKeyForm()
                sharedPreferences.edit {
                        putInt(UserSettingsKey.LatestInputMethodMode, newMode.identifier)
                }
        }

        val keyboardInterface: MutableStateFlow<KeyboardInterface> by lazy { MutableStateFlow(KeyboardInterface.PhonePortrait) }
        fun updateKeyboardInterface(keyboardInterface: KeyboardInterface) {
                if (this.keyboardInterface.value != keyboardInterface) {
                        this.keyboardInterface.value = keyboardInterface
                }
        }

        val compositionType: MutableStateFlow<CompositionType> by lazy { MutableStateFlow(CompositionType.Primary) }
        private fun updateCompositionType(type: CompositionType) {
                if (compositionType.value != type) {
                        compositionType.value = type
                }
        }

        val keyboardForm: MutableStateFlow<KeyboardForm> by lazy { MutableStateFlow(KeyboardForm.Primary) }
        fun transformTo(destination: KeyboardForm) {
                if (isBuffering.value) {
                        if (destination.isBufferable.negative) {
                                val text = joinedBufferTexts()
                                commitTextAndRecord(text)
                                clearBuffer()
                        }
                }
                if (destination == KeyboardForm.EditingPanel) {
                        isClipboardEmpty.value = isCurrentClipboardEmpty()
                }
                keyboardForm.value = destination
                adjustKeyboardCase()
                updateSpaceKeyForm()
        }

        val keyboardCase: MutableStateFlow<KeyboardCase> by lazy { MutableStateFlow(KeyboardCase.Lowercased) }
        private fun updateKeyboardCase(case: KeyboardCase) {
                keyboardCase.value = case
                updateSpaceKeyForm()
        }
        fun shift() {
                val newCase: KeyboardCase = when (keyboardCase.value) {
                        KeyboardCase.Lowercased -> KeyboardCase.Uppercased
                        KeyboardCase.Uppercased -> KeyboardCase.Lowercased
                        KeyboardCase.CapsLocked -> KeyboardCase.Lowercased
                }
                updateKeyboardCase(newCase)
        }
        fun doubleShift() {
                val newCase: KeyboardCase = when (keyboardCase.value) {
                        KeyboardCase.Lowercased -> KeyboardCase.CapsLocked
                        KeyboardCase.Uppercased -> KeyboardCase.CapsLocked
                        KeyboardCase.CapsLocked -> KeyboardCase.Lowercased
                }
                updateKeyboardCase(newCase)
        }
        private fun adjustKeyboardCase() {
                if (keyboardCase.value.isUppercased) {
                        updateKeyboardCase(KeyboardCase.Lowercased)
                }
        }

        /** 候選欄功能條是否顯示「簡/繁」切換鍵。關掉之後仍可在設置頁切換字形。 */
        val isScriptSwitchKeyVisible: MutableStateFlow<Boolean> by lazy {
                MutableStateFlow(sharedPreferences.getBoolean(UserSettingsKey.ScriptSwitchKeyVisible, true))
        }
        fun updateScriptSwitchKeyVisible(isOn: Boolean) {
                isScriptSwitchKeyVisible.value = isOn
                sharedPreferences.edit {
                        putBoolean(UserSettingsKey.ScriptSwitchKeyVisible, isOn)
                }
        }

        /**
         * 默認字形是否簡體優先。
         *
         * 本版默認簡體：界面繁體的地區（zh-Hant）裝上也是先出簡體字，
         * 想要繁體再按「簡/繁」或在設置裡切「繁體優先」。
         */
        val isSimplifiedPreferred: MutableStateFlow<Boolean> by lazy {
                MutableStateFlow(sharedPreferences.getBoolean(UserSettingsKey.DefaultSimplifiedPreferred, true))
        }
        fun updateSimplifiedPreferred(isOn: Boolean) {
                isSimplifiedPreferred.value = isOn
                sharedPreferences.edit {
                        putBoolean(UserSettingsKey.DefaultSimplifiedPreferred, isOn)
                }
                val standard: CharacterStandard = if (isOn) CharacterStandard.Mutilated else preferredTraditionalStandard.value
                applyCharacterStandard(standard)
        }

        val preferredTraditionalStandard: MutableStateFlow<CharacterStandard> by lazy {
                val savedValue: Int = sharedPreferences.getInt(UserSettingsKey.TraditionalCharacterStandard, 0)
                if (savedValue == 0) {
                        val legacySavedValue: Int = sharedPreferences.getInt(UserSettingsKey.LegacyCharacterStandard, CharacterStandard.Preset.identifier)
                        val standard: CharacterStandard = when (legacySavedValue) {
                                2 -> CharacterStandard.HongKong
                                3 -> CharacterStandard.Taiwan
                                else -> CharacterStandard.Preset
                        }
                        sharedPreferences.edit {
                                putInt(UserSettingsKey.TraditionalCharacterStandard, standard.identifier)
                        }
                        MutableStateFlow(standard)
                } else {
                        val standard: CharacterStandard = CharacterStandard.standardOf(savedValue)
                        MutableStateFlow(standard)
                }
        }
        fun updatePreferredTraditionalStandard(standard: CharacterStandard) {
                preferredTraditionalStandard.value = standard
                if (characterStandard.value.isTraditional) {
                        characterStandard.value = standard
                        // 繁體用戶改了字形標準，當前這排候選也要立刻跟著換
                        refreshCandidatesForCurrentMark()
                }
                sharedPreferences.edit {
                        putInt(UserSettingsKey.TraditionalCharacterStandard, standard.identifier)
                }
        }
        val characterStandard: MutableStateFlow<CharacterStandard> by lazy {
                // 默認字形由設置決定（默認簡體），只有用戶自己按過「簡/繁」才沿用上次的選擇
                val isSimplifiedPreferredSaved: Boolean = sharedPreferences.getBoolean(UserSettingsKey.DefaultSimplifiedPreferred, true)
                val defaultSavedValue: Int = if (isSimplifiedPreferredSaved) 2 else 1
                val savedValue: Int = sharedPreferences.getInt(UserSettingsKey.CharacterScriptVariant, defaultSavedValue)
                val standard: CharacterStandard = if (savedValue == 2) CharacterStandard.Mutilated else preferredTraditionalStandard.value
                MutableStateFlow(standard)
        }

        /** 切換字形並把結果套到空格鍵、換行鍵的顯示上。 */
        private fun applyCharacterStandard(standard: CharacterStandard) {
                characterStandard.value = standard
                updateSpaceKeyForm()
                updateReturnKeyForm()
                val value: Int = if (standard.isMutilated) 2 else 1
                sharedPreferences.edit {
                        putInt(UserSettingsKey.CharacterScriptVariant, value)
                }
                refreshCandidatesForCurrentMark()
        }

        /**
         * 按當前編碼重算一次候選。
         *
         * 候選的文字在生成那一刻就固化成 [Candidate.text]，切完簡繁如果不重算，
         * 屏幕上那排字還是舊字形 —— 用戶會覺得「按了沒反應、簡繁是假的」。
         * 重新寫入 [pulses] 會走既有的查詢流程，用新的 [characterStandard] 重建候選。
         */
        private fun refreshCandidatesForCurrentMark() {
                if (pulses.isEmpty()) return
                pulses = pulses.toList()
        }

        fun toggleCharacterScriptVariant() {
                val newStandard: CharacterStandard = if (characterStandard.value.isMutilated) preferredTraditionalStandard.value else CharacterStandard.Mutilated
                applyCharacterStandard(newStandard)
                // 手動按過之後就記住這一側，「默認字形」也跟着走，免得下次進來又跳回去
                isSimplifiedPreferred.value = newStandard.isMutilated
                sharedPreferences.edit {
                        putBoolean(UserSettingsKey.DefaultSimplifiedPreferred, newStandard.isMutilated)
                }
        }

        val isAudioFeedbackOn: MutableStateFlow<Boolean> by lazy {
                val savedValue: Int = sharedPreferences.getInt(UserSettingsKey.AudioFeedback, 102)
                val isOn: Boolean = (savedValue == 103)
                MutableStateFlow(isOn)
        }
        fun updateAudioFeedback(isOn: Boolean) {
                isAudioFeedbackOn.value = isOn
                val value: Int = if (isOn) 103 else 102
                sharedPreferences.edit {
                        putInt(UserSettingsKey.AudioFeedback, value)
                }
        }
        val isHapticFeedbackOn: MutableStateFlow<Boolean> by lazy {
                val savedValue: Int = sharedPreferences.getInt(UserSettingsKey.HapticFeedback, 102)
                val isOn: Boolean = (savedValue == 103)
                MutableStateFlow(isOn)
        }
        fun updateHapticFeedback(isOn: Boolean) {
                isHapticFeedbackOn.value = isOn
                val value: Int = if (isOn) 103 else 102
                sharedPreferences.edit {
                        putInt(UserSettingsKey.HapticFeedback, value)
                }
        }

        /** 退格键左右滑动灵敏度：1=灵敏 2=标准 3=迟钝。手势读取它缩放阈值。 */
        val backspaceSwipeSensitivity: MutableStateFlow<Int> by lazy {
                val savedValue: Int = sharedPreferences.getInt(UserSettingsKey.BackspaceSwipeSensitivity, 2)
                MutableStateFlow(savedValue.coerceIn(1, 3))
        }
        fun updateBackspaceSwipeSensitivity(value: Int) {
                val normalized: Int = value.coerceIn(1, 3)
                backspaceSwipeSensitivity.value = normalized
                sharedPreferences.edit {
                        putInt(UserSettingsKey.BackspaceSwipeSensitivity, normalized)
                }
        }

        /**
         * 聲調快捷輸入開關。
         *
         * 開啟後：九宮格**長按** AA/ABC/DEF/GHI/JKL/MNO 這六個鍵，分別為當前音節
         * 綁定聲調 1/2/3/4/5/6；短按仍然是正常輸入字母。
         * 關閉後：六個鍵完全恢復原版行為（長按無任何效果）。
         */
        val toneShortcutEnabled: MutableStateFlow<Boolean> by lazy {
                MutableStateFlow(sharedPreferences.getBoolean(UserSettingsKey.ToneShortcutEnabled, true))
        }
        fun updateToneShortcutEnabled(value: Boolean) {
                toneShortcutEnabled.value = value
                if (value.not()) {
                        // 關閉開關時清掉已綁定的聲調，避免關閉後仍殘留篩選效果。
                        boundTone.value = null
                        updateSidebarEntries(shouldRefresh = false)
                        candidateState.value += 1L
                }
                sharedPreferences.edit {
                        putBoolean(UserSettingsKey.ToneShortcutEnabled, value)
                }
        }

        /**
         * 九宮格字母鍵 → 聲調的映射。
         *
         * 映射規則：AA=1、ABC=2、DEF=3、GHI=4、JKL=5、MNO=6。
         * PQRS / TUV / WXYZ 不參與（長按無效果），避免常用鍵被聲調功能搶走。
         *
         * AA 鍵在界面上是左上角那一格（`SpecialKey`），走的是
         * [nineKeyHandleAmbiguous]，所以單獨用 [aaKeyTone] 表示。
         */
        private val toneKeyMap: Map<KeypadCombo, Int> = mapOf(
                KeypadCombo.ABC to 2,
                KeypadCombo.DEF to 3,
                KeypadCombo.GHI to 4,
                KeypadCombo.JKL to 5,
                KeypadCombo.MNO to 6
        )

        /** AA 鍵（九宮格左上角）對應的聲調。 */
        val aaKeyTone: Int = 1

        /** 某個九宮格字母鍵長按時對應的聲調；不參與聲調快捷的鍵回傳 null。 */
        fun toneOfNineKey(combo: KeypadCombo): Int? = toneKeyMap[combo]

        /**
         * 目前綁定到「當前音節」的聲調（1-6），null 表示未綁定。
         *
         * 刻意**不進 `pulses` 主序列**：那會打亂九宮格的切分與候選回退邏輯，
         * 也會污染撤回棧（撤回棧存的是已提交文字，不是編碼）。聲調作為獨立的
         * 音節屬性，在候選生成後做過濾與排序，與讀音篩選同屬顯示層，互不干擾。
         */
        val boundTone: MutableStateFlow<Int?> by lazy { MutableStateFlow(null) }

        /**
         * 綁定聲調到當前音節。
         *
         * 只在**已經輸入音節（緩衝區非空）**時生效：緩衝區為空時沒有「當前音節」可綁，
         * 直接忽略（此時長按字母鍵仍然是原版行為，不做任何事）。
         *
         * 傳入 null 或同一個聲調都視為取消綁定（長按同一個鍵兩次即取消）。
         */
        fun bindTone(tone: Int?) {
                if (isKeyInputSuppressed) return
                if (pulses.isEmpty()) return
                val normalized: Int? = tone?.takeIf { it in 1..6 }
                boundTone.value = if (normalized == null || normalized == boundTone.value) null else normalized
                applyBoundTone()
        }

        /** 清除聲調綁定（重新輸入、切換輸入框時呼叫）。 */
        fun clearBoundTone() {
                if (boundTone.value == null) return
                boundTone.value = null
                applyBoundTone()
        }

        /**
         * 依當前綁定的聲調重新排列候選。
         *
         * **只重排、不刪除**：聲調相符的候選排前面，其餘保留在後面。
         * 之前這裡是「硬過濾」（不相符的直接丟掉），有兩個問題：
         * 1. 用戶點錯一次聲調就見不到其他聲調的字，無從改主意；
         * 2. 取消綁定之後被丟掉的候選找不回來，列表永久缺了一截。
         * 現在改成與 [nineKeySuggest] 一致的重排語義，取消綁定即可還原完整列表。
         */
        private fun applyToneOrder(source: List<Candidate>): List<Candidate> {
                val tone: Int? = boundTone.value ?: return source
                val matched: MutableList<Candidate> = mutableListOf()
                val others: MutableList<Candidate> = mutableListOf()
                for (candidate in source) {
                        val candidateTone: Int? = JyutpingSyllableTool.firstTone(candidate.lexicon.romanization)
                        // 非粵語候選（英文、表情）沒有聲調，不受聲調約束。
                        if (candidate.isNotCantonese || candidateTone == null || candidateTone == tone) {
                                matched.add(candidate)
                        } else {
                                others.add(candidate)
                        }
                }
                return matched + others
        }

        /**
         * 綁定／取消綁定聲調後重新整理候選列表。
         *
         * 聲調排序是「只重排、不刪除」，所以就算引擎裡沒有這個聲調的字，
         * 列表也只是維持原樣（聲調相符的排前面），不會清空，
         * 因此**不做「無匹配就自動取消綁定」**——那會讓用戶以為長按沒反應。
         * 用戶想換聲調就再長按另一個鍵，想取消就再長按同一個鍵。
         *
         * 重新跑一次 [nineKeySuggest]：這樣預編輯文字（mark）也會跟著聲調走，
         * 用戶能直接看到「dim」變成「dim4」。
         */
        private fun applyBoundTone() {
                val current: List<InputPulse> = pulses
                if (current.isNotEmpty()) {
                        val firstPulse: InputPulse = current.first()
                        if (firstPulse is InputPulse.Combined || firstPulse is InputPulse.Ambiguous) {
                                nineKeySuggest(current, candidateState.value + 1L)
                                return
                        }
                }
                updateSidebarEntries(shouldRefresh = false)
                candidateState.value += 1L
        }
        val preferredInputMode: MutableStateFlow<PreferredInputMode> by lazy {
                val savedValue: Int = sharedPreferences.getInt(UserSettingsKey.PreferredInputMethodMode, PreferredInputMode.Cantonese.identifier)
                val mode = PreferredInputMode.modeOf(savedValue)
                MutableStateFlow(mode)
        }
        fun updatePreferredInputMode(mode: PreferredInputMode) {
                preferredInputMode.value = mode
                sharedPreferences.edit {
                        putInt(UserSettingsKey.PreferredInputMethodMode, mode.identifier)
                }
        }
        val keyboardLayout: MutableStateFlow<KeyboardLayout> by lazy {
                val migrated = sharedPreferences.getBoolean(UserSettingsKey.NineKeyDefaultMigration, false)
                val savedValue: Int = if (migrated) {
                        sharedPreferences.getInt(UserSettingsKey.KeyboardLayout, KeyboardLayout.NineKey.identifier)
                } else {
                        sharedPreferences.edit {
                                putBoolean(UserSettingsKey.NineKeyDefaultMigration, true)
                                putInt(UserSettingsKey.KeyboardLayout, KeyboardLayout.NineKey.identifier)
                        }
                        KeyboardLayout.NineKey.identifier
                }
                MutableStateFlow(KeyboardLayout.layoutOf(savedValue))
        }
        fun updateKeyboardLayout(layout: KeyboardLayout) {
                keyboardLayout.value = layout
                sharedPreferences.edit {
                        putInt(UserSettingsKey.KeyboardLayout, layout.identifier)
                }
        }

        /** Use 10-key digit keypad instead of normal numeric keyboard */
        val useDedicatedNumberPad: MutableStateFlow<Boolean> by lazy {
                val savedValue: Int = sharedPreferences.getInt(UserSettingsKey.NumericLayout, NumericLayout.Default.identifier)
                val isUsing: Boolean = (savedValue == NumericLayout.Dedicated.identifier)
                MutableStateFlow(isUsing)
        }
        fun updateDedicatedNumberPadUsage(isOn: Boolean) {
                useDedicatedNumberPad.value = isOn
                val value: Int = if (isOn) NumericLayout.Dedicated.identifier else NumericLayout.Default.identifier
                sharedPreferences.edit {
                        putInt(UserSettingsKey.NumericLayout, value)
                }
        }

        val needsNumberRow: MutableStateFlow<Boolean> by lazy {
                val savedValue: Int = sharedPreferences.getInt(UserSettingsKey.NumberRow, 0)
                val needs: Boolean = (savedValue == 1)
                MutableStateFlow(needs)
        }
        fun updateNeedsNumberRow(needs: Boolean) {
                needsNumberRow.value = needs
                val value: Int = if (needs) 1 else 2
                sharedPreferences.edit {
                        putInt(UserSettingsKey.NumberRow, value)
                }
        }

        val showLowercaseKeys: MutableStateFlow<Boolean> by lazy {
                val savedValue: Int = sharedPreferences.getInt(UserSettingsKey.KeyCase, 1)
                val isLowercase: Boolean = (savedValue == 1)
                MutableStateFlow(isLowercase)
        }
        fun updateShowLowercaseKeys(isOn: Boolean) {
                showLowercaseKeys.value = isOn
                val value2save: Int = if (isOn) 1 else 2
                sharedPreferences.edit {
                        putInt(UserSettingsKey.KeyCase, value2save)
                }
        }
        val previewKeyText: MutableStateFlow<Boolean> by lazy {
                val savedValue: Int = sharedPreferences.getInt(UserSettingsKey.KeyTextPreview, 1)
                val shouldPreview: Boolean = (savedValue == 1)
                MutableStateFlow(shouldPreview)
        }
        fun updatePreviewKeyText(isOn: Boolean) {
                previewKeyText.value = isOn
                val value2save: Int = if (isOn) 1 else 2
                sharedPreferences.edit {
                        putInt(UserSettingsKey.KeyTextPreview, value2save)
                }
        }
        val isHighContrastPreferred: MutableStateFlow<Boolean> by lazy {
                val savedValue: Int = sharedPreferences.getInt(UserSettingsKey.HighContrast, 0)
                val isPreferred: Boolean = (savedValue == 1)
                MutableStateFlow(isPreferred)
        }
        fun updateHighContrast(isOn: Boolean) {
                isHighContrastPreferred.value = isOn
                val value2save: Int = if (isOn) 1 else 2
                sharedPreferences.edit {
                        putInt(UserSettingsKey.HighContrast, value2save)
                }
        }
        val needsInputModeSwitchKey: MutableStateFlow<Boolean> by lazy {
                val savedValue: Int = sharedPreferences.getInt(UserSettingsKey.GlobeKey, 0)
                val needs: Boolean = (savedValue == 1)
                MutableStateFlow(needs)
        }
        fun updateNeedsInputModeSwitchKey(needs: Boolean) {
                needsInputModeSwitchKey.value = needs
                val value2save: Int = if (needs) 1 else 2
                sharedPreferences.edit {
                        putInt(UserSettingsKey.GlobeKey, value2save)
                }
        }
        val needsLeftKey: MutableStateFlow<Boolean> by lazy {
                val savedValue: Int = sharedPreferences.getInt(UserSettingsKey.LeftKey, 1)
                val needs: Boolean = (savedValue == 1)
                MutableStateFlow(needs)
        }
        fun updateNeedsLeftKey(needs: Boolean) {
                needsLeftKey.value = needs
                val value2save: Int = if (needs) 1 else 2
                sharedPreferences.edit {
                        putInt(UserSettingsKey.LeftKey, value2save)
                }
        }
        val needsRightKey: MutableStateFlow<Boolean> by lazy {
                val savedValue: Int = sharedPreferences.getInt(UserSettingsKey.RightKey, 1)
                val needs: Boolean = (savedValue == 1)
                MutableStateFlow(needs)
        }
        fun updateNeedsRightKey(needs: Boolean) {
                needsRightKey.value = needs
                val value2save: Int = if (needs) 1 else 2
                sharedPreferences.edit {
                        putInt(UserSettingsKey.RightKey, value2save)
                }
        }
        val keyHeightOffset: MutableStateFlow<Int> by lazy {
                val savedValue: Int = sharedPreferences.getInt(UserSettingsKey.KeyHeightOffset, 0)
                MutableStateFlow(savedValue)
        }
        fun updateKeyHeightOffset(offset: Int) {
                keyHeightOffset.value = offset
                sharedPreferences.edit {
                        putInt(UserSettingsKey.KeyHeightOffset, offset)
                }
        }
        val extraBottomPadding: MutableStateFlow<ExtraBottomPadding> by lazy {
                val savedIdentifier: Int = sharedPreferences.getInt(UserSettingsKey.ExtraBottomPadding, ExtraBottomPadding.None.identifier)
                val paddingLevel = ExtraBottomPadding.paddingLevelOf(savedIdentifier)
                MutableStateFlow(paddingLevel)
        }
        fun updateExtraBottomPadding(paddingLevel: ExtraBottomPadding) {
                extraBottomPadding.value = paddingLevel
                sharedPreferences.edit {
                        putInt(UserSettingsKey.ExtraBottomPadding, paddingLevel.identifier)
                }
        }
        val inputKeyStyle: MutableStateFlow<InputKeyStyle> by lazy {
                val savedValue: Int = sharedPreferences.getInt(UserSettingsKey.InputKeyStyle, InputKeyStyle.Clear.identifier)
                val style: InputKeyStyle = InputKeyStyle.styleOf(savedValue)
                MutableStateFlow(style)
        }
        fun updateInputKeyStyle(style: InputKeyStyle) {
                inputKeyStyle.value = style
                sharedPreferences.edit {
                        putInt(UserSettingsKey.InputKeyStyle, style.identifier)
                }
        }
        val commentStyle: MutableStateFlow<CommentStyle> by lazy {
                val savedValue: Int = sharedPreferences.getInt(UserSettingsKey.CommentStyle, CommentStyle.AboveCandidates.identifier)
                val style: CommentStyle = CommentStyle.styleOf(savedValue)
                MutableStateFlow(style)
        }
        fun updateCommentStyle(style: CommentStyle) {
                commentStyle.value = style
                sharedPreferences.edit {
                        putInt(UserSettingsKey.CommentStyle, style.identifier)
                }
        }

        /** 反查用的筆畫鍵盤：開 = 九宮格筆畫，關 = 26 鍵筆畫。 */
        val useDedicatedStrokeLayout: MutableStateFlow<Boolean> by lazy {
                val savedValue: Int = sharedPreferences.getInt(UserSettingsKey.StrokeLayout, StrokeLayout.Default.identifier)
                val isUsing: Boolean = (savedValue == StrokeLayout.Dedicated.identifier)
                MutableStateFlow(isUsing)
        }
        fun updateDedicatedStrokeLayoutUsage(isOn: Boolean) {
                useDedicatedStrokeLayout.value = isOn
                val value: Int = if (isOn) StrokeLayout.Dedicated.identifier else StrokeLayout.Default.identifier
                sharedPreferences.edit {
                        putInt(UserSettingsKey.StrokeLayout, value)
                }
        }

        /** 反查用的倉頡 / 速成變體。 */
        val cangjieVariant: MutableStateFlow<CangjieVariant> by lazy {
                val savedValue: Int = sharedPreferences.getInt(UserSettingsKey.CangjieVariant, CangjieVariant.Cangjie5.identifier)
                val variant: CangjieVariant = CangjieVariant.variantOf(savedValue)
                MutableStateFlow(variant)
        }
        fun updateCangjieVariant(variant: CangjieVariant) {
                cangjieVariant.value = variant
                sharedPreferences.edit {
                        putInt(UserSettingsKey.CangjieVariant, variant.identifier)
                }
        }
        val isEmojiSuggestionsOn: MutableStateFlow<Boolean> by lazy {
                val savedValue: Int = sharedPreferences.getInt(UserSettingsKey.Emoji, 2)
                val isOn: Boolean = (savedValue == 3)
                MutableStateFlow(isOn)
        }
        fun updateEmojiSuggestionsState(isOn: Boolean) {
                isEmojiSuggestionsOn.value = isOn
                val value2save: Int = if (isOn) 3 else 2
                sharedPreferences.edit {
                        putInt(UserSettingsKey.Emoji, value2save)
                }
        }
        val isEnglishSuggestionsOn: MutableStateFlow<Boolean> by lazy {
                val savedValue: Int = sharedPreferences.getInt(UserSettingsKey.EnglishSuggestions, 2)
                val isOn: Boolean = (savedValue == 3)
                MutableStateFlow(isOn)
        }
        fun updateEnglishSuggestionsState(isOn: Boolean) {
                isEnglishSuggestionsOn.value = isOn
                val value2save: Int = if (isOn) 3 else 2
                sharedPreferences.edit {
                        putInt(UserSettingsKey.EnglishSuggestions, value2save)
                }
        }
        val isInputMemoryOn: MutableStateFlow<Boolean> by lazy {
                val savedValue: Int = sharedPreferences.getInt(UserSettingsKey.InputMemory, 1)
                val isOn: Boolean = (savedValue == 1)
                MutableStateFlow(isOn)
        }
        fun updateInputMemoryState(isOn: Boolean) {
                isInputMemoryOn.value = isOn
                val value2save: Int = if (isOn) 1 else 2
                sharedPreferences.edit {
                        putInt(UserSettingsKey.InputMemory, value2save)
                }
        }

        /** 自动更新词库。默认开启；关闭后启动时不再联网检查。 */
        val isAutoLexiconUpdateOn: MutableStateFlow<Boolean> by lazy {
                val savedValue: Int = sharedPreferences.getInt(UserSettingsKey.AutoLexiconUpdate, 1)
                MutableStateFlow(savedValue == 1)
        }
        fun updateAutoLexiconUpdateState(isOn: Boolean) {
                isAutoLexiconUpdateOn.value = isOn
                val value2save: Int = if (isOn) 1 else 2
                sharedPreferences.edit {
                        putInt(UserSettingsKey.AutoLexiconUpdate, value2save)
                }
        }

        /** 仅 Wi-Fi 下载词包。默认开启，避免消耗移动流量。 */
        val isWifiOnlyLexiconUpdateOn: MutableStateFlow<Boolean> by lazy {
                val savedValue: Int = sharedPreferences.getInt(UserSettingsKey.WifiOnlyLexiconUpdate, 1)
                MutableStateFlow(savedValue == 1)
        }
        fun updateWifiOnlyLexiconUpdateState(isOn: Boolean) {
                isWifiOnlyLexiconUpdateOn.value = isOn
                val value2save: Int = if (isOn) 1 else 2
                sharedPreferences.edit {
                        putInt(UserSettingsKey.WifiOnlyLexiconUpdate, value2save)
                }
        }

        /**
         * 立即检查一次词库更新（设置页手动触发）。
         *
         * 手动触发必须有反馈：原实现失败也静默返回 0，用户点完屏幕上什么都不发生，
         * 分不清「已是最新」「连不上」「根本没联网」。这里把结果用 Toast 说清楚。
         */
        fun checkLexiconUpdateNow() {
                lifecycleScope.launch(Dispatchers.IO) {
                        val message: String = when (val result = IncrementalLexiconUpdater.run(applicationContext, force = true)) {
                                is IncrementalLexiconUpdater.UpdateResult.Updated -> {
                                        // 包内词条本地已全有时 inserted 为 0，说「新增 0 条」反而让人以为出错。
                                        if (result.inserted > 0) getString(R.string.lexicon_update_added, result.inserted)
                                        else getString(R.string.lexicon_update_up_to_date)
                                }
                                IncrementalLexiconUpdater.UpdateResult.UpToDate -> getString(R.string.lexicon_update_up_to_date)
                                IncrementalLexiconUpdater.UpdateResult.Failed -> getString(R.string.lexicon_update_failed)
                                IncrementalLexiconUpdater.UpdateResult.Skipped -> getString(R.string.lexicon_update_skipped)
                        }
                        withContext(Dispatchers.Main) {
                                Toast.makeText(applicationContext, message, Toast.LENGTH_SHORT).show()
                        }
                }
        }

        private val selectedLexicons: MutableList<Lexicon> by lazy { mutableListOf() }
        private val memoryHelper by lazy { InputMemoryHelper.shared(applicationContext) }

        fun forgetCandidate(candidate: Candidate? = null, index: Int? = null) = when {
                candidate != null -> memoryHelper.forget(candidate.lexicon)
                index != null -> candidates.value.getOrNull(index)?.let { memoryHelper.forget(it.lexicon) }
                else -> memoryHelper.forget(inspectingCandidate.value.lexicon)
        }
        fun clearInputMemory() {
                lifecycleScope.launch {
                        if (memoryHelper.ensureReady().isSuccess) {
                                memoryHelper.deleteAll { clearLocalEmojiFrequent() }
                        }
                }
        }

        //region EmojiBoard
        private val defaultFrequentEmojis: List<Emoji> by lazy { Elephant.fetchDefaultFrequentEmojis() }
        private val emojiSequence: List<Emoji> by lazy { Elephant.fetchEmojiSequence() }
        val categoryStartIndexMap: MutableStateFlow<Map<EmojiCategory, Int>> by lazy {
                MutableStateFlow(Emoji.categoryStartIndexMap(emojiSequence))
        }
        val emojiBoardEmojis: MutableStateFlow<List<Emoji>> by lazy {
                MutableStateFlow(frequentEmojis + emojiSequence)
        }
        private val frequentEmojis: MutableList<Emoji> by lazy {
                val savedText: String = (sharedPreferences.getString(UserSettingsKey.EmojiFrequent, PresetString.EMPTY) ?: PresetString.EMPTY)
                val codePointTexts: List<String> = savedText.split(",").map { it.trim() }.filter { it.isNotEmpty() }
                val emojiTexts = codePointTexts.map { it.generateSymbol() }
                if (emojiTexts.count() != PresetConstant.FrequentEmojiCount) {
                        defaultFrequentEmojis.toMutableList()
                } else {
                        Emoji.generateFrequentEmojis(emojiTexts).toMutableList()
                }
        }
        fun updateEmojiFrequent(latest: Emoji) {
                val previous: List<String> = frequentEmojis.map { it.text }
                val combined: List<String> = (listOf(latest.text) + previous).distinct()
                if (combined.count() < PresetConstant.FrequentEmojiCount) return
                val update: List<String> = combined.take(PresetConstant.FrequentEmojiCount)
                val value2save: String = update.joinToString(separator = ",") { it.formattedCodePointsText() }
                sharedPreferences.edit {
                        putString(UserSettingsKey.EmojiFrequent, value2save)
                }
                frequentEmojis.clear()
                val newFrequentEmojis = Emoji.generateFrequentEmojis(update)
                frequentEmojis.addAll(newFrequentEmojis)
                emojiBoardEmojis.value = newFrequentEmojis + emojiSequence
        }
        private fun clearLocalEmojiFrequent() {
                sharedPreferences.edit {
                        remove(UserSettingsKey.EmojiFrequent)
                }
                frequentEmojis.clear()
                frequentEmojis.addAll(defaultFrequentEmojis)
                emojiBoardEmojis.value = defaultFrequentEmojis + emojiSequence
        }
        //endregion

        val inspectingCandidate: MutableStateFlow<Candidate> by lazy { MutableStateFlow(Candidate.sample) }
        val inspectedMemory: MutableStateFlow<Pair<Long, Long>> by lazy { MutableStateFlow(Pair(0L, 0L)) }
        fun inspect(candidate: Candidate? = null, index: Int? = null) {
                (candidate ?: index?.let { candidates.value.getOrNull(it) })?.let {
                        inspectedMemory.value = memoryHelper.inspect(it.lexicon)
                        inspectingCandidate.value = it
                        transformTo(KeyboardForm.DetailInspecting)
                }
        }

        val candidateState: MutableStateFlow<Long> by lazy {
                Elephant.connectDatabase(applicationContext)
                Segmenter.prepare()
                NineKeySegmenter.prepare()
                MutableStateFlow(1L)
        }
        val candidates: MutableStateFlow<List<Candidate>> by lazy { MutableStateFlow(emptyList()) }

        /**
         * 候選列表的最後一道整理：去空、去重、保序。
         *
         * 這是**純整理**，不參與排序決策：
         * - 丟掉 text 為空的條目（自定義短語、符號聯想等個別數據源會給空字串，
         *   進了列表就是一個顯示不出字、點下去也不知道上屏甚麼的空白項）；
         * - 同一輪裡「同一個字 + 同一個讀音」只留第一次出現的那個，
         *   位置不動 —— 引擎給的相關度順序原樣保留，所以同一編碼每次的結果都一樣；
         * - 九鍵原本用 `distinct()`，但 [Candidate.equals] 帶 sessionState，
         *   這裡補一層與 sessionState 無關的去重，避免重算時 SessionState 變化造成重複項。
         */
        private fun sanitizeCandidates(source: List<Candidate>): List<Candidate> {
                val seen: MutableSet<String> = mutableSetOf()
                val result: MutableList<Candidate> = mutableListOf()
                for (candidate in source) {
                        if (candidate.text.isBlank()) continue
                        val key: String = if (candidate.isCantonese) {
                                candidate.text + CANDIDATE_KEY_SEPARATOR + candidate.lexicon.toneFreeRomanization
                        } else {
                                candidate.text + CANDIDATE_KEY_SEPARATOR + (candidate.comment ?: PresetString.EMPTY)
                        }
                        if (seen.add(key)) result.add(candidate)
                }
                return result
        }

        /**
         * 統一的候選發布入口：整理 → 寫入 → 同步讀音欄。
         *
         * 所有生成候選的路徑（26 鍵、九鍵、拼音／倉頡／筆畫／拆字反查、符號）都必須走這裡。
         * 舊版只有 26 鍵和九鍵會呼叫 [refreshCandidateSyllables]，反查路徑直接把候選寫進去，
         * 讀音欄於是停留在上一輪輸入的讀音上 —— 點進去看不到任何字，就是
         * 「左侧列出讀音、右侧此讀音暫無候選」的直接來源。
         *
         * 讀音欄與右側候選共用同一份池：先用 [sanitizeCandidates] 整理出真正會顯示的候選，
         * 再由這份候選反推讀音。這樣左欄列出的每個讀音，右側必定至少有候選字，
         * 不會出現「側欄已有讀音、點開卻提示暫無候選」。
         *
         * 舊版允許傳入 syllableSource（完整池）讓讀音欄出現排在截斷之外的讀音，
         * 但那些字根本不會顯示，反而製造空讀音條目，所以統一以顯示池為準。
         *
         * @param display 要顯示的候選（可已截斷）
         */
        private fun publishCandidates(display: List<Candidate>) {
                val clean: List<Candidate> = sanitizeCandidates(display)
                candidates.value = clean
                refreshCandidateSyllables(source = clean)
        }

        //region 候選讀音篩選（只作用於「更多」展開頁的顯示層）
        /**
         * 目前選中的讀音（帶聲調音節，例如 "hou2"）。null 表示不篩選、顯示全部。
         *
         * 這裡刻意不動 [candidates]、[pulses]、預編輯文字與历史栈：
         * 篩選只是展開頁的「顯示過濾」，選詞仍由上屏流程按 [Candidate] 物件處理，
         * 所以既定選詞、上屏、撤回、退格手勢、九鍵 sidebar 篩選都不受影響；
         * 用戶已輸入的編碼也不會被清空。
         */
        val syllableFilter: MutableStateFlow<String?> by lazy { MutableStateFlow(null) }

        /** 當前候選中出現過的讀音（帶聲調），按引擎原始順序去重，供左側篩選欄展示。 */
        val candidateSyllables: MutableStateFlow<List<String>> by lazy { MutableStateFlow(emptyList()) }

        /**
         * 依目前候選池重新計算可篩選讀音，並校正失效的篩選值。
         * 由候選寫入後統一呼叫；篩選值若已不在新候選中，自動回到「全部」。
         *
         * 時序（對標微信/搜狗組詞篩選）：只取每個候選的**第一個音節**去聲調、去重。
         * 雙字/多字詞候選的首音節對應「當前正在輸入的第一個字」，後續音節屬於後面的字，
         * 不能在選定第一個字之前提前列出。選定第一個字後，引擎用剩餘編碼重新生成候選，
         * 此方法被再次呼叫，首音節自然變成下一個字，讀音列表隨之更新。
         *
         * 列表**永遠**等於「當前候選池裡真實出現過的讀音」：
         * 舊版在篩選期間做「只增不減」的合併，換輸入或重新生成後會殘留上一輪的讀音，
         * 點進去看不到任何字（就是「此讀音暫無候選」那一幕）。去掉合併後，
         * 沒有候選的讀音不可能出現在欄裡；若正在篩選的讀音剛好消失，直接回到「全部」，
         * 不會把用戶鎖死在一個空列表上。
         *
         * 去聲調：`gei2` → `gei`；同讀音不同聲調合併為一項。
         *
         * @param source 候選「全量池」。26 鍵傳未截斷的引擎結果，九鍵傳未篩選的原始候選，
         *               這樣列表不會因為顯示上限（120 / 240 條）而少掉本來有字的讀音。
         */
        private fun refreshCandidateSyllables(source: List<Candidate> = candidates.value) {
                val fresh: List<String> = source.asSequence()
                        .filter { it.isCantonese && it.text.isNotBlank() }
                        .map { candidate -> JyutpingSyllableTool.firstWithoutTone(candidate.lexicon.romanization) }
                        .filter { it.isNotEmpty() }
                        .distinct()
                        .toList()
                candidateSyllables.value = fresh
                val current: String? = syllableFilter.value
                if (current != null && fresh.none { it == current }) {
                        syllableFilter.value = null
                }
        }

        /**
         * 點擊左側讀音：切換到該讀音的臨時篩選。
         *
         * - 點**別的**讀音 → 直接切過去（不要求先取消，這是本輪修復的重點）；
         * - 再點**同一個**讀音 → 取消，回到「全部」；
         * - 只改顯示層狀態，不重算候選、不動輸入編碼。
         */
        fun toggleSyllableFilter(syllable: String?) {
                syllableFilter.value = if (syllable != null && syllableFilter.value == syllable) null else syllable
                candidateState.value += 1L
        }

        /** 清空讀音篩選（換輸入框或重新輸入時呼叫）。 */
        fun clearSyllableFilter() {
                syllableFilter.value = null
                candidateSyllables.value = emptyList()
        }

        /**
         * 上屏之後解除讀音篩選。
         *
         * 篩選是「這一輪選字」的臨時視圖，字一上屏它的使命就結束了：
         * 留著會把下一個字的候選也按舊讀音過濾掉，用戶就得手動再點「全部」。
         * 這裡只清篩選值，不清 [candidateSyllables]，避免左欄閃一下空白
         * （候選重算時 [refreshCandidateSyllables] 會自然換成新列表）。
         */
        private fun releaseSyllableFilterAfterCommit() {
                if (syllableFilter.value != null) {
                        syllableFilter.value = null
                }
        }
        //endregion

        private var suggestionJob: Job? = null
        private var inputLengthSequence: List<Int> = emptyList()
        private var pulses: List<InputPulse> by Delegates.observable(emptyList()) { _, _, newValue ->
                suggestionJob?.cancel()
                candidateOffset.value = 0
                val sessionState: Long = candidateState.value + 1L
                val firstPulse: InputPulse? = newValue.firstOrNull()
                when (firstPulse) {
                        null -> {
                                inputLengthSequence = emptyList()
                                currentInputConnection.setComposingText(PresetString.EMPTY, 1)
                                currentInputConnection.finishComposingText()
                                if (isBuffering.value) {
                                        if (isInputMemoryOn.value && selectedLexicons.isNotEmpty()) {
                                                Lexicon.concatenate(selectedLexicons)?.let { memoryHelper.handle(it) }
                                        }
                                        selectedLexicons.clear()
                                        isBuffering.value = false
                                        clearSidebarEntries()
                                }
                                when (keyboardForm.value) {
                                        KeyboardForm.CandidateBoard,
                                        KeyboardForm.DedicatedStroke -> transformTo(KeyboardForm.Primary)
                                        else -> {}
                                }
                                updateCompositionType(CompositionType.Primary)
                                updateSpaceKeyForm()
                                updateReturnKeyForm()
                                candidates.value = emptyList()
                                candidateState.value += 1L
                        }
                        is InputPulse.Basic -> if (firstPulse.isReverseLookupTrigger) {
                                dispatchReverseLookup(pulse = firstPulse, newValue = newValue, sessionState = sessionState)
                        } else {
                                suggest(newValue, sessionState)
                        }
                        is InputPulse.Combined, is InputPulse.Ambiguous -> nineKeySuggest(newValue, sessionState)
                }
        }
        private fun suggest(newValue: List<InputPulse>, sessionState: Long) {
                suggestionJob = CoroutineScope(Dispatchers.Default).launch {
                        val events = newValue.basicEvents
                        val keys = events.map { it.key }
                        val textMarksDeferred = async { if (isEnglishSuggestionsOn.value) Elephant.searchPlainTexts(keys) else emptyList() }
                        val textMarks = textMarksDeferred.await()
                        val text = keys.joinToString(separator = PresetString.EMPTY) { it.text }
                        val segmentation = Segmenter.segment(keys)
                        val memoryDeferred = async { if (isInputMemoryOn.value) memoryHelper.suggest(keys = keys, segmentation = segmentation) else emptyList() }
                        val symbolsDeferred = async { if (isEmojiSuggestionsOn.value) Elephant.searchSymbols(keys = keys, segmentation = segmentation) else emptyList() }
                        val queriedDeferred = async { Researcher.suggest(keys = keys, segmentation = segmentation) }
                        val memory = memoryDeferred.await()
                        val symbols = symbolsDeferred.await()
                        val queried = queriedDeferred.await()
                        val suggestions = Converter.dispatch(
                                memory = memory,
                                defined = emptyList(),
                                texts = textMarks,
                                symbols = symbols,
                                queried = queried,
                                commentForm = RomanizationForm.Full,
                                charset = characterStandard.value,
                                sessionState = sessionState
                        )
                        // 先整理（去空、去重、保序），後面的預編輯文字與候選顯示都用這一份：
                        // 保證「列表第一項」永遠是可上屏的實字，不會指向被丟掉的空條目。
                        val visible: List<Candidate> = sanitizeCandidates(suggestions)
                        val mark: String = run {
                                val isPeculiar = events.any { it.case.isCapitalized } || keys.any { it.isSyllableLetter.negative }
                                if (isPeculiar) return@run events.previewMarkNormalized()
                                val firstCandidate = visible.firstOrNull()
                                if (firstCandidate?.lexicon?.inputCount == keys.size) return@run firstCandidate.lexicon.mark
                                val bestScheme = segmentation.firstOrNull()
                                val leadingLength: Int = bestScheme?.schemeLength ?: 0
                                val leadingMark: String = bestScheme?.previewMark ?: PresetString.EMPTY
                                when (leadingLength) {
                                        0 -> joinedBufferTexts()
                                        text.length -> leadingMark
                                        else -> (leadingMark + PresetString.SPACE + joinedBufferTexts().drop(leadingLength))
                                }
                        }
                        withContext(Dispatchers.Main) {
                                // 舊查詢若已被新的輸入取消，不要再把過期候選寫回去：
                                // 那會讓「明明打了新字母，候選卻回到上一輪」或突然空白。
                                if (!isActive) return@withContext
                                currentInputConnection.setComposingText(mark, 1)
                                publishCandidates(visible.take(120))
                                updateInputSessionStates()
                        }
                }
        }
        private fun nineKeySuggest(newValue: List<InputPulse>, sessionState: Long) {
                suggestionJob = CoroutineScope(Dispatchers.Default).launch {
                        val expansions: List<List<KeypadCombo>> = newValue.keypadComboExpansions
                        val collected: MutableList<Candidate> = mutableListOf()
                        for (combos in expansions) {
                                if (isActive.negative) break
                                val segmentation = NineKeySegmenter.segment(combos)
                                val memoryDeferred = async { if (isInputMemoryOn.value) memoryHelper.nineKeySearch(combos = combos, segmentation = segmentation) else emptyList() }
                                val textMarksDeferred = async { if (isEnglishSuggestionsOn.value) Elephant.queryPlainTexts(combos) else emptyList() }
                                val symbolsDeferred = async { if (isEmojiSuggestionsOn.value) Elephant.nineKeySearchSymbols(combos = combos, segmentation = segmentation) else emptyList() }
                                val queriedDeferred = async { NineKeyResearcher.suggest(combos = combos, segmentation = segmentation) }
                                collected += Converter.dispatch(
                                        memory = memoryDeferred.await(),
                                        defined = emptyList(),
                                        texts = textMarksDeferred.await(),
                                        symbols = symbolsDeferred.await(),
                                        queried = queriedDeferred.await(),
                                        commentForm = RomanizationForm.Full,
                                        charset = characterStandard.value,
                                        sessionState = sessionState
                                )
                        }
                        // 上限從 120 提到 240：多字候選會擠掉單字候選，
                        // 放寬後再配合 updateSidebarEntries 的單字補回，避免選音後缺字。
                        // 先去掉空條目與重複項（同一字同一讀音只留一次），再截斷。
                        val suggestions = sanitizeCandidates(collected).take(240)
                        // 聲調快捷輸入：若已綁定聲調，候選按首音節聲調重排。
                        // 聲調相符的候選排在前面，其餘保留在後面（不清空），
                        // 這樣用戶仍能看到其他聲調的字，不會因一次點錯就無字可選。
                        // 注意：nineKeyCachedCandidates 存的是**未排序**的原始結果，
                        // 聲調排序統一由 applyToneOrder 在顯示層施加，
                        // 這樣取消綁定時才能完整還原列表。
                        val tone: Int? = boundTone.value
                        val toneMatched: List<Candidate>
                        if (tone == null) {
                                toneMatched = suggestions
                        } else {
                                val matched: MutableList<Candidate> = mutableListOf()
                                for (candidate in suggestions) {
                                        val candidateTone: Int? = JyutpingSyllableTool.firstTone(candidate.lexicon.romanization)
                                        // 非粵語候選（英文、表情）沒有聲調，不受聲調約束。
                                        if (candidate.isNotCantonese || candidateTone == null || candidateTone == tone) {
                                                matched.add(candidate)
                                        }
                                }
                                toneMatched = matched
                        }
                        val mark: String = run {
                                val firstCandidate = toneMatched.firstOrNull()
                                if (firstCandidate?.lexicon?.inputCount == (expansions.firstOrNull()?.size ?: 0)) {
                                        firstCandidate.lexicon.mark
                                } else {
                                        expansions.firstOrNull()?.joinToString(separator = PresetString.EMPTY) { it.letters.first() } ?: PresetString.EMPTY
                                }
                        }
                        withContext(Dispatchers.Main) {
                                // 輸入已換成新字母時，舊查詢的結果不要覆蓋當前候選
                                if (!isActive) return@withContext
                                // 聲調快捷：長按綁定聲調後，把聲調數字顯示在預編輯文字裡，
                                // 與原版 QWERTY 直接按數字鍵的顯示一致（dim → dim4）。
                                // 候選註釋本來就是 Full 讀音（如 dim4），所以候選欄與輸入框
                                // 兩處都能看到同一個數字，不會一邊有、一邊沒有。
                                //
                                // 關鍵是「替換」不是「追加」：先把 mark 末尾既有的聲調數字剝掉，
                                // 再補上新的。這樣把 1 改成 2 得到的是 dim2，不會變成 dim12
                                //（兩個數字連寫，即「一二」）。
                                val toneStrippedMark: String = mark.dropLastWhile { it.isCantoneseToneDigit }
                                val visibleMark: String = toneStrippedMark + (tone?.toString() ?: PresetString.EMPTY)
                                currentInputConnection.setComposingText(visibleMark, 1)
                                nineKeyCachedCandidates = suggestions
                                updateSidebarEntries(shouldRefresh = true)
                                updateInputSessionStates()
                        }
                }
        }
        /**
         * 反查分發：緩衝區首位是 R / V / X / Q 時進入反查模式。
         *
         * - R：普通話拼音反查。九鍵走 [nineKeyPinyinReverseLookup]（按鍵位拼碼），
         *      26 鍵走 PinyinResearcher（按字母）；
         * - V：倉頡 / 速成反查，跟隨 [cangjieVariant]；
         * - X：筆畫反查，可依 [useDedicatedStrokeLayout] 切換九鍵筆畫鍵盤；
         * - Q：拆字反查。九鍵走 [nineKeyStructureReverseLookup]（按部件讀音）。
         *
         * 觸發鍵本身保留在緩衝區（所以下面查詢都是 drop(1)），
         * 這樣預編輯文字才能顯示成「r man」這種直觀形式。
         */
        private fun dispatchReverseLookup(pulse: InputPulse.Basic, newValue: List<InputPulse>, sessionState: Long) {
                when (pulse.event.key) {
                        VirtualInputKey.letterR -> if (keyboardLayout.value.isNineKey) {
                                nineKeyPinyinReverseLookup(newValue, sessionState)
                        } else {
                                suggestionJob = CoroutineScope(Dispatchers.Default).launch {
                                        val allKeys = newValue.basicEvents.map { it.key }
                                        val textMarksDeferred = async { if (isEnglishSuggestionsOn.value) Elephant.searchPlainTexts(allKeys) else emptyList() }
                                        val textMarks = textMarksDeferred.await()
                                        val keys = allKeys.drop(1)
                                        val segmentation = PinyinSegmenter.segment(keys)
                                        val queriedDeferred = async { PinyinResearcher.reverseLookup(keys, segmentation) }
                                        val queried = queriedDeferred.await()
                                        val suggestions = Converter.transformed(lexicons = (textMarks + queried), commentForm = RomanizationForm.Full, charset = characterStandard.value, sessionState = sessionState)
                                        val bufferText = joinedBufferTexts()
                                        val tailMark: String = if (keys.isEmpty()) PresetString.EMPTY else run {
                                                val firstLexicon = queried.firstOrNull()
                                                if (firstLexicon != null && firstLexicon.inputCount == keys.size) return@run firstLexicon.mark
                                                val bestScheme = segmentation.firstOrNull()
                                                val leadingLength: Int = bestScheme?.schemeLength ?: 0
                                                val leadingText: String = bestScheme?.previewMark ?: PresetString.EMPTY
                                                when (leadingLength) {
                                                        0 -> bufferText.drop(1)
                                                        keys.size -> leadingText
                                                        else -> (leadingText + PresetString.SPACE + bufferText.drop(leadingLength + 1))
                                                }
                                        }
                                        val mark: String = if (keys.isEmpty()) bufferText.take(1) else (bufferText.take(1) + PresetString.SPACE + tailMark)
                                        withContext(Dispatchers.Main) {
                                                updateCompositionType(CompositionType.Pinyin)
                                                currentInputConnection.setComposingText(mark, 1)
                                                publishCandidates(suggestions)
                                                updateInputSessionStates()
                                        }
                                }
                        }
                        VirtualInputKey.letterV -> suggestionJob = CoroutineScope(Dispatchers.Default).launch {
                                val allKeys = newValue.basicEvents.map { it.key }
                                val textMarksDeferred = async { if (isEnglishSuggestionsOn.value) Elephant.searchPlainTexts(allKeys) else emptyList() }
                                val textMarks = textMarksDeferred.await()
                                val keys = allKeys.drop(1)
                                val cangjieRadicals = keys.mapNotNull { CangjieConverter.cangjieOf(it) }
                                val isValidSequence: Boolean = cangjieRadicals.isNotEmpty() && (cangjieRadicals.size == keys.size)
                                val mark: String = if (isValidSequence) cangjieRadicals.joinToString(separator = PresetString.EMPTY) else joinedBufferTexts()
                                val queried: List<Lexicon> = if (isValidSequence.negative) emptyList() else {
                                        val queriedDeferred = async { Cangjie.reverseLookup(keys, cangjieVariant.value) }
                                        queriedDeferred.await()
                                }
                                val suggestions = Converter.transformed(lexicons = (textMarks + queried), commentForm = RomanizationForm.Full, charset = characterStandard.value, sessionState = sessionState)
                                withContext(Dispatchers.Main) {
                                        updateCompositionType(CompositionType.Cangjie)
                                        currentInputConnection.setComposingText(mark, 1)
                                        publishCandidates(suggestions)
                                        updateInputSessionStates()
                                }
                        }
                        VirtualInputKey.letterX -> suggestionJob = CoroutineScope(Dispatchers.Default).launch {
                                val allKeys = newValue.basicEvents.map { it.key }
                                val textMarksDeferred = async { if (isEnglishSuggestionsOn.value) Elephant.searchPlainTexts(allKeys) else emptyList() }
                                val textMarks = textMarksDeferred.await()
                                val keys = allKeys.drop(1)
                                val isValidSequence: Boolean = keys.isNotEmpty() && StrokeVirtualKey.isValidStrokes(keys)
                                val mark: String = if (isValidSequence) StrokeVirtualKey.displayStrokesOf(keys) else joinedBufferTexts()
                                val queried: List<Lexicon> = if (isValidSequence.negative) emptyList() else {
                                        val queriedDeferred = async { Stroke.reverseLookup(keys) }
                                        queriedDeferred.await()
                                }
                                val suggestions = Converter.transformed(lexicons = (textMarks + queried), commentForm = RomanizationForm.Full, charset = characterStandard.value, sessionState = sessionState)
                                withContext(Dispatchers.Main) {
                                        if (useDedicatedStrokeLayout.value && keyboardForm.value.isDedicatedStroke.negative) {
                                                transformTo(KeyboardForm.DedicatedStroke)
                                        } else {
                                                updateCompositionType(CompositionType.Stroke)
                                        }
                                        currentInputConnection.setComposingText(mark, 1)
                                        publishCandidates(suggestions)
                                        updateInputSessionStates()
                                }
                        }
                        VirtualInputKey.letterQ -> if (keyboardLayout.value.isNineKey) {
                                nineKeyStructureReverseLookup(newValue, sessionState)
                        } else {
                                suggestionJob = CoroutineScope(Dispatchers.Default).launch {
                                        val allKeys = newValue.basicEvents.map { it.key }
                                        val textMarksDeferred = async { if (isEnglishSuggestionsOn.value) Elephant.searchPlainTexts(allKeys) else emptyList() }
                                        val textMarks = textMarksDeferred.await()
                                        val keys = allKeys.drop(1)
                                        val segmentation = Segmenter.segment(keys)
                                        val queried: List<Lexicon> = if (keys.isEmpty()) emptyList() else {
                                                val queriedDeferred = async { Structure.reverseLookup(keys, segmentation) }
                                                queriedDeferred.await()
                                        }
                                        val suggestions = Converter.transformed(lexicons = (textMarks + queried), commentForm = RomanizationForm.Full, charset = characterStandard.value, sessionState = sessionState)
                                        val bufferText = joinedBufferTexts()
                                        val tailMark: String = if (keys.isEmpty()) PresetString.EMPTY else run {
                                                val isPeculiar = newValue.basicEvents.any { it.isCapitalized } || keys.any { it.isSyllableLetter.negative }
                                                if (isPeculiar) return@run bufferText.drop(1).toneConverted().markFormatted()
                                                val bestScheme = segmentation.firstOrNull()
                                                val leadingLength: Int = bestScheme?.schemeLength ?: 0
                                                val leadingMark: String = bestScheme?.previewMark ?: PresetString.EMPTY
                                                when (leadingLength) {
                                                        0 -> bufferText.drop(1)
                                                        keys.size -> leadingMark
                                                        else -> (leadingMark + PresetString.SPACE + bufferText.drop(leadingLength + 1))
                                                }
                                        }
                                        val mark: String = if (keys.isEmpty()) bufferText.take(1) else (bufferText.take(1) + PresetString.SPACE + tailMark)
                                        withContext(Dispatchers.Main) {
                                                currentInputConnection.setComposingText(mark, 1)
                                                publishCandidates(suggestions)
                                                updateInputSessionStates()
                                        }
                                }
                        }
                        else -> suggest(newValue, sessionState)
                }
        }

        /**
         * 九鍵拼音反查：左上角按 R 之後，用九鍵上的字母組合反查普通話讀音對應的漢字。
         * 觸發鍵 R 本身保留在緩衝區首位，作為「這是反查模式」的標記，因此查詢時要 drop(1)。
         */
        private fun nineKeyPinyinReverseLookup(newValue: List<InputPulse>, sessionState: Long) {
                suggestionJob = CoroutineScope(Dispatchers.Default).launch {
                        val keys = newValue.drop(1).keypadCombos
                        if (keys.isEmpty()) {
                                withContext(Dispatchers.Main) {
                                        currentInputConnection.setComposingText(VirtualInputKey.letterR.text, 1)
                                        publishCandidates(emptyList())
                                        updateInputSessionStates()
                                }
                        } else {
                                val segmentation = PinyinNineKeySegmenter.segment(keys)
                                val queriedDeferred = async { PinyinResearcher.nineKeyReverseLookup(keys, segmentation) }
                                val queried = queriedDeferred.await()
                                val suggestions = Converter.transformed(lexicons = queried, commentForm = RomanizationForm.Full, charset = characterStandard.value, sessionState = sessionState)
                                val tailMark: String = run {
                                        val firstCandidate = suggestions.firstOrNull()
                                        if (firstCandidate?.lexicon?.inputCount == keys.size) {
                                                firstCandidate.lexicon.mark
                                        } else {
                                                keys.joinToString(separator = PresetString.EMPTY) { it.letters.first() }
                                        }
                                }
                                val mark: String = VirtualInputKey.letterR.text + PresetString.SPACE + tailMark
                                withContext(Dispatchers.Main) {
                                        currentInputConnection.setComposingText(mark, 1)
                                        publishCandidates(suggestions)
                                        updateInputSessionStates()
                                }
                        }
                }
        }

        /** 拆字反查：用九鍵輸入部件讀音，反查由這些部件組成的字。 */
        private fun nineKeyStructureReverseLookup(newValue: List<InputPulse>, sessionState: Long) {
                suggestionJob = CoroutineScope(Dispatchers.Default).launch {
                        val combos = newValue.drop(1).keypadCombos
                        val segmentation = NineKeySegmenter.segment(combos)
                        val queried = Structure.nineKeyReverseLookup(combos, segmentation)
                        val suggestions = Converter.transformed(lexicons = queried, commentForm = RomanizationForm.Full, charset = characterStandard.value, sessionState = sessionState)
                        val tailMark: String = suggestions.firstOrNull()?.lexicon?.mark ?: combos.joinToString(separator = PresetString.EMPTY) { it.letters.first() }
                        val mark: String = if (combos.isEmpty()) VirtualInputKey.letterQ.text else (VirtualInputKey.letterQ.text + PresetString.SPACE + tailMark)
                        withContext(Dispatchers.Main) {
                                currentInputConnection.setComposingText(mark, 1)
                                publishCandidates(suggestions)
                                updateInputSessionStates()
                        }
                }
        }

        private fun updateInputSessionStates() {
                if (isBuffering.value.negative) {
                        isBuffering.value = true
                }
                candidateState.value += 1L
                updateSpaceKeyForm()
                updateReturnKeyForm()
        }

        val isBuffering: MutableStateFlow<Boolean> by lazy { MutableStateFlow(false) }
        fun clearBuffer() {
                inputLengthSequence = emptyList()
                if (pulses.isNotEmpty()) {
                        pulses = emptyList()
                }
                clearBoundToneSilently()
        }
        private fun joinedBufferTexts(): String = pulses.joinToString(separator = PresetString.EMPTY) { it.text }
        fun handle(key: VirtualInputKey) {
                if (isKeyInputSuppressed) return
                val isCantoneseComposeMode: Boolean = inputMethodMode.value.isCantonese && keyboardForm.value.isBufferable
                val shouldAppendEvent: Boolean = key.isLetter || (isBuffering.value && (key.isToneNumber || key.isApostrophe))
                if (isCantoneseComposeMode && shouldAppendEvent) {
                        val newEvent = BasicInputEvent(key = key, case = keyboardCase.value)
                        inputLengthSequence = inputLengthSequence + 1
                        pulses = pulses + InputPulse.Basic(newEvent)
                } else if (isBuffering.value) {
                        val keyText: String = if (keyboardCase.value.isLowercased) key.text else key.text.uppercase()
                        val text: String = joinedBufferTexts() + keyText
                        commitTextAndRecord(text)
                        clearBuffer()
                } else {
                        val text: String = if (keyboardCase.value.isLowercased) key.text else key.text.uppercase()
                        commitTextAndRecord(text)
                }
                adjustKeyboardCase()
        }
        fun process(text: String) {
                if (isKeyInputSuppressed) return
                val shouldAppendEvents: Boolean = inputMethodMode.value.isCantonese && keyboardForm.value.isBufferable
                if (shouldAppendEvents.negative) {
                        commitTextAndRecord(text)
                        adjustKeyboardCase()
                        return
                }
                val firstCharacter: Char? = text.firstOrNull()
                val shouldAppendText: Boolean = (firstCharacter?.isBasicLatinLetter == true) || (isBuffering.value && firstCharacter?.isCantoneseToneDigit == true)
                if (shouldAppendText.negative) {
                        if (isBuffering.value) {
                                val bufferedText: String = joinedBufferTexts() + text
                                commitTextAndRecord(bufferedText)
                                clearBuffer()
                        } else {
                                commitTextAndRecord(text)
                        }
                        adjustKeyboardCase()
                        return
                }
                val keys = text.lowercase().mapNotNull { VirtualInputKey.matchVirtualInputKey(it) }
                if (keys.isEmpty()) {
                        commitTextAndRecord(text)
                        adjustKeyboardCase()
                        return
                }
                val shouldConvertKeys: Boolean = keyboardLayout.value.isTripleStroke &&
                        (inputLengthSequence.lastOrNull() == 2) &&
                        (keys == VirtualInputKey.gwInputKeys) &&
                        (pulses.takeLast(2).basicEvents.map { it.key } == VirtualInputKey.gwInputKeys)
                val newKeys: List<VirtualInputKey> = if (shouldConvertKeys) VirtualInputKey.kwInputKeys else keys
                val case = keyboardCase.value
                val newPulses = newKeys.map { InputPulse.Basic(BasicInputEvent(key = it, case = case)) }
                if (shouldConvertKeys) {
                        pulses = pulses.dropLast(2) + newPulses
                } else {
                        inputLengthSequence = inputLengthSequence + keys.size
                        pulses = pulses + newPulses
                }
                adjustKeyboardCase()
        }
        fun input(text: String) {
                if (isKeyInputSuppressed) return
                commitTextAndRecord(text)
                adjustKeyboardCase()
        }
        fun nineKeyHandle(combo: KeypadCombo) {
                if (isKeyInputSuppressed) return
                pulses = pulses + InputPulse.Combined(combo)
        }
        fun nineKeyHandleAmbiguous(sequences: List<List<KeypadCombo>>) {
                if (isKeyInputSuppressed) return
                pulses = pulses + InputPulse.Ambiguous(sequences)
        }
        /**
         * 撤回最後寫入的一個九宮格編碼。
         *
         * 聲調快捷的六個鍵採用「按下即輸入、長按再撤回」的策略：
         * 短按完全零延遲（與原版一字不差），長按成立時把剛寫入的那個字母撤掉，
         * 換成綁定聲調——這樣長按就不會殘留一個多餘的字母。
         */
        fun nineKeyRevertLast() {
                if (pulses.isNotEmpty()) {
                        pulses = pulses.dropLast(1)
                }
        }
        fun nineKeyProcess(virtual: VirtualInputKey? = null) {
                if (isKeyInputSuppressed) return
                val virtual: VirtualInputKey = virtual ?: VirtualInputKey.letterR
                if (virtual.isApostrophe) return // Apostrophe support is not yet implemented
                val event = BasicInputEvent(key = virtual, case = KeyboardCase.Lowercased)
                pulses = pulses + InputPulse.Basic(event)
        }
        /** 側欄讀音列表。用不可變 List，避免原地 removeAt / sort 造成 index 錯位。 */
        val sidebarEntries: MutableStateFlow<List<SidebarEntry>> by lazy { MutableStateFlow(emptyList()) }
        private var selectedSidebarEntries: List<SidebarEntry> = emptyList()
        private var nineKeyCachedCandidates: List<Candidate> = emptyList()
        /**
         * 側欄選音。這是**臨時篩選**，不是鎖定：
         * - 點沒選中的讀音 → 直接切到該讀音（不追加成序列、也不碰其他項）；
         * - 點已經選中的讀音 → 取消，回到全部；
         * - 側欄列表本身永遠按「未篩選」的完整候選計算，所以點完不會把別的讀音弄丟。
         */
        fun handleSidebarTap(index: Int, entry: SidebarEntry) {
                val tapped: String = entry.text
                val isSelectedBefore: Boolean = selectedSidebarEntries.any { it.text == tapped }
                selectedSidebarEntries = if (isSelectedBefore) {
                        emptyList()
                } else {
                        listOf(SidebarEntry(text = tapped, isSelected = true))
                }
                updateSidebarEntries()
                candidateState.value += 1L
        }
        private fun updateSidebarEntries(shouldRefresh: Boolean = false) {
                // 聲調排序在這一層統一施加：原始結果存在 nineKeyCachedCandidates，
                // 對外顯示的候選則是「聲調排序後 + 側欄篩選後」的結果。
                val toneOrdered: List<Candidate> = applyToneOrder(nineKeyCachedCandidates)
                // 側欄讀音**永遠**以完整候選計算，不因篩選而縮成只剩一項，
                // 這樣點過的讀音仍在原位、隨時能切換到下一個。
                // 讀音一律用 firstWithoutTone 取（與展開頁篩選欄同一套規則），
                // 空候選直接跳過：詞庫裡沒有字可出的讀音不該出現在欄裡。
                val syllables: List<String> = toneOrdered.mapNotNull { item ->
                        if (item.isNotCantonese || item.text.isBlank()) null else JyutpingSyllableTool.firstWithoutTone(item.lexicon.romanization).ifEmpty { null }
                }.distinct()
                // shouldRefresh 表示輸入序列剛變過、需要換一批候選。
                // 舊版在這裡無條件清空選中讀音：用戶點了側欄讀音後，
                // 若正好趕上一次落後完成的後台查詢，選擇會被它清掉，看起來像「點了沒反應」。
                // 現在只丟掉「新候選裡已不存在」的讀音，仍然有效的選擇原樣保留。
                if (shouldRefresh && selectedSidebarEntries.isNotEmpty()) {
                        val stillValid: List<SidebarEntry> = selectedSidebarEntries.filter { it.text in syllables }
                        if (stillValid.size != selectedSidebarEntries.size) {
                                selectedSidebarEntries = stillValid
                        }
                }
                val selected: List<String> = selectedSidebarEntries.map { it.text }
                val display: List<Candidate> = if (selected.isEmpty()) {
                        toneOrdered
                } else {
                        val selectedCount: Int = selected.size
                        val filtered: List<Candidate> = toneOrdered.filter { item ->
                                val parts: List<String> = item.lexicon.romanization.filterNot { it.isCantoneseToneDigit }.split(PresetString.SPACE)
                                return@filter if (parts.size < selectedCount) selected.take(parts.size) == parts else parts.take(selectedCount) == selected
                        }
                        // 選音後補回單字候選：多字詞會把單字擠出列表，而單字的
                        // anchors_9key 只有首字母碼，按錨點查會落進幾千條的大池子裡被截斷。
                        // 這裡用首音節的完整拼碼精確補回，保證「選了 wan 就一定能看到云」。
                        supplementSingleCharacterCandidates(source = filtered, firstSyllable = selected.firstOrNull())
                }
                // 側欄條目帶上選中態：點過的讀音留在原位高亮，不開新的、不排序，
                // 讓「選中 / 取消」在同一個位置就有明確的視覺回饋。
                sidebarEntries.value = syllables.map { SidebarEntry(text = it, isSelected = it in selected) }
                // 讀音欄與右側候選同源：都由 display 反推。
                // 舊版傳入未篩選的 toneOrdered，讓左欄列著「完整池」的讀音、
                // 右欄卻顯示「篩選後」的候選 —— 點一個右側沒字的讀音就出現
                //「此讀音暫無候選」。統一成同一份池後，左欄每個讀音點開必有字。
                publishCandidates(display)
        }
        private fun clearSidebarEntries() {
                sidebarEntries.value = emptyList()
                selectedSidebarEntries = emptyList()
        }

        /** 把單個粵拼音節轉成九鍵按鍵序列；音節含非法字母（如粵拼不用的 q/r/v）時回傳 null。 */
        private fun combosForSyllable(syllable: String): List<KeypadCombo>? {
                if (syllable.isEmpty()) return null
                val combos: MutableList<KeypadCombo> = mutableListOf()
                for (letter in syllable) {
                        val combo: KeypadCombo = KeypadCombo.entries.firstOrNull { it.letters.contains(letter.toString()) } ?: return null
                        combos.add(combo)
                }
                return combos.ifEmpty { null }
        }

        /**
         * 選中首音節後，用該音節的完整九鍵拼碼精確補回單字候選。
         *
         * 為甚麼需要補：單字的 anchors_9key 只存首字母碼（云 wan4 → 9），
         * 按首字母查 wan 會得到 5891 個單字，云 排第 201 位，
         * 無論上限是 80 還是 200 都會被截掉。改用 spell_9key（云 → 926）
         * 精確匹配後結果集只有幾百條，既快又不丟字。
         */
        private fun supplementSingleCharacterCandidates(source: List<Candidate>, firstSyllable: String?): List<Candidate> {
                if (firstSyllable.isNullOrEmpty()) return source
                val combos: List<KeypadCombo> = combosForSyllable(firstSyllable) ?: return source
                val matched: List<Lexicon> = NineKeyResearcher.spellMatchAnyComplexity(combos = combos, limit = 600)
                        .filter { it.input.length == firstSyllable.length }
                        .filter { JyutpingSyllableTool.firstWithoutTone(it.romanization) == firstSyllable }
                // 走一遍统一的候选转换：补回来的单字也要跟随「简/繁」设置，
                // 否则九键里选过读音之后，补出来的字会突然变回繁体。
                val extras: List<Candidate> = Converter.transformed(
                        lexicons = matched,
                        commentForm = RomanizationForm.Full,
                        charset = characterStandard.value,
                        sessionState = candidateState.value
                )
                if (extras.isEmpty()) return source
                val existing: Set<Pair<String, String>> = source.map { it.lexicon.text to it.lexicon.romanization }.toSet()
                val additions: List<Candidate> = extras.filter { (it.lexicon.text to it.lexicon.romanization) !in existing }
                if (additions.isEmpty()) return source
                // 單字候選接在後面而不是插到最前：不改變用戶已經習慣的詞組優先順序，
                // 只是保證它們「存在」，下滑展開就能找到。
                return source + additions
        }

        /** 清空輸入緩衝時一併清掉聲調綁定，避免綁定殘留影響下一次輸入。 */
        private fun clearBoundToneSilently() {
                boundTone.value = null
        }

        fun selectCandidate(candidate: Candidate? = null, index: Int = 0) {
                val item: Candidate = candidate ?: candidates.value.getOrNull(index) ?: return
                commitTextAndRecord(item.text)
                // 字上屏 = 這一輪選字結束：左欄臨時讀音篩選與九鍵側欄選音同時解除
                releaseSyllableFilterAfterCommit()
                if (selectedSidebarEntries.isNotEmpty()) {
                        selectedSidebarEntries = emptyList()
                }
                if (item.isCantonese) {
                        selectedLexicons.add(item.lexicon)
                } else {
                        selectedLexicons.clear()
                }
                when (keyboardLayout.value) {
                        KeyboardLayout.Qwerty, KeyboardLayout.TripleStroke -> {
                                val inputLength: Int = item.lexicon.inputCount
                                var tail = pulses.drop(inputLength)
                                while (tail.firstOrNull()?.isApostrophe ?: false) {
                                        tail = tail.drop(1)
                                }
                                val tailLength = tail.size
                                if (tailLength < 1) {
                                        clearBuffer()
                                } else {
                                        inputLengthSequence = inputLengthSequence.takeLast(tailLength)
                                        pulses = pulses.takeLast(tailLength)
                                }
                        }
                        KeyboardLayout.NineKey, KeyboardLayout.NineKeyReverse -> pulses = pulses.dropInputUnits(item.lexicon.inputCount)

                }
                // 選詞後聲調綁定即失效：聲調只作用於「當前這個字」，
                // 選完進入下一個音節，應由用戶重新指定聲調。
                if (boundTone.value != null) {
                        boundTone.value = null
                }
        }
        /**
         * 撤回上一次提交的文字。
         *
         * 功能固有局限：
         * 1. 如果用户移动光标之后再触发撤回，会错误删除光标前面别的文字；
         * 2. 部分网页、特殊输入框的 InputConnection 支持不佳，有可能删不掉；
         * 3. 不会自动同步用户手动按退格的操作，栈和实际文字有可能不一致。
         *
         * @return true 表示执行了撤回；false 表示栈为空，未做任何操作。
         */
        fun undoLastCommit(): Boolean {
                if (committedLengthStack.isEmpty()) return false
                val length = committedLengthStack.removeLast()
                currentInputConnection.deleteSurroundingText(length, 0)
                return true
        }

        /**
         * 退格键上滑第一层：**清空光标之前的全部内容，并且把这段内容写进撤销栈**。
         *
         * 规则：
         * 1. 光标之后的文字原样保留，不使用全选删除，也不碰 afterCursor；
         * 2. 删除用 deleteSurroundingText(n, 0)，删完光标停在原处 —— 也就是紧挨着保留下来的后半段文字，
         *    视觉上就是「光标位置没动，前面的字没了」；
         * 3. 预编辑中的拼音缓冲一并清掉（它不是已上屏文字）；
         * 4. 被删掉的前半段整条记入撤销栈，作为**独立的一段**，右滑一次就能整段写回。
         *
         * 局限：部分网页/自定义输入框对超长文本读取有限制，极端长文本可能删不完。
         */
        fun clearInputField() {
                clearBuffer()
                inputHistory.sealDeletionSegment()
                inBatchEdit {
                        currentInputConnection.setComposingText(PresetString.EMPTY, 1)
                        currentInputConnection.finishComposingText()
                        val clearingText: String = collectTextBeforeCursor()
                        if (clearingText.isNotEmpty()) {
                                inputHistory.recordDeletion(clearingText)
                        }
                        // 只删光标之前：光标之后的文字与光标相对位置都保持不变
                        deleteTextBeforeCursor()
                }
                // 这一整段到此收口：下一次删除是新的一段
                inputHistory.sealDeletionSegment()
                committedLengthStack.clear()
        }

        /**
         * 退格键上滑第二层：输入框本来就是空的，再上滑一次 = **清空撤销历史**。
         *
         * 等于「清回收站」：手上已经没有文字可删，再滑就是明确表示
         * 「之前那些删掉的也不要了」。此后右滑再也恢复不回来。
         * 只在设置里开启了「二次清空」时才执行；不再弹任何提示条
         *（原先那条 Toast 在部分机型上根本弹不出来，留着只会让人以为坏了，已删除）。
         */
        fun clearUndoStack() {
                inputHistory.clear()
                committedLengthStack.clear()
                if (isUndoStackClearedNoticeEnabled.value) {
                        Toast.makeText(applicationContext, getString(R.string.undo_stack_cleared_notice), Toast.LENGTH_SHORT).show()
                }
        }

        /**
         * 读取光标之前的全部文字，供清屏记录历史。
         *
         * 采用「逐步放大读取长度」而不是一次读 10 万字符：多数输入框对单次读取长度有限制，
         * 返回长度小于请求长度就说明已经读到开头。
         */
        private fun collectTextBeforeCursor(): String {
                var requestedLength: Int = 1000
                while (requestedLength <= 100_000) {
                        val text: String = currentInputConnection.getTextBeforeCursor(requestedLength, 0)?.toString().orEmpty()
                        if (text.length < requestedLength) return text
                        requestedLength += 1000
                }
                return currentInputConnection.getTextBeforeCursor(100_000, 0)?.toString().orEmpty()
        }

        /** 分块删除光标之前的文字，避免部分输入框对超长 getTextBeforeCursor 的限制。 */
        private fun deleteTextBeforeCursor() {
                var remainingBudget: Int = 100_000
                while (remainingBudget > 0) {
                        val length: Int = currentInputConnection.getTextBeforeCursor(minOf(remainingBudget, 1000), 0)?.length ?: 0
                        if (length <= 0) return
                        currentInputConnection.deleteSurroundingText(length, 0)
                        remainingBudget -= length
                }
        }

        fun backspace() {
                if (isBuffering.value) {
                        when (keyboardLayout.value) {
                                KeyboardLayout.Qwerty -> {
                                        inputLengthSequence = inputLengthSequence.dropLast(1)
                                        pulses = pulses.dropLast(1)
                                }
                                KeyboardLayout.TripleStroke -> {
                                        val lastInputLength: Int = inputLengthSequence.lastOrNull() ?: return
                                        inputLengthSequence = inputLengthSequence.dropLast(1)
                                        pulses = pulses.dropLast(lastInputLength)
                                }
                                KeyboardLayout.NineKey, KeyboardLayout.NineKeyReverse -> {
                                        pulses = pulses.dropLast(1)
                                }
                        }
                } else {
                        val hasSelectedText: Boolean = currentInputConnection.getSelectedText(0).isNullOrEmpty().negative
                        if (hasSelectedText) {
                                recordSelectionBeforeDelete()
                                commitTextAndRecord(PresetString.EMPTY)
                        } else {
                                // 删除动作本身不变，仍然走 sendDownUpKeyEvents(KEYCODE_DEL)，
                                // 只是在删之前顺手把「将被删掉的字」记进历史栈，
                                // 这样单击删除也能被右滑撤销（之前单击删的字根本不在栈里，所以撤销时灵时不灵）
                                recordCharacterBeforeDelete()
                                sendDownUpKeyEvents(KeyEvent.KEYCODE_DEL)
                        }
                }
        }

        /**
         * 单击删除前记录光标前将被删掉的一个字符（代理对按整体记）。
         *
         * 只读不写，不改变删除路径；读不到内容（少数自定义输入框）就直接跳过，不影响删除。
         */
        private fun recordCharacterBeforeDelete() {
                val connection: InputConnection = currentInputConnection ?: return
                val rawBeforeCursor: CharSequence? = connection.getTextBeforeCursor(2, 0)
                if (rawBeforeCursor == null) {
                        // 输入框读不到内容（少数网页、自定义控件）：按自己上屏过的文字推断，
                        // 否则这一下删掉的字永远撤不回来。
                        inputHistory.lastCommittedTail(1)?.let { guessed -> inputHistory.recordDeletion(guessed) }
                        return
                }
                val beforeCursor: String = rawBeforeCursor.toString()
                if (beforeCursor.isEmpty()) return
                val isSurrogatePair: Boolean = beforeCursor.length >= 2 &&
                        beforeCursor.last().isLowSurrogate() &&
                        beforeCursor[beforeCursor.length - 2].isHighSurrogate()
                val deletedText: String = if (isSurrogatePair) beforeCursor.takeLast(2) else beforeCursor.takeLast(1)
                inputHistory.recordDeletion(deletedText)
        }

        /** 单击删除有选区时，把整段被删掉的选中文字记进历史栈。 */
        private fun recordSelectionBeforeDelete() {
                val selected: String = currentInputConnection.getSelectedText(0)?.toString().orEmpty()
                if (selected.isEmpty()) return
                inputHistory.recordDeletion(selected)
        }
        /**
         * 删除光标前的一个字符，并把被删掉的内容记进 [inputHistory]，供右滑撤销使用。
         *
         * 与 [backspace] 的分工：
         * - [backspace] 是「单击删除键」的原有路径，用 sendDownUpKeyEvents 模拟物理删除键，
         *   兼容性最好，但拿不到被删的是什么字，所以不记录、不可恢复；
         * - 本方法专供滑动手势，用 getTextBeforeCursor + deleteSurroundingText 删除，
         *   能读到被删文字；个别只认物理按键的输入框读不到内容时会退化为模拟按键。
         *
         * @return true 表示删掉了已上屏的文字；false 表示只是消掉了未上屏的拼音缓冲，
         *         或者没有可删的内容。
         */
        fun deleteCommittedCharacter(): Boolean {
                // 预编辑状态先按原有逻辑退拼音，不碰已上屏内容
                if (isBuffering.value) {
                        backspace()
                        return false
                }
                val connection: InputConnection = currentInputConnection ?: return false
                val selectedText: CharSequence? = connection.getSelectedText(0)
                if (selectedText.isNullOrEmpty().not()) {
                        val content: String = selectedText.toString()
                        inputHistory.recordDeletion(content)
                        connection.commitText(PresetString.EMPTY, 1)
                        return true
                }
                val beforeCursor: String = connection.getTextBeforeCursor(2, 0)?.toString().orEmpty()
                if (beforeCursor.isEmpty()) {
                        // 读不到光标前的内容：退化为模拟删除键，删掉了但无法记录（不可撤销）
                        sendDownUpKeyEvents(KeyEvent.KEYCODE_DEL)
                        return true
                }
                // 代理对（emoji、扩展区汉字）必须整体删除，否则会留下半个字符
                val isSurrogatePair: Boolean = beforeCursor.length >= 2 &&
                        beforeCursor.last().isLowSurrogate() &&
                        beforeCursor[beforeCursor.length - 2].isHighSurrogate()
                val deleteLength: Int = if (isSurrogatePair) 2 else 1
                val deletedText: String = beforeCursor.takeLast(deleteLength)
                inputHistory.recordDeletion(deletedText)
                connection.deleteSurroundingText(deleteLength, 0)
                return true
        }

        /**
         * 删掉光标前的 [length] 个码元。
         *
         * 先读光标前文字再 deleteSurroundingText；读不到（少数网页、自定义输入框）
         * 就退化成多次模拟删除键，保证「退回上屏文字」至少能退掉内容。
         */
        private fun deleteCharactersBeforeCursor(length: Int): Boolean {
                if (length <= 0) return false
                val connection: InputConnection = currentInputConnection ?: return false
                val rawBeforeCursor: CharSequence? = connection.getTextBeforeCursor(length, 0)
                if (rawBeforeCursor == null) {
                        // 读不到内容：退化成多次模拟删除键，至少把字退掉
                        repeat(length.coerceAtMost(32)) { sendDownUpKeyEvents(KeyEvent.KEYCODE_DEL) }
                        return true
                }
                val beforeCursor: String = rawBeforeCursor.toString()
                if (beforeCursor.isEmpty()) return false
                connection.deleteSurroundingText(minOf(length, beforeCursor.length), 0)
                return true
        }

        /**
         * 右滑撤销：把**最近一段**被删掉的文字写回光标处，一次只还一段。
         *
         * 关键点：
         * 1. 只弹栈顶那一段，绝不批量、绝不跨段。删第一段 → 上屏第二段 → 删第二段之后，
         *    右滑一次只恢复第二段；再滑一次才轮到第一段，符合「逐条恢复」。
         * 2. 写回用裸提交（[commitTextWithoutRecord]）：恢复不是新输入，
         *    如果记进历史，下一次撤销会把刚恢复的内容再退掉，表现为「越撤越多」。
         * 3. 整个过程包在一次编辑事务里，宿主应用看到的是一次编辑，
         *    不会触发它自己的 undo 再反向改一次。
         *
         * @return true 表示恢复了一段内容；false 表示没有可恢复的记录。
         */
        fun undoLastDeletion(): Boolean {
                val record: InputHistoryStack.Record = inputHistory.undoLastDeletion() ?: return false
                inBatchEdit {
                        commitTextWithoutRecord(record.text)
                }
                return true
        }

        /**
         * 手势结束 / 切换输入框时的段落收口。
         *
         * 撤销栈按「一次删除动作」分段：动作之间必须收口，否则第二次删除会被并进
         * 上一段，右滑一次就把两段一起恢复——这正是之前「一次撤两段」的根因。
         */
        fun endDeletionSegment() {
                inputHistory.sealDeletionSegment()
        }

        /**
         * 输入框当前还有没有东西可清：预编辑拼音或光标前的已上屏文字。
         *
         * 退格键上滑靠它分层：有内容 → 清内容；没内容 → 才升级为清空撤销历史。
         */
        fun hasInputContent(): Boolean {
                if (isBuffering.value) return true
                val connection: InputConnection = currentInputConnection ?: return false
                return connection.getTextBeforeCursor(1, 0).isNullOrEmpty().not()
        }

        fun forwardDelete() {
                val hasSelectedText: Boolean = currentInputConnection.getSelectedText(0).isNullOrEmpty().negative
                if (hasSelectedText) {
                        commitTextAndRecord(PresetString.EMPTY)
                } else {
                        sendDownUpKeyEvents(KeyEvent.KEYCODE_FORWARD_DEL)
                }
        }
        /**
         * 主键盘新增的独立换行键：无条件插入一个换行符。
         *
         * 与 [performReturn] 不同，这里不看 IME action（搜索/发送/完成），
         * 也不把拼音缓冲当成「确认候选」处理；缓冲中的内容会先原样上屏，再换行。
         */
        fun insertNewLine() {
                if (isKeyInputSuppressed) return
                if (isBuffering.value) {
                        val text = joinedBufferTexts()
                        if (text.isNotEmpty()) {
                                commitTextAndRecord(text)
                        }
                        clearBuffer()
                }
                commitTextAndRecord("\n")
        }

        fun performReturn() {
                if (isKeyInputSuppressed) return
                if (isBuffering.value) {
                        if (keyboardForm.value.isDedicatedStroke && candidates.value.isNotEmpty()) {
                                candidates.value.firstOrNull()?.let { selectCandidate(it) }
                        } else {
                                val text = joinedBufferTexts()
                                commitTextAndRecord(text)
                                clearBuffer()
                        }
                        return
                }
                val imeOptions = currentInputEditorInfo.imeOptions
                val shouldSendEnterCode: Boolean = (imeOptions and EditorInfo.IME_FLAG_NO_ENTER_ACTION) == EditorInfo.IME_FLAG_NO_ENTER_ACTION
                if (shouldSendEnterCode){
                        sendDownUpKeyEvents(KeyEvent.KEYCODE_ENTER)
                        return
                }
                val hasActionLabel: Boolean = currentInputEditorInfo.actionLabel.isNullOrEmpty().negative
                val actionId = currentInputEditorInfo.actionId
                val hasSpecifiedActionId: Boolean = when (actionId) {
                        EditorInfo.IME_ACTION_UNSPECIFIED,
                        EditorInfo.IME_ACTION_NONE -> false
                        else -> true
                }
                val shouldPerformSpecifiedAction = hasActionLabel && hasSpecifiedActionId
                if (shouldPerformSpecifiedAction) {
                        currentInputConnection.performEditorAction(actionId)
                        return
                }
                val action = imeOptions and EditorInfo.IME_MASK_ACTION
                val isReasonableAction: Boolean = when (action) {
                        EditorInfo.IME_ACTION_UNSPECIFIED,
                        EditorInfo.IME_ACTION_NONE -> false
                        else -> true
                }
                if (isReasonableAction) {
                        currentInputConnection.performEditorAction(action)
                        return
                }
                sendDownUpKeyEvents(KeyEvent.KEYCODE_ENTER)
        }
        fun space() {
                if (isKeyInputSuppressed) return
                if (isBuffering.value) {
                        if (candidates.value.isNotEmpty()) {
                                candidates.value.firstOrNull()?.let { selectCandidate(it) }
                        } else {
                                val text = joinedBufferTexts()
                                commitTextAndRecord(text)
                                clearBuffer()
                        }
                } else {
                        commitTextAndRecord(PresetString.SPACE)
                }
        }
        fun dismissKeyboard() {
                requestHideSelf(0)
        }

        // New: Physical keyboard support - central handler
        override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
                // If we handled the event, consume it; otherwise let super handle (so system/app shortcuts work)
                return if (handlePhysicalKeyEvent(event)) true else super.onKeyDown(keyCode, event)
        }

        override fun onKeyUp(keyCode: Int, event: KeyEvent): Boolean {
                // Handle Shift key release for input mode toggle
                if (keyCode == KeyEvent.KEYCODE_SHIFT_LEFT || keyCode == KeyEvent.KEYCODE_SHIFT_RIGHT) {
                        // Only toggle input mode if no other key was pressed during Shift
                        // (i.e., it was a standalone Shift press, not Shift+letter for capitalization)
                        if (!keyPressedDuringShift) {
                                toggleInputMethodMode()
                        }
                        // Reset the flag for next Shift press
                        keyPressedDuringShift = false
                        return true
                }
                return super.onKeyUp(keyCode, event)
        }

        /**
         * Handle a physical KeyEvent. Returns true when the IME consumed the event.
         * Policy: do not intercept Ctrl/Meta combinations; leave them to the host app.
         */
        private fun handlePhysicalKeyEvent(event: KeyEvent): Boolean {
                // Pass through when control/meta keys are pressed (shortcuts)
                if (event.isCtrlPressed || event.isMetaPressed) return false

                // Track Shift key down (but don't toggle mode yet - wait for key up)
                if (event.keyCode == KeyEvent.KEYCODE_SHIFT_LEFT || event.keyCode == KeyEvent.KEYCODE_SHIFT_RIGHT) {
                        if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) {
                                // Just mark that Shift is down, don't toggle yet
                                return true
                        }
                        return false // Let system handle
                }

                // Handle Tab key to cycle through candidate groups (for number selection 0-9)
                if (event.keyCode == KeyEvent.KEYCODE_TAB) {
                        if (event.isShiftPressed) keyPressedDuringShift = true

                        val candidateCount = candidates.value.size
                        if (candidateCount > 0) {
                                if (event.isShiftPressed) {
                                        // Shift+Tab: go back 10 candidates
                                        val currentOffset = candidateOffset.value
                                        if (currentOffset > 0) {
                                                val newOffset = maxOf(0, currentOffset - 10)
                                                candidateOffset.value = newOffset
                                                audioFeedback(SoundEffect.Click)
                                                return true
                                        }
                                        // At index 0, do nothing
                                        return true
                                } else {
                                        // Tab: move to next group of 10
                                        val newOffset = candidateOffset.value + 10
                                        candidateOffset.value = if (newOffset >= candidateCount) 0 else newOffset
                                        audioFeedback(SoundEffect.Click)
                                        return true
                                }
                        }
                        return false
                }

                // Handle number keys 0-9 to select candidates (0 for 10th candidate)
                val digitOffset: Int? = when (event.keyCode) {
                        KeyEvent.KEYCODE_1 -> 0
                        KeyEvent.KEYCODE_2 -> 1
                        KeyEvent.KEYCODE_3 -> 2
                        KeyEvent.KEYCODE_4 -> 3
                        KeyEvent.KEYCODE_5 -> 4
                        KeyEvent.KEYCODE_6 -> 5
                        KeyEvent.KEYCODE_7 -> 6
                        KeyEvent.KEYCODE_8 -> 7
                        KeyEvent.KEYCODE_9 -> 8
                        KeyEvent.KEYCODE_0 -> 9
                        else -> null
                }
                if (digitOffset != null) {
                        if (event.isShiftPressed) keyPressedDuringShift = true
                        val index = candidateOffset.value + digitOffset
                        if (index < candidates.value.size) {
                                selectCandidate(index = index)
                                return true
                        }
                }

                // Handle special non-printable keys first
                when (event.keyCode) {
                        KeyEvent.KEYCODE_DEL -> {
                                if (event.isShiftPressed) keyPressedDuringShift = true
                                backspace()
                                return true
                        }
                        KeyEvent.KEYCODE_FORWARD_DEL -> {
                                if (event.isShiftPressed) keyPressedDuringShift = true
                                forwardDelete()
                                return true
                        }
                        KeyEvent.KEYCODE_ENTER -> {
                                if (event.isShiftPressed) keyPressedDuringShift = true
                                performReturn()
                                return true
                        }
                        KeyEvent.KEYCODE_SPACE -> {
                                if (event.isShiftPressed) keyPressedDuringShift = true
                                space()
                                return true
                        }
                        KeyEvent.KEYCODE_DPAD_LEFT -> {
                                if (event.isShiftPressed) keyPressedDuringShift = true
                                moveBackward()
                                return true
                        }
                        KeyEvent.KEYCODE_DPAD_RIGHT -> {
                                if (event.isShiftPressed) keyPressedDuringShift = true
                                moveForward()
                                return true
                        }
                        KeyEvent.KEYCODE_DPAD_UP -> {
                                if (event.isShiftPressed) keyPressedDuringShift = true
                                moveUpward()
                                return true
                        }
                        KeyEvent.KEYCODE_DPAD_DOWN -> {
                                if (event.isShiftPressed) keyPressedDuringShift = true
                                moveDownward()
                                return true
                        }
                        KeyEvent.KEYCODE_MOVE_HOME -> {
                                if (event.isShiftPressed) keyPressedDuringShift = true
                                jump2head()
                                return true
                        }
                        KeyEvent.KEYCODE_MOVE_END -> {
                                if (event.isShiftPressed) keyPressedDuringShift = true
                                jump2tail()
                                return true
                        }
                }

                // Use KeyCharacterMap to get the actual character from the physical keyboard
                // This respects the keyboard layout and modifier keys (Shift, Alt, etc.)
                val unicodeChar = event.unicodeChar
                if (unicodeChar != 0 && !Character.isISOControl(unicodeChar)) {
                        // Mark that a key was pressed while Shift is down
                        if (event.isShiftPressed) {
                                keyPressedDuringShift = true
                        }

                        // Show physical keyboard candidates view
                        if (!isPhysicalKeyboardActive.value) {
                                showPhysicalKeyboardCandidates()
                        }

                        // In ABC mode, commit the character directly
                        // In Cantonese mode, for letters a-z try to use the IME handler
                        when (inputMethodMode.value) {
                                InputMethodMode.ABC -> {
                                        val text = unicodeChar.toChar().toString()
                                        commitTextAndRecord(text)
                                }
                                InputMethodMode.Cantonese -> {
                                        val char = unicodeChar.toChar()
                                        val mapped = if (char.isBasicLatinLetter) VirtualInputKey.matchVirtualKey(eventCode = event.keyCode) else null
                                        if (mapped != null) {
                                                // Feed into existing IME handler for Cantonese input
                                                handle(mapped)
                                        } else {
                                                // For symbols and other characters, commit directly
                                                commitTextAndRecord(char.toString())
                                        }
                                }
                        }
                        audioFeedback(SoundEffect.Click)
                        return true
                }

                val mapped: VirtualInputKey? = VirtualInputKey.matchVirtualKey(eventCode = event.keyCode)
                if (mapped != null) {
                        // Mark that a key was pressed while Shift is down (for Shift toggle detection)
                        if (event.isShiftPressed) {
                                keyPressedDuringShift = true
                        }

                        // Show physical keyboard candidates view for physical typing
                        if (!isPhysicalKeyboardActive.value) {
                                showPhysicalKeyboardCandidates()
                        }

                        // Respect Shift/Caps Lock for ABC mode; Cantonese mode typically uses lowercased letters
                        // Check both Shift key state and Caps Lock state
                        val useUpper = (event.isShiftPressed || event.isCapsLockOn || keyboardCase.value.isUppercased)
                        val textToCommit = if (useUpper && inputMethodMode.value.isABC) mapped.text.uppercase() else mapped.text

                        when (inputMethodMode.value) {
                                InputMethodMode.ABC -> {
                                        commitTextAndRecord(textToCommit)
                                }
                                InputMethodMode.Cantonese -> {
                                        // Feed into existing IME handler to maintain buffering/candidate logic
                                        handle(mapped)
                                }
                        }

                        // Emit preview and feedback
                        emitPhysicalKeyPreview(mapped)
                        return true
                }

                // Unmapped: let the system handle it
                return false
        }

        //region EditingPanel
        val isClipboardEmpty: MutableStateFlow<Boolean> by lazy { MutableStateFlow(true) }
        private fun isCurrentClipboardEmpty(): Boolean {
                val clipboard = getSystemService(CLIPBOARD_SERVICE) as ClipboardManager
                if (clipboard.hasPrimaryClip().negative) return true
                val hasText: Boolean = clipboard.primaryClipDescription?.hasMimeType(MIMETYPE_TEXT_PLAIN) ?: return true
                return hasText.negative
        }
        fun paste() {
                val clipboard = getSystemService(CLIPBOARD_SERVICE) as ClipboardManager
                if (clipboard.hasPrimaryClip()) {
                        clipboard.primaryClip?.getItemAt(0)?.text?.let {
                                if (it.isNotEmpty()) {
                                        commitTextAndRecord(it)
                                }
                        }
                }
        }
        fun clearClipboard() {
                (getSystemService(CLIPBOARD_SERVICE) as ClipboardManager).clearPrimaryClip()
                isClipboardEmpty.value = true
        }
        fun copyAllText() {
                val request = ExtractedTextRequest()
                val extractedText = currentInputConnection.getExtractedText(request, 0)
                extractedText?.text?.let {
                        if (it.isEmpty()) return
                        val clip = ClipData.newPlainText(it, it)
                        (getSystemService(CLIPBOARD_SERVICE) as ClipboardManager).setPrimaryClip(clip)
                        isClipboardEmpty.value = false
                }
        }
        fun cutAllText() {
                currentInputConnection.performContextMenuAction(android.R.id.selectAll)
                val selectedText = currentInputConnection.getSelectedText(0)
                selectedText?.let {
                        if (it.isEmpty()) return
                        val clip = ClipData.newPlainText(it, it)
                        (getSystemService(CLIPBOARD_SERVICE) as ClipboardManager).setPrimaryClip(clip)
                        isClipboardEmpty.value = false
                }
                commitTextAndRecord(PresetString.EMPTY)
        }
        fun clearAllText() {
                val textLengthBeforeCursor = currentInputConnection.getTextBeforeCursor(1000, 0)?.length
                if (textLengthBeforeCursor != null) {
                        currentInputConnection.deleteSurroundingText(textLengthBeforeCursor, 0)
                } else {
                        currentInputConnection.performContextMenuAction(android.R.id.selectAll)
                        commitTextAndRecord(PresetString.EMPTY)
                }
        }
        fun convertAllText() {
                currentInputConnection.performContextMenuAction(android.R.id.selectAll)
                val selectedText = currentInputConnection.getSelectedText(0)
                selectedText?.let {
                        if (it.isEmpty()) return
                        val origin: String = it.toString()
                        val mutilated: String = Simplifier.convert(text = origin)
                        val converted: String = if (mutilated == origin) origin.convertedS2T() else mutilated
                        commitTextAndRecord(converted)
                }
        }
        fun moveBackward() {
                if (isKeyInputSuppressed) return
                sendDownUpKeyEvents(KeyEvent.KEYCODE_DPAD_LEFT)
        }
        fun moveForward() {
                if (isKeyInputSuppressed) return
                sendDownUpKeyEvents(KeyEvent.KEYCODE_DPAD_RIGHT)
        }
        fun moveUpward() {
                sendDownUpKeyEvents(KeyEvent.KEYCODE_DPAD_UP)
        }
        fun moveDownward() {
                sendDownUpKeyEvents(KeyEvent.KEYCODE_DPAD_DOWN)
        }
        fun jump2head() {
                sendDownUpKeyEvents(KeyEvent.KEYCODE_MOVE_HOME)
                // currentInputConnection.setSelection(0, 0)
        }
        fun jump2tail() {
                sendDownUpKeyEvents(KeyEvent.KEYCODE_MOVE_END)
                /*
                val request = ExtractedTextRequest()
                val extractedText = currentInputConnection.getExtractedText(request, 0)
                extractedText?.text?.length?.let {
                        currentInputConnection.setSelection(it, it)
                }
                */
        }
        //endregion

        //region Keyboard Feedback
        private val audioManager by lazy { getSystemService(AUDIO_SERVICE) as AudioManager }
        fun audioFeedback(effect: SoundEffect) {
                if (isAudioFeedbackOn.value) {
                        audioManager.playSoundEffect(effect.soundId, -1f)
                }
        }
        /** 按键震动统一入口，关闭开关后所有按键都不再震动。设置页的开关预览除外。 */
        fun hapticFeedback(view: View, constant: Int) {
                if (isHapticFeedbackOn.value) {
                        view.performHapticFeedback(constant)
                }
        }
        //endregion

        //region InputMemory Export/Import
        fun openMemoryScreen() {
                val intent = Intent(this, MainActivity::class.java).apply {
                        putExtra(MainActivity.EXTRA_INPUT_MEMORY, true)
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                }
                startActivity(intent)
                requestHideSelf(0)
        }
        //endregion
}
