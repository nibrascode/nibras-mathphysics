package com.nibrascode.mathphysics.ui.sim

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nibrascode.mathphysics.R
import com.nibrascode.mathphysics.engine.core.Exactness
import com.nibrascode.mathphysics.engine.sim.*
import com.nibrascode.mathphysics.ui.common.*
import com.nibrascode.mathphysics.ui.three.*
import kotlin.math.*

private data class SimDef(val id: String, val title: Int, val icon: ImageVector, val lab: Boolean = false)

private val SIMS = listOf(
    SimDef("projectile", R.string.sim_projectile, Icons.Default.SportsBaseball),
    SimDef("free_fall", R.string.sim_free_fall, Icons.Default.ArrowDownward),
    SimDef("newton", R.string.sim_newton, Icons.Default.Landslide),
    SimDef("pendulum", R.string.sim_pendulum, Icons.Default.Timelapse),
    SimDef("spring", R.string.sim_spring, Icons.Default.LinearScale),
    SimDef("circuits", R.string.sim_circuits, Icons.Default.ElectricBolt),
    SimDef("waves", R.string.sim_waves, Icons.Default.Waves),
    SimDef("planetary", R.string.sim_planetary, Icons.Default.Public),
    SimDef("lens", R.string.sim_lens, Icons.Default.Lens),
    SimDef("incline_lab", R.string.sim_incline_lab, Icons.Default.Terrain, lab = true),
    SimDef("collisions", R.string.sim_collisions, Icons.Default.SportsHockey, lab = true),
    SimDef("heat", R.string.sim_heat, Icons.Default.Thermostat, lab = true),
)

@Composable
fun SimsHome() {
    val env = LocalEnv.current
    ToolScaffold(stringResource(R.string.sim_title)) {
        SIMS.forEachIndexed { i, s ->
            if (s.lab && (i == 0 || !SIMS[i - 1].lab)) {
                SectionTitle(stringResource(R.string.lab_section))
                Text(stringResource(R.string.lab_section_desc), style = MaterialTheme.typography.bodySmall)
            }
            ElevatedCard(Modifier.fillMaxWidth().clickable { env.navigate("sim/${s.id}") }) {
                Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(s.icon, null, tint = MaterialTheme.colorScheme.primary); Spacer(Modifier.width(16.dp))
                    Text(stringResource(s.title), style = MaterialTheme.typography.titleMedium)
                }
            }
        }
    }
}

@Composable
fun SimScreen(id: String) {
    val s = SIMS.firstOrNull { it.id == id } ?: SIMS[0]
    FavoriteScreen("sim:${s.id}") { ToolScaffold(stringResource(s.title)) {
        when (s.id) {
            "projectile" -> ProjectileSim(); "free_fall" -> FreeFallSim(); "newton" -> InclineSim(); "pendulum" -> PendulumSim()
            "spring" -> SpringSim(); "circuits" -> CircuitSim(); "waves" -> WaveSim(); "planetary" -> PlanetSim()
            "incline_lab" -> InclineLab(); "collisions" -> CollisionLab(); "heat" -> HeatLab(); else -> LensSim()
        }
    } }
}

fun simTitle(id: String): Int? = SIMS.firstOrNull { it.id == id }?.title

// ------------------------------------------------------------------ drawing helpers
/** Maps world coordinates (metres, y up) to the canvas with equal scale on both axes. */
class World(val x0: Double, val x1: Double, val y0: Double, val y1: Double, w: Float, h: Float, pad: Float = 24f) {
    val s = min((w - 2 * pad) / (x1 - x0), (h - 2 * pad) / (y1 - y0)).toFloat()
    private val ox = pad + ((w - 2 * pad) - ((x1 - x0) * s).toFloat()) / 2
    private val oy = h - pad - ((h - 2 * pad) - ((y1 - y0) * s).toFloat()) / 2
    fun p(x: Double, y: Double) = Offset(ox + ((x - x0) * s).toFloat(), oy - ((y - y0) * s).toFloat())
}

@Composable
fun SimCanvas(height: Dp = 260.dp, draw: InkDrawScope.() -> Unit) {
    val bg = MaterialTheme.colorScheme.surfaceContainerHighest
    val ink = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.85f)
    val dark = com.nibrascode.mathphysics.ui.theme.LocalDarkTheme.current
    Canvas(Modifier.fillMaxWidth().height(height).clip(RoundedCornerShape(16.dp)).background(Brush.verticalGradient(listOf(Color(0xFFBFDDF5).copy(alpha = if (dark) 0.10f else 0.35f), bg)))) {
        InkDrawScope(this, ink).draw()
    }
}

/** DrawScope for 2D figures plus [ink], the theme's foreground colour for strings, rods, pivots and wires (light on dark). */
class InkDrawScope(scope: DrawScope, val ink: Color) : DrawScope by scope

/** Scale for hand-tuned pixel sizes so strokes and balls look the same on every screen density. */
val DrawScope.u: Float get() = density * 0.75f

fun DrawScope.ball(c: Offset, r: Float, color: Color) = drawBall(c, r * u, color)

fun DrawScope.arrow(from: Offset, to: Offset, color: Color, widthIn: Float = 4f) {
    val width = widthIn * u
    val d = to - from; val len = d.getDistance(); if (len < 2f) return
    val u = d / len; val n = Offset(-u.y, u.x); val hl = min(14f * this.u, len * 0.4f)
    drawLine(color, from, to - u * (hl * 0.6f), width, cap = StrokeCap.Round)
    val path = Path().apply { moveTo(to.x, to.y); val b = to - u * hl; lineTo(b.x + n.x * hl * 0.5f, b.y + n.y * hl * 0.5f); lineTo(b.x - n.x * hl * 0.5f, b.y - n.y * hl * 0.5f); close() }
    drawPath(path, color)
}

fun DrawScope.ground(yPx: Float) {
    drawRect(Brush.verticalGradient(listOf(Color(0xFF7CB342), Color(0xFF558B2F)), startY = yPx, endY = size.height), Offset(0f, yPx), Size(size.width, size.height - yPx))
}

/** Zig-zag coil spring between two points. */
fun DrawScope.coil(a: Offset, b: Offset, coils: Int, width: Float, color: Color) {
    val d = b - a; val len = d.getDistance(); if (len < 1f) return
    val u = d / len; val n = Offset(-u.y, u.x)
    val path = Path(); path.moveTo(a.x, a.y)
    val lead = len * 0.08f
    val p0 = a + u * lead; path.lineTo(p0.x, p0.y)
    val seg = (len - 2 * lead) / (coils * 2)
    for (i in 0 until coils * 2) { val p = p0 + u * (seg * (i + 0.5f)) + n * (if (i % 2 == 0) width else -width); path.lineTo(p.x, p.y) }
    val p1 = b - u * lead; path.lineTo(p1.x, p1.y); path.lineTo(b.x, b.y)
    drawPath(path, color, style = Stroke(3.5f * this.u, join = StrokeJoin.Round))
}

fun DrawScope.block(center: Offset, w: Float, h: Float, color: Color, angleDeg: Float = 0f) {
    rotate(angleDeg, center) {
        drawRoundRect(Brush.linearGradient(listOf(color.lighter(0.4f), color.darker(0.7f)), center - Offset(w / 2, h / 2), center + Offset(w / 2, h / 2)),
            center - Offset(w / 2, h / 2), Size(w, h), androidx.compose.ui.geometry.CornerRadius(6f))
    }
}

@Composable
private fun Outputs(exactness: Exactness? = null, content: @Composable ColumnScope.() -> Unit) = ResultCard(stringResource(R.string.label_results), exactness, content)

fun Float.d(): Double = toString().toDouble()
fun Double.d(): Double = this
fun Int.d(): Double = toDouble()

private fun r1(x: Float) = (x * 10).roundToInt() / 10f
private fun r2(x: Float) = (x * 100).roundToInt() / 100f

// ------------------------------------------------------------------ projectile
@Composable
fun ProjectileSim() {
    val env = LocalEnv.current
    var v0 by rememberSaveable { mutableStateOf(20f) }
    var ang by rememberSaveable { mutableStateOf(45f) }
    var h0 by rememberSaveable { mutableStateOf(0f) }
    var g by rememberSaveable { mutableStateOf(9.81f) }
    var drag by rememberSaveable { mutableStateOf(0f) }
    val running = rememberPlaying()
    val ideal = remember(v0, ang, h0, g) { Projectile(v0.d(), Math.toRadians(ang.d()), h0.d(), g.d()) }
    val real = remember(v0, ang, h0, g, drag) { Projectile(v0.d(), Math.toRadians(ang.d()), h0.d(), g.d(), drag.d()).simulate(2e-3) }
    val idealPath = remember(ideal) { val T = ideal.flightTimeExact; (0..120).map { ideal.positionExact(T * it / 120) } }
    var t0 by remember(v0, ang, h0, g, drag) { mutableDoubleStateOf(-1.0) }
    val now = animatedTime(running.value)
    if (t0 < 0) t0 = now
    val T = real.flightTime
    val tc = (now - t0) % (T + 1.0)
    val t = tc.coerceAtMost(T)
    val sample = real.samples.minByOrNull { abs(it.t - t) }
    SectionTitle(stringResource(R.string.fig_live))
    val mode3d = rememberView3D()
    ViewModeToggle(mode3d)
    if (mode3d.value) {
        val view = rememberViewState(5.2, yaw = 0.3, pitch = 0.35)
        val ref = max(max(ideal.rangeExact, real.range), max(ideal.maxHeightExact, h0.d())) * 1.05 + 0.5
        Viewport3D(
            Scenes3D.projectile(
                idealPath.map { it.x to it.y }, if (drag > 0) real.samples.map { it.pos.x to it.pos.y } else null,
                sample?.let { it.pos.x to it.pos.y }, sample?.let { it.vel.x to it.vel.y }, v0.d(),
                h0.d(), Math.toRadians(ang.d()), ideal.rangeExact,
                ideal.vx0 * max(ideal.vy0, 0.0) / g.d(), ideal.maxHeightExact, ref,
                trail = real.samples.filter { it.t <= t && it.t >= t - 0.22 * T }.let { tr -> tr.filterIndexed { i, _ -> i % max(1, tr.size / 14) == 0 } + listOfNotNull(sample) }.map { it.pos.x to it.pos.y },
                impact = if (tc > T) real.range to (tc - T) / 1.0 else null,
            ), view, height = 300.dp, playing = running,
        )
    } else SimCanvas {
        val xMax = max(ideal.rangeExact, real.range) * 1.08 + 1; val yMax = max(ideal.maxHeightExact, h0.d()) * 1.2 + 1
        val w = World(-xMax * 0.05, xMax, -yMax * 0.08, yMax, size.width, size.height)
        val g0 = w.p(0.0, 0.0)
        ground(g0.y)
        if (h0 > 0) drawRect(Color(0xFF8D6E63), w.p(-xMax * 0.04, h0.d()), Size((xMax * 0.04 * w.s).toFloat(), h0 * w.s))
        // cannon
        val base = w.p(0.0, h0.d())
        rotate(-ang, base) { drawRoundRect(Color(0xFF455A64), base - Offset(4f, 7f), Size(36f, 14f), androidx.compose.ui.geometry.CornerRadius(5f)) }
        drawCircle(ink, 9f, base)
        val ip = Path().apply { idealPath.forEachIndexed { i, p -> val o = w.p(p.x, p.y); if (i == 0) moveTo(o.x, o.y) else lineTo(o.x, o.y) } }
        drawPath(ip, Color(0xFF1E88E5), style = Stroke(2.5f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f))))
        if (drag > 0) {
            val rp = Path().apply { real.samples.forEachIndexed { i, s -> val o = w.p(s.pos.x, s.pos.y); if (i == 0) moveTo(o.x, o.y) else lineTo(o.x, o.y) } }
            drawPath(rp, Color(0xFFE53935), style = Stroke(3f))
        }
        sample?.let { s ->
            val o = w.p(s.pos.x, s.pos.y)
            ball(o, 10f, Color(0xFFFF7043))
            arrow(o, o + Offset((s.vel.x * 2).toFloat(), (-s.vel.y * 2).toFloat()), Color(0xFF6A1B9A), 3f)
        }
    }
    PlayPause(running) { t0 = now }
    SectionTitle(stringResource(R.string.fig_adjust))
    LabeledSlider(stringResource(R.string.p_speed) + " (m/s)", v0, 1f..60f, env.fmt(v0.d())) { v0 = r1(it) }
    LabeledSlider(stringResource(R.string.p_angle), ang, 1f..89f, "${ang.roundToInt()}°") { ang = it.roundToInt().toFloat() }
    LabeledSlider(stringResource(R.string.p_height) + " (m)", h0, 0f..50f, env.fmt(h0.d())) { h0 = r1(it) }
    LabeledSlider(stringResource(R.string.p_gravity) + " (m/s²)", g, 1.6f..25f, env.fmt(g.d())) { g = r2(it) }
    LabeledSlider(stringResource(R.string.p_drag) + " k (1/m)", drag, 0f..0.1f, env.fmt(drag.d())) { drag = (it * 1000).roundToInt() / 1000f }
    Outputs {
        Text(stringResource(R.string.o_no_drag), style = MaterialTheme.typography.labelLarge, color = Color(0xFF1E88E5))
        ValueRow(stringResource(R.string.o_range), "${env.fmt(ideal.rangeExact)} m")
        ValueRow(stringResource(R.string.o_max_height), "${env.fmt(ideal.maxHeightExact)} m")
        ValueRow(stringResource(R.string.o_flight_time), "${env.fmt(ideal.flightTimeExact)} s")
        if (drag > 0) {
            Text(stringResource(R.string.o_with_drag), style = MaterialTheme.typography.labelLarge, color = Color(0xFFE53935))
            ValueRow(stringResource(R.string.o_range), "${env.fmt(real.range)} m")
            ValueRow(stringResource(R.string.o_max_height), "${env.fmt(real.maxHeight)} m")
            ValueRow(stringResource(R.string.o_flight_time), "${env.fmt(real.flightTime)} s")
        }
        sample?.let { ValueRow("t, x, y", "${env.fmt(it.t)} s, ${env.fmt(it.pos.x)} m, ${env.fmt(it.pos.y)} m") }
    }
}

// ------------------------------------------------------------------ free fall
@Composable
fun FreeFallSim() {
    val env = LocalEnv.current
    var h by rememberSaveable { mutableStateOf(45f) }
    var g by rememberSaveable { mutableStateOf(9.81f) }
    var drag by rememberSaveable { mutableStateOf(0f) }
    val running = remember { mutableStateOf(true) }
    val ff = remember(h, g, drag) { FreeFall(h.d(), g.d(), drag.d()) }
    val T = remember(ff) { ff.fallTime }
    var t0 by remember(h, g, drag) { mutableDoubleStateOf(-1.0) }
    val now = animatedTime(running.value)
    if (t0 < 0) t0 = now
    val t = ((now - t0) % (T + 1.0)).coerceAtMost(T)
    val y = ff.height(t)
    SectionTitle(stringResource(R.string.fig_live))
    Row {
        SimCanvas(height = 280.dp) {
            val w = World(-h * 0.6, h * 0.6, -h * 0.05, h * 1.08, size.width, size.height)
            val g0 = w.p(0.0, 0.0); ground(g0.y)
            // tower
            val top = w.p(-h * 0.35, h.d()); val tw = (h * 0.22 * w.s).toFloat()
            drawRect(Brush.horizontalGradient(listOf(Color(0xFF9E9E9E), Color(0xFF616161)), top.x, top.x + tw), top, Size(tw, g0.y - top.y))
            for (k in 1 until 10) { val yy = top.y + (g0.y - top.y) * k / 10; drawLine(Color(0xFF424242), Offset(top.x, yy), Offset(top.x + tw, yy), 1f) }
            val r = (h * 0.035 * w.s).toFloat().coerceIn(6f, 16f)
            val o = w.p(0.0, y); ball(o + Offset(0f, -r), r, Color(0xFFFF7043))
            arrow(o + Offset(r * 1.6f, -r), o + Offset(r * 1.6f, -r + (ff.velocity(t) * 1.5).toFloat()), Color(0xFF6A1B9A), 3f)
        }
    }
    PlayPause(running) { t0 = now }
    LabeledSlider(stringResource(R.string.p_height) + " (m)", h, 1f..200f, env.fmt(h.d())) { h = it.roundToInt().toFloat() }
    LabeledSlider(stringResource(R.string.p_gravity) + " (m/s²)", g, 1.6f..25f, env.fmt(g.d())) { g = r2(it) }
    LabeledSlider(stringResource(R.string.p_drag) + " k (1/m)", drag, 0f..0.05f, env.fmt(drag.d())) { drag = (it * 1000).roundToInt() / 1000f }
    Outputs(Exactness.EXACT) {
        ValueRow(stringResource(R.string.o_flight_time), "${env.fmt(T)} s")
        ValueRow(stringResource(R.string.o_impact_speed), "${env.fmt(ff.velocity(T))} m/s")
        if (drag > 0) ValueRow(stringResource(R.string.o_terminal), "${env.fmt(ff.terminalVelocity)} m/s")
        ValueRow("t, h, v", "${env.fmt(t)} s, ${env.fmt(y)} m, ${env.fmt(ff.velocity(t))} m/s")
    }
    LinePlot(listOf((0..100).map { val tt = T * it / 100; tt to ff.velocity(tt) }), points = listOf(t to ff.velocity(t)), height = 160.dp)
}

// ------------------------------------------------------------------ incline (Newton)
@Composable
fun InclineSim() {
    val env = LocalEnv.current
    var m by rememberSaveable { mutableStateOf(2f) }
    var ang by rememberSaveable { mutableStateOf(30f) }
    var muS by rememberSaveable { mutableStateOf(0.4f) }
    var muK by rememberSaveable { mutableStateOf(0.3f) }
    var f by rememberSaveable { mutableStateOf(0f) }
    val running = remember { mutableStateOf(true) }
    val b = remember(m, ang, muS, muK, f) { InclineBlock(m.d(), Math.toRadians(ang.d()), muS.d(), max(0f, min(muK, muS)).d(), f.d()) }
    var t0 by remember(m, ang, muS, muK, f) { mutableDoubleStateOf(-1.0) }
    val now = animatedTime(running.value)
    if (t0 < 0) t0 = now
    val L = 10.0
    val tEnd = if (b.acceleration == 0.0) 1.0 else sqrt(2 * (L * 0.45) / abs(b.acceleration))
    val t = ((now - t0) % (tEnd + 0.8)).coerceAtMost(tEnd)
    val s = (L / 2 + b.position(t)).coerceIn(0.5, L - 0.5)
    SectionTitle(stringResource(R.string.fig_live))
    SimCanvas {
        val th = Math.toRadians(ang.d())
        val w = World(-0.5, L * cos(th) + 0.5, -0.4, max(L * sin(th), 3.0) + 1.0, size.width, size.height)
        val a = w.p(0.0, 0.0); val c = w.p(L * cos(th), 0.0); val top = w.p(L * cos(th), L * sin(th))
        ground(a.y)
        drawPath(Path().apply { moveTo(a.x, a.y); lineTo(c.x, c.y); lineTo(top.x, top.y); close() }, Brush.linearGradient(listOf(Color(0xFFBCAAA4), Color(0xFF8D6E63)), a, top))
        val bw = 1.4 * sqrt(m / 2.0).coerceIn(0.6, 1.6); val bh = bw * 0.6
        val cx = s * cos(th) - sin(th) * bh / 2; val cy = s * sin(th) + cos(th) * bh / 2
        val o = w.p(cx, cy)
        block(o, (bw * w.s).toFloat(), (bh * w.s).toFloat(), Color(0xFF1E88E5), -ang)
        val k = w.s * 0.08f
        fun vec(fx: Double, fy: Double) = o + Offset((fx * k).toFloat(), (-fy * k).toFloat())
        arrow(o, vec(0.0, -b.weight), Color(0xFF6D4C41))                                   // weight
        arrow(o, vec(-sin(th) * b.normal, cos(th) * b.normal), Color(0xFF43A047))           // normal
        if (abs(b.friction) > 1e-9) arrow(o, vec(cos(th) * b.friction, sin(th) * b.friction), Color(0xFFE53935))
        if (f != 0f) arrow(o, vec(cos(th) * f, sin(th) * f), Color(0xFFFFB300))
    }
    PlayPause(running) { t0 = now }
    LabeledSlider(stringResource(R.string.p_mass) + " (kg)", m, 0.5f..20f, env.fmt(m.d())) { m = r1(it) }
    LabeledSlider(stringResource(R.string.p_angle), ang, 0f..70f, "${ang.roundToInt()}°") { ang = it.roundToInt().toFloat() }
    LabeledSlider(stringResource(R.string.p_mu_s), muS, 0f..1f, env.fmt(muS.d())) { muS = r2(it) }
    LabeledSlider(stringResource(R.string.p_mu_k), muK, 0f..1f, env.fmt(muK.d())) { muK = r2(it) }
    LabeledSlider(stringResource(R.string.p_force) + " (N)", f, -100f..100f, env.fmt(f.d())) { f = it.roundToInt().toFloat() }
    Outputs(Exactness.EXACT) {
        ValueRow(stringResource(R.string.o_normal), "${env.fmt(b.normal)} N")
        ValueRow(stringResource(R.string.o_friction), "${env.fmt(abs(b.friction))} N")
        ValueRow(stringResource(R.string.o_acceleration), "${env.fmt(b.acceleration)} m/s²")
        if (!b.moves) Text(stringResource(R.string.o_static), style = MaterialTheme.typography.bodySmall)
        if (muK > muS) Text(stringResource(R.string.sim_mu_note), style = MaterialTheme.typography.bodySmall)
        Text(stringResource(R.string.sim_force_legend), style = MaterialTheme.typography.bodySmall)
    }
}

// ------------------------------------------------------------------ pendulum
@Composable
fun PendulumSim() {
    val env = LocalEnv.current
    var len by rememberSaveable { mutableStateOf(1.5f) }
    var th0 by rememberSaveable { mutableStateOf(40f) }
    var damp by rememberSaveable { mutableStateOf(0f) }
    var g by rememberSaveable { mutableStateOf(9.81f) }
    val running = remember { mutableStateOf(true) }
    val p = remember(len, th0, damp, g) { Pendulum(len.d(), Math.toRadians(th0.d()), g.d(), damp.d()) }
    var st by remember(p) { mutableStateOf(doubleArrayOf(p.theta0, 0.0)) }
    var time by remember(p) { mutableDoubleStateOf(0.0) }
    val hist = remember(p) { mutableStateListOf<Pair<Double, Double>>() }
    LaunchedEffect(p, running.value) {
        if (!running.value) return@LaunchedEffect
        var last = withFrameNanos { it }
        val f = { _: Double, y: DoubleArray -> doubleArrayOf(y[1], -p.g / p.length * sin(y[0]) - p.damping * y[1]) }
        while (true) withFrameNanos { now ->
            val dt = ((now - last) / 1e9).coerceAtMost(0.05); last = now
            var y = st; repeat(10) { y = rk4(y, time, dt / 10, f) }
            st = y; time += dt
            hist.add(time to Math.toDegrees(y[0])); if (hist.size > 600) hist.removeAt(0)
        }
    }
    SectionTitle(stringResource(R.string.fig_live))
    SimCanvas(height = 280.dp) {
        val w = World(-3.2, 3.2, -3.4, 0.4, size.width, size.height)
        val piv = w.p(0.0, 0.0)
        drawRect(Color(0xFF6D4C41), piv - Offset(50f, 8f), Size(100f, 8f))
        val arcR = len * w.s
        drawArc(Color(0xFF90A4AE), 90f - th0, 2 * th0, false, piv - Offset(arcR, arcR), Size(2 * arcR, 2 * arcR), style = Stroke(1.5f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f))))
        val bob = w.p(len * sin(st[0]), -len * cos(st[0]))
        drawLine(ink, piv, bob, 2.5f)
        ball(bob, 16f, Color(0xFFFFB300))
    }
    PlayPause(running) { st = doubleArrayOf(p.theta0, 0.0); time = 0.0; hist.clear() }
    LabeledSlider(stringResource(R.string.p_length) + " (m)", len, 0.2f..3f, env.fmt(len.d())) { len = r1(it) }
    LabeledSlider(stringResource(R.string.p_amplitude), th0, 1f..175f, "${th0.roundToInt()}°") { th0 = it.roundToInt().toFloat() }
    LabeledSlider(stringResource(R.string.p_damping) + " (1/s)", damp, 0f..1f, env.fmt(damp.d())) { damp = r2(it) }
    LabeledSlider(stringResource(R.string.p_gravity) + " (m/s²)", g, 1.6f..25f, env.fmt(g.d())) { g = r2(it) }
    Outputs {
        ValueRow(stringResource(R.string.o_period_small), "${env.fmt(p.smallAnglePeriod)} s")
        ValueRow(stringResource(R.string.o_period_exact), "${env.fmt(p.exactPeriod)} s")
        ValueRow("θ, ω", "${env.fmt(Math.toDegrees(st[0]))}°, ${env.fmt(st[1])} rad/s")
        ValueRow(stringResource(R.string.o_energy) + " / m", "${env.fmt(p.energy(st[0], st[1]))} J/kg")
    }
    if (hist.size > 2) LinePlot(listOf(hist.toList()), height = 150.dp)
}

// ------------------------------------------------------------------ spring
@Composable
fun SpringSim() {
    val env = LocalEnv.current
    var m by rememberSaveable { mutableStateOf(1f) }
    var k by rememberSaveable { mutableStateOf(20f) }
    var c by rememberSaveable { mutableStateOf(0.5f) }
    var x0 by rememberSaveable { mutableStateOf(0.3f) }
    val running = remember { mutableStateOf(true) }
    val osc = remember(m, k, c, x0) { SpringOscillator(m.d(), k.d(), c.d(), x0.d()) }
    var t0 by remember(osc) { mutableDoubleStateOf(-1.0) }
    val now = animatedTime(running.value)
    if (t0 < 0) t0 = now
    val t = now - t0
    val x = osc.position(t)
    SectionTitle(stringResource(R.string.fig_live))
    SimCanvas(height = 200.dp) {
        val w = World(-0.2, 2.4, -0.6, 0.6, size.width, size.height)
        val wall = w.p(0.0, 0.0)
        drawRect(Brush.horizontalGradient(listOf(Color(0xFF757575), Color(0xFFBDBDBD))), Offset(wall.x - 14, wall.y - 70), Size(14f, 140f))
        val eq = 1.2; val bw = 0.35 * m.d().pow(1.0 / 3)
        val bx = eq + x
        drawLine(Color(0xFF8D6E63), Offset(0f, wall.y + (bw / 2 * w.s).toFloat()), Offset(size.width, wall.y + (bw / 2 * w.s).toFloat()), 3f)
        drawLine(Color(0xFF1E88E5).copy(alpha = 0.4f), w.p(eq, -0.5), w.p(eq, 0.5), 1.5f)
        coil(wall, w.p(bx - bw / 2, 0.0), 12, (0.08 * w.s).toFloat(), Color(0xFF78909C))
        block(w.p(bx, 0.0), (bw * w.s).toFloat(), (bw * w.s).toFloat(), Color(0xFFE53935))
    }
    PlayPause(running) { t0 = now }
    LabeledSlider(stringResource(R.string.p_mass) + " (kg)", m, 0.1f..5f, env.fmt(m.d())) { m = r1(it) }
    LabeledSlider(stringResource(R.string.p_stiffness) + " (N/m)", k, 1f..100f, env.fmt(k.d())) { k = it.roundToInt().toFloat() }
    LabeledSlider(stringResource(R.string.p_damping) + " c (kg/s)", c, 0f..20f, env.fmt(c.d())) { c = r1(it) }
    LabeledSlider(stringResource(R.string.p_amplitude) + " x₀ (m)", x0, -0.8f..0.8f, env.fmt(x0.d())) { x0 = r2(it) }
    Outputs(Exactness.EXACT) {
        ValueRow(stringResource(R.string.o_period), "${env.fmt(osc.period)} s")
        ValueRow(stringResource(R.string.o_regime), stringResource(regimeLabel(osc.regime)) + "  (ζ = ${env.fmt(osc.zeta)})")
        ValueRow("x(t), v(t)", "${env.fmt(x)} m, ${env.fmt(osc.velocity(t))} m/s")
        ValueRow(stringResource(R.string.o_energy), "${env.fmt(osc.energy(t))} J")
    }
    val span = 3 * osc.period
    LinePlot(listOf((0..200).map { val tt = span * it / 200; tt to osc.position(tt) }), points = listOf((t % span) to osc.position(t % span)), height = 150.dp)
}

// ------------------------------------------------------------------ circuits
@Composable
fun CircuitSim() {
    val env = LocalEnv.current
    var mode by rememberSaveable { mutableStateOf(0) }
    var r by rememberSaveable { mutableStateOf(1000f) }
    var cuF by rememberSaveable { mutableStateOf(100f) }
    var lmH by rememberSaveable { mutableStateOf(100f) }
    var v by rememberSaveable { mutableStateOf(9f) }
    var f by rememberSaveable { mutableStateOf(50f) }
    val running = remember { mutableStateOf(true) }
    val c = cuF * 1e-6; val l = lmH * 1e-3
    ChipRow(listOf(0, 1), mode, { stringResource(if (it == 0) R.string.sim_rc else R.string.sim_rlc) }) { mode = it }
    val now = animatedTime(running.value)
    var t0 by remember(mode, r, cuF, v) { mutableDoubleStateOf(-1.0) }
    if (t0 < 0) t0 = now
    val rc = Circuits.RC(r.d(), c, v.d())
    val rlc = Circuits.RlcAc(r.d(), l, c, v.d(), f.d())
    // simulation time scaled so that one RC charge (5τ) lasts about 4 s on screen
    val simT = (now - t0) * (5 * rc.tau / 4.0)
    val tc = simT % (6 * rc.tau)
    val current = if (mode == 0) rc.current(tc) else rlc.current
    val vc = rc.charging(tc)
    SectionTitle(stringResource(R.string.fig_live))
    SimCanvas(height = 220.dp) {
        val pad = 40f; val left = pad; val right = size.width - pad; val top = 40f; val bottom = size.height - 40f
        val wire = Color(0xFF455A64)
        val corners = listOf(Offset(left, bottom), Offset(left, top), Offset(right, top), Offset(right, bottom))
        for (i in 0 until 4) drawLine(wire, corners[i], corners[(i + 1) % 4], 3f * u)
        // source on the left
        val sy = (top + bottom) / 2
        drawRect(Color(0xFFF5F5F5).copy(alpha = 0.0f), Offset(left - 20, sy - 30), Size(40f, 60f))
        if (mode == 0) {
            drawLine(Color(0xFFE53935), Offset(left - 18, sy - 8), Offset(left + 18, sy - 8), 5f); drawLine(ink, Offset(left - 10, sy + 8), Offset(left + 10, sy + 8), 5f)
        } else {
            drawCircle(Color.White, 20f, Offset(left, sy)); drawCircle(wire, 20f, Offset(left, sy), style = Stroke(3f))
            drawPath(Path().apply { moveTo(left - 12, sy); for (i in 0..24) lineTo(left - 12 + i, sy - 8 * sin(i / 24f * 2 * PI).toFloat()) }, wire, style = Stroke(2f))
        }
        // resistor on top
        val rx = size.width * 0.35f
        drawRect(Color(0xFFFFF8E1), Offset(rx - 34, top - 10), Size(68f, 20f)); coil(Offset(rx - 34, top), Offset(rx + 34, top), 5, 8f, Color(0xFF6D4C41))
        // inductor
        if (mode == 1) { val lx = size.width * 0.62f; drawRect(Color(0xFFFFF8E1), Offset(lx - 30, top - 12), Size(60f, 24f)); for (i in 0 until 4) drawArc(Color(0xFFB87333), 180f, 180f, false, Offset(lx - 30 + i * 15, top - 8), Size(15f, 16f), style = Stroke(3f)) }
        // capacitor on the right, plates glow with charge
        val cyy = sy
        drawRect(Color(0xFFFFF8E1), Offset(right - 26, cyy - 10), Size(52f, 20f))
        val charge = if (mode == 0) (vc / v).toFloat() else (0.5f + 0.5f * sin(now * 2 * PI).toFloat())
        drawLine(Color(0xFFE53935).copy(alpha = 0.4f + 0.6f * charge), Offset(right - 24, cyy - 6), Offset(right + 24, cyy - 6), 6f)
        drawLine(Color(0xFF1E88E5).copy(alpha = 0.4f + 0.6f * charge), Offset(right - 24, cyy + 6), Offset(right + 24, cyy + 6), 6f)
        // moving charges: speed proportional to current
        val per = 2 * ((right - left) + (bottom - top))
        val speed = if (mode == 0) (current / (v / r)) else sin(now * 2 * PI) // relative
        val phase = ((if (mode == 0) simT / rc.tau else now) * 60 * speed).toFloat()
        for (i in 0 until 16) {
            var d = ((i * per / 16 + phase * 3) % per + per) % per
            val pos = when {
                d < bottom - top -> Offset(left, bottom - d)
                d < (bottom - top) + (right - left) -> Offset(left + (d - (bottom - top)), top)
                d < 2 * (bottom - top) + (right - left) -> Offset(right, top + (d - (bottom - top) - (right - left)))
                else -> Offset(right - (d - 2 * (bottom - top) - (right - left)), bottom)
            }
            drawCircle(Color(0xFFFFC107), 4.5f * u, pos)
        }
    }
    PlayPause(running) { t0 = now }
    LabeledSlider(stringResource(R.string.p_resistance) + " (Ω)", r, 10f..10000f, env.fmt(r.d())) { r = it.roundToInt().toFloat() }
    LabeledSlider(stringResource(R.string.p_capacitance) + " (µF)", cuF, 1f..1000f, env.fmt(cuF.d())) { cuF = it.roundToInt().toFloat() }
    if (mode == 1) {
        LabeledSlider(stringResource(R.string.p_inductance) + " (mH)", lmH, 1f..1000f, env.fmt(lmH.d())) { lmH = it.roundToInt().toFloat() }
        LabeledSlider(stringResource(R.string.p_frequency) + " (Hz)", f, 1f..1000f, env.fmt(f.d())) { f = it.roundToInt().toFloat() }
    }
    LabeledSlider(stringResource(R.string.p_voltage) + " (V)", v, 1f..24f, env.fmt(v.d())) { v = r1(it) }
    Outputs(Exactness.EXACT) {
        if (mode == 0) {
            ValueRow(stringResource(R.string.o_tau), "${env.fmt(rc.tau)} s")
            ValueRow("t", "${env.fmt(tc)} s")
            ValueRow(stringResource(R.string.o_capacitor_v), "${env.fmt(vc)} V")
            ValueRow(stringResource(R.string.o_current), "${env.fmt(rc.current(tc) * 1000)} mA")
        } else {
            ValueRow(stringResource(R.string.o_impedance), "${env.fmt(rlc.impedance)} Ω")
            ValueRow(stringResource(R.string.o_phase), "${env.fmt(Math.toDegrees(rlc.phase))}°")
            ValueRow(stringResource(R.string.o_current), "${env.fmt(rlc.current * 1000)} mA")
            ValueRow(stringResource(R.string.o_resonance), "${env.fmt(rlc.resonance)} Hz")
            ValueRow(stringResource(R.string.o_q), env.fmt(rlc.qFactor))
        }
    }
    if (mode == 0) LinePlot(listOf((0..100).map { val tt = 6 * rc.tau * it / 100; tt to rc.charging(tt) }), points = listOf(tc to vc), height = 150.dp)
    else {
        val f0 = rlc.resonance; val fmax = max(f0 * 3, f * 1.2)
        LinePlot(listOf((1..200).map { val ff = fmax * it / 200; ff to Circuits.RlcAc(r.d(), l, c, v.d(), ff).current * 1000 }), points = listOf(f.d() to rlc.current * 1000), height = 150.dp)
    }
}

// ------------------------------------------------------------------ waves
@Composable
fun WaveSim() {
    val env = LocalEnv.current
    var mode by rememberSaveable { mutableStateOf(0) }
    var a by rememberSaveable { mutableStateOf(1f) }
    var lam by rememberSaveable { mutableStateOf(2f) }
    var f1 by rememberSaveable { mutableStateOf(1f) }
    var f2 by rememberSaveable { mutableStateOf(1.2f) }
    val running = remember { mutableStateOf(true) }
    val t = animatedTime(running.value, 0.5)
    val w1 = Wave(a.d(), lam.d(), f1.d())
    val w2 = when (mode) { 1 -> Wave(a.d(), lam.d(), f1.d(), direction = -1); else -> Wave(a.d(), lam * f1 / f2.d(), f2.d()) }
    ChipRow(listOf(0, 1), mode, { stringResource(if (it == 0) R.string.sim_superposition else R.string.sim_standing) }) { mode = it }
    SectionTitle(stringResource(R.string.fig_live))
    SimCanvas(height = 240.dp) {
        val xMax = 10.0
        val w = World(0.0, xMax, -2.4 * a - 0.2, 2.4 * a + 0.2, size.width, size.height)
        drawLine(Color.Gray.copy(alpha = 0.5f), w.p(0.0, 0.0), w.p(xMax, 0.0), 1f)
        fun curve(fn: (Double) -> Double, col: Color, width: Float) {
            val p = Path(); for (i in 0..300) { val x = xMax * i / 300; val o = w.p(x, fn(x)); if (i == 0) p.moveTo(o.x, o.y) else p.lineTo(o.x, o.y) }
            drawPath(p, col, style = Stroke(width))
        }
        curve({ w1.y(it, t) }, Color(0xFF1E88E5).copy(alpha = 0.6f), 2f)
        curve({ w2.y(it, t) }, Color(0xFF43A047).copy(alpha = 0.6f), 2f)
        curve({ w1.y(it, t) + w2.y(it, t) }, Color(0xFFE53935), 4f)
        // a marked particle of the medium
        val px = 5.0; val o = w.p(px, w1.y(px, t) + w2.y(px, t)); ball(o, 8f, Color(0xFFFFB300))
    }
    PlayPause(running)
    LabeledSlider(stringResource(R.string.p_amplitude) + " (m)", a, 0.1f..2f, env.fmt(a.d())) { a = r1(it) }
    LabeledSlider(stringResource(R.string.p_wavelength) + " (m)", lam, 0.5f..6f, env.fmt(lam.d())) { lam = r1(it) }
    LabeledSlider(stringResource(R.string.p_frequency) + " (Hz)", f1, 0.1f..3f, env.fmt(f1.d())) { f1 = r1(it) }
    if (mode == 0) LabeledSlider(stringResource(R.string.p_wave2) + " (Hz)", f2, 0.1f..3f, env.fmt(f2.d())) { f2 = r1(it) }
    Outputs(Exactness.EXACT) {
        ValueRow(stringResource(R.string.o_speed), "v = λf = ${env.fmt(w1.speed)} m/s")
        if (mode == 0) ValueRow(stringResource(R.string.o_beat), "${env.fmt(Waves.beat(f1.d(), f2.d()))} Hz")
        else ValueRow(stringResource(R.string.sim_nodes), "x = k·λ/2 = ${env.fmt(lam / 2.0)}·k m")
        ValueRow(stringResource(R.string.o_period), "${env.fmt(1.0 / f1)} s")
    }
}

// ------------------------------------------------------------------ planetary orbit
@Composable
fun PlanetSim() {
    val env = LocalEnv.current
    var factor by rememberSaveable { mutableStateOf(1.15f) }
    var r0 by rememberSaveable { mutableStateOf(1f) }
    val running = remember { mutableStateOf(true) }
    val mu = 4 * PI * PI // AU³/yr² for the Sun
    val orbit = remember(factor, r0) { Orbit(mu, Vec2(r0.d(), 0.0), Vec2(0.0, factor * sqrt(mu / r0))) }
    val path = remember(orbit) { val T = if (orbit.bound) min(orbit.keplerPeriod, 40.0) else 4.0; orbit.simulate(T, T / 4000) }
    var t0 by remember(orbit) { mutableDoubleStateOf(-1.0) }
    val now = animatedTime(running.value)
    if (t0 < 0) t0 = now
    val simT = (now - t0) * 0.4 // years per second
    val span = path.last().t
    val tt = if (orbit.bound) simT % span else min(simT, span)
    val idx = path.indexOfFirst { it.t >= tt }.let { if (it < 0) path.size - 1 else it }
    val st = path[idx]
    SectionTitle(stringResource(R.string.fig_live))
    SimCanvas(height = 300.dp) {
        drawRect(Color(0xFF0D1B2A))
        val ext = (path.maxOf { max(abs(it.r.x), abs(it.r.y)) } * 1.1).coerceIn(0.5, 12.0)
        val w = World(-ext, ext, -ext, ext, size.width, size.height)
        for (i in 0 until 40) drawCircle(Color.White.copy(alpha = 0.5f), 1.2f, Offset((i * 97 % 1000) / 1000f * size.width, (i * 61 % 1000) / 1000f * size.height))
        val p = Path(); path.forEachIndexed { i, s -> val o = w.p(s.r.x, s.r.y); if (i == 0) p.moveTo(o.x, o.y) else p.lineTo(o.x, o.y) }
        drawPath(p, Color(0xFF4FC3F7).copy(alpha = 0.6f), style = Stroke(2f))
        val sun = w.p(0.0, 0.0)
        drawCircle(Brush.radialGradient(listOf(Color(0xFFFFF59D), Color(0xFFFFA000).copy(alpha = 0f)), sun, 40f), 40f, sun)
        ball(sun, 14f, Color(0xFFFFB300))
        val o = w.p(st.r.x, st.r.y)
        ball(o, 8f, Color(0xFF42A5F5))
        arrow(o, o + Offset((st.v.x * 4).toFloat(), (-st.v.y * 4).toFloat()), Color(0xFFA5D6A7), 2.5f)
    }
    PlayPause(running) { t0 = now }
    LabeledSlider(stringResource(R.string.p_orbit_speed), factor, 0.4f..1.6f, env.fmt(factor.d())) { factor = r2(it) }
    LabeledSlider(stringResource(R.string.sim_start_distance) + " (AU)", r0, 0.4f..3f, env.fmt(r0.d())) { r0 = r1(it) }
    Outputs {
        ValueRow(stringResource(R.string.p_eccentricity), env.fmt(orbit.eccentricity))
        if (orbit.bound) {
            ValueRow(stringResource(R.string.td_semi_major), "${env.fmt(orbit.semiMajorAxis)} AU")
            ValueRow(stringResource(R.string.o_kepler), "${env.fmt(orbit.keplerPeriod)} yr")
        } else Text(stringResource(R.string.o_unbound))
        ValueRow("r, v", "${env.fmt(st.r.norm)} AU, ${env.fmt(st.v.norm * 4.74047)} km/s")
        Text(stringResource(R.string.sim_escape_note), style = MaterialTheme.typography.bodySmall)
    }
}

// ------------------------------------------------------------------ thin lens
@Composable
fun LensSim() {
    val env = LocalEnv.current
    var f by rememberSaveable { mutableStateOf(10f) }
    var dO by rememberSaveable { mutableStateOf(25f) }
    var hO by rememberSaveable { mutableStateOf(4f) }
    val atFocus = abs(dO - f) < 1e-6
    val dI = if (atFocus) Double.POSITIVE_INFINITY else 1.0 / (1.0 / f - 1.0 / dO)
    val mag = -dI / dO
    SectionTitle(stringResource(R.string.fig_live))
    SimCanvas(height = 260.dp) {
        val xr = (maxOf(dO.d(), abs(f.d()), if (dI.isFinite()) min(abs(dI), 80.0) else 0.0) * 1.2).coerceIn(12.0, 90.0)
        val yr = maxOf(hO.d() * 1.6, if (dI.isFinite()) min(abs(mag * hO), 30.0) * 1.2 else 0.0, xr / 5)
        val w = World(-xr, xr, -yr, yr, size.width, size.height, 12f)
        val axisY = w.p(0.0, 0.0).y
        drawLine(Color.Gray, Offset(0f, axisY), Offset(size.width, axisY), 1.5f)
        // lens body
        val lh = yr * 0.85; val top = w.p(0.0, lh); val bot = w.p(0.0, -lh); val bulge = (if (f > 0) 1.6f else -1.0f) * 10f
        val lens = Path().apply {
            if (f > 0) { moveTo(top.x, top.y); quadraticTo(top.x + bulge * 2, axisY, bot.x, bot.y); quadraticTo(top.x - bulge * 2, axisY, top.x, top.y) }
            else { moveTo(top.x - 10, top.y); lineTo(top.x + 10, top.y); quadraticTo(top.x + 10 + bulge, axisY, bot.x + 10, bot.y); lineTo(bot.x - 10, bot.y); quadraticTo(bot.x - 10 - bulge, axisY, top.x - 10, top.y) }
            close()
        }
        drawPath(lens, Brush.horizontalGradient(listOf(Color(0xFFB3E5FC).copy(alpha = 0.5f), Color(0xFF4FC3F7).copy(alpha = 0.8f), Color(0xFFB3E5FC).copy(alpha = 0.5f)), top.x - 20, top.x + 20))
        drawPath(lens, Color(0xFF0288D1), style = Stroke(2f))
        listOf(-f.d(), f.d()).forEach { fx -> drawCircle(Color(0xFF6A1B9A), 5f, w.p(fx, 0.0)) }
        // object
        val ob = w.p(-dO.d(), 0.0); val ot = w.p(-dO.d(), hO.d())
        arrow(ob, ot, Color(0xFF2E7D32), 5f)
        val ray = Color(0xFFFFA000)
        if (!atFocus) {
            val hI = mag * hO
            val it = w.p(dI, hI); val ib = w.p(dI, 0.0)
            arrow(ib, it, if (dI > 0) Color(0xFFC62828) else Color(0xFFC62828).copy(alpha = 0.5f), 5f)
            // ray 1: parallel then through focus
            val l1 = w.p(0.0, hO.d())
            drawLine(ray, ot, l1, 2f)
            val slope1 = -hO / f.d()
            drawLine(ray, l1, w.p(xr, hO + slope1 * xr), 2f)
            if (dI < 0) drawLine(ray.copy(alpha = 0.5f), l1, it, 1.5f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 6f)))
            // ray 2: through centre
            val slope2 = hO / -dO.d()
            drawLine(ray, ot, w.p(xr, slope2 * xr), 2f)
            if (dI < 0) drawLine(ray.copy(alpha = 0.5f), w.p(0.0, 0.0), it, 1.5f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 6f)))
        } else {
            val l1 = w.p(0.0, hO.d()); drawLine(ray, ot, l1, 2f); drawLine(ray, l1, w.p(xr, hO - hO / f.d() * xr), 2f)
            drawLine(ray, ot, w.p(xr, -hO / dO.d() * xr), 2f)
        }
    }
    LabeledSlider(stringResource(R.string.p_focal) + " (cm)", f, -30f..30f, env.fmt(f.d())) { f = it.roundToInt().toFloat().let { v -> if (v == 0f) 1f else v } }
    LabeledSlider(stringResource(R.string.p_object_dist) + " (cm)", dO, 1f..55f, env.fmt(dO.d())) { dO = r1(it) }
    LabeledSlider(stringResource(R.string.p_height) + " (cm)", hO, 1f..8f, env.fmt(hO.d())) { hO = r1(it) }
    Outputs(Exactness.EXACT) {
        MathText("1/f = 1/d₀ + 1/dᵢ")
        if (atFocus) Text(stringResource(R.string.o_no_image)) else {
            ValueRow(stringResource(R.string.o_image_dist), "${env.fmt(dI)} cm")
            ValueRow(stringResource(R.string.o_magnification), env.fmt(mag))
            ValueRow(stringResource(R.string.sim_image_height), "${env.fmt(mag * hO)} cm")
            Text(stringResource(if (dI > 0) R.string.o_real_image else R.string.o_virtual_image))
        }
    }
}
