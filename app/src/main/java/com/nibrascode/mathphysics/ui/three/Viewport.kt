package com.nibrascode.mathphysics.ui.three

import android.os.Build
import android.view.WindowManager
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.*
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
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.nibrascode.mathphysics.R
import com.nibrascode.mathphysics.engine.three.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlin.math.*

/**
 * Scene primitives rendered by [Viewport3D]. All new fields are optional so older call sites keep working.
 * [closed] meshes are back-face culled (faces must point outward); [smooth] meshes get averaged vertex normals
 * (sharp creases are kept); [castShadow] objects throw a soft shadow on the floor.
 */
data class SceneMesh(
    val mesh: Mesh, val color: Color, val alpha: Float = 1f, val edges: Boolean = false,
    val material: Material = Material.SATIN, val closed: Boolean = false, val smooth: Boolean = true, val castShadow: Boolean = true,
)
/** Polyline; [tube] shades it like a round wire, [fade] ramps its opacity up from the first point (motion trails). */
data class SceneLine(val points: List<V3>, val color: Color, val width: Float = 3f, val tube: Boolean = false, val fade: Boolean = false)
/** [labelAt] places the label along the arrow (1 = at the tip; dimension arrows use 0.5). */
data class SceneArrow(val from: V3, val to: V3, val color: Color, val label: String? = null, val labelAt: Double = 1.0)
data class SceneBall(val center: V3, val radius: Double, val color: Color, val castShadow: Boolean = true, val glow: Boolean = false)
data class Scene(
    val meshes: List<SceneMesh> = emptyList(), val lines: List<SceneLine> = emptyList(),
    val arrows: List<SceneArrow> = emptyList(), val balls: List<SceneBall> = emptyList(), val axes: Double = 0.0,
    /** Ground/backdrop meshes painted before everything else (e.g. a floor under a trajectory); shadows fall on it. */
    val floor: List<SceneMesh> = emptyList(),
    /** Height of an invisible shadow-catching plane for scenes without a floor (solids); null = no shadows. */
    val shadowZ: Double? = null,
    val backdrop: Backdrop = Backdrop.STUDIO,
)

/** Camera state of one viewport, plus fling inertia and idle auto-rotation. Shared by the inline and fullscreen views. */
@Stable
class ViewState(initial: Camera, val autoRotate: Boolean = false) {
    var camera by mutableStateOf(initial)
    private val start = initial
    /** A finger is on the view. */
    var interacting by mutableStateOf(false); internal set
    /** Still turning after a fling. */
    var spinning by mutableStateOf(false); internal set
    /** Auto-rotation switch (only offered when [autoRotate] is true). */
    var autoRotateOn by mutableStateOf(autoRotate)
    internal var spinYaw = 0.0
    internal var spinPitch = 0.0
    internal var idleSince = 0L
    /** True while the user drives the view: callers may swap in coarser meshes for smoothness. */
    val busy get() = interacting || spinning

    fun reset() { camera = start; spinYaw = 0.0; spinPitch = 0.0; spinning = false; idleSince = System.nanoTime() }
    internal fun touch() { interacting = true; spinning = false; spinYaw = 0.0; spinPitch = 0.0 }
    internal fun release(vYaw: Double, vPitch: Double) {
        interacting = false; idleSince = System.nanoTime()
        val v = hypot(vYaw, vPitch)
        if (v > 0.25) { val k = min(1.0, 6.0 / v); spinYaw = vYaw * k; spinPitch = vPitch * k; spinning = true }
    }
}

@Composable
fun rememberViewState(distance: Double = 6.0, yaw: Double = 0.7, pitch: Double = 0.45, autoRotate: Boolean = false) =
    remember { ViewState(Camera(yaw = yaw, pitch = pitch, distance = distance), autoRotate) }

private class Palette3D(val top: Color, val bottom: Color, val label: Color, val halo: Color, val glow: Float = 0.22f, val vignette: Float = 0.10f)

/**
 * Software 3D viewport: one finger rotates (with inertia), two fingers pinch-zoom and pan. Everything is projected,
 * lit and depth-sorted on the CPU ([Render3D]) and painted on a Compose Canvas (no GL). A button opens the same scene
 * full screen (immersive, any orientation); [playing], when given, adds a play/pause button for animated scenes.
 */
@Composable
fun Viewport3D(scene: Scene, state: ViewState, modifier: Modifier = Modifier, height: Dp = 300.dp, playing: MutableState<Boolean>? = null) {
    val reduceMotion = rememberReduceMotion()
    var full by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(state, reduceMotion) {
        state.idleSince = System.nanoTime()
        var last = -1L
        while (isActive) {
            val active = state.spinning || (state.autoRotateOn && state.autoRotate && !reduceMotion && !state.interacting)
            if (!active) { delay(150); last = -1L; continue }
            withFrameNanos { now ->
                val dt = if (last < 0) 0.0 else ((now - last) / 1e9).coerceIn(0.0, 0.05)
                last = now
                if (state.spinning && !state.interacting) {
                    state.camera = state.camera.rotated(state.spinYaw * dt, state.spinPitch * dt)
                    val decay = exp(-3.0 * dt)
                    state.spinYaw *= decay; state.spinPitch *= decay
                    if (hypot(state.spinYaw, state.spinPitch) < 0.04) { state.spinning = false; state.idleSince = System.nanoTime() }
                } else {
                    val idle = (System.nanoTime() - state.idleSince) / 1e9
                    if (idle > 3.5) state.camera = state.camera.rotated(0.28 * ((idle - 3.5) / 1.5).coerceIn(0.0, 1.0) * dt, 0.0)
                }
            }
        }
    }
    val labelColor = MaterialTheme.colorScheme.onSurface
    val description = sceneDescription(scene)
    var describe by rememberSaveable { mutableStateOf(false) }
    Box(modifier.fillMaxWidth().height(height).clip(RoundedCornerShape(16.dp)).semantics { contentDescription = description }) {
        SceneCanvas(scene, state, Modifier.fillMaxSize())
        Row(Modifier.align(Alignment.TopEnd).padding(6.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            playing?.let { p -> OverlayButton(if (p.value) Icons.Default.Pause else Icons.Default.PlayArrow, stringResource(if (p.value) R.string.action_pause else R.string.action_start)) { p.value = !p.value } }
            OverlayButton(Icons.Default.Refresh, stringResource(R.string.graph_reset)) { state.reset() }
            OverlayButton(Icons.Default.Info, stringResource(R.string.a11y_describe_scene), selected = describe) { describe = !describe }
            OverlayButton(Icons.Default.Fullscreen, stringResource(R.string.td_fullscreen)) { full = true }
        }
        Text(stringResource(R.string.td_rotate_hint), Modifier.align(Alignment.BottomStart).padding(8.dp).clearAndSetSemantics {}, style = MaterialTheme.typography.labelSmall,
            color = (if (scene.backdrop == Backdrop.SPACE) Color.White else labelColor).copy(alpha = 0.75f))
    }
    if (describe) Text(description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp))
    if (full) Dialog(onDismissRequest = { full = false }, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        ImmersiveDialogWindow()
        Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface)) {
            SceneCanvas(scene, state, Modifier.fillMaxSize())
            Row(Modifier.align(Alignment.TopEnd).safeDrawingPadding().padding(8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (state.autoRotate && !reduceMotion) OverlayButton(Icons.Default.Autorenew, stringResource(R.string.td_auto_rotate), selected = state.autoRotateOn) {
                    state.autoRotateOn = !state.autoRotateOn; state.idleSince = 0L
                }
                playing?.let { p -> OverlayButton(if (p.value) Icons.Default.Pause else Icons.Default.PlayArrow, stringResource(if (p.value) R.string.action_pause else R.string.action_start)) { p.value = !p.value } }
                OverlayButton(Icons.Default.ZoomOut, stringResource(R.string.td_zoom_out)) { state.camera = state.camera.zoomed(1 / 1.25) }
                OverlayButton(Icons.Default.ZoomIn, stringResource(R.string.td_zoom_in)) { state.camera = state.camera.zoomed(1.25) }
                OverlayButton(Icons.Default.Refresh, stringResource(R.string.graph_reset)) { state.reset() }
                OverlayButton(Icons.Default.FullscreenExit, stringResource(R.string.td_fullscreen_exit)) { full = false }
            }
            Text(stringResource(R.string.td_rotate_hint), Modifier.align(Alignment.BottomStart).safeDrawingPadding().padding(12.dp), style = MaterialTheme.typography.labelMedium,
                color = (if (scene.backdrop == Backdrop.SPACE) Color.White else labelColor).copy(alpha = 0.6f))
        }
    }
}

/** Hides the system bars of the fullscreen dialog (swipe from an edge shows them briefly) and lets it use the cutout area. */
@Composable
private fun ImmersiveDialogWindow() {
    val window = (LocalView.current.parent as? DialogWindowProvider)?.window
    DisposableEffect(window) {
        window?.let { w ->
            w.setLayout(WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT)
            w.setDimAmount(0f)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                w.attributes = w.attributes.apply { layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES }
            }
            WindowCompat.setDecorFitsSystemWindows(w, false)
            WindowCompat.getInsetsController(w, w.decorView).apply {
                systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                hide(WindowInsetsCompat.Type.systemBars())
            }
        }
        onDispose { }
    }
}

@Composable
private fun OverlayButton(icon: ImageVector, description: String, selected: Boolean = false, onClick: () -> Unit) {
    FilledTonalIconButton(
        // 34 dp visually, 48 dp touch target
        onClick = onClick, modifier = Modifier.minimumInteractiveComponentSize().size(34.dp),
        colors = IconButtonDefaults.filledTonalIconButtonColors(
            containerColor = (if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface).copy(alpha = 0.78f),
        ),
    ) { Icon(icon, description, Modifier.size(18.dp)) }
}

/** The canvas itself: gestures + painting. Several canvases may show one [ViewState] (inline and fullscreen). */
@Composable
private fun SceneCanvas(scene: Scene, state: ViewState, modifier: Modifier) {
    val measurer = rememberTextMeasurer()
    val cs = MaterialTheme.colorScheme
    val dark = com.nibrascode.mathphysics.ui.theme.LocalDarkTheme.current
    val pal = if (dark) Palette3D(cs.surfaceContainerHigh, cs.surfaceContainerLowest, cs.onSurface, cs.surface, glow = 0.07f, vignette = 0.28f)
        else Palette3D(cs.surfaceContainerLow.lighter(0.25f), cs.surfaceContainerHighest, cs.onSurface, cs.surface)
    val shown = if (dark) SceneTone.forDark(scene) else scene
    val path = remember { Path() }
    Canvas(
        modifier.pointerInput(state) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                state.touch()
                val tracker = VelocityTracker()
                tracker.addPosition(down.uptimeMillis, down.position)
                var multi = false
                do {
                    val ev = awaitPointerEvent()
                    val pressed = ev.changes.count { it.pressed }
                    if (pressed >= 2) {
                        multi = true
                        val z = ev.calculateZoom(); val p = ev.calculatePan()
                        val s = min(size.width, size.height) / 2f
                        val c = state.camera.zoomed(z.toDouble())
                        state.camera = c.copy(pan = c.pan.first + p.x / s to c.pan.second - p.y / s)
                    } else if (pressed == 1) {
                        val ch = ev.changes.first { it.pressed }
                        tracker.addPosition(ch.uptimeMillis, ch.position)
                        val p = ev.calculatePan()
                        state.camera = state.camera.rotated(-p.x * 0.01, p.y * 0.01)
                    }
                    ev.changes.forEach { if (it.positionChanged()) it.consume() }
                } while (ev.changes.any { it.pressed })
                if (multi) state.release(0.0, 0.0) else {
                    val v = tracker.calculateVelocity()
                    state.release(-v.x * 0.01, v.y * 0.01)
                }
            }
        }
    ) {
        val dl = Render3D.build(shown, state.camera, size.width, size.height, density, if (state.busy) Detail.FAST else Detail.FULL)
        paint(dl, pal, measurer, path)
    }
}

private class Star(val x: Float, val y: Float, val r: Float, val a: Float)
private val STARS = kotlin.random.Random(7).let { rnd -> List(110) { Star(rnd.nextFloat(), rnd.nextFloat(), 0.5f + rnd.nextFloat() * 1.3f, 0.35f + rnd.nextFloat() * 0.6f) } }

private fun DrawScope.paint(dl: DrawList, pal: Palette3D, measurer: TextMeasurer, path: Path) {
    val w = size.width; val h = size.height
    // backdrop
    if (dl.backdrop == Backdrop.SPACE) {
        drawRect(Brush.verticalGradient(listOf(Color(0xFF070B1E), Color(0xFF16204A))))
        drawRect(Brush.radialGradient(listOf(Color(0x335C6BC0), Color.Transparent), Offset(w * 0.3f, h * 0.35f), max(w, h) * 0.6f))
        val px = (dl.yaw * 0.08).toFloat(); val py = (dl.pitch * 0.08).toFloat()
        for (st in STARS) {
            val x = ((st.x - px) % 1f + 1f) % 1f * w; val y = ((st.y + py) % 1f + 1f) % 1f * h
            drawCircle(Color.White.copy(alpha = st.a), st.r * density * 0.6f, Offset(x, y))
        }
    } else {
        drawRect(Brush.verticalGradient(listOf(pal.top, pal.bottom)))
        drawRect(Brush.radialGradient(listOf(Color.White.copy(alpha = pal.glow), Color.Transparent), Offset(w * 0.5f, h * 0.18f), max(w, h) * 0.65f))
        drawRect(Brush.radialGradient(0.55f to Color.Transparent, 1f to Color.Black.copy(alpha = pal.vignette), center = Offset(w / 2, h / 2), radius = hypot(w, h) * 0.62f))
    }
    for (g in dl.ground) {
        fillPath(path, g.xs, g.ys)
        drawPath(path, Brush.radialGradient(listOf(g.color, g.color.copy(alpha = 0f)), Offset(g.cx, g.cy), g.radius.coerceAtLeast(1f)))
    }
    for (op in dl.floor) draw(op, path)
    for (sh in dl.shadows) { fillPath(path, sh.xs, sh.ys); drawPath(path, Color.Black.copy(alpha = sh.alpha)) }
    for (op in dl.items) draw(op, path)
    val labelBase = if (dl.backdrop == Backdrop.SPACE) Color.White else pal.label
    val halo = if (dl.backdrop == Backdrop.SPACE) Color(0xFF070B1E) else pal.halo
    for (lb in dl.labels) {
        val style = TextStyle(color = if (lb.color == Color.Unspecified) labelBase else lb.color, fontSize = lb.sizeSp.sp, fontWeight = FontWeight.SemiBold)
        val layout = measurer.measure(lb.text, style)
        val tl = Offset(lb.x, lb.y - layout.size.height)
        drawText(layout, color = halo.copy(alpha = 0.85f), topLeft = tl, drawStyle = Stroke(width = 3.2f * density, join = StrokeJoin.Round))
        drawText(layout, topLeft = tl, drawStyle = Fill)
    }
}

private fun fillPath(path: Path, xs: FloatArray, ys: FloatArray) {
    path.reset(); path.moveTo(xs[0], ys[0])
    for (k in 1 until xs.size) path.lineTo(xs[k], ys[k])
    path.close()
}

private fun DrawScope.draw(op: DrawOp, path: Path) {
    when (op) {
        is PolyOp -> {
            fillPath(path, op.xs, op.ys)
            val brush: Brush? = op.fill2?.let { Brush.linearGradient(listOf(op.fill, it), Offset(op.g0x, op.g0y), Offset(op.g1x, op.g1y)) }
            if (brush != null) drawPath(path, brush) else drawPath(path, op.fill)
            if (op.stroke != null) drawPath(path, op.stroke, style = Stroke(op.strokeWidth, join = StrokeJoin.Round))
            else if (op.seam) { if (brush != null) drawPath(path, brush, style = Stroke(1f)) else drawPath(path, op.fill, style = Stroke(1f)) }
        }
        is SegOp -> {
            val a = Offset(op.ax, op.ay); val b = Offset(op.bx, op.by)
            drawLine(op.color, a, b, op.width, cap = if (op.color.alpha >= 0.99f) StrokeCap.Round else StrokeCap.Butt) // butt caps: no darker beads where translucent pieces overlap
            op.core?.let { c -> val o = Offset(-op.width * 0.12f, -op.width * 0.12f); drawLine(c, a + o, b + o, op.width * 0.38f, cap = StrokeCap.Round) }
        }
        is BallOp -> drawBall(Offset(op.cx, op.cy), op.r, op.color, op.hx, op.hy, op.glow)
    }
}

fun Color.darker(f: Float = 0.6f) = Color(red * f, green * f, blue * f, alpha)
fun Color.lighter(f: Float = 0.5f) = Color(red + (1 - red) * f, green + (1 - green) * f, blue + (1 - blue) * f, alpha)

/** Glossy sphere: shaded body lit from (hx, hy), specular spot, darker rim; [glow] adds a halo (suns, charges). */
fun DrawScope.drawBall(c: Offset, r: Float, color: Color, hx: Float = -0.35f, hy: Float = -0.35f, glow: Boolean = false) {
    if (r <= 0.5f) return
    if (glow && color.alpha < 0.5f) { // halo only (atmosphere)
        drawCircle(Brush.radialGradient(0.0f to color.copy(alpha = 0.9f), 0.62f to color, 1f to color.copy(alpha = 0f), center = c, radius = r * 1.6f), r * 1.6f, c)
        return
    }
    if (glow) drawCircle(Brush.radialGradient(listOf(color.copy(alpha = 0.55f), color.copy(alpha = 0f)), c, r * 2.8f), r * 2.8f, c)
    val hl = c + Offset(hx * r, hy * r)
    drawCircle(Brush.radialGradient(listOf(color.lighter(0.55f), color, color.darker(0.42f)), center = hl, radius = r * 1.65f), r, c)
    drawCircle(Brush.radialGradient(listOf(Color.White.copy(alpha = 0.8f), Color.White.copy(alpha = 0f)), center = hl, radius = r * 0.5f), r * 0.5f, hl)
    drawCircle(color.darker(0.45f).copy(alpha = 0.35f), r, c, style = Stroke(max(1f, r * 0.05f)))
}

/** Simple 3D vector diagram (used by the vector calculator). */
@Composable
fun VectorsView(vectors: List<DoubleArray>, labels: List<String>) {
    val colors = listOf(Color(0xFFE53935), Color(0xFF1E88E5), Color(0xFFFFB300), Color(0xFF43A047))
    val maxLen = vectors.maxOf { sqrt(it.sumOf { x -> x * x }) }.coerceAtLeast(1e-9)
    val k = 2.0 / maxLen
    val state = rememberViewState(7.0, autoRotate = true)
    Viewport3D(
        Scene(arrows = vectors.mapIndexed { i, v -> SceneArrow(V3.ZERO, V3(v[0] * k, v[1] * k, v[2] * k), colors[i % colors.size], labels.getOrNull(i)) }, axes = 2.4),
        state, height = 260.dp
    )
}

/** Spoken (and optionally shown) description of a scene: the screen it belongs to, what it contains, and how to move it. */
@Composable
fun sceneDescription(scene: Scene): String {
    val s = remember(scene) { com.nibrascode.mathphysics.ui.common.A11y.summarize(scene) }
    val title = com.nibrascode.mathphysics.ui.common.LocalScreenTitle.current
    val parts = ArrayList<String>()
    parts += if (title.isNotBlank()) stringResource(R.string.a11y_scene_title, title) else stringResource(R.string.a11y_scene)
    parts += stringResource(R.string.a11y_scene_counts, s.solids, s.curves, s.arrows, s.points)
    if (s.labels.isNotEmpty()) parts += stringResource(R.string.a11y_scene_labels, s.labels.joinToString(", "))
    if (s.space) parts += stringResource(R.string.a11y_scene_space)
    parts += stringResource(R.string.td_rotate_hint)
    return parts.joinToString(". ")
}
