package com.cyclepulse.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import com.cyclepulse.app.data.TrackPointEntity
import com.cyclepulse.app.ui.theme.AccentAmber
import com.cyclepulse.app.ui.theme.AccentCyan
import com.cyclepulse.app.ui.theme.AccentRed
import com.cyclepulse.app.ui.theme.BorderDark
import kotlin.math.max

/**
 * Clean Canvas speed-over-distance chart with a dashed baseline line.
 * Highlights where speed dropped below or surged above the baseline.
 */
@Composable
fun SpeedChart(
    points: List<TrackPointEntity>,
    baselineKmh: Double,
    modifier: Modifier = Modifier
) {
    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(170.dp)
    ) {
        if (points.size < 2) return@Canvas
        val w = size.width
        val h = size.height
        val padX = 16f
        val padY = 18f
        val plotW = w - padX * 2
        val plotH = h - padY * 2

        val maxDist = max(1.0, points.last().cumulativeDistanceM)
        val maxSpeed = max(
            baselineKmh * 1.4,
            points.maxOf { it.speedKmh }.coerceAtLeast(10.0)
        )

        // Subtle horizontal grid lines
        for (i in 0..3) {
            val y = padY + (plotH * i / 3f)
            drawLine(
                color = BorderDark.copy(alpha = 0.6f),
                start = Offset(padX, y),
                end = Offset(w - padX, y),
                strokeWidth = 1.5f
            )
        }

        // Baseline dashed line
        if (baselineKmh > 1.0) {
            val yBase = padY + (1.0 - (baselineKmh / maxSpeed)).toFloat() * plotH
            drawLine(
                color = AccentAmber.copy(alpha = 0.85f),
                start = Offset(padX, yBase),
                end = Offset(w - padX, yBase),
                strokeWidth = 2.5f,
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 10f))
            )
        }

        // Speed polyline
        val path = Path()
        val sampleStep = max(1, points.size / 220)
        var started = false
        for (i in points.indices step sampleStep) {
            val p = points[i]
            val x = padX + (p.cumulativeDistanceM / maxDist).toFloat() * plotW
            val y = padY + (1.0 - (p.speedKmh / maxSpeed).coerceIn(0.0, 1.0)).toFloat() * plotH
            if (!started) {
                path.moveTo(x, y)
                started = true
            } else {
                path.lineTo(x, y)
            }
        }
        drawPath(
            path = path,
            color = AccentCyan,
            style = Stroke(width = 4.5f, cap = StrokeCap.Round)
        )

        // Mark stop zones in red dots
        for (i in points.indices step sampleStep) {
            val p = points[i]
            if (p.speedKmh < 2.0) {
                val x = padX + (p.cumulativeDistanceM / maxDist).toFloat() * plotW
                val y = padY + plotH
                drawCircle(color = Color(0x55F87171), radius = 7f, center = Offset(x, y))
                drawCircle(color = AccentRed, radius = 3.5f, center = Offset(x, y))
            }
        }
    }
}
