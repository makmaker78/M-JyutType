package org.jyutping.jyutping.ninekey

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import org.jyutping.jyutping.JyutpingInputMethodService
import org.jyutping.jyutping.keyboard.CandidateScrollBar
import org.jyutping.jyutping.keyboard.CantoneseNumberRow
import org.jyutping.jyutping.keyboard.NewLineKey
import org.jyutping.jyutping.keyboard.ToolBar
import org.jyutping.jyutping.models.KeyboardForm
import org.jyutping.jyutping.models.KeypadCombo
import org.jyutping.jyutping.presets.AltPresetColor
import org.jyutping.jyutping.presets.PresetColor
import org.jyutping.jyutping.presets.PresetConstant
import kotlin.math.roundToInt

/** 長按彈出的聲調面板在多少毫秒後自動收起。 */
private const val TonePanelAutoDismissMillis: Long = 6000L

@Composable
fun NineKeyKeyboard(keyHeight: Dp) {
        val context = LocalContext.current as JyutpingInputMethodService
        val isBuffering by context.isBuffering.collectAsState()
        val useDedicatedNumberPad by context.useDedicatedNumberPad.collectAsState()
        val needsInputModeSwitchKey by context.needsInputModeSwitchKey.collectAsState()
        val isDarkMode by context.isDarkMode.collectAsState()
        val isHighContrastPreferred by context.isHighContrastPreferred.collectAsState()
        val extraBottomPadding by context.extraBottomPadding.collectAsState()
        val needsNumberRow by context.needsNumberRow.collectAsState()
        val toneShortcutEnabled by context.toneShortcutEnabled.collectAsState()
        val toneShortcutMode by context.toneShortcutMode.collectAsState()
        val boundTone by context.boundTone.collectAsState()
        // 聲調欄只在「總開關開啟 + 模式 2（橫向聲調欄）」時顯示。
        // 模式 1（長按彈窗）不佔用任何額外高度。
        val showToneBar: Boolean = toneShortcutEnabled && toneShortcutMode == 2
        val rowCount: Float = if (needsNumberRow) 5f else 4f
        // 聲調欄改成浮層之後，鍵盤高度回到原版，不再多佔一行。
        val totalHeight: Dp = (keyHeight * rowCount) + PresetConstant.ToolBarHeight.dp
        val sidebarUnitHeight: Dp = keyHeight * 3f / 4f

        // ── 浮層用的座標資料 ──
        val density = LocalDensity.current
        var containerWidth by remember { mutableStateOf(0) }
        var containerHeight by remember { mutableStateOf(0) }
        var keyboardRootPosition by remember { mutableStateOf(Offset.Zero) }
        // 長按聲調面板的錨點（按鍵中心，座標相對於整個 IME 視窗）
        var tonePanelAnchor by remember { mutableStateOf<Offset?>(null) }

        // 面板開著時過一段時間自動收起，避免一直擋住鍵盤。
        LaunchedEffect(tonePanelAnchor) {
                if (tonePanelAnchor != null) {
                        delay(TonePanelAutoDismissMillis)
                        tonePanelAnchor = null
                }
        }

        val panelWidthPx: Float = with(density) { ToneSelectionPanelWidth.toPx() }
        val panelHeightPx: Float = with(density) { ToneSelectionPanelHeight.toPx() }
        val panelGapPx: Float = with(density) { 8.dp.toPx() }
        val toolbarHeightPx: Float = with(density) { PresetConstant.ToolBarHeight.dp.toPx() }

        Box(
                modifier = Modifier
                        .background(
                                if (isHighContrastPreferred) {
                                        if (isDarkMode) AltPresetColor.darkBackground else AltPresetColor.lightBackground
                                } else {
                                        if (isDarkMode) PresetColor.darkBackground else PresetColor.lightBackground
                                }
                        )
                        .systemBarsPadding()
                        .padding(bottom = extraBottomPadding.applyingValue.dp)
                        .height(totalHeight)
                        .fillMaxWidth()
                        .onSizeChanged { containerWidth = it.width; containerHeight = it.height }
                        .onGloballyPositioned { keyboardRootPosition = it.positionInRoot() }
        ) {
                Column(
                        modifier = Modifier.fillMaxSize()
                ) {
                        Box(
                                modifier = Modifier
                                        .height(PresetConstant.ToolBarHeight.dp)
                                        .fillMaxWidth(),
                                contentAlignment = Alignment.Center
                        ) {
                                if (isBuffering) {
                                        CandidateScrollBar()
                                } else {
                                        ToolBar()
                                }
                        }
                        if (needsNumberRow) {
                                CantoneseNumberRow(height = keyHeight)
                        }
                        Row(
                                modifier = Modifier.fillMaxSize(),
                                horizontalArrangement = Arrangement.spacedBy(0.dp)
                        ) {
                                Column(
                                        modifier = Modifier.weight(0.182f)
                                ) {
                                        SidebarPanel(
                                                unitHeight = sidebarUnitHeight,
                                                modifier = Modifier.weight(0.75f)
                                        )
                                        NineKeyNavigateKey(
                                                destination = if (useDedicatedNumberPad) KeyboardForm.DedicatedNumbers else KeyboardForm.Numeric,
                                                modifier = Modifier.weight(0.25f),
                                                longPressDestination = KeyboardForm.Symbolic
                                        )
                                }
                                Column(
                                        modifier = Modifier.weight(0.636f)
                                ) {
                                        Row(
                                                modifier = Modifier.weight(0.25f)
                                        ) {
                                                SpecialKey(modifier = Modifier.weight(1f))
                                                NineKeyInputKey(KeypadCombo.ABC, modifier = Modifier.weight(1f), onToneLongPress = { tonePanelAnchor = it })
                                                NineKeyInputKey(KeypadCombo.DEF, modifier = Modifier.weight(1f), onToneLongPress = { tonePanelAnchor = it })
                                        }
                                        Row(
                                                modifier = Modifier.weight(0.25f)
                                        ) {
                                                NineKeyInputKey(KeypadCombo.GHI, modifier = Modifier.weight(1f), onToneLongPress = { tonePanelAnchor = it })
                                                NineKeyInputKey(KeypadCombo.JKL, modifier = Modifier.weight(1f), onToneLongPress = { tonePanelAnchor = it })
                                                NineKeyInputKey(KeypadCombo.MNO, modifier = Modifier.weight(1f), onToneLongPress = { tonePanelAnchor = it })
                                        }
                                        Row(
                                                modifier = Modifier.weight(0.25f)
                                        ) {
                                                NineKeyInputKey(KeypadCombo.PQRS, modifier = Modifier.weight(1f), onToneLongPress = { tonePanelAnchor = it })
                                                NineKeyInputKey(KeypadCombo.TUV, modifier = Modifier.weight(1f), onToneLongPress = { tonePanelAnchor = it })
                                                NineKeyInputKey(KeypadCombo.WXYZ, modifier = Modifier.weight(1f), onToneLongPress = { tonePanelAnchor = it })
                                        }
                                        Row(
                                                modifier = Modifier.weight(0.25f)
                                        ) {
                                                if (needsInputModeSwitchKey) {
                                                        NineKeyGlobeKey(modifier = Modifier.weight(0.33f))
                                                        NineKeySpaceKey(modifier = Modifier.weight(0.67f))
                                                } else {
                                                        NineKeySpaceKey(modifier = Modifier.weight(1f))
                                                }
                                        }
                                }
                                Column(
                                        modifier = Modifier.weight(0.182f)
                                ) {
                                        NineKeyBackspaceKey(modifier = Modifier.weight(0.25f))
                                        NineKeyResetKey(modifier = Modifier.weight(0.25f))
                                        // 原本「回车」獨佔兩行（0.5f），拆成等高的兩格：
                                        // 上格保留原回车（跟隨 IME 動作），下格為固定換行鍵。
                                        // 四格各 0.25f，右側功能列與左側數字列、中間九宮格嚴格對齊。
                                        NineKeyReturnKey(modifier = Modifier.weight(0.25f))
                                        NewLineKey(modifier = Modifier.weight(0.25f), large = true)
                                }
                        }
                }

                // ── 浮層 1：長按彈出的聲調面板（模式 1）──
                val anchor: Offset? = tonePanelAnchor
                if (anchor != null) {
                        // 點面板以外的地方收起面板。
                        Box(
                                modifier = Modifier
                                        .fillMaxSize()
                                        .pointerInput(Unit) {
                                                detectTapGestures {
                                                        tonePanelAnchor = null
                                                }
                                        }
                        )
                        val relativeX: Float = anchor.x - keyboardRootPosition.x
                        val relativeY: Float = anchor.y - keyboardRootPosition.y
                        val maxPanelX: Float = (containerWidth - panelWidthPx).coerceAtLeast(0f)
                        val maxPanelY: Float = (containerHeight - panelHeightPx).coerceAtLeast(toolbarHeightPx)
                        // 錨定在被按的鍵的上方；並且不許壓到候選欄（工具欄）那一行。
                        val panelX: Float = (relativeX - panelWidthPx / 2f).coerceIn(0f, maxPanelX)
                        val panelY: Float = (relativeY - panelHeightPx - panelGapPx).coerceIn(toolbarHeightPx, maxPanelY)
                        ToneSelectionPanel(
                                boundTone = boundTone,
                                onToneSelected = { tone ->
                                        context.bindTone(tone)
                                        tonePanelAnchor = null
                                },
                                modifier = Modifier
                                        .align(Alignment.TopStart)
                                        .offset { IntOffset(panelX.roundToInt(), panelY.roundToInt()) }
                        )
                }

                // ── 浮層 2：可拖動的橫向聲調欄（模式 2）──
                if (showToneBar) {
                        ToneShortcutBar(
                                modifier = Modifier.align(Alignment.TopStart),
                                containerWidth = containerWidth,
                                containerHeight = containerHeight
                        )
                }
        }
}
