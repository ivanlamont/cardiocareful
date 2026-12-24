package com.explorova.cardiocareful.mobile.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.explorova.cardiocareful.engine.AlertPattern
import com.explorova.cardiocareful.engine.HapticPatterns

/** The longest built-in pattern, so every waveform shares one time scale. */
private val LONGEST_PATTERN_MILLIS: Long =
    HapticPatterns.getAllPatterns().maxOf { it.pattern.timings.sum() }

/**
 * Draws a vibration pattern as bars: width is how long each step lasts, height is its strength.
 * Silent steps leave a gap, so you can see the rhythm before you feel it. All patterns use the
 * same time scale, so a short tap looks short next to a long wave.
 */
@Composable
fun PatternWaveform(
    pattern: AlertPattern,
    color: Color,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier.fillMaxWidth().height(24.dp)) {
        val total = maxOf(LONGEST_PATTERN_MILLIS, pattern.timings.sum()).coerceAtLeast(1L).toFloat()
        val gap = 1.dp.toPx()
        val baseline = size.height
        drawLine(color.copy(alpha = 0.25f), Offset(0f, baseline), Offset(size.width, baseline), 1.dp.toPx())
        var x = 0f
        pattern.timings.forEachIndexed { index, duration ->
            val width = size.width * duration / total
            val strength = pattern.amplitudes[index] / 255f
            if (strength > 0f) {
                val height = (size.height * strength).coerceAtLeast(2.dp.toPx())
                drawRoundRect(
                    color = color,
                    topLeft = Offset(x + gap / 2, baseline - height),
                    size = Size((width - gap).coerceAtLeast(1f), height),
                    cornerRadius = CornerRadius(2.dp.toPx()),
                )
            }
            x += width
        }
    }
}
