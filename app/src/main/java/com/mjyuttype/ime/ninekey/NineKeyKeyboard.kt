package com.mjyuttype.ime.ninekey

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.mjyuttype.ime.JyutpingInputMethodService
import com.mjyuttype.ime.keyboard.CandidateScrollBar
import com.mjyuttype.ime.keyboard.CantoneseNumberRow
import com.mjyuttype.ime.keyboard.NewLineKey
import com.mjyuttype.ime.keyboard.ToolBar
import com.mjyuttype.ime.models.KeyboardForm
import com.mjyuttype.ime.models.KeypadCombo
import com.mjyuttype.ime.presets.AltPresetColor
import com.mjyuttype.ime.presets.PresetColor
import com.mjyuttype.ime.presets.PresetConstant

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
        val keyboardLayout by context.keyboardLayout.collectAsState()
        if (keyboardLayout.isSoundGrid) {
                // 第 5 套音區九鍵與第 6 套音區十六鍵：大按鍵版面，實作在 SoundBoard.kt。
                // 這裡提前返回，下面原版九鍵／九鍵反查的排版一行都不受影響。
                SoundBoard(layout = keyboardLayout, keyHeight = keyHeight)
                return
        }
        val rowCount: Float = if (needsNumberRow) 5f else 4f
        val totalHeight: Dp = (keyHeight * rowCount) + PresetConstant.ToolBarHeight.dp
        val sidebarUnitHeight: Dp = keyHeight * 3f / 4f

        Column(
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
                                        // 九鍵與九鍵反查只差左上角這一格：
                                        // 粵拼九鍵是 AA（兼聲調 1），反查是原版的 R / VXQ 選擇鍵。
                                        if (keyboardLayout.isNineKeyReverse) {
                                                ReverseLookupSpecialKey(modifier = Modifier.weight(1f))
                                        } else {
                                                SpecialKey(modifier = Modifier.weight(1f))
                                        }
                                        NineKeyInputKey(KeypadCombo.ABC, modifier = Modifier.weight(1f))
                                        NineKeyInputKey(KeypadCombo.DEF, modifier = Modifier.weight(1f))
                                }
                                Row(
                                        modifier = Modifier.weight(0.25f)
                                ) {
                                        NineKeyInputKey(KeypadCombo.GHI, modifier = Modifier.weight(1f))
                                        NineKeyInputKey(KeypadCombo.JKL, modifier = Modifier.weight(1f))
                                        NineKeyInputKey(KeypadCombo.MNO, modifier = Modifier.weight(1f))
                                }
                                Row(
                                        modifier = Modifier.weight(0.25f)
                                ) {
                                        NineKeyInputKey(KeypadCombo.PQRS, modifier = Modifier.weight(1f))
                                        NineKeyInputKey(KeypadCombo.TUV, modifier = Modifier.weight(1f))
                                        NineKeyInputKey(KeypadCombo.WXYZ, modifier = Modifier.weight(1f))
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
                                // 右側功能列三格：退格 / 換行 / 確認。
                                // 換行佔用原本「重輸」鍵的位置；
                                // 確認鍵吃掉右下兩行（0.5f），比其它鍵明顯大一號，提交時不容易點錯。
                                NineKeyBackspaceKey(modifier = Modifier.weight(0.25f))
                                NewLineKey(modifier = Modifier.weight(0.25f), large = true)
                                NineKeyReturnKey(modifier = Modifier.weight(0.5f), large = true)
                        }
                }
        }
}
