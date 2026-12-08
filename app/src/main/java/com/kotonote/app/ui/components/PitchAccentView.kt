package com.kotonote.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kotonote.app.domain.pitch.PitchLevel
import com.kotonote.app.domain.pitch.calculateMoraPitches
import com.kotonote.app.domain.pitch.describePitchPattern
import com.kotonote.app.domain.pitch.formatPitchNumber
import com.kotonote.app.domain.pitch.splitIntoMorae

@Composable
fun PitchAccentView(
    hiragana: String,
    pitchAccent: Int,
    modifier: Modifier = Modifier,
    kanaFontSize: TextUnit = 20.sp,
    lineHeightDp: Dp = 14.dp,
    lineColor: Color = MaterialTheme.colorScheme.secondary,
    kanaColor: Color = MaterialTheme.colorScheme.onBackground,
    badgeColor: Color = MaterialTheme.colorScheme.secondary,
    showPatternLabel: Boolean = false
) {
    val morae = remember(hiragana) { splitIntoMorae(hiragana) }
    val moraPitches = remember(morae, pitchAccent) { calculateMoraPitches(morae, pitchAccent) }

    if (hiragana.isBlank()) return

    if (moraPitches.isEmpty()) {
        Text(
            text = hiragana,
            fontSize = kanaFontSize,
            color = kanaColor,
            modifier = modifier
        )
        return
    }

    Row(
        modifier = modifier.horizontalScroll(rememberScrollState()),
        verticalAlignment = Alignment.CenterVertically
    ) {
        moraPitches.forEachIndexed { index, moraPitch ->
            val isFirst = index == 0
            val isLast = index == moraPitches.lastIndex
            Column(
                modifier = Modifier.width(IntrinsicSize.Max),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(lineHeightDp)
                ) {
                    val strokeWidthPx = 2.dp.toPx()
                    val halfStroke = strokeWidthPx / 2f
                    val highY = 3.dp.toPx()
                    val lowY = (lineHeightDp - 3.dp).toPx().coerceAtLeast(highY + 2.dp.toPx())
                    val currentY = if (moraPitch.level == PitchLevel.HIGH) highY else lowY
                    val startX = if (isFirst) halfStroke else 0f
                    val endX = if (isLast) (size.width - halfStroke).coerceAtLeast(startX) else size.width

                    if (moraPitch.hasLeftTransition) {
                        drawLine(
                            color = lineColor,
                            start = Offset(0f, highY),
                            end = Offset(0f, lowY),
                            strokeWidth = strokeWidthPx,
                            cap = StrokeCap.Round
                        )
                    }

                    drawLine(
                        color = lineColor,
                        start = Offset(startX, currentY),
                        end = Offset(endX, currentY),
                        strokeWidth = strokeWidthPx,
                        cap = StrokeCap.Round
                    )

                    if (moraPitch.hasRightDrop) {
                        drawLine(
                            color = lineColor,
                            start = Offset(endX, highY),
                            end = Offset(endX, lowY),
                            strokeWidth = strokeWidthPx,
                            cap = StrokeCap.Round
                        )
                    }
                }
                Box(
                    modifier = Modifier.padding(horizontal = 1.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = moraPitch.mora,
                        fontSize = kanaFontSize,
                        color = kanaColor,
                        maxLines = 1
                    )
                }
            }
        }

        val badgeText = formatPitchNumber(pitchAccent)
        if (badgeText.isNotEmpty()) {
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = badgeText,
                fontSize = (kanaFontSize.value * 0.85f).sp,
                fontWeight = FontWeight.Medium,
                color = badgeColor
            )
        }

        if (showPatternLabel) {
            val patternLabel = describePitchPattern(morae.size, pitchAccent)
            if (patternLabel.isNotEmpty()) {
                Spacer(modifier = Modifier.width(6.dp))
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f)
                ) {
                    Text(
                        text = patternLabel,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer
                    )
                }
            }
        }
    }
}
