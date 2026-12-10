package com.nibrascode.mathphysics.ui.three

import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import com.nibrascode.mathphysics.R
import com.nibrascode.mathphysics.engine.three.*
import com.nibrascode.mathphysics.ui.common.ChipRow
import kotlin.math.*

/** Remembers whether a figure that has both views is shown in 3D (the default) or in the classic 2D drawing. */
@Composable
fun rememberView3D(default3D: Boolean = true): MutableState<Boolean> = rememberSaveable { mutableStateOf(default3D) }

/** "2D | 3D" chips placed above a figure. */
@Composable
fun ViewModeToggle(state: MutableState<Boolean>) =
    ChipRow(listOf(false, true), state.value, { stringResource(if (it) R.string.fig_view_3d else R.string.fig_view_2d) }) { state.value = it }

fun Mesh.mapped(f: (V3) -> V3) = copy(vertices = vertices.map(f))
fun Mesh.moved(d: V3) = mapped { it + d }

/** Rotation about the world y axis (x towards z). */
fun V3.rotY(phi: Double) = V3(x * cos(phi) + z * sin(phi), y, -x * sin(phi) + z * cos(phi))

/** Builders for the 3D versions of the live figures (projectile, pendulum, circular motion, orbit, free fall, spring). */
object Scenes3D {
    val Ground = Color(0xFF9CCC65)
    val Wood = Color(0xFF8D6E63)
    val Metal = Color(0xFF546E7A)
    val Trajectory = Color(0xFF1E88E5)
    val Drag = Color(0xFFE53935)
    val BallC = Color(0xFFFF7043)
    val Velocity = Color(0xFF6A1B9A)

    /** A polyline split into dash segments (the renderer has no dash effect for 3D lines). */
    fun dashed(points: List<V3>, color: Color, width: Float = 3f, on: Int = 2, off: Int = 2): List<SceneLine> {
        val out = ArrayList<SceneLine>()
        var i = 0
        while (i < points.size - 1) {
            val end = min(points.size - 1, i + on)
            out += SceneLine(points.subList(i, end + 1).toList(), color, width)
            i = end + off
        }
        return out
    }

    /** Checkered floor (drawn under everything, catches shadows) at height [z]; tiles fade out towards the rim. */
    fun floor(x0: Double, x1: Double, y0: Double, y1: Double, z: Double, nx: Int = 8, ny: Int = 4, color: Color = Ground, alpha: Float = 0.6f): SceneMesh {
        val m = Meshes.parametric(nx, ny, x0, x1, y0, y1) { x, y -> V3(x, y, z) }
        val faces = m.faces.mapIndexed { k, f ->
            val i = k % nx; val j = k / nx
            val tone = if ((i + j) % 2 == 0) color.lighter(0.14f) else color.darker(0.88f)
            val u = (i + 0.5) / nx * 2 - 1; val v = (j + 0.5) / ny * 2 - 1
            val d = max(abs(u), abs(v))
            f.copy(color = tone.copy(alpha = (alpha * (1.12 - 0.45 * d * d)).toFloat().coerceAtMost(1f)).toArgbInt())
        }
        return SceneMesh(m.copy(faces = faces), color, 1f, edges = true, material = Material.MATTE, castShadow = false)
    }

    fun circle(c: V3, r: Double, n: Int = 72, tilt: Double = 0.0): List<V3> =
        (0..n).map { k -> val t = 2 * PI * k / n; Orbit3D.rotate(V3(r * cos(t), r * sin(t), 0.0), tilt, 0.0, 0.0) + c }

    /** Expanding rings where something hits the ground; [phase] runs 0 → 1 after impact. */
    fun ripple(at: V3, phase: Double, color: Color = Color.White): List<SceneLine> {
        if (phase !in 0.0..1.0) return emptyList()
        return listOf(0.0, 0.35).mapNotNull { lag ->
            val p = phase - lag
            if (p <= 0) null else SceneLine(circle(at, 0.06 + 0.55 * p, 40), color.copy(alpha = (0.75 * (1 - p)).toFloat()), 2.4f)
        }
    }

    /**
     * Projectile seen in 3D: x downrange, z up, y across. Positions are in metres; [ref] is the length that maps to
     * about 3.2 scene units, so the scene grows while a slider is dragged and only re-anchors when [ref] changes.
     * [trail] is the recent flight path of the ball (fading streak); [impact] = landing x (m) and ripple phase 0…1.
     */
    fun projectile(
        ideal: List<Pair<Double, Double>>, drag: List<Pair<Double, Double>>?,
        ball: Pair<Double, Double>?, vel: Pair<Double, Double>?, v0: Double,
        h0: Double, angle: Double, range: Double, apexX: Double, hmax: Double, ref: Double,
        trail: List<Pair<Double, Double>> = emptyList(), impact: Pair<Double, Double>? = null,
    ): Scene {
        val k = 3.2 / ref.coerceAtLeast(1e-9)
        val cx = min(max(range, drag?.lastOrNull()?.first ?: 0.0) * k, 4.0) / 2
        val cz = min(max(hmax, h0) * k, 3.0) / 2
        fun p(x: Double, y: Double, side: Double = 0.0) = V3(x * k - cx, side, y * k - cz)
        val gz = -cz
        val meshes = ArrayList<SceneMesh>()
        val lines = ArrayList<SceneLine>()
        val arrows = ArrayList<SceneArrow>()
        val balls = ArrayList<SceneBall>()
        val launch = p(0.0, h0)
        if (h0 > 0) meshes += SceneMesh(Meshes.box(0.32, 0.32, h0 * k).moved(V3(launch.x - 0.12, 0.0, gz + h0 * k / 2)), Wood, edges = true, material = Material.MATTE, closed = true)
        // cannon barrel along the launch direction
        val barrel = Meshes.frustum(0.075, 0.058, 0.42, 28).mapped { V3(it.x, it.y, it.z + 0.21).rotY(PI / 2 - angle) + launch }
        meshes += SceneMesh(barrel, Metal, material = Material.METAL, closed = true)
        balls += SceneBall(launch, 0.095, Color(0xFF263238))
        lines += dashed(ideal.map { (x, y) -> p(x, y) }, Trajectory, 2.6f)
        drag?.let { d -> lines += SceneLine(d.map { (x, y) -> p(x, y) }, Drag, 3.2f) }
        // shadow of the path on the ground
        lines += SceneLine(ideal.map { (x, _) -> V3(x * k - cx, 0.0, gz + 0.005) }, Color.Black.copy(alpha = 0.16f), 2f)
        if (trail.size >= 2) lines += SceneLine(trail.map { (x, y) -> p(x, y) }, BallC.lighter(0.25f), 6f, fade = true)
        impact?.let { (x, ph) -> lines += ripple(V3(x * k - cx, 0.0, gz + 0.01), ph, BallC) }
        if (hmax.isFinite() && apexX.isFinite() && hmax > h0) arrows += SceneArrow(V3(apexX * k - cx, 0.0, gz), p(apexX, hmax), Drag.copy(alpha = 0.8f), "hₘₐₓ")
        if (range.isFinite() && range > 0) arrows += SceneArrow(V3(-cx, 0.6, gz + 0.01), V3(range * k - cx, 0.6, gz + 0.01), Wood, "R")
        ball?.let { (bx, by) ->
            val b = p(bx, by)
            balls += SceneBall(b, 0.1, BallC)
            lines += dashed(listOf(b, V3(b.x, 0.0, gz)), Color.Gray, 1.2f, 1, 1)
            vel?.let { (vx, vy) -> val s = 0.9 / v0.coerceAtLeast(1e-9); arrows += SceneArrow(b, b + V3(vx * s, 0.0, vy * s), Velocity, "v") }
        }
        val x1 = max(cx, range * k - cx) + 0.6
        return Scene(meshes = meshes, lines = lines, arrows = arrows, balls = balls, floor = listOf(floor(-cx - 0.6, x1, -1.0, 1.0, gz, 12, 4)))
    }

    /**
     * Simple pendulum on a frame; [th] is the current angle, [amp] the amplitude (radians), [len] in scene units.
     * [trail] holds recent angles (oldest first) for a fading streak behind the bob.
     */
    fun pendulum(len: Double, th: Double, amp: Double, trail: List<Double> = emptyList()): Scene {
        val top = len / 2 + 0.25
        val pivot = V3(0.0, 0.0, top)
        val gz = top - len - 0.35
        fun bobAt(a: Double) = pivot + V3(sin(a), 0.0, -cos(a)) * len
        val bob = bobAt(th)
        val postH = top - gz
        val meshes = listOf(
            SceneMesh(Meshes.box(0.12, 1.1, 0.1).moved(pivot + V3(0.0, 0.0, 0.05)), Wood, edges = true, material = Material.MATTE, closed = true),
            SceneMesh(Meshes.box(0.1, 0.1, postH).moved(V3(0.0, 0.55, gz + postH / 2)), Wood, edges = true, material = Material.MATTE, closed = true),
            SceneMesh(Meshes.box(0.1, 0.1, postH).moved(V3(0.0, -0.55, gz + postH / 2)), Wood, edges = true, material = Material.MATTE, closed = true),
        )
        val arc = (0..40).map { val a = -amp + 2 * amp * it / 40; bobAt(a) }
        val streak = if (trail.size >= 2) listOf(SceneLine((trail + th).map(::bobAt), Color(0xFFFFB300).lighter(0.3f), 7f, fade = true)) else emptyList()
        return Scene(
            meshes = meshes,
            lines = streak + listOf(SceneLine(listOf(pivot, bob), Color(0xFF546E7A), 2.6f, tube = true)) + dashed(arc, Color.Gray, 1.4f) +
                dashed(listOf(pivot, pivot + V3(0.0, 0.0, -len)), Color.Gray.copy(alpha = 0.6f), 1.1f, 1, 1),
            balls = listOf(SceneBall(bob, 0.16, Color(0xFFFFB300)), SceneBall(pivot, 0.045, Color(0xFF37474F), castShadow = false)),
            floor = listOf(floor(-1.6, 1.6, -1.0, 1.0, gz, 10, 6)),
        )
    }

    /** Uniform circular motion in a horizontal plane: radius [r] (scene units), angle [ang], direction sign [dir]. */
    fun circular(r: Double, ang: Double, dir: Double): Scene {
        val sgn = sign(dir).let { if (it == 0.0) 1.0 else it }
        val pos = V3(r * cos(ang), r * sin(ang), 0.0)
        val tang = V3(-sin(ang), cos(ang), 0.0) * (0.8 * sgn)
        val inward = (V3.ZERO - pos).unit() * 0.55
        val post = SceneMesh(Meshes.frustum(0.05, 0.05, 0.6, 20).moved(V3(0.0, 0.0, -0.3)), Metal, material = Material.METAL, closed = true)
        val streak = (0..24).map { k -> val a = ang - sgn * 1.2 * (1 - k / 24.0); V3(r * cos(a), r * sin(a), 0.0) }
        return Scene(
            meshes = listOf(post),
            lines = dashed(circle(V3.ZERO, r), Color(0xFF455A64), 2.4f) + SceneLine(streak, Color(0xFF42A5F5).lighter(0.3f), 7f, fade = true) +
                SceneLine(listOf(V3.ZERO, pos), Color(0xFF546E7A), 2.2f, tube = true),
            arrows = listOf(SceneArrow(pos, pos + tang, Velocity, "v"), SceneArrow(pos, pos + inward, Drag, "a꜀")),
            balls = listOf(SceneBall(V3.ZERO, 0.06, Color.DarkGray), SceneBall(pos, 0.14, Color(0xFF42A5F5))),
            floor = listOf(floor(-r - 0.4, r + 0.4, -r - 0.4, r + 0.4, -0.6, 8, 8, Color(0xFFCFD8DC), 0.55f)),
        )
    }

    /** Earth-like planet: ocean/land faces from a cheap smooth noise, turned by [spin] radians about its axis. */
    fun planet(radius: Double, spin: Double, nu: Int = 44, nv: Int = 22): Mesh {
        val m = Meshes.parametric(nu, nv, 0.0, 2 * PI, 0.0, PI) { a, b -> V3(sin(b) * cos(a + spin), sin(b) * sin(a + spin), cos(b)) * radius }
        val ocean = Color(0xFF3F8FD8); val land = Color(0xFF66BB6A); val ice = Color(0xFFECEFF1)
        val faces = m.faces.mapIndexed { k, f ->
            val i = k % nu; val j = k / nu
            val a = 2 * PI * (i + 0.5) / nu; val b = PI * (j + 0.5) / nv
            val n = sin(3 * a + 1.3) * sin(2 * b + 0.4) + 0.6 * sin(5 * a - 2 * b) + 0.4 * cos(7 * a + 3 * b)
            val c = when { b < 0.32 || b > PI - 0.32 -> ice; n > 0.45 -> land; else -> ocean }
            f.copy(color = c.toArgbInt())
        }
        return m.copy(faces = faces)
    }

    /** Circular orbit of radius [r] (scene units) around a spinning planet, tilted for depth; [escape] adds the escape-velocity arrow. */
    fun orbit(r: Double, ang: Double, escape: Boolean): Scene {
        val tilt = 0.35
        fun at(a: Double) = Orbit3D.rotate(V3(r * cos(a), r * sin(a), 0.0), tilt, 0.0, 0.0)
        val sat = at(ang)
        val tangent = Orbit3D.rotate(V3(-sin(ang), cos(ang), 0.0), tilt, 0.0, 0.0)
        val streak = (0..30).map { k -> at(ang - 1.1 * (1 - k / 30.0)) }
        return Scene(
            meshes = listOf(SceneMesh(planet(0.4, ang * 1.6), Color(0xFF66BB6A), material = Material.SATIN, closed = true)),
            lines = listOf(SceneLine(circle(V3.ZERO, r, 120, tilt), Color(0xFF4FC3F7).copy(alpha = 0.8f), 1.8f), SceneLine(streak, Color(0xFFB3E5FC), 6f, fade = true),
                SceneLine(listOf(V3.ZERO, sat), Color.White.copy(alpha = 0.3f), 1.1f)) +
                dashed(circle(V3.ZERO, r * 1.25, 96), Color.White.copy(alpha = 0.22f), 1f),
            arrows = if (escape) listOf(SceneArrow(sat, sat + tangent * 0.9, BallC, "vₑ")) else listOf(SceneArrow(sat, sat + tangent * 0.5, Color(0xFFCE93D8), "v")),
            balls = listOf(SceneBall(V3.ZERO, 0.425, Color(0x664FC3F7), glow = true), SceneBall(sat, 0.09, Color(0xFFCFD8DC))),
            backdrop = Backdrop.SPACE,
        )
    }

    /**
     * Ball dropped next to a tower of height [h] (scene units); [y] is the current height, [vFrac] the speed as a
     * fraction of the impact speed. [strobe] holds earlier heights at equal time steps (a stroboscope photo) and
     * [ripple] the phase 0…1 of the impact rings.
     */
    fun freeFall(h: Double, y: Double, vFrac: Double, strobe: List<Double> = emptyList(), ripple: Double? = null): Scene {
        val cz = h / 2
        val gz = -cz
        val b = V3(0.25, 0.0, gz + y + 0.1)
        val arrows = mutableListOf(SceneArrow(V3(0.75, 0.0, gz), V3(0.75, 0.0, gz + h), Trajectory, "h"))
        if (vFrac > 0.02) arrows += SceneArrow(b, b + V3(0.0, 0.0, -0.9 * vFrac), Velocity, "v")
        val ghosts = strobe.map { SceneBall(V3(0.25, 0.0, gz + it + 0.1), 0.1, BallC.copy(alpha = 0.3f), castShadow = false) }
        return Scene(
            meshes = listOf(SceneMesh(Meshes.box(0.5, 0.5, h).moved(V3(-0.35, 0.0, gz + h / 2)), Color(0xFFBCAAA4), edges = true, material = Material.MATTE, closed = true)),
            lines = dashed(listOf(V3(0.25, 0.0, gz + h + 0.1), V3(0.25, 0.0, gz)), Color.Gray, 1.1f, 1, 1) + (ripple?.let { ripple(V3(0.25, 0.0, gz + 0.01), it, BallC) } ?: emptyList()),
            arrows = arrows,
            balls = ghosts + SceneBall(b, 0.1, BallC),
            floor = listOf(floor(-1.4, 1.4, -1.0, 1.0, gz, 8, 6)),
        )
    }

    /**
     * Horizontal spring fixed to a wall at x = −1.2 with a block whose centre is at [bx] (scene units, 0 = rest
     * position 1.2 from the wall). [bw] is the block edge, [coilR] the coil radius, [force] an optional force arrow sign.
     */
    fun spring(bx: Double, bw: Double, coilR: Double, force: Double?): Scene {
        val zc = 0.0
        val gz = zc - bw / 2
        val wallX = -1.3
        val end = bx - bw / 2
        val helix = Meshes.helix(coilR, wallX, end, 10.0, 320).map { V3(it.z, it.x, it.y + zc) }
        val block = V3(bx, 0.0, zc)
        val arrows = if (force != null && force != 0.0) listOf(SceneArrow(block + V3(bw / 2, 0.0, 0.0), block + V3(bw / 2 + 0.5 * sign(force), 0.0, 0.0), Velocity, "F")) else emptyList()
        return Scene(
            meshes = listOf(
                SceneMesh(Meshes.box(0.12, 0.9, 0.9).moved(V3(wallX - 0.06, 0.0, gz + 0.45)), Color(0xFF9E9E9E), edges = true, material = Material.MATTE, closed = true),
                SceneMesh(Meshes.box(bw, bw, bw).moved(block), Color(0xFFE53935), edges = true, material = Material.GLOSSY, closed = true),
            ),
            lines = listOf(SceneLine(helix, Color(0xFF90A4AE), 3.2f, tube = true)) + dashed(listOf(V3(0.0, -0.6, gz + 0.01), V3(0.0, 0.6, gz + 0.01)), Color.Gray, 1.4f, 1, 1),
            arrows = arrows,
            floor = listOf(floor(wallX, 1.6, -0.8, 0.8, gz, 10, 4, Color(0xFFD7CCC8), 0.75f)),
        )
    }
}

/** Labelled dimension arrows (a, b, c, r, h …) drawn next to a solid so the sliders map visibly onto the shape. */
fun solidDimensions(kind: SolidKind, p: Map<String, Double>, color: Color): List<SceneArrow> {
    fun g(k: String) = p[k] ?: 0.0
    val o = 0.22
    return dimensionArrows(kind, ::g, o, color).map { it.copy(labelAt = 0.5) }
}

private fun dimensionArrows(kind: SolidKind, g: (String) -> Double, o: Double, color: Color): List<SceneArrow> {
    return when (kind) {
        SolidKind.CUBE, SolidKind.CUBOID -> {
            val a = g("a"); val b = if (kind == SolidKind.CUBE) a else g("b"); val c = if (kind == SolidKind.CUBE) a else g("c")
            val lb = if (kind == SolidKind.CUBE) listOf("a", "a", "a") else listOf("a", "b", "c")
            listOf(
                SceneArrow(V3(-a / 2, -b / 2 - o, -c / 2), V3(a / 2, -b / 2 - o, -c / 2), color, lb[0]),
                SceneArrow(V3(a / 2 + o, -b / 2, -c / 2), V3(a / 2 + o, b / 2, -c / 2), color, lb[1]),
                SceneArrow(V3(a / 2 + o, -b / 2 - o, -c / 2), V3(a / 2 + o, -b / 2 - o, c / 2), color, lb[2]),
            )
        }
        SolidKind.CYLINDER, SolidKind.CONE, SolidKind.FRUSTUM -> {
            val h = g("h"); val rb = if (kind == SolidKind.FRUSTUM) g("R") else g("r")
            val top = if (kind == SolidKind.CYLINDER) g("r") else if (kind == SolidKind.FRUSTUM) g("r") else 0.0
            listOfNotNull(
                SceneArrow(V3(rb + o, 0.0, -h / 2), V3(rb + o, 0.0, h / 2), color, "h"),
                if (top > 0) SceneArrow(V3(0.0, 0.0, h / 2 + 0.01), V3(top, 0.0, h / 2 + 0.01), color, "r") else null,
                if (kind != SolidKind.CYLINDER) SceneArrow(V3(0.0, -rb - o, -h / 2), V3(rb, -rb - o, -h / 2), color, if (kind == SolidKind.FRUSTUM) "R" else "r") else null,
            )
        }
        SolidKind.PYRAMID -> {
            val a = g("a"); val b = g("b"); val h = g("h"); val z0 = -h / 3
            listOf(
                SceneArrow(V3(-a / 2, -b / 2 - o, z0), V3(a / 2, -b / 2 - o, z0), color, "a"),
                SceneArrow(V3(a / 2 + o, -b / 2, z0), V3(a / 2 + o, b / 2, z0), color, "b"),
                SceneArrow(V3(a / 2 + o, 0.0, z0), V3(a / 2 + o, 0.0, z0 + h), color, "h"),
            )
        }
        SolidKind.PRISM -> {
            val n = g("n").toInt().coerceAtLeast(3); val a = g("a"); val h = g("h"); val r = a / (2 * sin(PI / n))
            listOf(SceneArrow(V3(r + o, 0.0, -h / 2), V3(r + o, 0.0, h / 2), color, "h"),
                SceneArrow(V3(r, 0.0, -h / 2 - 0.02), V3(r * cos(2 * PI / n), r * sin(2 * PI / n), -h / 2 - 0.02), color, "a"))
        }
        SolidKind.SPHERE, SolidKind.HEMISPHERE -> { val r = g("r"); listOf(SceneArrow(V3(-r, 0.0, -r - o), V3(r, 0.0, -r - o), color, "2r")) }
        else -> emptyList()
    }
}
