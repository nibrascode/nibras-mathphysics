package com.nibrascode.mathphysics.ui.three

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroidSize
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nibrascode.mathphysics.R
import com.nibrascode.mathphysics.engine.three.*
import kotlin.math.min

/** Scene primitives rendered by [Viewport3D] with a painter's algorithm. */
data class SceneMesh(val mesh: Mesh, val color: Color, val alpha: Float = 1f, val edges: Boolean = false)
data class SceneLine(val points: List<V3>, val color: Color, val width: Float = 3f)
data class SceneArrow(val from: V3, val to: V3, val color: Color, val label: String? = null)
data class SceneBall(val center: V3, val radius: Double, val color: Color)
data class Scene(
    val meshes: List<SceneMesh> = emptyList(), val lines: List<SceneLine> = emptyList(),
    val arrows: List<SceneArrow> = emptyList(), val balls: List<SceneBall> = emptyList(), val axes: Double = 0.0,
    /** Ground/backdrop meshes painted before everything else (e.g. a floor under a trajectory). */
    val floor: List<SceneMesh> = emptyList(),
)

@Stable
class ViewState(initial: Camera) {
    var camera by mutableStateOf(initial)
    private val start = initial
    fun reset() { camera = start }
}

@Composable
fun rememberViewState(distance: Double = 6.0, yaw: Double = 0.7, pitch: Double = 0.45) = remember { ViewState(Camera(yaw = yaw, pitch = pitch, distance = distance)) }

private sealed interface Item { val depth: Double }
private class FaceItem(val pts: List<Offset>, override val depth: Double, val color: Color, val outline: Color? = null) : Item
private class SegItem(val a: Offset, val b: Offset, override val depth: Double, val color: Color, val width: Float) : Item
private class BallItem(val c: Offset, val r: Float, override val depth: Double, val color: Color) : Item

/**
 * Lightweight software 3D viewport: one finger rotates, two fingers pinch-zoom and pan.
 * Everything is projected on the CPU and drawn on a Compose Canvas (no GL, no 3D engine).
 */
@Composable
fun Viewport3D(scene: Scene, state: ViewState, modifier: Modifier = Modifier, height: Dp = 300.dp) {
    val measurer = rememberTextMeasurer()
    val bg = MaterialTheme.colorScheme.surfaceContainerHighest
    val labelColor = MaterialTheme.colorScheme.onSurface
    Box(modifier.fillMaxWidth().height(height).clip(RoundedCornerShape(16.dp)).background(Brush.verticalGradient(listOf(bg, bg.copy(alpha = 0.55f))))) {
        Canvas(
            Modifier.fillMaxSize().pointerInput(state) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    do {
                        val ev = awaitPointerEvent()
                        val pressed = ev.changes.count { it.pressed }
                        if (pressed >= 2) {
                            val z = ev.calculateZoom(); val p = ev.calculatePan()
                            val s = min(size.width, size.height) / 2f
                            val c = state.camera.zoomed(z.toDouble())
                            state.camera = c.copy(pan = c.pan.first + p.x / s to c.pan.second - p.y / s)
                        } else if (pressed == 1) {
                            val p = ev.calculatePan()
                            state.camera = state.camera.rotated(-p.x * 0.01, p.y * 0.01)
                        }
                        ev.changes.forEach { if (it.positionChanged()) it.consume() }
                    } while (ev.changes.any { it.pressed })
                }
            }
        ) {
            val cam = state.camera
            val s = min(size.width, size.height) / 2f
            val cx = size.width / 2f; val cy = size.height / 2f
            fun scr(p: V3) = Offset(cx + (p.x * s).toFloat(), cy - (p.y * s).toFloat())
            val items = ArrayList<Item>()
            for (m in scene.meshes) {
                for (f in Renderer.project(m.mesh, cam)) {
                    val sh = f.shade.toFloat()
                    val col = Color(m.color.red * sh, m.color.green * sh, m.color.blue * sh, m.alpha)
                    items += FaceItem(f.points.map(::scr), f.depth, col, if (m.edges) m.color.darker(0.45f) else null)
                }
            }
            fun addLine(pts: List<V3>, col: Color, w: Float) { for (k in 0 until pts.size - 1) segment(cam, pts[k], pts[k + 1], ::scr, col, w)?.let(items::add) }
            if (scene.axes > 0) {
                val a = scene.axes
                addLine(listOf(V3(-a, 0.0, 0.0), V3(a, 0.0, 0.0)), Color(0xFFE53935), 2f)
                addLine(listOf(V3(0.0, -a, 0.0), V3(0.0, a, 0.0)), Color(0xFF43A047), 2f)
                addLine(listOf(V3(0.0, 0.0, -a), V3(0.0, 0.0, a)), Color(0xFF1E88E5), 2f)
            }
            scene.lines.forEach { addLine(it.points, it.color, it.width) }
            for (ar in scene.arrows) {
                addLine(listOf(ar.from, ar.to), ar.color, 5f)
                val d = ar.to - ar.from; val len = d.norm
                if (len > 1e-9) {
                    val u = d * (1 / len)
                    val ref = if (kotlin.math.abs(u.z) < 0.9) V3(0.0, 0.0, 1.0) else V3(1.0, 0.0, 0.0)
                    val side = (u cross ref).unit() * (0.08 * len.coerceAtMost(3.0))
                    val base = ar.to - u * (0.18 * len.coerceAtMost(3.0))
                    val tip = cam.project(ar.to); val l = cam.project(base + side); val r = cam.project(base - side)
                    if (tip != null && l != null && r != null) items += FaceItem(listOf(scr(tip), scr(l), scr(r)), tip.z - 1e-3, ar.color)
                }
            }
            for (b in scene.balls) {
                val c = cam.project(b.center) ?: continue
                val fo = 1 / kotlin.math.tan(cam.fov / 2)
                items += BallItem(scr(c), (b.radius * fo / c.z * s).toFloat(), c.z, b.color)
            }
            items.sortByDescending { it.depth }
            val floorItems = ArrayList<FaceItem>()
            for (m in scene.floor) for (f in Renderer.project(m.mesh, cam)) {
                val sh = f.shade.toFloat()
                floorItems += FaceItem(f.points.map(::scr), f.depth, Color(m.color.red * sh, m.color.green * sh, m.color.blue * sh, m.alpha), if (m.edges) m.color.darker(0.7f) else null)
            }
            floorItems.sortByDescending { it.depth }
            for (it in floorItems + items) when (it) {
                is FaceItem -> {
                    val path = Path().apply { moveTo(it.pts[0].x, it.pts[0].y); for (k in 1 until it.pts.size) lineTo(it.pts[k].x, it.pts[k].y); close() }
                    drawPath(path, it.color)
                    drawPath(path, it.outline ?: it.color, style = Stroke(if (it.outline != null) 2.2f else 0.8f)) // seams / polyhedron edges
                }
                is SegItem -> drawLine(it.color, it.a, it.b, it.width, cap = StrokeCap.Round)
                is BallItem -> drawBall(it.c, it.r, it.color)
            }
            for (ar in scene.arrows) ar.label?.let { lb ->
                cam.project(ar.to)?.let { p -> val o = scr(p); drawText(measurer, lb, Offset(o.x + 6, o.y - 18), TextStyle(color = ar.color, fontSize = 13.sp)) }
            }
            if (scene.axes > 0) listOf("x" to V3(scene.axes, 0.0, 0.0), "y" to V3(0.0, scene.axes, 0.0), "z" to V3(0.0, 0.0, scene.axes)).forEach { (n, v) ->
                cam.project(v)?.let { p -> drawText(measurer, n, scr(p), TextStyle(color = labelColor, fontSize = 12.sp)) }
            }
        }
        IconButton(onClick = { state.reset() }, Modifier.align(Alignment.TopEnd)) { Icon(Icons.Default.Refresh, stringResource(R.string.graph_reset)) }
        Text(stringResource(R.string.td_rotate_hint), Modifier.align(Alignment.BottomStart).padding(8.dp), style = MaterialTheme.typography.labelSmall, color = labelColor.copy(alpha = 0.6f))
    }
}

private fun segment(cam: Camera, a: V3, b: V3, scr: (V3) -> Offset, col: Color, w: Float): SegItem? {
    if (!a.isFinite || !b.isFinite) return null
    val pa = cam.project(a) ?: return null; val pb = cam.project(b) ?: return null
    return SegItem(scr(pa), scr(pb), (pa.z + pb.z) / 2 - 1e-4, col, w)
}

fun Color.darker(f: Float = 0.6f) = Color(red * f, green * f, blue * f, alpha)
fun Color.lighter(f: Float = 0.5f) = Color(red + (1 - red) * f, green + (1 - green) * f, blue + (1 - blue) * f, alpha)

/** Glossy sphere: radial gradient with an off-centre highlight. */
fun DrawScope.drawBall(c: Offset, r: Float, color: Color) {
    if (r <= 0.5f) return
    drawCircle(Color.Black.copy(alpha = 0.18f), r, c + Offset(r * 0.12f, r * 0.12f))
    drawCircle(Brush.radialGradient(listOf(color.lighter(0.75f), color, color.darker(0.45f)), center = c + Offset(-r * 0.35f, -r * 0.35f), radius = r * 1.5f), r, c)
}

/** Simple 3D vector diagram (used by the vector calculator). */
@Composable
fun VectorsView(vectors: List<DoubleArray>, labels: List<String>) {
    val colors = listOf(Color(0xFFE53935), Color(0xFF1E88E5), Color(0xFFFFB300), Color(0xFF43A047))
    val maxLen = vectors.maxOf { kotlin.math.sqrt(it.sumOf { x -> x * x }) }.coerceAtLeast(1e-9)
    val k = 2.0 / maxLen
    val state = rememberViewState(7.0)
    Viewport3D(
        Scene(arrows = vectors.mapIndexed { i, v -> SceneArrow(V3.ZERO, V3(v[0] * k, v[1] * k, v[2] * k), colors[i % colors.size], labels.getOrNull(i)) }, axes = 2.4),
        state, height = 260.dp
    )
}
