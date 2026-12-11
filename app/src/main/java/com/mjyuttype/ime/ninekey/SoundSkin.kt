package com.mjyuttype.ime.ninekey

import android.view.HapticFeedbackConstants
import android.content.Context
import android.view.inputmethod.InputMethodManager
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mjyuttype.ime.R
import com.mjyuttype.ime.JyutpingInputMethodService
import com.mjyuttype.ime.feedback.SoundEffect
import com.mjyuttype.ime.keyboard.BackspaceSwipeOverlay
import com.mjyuttype.ime.keyboard.backspaceGesture
import com.mjyuttype.ime.keyboard.rememberBackspaceGestureState
import com.mjyuttype.ime.models.KeyboardForm
import com.mjyuttype.ime.presets.AltPresetColor
import com.mjyuttype.ime.presets.PresetColor

/**
 * 音區鍵盤（音區九鍵 / 音區十二鍵）的視覺皮膚。
 *
 * ## 為什麼要另起一套配色
 *
 * 原版鍵盤走的是十年前的 iOS 深灰底（`#D0D4D8`）＋純白鍵＋純黑字。功能上沒問題，
 * 但那套配色是為了「在戶外強光下看得清」而犧牲質感的產物：底色偏藍、字色純黑、
 * 鍵面幾乎是直角，看起來像工程樣機。
 *
 * 音區鍵盤是**教學向**的鍵盤，天生適合更有層次的外觀，所以這裡給它獨立一套色板：
 *
 * | 元素 | 淺色 | 深色 | 說明 |
 * |---|---|---|---|
 * | 鍵盤底 | `#F2F1F6` | `#131317` | 帶一點薰衣草灰的白，取代原來的冷藍灰 |
 * | 鍵面 | `#FFFFFF` | `#22222A` | 聲母／元音／韻尾各自極淡染色 |
 * | 主文字 | `#1C1C24` | `#F3F3F8` | 墨色而非純黑，邊緣更柔 |
 * | 功能鍵 | `#E6E4EE` | `#2B2B34` | 比鍵面深一檔、低飽和 |
 * | 確認鍵 | 霧藍→淡紫漸層 | 深藍→深紫 | 全鍵盤唯一的視覺焦點 |
 *
 * ## 音區分色（本套皮膚的核心）
 *
 * 聲母＝霧藍、元音＝藕粉、韻尾＝霧綠。染色只有 3～5% 的濃淡，遠看仍是白鍵盤，
 * 近看能一眼分出「這一格管的是聲母、元音還是韻尾」——正好是這套鍵盤的教學主張。
 * 顏色跟著**按鍵塊**走（`SoundZone` 由 cellIndex 決定），日後後台自訂排布把某一格
 * 搬到別的位置，顏色也跟著搬，不會錯位。
 *
 * ## 舊四套完全不受影響
 *
 * 這個檔案只被 [SoundBoard] 與 [SoundGridKey] 使用。原版九鍵、26 鍵、三拼、反查
 * 仍然走 `ToolBox` 那套函式，一個位元組都沒動。
 */
enum class SoundZone {
        /** 聲母區（含與聲母同格的半元音）。 */
        Consonant,

        /** 元音區。 */
        Vowel,

        /** 韻尾區（鼻韻尾 m/n/ng、入聲尾 p/t/k）。 */
        Coda,

        /** 非音素格（符號鍵等）。 */
        None
}

enum class SoundKeyVariant {
        /** 音素格：極淡音區染色。 */
        Tinted,

        /** 功能鍵：比鍵面深一檔的中性色。 */
        Action,

        /** 確認鍵：唯一的漸層主色。 */
        Accent
}

object SoundPalette {

        /** 鍵面圓角：與原版一致，10dp。 */
        val KeyCorner: Dp = 10.dp

        /**
         * 鍵與鍵之間的視覺間隙（每個鍵 3dp 內距，共 6dp）。
         *
         * 原版是 2dp／共 4dp，鍵幾乎連成一塊；音區鍵盤每格要塞 2～4 個字母，
         * 靠得太近會讀成一串。加到 6dp 之後，鍵與鍵的縫和鍵內的字母間距接近，
         * 整塊才像一張排好的表，而不是一堆貼紙。
         */
        val KeyGap: Dp = 3.dp

        /**
         * 鍵**內部**的留白：字母與鍵邊的距離。
         *
         * 原版是 2dp，字幾乎貼邊；音區鍵盤的格子裡要放 2～4 個音素，
         * 貼邊會讓相鄰兩鍵的字母黏成一條線，所以橫向收到 5dp、縱向留 3dp。
         * 兩排字之間再由 `lineHeight` 撐開，不靠加大 padding（那會推走位置加權的錨點）。
         */
        val KeyInsetX: Dp = 5.dp
        val KeyInsetY: Dp = 3.dp
}

data class SoundColors(
        val isDark: Boolean,
        val isHighContrast: Boolean,
        val board: Color,
        val key: Color,
        val keyPressed: Color,
        val action: Color,
        val actionPressed: Color,
        val ink: Color,
        val inkSoft: Color,
        /** 側欄選中態的主色（原版就是 PresetColor.blue，不是自創漸層）。 */
        val accentStart: Color,
        val accentEnd: Color,
        val accentInk: Color,
        /** 保留欄位：配色已回原版，音區不染色，全部等於 [key]。 */
        val tintConsonant: Color,
        val tintVowel: Color,
        val tintCoda: Color,
        val dotConsonant: Color,
        val dotVowel: Color,
        val dotCoda: Color
) {
        /** 音區不染色：所有鍵面同一個顏色，與原版一致。 */
        fun tint(zone: SoundZone): Color = key

        fun pressedTint(zone: SoundZone): Color = keyPressed

        /** 音區圓點已經拿掉，回傳透明（呼叫方仍會畫，但看不見）。 */
        fun dot(zone: SoundZone): Color = Color.Transparent
}

/**
 * 依深色模式與高對比偏好組出音區鍵盤的色板。
 *
 * **色值一律取自 [ToolBox] / [PresetColor] 的原版配方**，不做自創：
 * 淺色底 `#D0D4D8`、鍵面白 95%、按下 `#40686E80`；
 * 深色底 `#222222`、鍵面白 30%、按下白 15%。
 * 音區不染色、不做漸層、不打陰影——原版什麼樣，這裡就什麼樣。
 *
 * 也就是說：這個檔案現在只負責「讓音區鍵盤能借用原版配色，
 * 而不去改動被舊四套共用的 ToolBox」。
 */
fun soundColors(isDark: Boolean, isHighContrast: Boolean): SoundColors = when {
        isHighContrast -> SoundColors(
                isDark = isDark,
                isHighContrast = true,
                board = if (isDark) AltPresetColor.darkBackground else AltPresetColor.lightBackground,
                key = if (isDark) AltPresetColor.shallowDark else AltPresetColor.shallowLight,
                keyPressed = if (isDark) AltPresetColor.emphaticDark else AltPresetColor.emphaticLight,
                action = if (isDark) AltPresetColor.emphaticDark else AltPresetColor.emphaticLight,
                actionPressed = if (isDark) AltPresetColor.shallowDark else AltPresetColor.shallowLight,
                ink = if (isDark) Color.White else Color.Black,
                inkSoft = if (isDark) Color.White.copy(alpha = 0.72f) else Color.Black.copy(alpha = 0.6f),
                accentStart = PresetColor.blue,
                accentEnd = PresetColor.blue,
                accentInk = Color.White,
                tintConsonant = Color.Transparent,
                tintVowel = Color.Transparent,
                tintCoda = Color.Transparent,
                dotConsonant = Color.Transparent,
                dotVowel = Color.Transparent,
                dotCoda = Color.Transparent
        )

        isDark -> SoundColors(
                isDark = true,
                isHighContrast = false,
                board = PresetColor.darkBackground,
                key = PresetColor.shallowDark,
                keyPressed = PresetColor.emphaticDark,
                action = PresetColor.emphaticDark,
                actionPressed = PresetColor.shallowDark,
                ink = Color.White,
                inkSoft = Color.White.copy(alpha = 0.72f),
                accentStart = PresetColor.blue,
                accentEnd = PresetColor.blue,
                accentInk = Color.White,
                tintConsonant = Color.Transparent,
                tintVowel = Color.Transparent,
                tintCoda = Color.Transparent,
                dotConsonant = Color.Transparent,
                dotVowel = Color.Transparent,
                dotCoda = Color.Transparent
        )

        else -> SoundColors(
                isDark = false,
                isHighContrast = false,
                board = PresetColor.lightBackground,
                key = PresetColor.shallowLight,
                keyPressed = PresetColor.emphaticLight,
                action = PresetColor.emphaticLight,
                actionPressed = PresetColor.shallowLight,
                ink = Color.Black,
                inkSoft = Color.Black.copy(alpha = 0.6f),
                accentStart = PresetColor.blue,
                accentEnd = PresetColor.blue,
                accentInk = Color.White,
                tintConsonant = Color.Transparent,
                tintVowel = Color.Transparent,
                tintCoda = Color.Transparent,
                dotConsonant = Color.Transparent,
                dotVowel = Color.Transparent,
                dotCoda = Color.Transparent
        )
}

/**
 * 一個鍵的外觀外殼：圓角 + 底色，與原版 [ToolBox] 的畫法一致。
 *
 * 沒有陰影、沒有漸層、沒有按下縮放——原版靠「底色變化」表示按下，
 * 這裡就只做底色變化。手勢由呼叫方自己掛在 [modifier] 上，
 * 因為音素格、背鍵、空格、確認鍵的觸控邏輯完全不同。
 *
 * @param pressed 目前是否按下（由呼叫方的手勢狀態決定）。
 * @param zone 音區。配色已回原版，這個參數不再影響顏色，保留是為了不牽動呼叫方。
 * @param variant 見 [SoundKeyVariant]。
 */
@Composable
fun SoundKeySurface(
        modifier: Modifier,
        pressed: Boolean,
        zone: SoundZone = SoundZone.None,
        variant: SoundKeyVariant = SoundKeyVariant.Tinted,
        content: @Composable BoxScope.() -> Unit
) {
        val context = LocalContext.current as JyutpingInputMethodService
        val isDarkMode by context.isDarkMode.collectAsState()
        val isHighContrastPreferred by context.isHighContrastPreferred.collectAsState()
        val colors = soundColors(isDarkMode, isHighContrastPreferred)
        val shape = RoundedCornerShape(SoundPalette.KeyCorner)
        val fill: Color = when (variant) {
                // 確認鍵與功能鍵同一個底色（原版就是這樣），不另做強調色。
                SoundKeyVariant.Accent,
                SoundKeyVariant.Action -> if (pressed) colors.actionPressed else colors.action
                SoundKeyVariant.Tinted -> if (pressed) colors.pressedTint(zone) else colors.tint(zone)
        }
        Box(
                modifier = modifier
                        .fillMaxSize()
                        .padding(SoundPalette.KeyGap)
                        .clip(shape)
                        .background(color = fill, shape = shape),
                contentAlignment = Alignment.Center,
                content = content
        )
}

/** 音區鍵盤的背鍵：外觀走新皮膚，手勢完全沿用原版（含左右滑動刪詞）。 */
@Composable
fun SoundBackspaceKey(modifier: Modifier) {
        val view = LocalView.current
        val context = LocalContext.current as JyutpingInputMethodService
        val isDarkMode by context.isDarkMode.collectAsState()
        val isHighContrastPreferred by context.isHighContrastPreferred.collectAsState()
        val colors = soundColors(isDarkMode, isHighContrastPreferred)
        val gestureState = rememberBackspaceGestureState()
        val isActive: Boolean = gestureState.isPressing || gestureState.isDragging || gestureState.isLongPressing
        val iconTint: Color = when {
                gestureState.isClearing -> PresetColor.red
                gestureState.isArmed -> PresetColor.orange
                else -> colors.ink
        }
        SoundKeySurface(
                modifier = modifier.backspaceGesture(service = context, view = view, state = gestureState),
                pressed = isActive,
                variant = SoundKeyVariant.Action
        ) {
                Icon(
                        imageVector = ImageVector.vectorResource(
                                id = if (isActive) R.drawable.key_backspacing else R.drawable.key_backspace
                        ),
                        contentDescription = null,
                        modifier = Modifier.size(21.dp),
                        tint = iconTint
                )
                // 左右滑動時整鍵染色 + 方向箭頭 + 檔位進度（原版行為）。
                BackspaceSwipeOverlay(
                        mode = gestureState.mode,
                        progress = gestureState.progress,
                        shape = RoundedCornerShape(SoundPalette.KeyCorner)
                )
        }
}

/** 音區鍵盤的空格鍵：長按左右拖動移動游標，與原版一致。 */
@Composable
fun SoundSpaceKey(modifier: Modifier) {
        val view = LocalView.current
        val context = LocalContext.current as JyutpingInputMethodService
        val isDarkMode by context.isDarkMode.collectAsState()
        val isHighContrastPreferred by context.isHighContrastPreferred.collectAsState()
        val colors = soundColors(isDarkMode, isHighContrastPreferred)
        val keyForm by context.spaceKeyForm.collectAsState()
        val density = LocalDensity.current
        var isPressing by remember { mutableStateOf(false) }
        var isDragging by remember { mutableStateOf(false) }
        SoundKeySurface(
                modifier = modifier
                        .pointerInput(Unit) {
                                detectTapGestures(
                                        onPress = {
                                                isPressing = true
                                                context.audioFeedback(SoundEffect.Space)
                                                context.hapticFeedback(view, HapticFeedbackConstants.KEYBOARD_PRESS)
                                                tryAwaitRelease()
                                                isPressing = false
                                        },
                                        onTap = { context.space() }
                                )
                        }
                        .pointerInput(Unit) {
                                detectDragGesturesAfterLongPress(
                                        onDragStart = {
                                                context.audioFeedback(SoundEffect.Click)
                                                context.hapticFeedback(view, HapticFeedbackConstants.LONG_PRESS)
                                                isDragging = true
                                        },
                                        onDragEnd = {
                                                context.hapticFeedback(view, HapticFeedbackConstants.GESTURE_END)
                                                isDragging = false
                                        },
                                        onDragCancel = { isDragging = false },
                                        onDrag = { change, dragAmount ->
                                                change.consume()
                                                val moveX = dragAmount.x
                                                if (moveX < -10f) {
                                                        context.audioFeedback(SoundEffect.Click)
                                                        context.hapticFeedback(view, HapticFeedbackConstants.VIRTUAL_KEY)
                                                        context.moveBackward()
                                                } else if (moveX > 10f) {
                                                        context.audioFeedback(SoundEffect.Click)
                                                        context.hapticFeedback(view, HapticFeedbackConstants.VIRTUAL_KEY)
                                                        context.moveForward()
                                                }
                                        }
                                )
                        },
                pressed = isPressing || isDragging,
                variant = SoundKeyVariant.Tinted
        ) {
                Text(
                        text = if (isDragging) "← →" else keyForm.text(),
                        // 與原版九鍵空格鍵同一字級、同一墨色：音區鍵盤用柔和灰(inkSoft)時，
                        // 「粵拼」在白鍵上發灰、看着比九鍵暗一檔，切布局時很明顯。
                        color = colors.ink,
                        fontSize = with(density) { 16.dp.toSp() },
                        fontWeight = FontWeight.Normal,
                        maxLines = 1
                )
        }
}

/** 音區鍵盤的地球鍵（切換輸入法）：短按換下一個、長按彈選擇器，與原版一致。 */
@Composable
fun SoundGlobeKey(modifier: Modifier) {
        val view = LocalView.current
        val context = LocalContext.current as JyutpingInputMethodService
        val isDarkMode by context.isDarkMode.collectAsState()
        val isHighContrastPreferred by context.isHighContrastPreferred.collectAsState()
        val colors = soundColors(isDarkMode, isHighContrastPreferred)
        var isPressing by remember { mutableStateOf(false) }
        SoundKeySurface(
                modifier = modifier.pointerInput(Unit) {
                        detectTapGestures(
                                onLongPress = {
                                        context.audioFeedback(SoundEffect.Click)
                                        context.hapticFeedback(view, HapticFeedbackConstants.LONG_PRESS)
                                        showInputMethodPicker(context)
                                },
                                onPress = {
                                        isPressing = true
                                        context.audioFeedback(SoundEffect.Click)
                                        context.hapticFeedback(view, HapticFeedbackConstants.KEYBOARD_PRESS)
                                        tryAwaitRelease()
                                        isPressing = false
                                },
                                onTap = {
                                        if (context.shouldOfferSwitchingToNextInputMethod()) {
                                                val didSwitched: Boolean = context.switchToNextInputMethod(false)
                                                if (didSwitched.not()) showInputMethodPicker(context)
                                        } else {
                                                showInputMethodPicker(context)
                                        }
                                }
                        )
                },
                pressed = isPressing,
                variant = SoundKeyVariant.Action
        ) {
                Icon(
                        imageVector = ImageVector.vectorResource(id = R.drawable.key_globe),
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                        tint = colors.ink
                )
        }
}

/** 音區鍵盤的「123 / #+=」切換鍵。 */
@Composable
fun SoundNavigateKey(destination: KeyboardForm, modifier: Modifier, longPressDestination: KeyboardForm? = null) {
        val view = LocalView.current
        val context = LocalContext.current as JyutpingInputMethodService
        val useDedicatedNumberPad by context.useDedicatedNumberPad.collectAsState()
        val isDarkMode by context.isDarkMode.collectAsState()
        val isHighContrastPreferred by context.isHighContrastPreferred.collectAsState()
        val colors = soundColors(isDarkMode, isHighContrastPreferred)
        var isPressing by remember { mutableStateOf(false) }
        val density = LocalDensity.current
        SoundKeySurface(
                modifier = modifier.pointerInput(destination, longPressDestination) {
                        detectTapGestures(
                                onPress = {
                                        isPressing = true
                                        context.audioFeedback(SoundEffect.Click)
                                        context.hapticFeedback(view, HapticFeedbackConstants.KEYBOARD_TAP)
                                        try {
                                                tryAwaitRelease()
                                        } finally {
                                                isPressing = false
                                        }
                                },
                                onLongPress = { context.transformTo(longPressDestination ?: destination) },
                                onTap = { context.transformTo(destination) }
                        )
                },
                pressed = isPressing,
                variant = SoundKeyVariant.Action
        ) {
                Text(
                        text = navigateKeyLabel(destination, useDedicatedNumberPad),
                        color = colors.ink,
                        fontSize = with(density) { 17.dp.toSp() },
                        fontWeight = FontWeight.Normal,
                        autoSize = TextAutoSize.StepBased(minFontSize = 9.sp, maxFontSize = 17.sp),
                        maxLines = 1
                )
        }
}

/**
 * 音區鍵盤的確認／換行鍵。
 *
 * `large = true`（右下角佔兩格那個）只加大按鍵與字級，**底色與字色都跟換行鍵一致**。
 *
 * 這裡曾經用白色字（`accentInk`）去配一個已經被回滾掉的漸層底色，
 * 結果變成「灰底白字」——淺色模式下幾乎看不清（1.0.3 的 bug）。
 * 現在字色一律取 `colors.ink`，與原版 1.0.2 的 NineKeyReturnKey 完全相同。
 */
@Composable
fun SoundReturnKey(modifier: Modifier, large: Boolean = false) {
        val view = LocalView.current
        val context = LocalContext.current as JyutpingInputMethodService
        val isDarkMode by context.isDarkMode.collectAsState()
        val isHighContrastPreferred by context.isHighContrastPreferred.collectAsState()
        val colors = soundColors(isDarkMode, isHighContrastPreferred)
        val keyText by context.returnKeyText.collectAsState()
        var isPressing by remember { mutableStateOf(false) }
        val density = LocalDensity.current
        val displayText: String? = if (large) {
                stringResource(id = R.string.keyboard_return_confirm)
        } else {
                keyText
        }
        SoundKeySurface(
                modifier = modifier.pointerInput(Unit) {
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
                },
                pressed = isPressing,
                variant = SoundKeyVariant.Action
        ) {
                if (displayText == null) {
                        Icon(
                                imageVector = ImageVector.vectorResource(id = R.drawable.key_return),
                                contentDescription = null,
                                modifier = Modifier.size(22.dp),
                                tint = colors.ink
                        )
                } else {
                        Text(
                                text = displayText,
                                // 灰底 + 墨字：與換行鍵同一套，淺色深色都讀得清。
                                color = colors.ink,
                                fontSize = if (large) 17.sp else with(density) { 15.dp.toSp() },
                                // 確定鍵不再用 SemiBold：整塊鍵盤只有一種字重，
                                // 主次靠鍵的大小與位置區分，不靠加粗。
                                fontWeight = FontWeight.Normal,
                                maxLines = 1
                        )
                }
        }
}

/**
 * 音區鍵盤左側的標點欄。
 *
 * 與原版 [SidebarPanel] 的差別只有外觀：拿掉每一行之間的分隔線（那是「表格感」的
 * 主要來源），改成整塊淡底 + 選中項用主色膠囊。點擊行為、選中判定、自動回頂端
 * 全部照原版。
 */
@Composable
fun SoundSidebarPanel(unitHeight: Dp, modifier: Modifier) {
        val view = LocalView.current
        val context = LocalContext.current as JyutpingInputMethodService
        val sidebarEntries by context.sidebarEntries.collectAsState()
        val candidateState by context.candidateState.collectAsState()
        val keyboardForm by context.keyboardForm.collectAsState()
        val isBuffering by context.isBuffering.collectAsState()
        val isDarkMode by context.isDarkMode.collectAsState()
        val isHighContrastPreferred by context.isHighContrastPreferred.collectAsState()
        val colors = soundColors(isDarkMode, isHighContrastPreferred)
        var isPressing by remember { mutableStateOf(false) }
        var pressingIndex by remember { mutableIntStateOf(-1) }
        var pressingState by remember { mutableIntStateOf(0) }
        val state = rememberLazyListState()
        val entries = when {
                keyboardForm.isDedicatedNumbers -> SidebarEntry.symbols
                isBuffering -> sidebarEntries
                else -> SidebarEntry.punctuation
        }
        // 與 SidebarPanel 同一套回頂規則：內容一換就即時回到第 1 項。
        // 只監聽 pressingState 時，異步寫入的新一批讀音會沿用上一批的滾動位置，
        // 頭一兩個讀音被滾出畫面，要手動往上滑才看得到。
        val contentKey = entries.joinToString(separator = "|") { it.text }
        LaunchedEffect(contentKey, pressingState) {
                if (entries.isNotEmpty()) state.scrollToItem(index = 0)
        }
        // 用讀音文本判定選中（下標會隨候選重算而漂移，見原版註解）。
        val selectedTexts: Set<String> = entries.filter { it.isSelected }.map { it.text }.toSet()
        // candidateState 只作為「候選換過」的觸發點，讓選中態跟著刷新。
        @Suppress("UNUSED_VARIABLE")
        val candidateTick: Long = candidateState
        LazyColumn(
                modifier = modifier
                        .padding(SoundPalette.KeyGap)
                        .clip(RoundedCornerShape(SoundPalette.KeyCorner))
                        .background(color = colors.action, shape = RoundedCornerShape(SoundPalette.KeyCorner))
                        .fillMaxSize(),
                state = state
        ) {
                itemsIndexed(
                        items = entries,
                        key = { _, entry -> entry.text }
                ) { index, entry ->
                        val isSelected: Boolean = !entry.isSymbol && entry.text in selectedTexts
                        val isPressed: Boolean = isPressing && pressingIndex == index
                        Box(
                                modifier = Modifier
                                        .pointerInput(entry.text) {
                                                detectTapGestures(
                                                        onPress = {
                                                                isPressing = true
                                                                pressingIndex = index
                                                                tryAwaitRelease()
                                                                isPressing = false
                                                                pressingIndex = -1
                                                        },
                                                        onTap = {
                                                                context.audioFeedback(SoundEffect.Input)
                                                                context.hapticFeedback(view, HapticFeedbackConstants.KEYBOARD_TAP)
                                                                if (isBuffering) {
                                                                        context.handleSidebarTap(index, entry)
                                                                } else {
                                                                        context.input(entry.text)
                                                                }
                                                                pressingState += 1
                                                        }
                                                )
                                        }
                                        .padding(horizontal = 3.dp, vertical = 1.dp)
                                        .background(
                                                color = when {
                                                        isSelected -> colors.accentEnd
                                                        isPressed -> colors.actionPressed
                                                        else -> Color.Transparent
                                                },
                                                shape = RoundedCornerShape(11.dp)
                                        )
                                        .height(unitHeight)
                                        .fillMaxWidth(),
                                contentAlignment = Alignment.Center
                        ) {
                                Text(
                                        text = if (entry.isSymbol) centerFormedSound(entry.text) else entry.text,
                                        color = when {
                                                isSelected -> colors.accentInk
                                                isPressed -> colors.ink
                                                else -> colors.ink.copy(alpha = 0.82f)
                                        },
                                        autoSize = TextAutoSize.StepBased(
                                                minFontSize = 10.sp,
                                                maxFontSize = if (entry.isSymbol) 20.sp else 16.sp
                                        ),
                                        fontSize = if (entry.isSymbol) 20.sp else 16.sp,
                                        overflow = TextOverflow.Ellipsis,
                                        maxLines = 1
                                )
                        }
                }
        }
}

/** 標點加上 Variation Selector U+FE01，讓它在中文字體裡以「居中字形」呈現。 */
private fun centerFormedSound(text: String): String {
        if (text.length > 1) return text
        return buildString {
                appendCodePoint(text.codePointAt(0))
                appendCodePoint(65025)
        }
}

/** 呼叫系統的輸入法選擇器（與原版地球鍵同一個路徑）。 */
private fun showInputMethodPicker(context: JyutpingInputMethodService) {
        (context.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager)?.showInputMethodPicker()
}
