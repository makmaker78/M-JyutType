package com.mjyuttype.ime.numeric

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import com.mjyuttype.ime.keyboard.EdgeEnhancedInputKey
import com.mjyuttype.ime.models.KeyElement
import com.mjyuttype.ime.models.KeyModel
import com.mjyuttype.ime.models.KeySide
import com.mjyuttype.ime.models.VirtualInputKey

/** ABC keyboard number key row */
@Composable
fun NumberRow(height: Dp) {
        Row(
                modifier = Modifier
                        .height(height)
                        .fillMaxWidth()
        ) {
                NumberKey(VirtualInputKey.number1, modifier = Modifier.weight(1f), position = Alignment.Start)
                NumberKey(VirtualInputKey.number2, modifier = Modifier.weight(1f))
                NumberKey(VirtualInputKey.number3, modifier = Modifier.weight(1f))
                NumberKey(VirtualInputKey.number4, modifier = Modifier.weight(1f))
                NumberKey(VirtualInputKey.number5, modifier = Modifier.weight(1f))
                NumberKey(VirtualInputKey.number6, modifier = Modifier.weight(1f))
                NumberKey(VirtualInputKey.number7, modifier = Modifier.weight(1f))
                NumberKey(VirtualInputKey.number8, modifier = Modifier.weight(1f))
                NumberKey(VirtualInputKey.number9, modifier = Modifier.weight(1f))
                EdgeEnhancedInputKey(
                        side = KeySide.Right,
                        virtual = VirtualInputKey.number0,
                        keyModel = KeyModel(
                                primary = KeyElement(VirtualInputKey.number0.text),
                                members = listOf(
                                        KeyElement(VirtualInputKey.number0.text),
                                        KeyElement("°"),
                                )
                        ),
                        modifier = Modifier.weight(1f)
                )
        }
}
