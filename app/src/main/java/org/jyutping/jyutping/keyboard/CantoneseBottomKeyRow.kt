package org.jyutping.jyutping.keyboard

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import org.jyutping.jyutping.JyutpingInputMethodService
import org.jyutping.jyutping.models.KeyElement
import org.jyutping.jyutping.models.KeyModel
import org.jyutping.jyutping.models.KeySide
import org.jyutping.jyutping.models.KeyboardForm

@Composable
fun CantoneseBottomKeyRow(transform: KeyboardForm, height: Dp, showNewLineKey: Boolean = false) {
        val context = LocalContext.current as JyutpingInputMethodService
        val isBuffering by context.isBuffering.collectAsState()
        val inputKeyStyle by context.inputKeyStyle.collectAsState()
        val needsInputModeSwitchKey by context.needsInputModeSwitchKey.collectAsState()
        val needsLeftKey by context.needsLeftKey.collectAsState()
        val needsRightKey by context.needsRightKey.collectAsState()
        val enabledBottomKeyCount: Int = listOf(needsInputModeSwitchKey, needsLeftKey, needsRightKey).count { it }
        val edgeBottomKeyWeight: Float = when (enabledBottomKeyCount) {
                0 -> 2f
                1 -> 2f
                2 -> 2f
                3 -> 1.5f
                else -> 2f
        }
        val spaceKeyWeight: Float = when (enabledBottomKeyCount) {
                0 -> 6f
                1 -> 5f
                2 -> 4f
                3 -> 4f
                else -> 4f
        }
        // 与 ABCBottomKeyRow 相同的权重分配：加换行键后底排总宽度不变，字母行不受影响。
        val newlineKeyWeight: Float = if (enabledBottomKeyCount == 3) 1.25f else 1.5f
        val adjustedEdgeWeight: Float = if (showNewLineKey) edgeBottomKeyWeight - 0.25f else edgeBottomKeyWeight
        val adjustedSpaceWeight: Float = if (showNewLineKey) spaceKeyWeight - 1f else spaceKeyWeight
        Row(
                modifier = Modifier
                        .height(height)
                        .fillMaxWidth()
        ) {
                TransformKey(destination = transform, modifier = Modifier.weight(adjustedEdgeWeight))
                if (needsLeftKey) {
                        if (isBuffering) {
                                SeparatorKey(modifier = Modifier.weight(1f))
                        } else {
                                EnhancedBottomInputKey(
                                        side = KeySide.Left,
                                        keyModel = KeyModel(
                                                primary = KeyElement("，", header = if (inputKeyStyle.isNumbersAndSymbols) "！" else null),
                                                members = listOf(
                                                        KeyElement("，"),
                                                        KeyElement("！"),
                                                        KeyElement("？"),
                                                        KeyElement("、"),
                                                )
                                        ),
                                        modifier = Modifier.weight(1f)
                                )
                        }
                }
                if (needsInputModeSwitchKey) {
                        GlobeKey(modifier = Modifier.weight(1f))
                }
                SpaceKey(modifier = Modifier.weight(adjustedSpaceWeight))
                if (needsRightKey) {
                        if (isBuffering) {
                                SeparatorKey(modifier = Modifier.weight(1f))
                        } else {
                                EnhancedBottomInputKey(
                                        side = KeySide.Right,
                                        keyModel = KeyModel(
                                                primary = KeyElement("。", header = if (inputKeyStyle.isNumbersAndSymbols) "？" else null),
                                                members = listOf(
                                                        KeyElement("。"),
                                                        KeyElement("？"),
                                                        KeyElement("！"),
                                                        KeyElement("…"),
                                                )
                                        ),
                                        modifier = Modifier.weight(1f)
                                )
                        }
                }
                if (showNewLineKey) {
                        NewLineKey(modifier = Modifier.weight(newlineKeyWeight))
                }
                ReturnKey(modifier = Modifier.weight(adjustedEdgeWeight))
        }
}
