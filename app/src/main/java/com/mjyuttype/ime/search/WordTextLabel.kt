package com.mjyuttype.ime.search

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mjyuttype.ime.app.common.SeparatorMark
import com.mjyuttype.ime.extensions.characterCount
import com.mjyuttype.ime.extensions.codePointsText
import com.mjyuttype.ime.speech.Speaker

@Composable
fun WordTextLabel(word: String, isSpeakable: Boolean = true) {
        Row(
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically
        ) {
                Row(
                        modifier = Modifier.weight(1f),
                ) {
                        Text(
                                text = "文字",
                                color = colorScheme.onBackground
                        )
                        SeparatorMark()
                        Row(
                                horizontalArrangement = Arrangement.spacedBy(16.dp),
                                verticalAlignment = Alignment.CenterVertically
                        ) {
                                Text(
                                        text = word,
                                        color = colorScheme.onBackground,
                                )
                                if (word.characterCount == 1) {
                                        Text(
                                                text = word.codePointsText,
                                                modifier = Modifier.alpha(0.75f),
                                                color = colorScheme.onBackground,
                                                fontSize = 13.sp,
                                                fontFamily = FontFamily.Monospace
                                        )
                                }
                        }
                }
                if (isSpeakable) {
                        Speaker(cantonese = word)
                }
        }
}
