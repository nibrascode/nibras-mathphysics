package com.nibrascode.mathphysics.ui.physics

import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.unit.dp
import com.nibrascode.mathphysics.engine.three.Meshes
import com.nibrascode.mathphysics.engine.three.V3
import com.nibrascode.mathphysics.ui.sim.*
import com.nibrascode.mathphysics.ui.three.*
import kotlin.math.*

/**
 * Live figures for formulas where a picture helps. Figures redraw on every value change; the drawing scale
 * only jumps when a value leaves a comfortable band, so dragging a slider visibly grows/shrinks the object.
 */
object FormulaFigures {
    private val ids = setOf(
        "proj_range", "proj_hmax", "proj_time", "proj_height", "pendulum", "spring_period", "hooke", "thin_lens", "magnification",
        "ohm", "elec_power", "elec_power_r", "elec_power_v", "series2", "series3", "parallel2", "parallel3", "snell", "critical_angle",
        "wave_speed", "wave_period", "string_harmonic", "centripetal_acc", "centripetal_force", "angular_speed", "period_circular",
        "gravity_law", "orbital_speed", "escape_speed", "kepler3", "sphere_volume", "sphere_area", "cylinder_volume", "cylinder_area",
        "cone_volume", "cone_area", "cone_frustum", "torus_volume", "torus_area", "ellipsoid_volume", "cap_volume", "cube_volume", "box_volume", "box_diagonal", "pyramid_volume", "free_fall_h", "free_fall_v", "newton2", "weight", "incline_accel", "friction_flat",
    )
    /** Figures that also have a 3D scene; they show a 2D/3D switch and open in 3D. */
    private val ids3d = setOf(
        "proj_range", "proj_hmax", "proj_time", "proj_height", "pendulum", "spring_period", "hooke",
        "centripetal_acc", "centripetal_force", "angular_speed", "period_circular",
        "gravity_law", "orbital_speed", "escape_speed", "kepler3", "free_fall_h", "free_fall_v",
    )
    fun supports(id: String) = id in ids
    fun has3D(id: String) = id in ids3d

    @Composable
    fun Figure(id: String, v: Map<String, Double>) {
        if (id in ids3d) {
            val mode = rememberView3D()
            ViewModeToggle(mode)
            if (mode.value) Figure3D(id, v) else Figure2D(id, v)
        } else Figure2D(id, v)
    }

    @Composable
    private fun Figure3D(id: String, v: Map<String, Double>) {
        fun g(k: String, d: Double) = v[k]?.takeIf { it.isFinite() } ?: d
        when (id) {
            "proj_range", "proj_hmax", "proj_time", "proj_height" -> Projectile3D(g("v0", 10.0), g("theta", PI / 6), g("g", 9.80665), g("y0", 0.0))
            "pendulum" -> Pendulum3D(g("L", 1.0), g("g", 9.80665))
            "spring_period" -> Spring3D(g("m", 1.0), g("k", 20.0), null)
            "hooke" -> Spring3D(1.0, g("k", 20.0), g("x", 0.2))
            "centripetal_acc", "centripetal_force", "angular_speed", "period_circular" -> Circle3D(g("r", 1.0), g("v", g("omega", 1.0) * g("r", 1.0)))
            "gravity_law", "orbital_speed", "escape_speed", "kepler3" -> Orbit3DFig(g("r", g("a", 1.0)), id == "escape_speed")
            "free_fall_h", "free_fall_v" -> FreeFall3D(g("h", 5.0), g("g", 9.80665))
        }
    }

    @Composable
    private fun Figure2D(id: String, v: Map<String, Double>) {
        fun g(k: String, d: Double) = v[k]?.takeIf { it.isFinite() } ?: d
        when (id) {
            "proj_range", "proj_hmax", "proj_time", "proj_height" -> Projectile(g("v0", 10.0), g("theta", PI / 6), g("g", 9.80665), g("y0", 0.0))
            "pendulum" -> PendulumFig(g("L", 1.0), g("g", 9.80665))
            "spring_period" -> SpringFig(g("m", 1.0), g("k", 20.0), null)
            "hooke" -> SpringFig(1.0, g("k", 20.0), g("x", 0.2))
            "thin_lens", "magnification" -> LensFig(g("d_o", 0.3), g("d_i", Double.NaN), g("f", Double.NaN))
            "ohm", "elec_power", "elec_power_r", "elec_power_v" -> CircuitFig(listOf(g("R", g("V", 12.0) / max(g("I", 0.1), 1e-9))), false, g("I", g("V", 12.0) / g("R", 100.0)))
            "series2", "series3" -> CircuitFig(listOfNotNull(v["R1"], v["R2"], v["R3"]).ifEmpty { listOf(1.0) }, false, null)
            "parallel2", "parallel3" -> CircuitFig(listOfNotNull(v["R1"], v["R2"], v["R3"]).ifEmpty { listOf(1.0) }, true, null)
            "snell" -> SnellFig(g("n1", 1.0), g("n2", 1.5), g("theta1", PI / 6))
            "critical_angle" -> SnellFig(g("n1", 1.5), g("n2", 1.0), g("theta_c", 0.7))
            "wave_speed", "wave_period" -> WaveFig(g("lambda", 1.0), g("v", 1.0) / g("lambda", 1.0), 0)
            "string_harmonic" -> WaveFig(g("L", 1.0), g("f", 1.0), g("n", 1.0).roundToInt().coerceIn(1, 12))
            "centripetal_acc", "centripetal_force", "angular_speed", "period_circular" -> CircleFig(g("r", 1.0), g("v", g("omega", 1.0) * g("r", 1.0)))
            "gravity_law", "orbital_speed", "escape_speed", "kepler3" -> OrbitFig(g("r", g("a", 1.0)), id == "escape_speed")
            "sphere_volume", "sphere_area" -> SolidFig { s -> Meshes.parametric(64, 32, 0.0, 2 * PI, 0.0, PI) { a, b -> V3(sin(b) * cos(a), sin(b) * sin(a), cos(b)) * (g("r", 1.0) * s) } to g("r", 1.0) }
            "cylinder_volume", "cylinder_area" -> SolidFig { s -> Meshes.frustum(g("r", 1.0) * s, g("r", 1.0) * s, g("h", 2.0) * s, 64) to max(g("r", 1.0), g("h", 2.0) / 2) }
            "cone_volume" -> SolidFig { s -> Meshes.frustum(g("r", 1.0) * s, 0.0, g("h", 2.0) * s, 64) to max(g("r", 1.0), g("h", 2.0) / 2) }
            "cone_area" -> SolidFig { s -> Meshes.frustum(g("r", 1.0) * s, 0.0, g("h", 2.0) * s, 64) to max(g("r", 1.0), g("h", 2.0) / 2) }
            "cone_frustum" -> SolidFig { s -> Meshes.frustum(g("R", 1.5) * s, g("r", 0.8) * s, g("h", 2.0) * s, 64) to max(max(g("R", 1.5), g("r", 0.8)), g("h", 2.0) / 2) }
            "torus_volume", "torus_area" -> SolidFig { s ->
                val bigR = g("R", 2.0); val smallR = g("r", 0.6)
                Meshes.parametric(64, 32, 0.0, 2 * PI, 0.0, 2 * PI) { a, b -> V3((bigR + smallR * cos(b)) * cos(a), (bigR + smallR * cos(b)) * sin(a), smallR * sin(b)) * s } to (bigR + smallR)
            }
            "ellipsoid_volume" -> SolidFig { s -> Meshes.parametric(64, 32, 0.0, 2 * PI, 0.0, PI) { a, b -> V3(g("a", 1.5) * sin(b) * cos(a), g("b", 1.0) * sin(b) * sin(a), g("c", 0.7) * cos(b)) * s } to maxOf(g("a", 1.5), g("b", 1.0), g("c", 0.7)) }
            "cap_volume" -> SolidFig { s ->
                val rr = g("r", 1.0); val hh = g("h", 0.5).coerceIn(1e-6, 2 * rr)
                val lim = acos(((rr - hh) / rr).coerceIn(-1.0, 1.0))
                Meshes.parametric(64, 24, 0.0, 2 * PI, 0.0, lim) { a, b -> V3(rr * sin(b) * cos(a), rr * sin(b) * sin(a), rr * cos(b) - (rr - hh)) * s } to rr
            }
            "cube_volume" -> SolidFig(true) { s -> Meshes.box(g("a", 1.0) * s, g("a", 1.0) * s, g("a", 1.0) * s) to g("a", 1.0) / 2 }
            "box_volume", "box_diagonal" -> SolidFig(true) { s -> Meshes.box(g("a", 1.0) * s, g("b", 1.0) * s, g("c", 1.0) * s) to maxOf(g("a", 1.0), g("b", 1.0), g("c", 1.0)) / 2 }
            "pyramid_volume" -> SolidFig(true) { s -> val a = sqrt(g("A_b", 1.0).coerceAtLeast(0.0)); Meshes.pyramid(a * s, a * s, g("h", 1.0) * s) to max(a, g("h", 1.0)) / 2 }
            "free_fall_h", "free_fall_v" -> FreeFallFig(g("h", 5.0), g("g", 9.80665))
            "newton2", "weight", "friction_flat" -> BlockFig(g("m", 1.0), g("F", g("W", g("F_f", 10.0))), 0.0)
            "incline_accel" -> BlockFig(2.0, g("a", 1.0) * 2, g("theta", PI / 6))
        }
    }

    /** Remembers a reference magnitude and only re-anchors it when [x] drifts out of [ref/3, 2.5·ref]. */
    @Composable
    fun stableRef(x: Double): Double {
        var ref by remember { mutableStateOf(abs(x).coerceAtLeast(1e-12)) }
        val a = abs(x).coerceAtLeast(1e-12)
        if (a > ref * 2.5 || a < ref / 3) ref = a
        return ref
    }

    @Composable
    private fun Projectile(v0: Double, th: Double, g: Double, y0: Double) {
        val vy = v0 * sin(th); val vx = v0 * cos(th)
        val T = (vy + sqrt(max(0.0, vy * vy + 2 * g * y0))) / g
        val range = vx * T; val hmax = y0 + if (vy > 0) vy * vy / (2 * g) else 0.0
        val ref = stableRef(max(range, hmax))
        val t = animatedTime(true)
        val tt = if (T.isFinite() && T > 0) (t % (T + 0.6)).coerceAtMost(T) else 0.0
        SimCanvas(220.dp) {
            val w = World(-ref * 0.05, ref * 1.3, -ref * 0.05, ref * 0.75, size.width, size.height)
            ground(w.p(0.0, 0.0).y)
            val p = Path(); for (i in 0..80) { val s = T * i / 80; val o = w.p(vx * s, y0 + vy * s - g * s * s / 2); if (i == 0) p.moveTo(o.x, o.y) else p.lineTo(o.x, o.y) }
            drawPath(p, Color(0xFF1E88E5), style = Stroke(3f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 6f))))
            drawLine(Color(0xFF6D4C41), w.p(0.0, y0), w.p(range, 0.0).copy(y = w.p(0.0, y0).y), 0f)
            arrow(w.p(0.0, y0), w.p(vx * 0.15 * ref / max(v0, 1e-9), y0 + vy * 0.15 * ref / max(v0, 1e-9)), Color(0xFF6A1B9A), 4f)
            if (hmax.isFinite()) drawLine(Color(0xFFE53935).copy(alpha = 0.6f), w.p(vx * vy / g, 0.0), w.p(vx * vy / g, hmax), 2f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f)))
            ball(w.p(vx * tt, y0 + vy * tt - g * tt * tt / 2), 10f, Color(0xFFFF7043))
        }
    }

    @Composable
    private fun PendulumFig(len: Double, g: Double) {
        val ref = stableRef(len)
        val t = animatedTime(true)
        val T = 2 * PI * sqrt(len / g)
        val th = 0.45 * cos(2 * PI * t / T.coerceAtLeast(0.05))
        SimCanvas(220.dp) {
            val w = World(-ref * 1.6, ref * 1.6, -ref * 2.6, ref * 0.2, size.width, size.height)
            val piv = w.p(0.0, 0.0); drawRect(Color(0xFF6D4C41), piv - Offset(40f, 6f), Size(80f, 6f))
            val bob = w.p(len * sin(th), -len * cos(th)); drawLine(ink, piv, bob, 2.5f); ball(bob, 14f, Color(0xFFFFB300))
        }
    }

    @Composable
    private fun SpringFig(m: Double, k: Double, stretch: Double?) {
        val t = animatedTime(true)
        val T = 2 * PI * sqrt(m / k)
        val refM = stableRef(m)
        val x = stretch ?: (0.25 * cos(2 * PI * t / T.coerceAtLeast(0.05)))
        val refX = stableRef(max(abs(x), 0.25))
        SimCanvas(180.dp) {
            val w = World(-0.2, 2.6, -0.6, 0.6, size.width, size.height)
            val wall = w.p(0.0, 0.0)
            drawRect(Color(0xFF9E9E9E), Offset(wall.x - 12, wall.y - 60), Size(12f, 120f))
            val bw = 0.3 * (m / refM).pow(1.0 / 3).coerceIn(0.4, 1.8)
            val bx = 1.2 + x / refX * 0.5
            coil(wall, w.p(bx - bw / 2, 0.0), 10, (0.03 * w.s * (1 + sqrt(k) / 10)).toFloat().coerceAtMost(30f), Color(0xFF78909C))
            block(w.p(bx, 0.0), (bw * w.s).toFloat(), (bw * w.s).toFloat(), Color(0xFFE53935))
            if (stretch != null) arrow(w.p(bx + bw / 2, 0.0), w.p(bx + bw / 2 + 0.4 * sign(x), 0.0), Color(0xFF6A1B9A))
        }
    }

    @Composable
    private fun LensFig(dO: Double, dIin: Double, fIn: Double) {
        val f = if (fIn.isFinite()) fIn else if (dIin.isFinite()) 1 / (1 / dO + 1 / dIin) else 0.1
        val dI = if (dIin.isFinite()) dIin else 1 / (1 / f - 1 / dO)
        val ref = stableRef(max(abs(dO), abs(f)))
        SimCanvas(220.dp) {
            val xr = ref * 2.4
            val w = World(-xr, xr, -ref * 0.8, ref * 0.8, size.width, size.height, 8f)
            val ay = w.p(0.0, 0.0).y
            drawLine(Color.Gray, Offset(0f, ay), Offset(size.width, ay), 1.5f)
            val top = w.p(0.0, ref * 0.7); val bot = w.p(0.0, -ref * 0.7)
            val bul = if (f > 0) 22f else -14f
            val lens = Path().apply { moveTo(top.x, top.y); quadraticTo(top.x + bul, ay, bot.x, bot.y); quadraticTo(top.x - bul, ay, top.x, top.y); close() }
            drawPath(lens, Color(0xFF4FC3F7).copy(alpha = 0.6f)); drawPath(lens, Color(0xFF0288D1), style = Stroke(2f))
            listOf(-f, f).forEach { drawCircle(Color(0xFF6A1B9A), 5f, w.p(it, 0.0)) }
            val h = ref * 0.3
            arrow(w.p(-dO, 0.0), w.p(-dO, h), Color(0xFF2E7D32), 5f)
            if (dI.isFinite()) {
                val hi = -dI / dO * h
                arrow(w.p(dI, 0.0), w.p(dI, hi), Color(0xFFC62828).copy(alpha = if (dI > 0) 1f else 0.5f), 5f)
                drawLine(Color(0xFFFFA000), w.p(-dO, h), w.p(0.0, h), 2f); drawLine(Color(0xFFFFA000), w.p(0.0, h), w.p(xr, h - h / f * xr), 2f)
                drawLine(Color(0xFFFFA000), w.p(-dO, h), w.p(xr, -h / dO * xr), 2f)
            }
        }
    }

    @Composable
    private fun CircuitFig(rs: List<Double>, parallel: Boolean, current: Double?) {
        val t = animatedTime(true)
        val refI = stableRef(current ?: 1.0)
        SimCanvas(180.dp) {
            val l = 40f; val r = size.width - 40f; val top = 40f; val bottom = size.height - 30f
            val wire = Color(0xFF455A64)
            drawLine(wire, Offset(l, bottom), Offset(l, top), 3f); drawLine(wire, Offset(l, bottom), Offset(r, bottom), 3f); drawLine(wire, Offset(r, bottom), Offset(r, top), 3f)
            val sy = (top + bottom) / 2
            drawLine(Color(0xFFE53935), Offset(l - 16, sy - 6), Offset(l + 16, sy - 6), 5f); drawLine(ink, Offset(l - 9, sy + 6), Offset(l + 9, sy + 6), 5f)
            val maxR = rs.maxOrNull()?.coerceAtLeast(1e-12) ?: 1.0
            if (!parallel) {
                drawLine(wire, Offset(l, top), Offset(r, top), 3f)
                val seg = (r - l) / (rs.size + 1)
                rs.forEachIndexed { i, rv -> val cx = l + seg * (i + 1); val len = (30 + 40 * (rv / maxR)).toFloat()
                    drawRect(Color(0xFFFFF8E1), Offset(cx - len / 2, top - 10), Size(len, 20f)); coil(Offset(cx - len / 2, top), Offset(cx + len / 2, top), 4 + (4 * rv / maxR).toInt(), 8f, Color(0xFF6D4C41)) }
            } else {
                val rows = rs.size; val gap = (bottom - top - 30) / max(1, rows - 1).toFloat()
                val x0 = l + (r - l) * 0.3f; val x1 = l + (r - l) * 0.75f
                drawLine(wire, Offset(l, top), Offset(x0, top), 3f); drawLine(wire, Offset(x1, top), Offset(r, top), 3f)
                rs.forEachIndexed { i, rv -> val y = top + gap * i * if (rows == 1) 0f else 1f
                    drawLine(wire, Offset(x0, top), Offset(x0, y), 3f); drawLine(wire, Offset(x1, top), Offset(x1, y), 3f)
                    drawRect(Color(0xFFFFF8E1), Offset(x0 + 10, y - 10), Size(x1 - x0 - 20, 20f))
                    coil(Offset(x0, y), Offset(x1, y), 4 + (4 * rv / maxR).toInt(), 8f, Color(0xFF6D4C41)) }
            }
            val per = 2 * ((r - l) + (bottom - top)); val speed = ((current ?: refI) / refI).toFloat()
            for (i in 0 until 14) {
                val d = (((i * per / 14) + (t * 80 * speed).toFloat()) % per + per) % per
                val pos = when { d < bottom - top -> Offset(l, bottom - d); d < (bottom - top) + (r - l) -> Offset(l + d - (bottom - top), top)
                    d < 2 * (bottom - top) + (r - l) -> Offset(r, top + d - (bottom - top) - (r - l)); else -> Offset(r - (d - 2 * (bottom - top) - (r - l)), bottom) }
                drawCircle(Color(0xFFFFC107), 4f, pos)
            }
        }
    }

    @Composable
    private fun SnellFig(n1: Double, n2: Double, th1: Double) {
        SimCanvas(220.dp) {
            val cx = size.width / 2; val cy = size.height / 2; val L = min(size.width, size.height) * 0.45f
            drawRect(Color(0xFF81D4FA).copy(alpha = (0.15 * n1).toFloat().coerceIn(0.05f, 0.7f)), Offset(0f, 0f), Size(size.width, cy))
            drawRect(Color(0xFF0277BD).copy(alpha = (0.15 * n2).toFloat().coerceIn(0.05f, 0.7f)), Offset(0f, cy), Size(size.width, cy))
            drawLine(Color.Gray, Offset(cx, 10f), Offset(cx, size.height - 10), 1.5f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f)))
            val inc = Offset(cx - L * sin(th1).toFloat(), cy - L * cos(th1).toFloat())
            arrow(inc, Offset(cx, cy), Color(0xFFFFA000), 4f)
            val s2 = n1 * sin(th1) / n2
            if (abs(s2) <= 1) { val th2 = asin(s2); arrow(Offset(cx, cy), Offset(cx + L * sin(th2).toFloat(), cy + L * cos(th2).toFloat()), Color(0xFFFF6F00), 4f) }
            arrow(Offset(cx, cy), Offset(cx + L * sin(th1).toFloat(), cy - L * cos(th1).toFloat()), Color(0xFFFFA000).copy(alpha = if (abs(s2) > 1) 1f else 0.3f), 2.5f)
        }
    }

    @Composable
    private fun WaveFig(lambda: Double, freq: Double, harmonic: Int) {
        val t = animatedTime(true, 0.5)
        val ref = stableRef(lambda)
        SimCanvas(170.dp) {
            val span = ref * 3
            val w = World(0.0, span, -1.3, 1.3, size.width, size.height, 10f)
            drawLine(Color.Gray, w.p(0.0, 0.0), w.p(span, 0.0), 1f)
            val p = Path()
            for (i in 0..300) {
                val x = span * i / 300
                val y = if (harmonic > 0) sin(harmonic * PI * x / span) * cos(2 * PI * min(freq, 3.0) * t) else sin(2 * PI * (x / lambda - min(freq, 3.0) * t))
                val o = w.p(x, y); if (i == 0) p.moveTo(o.x, o.y) else p.lineTo(o.x, o.y)
            }
            drawPath(p, Color(0xFFE53935), style = Stroke(3.5f))
            if (harmonic == 0 && lambda < span) { val a = w.p(0.25 * lambda, 1.15); val b = w.p(1.25 * lambda, 1.15); drawLine(Color(0xFF1E88E5), a, b, 2f); drawCircle(Color(0xFF1E88E5), 3f, a); drawCircle(Color(0xFF1E88E5), 3f, b) }
        }
    }

    @Composable
    private fun CircleFig(r: Double, v: Double) {
        val ref = stableRef(r)
        val t = animatedTime(true)
        val om = (v / r).coerceIn(-12.0, 12.0)
        val ang = om * t
        SimCanvas(220.dp) {
            val w = World(-ref * 1.7, ref * 1.7, -ref * 1.7, ref * 1.7, size.width, size.height)
            val c = w.p(0.0, 0.0); val rad = (r * w.s).toFloat()
            drawCircle(Color(0xFF90A4AE), rad, c, style = Stroke(2f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 6f))))
            val pos = w.p(r * cos(ang), r * sin(ang))
            drawLine(ink, c, pos, 2f)
            val tang = Offset(-sin(ang).toFloat(), -cos(ang).toFloat()) * (40f * sign(om).toFloat())
            arrow(pos, pos + tang, Color(0xFF6A1B9A)); arrow(pos, pos + (c - pos) * (30f / rad.coerceAtLeast(1f)), Color(0xFFE53935))
            drawCircle(ink, 4f, c); ball(pos, 12f, Color(0xFF42A5F5))
        }
    }

    @Composable
    private fun OrbitFig(r: Double, escape: Boolean) {
        val ref = stableRef(r)
        val t = animatedTime(true)
        SimCanvas(220.dp) {
            drawRect(Color(0xFF0D1B2A))
            val w = World(-ref * 1.6, ref * 1.6, -ref * 1.6, ref * 1.6, size.width, size.height)
            val c = w.p(0.0, 0.0); val rad = (r * w.s).toFloat()
            drawCircle(Color(0xFF4FC3F7).copy(alpha = 0.5f), rad, c, style = Stroke(1.5f))
            ball(c, 18f, Color(0xFF66BB6A))
            val ang = t * 0.8
            val pos = w.p(r * cos(ang), r * sin(ang))
            ball(pos, 7f, Color(0xFFB0BEC5))
            if (escape) arrow(pos, pos + Offset(-sin(ang).toFloat(), -cos(ang).toFloat()) * 50f, Color(0xFFFF7043))
        }
    }

    @Composable
    private fun SolidFig(edges: Boolean = false, build: (Double) -> Pair<com.nibrascode.mathphysics.engine.three.Mesh, Double>) {
        // first pass for the size; the scale factor keeps the object inside the view yet growing with the values
        val (_, half) = build(1.0)
        val ref = stableRef(half)
        val (target, _) = build(1.2 / ref)
        val mesh = rememberMorph(target)
        val view = rememberViewState(9.0, autoRotate = true)
        val bottom = mesh.vertices.filter { it.isFinite }.minOfOrNull { it.z } ?: -1.0
        Viewport3D(Scene(meshes = listOf(SceneMesh(mesh, if (edges) Steel else Gold, edges = edges, material = Material.GLOSSY, closed = true)), shadowZ = bottom - 0.02), view, height = 240.dp)
    }

    @Composable
    private fun FreeFallFig(h: Double, g: Double) {
        val ref = stableRef(h)
        val t = animatedTime(true)
        val T = sqrt(2 * max(h, 0.0) / g)
        val tt = if (T > 0) (t % (T + 0.6)).coerceAtMost(T) else 0.0
        SimCanvas(220.dp) {
            val w = World(-ref * 0.7, ref * 0.7, -ref * 0.05, ref * 1.3, size.width, size.height)
            ground(w.p(0.0, 0.0).y)
            drawLine(Color(0xFF1E88E5), w.p(-ref * 0.2, h), w.p(-ref * 0.2, 0.0), 2f); drawLine(Color(0xFF1E88E5), w.p(-ref * 0.25, h), w.p(-ref * 0.15, h), 2f)
            ball(w.p(0.0, max(0.0, h - g * tt * tt / 2)) + Offset(0f, -10f), 10f, Color(0xFFFF7043))
        }
    }

    @Composable
    private fun BlockFig(m: Double, force: Double, theta: Double) {
        val refM = stableRef(m); val refF = stableRef(force)
        SimCanvas(200.dp) {
            val w = World(-0.2, 4.2, -0.3, 2.2, size.width, size.height)
            val a = w.p(0.0, 0.0); val b = w.p(4.0, 0.0); val c = w.p(4.0, 4 * tan(theta).coerceAtMost(0.5))
            ground(a.y)
            if (theta > 0) drawPath(Path().apply { moveTo(a.x, a.y); lineTo(b.x, b.y); lineTo(c.x, c.y); close() }, Color(0xFFBCAAA4))
            val sz = (0.6 * (m / refM).pow(1.0 / 3).coerceIn(0.5, 1.7) * w.s).toFloat()
            val s = 2.0; val cx = s * cos(theta); val cy = s * sin(theta)
            val o = w.p(cx, cy) + Offset(-sin(theta).toFloat() * sz / 2, -cos(theta).toFloat() * sz / 2)
            block(o, sz, sz, Color(0xFF1E88E5), -Math.toDegrees(theta).toFloat())
            val len = (60 * (force / refF)).toFloat().coerceIn(-150f, 150f)
            arrow(o, o + Offset(cos(theta).toFloat() * len, -sin(theta).toFloat() * len), Color(0xFFFFB300), 5f)
        }
    }

    // ------------------------------------------------------------------ 3D scenes
    // Every 3D figure plays by default (paused by default when system animations are off), has a play/pause button
    // and glides to new slider values instead of jumping.
    @Composable
    private fun Projectile3D(v0In: Double, thIn: Double, gIn: Double, y0In: Double) {
        val play = rememberPlaying()
        val v0 = smoothValue(v0In); val th = smoothValue(thIn); val g = smoothValue(gIn); val y0 = smoothValue(y0In)
        val vy = v0 * sin(th); val vx = v0 * cos(th)
        val T = (vy + sqrt(max(0.0, vy * vy + 2 * g * y0))) / g
        val range = vx * T; val hmax = y0 + if (vy > 0) vy * vy / (2 * g) else 0.0
        val ref = stableRef(max(range, hmax))
        val ok = T.isFinite() && T > 0
        val pause = 0.9
        val cycle = if (ok) T + pause else 1.0
        val ph = animatedPhase(1 / cycle, play.value)
        val tc = if (ok) (ph - floor(ph)) * cycle else 0.0
        val tt = tc.coerceAtMost(if (ok) T else 0.0)
        fun at(s: Double) = vx * s to y0 + vy * s - g * s * s / 2
        val path = if (ok) (0..80).map { at(T * it / 80) } else emptyList()
        val trail = if (ok && tt > 0) (0..14).map { at(max(0.0, tt - 0.22 * T * (1 - it / 14.0))) } else emptyList()
        val impact = if (ok && tc > T) range to (tc - T) / pause else null
        val view = rememberViewState(5.2, yaw = 0.3, pitch = 0.35)
        Viewport3D(Scenes3D.projectile(path, null, at(tt), vx to vy - g * tt, v0, y0, th, range, if (vy > 0) vx * vy / g else 0.0, hmax, ref * 1.2, trail, impact),
            view, height = 260.dp, playing = play)
    }

    @Composable
    private fun Pendulum3D(lenIn: Double, gIn: Double) {
        val play = rememberPlaying()
        val len = smoothValue(lenIn); val g = smoothValue(gIn)
        val ref = stableRef(len)
        val T = (2 * PI * sqrt(len / g)).coerceAtLeast(0.05)
        val ph = animatedPhase(1 / T, play.value)
        val amp = 0.45
        fun th(p: Double) = amp * cos(2 * PI * p)
        val trail = (10 downTo 1).map { th(ph - 0.014 * it) }
        val view = rememberViewState(5.5, yaw = 0.5, pitch = 0.25)
        Viewport3D(Scenes3D.pendulum((1.6 * len / ref).coerceIn(0.3, 3.5), th(ph), amp, trail), view, height = 260.dp, playing = play)
    }

    @Composable
    private fun Spring3D(mIn: Double, kIn: Double, stretchIn: Double?) {
        val play = rememberPlaying()
        val m = smoothValue(mIn); val k = smoothValue(kIn)
        val stretch = stretchIn?.let { smoothValue(it) }
        val T = (2 * PI * sqrt(m / k)).coerceAtLeast(0.05)
        val ph = animatedPhase(1 / T, play.value)
        val refM = stableRef(m)
        // Hooke's law figure: the block breathes gently around the given stretch so the spring never looks frozen
        val x = stretch?.let { it * (1 + 0.08 * sin(2 * PI * ph)) } ?: (0.25 * cos(2 * PI * ph))
        val refX = stableRef(max(abs(stretch ?: x), 0.25))
        val bw = 0.3 * (m / refM).pow(1.0 / 3).coerceIn(0.4, 1.8)
        val view = rememberViewState(4.4, yaw = 0.35, pitch = 0.45)
        Viewport3D(Scenes3D.spring(x / refX * 0.5, bw, (0.06 * (1 + sqrt(k) / 10)).coerceAtMost(0.22), stretch?.let { x }), view, height = 220.dp, playing = play)
    }

    @Composable
    private fun Circle3D(rIn: Double, vIn: Double) {
        val play = rememberPlaying()
        val r = smoothValue(rIn); val v = smoothValue(vIn)
        val ref = stableRef(r)
        val om = (v / r).coerceIn(-12.0, 12.0)
        val ang = animatedPhase(if (om.isFinite()) om else 0.0, play.value)
        val view = rememberViewState(6.0, yaw = 0.6, pitch = 0.6)
        Viewport3D(Scenes3D.circular((1.5 * r / ref).coerceIn(0.3, 3.5), ang, om), view, height = 260.dp, playing = play)
    }

    @Composable
    private fun Orbit3DFig(rIn: Double, escape: Boolean) {
        val play = rememberPlaying()
        val r = smoothValue(rIn)
        val ref = stableRef(r)
        val ang = animatedPhase(0.8, play.value)
        val view = rememberViewState(6.0, yaw = 0.6, pitch = 0.45)
        Viewport3D(Scenes3D.orbit((1.6 * r / ref).coerceIn(0.6, 3.8), ang, escape), view, height = 260.dp, playing = play)
    }

    @Composable
    private fun FreeFall3D(hIn: Double, gIn: Double) {
        val play = rememberPlaying()
        val h = smoothValue(hIn); val g = smoothValue(gIn)
        val ref = stableRef(h)
        val T = sqrt(2 * max(h, 0.0) / g)
        val ok = T.isFinite() && T > 0
        val pause = 0.9
        val cycle = if (ok) T + pause else 1.0
        val ph = animatedPhase(1 / cycle, play.value)
        val tc = if (ok) (ph - floor(ph)) * cycle else 0.0
        val tt = tc.coerceAtMost(if (ok) T else 0.0)
        val k = 2.6 / ref
        val hs = (h * k).coerceIn(0.2, 6.0)
        fun y(s: Double) = (max(0.0, h - g * s * s / 2) * k).coerceAtMost(hs)
        val strobe = if (ok) (0 until 6).map { T * it / 6 }.filter { it < tt - 1e-9 }.map(::y) else emptyList()
        val view = rememberViewState(6.0, yaw = 0.5, pitch = 0.3)
        Viewport3D(Scenes3D.freeFall(hs, y(tt), if (ok) tt / T else 0.0, strobe, if (ok && tc > T) (tc - T) / pause else null), view, height = 260.dp, playing = play)
    }
}
