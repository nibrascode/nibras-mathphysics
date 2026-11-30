package com.nibrascode.mathphysics.ui.math

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.nibrascode.mathphysics.R
import com.nibrascode.mathphysics.engine.core.*
import com.nibrascode.mathphysics.engine.geometry.Coordinate
import com.nibrascode.mathphysics.engine.geometry.Triangle
import com.nibrascode.mathphysics.engine.geometry.TriangleSolver
import com.nibrascode.mathphysics.ui.common.*
import kotlin.math.*

@Composable
fun TriangleScreen() {
    val env = LocalEnv.current
    val fields = remember { mutableStateMapOf("a" to "3", "b" to "4", "c" to "5", "α" to "", "β" to "", "γ" to "") }
    val deg = env.settings.angle != AngleMode.RAD
    ToolScaffold(stringResource(R.string.math_triangle)) {
        Text(stringResource(R.string.tri_hint), style = MaterialTheme.typography.bodySmall)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) { listOf("a", "b", "c").forEach { k -> NumField(fields[k]!!, { fields[k] = it }, k, Modifier.weight(1f)) } }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) { listOf("α", "β", "γ").forEach { k -> NumField(fields[k]!!, { fields[k] = it }, k + if (deg) " (°)" else " (rad)", Modifier.weight(1f)) } }
        val r = remember(fields.toMap(), deg) {
            attempt {
                fun s(k: String) = fields[k]!!.takeIf { it.isNotBlank() }?.let { parseNumber(it) ?: throw MathException(ErrorCode.INVALID_INPUT, k) }
                fun ang(k: String) = s(k)?.let { if (deg) Math.toRadians(it) else it }
                TriangleSolver.solve(s("a"), s("b"), s("c"), ang("α"), ang("β"), ang("γ"))
            }
        }
        r.onFailure { ErrorCard(it) }.onSuccess { res ->
            res.triangles.forEachIndexed { i, t ->
                ResultCard(if (res.triangles.size > 1) stringResource(R.string.tri_solution_n, i + 1) else stringResource(R.string.label_result), Exactness.APPROXIMATE) {
                    TriangleFigure(t)
                    fun a(x: Double) = if (deg) env.fmt(Math.toDegrees(x)) + "°" else env.fmt(x)
                    ValueRow("a, b, c", "${env.fmt(t.a)}, ${env.fmt(t.b)}, ${env.fmt(t.c)}")
                    ValueRow("α, β, γ", "${a(t.alpha)}, ${a(t.beta)}, ${a(t.gamma)}")
                    ValueRow(stringResource(R.string.label_area), env.fmt(t.area)); ValueRow(stringResource(R.string.label_perimeter), env.fmt(t.a + t.b + t.c))
                    ValueRow(stringResource(R.string.tri_inradius), env.fmt(t.inradius)); ValueRow(stringResource(R.string.tri_circumradius), env.fmt(t.circumradius))
                    ValueRow(stringResource(R.string.tri_heights), "${env.fmt(2 * t.area / t.a)}, ${env.fmt(2 * t.area / t.b)}, ${env.fmt(2 * t.area / t.c)}")
                }
            }
            if (res.triangles.size > 1) Text(stringResource(R.string.tri_ambiguous), style = MaterialTheme.typography.bodySmall)
            StepsCard(res.steps)
        }
    }
}

/** Live-scaled drawing of the triangle with A at origin, B on the x axis. */
@Composable
fun TriangleFigure(t: Triangle) {
    val primary = MaterialTheme.colorScheme.primary
    val fill = MaterialTheme.colorScheme.primaryContainer
    val onSurface = MaterialTheme.colorScheme.onSurface
    Canvas(Modifier.fillMaxWidth().height(180.dp)) {
        // vertices: A(0,0), B(c,0), C(b cos α, b sin α)
        val pts = listOf(0.0 to 0.0, t.c to 0.0, t.b * cos(t.alpha) to t.b * sin(t.alpha))
        val minX = pts.minOf { it.first }; val maxX = pts.maxOf { it.first }; val maxY = pts.maxOf { it.second }
        val sc = min((size.width - 40) / (maxX - minX), (size.height - 30) / maxY).toFloat()
        val ox = (size.width - ((maxX - minX) * sc).toFloat()) / 2 - (minX * sc).toFloat()
        val oy = size.height - 15
        val o = pts.map { Offset(ox + (it.first * sc).toFloat(), oy - (it.second * sc).toFloat()) }
        val p = Path().apply { moveTo(o[0].x, o[0].y); lineTo(o[1].x, o[1].y); lineTo(o[2].x, o[2].y); close() }
        drawPath(p, Brush.verticalGradient(listOf(fill, fill.copy(alpha = 0.3f))))
        drawPath(p, primary, style = Stroke(3f))
        o.forEach { drawCircle(onSurface, 4f, it) }
    }
}

@Composable
fun CoordinateScreen() {
    val env = LocalEnv.current
    var p1 by rememberSaveable { mutableStateOf("1, 2") }
    var p2 by rememberSaveable { mutableStateOf("4, 6") }
    var p3 by rememberSaveable { mutableStateOf("") }
    ToolScaffold(stringResource(R.string.math_coordinate)) {
        ExprField(p1, { p1 = it }, "P₁ (x, y)"); ExprField(p2, { p2 = it }, "P₂ (x, y)"); ExprField(p3, { p3 = it }, "P₃ (x, y) — " + stringResource(R.string.label_optional))
        fun pt(s: String): Pair<Rational, Rational> {
            val parts = s.split(Regex("[,;\\s]+")).filter { it.isNotEmpty() }
            if (parts.size != 2) throw MathException(ErrorCode.INVALID_INPUT, s)
            return (parseRational(parts[0]) ?: throw MathException(ErrorCode.INVALID_INPUT, parts[0])) to (parseRational(parts[1]) ?: throw MathException(ErrorCode.INVALID_INPUT, parts[1]))
        }
        val r = remember(p1, p2, p3) {
            attempt {
                val (x1, y1) = pt(p1); val (x2, y2) = pt(p2)
                val rows = ArrayList<Pair<Int, String>>()
                val d2 = Coordinate.distanceSquared(x1, y1, x2, y2)
                rows += R.string.co_distance to "√(${NumberFormatter.formatRational(d2)}) ≈ ${env.fmt(sqrt(d2.toDouble()))}"
                val (mx, my) = Coordinate.midpoint(x1, y1, x2, y2)
                rows += R.string.co_midpoint to "(${NumberFormatter.formatRational(mx)}, ${NumberFormatter.formatRational(my)})"
                rows += R.string.co_slope to (Coordinate.slope(x1, y1, x2, y2)?.let { NumberFormatter.formatRational(it) } ?: "∞")
                val line = Coordinate.lineThrough(x1, y1, x2, y2)
                rows += R.string.co_line to line.format()
                val pts = mutableListOf(x1 to y1, x2 to y2)
                if (p3.isNotBlank()) {
                    val (x3, y3) = pt(p3); pts += x3 to y3
                    rows += R.string.co_point_line to env.fmt(Coordinate.pointLineDistance(x3.toDouble(), y3.toDouble(), line))
                    rows += R.string.co_area to NumberFormatter.formatRational(Coordinate.polygonArea(pts.map { it.first }, pts.map { it.second }))
                    runCatching { Coordinate.circleThrough(pts) }.onSuccess { (cx, cy, r2) ->
                        rows += R.string.co_circle to "(x − ${NumberFormatter.formatRational(cx)})² + (y − ${NumberFormatter.formatRational(cy)})² = ${NumberFormatter.formatRational(r2)}"
                    }
                }
                rows to pts.map { it.first.toDouble() to it.second.toDouble() }
            }
        }
        r.onFailure { ErrorCard(it) }.onSuccess { (rows, pts) ->
            ResultCard(exactness = Exactness.EXACT) { rows.forEach { (l, v) -> ValueRow(stringResource(l), v) } }
            LinePlot(listOf(pts + pts.first()), points = pts, height = 220.dp)
        }
    }
}
