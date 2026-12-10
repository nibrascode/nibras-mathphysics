package com.nibrascode.mathphysics.ui.graph

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nibrascode.mathphysics.R
import com.nibrascode.mathphysics.engine.core.*
import com.nibrascode.mathphysics.engine.solve.RootFinding
import com.nibrascode.mathphysics.ui.common.*
import com.nibrascode.mathphysics.engine.three.Mesh
import com.nibrascode.mathphysics.engine.three.Face
import com.nibrascode.mathphysics.engine.three.V3
import com.nibrascode.mathphysics.ui.three.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.*

/** The shaded definite integral of function [i] between [a] and [b]. */
internal data class Shade(val i: Int, val a: Double, val b: Double)

data class Viewport(val cx: Double = 0.0, val cy: Double = 0.0, val halfW: Double = 10.0)

internal data class Analysis(val roots: List<Pair<Int, Double>>, val extrema: List<Triple<Int, Double, Boolean>>, val intersections: List<Triple<Pair<Int, Int>, Double, Double>>)

/** Finds sign changes on a fine grid, then polishes each bracket with Brent's method. */
private fun rootsOf(f: (Double) -> Double, a: Double, b: Double, n: Int = 800): List<Double> {
    val out = ArrayList<Double>()
    var x0 = a; var y0 = f(a)
    for (i in 1..n) {
        val x1 = a + (b - a) * i / n; val y1 = f(x1)
        if (y0.isFinite() && y1.isFinite()) {
            if (y0 == 0.0) out += x0
            else if (y0 * y1 < 0) {
                RootFinding.brent(f, x0, x1)?.let { r ->
                    // discard poles: |f| must actually be small near r
                    val scale = max(1.0, max(abs(y0), abs(y1)))
                    if (abs(f(r)) < 1e-6 * scale) out += r
                }
            }
        }
        x0 = x1; y0 = y1
    }
    return out.distinctBy { (it * 1e9).roundToLong() }
}

internal fun analyse(fs: List<Pair<Int, (Double) -> Double>>, a: Double, b: Double): Analysis {
    val roots = fs.flatMap { (i, f) -> rootsOf(f, a, b).map { i to it } }
    val h = (b - a) * 1e-5
    val ext = fs.flatMap { (i, f) ->
        val d = { x: Double -> (f(x + h) - f(x - h)) / (2 * h) }
        rootsOf(d, a, b).mapNotNull { x ->
            val dd = (f(x + 10 * h) - 2 * f(x) + f(x - 10 * h)); if (!dd.isFinite() || abs(dd) < 1e-14) null else Triple(i, x, dd > 0)
        }
    }
    val inter = ArrayList<Triple<Pair<Int, Int>, Double, Double>>()
    for (p in fs.indices) for (q in p + 1 until fs.size) {
        val (i, f) = fs[p]; val (j, g) = fs[q]
        rootsOf({ x -> f(x) - g(x) }, a, b).forEach { x -> inter += Triple(i to j, x, f(x)) }
    }
    return Analysis(roots.take(40), ext.take(40), inter.take(40))
}

@Composable
fun GraphScreen() {
    val env = LocalEnv.current
    val funcs = remember { mutableStateListOf("sin(x)", "x^2/10 - 1") }
    var vp by remember { mutableStateOf(Viewport()) }
    var trace by remember { mutableStateOf<Double?>(null) }
    val angle = env.settings.angle
    val compiled = funcs.map { t -> runCatching { val e = Parser.parseExpr(t); if ((e.variables() - setOf("x")).isNotEmpty()) throw MathException(ErrorCode.UNKNOWN_VARIABLE, (e.variables() - setOf("x")).first()); Compiler.compile(e, listOf("x"), angle) } }
    val fns: List<Pair<Int, (Double) -> Double>> = compiled.mapIndexedNotNull { i, r -> r.getOrNull()?.let { g -> val buf = DoubleArray(1); i to { x: Double -> buf[0] = x; g(buf) } } }
    var analysis by remember { mutableStateOf<Analysis?>(null) }
    var showDeriv by rememberSaveable { mutableStateOf(false) }
    var showIntegral by rememberSaveable { mutableStateOf(false) }
    var aText by rememberSaveable { mutableStateOf("0") }
    var bText by rememberSaveable { mutableStateOf("2") }
    var intIdx by rememberSaveable { mutableStateOf(0) }
    val bounds = remember(aText, bText) { attempt { com.nibrascode.mathphysics.engine.calculus.GraphTools.bound(aText) to com.nibrascode.mathphysics.engine.calculus.GraphTools.bound(bText) } }
    val shadeFn = fns.firstOrNull { it.first == intIdx } ?: fns.firstOrNull()
    val shade = if (showIntegral && shadeFn != null) bounds.getOrNull()?.let { (lo, hi) -> Shade(shadeFn.first, lo, hi) } else null
    LaunchedEffect(funcs.toList(), vp, angle) {
        analysis = null
        kotlinx.coroutines.delay(150)
        val a = vp.cx - vp.halfW; val b = vp.cx + vp.halfW
        val local = funcs.mapIndexedNotNull { i, t -> runCatching { val g = Compiler.compile(Parser.parseExpr(t), listOf("x"), angle); val buf = DoubleArray(1); i to { x: Double -> buf[0] = x; g(buf) } }.getOrNull() }
        analysis = withContext(Dispatchers.Default) { runCatching { analyse(local, a, b) }.getOrNull() }
    }
    ToolScaffold(stringResource(R.string.nav_graph), topLevel = true, actions = {
        IconButton(onClick = { vp = Viewport(); trace = null }) { Icon(Icons.Default.CenterFocusStrong, stringResource(R.string.graph_reset)) }
    }) {
        val mode3d = rememberView3D(default3D = false)
        ViewModeToggle(mode3d)
        if (mode3d.value) {
            Graph3D(fns, vp, analysis)
            Text(stringResource(R.string.graph_3d_note), style = MaterialTheme.typography.bodySmall)
        } else {
            GraphCanvas(fns, vp, { vp = it }, trace, { trace = it }, analysis, showDeriv, shade)
            Text(stringResource(R.string.graph_trace), style = MaterialTheme.typography.bodySmall)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { vp = vp.copy(halfW = vp.halfW / 1.5) }) { Icon(Icons.Default.ZoomIn, stringResource(R.string.td_zoom_in)) }
            OutlinedButton(onClick = { vp = vp.copy(halfW = vp.halfW * 1.5) }) { Icon(Icons.Default.ZoomOut, stringResource(R.string.td_zoom_out)) }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(showDeriv, { showDeriv = !showDeriv }, label = { Text(stringResource(R.string.graph_derivative)) }, leadingIcon = { Text("f′") })
            FilterChip(showIntegral, { showIntegral = !showIntegral }, label = { Text(stringResource(R.string.graph_integral)) }, leadingIcon = { Text("∫") })
        }
        if (showDeriv) Text(stringResource(R.string.graph_derivative_note), style = MaterialTheme.typography.bodySmall)
        if (showIntegral) {
            if (fns.size > 1) ChipRow(fns.map { it.first }, shadeFn?.first ?: 0, { "y${it + 1}" }) { intIdx = it }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ExprField(aText, { aText = it }, stringResource(R.string.graph_lower), Modifier.weight(1f))
                ExprField(bText, { bText = it }, stringResource(R.string.graph_upper), Modifier.weight(1f))
            }
            bounds.exceptionOrNull()?.let { ErrorCard(it) }
            shade?.let { sh ->
                val area = remember(sh, funcs.toList(), angle) { attempt { com.nibrascode.mathphysics.engine.calculus.GraphTools.integral(fns.first { it.first == sh.i }.second, sh.a, sh.b) } }
                area.onFailure { ErrorCard(it) }.onSuccess { ar ->
                    ResultCard(stringResource(R.string.graph_integral), Exactness.APPROXIMATE) {
                        MathText("∫ y${sh.i + 1} dx  [${env.fmt(sh.a)}, ${env.fmt(sh.b)}] = ${env.fmt(ar.value)}", big = true)
                        Text(stringResource(R.string.graph_area_note), style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
        funcs.forEachIndexed { i, t ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(14.dp).clip(CircleShape).background(SERIES_COLORS[i % SERIES_COLORS.size])); Spacer(Modifier.width(8.dp))
                Column(Modifier.weight(1f)) {
                    ExprField(t, { funcs[i] = it }, "y${i + 1} = …")
                    if (showDeriv && compiled.getOrNull(i)?.isSuccess == true) remember(t) { com.nibrascode.mathphysics.engine.calculus.GraphTools.derivativeText(t) }?.let { Ltr { Text("y${i + 1}′ = $it", style = MaterialTheme.typography.bodySmall) } }
                }
                IconButton(onClick = { funcs.removeAt(i) }) { Icon(Icons.Default.Delete, stringResource(R.string.action_delete)) }
            }
            compiled.getOrNull(i)?.exceptionOrNull()?.let { if (t.isNotBlank()) ErrorCard(it) }
        }
        if (funcs.size < 6) OutlinedButton(onClick = { funcs.add("") }) { Icon(Icons.Default.Add, null); Spacer(Modifier.width(6.dp)); Text(stringResource(R.string.graph_add)) }
        trace?.let { x ->
            ResultCard(stringResource(R.string.graph_values_at), Exactness.APPROXIMATE) {
                fns.forEach { (i, f) -> ValueRow("y${i + 1}(${env.fmt(x)})", env.fmt(f(x))) }
            }
        }
        val a = analysis
        if (a == null) LinearProgressIndicator(Modifier.fillMaxWidth()) else ResultCard(stringResource(R.string.graph_analysis), Exactness.APPROXIMATE) {
            if (a.roots.isNotEmpty()) { Text(stringResource(R.string.graph_roots), style = MaterialTheme.typography.labelLarge)
                a.roots.forEach { (i, x) -> ValueRow("y${i + 1}", "x = ${env.fmt(x)}") } }
            if (a.extrema.isNotEmpty()) { Text(stringResource(R.string.graph_extrema), style = MaterialTheme.typography.labelLarge)
                a.extrema.forEach { (i, x, min) -> ValueRow("y${i + 1} " + stringResource(if (min) R.string.graph_min else R.string.graph_max), "(${env.fmt(x)}, ${env.fmt(fns.first { it.first == i }.second(x))})") } }
            if (a.intersections.isNotEmpty()) { Text(stringResource(R.string.graph_intersections), style = MaterialTheme.typography.labelLarge)
                a.intersections.forEach { (p, x, y) -> ValueRow("y${p.first + 1} ∩ y${p.second + 1}", "(${env.fmt(x)}, ${env.fmt(y)})") } }
            if (a.roots.isEmpty() && a.extrema.isEmpty() && a.intersections.isEmpty()) Text(stringResource(R.string.label_no_results))
        }
    }
}

@Composable
private fun GraphCanvas(fns: List<Pair<Int, (Double) -> Double>>, vp: Viewport, onVp: (Viewport) -> Unit, trace: Double?, onTrace: (Double?) -> Unit, analysis: Analysis?, derivs: Boolean = false, shade: Shade? = null) {
    val tm = rememberTextMeasurer()
    val grid = MaterialTheme.colorScheme.outlineVariant
    val axis = MaterialTheme.colorScheme.onSurfaceVariant
    val bg = MaterialTheme.colorScheme.surfaceContainerLow
    val vpState = rememberUpdatedState(vp)
    Canvas(
        Modifier.fillMaxWidth().height(340.dp).clip(RoundedCornerShape(16.dp)).background(bg).pointerInput(Unit) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                var multi = false
                val w = size.width.toDouble()
                fun xAt(px: Float) = vpState.value.cx - vpState.value.halfW + px / w * 2 * vpState.value.halfW
                onTrace(xAt(down.position.x))
                do {
                    val ev = awaitPointerEvent()
                    val n = ev.changes.count { it.pressed }
                    if (n >= 2) {
                        multi = true; onTrace(null)
                        val z = ev.calculateZoom(); val pan = ev.calculatePan(); val c = ev.calculateCentroid()
                        val v = vpState.value; val unit = 2 * v.halfW / w
                        val nh = (v.halfW / z).coerceIn(1e-6, 1e6)
                        val fx = v.cx - v.halfW + (c.x - pan.x) * unit; val fy = v.cy + (size.height / 2f - (c.y - pan.y)) * unit
                        val nu = 2 * nh / w
                        val ncx = fx - c.x * nu + nh
                        val ncy = fy - (size.height / 2f - c.y) * nu
                        onVp(Viewport(ncx, ncy, nh))
                    } else if (n == 1 && !multi) {
                        val ch = ev.changes.first { it.pressed }
                        onTrace(xAt(ch.position.x))
                    } else if (n == 1 && multi) {
                        val pan = ev.calculatePan(); val v = vpState.value; val unit = 2 * v.halfW / w
                        onVp(v.copy(cx = v.cx - pan.x * unit, cy = v.cy + pan.y * unit))
                    }
                    ev.changes.forEach { if (it.positionChanged()) it.consume() }
                } while (ev.changes.any { it.pressed })
            }
        }
    ) {
        val unit = 2 * vp.halfW / size.width
        val x0 = vp.cx - vp.halfW
        val halfH = size.height / 2 * unit
        fun sx(x: Double) = ((x - x0) / unit).toFloat()
        fun sy(y: Double) = (size.height / 2 - (y - vp.cy) / unit).toFloat()
        // grid with "nice" spacing
        val raw = vp.halfW / 5; val mag = 10.0.pow(floor(log10(raw))); val step = listOf(1.0, 2.0, 5.0, 10.0).map { it * mag }.first { it >= raw }
        var gx = ceil(x0 / step) * step
        while (gx <= vp.cx + vp.halfW) { drawLine(grid, Offset(sx(gx), 0f), Offset(sx(gx), size.height), 1f)
            if (abs(gx) > step / 2) drawText(tm, NumberFormatter.format(gx, 4), Offset(sx(gx) + 2, (sy(0.0) + 2).coerceIn(0f, size.height - 16)), TextStyle(color = axis, fontSize = 9.sp)); gx += step }
        var gy = ceil((vp.cy - halfH) / step) * step
        while (gy <= vp.cy + halfH) { drawLine(grid, Offset(0f, sy(gy)), Offset(size.width, sy(gy)), 1f)
            if (abs(gy) > step / 2) drawText(tm, NumberFormatter.format(gy, 4), Offset((sx(0.0) + 3).coerceIn(0f, size.width - 30), sy(gy) - 14), TextStyle(color = axis, fontSize = 9.sp)); gy += step }
        drawLine(axis, Offset(0f, sy(0.0)), Offset(size.width, sy(0.0)), 1.6f)
        drawLine(axis, Offset(sx(0.0), 0f), Offset(sx(0.0), size.height), 1.6f)
        val n = size.width.toInt().coerceAtMost(1400)
        shade?.let { sh -> fns.firstOrNull { it.first == sh.i }?.let { (i, f) ->
            val lo = max(min(sh.a, sh.b), x0); val hi = min(max(sh.a, sh.b), vp.cx + vp.halfW)
            if (hi > lo) {
                val p = Path(); p.moveTo(sx(lo), sy(0.0)); val m = 300
                for (k in 0..m) { val x = lo + (hi - lo) * k / m; val y = f(x); p.lineTo(sx(x), sy(if (y.isFinite()) y.coerceIn(vp.cy - halfH * 4, vp.cy + halfH * 4) else 0.0)) }
                p.lineTo(sx(hi), sy(0.0)); p.close()
                val col = SERIES_COLORS[i % SERIES_COLORS.size]
                drawPath(p, col.copy(alpha = 0.28f))
                drawLine(col, Offset(sx(lo), 0f), Offset(sx(lo), size.height), 1.5f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(4f, 6f)))
                drawLine(col, Offset(sx(hi), 0f), Offset(sx(hi), size.height), 1.5f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(4f, 6f)))
            }
        } }
        if (derivs) for ((i, f) in fns) {
            val d = com.nibrascode.mathphysics.engine.calculus.GraphTools.derivative(f)
            val p = Path(); var pen = false; var lastY = 0.0
            for (k in 0..n / 2) {
                val x = x0 + 2 * vp.halfW * k / (n / 2); val y = d(x)
                if (!y.isFinite() || abs(y - vp.cy) > halfH * 50 || (pen && abs(y - lastY) > halfH * 4)) { pen = false; lastY = y; continue }
                if (!pen) p.moveTo(sx(x), sy(y)) else p.lineTo(sx(x), sy(y))
                pen = true; lastY = y
            }
            drawPath(p, SERIES_COLORS[i % SERIES_COLORS.size].copy(alpha = 0.85f), style = Stroke(2.5f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f))))
        }
        for ((i, f) in fns) {
            val col = SERIES_COLORS[i % SERIES_COLORS.size]
            val p = Path(); var pen = false; var lastY = 0.0
            for (k in 0..n) {
                val x = x0 + 2 * vp.halfW * k / n; val y = f(x)
                if (!y.isFinite() || abs(y - vp.cy) > halfH * 50 || (pen && abs(y - lastY) > halfH * 4)) { pen = false; lastY = y; continue }
                if (!pen) p.moveTo(sx(x), sy(y)) else p.lineTo(sx(x), sy(y))
                pen = true; lastY = y
            }
            drawPath(p, col, style = Stroke(3.5f))
        }
        analysis?.let { a ->
            a.roots.forEach { (_, x) -> drawCircle(Color.White, 5f, Offset(sx(x), sy(0.0))); drawCircle(axis, 5f, Offset(sx(x), sy(0.0)), style = Stroke(2f)) }
            a.extrema.forEach { (i, x, _) -> fns.firstOrNull { it.first == i }?.let { (_, f) -> drawCircle(SERIES_COLORS[i % SERIES_COLORS.size], 5f, Offset(sx(x), sy(f(x)))) } }
            a.intersections.forEach { (_, x, y) -> drawCircle(Color(0xFFE0525B), 6f, Offset(sx(x), sy(y)), style = Stroke(2.5f)) }
        }
        trace?.let { x ->
            drawLine(axis, Offset(sx(x), 0f), Offset(sx(x), size.height), 1f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f)))
            fns.forEach { (i, f) -> val y = f(x); if (y.isFinite()) drawCircle(SERIES_COLORS[i % SERIES_COLORS.size], 7f, Offset(sx(x), sy(y))) }
        }
    }
}

/**
 * 3D view of the same functions: each y = f(x) is drawn on its own lane (depth), with a translucent wall down to
 * the x-axis so the signed area is visible. Uses the app's software renderer ([Viewport3D]); rotate with one finger.
 */
@Composable
private fun Graph3D(fns: List<Pair<Int, (Double) -> Double>>, vp: Viewport, analysis: Analysis?) {
    val axisColor = MaterialTheme.colorScheme.onSurfaceVariant
    val view = rememberViewState(7.0, yaw = 0.45, pitch = 0.42)
    Viewport3D(graphScene(fns, vp, analysis, axisColor), view, height = 340.dp)
}

/** Pure scene builder for [Graph3D] (kept separate so it can be unit-tested and previewed). */
internal fun graphScene(fns: List<Pair<Int, (Double) -> Double>>, vp: Viewport, analysis: Analysis?, axisColor: Color): Scene {
    val s = 2.4 / vp.halfW
    val zMax = 2.0
    fun zOf(y: Double) = (y - vp.cy) * s
    val zBase = zOf(0.0).coerceIn(-zMax, zMax)
    val n = fns.size
    fun lane(k: Int) = (k - (n - 1) / 2.0) * 0.6
    val meshes = ArrayList<SceneMesh>(); val lines = ArrayList<SceneLine>(); val balls = ArrayList<SceneBall>()
    val N = 160
    fns.forEachIndexed { k, (i, f) ->
        val col = SERIES_COLORS[i % SERIES_COLORS.size]
        val y0 = lane(k)
        val pts = (0..N).map { j -> val x = vp.cx - vp.halfW + 2 * vp.halfW * j / N; val z = zOf(f(x)); V3((x - vp.cx) * s, y0, if (z.isFinite() && abs(z) <= zMax) z else Double.NaN) }
        val verts = ArrayList<V3>(); val faces = ArrayList<Face>()
        pts.forEach { verts += it; verts += V3(it.x, it.y, zBase) }
        var run = ArrayList<V3>()
        for (j in 0 until N) {
            val a = pts[j]; val b = pts[j + 1]
            val ok = a.isFinite && b.isFinite && abs(a.z - b.z) < zMax
            if (ok) faces += Face(intArrayOf(2 * j, 2 * j + 1, 2 * j + 3, 2 * j + 2))
            if (ok) { if (run.isEmpty()) run.add(a); run.add(b) } else if (run.isNotEmpty()) { lines += SceneLine(run, col, 3.6f, tube = true); run = ArrayList() }
        }
        if (run.isNotEmpty()) lines += SceneLine(run, col, 3.6f, tube = true)
        if (faces.isNotEmpty()) meshes += SceneMesh(Mesh(verts, faces), col, alpha = 0.32f, castShadow = false)
        // lane baseline (the x-axis of this function)
        lines += SceneLine(listOf(V3(-2.4, y0, zBase), V3(2.4, y0, zBase)), axisColor.copy(alpha = 0.35f), 1f)
    }
    fun pos(i: Int, x: Double, y: Double): V3? {
        val k = fns.indexOfFirst { it.first == i }; if (k < 0) return null
        val z = zOf(y); return if (z.isFinite() && abs(z) <= zMax) V3((x - vp.cx) * s, lane(k), z) else null
    }
    analysis?.let { a ->
        a.roots.forEach { (i, x) -> pos(i, x, 0.0)?.let { balls += SceneBall(it, 0.06, Color.White) } }
        a.extrema.forEach { (i, x, _) -> fns.firstOrNull { it.first == i }?.let { (_, f) -> pos(i, x, f(x))?.let { p -> balls += SceneBall(p, 0.07, SERIES_COLORS[i % SERIES_COLORS.size]) } } }
        a.intersections.forEach { (pair, x, y) -> val p = pos(pair.first, x, y); val q = pos(pair.second, x, y)
            if (p != null && q != null) lines += SceneLine(listOf(p, q), Color(0xFFE0525B), 2.5f) }
    }
    val yAxisX = (-vp.cx * s).coerceIn(-2.4, 2.4)
    val back = lane(0) - 0.5; val front = lane(n - 1) + 0.5
    val arrows = listOf(
        SceneArrow(V3(-2.6, front, zBase), V3(2.7, front, zBase), axisColor, "x"),
        SceneArrow(V3(yAxisX, front, -zMax), V3(yAxisX, front, zMax + 0.3), axisColor, "y"),
    )
    val floor = Scenes3D.floor(-2.4, 2.4, min(back, -0.8), max(front, 0.8), zBase - 0.01, 8, 4, axisColor, 0.08f)
    return Scene(meshes = meshes, lines = lines, arrows = arrows, balls = balls, floor = listOf(floor))
}
