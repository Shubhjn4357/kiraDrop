package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp

/**
 * Lightweight Compose Canvas live throughput sparkline for active file transfers.
 */
@Composable
fun SpeedSparkline(
    samplesBytesPerSec: List<Long>,
    modifier: Modifier = Modifier,
) {
    val strokeColor = MaterialTheme.colorScheme.primary
    val fillTop = strokeColor.copy(alpha = 0.28f)
    val fillBottom = strokeColor.copy(alpha = 0.02f)

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(28.dp),
    ) {
        if (samplesBytesPerSec.size < 2) return@Canvas
        val maxVal = (samplesBytesPerSec.maxOrNull() ?: 1L).coerceAtLeast(1L).toFloat()
        val w = size.width
        val h = size.height
        val padTop = 3.dp.toPx()
        val usableH = (h - padTop).coerceAtLeast(1f)
        val stepX = w / (samplesBytesPerSec.size - 1).coerceAtLeast(1)

        val linePath = Path()
        val fillPath = Path()
        samplesBytesPerSec.forEachIndexed { i, v ->
            val x = i * stepX
            val norm = (v.toFloat() / maxVal).coerceIn(0f, 1f)
            val y = padTop + usableH * (1f - norm)
            if (i == 0) {
                linePath.moveTo(x, y)
                fillPath.moveTo(x, h)
                fillPath.lineTo(x, y)
            } else {
                linePath.lineTo(x, y)
                fillPath.lineTo(x, y)
            }
        }
        fillPath.lineTo(w, h)
        fillPath.close()

        drawPath(
            path = fillPath,
            brush = Brush.verticalGradient(listOf(fillTop, fillBottom)),
        )
        drawPath(
            path = linePath,
            color = strokeColor,
            style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
        )
    }
}
