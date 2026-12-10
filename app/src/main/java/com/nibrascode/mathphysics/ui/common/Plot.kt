package com.nibrascode.mathphysics.ui.common

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nibrascode.mathphysics.engine.core.NumberFormatter
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/** Plot colours; each has ≥ 3:1 contrast (WCAG 1.4.11) on the light and the dark plot backgrounds. */
val SERIES_COLORS = listOf(Color(0xFF2F86F0), Color(0xFFB97A00), Color(0xFF1E9E64), Color(0xFFE0525B), Color(0xFF9B6CF0), Color(0xFF009AA6))

/** Simple auto-scaled XY plot for result curves (ODE solutions, iterations, distributions…). */
@Composable
fun LinePlot(series: List<List<Pair<Double, Double>>>, modifier: Modifier = Modifier, height: Dp = 220.dp, points: List<Pair<Double, Double>> = emptyList(), bars: Boolean = false) {
    val tm = rememberTextMeasurer()
    val grid = MaterialTheme.colorScheme.outlineVariant
    val axis = MaterialTheme.colorScheme.onSurfaceVariant
    Ltr {
        Canvas(modifier.fillMaxWidth().height(height)) {
            val all = (series.flatten() + points).filter { it.first.isFinite() && it.second.isFinite() }
            if (all.isEmpty()) return@Canvas
            var x0 = all.minOf { it.first }; var x1 = all.maxOf { it.first }
            var y0 = min(0.0, all.minOf { it.second }).let { if (bars) it else all.minOf { p -> p.second } }; var y1 = all.maxOf { it.second }
            if (x1 - x0 < 1e-12) { x0 -= 1; x1 += 1 }
            if (y1 - y0 < 1e-12) { y0 -= 1; y1 += 1 }
            val pad = (y1 - y0) * 0.08; y0 -= pad; y1 += pad
            val left = 44f; val bottom = size.height - 18f
            fun sx(x: Double) = (left + (x - x0) / (x1 - x0) * (size.width - left - 8)).toFloat()
            fun sy(y: Double) = (bottom - (y - y0) / (y1 - y0) * (bottom - 6)).toFloat()
            for (k in 0..4) {
                val yv = y0 + (y1 - y0) * k / 4
                drawLine(grid, Offset(left, sy(yv)), Offset(size.width, sy(yv)), 1f)
                drawText(tm, NumberFormatter.format(yv, 3), Offset(0f, sy(yv) - 7f), TextStyle(fontSize = 9.sp, color = axis))
            }
            for (k in 0..4) {
                val xv = x0 + (x1 - x0) * k / 4
                drawText(tm, NumberFormatter.format(xv, 3), Offset(sx(xv) - 10f, bottom + 2f), TextStyle(fontSize = 9.sp, color = axis))
            }
            if (y0 < 0 && y1 > 0) drawLine(axis, Offset(left, sy(0.0)), Offset(size.width, sy(0.0)), 1.5f)
            series.forEachIndexed { i, s ->
                val c = SERIES_COLORS[i % SERIES_COLORS.size]
                if (bars) {
                    val w = max(2f, (size.width - left) / max(1, s.size) * 0.7f)
                    s.forEach { (x, y) -> drawLine(c, Offset(sx(x), sy(0.0)), Offset(sx(x), sy(y)), w) }
                } else {
                    val path = Path(); var started = false
                    s.forEach { (x, y) ->
                        if (!x.isFinite() || !y.isFinite() || abs(y) > 1e12) { started = false; return@forEach }
                        if (!started) { path.moveTo(sx(x), sy(y)); started = true } else path.lineTo(sx(x), sy(y))
                    }
                    drawPath(path, c, style = Stroke(3f))
                }
            }
            points.forEach { (x, y) -> drawCircle(Color(0xFFE0525B), 5f, Offset(sx(x), sy(y))) }
        }
    }
}
